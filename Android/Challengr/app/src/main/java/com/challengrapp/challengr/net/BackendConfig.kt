package com.challengrapp.challengr.net

import java.util.Locale

/** Server und Keycloak – wie iOS `BackendConfig` und `KeycloakAuthService`. */
object BackendConfig {
    const val BASE_URL = "https://it220257.cloud.htl-leonding.ac.at"
    const val KEYCLOAK = "$BASE_URL/auth/realms/challengr"
    const val CLIENT_ID = "challengr-android"
    const val REDIRECT_URI = "com.challengrapp.challengr:/callback"
    /** offline_access: Refresh-Token bleibt auch nach Wochen gültig (sonst nach 30 min ohne App weg) */
    const val SCOPE = "openid profile email offline_access"

    /** App-Sprache für Keycloak-Login, Quiz-Fragen und Datenschutz (Server kennt de und en). */
    val language: String get() = if (Locale.getDefault().language == "en") "en" else "de"

    fun api(path: String) = "$BASE_URL/${path.removePrefix("/")}"

    /** Datenschutzerklärung (öffentlich, ohne Login; liefert das Dashboard aus) */
    val privacyPolicyUrl: String
        get() = api(if (language == "en") "privacy.html" else "datenschutz.html")

    /** Wer verbunden ist, ergibt sich aus dem Login-Token (Authorization-Header), nicht aus der URL. */
    val gameWebSocketUrl: String
        get() = BASE_URL.replaceFirst("https", "wss") + "/ws/game?lang=$language"
}
