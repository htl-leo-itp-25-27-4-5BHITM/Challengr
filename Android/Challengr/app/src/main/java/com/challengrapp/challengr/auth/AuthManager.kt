package com.challengrapp.challengr.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.content.edit
import com.challengrapp.challengr.BuildConfig
import com.challengrapp.challengr.R
import com.challengrapp.challengr.net.Api
import com.challengrapp.challengr.net.BackendConfig
import com.challengrapp.challengr.net.PlayerApi
import com.challengrapp.challengr.push.Push
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import okhttp3.FormBody
import okhttp3.Request
import java.time.Instant
import kotlin.coroutines.resume

enum class AuthPhase { RESTORING, LOGGED_OUT, LOGGING_IN, LOGGED_IN }

/** `UNREACHABLE`: kein Netz oder Störung am Server, der Login gilt vermutlich noch. */
enum class Refresh {
    OK, REJECTED, UNREACHABLE;

    companion object {
        /** Nur diese beiden heißen bei Keycloak „Token abgelaufen oder widerrufen“; 404, 429 oder 5xx sind Störungen. */
        fun from(httpStatus: Int) = when (httpStatus) {
            200 -> OK
            400, 401 -> REJECTED
            else -> UNREACHABLE
        }
    }
}

/** Gesperrtes Konto; `until` und `reason` fehlen, solange nur der WebSocket davon erzählt hat. */
data class BanInfo(val until: Instant? = null, val reason: String = "")

data class AuthState(
    val phase: AuthPhase = AuthPhase.LOGGED_OUT,
    val playerId: String? = null,
    val playerName: String = "",
    val keycloakUserId: String? = null,
    val error: String? = null,
    /** Nur bei `RESTORING`: Der Server ist nicht erreichbar, es wird weiter versucht */
    val offline: Boolean = false,
    val ban: BanInfo? = null,
)

/**
 * Login über Keycloak mit AppAuth (PKCE) – Gegenstück zu iOS `KeycloakAuthService` + `AuthSession`.
 * Hält das Access-Token im Speicher, erneuert es mit dem Refresh-Token und legt nach dem Login den Spieler an.
 */
object AuthManager {
    private lateinit var app: Context
    private lateinit var tokens: TokenStore
    private val prefs by lazy { app.getSharedPreferences("auth", Context.MODE_PRIVATE) }

    private val _state = MutableStateFlow(AuthState())
    val state: StateFlow<AuthState> = _state

    @Volatile private var accessToken: String? = null
    @Volatile private var expiresAt: Long = 0
    private var refreshToken: String? = null
    private val refreshMutex = Mutex()

    private val serviceConfig = AuthorizationServiceConfiguration(
        Uri.parse("${BackendConfig.KEYCLOAK}/protocol/openid-connect/auth"),
        Uri.parse("${BackendConfig.KEYCLOAK}/protocol/openid-connect/token"),
    )

    /** Token gilt als abgelaufen, wenn es in weniger als 30 s abläuft. */
    private const val REFRESH_MARGIN_MS = 30_000

