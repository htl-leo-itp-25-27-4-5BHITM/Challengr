# Android – aktueller Stand

Wird nach jedem Arbeitsschritt aktualisiert. Plan und Technik: `docs/projekt/Android-Roadmap.md` (Abschnitt 9 = erster Sprint).

**Stand:** 10.12.2026 – erster Sprint gebaut, Login-Test am Gerät steht noch aus. Branch `feature/android`, Projekt in `Android/Challengr`.

## Läuft
- Projekt: Kotlin, Compose, Material 3, AGP 9.5.3, Gradle 9.6.0, compileSdk 37.1 (nötig für Compose-BOM 2026.12 und OkHttp 5.5), targetSdk 36, minSdk 26, `com.challengrapp.challengr`.
- `logic/ChallengeSeed.kt` + Länderliste bitgenau wie iOS; **Kreuztest grün** gegen 105 Battle-IDs (1–100 und Überlauf-Fälle bis `Long.MAX_VALUE`).
  Referenzwerte erzeugt `tools/seed-tabelle.sh` direkt aus `Swift/…/Logic/ChallengeSeed.swift` → `app/src/test/resources/seed-ios.csv`. Ändert sich der Seed auf iOS: Skript neu laufen lassen.
- Login: AppAuth mit PKCE, Scope mit `offline_access`, `ui_locales` (de/en), Client `challengr-android`, Redirect `com.challengrapp.challengr:/callback`
  (Keycloak akzeptiert ihn, Login-Formular kommt). Refresh-Token AES-GCM-verschlüsselt mit Schlüssel im Android Keystore → bleibt angemeldet.
- `net/Api.kt`: OkHttp mit Bearer, `X-App-Platform: android`, `X-App-Version` (versionCode), Token-Erneuerung 30 s vor Ablauf und einmal bei 401, sonst zurück zum Login.
- `net/GameSocket.kt`: `/ws/game?lang=…`, Ping alle 10 s, Neuverbindung 1–30 s; Nachrichten als `JsonObject`-Flow (noch niemand hört zu).
- Nach Login `POST /api/players` (Spieler-ID je Keycloak-`sub` gemerkt), Lade-Screen beim stillen Wiederanmelden, Onboarding (3 Seiten + Datenschutz/Alter ab 14) einmal pro Gerät.
- Karte: MapLibre 13.8 mit `ToonMapStyle.json` aus den Assets, Neigung 55°, nur Drehen/Zoomen (Zoom 14–18), Spieler mittig, eigene Figur (1. Bild aus `mapsheet_*.png`) am Standort, Position bei jeder Änderung per `PUT /api/players/{id}`.
- Texte Deutsch (Standard) und Englisch, übernommen aus dem iOS-Katalog („iPhone“ → „Handy“).

## Offen / als Nächstes
- **Basti:** Login im Emulator einmal durchspielen (siehe unten): Login → Spieler angelegt → Onboarding → Karte mit Figur. App schließen, neu öffnen → ohne Login wieder auf der Karte.
- Abmelden löscht nur die Tokens in der App und widerruft das Refresh-Token; die Keycloak-Sitzung im Browser bleibt (nächster Login ohne Passwort). Für Kontowechsel später End-Session über AppAuth.
- Phase 2 (Karte): Figur-Animation (16 Bilder), andere Spieler (`/api/players/nearby`), Hotspots mit Check-in, Kompass, Tag/Nacht, Münz-Menü, Rückfall bei nicht erreichbarem Kartenserver (`ToonMapHealth`), Zoomgrenzen in Metern abgleichen.
- Push: Firebase (`google-services.json` liegt außerhalb des Repos, ist in `.gitignore`), `FirebaseMessagingService` baut Benachrichtigung aus `title_key`/`body_key`.

## So testet man
- Bauen und Tests: in `Android/Challengr` `./gradlew :app:assembleDebug :app:testDebugUnitTest` (JDK 25 systemweit reicht).
- Emulator `Pixel_10` (Android 37.1): `~/Library/Android/sdk/emulator/emulator -avd Pixel_10 &`, dann
  `~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`.
  Standort setzen: `adb emu geo fix 14.2858 48.3069` (Linz, Länge zuerst).
- Zwei Spieler: zweiter Emulator `Pixel_10_B` (Kopie der Konfiguration, Datenpartition 4 GB, weil der Platz für 12 GB fehlt),
  Geräte mit `adb -s emulator-5554 …` bzw. `adb -s emulator-5556 …` ansprechen; Standort Spieler 2 z. B. `geo fix 14.2868 48.3074` (~100 m daneben).
- Beim ersten Login fragt Chrome im Emulator nach einem Konto → „Stay signed out“.

## Bekannte Probleme
- Login-Bildschirm: Statusleiste (Uhrzeit, Symbole) dunkel auf dunklem Rot, kaum lesbar (Emulator-Screenshot 10.12.). Login am Gerät noch ungetestet.
