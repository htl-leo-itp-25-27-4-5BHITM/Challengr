# Android – aktueller Stand

Wird nach jedem Arbeitsschritt aktualisiert. Plan und Technik: `docs/projekt/Android-Roadmap.md` (Abschnitt 9 = erster Sprint).

**Stand:** 29.12.2026 – Konto löschen, Revanche, Ergebnis teilen, Töne, Profil mit Figuren-Auswahl, Rangliste, Aufgaben, Freunde, Sticker, Nachtkarte, Einstellungen, Melden und Blockieren, andere Spieler auf der Karte, Herausfordern (Friendly), Quiz-Show und alle Handy-Challenges außer Liegestütz und Foto gebaut (Schrei nur im Friendly, sonst Liga und Friendly). Dazu am Abend: Push, Sperr-Bildschirm, Trophy Road, Profil mit Zahlen und Figuren-Geschichten, Feedback per Mail und Release-Build mit R8. Projekt in `Android/Challengr`; der Abend-Stand liegt auf `feature/abend-29-12`, noch nicht in `main`.

## Läuft
- Projekt: Kotlin, Compose, Material 3, AGP 9.5.3, Gradle 9.6.0, compileSdk 37.1 (nötig für Compose-BOM 2026.12 und OkHttp 5.5), targetSdk 36, minSdk 26, `com.challengrapp.challengr`.
- `logic/ChallengeSeed.kt` + Länderliste bitgenau wie iOS; **Kreuztest grün** gegen 105 Battle-IDs (1–100 und Überlauf-Fälle bis `Long.MAX_VALUE`).
  Referenzwerte erzeugt `tools/seed-tabelle.sh` direkt aus `Swift/…/Logic/ChallengeSeed.swift` → `app/src/test/resources/seed-ios.csv`. Ändert sich der Seed auf iOS: Skript neu laufen lassen.
- Login: AppAuth mit PKCE, Scope mit `offline_access`, `ui_locales` (de/en), Client `challengr-android`, Redirect `com.challengrapp.challengr:/callback`
  (Keycloak akzeptiert ihn, Login-Formular kommt). Refresh-Token AES-GCM-verschlüsselt mit Schlüssel im Android Keystore → bleibt angemeldet.
- `net/Api.kt`: OkHttp mit Bearer, `X-App-Platform: android`, `X-App-Version` (versionCode), Token-Erneuerung 30 s vor Ablauf und einmal bei 401. Zurück zum Login nur, wenn Keycloak mit 400/401 ablehnt; bei Netz oder Störung bleibt man angemeldet. Gesperrtes Konto: `ui/BannedScreen.kt`.
- `net/GameSocket.kt`: `/ws/game?lang=…`, Ping alle 10 s, Neuverbindung 1–30 s, sofort wenn das Netz zurückkommt; bei Code 4001 (anderes Handy) erst wieder beim nächsten Öffnen; Nachrichten als `JsonObject`-Flow. Nur verbunden, solange die App offen ist (sonst gälte man am Server weiter als aktiv).
- Nach Login `POST /api/players` (Spieler-ID je Keycloak-`sub` gemerkt), Lade-Screen beim stillen Wiederanmelden, Onboarding (3 Seiten + Datenschutz/Alter ab 14) einmal pro Gerät.
- Karte: MapLibre 13.8 mit `ToonMapStyle.json` aus den Assets, Neigung 55°, nur Drehen/Zoomen (Zoom 14–18), Spieler mittig, eigene Figur (1. Bild aus `mapsheet_*.png`) am Standort, Position bei jeder Änderung per `PUT /api/players/{id}`.
- Andere Spieler (26.12.): animierte Figuren als Compose-Schicht über der Karte (`map/PlayerPins.kt`), Rangfarbe, 200-m-Kreis, Laden alle 4 s und nach `player-position-updated`;
  am selben Fleck aufgefächert, ab 6 Figur mit Zahl und Liste (`logic/MapSpots.kt`).
- Herausfordern (26.12.): Popup → Friendly-Auswahl → Anfrage, Annehmen/Ablehnen/Abbrechen, Aufgeben, Ergebnis, Wiederherstellen nach Neuverbinden. Ablauf in `battle/BattleController.kt` (mit Tests).
  Spielbar: Reaktions-Test, Zeitgefühl, Mutproben (nur unter Freunden). Alles andere wird nicht angeboten; kommt so eine Anfrage, geht nur „Ablehnen“ (`BattleScreen.UNSUPPORTED`).
- Quiz-Show (26.12.): Liga („Liga · Quiz-Show“ im Spieler-Popup, mit Tageslimit-Zeile) und Friendly (oberste Zeile im Friendly-Blatt). Studio mit beiden Figuren aus den Karten-Sprites (kein 3D), Countdown, vier Antworten, Auflösung mit „Du“/Gegner, „Frage melden“, Endstand im Ergebnis.
  Zustand und Regeln in `battle/QuizShow.kt` (mit Tests), Bildschirm in `battle/QuizShowView.kt`. Nach einem Verbindungsabbruch kommt die Frage mit Restzeit neu und die eigene Antwort geht nochmal raus (doppelt zählt sie am Server nicht).
