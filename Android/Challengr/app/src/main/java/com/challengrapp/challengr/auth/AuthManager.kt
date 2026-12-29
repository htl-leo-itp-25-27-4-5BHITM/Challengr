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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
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
import kotlin.coroutines.resume

enum class AuthPhase { RESTORING, LOGGED_OUT, LOGGING_IN, LOGGED_IN }

data class AuthState(
    val phase: AuthPhase = AuthPhase.LOGGED_OUT,
    val playerId: String? = null,
    val playerName: String = "",
    val keycloakUserId: String? = null,
    val error: String? = null,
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
    fun useTestPlayer(id: String, name: String) {
        if (!BuildConfig.DEBUG) return
        BackendConfig.useTestBackend(id)
        _state.value = AuthState(AuthPhase.LOGGED_IN, id, name, id)
    }

    /** Mit dem gespeicherten Refresh-Token still neu anmelden (kein Browser). */
    suspend fun restoreSession() {
        refreshToken = tokens.load(TokenStore.REFRESH_TOKEN)
        if (!refresh()) {
            // abgelaufen oder offline → normaler Login
            refreshToken = null
            _state.value = AuthState()
            return
        }
        finishLogin()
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
    suspend fun refreshIfNeeded(force: Boolean = false): Boolean {
        val tokenBefore = accessToken
        if (!force && (tokenBefore == null || expiresAt - System.currentTimeMillis() > REFRESH_MARGIN_MS)) {
            return tokenBefore != null
        }
        return refreshMutex.withLock {
            // Hat ein anderer Aufruf schon erneuert?
            if (accessToken != tokenBefore) accessToken != null else refresh()
        }
    }

    /** Access-Token mit dem Refresh-Token erneuern (Keycloak gibt nur wenige Minuten gültige Tokens aus). */
    private suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        val refresh = refreshToken ?: return@withContext false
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
                if (response.code in 400..499) {
                    // Keycloak lehnt das Token ab (abgelaufen, widerrufen) – nicht mehr verwenden
                    tokens.clear()
                    refreshToken = null
                }
                if (response.code != 200) return@withContext false
                val json = Json.parseToJsonElement(response.body.string()).jsonObject
                val access = json["access_token"]?.jsonPrimitive?.content ?: return@withContext false
                val expiresIn = json["expires_in"]?.jsonPrimitive?.longOrNull
                apply(
                    access,
                    expiresIn?.let { System.currentTimeMillis() + it * 1000 },
                    json["refresh_token"]?.jsonPrimitive?.content,
                    json["id_token"]?.jsonPrimitive?.content,
                )
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Abgelaufener Login (Refresh fehlgeschlagen, 401) → zurück zum Login */
    fun expired() {
        if (_state.value.phase != AuthPhase.LOGGED_IN) return
        clearSession()
        _state.value = AuthState(error = app.getString(R.string.login_expired))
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
