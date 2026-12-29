---
titel: Android-App
stand: 2026-12-29 20:22
code:
  - Android/Challengr/app/build.gradle.kts
  - .github/workflows/ci.yaml
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/auth/AuthManager.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/net/GameSocket.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/push/Push.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/BattleController.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/QuizShow.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/ResultShare.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/SensorChallenges.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/logic/BattleMode.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/map/Hotspots.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/sound/Sounds.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/ui/PlayerSafety.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/ui/ProfileScreen.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/ui/SettingsScreen.kt
  - Backend/challengrbackend/src/main/java/control/FcmClient.java
quellen: [docs/projekt/Android-Stand.md, docs/projekt/Android-Roadmap.md, docs/PROJEKT_STAND.md (bis 10.12.)]
---

# Android-App

Ordner `Android/Challengr`. Alles liegt in `main`. Ausführlich: `docs/projekt/Android-Stand.md` (Stand, Testen),
`docs/projekt/Android-Roadmap.md` (Plan und Technik). Diese Seite fasst nur zusammen.

- **Erster Sprint gebaut (10.12.):** Login (AppAuth/PKCE gegen Keycloak-Client `challengr-android`), HTTP + WebSocket, Spieler anlegen,
  Onboarding, Cartoon-Karte (MapLibre) mit eigener Figur, Seed-Kreuztest grün.
- **Andere Spieler und Herausfordern (26.12.):** Figuren in der Nähe, Friendly mit Reaktions-Test, Zeitgefühl und Mutproben (nur Freunde), Ergebnis. Regeln wie [Karte](../systeme/karte.md) und [Battle-Ablauf](../systeme/battle-ablauf.md).
  Ein Battle beginnt erst mit der Bestätigung vom Server. WENN eine Challenge auf Android fehlt (Liegestütz, Foto), DANN wird sie nicht angeboten und lässt sich nur ablehnen. Neue Challenge: `BattleScreen` und `AppFeatures` ergänzen.
- **Quiz-Show (26.12.):** Liga und Friendly, Regeln wie [Quiz-Show](../systeme/quiz-show.md). Figuren sind die Karten-Sprites, kein 3D. WENN dieselbe Frage nochmal kommt (Verbindung war weg), DANN schickt die App ihre Antwort erneut, außer der Server hat sie schon (`ownAnswer`).
- **Sprint, Kompass, Länder-Kompass, Schütteln und Liga Real-Life (27.12.):** Messung und Zeiten wie [Real-Life-Challenges](../systeme/real-life-challenges.md). Code: `battle/SensorChallenges.kt`, Regeln mit Tests in `logic/SensorRules.kt`.
  WENN das Handy keinen Magnetfeld-Sensor hat, DANN fehlen beide Kompass-Challenges in der Auswahl und in `X-App-Features`. Der Server lost sie dann auch in der Liga nicht aus (live seit 29.12.).