- Sprint, Kompass, Länder-Kompass, Schütteln (27.12.): `battle/SensorChallenges.kt` (Bildschirme), `battle/MotionSensors.kt` (Sensoren), `logic/SensorRules.kt` (Regeln, mit Tests). Liga Real-Life steht im Spieler-Popup.
- Melden, Blockieren, Einstellungen (28.12.): `ui/PlayerSafety.kt` (Menü „⋮“, Nachfrage, Melde-Blatt), `ui/SettingsScreen.kt`, `net/SafetyApi.kt`. Abmelden liegt jetzt in den Einstellungen.
- Konto löschen (29.12.): `AuthManager.deleteAccount`, Nachfrage in `ui/SettingsScreen.kt`.
- Revanche und Teilen (29.12.): `battle/Rematch.kt`, `battle/RematchBar.kt`, `battle/ResultShare.kt` (PNG 1080 × 1350 im Cache, Weitergabe über `FileProvider`).
- Töne und Musik (29.12.): `sound/Sounds.kt`, `battle/BattleSounds.kt`.
- Profil, Figuren, Name, Rangliste (29.12.): `ui/ProfileScreen.kt`, `ui/LeaderboardScreen.kt`, `net/ProfileApi.kt`. Große Figurenbilder: `drawable-nodpi/figure_*.webp`, aus dem iOS-Katalog.
- Emotes auf der Karte (29.12.): `battle/Emotes.kt`.
- Nachtkarte (29.12.): `logic/SkyCycle.kt`, `map/ToonMapNight.kt`. Zum Ansehen im Debug-Build `--es nacht 1` beim Start mitgeben (0 = Tag, nur mit `testspieler`).
- Aufgaben und Events (29.12.): `ui/QuestsScreen.kt`, `net/QuestApi.kt`. Freunde und Geschenke: `ui/FriendsScreen.kt`, `net/FriendsApi.kt`.
- Sticker (29.12.): `logic/Stickers.kt`, `ui/StickerScreen.kt`, `ui/StickerImage.kt`, `battle/EmoteRow.kt`. Kopfgeld, goldener Rahmen, Stufe: `map/PlayerPins.kt`, `logic/CharacterTier.kt`.
- Hotspots mit Check-in (29.12.): `map/Hotspots.kt`, `logic/HotspotRules.kt`, `net/HotspotApi.kt`.
- Push (29.12.): `push/Push.kt`, `logic/PushText.kt`. `google-services.json` liegt außerhalb des Repos (in `.gitignore`), ohne die Datei baut die App ohne Push. Die App baut die Mitteilung selbst aus `title_key`/`body_key`.
- Profil und Figuren (29.12.): `ui/TrophyRoadScreen.kt`, `ui/ProfileStatsSection.kt`, `ui/PlayerSheets.kt`, `logic/CharacterLore.kt`. Ankündigungen und neue Figur: `net/NewsApi.kt`.
- Release (29.12.): R8 verkleinert (AAB 32 MB). Signierung und `versionCode` von außen, siehe Skill `android-release`.
- Texte Deutsch (Standard) und Englisch, übernommen aus dem iOS-Katalog („iPhone“ → „Handy“).

## Offen / als Nächstes
- **Basti:** Login im Emulator einmal durchspielen (siehe unten): Login → Spieler angelegt → Onboarding → Karte mit Figur. App schließen, neu öffnen → ohne Login wieder auf der Karte.
- Abmelden löscht nur die Tokens in der App und widerruft das Refresh-Token; die Keycloak-Sitzung im Browser bleibt (nächster Login ohne Passwort). Für Kontowechsel später End-Session über AppAuth.
- Rest Phase 2 (Karte): Kompass, Münz-Menü, Zoomgrenzen in Metern abgleichen.
- Push am echten Gerät testen, Upload-Schlüssel anlegen (Basti). Emulator-Prüfung des Abend-Stands und erster CI-Lauf: Ergebnis offen.

## So testet man
- Bauen und Tests: in `Android/Challengr` `./gradlew :app:assembleDebug :app:testDebugUnitTest` (JDK 25 systemweit reicht).
- Emulator `Pixel_10` (Android 37.1): `~/Library/Android/sdk/emulator/emulator -avd Pixel_10 &`, dann
  `~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`.
  Standort setzen: `adb emu geo fix 14.2858 48.3069` (Linz, Länge zuerst).
- **Ohne Login gegen das lokale Test-Backend** (nur Debug-Build, Backend aus `TestHarness`, Port 8080 oder mit `--es testport 8085`):
  `adb shell am start -n com.challengrapp.challengr/.MainActivity --es testspieler audit-1 --es testname Basti`.
  Fehlt die eigene Figur, `geo fix` nach dem Start wiederholen. Gegner steuern: `node TestHarness/opponent.mjs`.
- Zwei Spieler: zweiter Emulator `Pixel_10_B` (Kopie der Konfiguration, Datenpartition 4 GB, weil der Platz für 12 GB fehlt),
  Geräte mit `adb -s emulator-5554 …` bzw. `adb -s emulator-5556 …` ansprechen; Standort Spieler 2 z. B. `geo fix 14.2868 48.3074` (~100 m daneben).
- Beim ersten Login fragt Chrome im Emulator nach einem Konto → „Stay signed out“.

## Bekannte Probleme
- Login am Gerät noch ungetestet.