    val currentToken: String? get() = accessToken

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        tokens = TokenStore(app)
        // Noch angemeldet vom letzten Mal? Dann ohne Klick wieder rein.
        if (tokens.load(TokenStore.REFRESH_TOKEN) != null) _state.value = AuthState(phase = AuthPhase.RESTORING)
    }

    /** Nur Debug-Builds: ohne Keycloak als Testspieler am lokalen Test-Backend anmelden. */
    fun useTestPlayer(id: String, name: String, port: Int = 8080) {
        if (!BuildConfig.DEBUG) return
        BackendConfig.useTestBackend(id, port)
        _state.value = AuthState(AuthPhase.LOGGED_IN, id, name, id)
    }

    /** Mit dem gespeicherten Refresh-Token still neu anmelden (kein Browser). */
    suspend fun restoreSession() {
        refreshToken = tokens.load(TokenStore.REFRESH_TOKEN)
        while (true) {
            when (refreshMutex.withLock { refresh() }) {
                Refresh.OK -> return finishLogin()
                Refresh.REJECTED -> {
                    refreshToken = null
                    _state.value = AuthState()
                    return
                }
                Refresh.UNREACHABLE -> {
                    _state.update { it.copy(offline = true) }
                    delay(3_000)
                }
            }
        }
    }

    fun loginIntent(service: AuthorizationService): Intent {
        _state.update { it.copy(phase = AuthPhase.LOGGING_IN, error = null) }
        val request = AuthorizationRequest.Builder(
            serviceConfig, BackendConfig.CLIENT_ID, ResponseTypeValues.CODE, Uri.parse(BackendConfig.REDIRECT_URI)
        )
            .setScope(BackendConfig.SCOPE)
            // Login-Seite in der Sprache der App (Keycloak-Theme hat de und en)
            .setUiLocales(BackendConfig.language)
            .build()
        return service.getAuthorizationRequestIntent(request)
    }

    /** Rücksprung aus dem Browser: Code gegen Tokens tauschen (PKCE-Verifier steckt im Request). */
    suspend fun handleLoginResult(service: AuthorizationService, data: Intent?) {
        val response = data?.let { AuthorizationResponse.fromIntent(it) }
        if (response == null) {
            val ex = data?.let { AuthorizationException.fromIntent(it) }
            val cancelled = ex == null || ex.code == AuthorizationException.GeneralErrors.USER_CANCELED_AUTH_FLOW.code
            fail(if (cancelled) null else app.getString(R.string.login_failed, ex.errorDescription ?: ex.error ?: ""))
            return
        }
        val tokenResponse = suspendCancellableCoroutine { cont ->
            service.performTokenRequest(response.createTokenExchangeRequest()) { result, _ -> cont.resume(result) }
        }
        val access = tokenResponse?.accessToken
        if (tokenResponse == null || access == null) {
            fail(app.getString(R.string.login_failed, ""))
            return
        }
        apply(access, tokenResponse.accessTokenExpirationTime, tokenResponse.refreshToken, tokenResponse.idToken)
        finishLogin()
    }

    private suspend fun finishLogin() {
        val token = accessToken ?: return fail(null)
        val claims = parseJwt(token)
        val sub = claims?.get("sub")?.jsonPrimitive?.content
        val name = (claims?.get("preferred_username") ?: claims?.get("name"))?.jsonPrimitive?.content.orEmpty()
        var playerId = claims?.get("player_id")?.jsonPrimitive?.let { it.longOrNull?.toString() ?: it.content }
            ?: sub?.let { prefs.getString("playerId.$it", null) }
        if (playerId == null && sub != null && name.isNotBlank()) {
            try {
                playerId = PlayerApi.createPlayer(name.trim(), sub).id
                prefs.edit { putString("playerId.$sub", playerId) }
            } catch (e: Exception) {
                return fail(app.getString(R.string.player_create_failed, e.message ?: ""))
            }
        }
        _state.value = AuthState(AuthPhase.LOGGED_IN, playerId, name, sub)
    }

    private fun fail(message: String?) {
        _state.value = AuthState(error = message)
    }

    private fun apply(access: String, expiresAtMs: Long?, refresh: String?, idToken: String?) {
        accessToken = access
        expiresAt = expiresAtMs ?: (System.currentTimeMillis() + 60_000)
        refresh?.let { refreshToken = it; tokens.save(TokenStore.REFRESH_TOKEN, it) }
        idToken?.let { tokens.save(TokenStore.ID_TOKEN, it) }
    }

    /** Erneuert das Token, falls es bald abläuft. Gleichzeitige Aufrufe teilen sich eine Erneuerung. */
    suspend fun refreshIfNeeded(force: Boolean = false): Refresh {
        val tokenBefore = accessToken
        if (!force && (tokenBefore == null || expiresAt - System.currentTimeMillis() > REFRESH_MARGIN_MS)) {
            return if (tokenBefore != null) Refresh.OK else Refresh.REJECTED
        }
        return refreshMutex.withLock {
            // Hat ein anderer Aufruf schon erneuert?
            if (accessToken == tokenBefore) refresh() else if (accessToken != null) Refresh.OK else Refresh.REJECTED
        }
    }

    /** Access-Token mit dem Refresh-Token erneuern (Keycloak gibt nur wenige Minuten gültige Tokens aus). */
    private suspend fun refresh(): Refresh = withContext(Dispatchers.IO) {
        val refresh = refreshToken ?: return@withContext Refresh.REJECTED
        val request = Request.Builder()
            .url("${BackendConfig.KEYCLOAK}/protocol/openid-connect/token")
            .post(
                FormBody.Builder()
                    .add("grant_type", "refresh_token")
                    .add("client_id", BackendConfig.CLIENT_ID)
                    .add("refresh_token", refresh)
                    .build()
            )
            .build()
        try {
            Api.plainClient.newCall(request).execute().use { response ->
                val outcome = Refresh.from(response.code)
                // Inzwischen abgemeldet: Die neuen Tokens nicht mehr annehmen
                if (refreshToken != refresh) return@withContext Refresh.REJECTED
                if (outcome == Refresh.REJECTED) {
                    tokens.clear()
                    refreshToken = null
                }
                if (outcome != Refresh.OK) return@withContext outcome
                val json = Json.parseToJsonElement(response.body.string()).jsonObject
                val access = json["access_token"]?.jsonPrimitive?.content ?: return@withContext Refresh.UNREACHABLE
                val expiresIn = json["expires_in"]?.jsonPrimitive?.longOrNull
                apply(
                    access,
                    expiresIn?.let { System.currentTimeMillis() + it * 1000 },
                    json["refresh_token"]?.jsonPrimitive?.content,
                    json["id_token"]?.jsonPrimitive?.content,
                )
                Refresh.OK
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Refresh.UNREACHABLE
        }
    }

    /** Abgelaufener Login (Refresh fehlgeschlagen, 401) → zurück zum Login */
    fun expired() {
        if (_state.value.phase != AuthPhase.LOGGED_IN) return
        clearSession()
        _state.value = AuthState(error = app.getString(R.string.login_expired))
    }

    /** Der Server hat das Konto gesperrt. Ohne Angaben (WebSocket) bleiben schon bekannte stehen. */
    fun banned(info: BanInfo) = _state.update {
        if (it.phase != AuthPhase.LOGGED_IN || (it.ban != null && info.until == null)) it else it.copy(ban = info)
    }

    /** Sperre vorbei? Fragt beim Server nach; sagt er weiter „gesperrt“, setzt `Api` die Angaben neu. */
    suspend fun checkBan() {
        val playerId = _state.value.playerId ?: return
        PlayerApi.player(playerId)
        _state.update { it.copy(ban = null) }
    }

    fun logout() {
        val refresh = refreshToken
        Push.unregister() // keine Mitteilungen mehr fürs alte Konto
        clearSession()
        _state.value = AuthState()
        if (refresh != null) Api.revoke(refresh)
    }

    /**
     * Konto am Server löschen, dann lokale Zuordnungen entfernen und abmelden. Läuft auch zu Ende, wenn die Einstellungen
     * inzwischen zugehen (z. B. durch eine Anfrage) – sonst bliebe die App mit einem gelöschten Konto angemeldet.
     */
    suspend fun deleteAccount() = withContext(NonCancellable) {
        PlayerApi.deleteOwnAccount()
        Push.unregister()
        prefs.edit { clear() }
        clearSession()
        _state.value = AuthState()
    }

    private fun clearSession() {
        accessToken = null
        expiresAt = 0
        refreshToken = null
        tokens.clear()
    }

    private fun parseJwt(token: String): JsonObject? = try {
        val payload = token.split(".")[1]
        Json.parseToJsonElement(String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)))
            .jsonObject
    } catch (e: Exception) {
        null
    }
}
