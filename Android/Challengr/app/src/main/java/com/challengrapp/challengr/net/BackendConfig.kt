package com.challengrapp.challengr.net

import com.challengrapp.challengr.BuildConfig
import java.util.Locale

/** Server und Keycloak – wie iOS `BackendConfig` und `KeycloakAuthService`. */
object BackendConfig {
    private const val LIVE_URL = "https://it220257.cloud.htl-leonding.ac.at"
    const val KEYCLOAK = "$LIVE_URL/auth/realms/challengr"

    private var baseUrl = LIVE_URL

    /** Nur Debug-Builds: Login am lokalen Test-Backend über den Header `X-Player-Id` (siehe `AuthManager.useTestPlayer`). */
    var testPlayerId: String? = null
        private set

    fun useTestBackend(playerId: String, port: Int) {
        if (!BuildConfig.DEBUG) return
        baseUrl = "http://10.0.2.2:$port" // der Rechner, auf dem der Emulator läuft
        testPlayerId = playerId
    }
    const val CLIENT_ID = "challengr-android"
    const val REDIRECT_URI = "com.challengrapp.challengr:/callback"
    /** offline_access: Refresh-Token bleibt auch nach Wochen gültig (sonst nach 30 min ohne App weg) */
    const val SCOPE = "openid profile email offline_access"

    /** App-Sprache für Keycloak-Login, Quiz-Fragen und Datenschutz (Server kennt de und en). */
    val language: String get() = if (Locale.getDefault().language == "en") "en" else "de"

    fun api(path: String) = "$baseUrl/${path.removePrefix("/")}"

    /** Datenschutzerklärung (öffentlich, ohne Login; liefert das Dashboard aus) */
    val privacyPolicyUrl: String
        get() = api(if (language == "en") "privacy.html" else "datenschutz.html")

    /** Wer verbunden ist, ergibt sich aus dem Login-Token (Authorization-Header), nicht aus der URL. */
    val gameWebSocketUrl: String
        get() = baseUrl.replaceFirst("http", "ws") + "/ws/game?lang=$language&ack=1" // ack: Die App bestätigt Ergebnisse, der Server liefert unbestätigte nach
}
