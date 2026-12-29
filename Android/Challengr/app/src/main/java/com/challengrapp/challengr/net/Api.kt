package com.challengrapp.challengr.net

import com.challengrapp.challengr.BuildConfig
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.auth.BanInfo
import com.challengrapp.challengr.auth.Refresh
import com.challengrapp.challengr.logic.AppFeatures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.Callback
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/** `reason`: Begründung vom Server für die Anzeige (nur bei Klartext, deutscher Text), sonst leer. */
class ApiException(val code: Int, message: String, val reason: String = "") : IOException(message)

/** Alle Backend-Anfragen der App: mit Login, Token-Erneuerung und Rückfall zum Login bei 401 (wie iOS `API`). */
object Api {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val JSON_TYPE = "application/json".toMediaType()

    /** Ohne Login – für Keycloak selbst. */
    val plainClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .build()

    /** Mit Login – für Backend-REST und den WebSocket. */
    val client: OkHttpClient = plainClient.newBuilder()
        .addInterceptor(AuthInterceptor)
        .pingInterval(10, TimeUnit.SECONDS)
        .build()

    suspend fun get(path: String): String = call(Request.Builder().url(BackendConfig.api(path)).get().build())

    suspend fun post(path: String, body: String): String =
        call(Request.Builder().url(BackendConfig.api(path)).post(body.toRequestBody(JSON_TYPE)).build())

    suspend fun put(path: String, body: String): String =
        call(Request.Builder().url(BackendConfig.api(path)).put(body.toRequestBody(JSON_TYPE)).build())

    suspend fun delete(path: String): String = call(Request.Builder().url(BackendConfig.api(path)).delete().build())

    private suspend fun call(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) {
                if (response.code == 403) banInfo(text)?.let(AuthManager::banned)
                val plain = response.header("Content-Type").orEmpty().startsWith("text/plain")
                throw ApiException(response.code, "HTTP ${response.code}", if (plain && response.code in 400..499) text else "")
            }
            text
        }
    }

    /** `{"error":"banned","banUntil":"2026-12-30T…Z","banReason":"…"}`, sonst `null` */
    internal fun banInfo(body: String): BanInfo? = try {
        val answer = json.parseToJsonElement(body).jsonObject
        if (answer.string("error") != "banned") null
        else BanInfo(answer.string("banUntil")?.let { runCatching { Instant.parse(it) }.getOrNull() }, answer.string("banReason").orEmpty())
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Refresh-Token bei Keycloak widerrufen (Abmelden) – im Hintergrund, Fehler egal. */
    fun revoke(refreshToken: String) {
        val request = Request.Builder()
            .url("${BackendConfig.KEYCLOAK}/protocol/openid-connect/revoke")
            .post(
                FormBody.Builder()
                    .add("client_id", BackendConfig.CLIENT_ID)
                    .add("token", refreshToken)
                    .add("token_type_hint", "refresh_token")
                    .build()
            )
            .build()
        plainClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }

    private object AuthInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            runBlocking { AuthManager.refreshIfNeeded() }
            val response = chain.proceed(authorize(chain.request()))
            if (response.code != 401 || AuthManager.currentToken == null) return response
            // Token abgelaufen oder widerrufen: einmal erneuern und wiederholen
            when (runBlocking { AuthManager.refreshIfNeeded(force = true) }) {
                Refresh.OK -> {}
                Refresh.REJECTED -> { AuthManager.expired(); return response }
                Refresh.UNREACHABLE -> return response // angemeldet bleiben, der nächste Versuch klappt vielleicht
            }
            response.close()
            val retry = chain.proceed(authorize(chain.request()))
            if (retry.code == 401) AuthManager.expired()
            return retry
        }

        private fun authorize(request: Request): Request = request.newBuilder().apply {
            AuthManager.currentToken?.let { header("Authorization", "Bearer $it") }
            BackendConfig.testPlayerId?.let { header("X-Player-Id", it) }
            // Backend lost Challenges passend zu Plattform und Build aus (Android kann nicht alle)
            header("X-App-Platform", "android")
            header("X-App-Version", BuildConfig.VERSION_CODE.toString())
            header("X-App-Features", AppFeatures.header)
        }.build()
    }
}