- **Server-Vorarbeit live seit 10.12.** (PR #175 `ab25f71`, #176): Header `X-App-Platform`/`X-App-Version`, Liga Real-Life ohne Schrei/Liegestütz/Foto bei Android,
  Seiten `/konto-loeschen.html` + `/delete-account.html`, Push über FCM ([Backend](backend.md)).
- **Keycloak-Client `challengr-android`** (laut Basti am 10.12. angelegt): Client authentication aus, Standard flow an, Direct access grants aus,
  Redirect `com.challengrapp.challengr:/callback`, PKCE S256.
- **Firebase-Projekt** `challengr-e9de8`, Dienstkonto-Schlüssel im Schlüsselbund „Challengr Firebase Dienstkonto“.
- **Google Play:** Entwicklerkonto als Organisation Arachne Web e.U. (D-U-N-S 303259306) mit challengrapp.official@gmail.com angelegt (damit keine 12-Tester-Pflicht).
- **Sichtbarkeit und Alter ab 14 (23.12.):** Auswahl im Onboarding und einmalige Frage wie auf iOS ([Karte](../systeme/karte.md)).
- **Einstellungen, Melden und Blockieren (28.12.):** Zahnrad auf der Karte → Sichtbarkeit ändern (gilt sofort), blockierte Spieler freigeben, Abmelden. Im Spieler-Popup „⋮“ → Melden oder Blockieren, Regeln wie [Sicherheit](sicherheit.md) (B2).
  WENN während des Meldens eine Anfrage kommt, DANN bleibt das Blatt offen (sonst wäre der Text weg); erst ein laufendes Battle schließt es.
- **Konto löschen (29.12.):** Einstellungen ganz unten, mit Nachfrage; danach Login-Bildschirm. WENN während des Löschens eine Anfrage die Einstellungen schließt, DANN läuft es trotzdem zu Ende und meldet ab.
- **Revanche und Ergebnis teilen (29.12.):** Regeln wie auf dem iPhone ([Battle-Ablauf](../systeme/battle-ablauf.md#revanche-seit-2712-android-seit-2912)), Ablauf mit Tests in `BattleController`/`battle/Rematch.kt`. Das Bild zeichnet `battle/ResultShare.kt`, ohne Namen des Gegners.
- **Töne und Musik (29.12.):** `sound/Sounds.kt`, Dateien wie iOS in `res/raw`; welcher Ton wann kommt, steht in `battle/BattleSounds.kt`. Zwei Schalter in den Einstellungen. WENN schon Musik einer anderen App läuft, DANN startet die eigene nicht.
- **Profil und Rangliste (29.12.):** Tipp auf den Namen → Profil (Figur wählen, Name ändern), 🏆 → Rangliste (Top 10, Freunde).
- **Emotes und Sticker (29.12.):** eigene Sticker und Emojis im Spieler-Popup und im Battle (💬 oben links), Regeln wie [Sticker](../systeme/sticker.md). WENN ein Sticker verschickt wird, DANN zählt die App erst nach der Antwort `sticker-stock` herunter. WENN die App einen Sticker nicht kennt, DANN zeigt sie das Ersatz-Emoji. Album und Paket: Profil → „Sticker-Album“. Seltene bewegen sich ab Android 9.
- **Schrei-Challenge (29.12., nur Friendly):** `battle/Microphone.kt`, Regeln in `logic/SensorRules.kt` (`LoudnessScore`). Fragt beim Erklär-Bildschirm nach dem Mikrofon; solange die Frage offen ist, steht die Uhr. WENN die Erlaubnis fehlt, DANN zählt −60 dB (Anzeige 0).
- **QR-Code für Freunde (29.12.):** `ui/FriendQr.kt`, `logic/FriendInvite.kt`, gleiches Format wie iOS. Den Scanner stellt Google Play; lässt er sich nicht öffnen, kommt eine Meldung. Die Zurück-Taste meldet der Scanner als internen Fehler (13), nicht als Abbruch.
- **Aufgaben und Freunde (29.12.):** 📋 und 👥 auf der Karte, rote Zahl für Abholbares bzw. Anfragen und Geschenke. Regeln wie [Aufgaben](../systeme/aufgaben-events.md) und [Freunde](../systeme/freunde.md). Neue Aufgabe am Server: Übersetzung in `ServerText` ergänzen (`QuestsTest` prüft das).
- **Üben (29.12.):** 🥊 auf der Karte, Quiz-Show oder Handy-Challenge gegen den Trainings-Dummy; „Nochmal“ statt Revanche. Code: `logic/PracticeBot.kt`, `PracticeCard`.
- **Erzfeind (29.12.):** Flamme am Pin, Bilanz im Popup, Meldung beim Näherkommen, Regeln wie [Erzfeind](../systeme/erzfeind.md). Code: `net/NemesisApi.kt`, `map/MapScreen.kt`. Tipp auf die Meldung öffnet (anders als am iPhone) nichts.
- **Nachtkarte (29.12.):** Farben nach dem Sonnenstand, nur Optik. Neue Farbe in `ToonMapStyle.json`: auch in `map/ToonMapNight.kt` eintragen (`MapNightTest` prüft das).
- **Hotspots (29.12.):** Orte auf der Karte mit Check-in, Regeln wie [Karte](../systeme/karte.md) und [Aufgaben](../systeme/aufgaben-events.md). Code: `map/Hotspots.kt`, `logic/HotspotRules.kt` (mit Tests), `net/HotspotApi.kt`. Neu geladen wird nach 2 min, 400 m oder Mitternacht (Wien).
- **Push (29.12.):** `push/Push.kt` über Firebase, Schalter in den Einstellungen; ohne `google-services.json` baut die App ohne Push. Am Gerät ungetestet.
- **Anmeldung und Verbindung (29.12.):** Störungen melden nicht ab (nur 400/401). Sperr-Bildschirm mit Ende und Grund. Messwert und Anfrage überstehen Abbrüche; bei Code 4001 Hinweis statt Neuverbinden ([Battle-Ablauf](../systeme/battle-ablauf.md#verbindung-weg-oder-zweites-handy)).
- **Karte und Start (29.12.):** Hinweise bei fehlendem oder ungenauem Standort und fehlender Karte. Onboarding gilt je Spieler; die Karte öffnet erst, wenn die Sichtbarkeit geklärt ist. Ankündigungen aus dem Dashboard, neue Figuren, Freund aus dem Spieler-Popup.
- **Profil und Figuren (29.12.):** Belohnungen im Ergebnis, Trophy Road, Zahlen, Trophäenverlauf als Diagramm (`ui/TrophyChart.kt`, ein Punkt pro Tag), Badges und letzte Battles, Steckbriefe und Geschichten der Figuren, Rahmengeschichte, Freundesprofil mit Melden/Blockieren, Rivalen-Duell und Spruch der Sieger-Figur.
- **Feedback (29.12.):** Einstellungen → Mail ans Team, mit App-Version und Handy-Modell im Text.
- **Release (29.12.):** R8 (AAB 32 MB). Upload-Schlüssel und `versionCode` kommen von außen (Skill `android-release`); den Schlüssel gibt es noch nicht.
- **CI (29.12.):** Job „Android (Kotlin)“ in `.github/workflows/ci.yaml` (Build, Unit-Tests, Lint). Läuft bei jedem Pull Request, grün.

Offen: [Offene Punkte](../offene-punkte.md), Abschnitt Android.
