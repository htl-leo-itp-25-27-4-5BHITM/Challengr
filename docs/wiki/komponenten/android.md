---
titel: Android-App
stand: 2026-12-28 14:30
code:
  - Android/Challengr/app/build.gradle.kts
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/BattleController.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/QuizShow.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/SensorChallenges.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/logic/BattleMode.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/ui/PlayerSafety.kt
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/ui/SettingsScreen.kt
  - Backend/challengrbackend/src/main/java/control/FcmClient.java
quellen: [docs/projekt/Android-Stand.md, docs/projekt/Android-Roadmap.md, docs/PROJEKT_STAND.md (bis 10.12.)]
---

# Android-App

Ordner `Android/Challengr`, alles auf `main`. Ausführlich: `docs/projekt/Android-Stand.md` (Stand, Testen),
`docs/projekt/Android-Roadmap.md` (Plan und Technik). Diese Seite fasst nur zusammen.

- **Erster Sprint gebaut (10.12.):** Login (AppAuth/PKCE gegen Keycloak-Client `challengr-android`), HTTP + WebSocket, Spieler anlegen,
  Onboarding, Cartoon-Karte (MapLibre) mit eigener Figur, Seed-Kreuztest grün.
- **Andere Spieler und Herausfordern (26.12.):** Figuren in der Nähe, Friendly mit Reaktions-Test, Zeitgefühl und Mutproben (nur Freunde), Ergebnis. Regeln wie [Karte](../systeme/karte.md) und [Battle-Ablauf](../systeme/battle-ablauf.md).
  Ein Battle beginnt erst mit der Bestätigung vom Server. WENN eine Challenge auf Android fehlt (Schrei, Liegestütz, Foto), DANN wird sie nicht angeboten und lässt sich nur ablehnen. Neue Challenge: `BattleScreen` und `AppFeatures` ergänzen.
- **Quiz-Show (26.12.):** Liga und Friendly, Regeln wie [Quiz-Show](../systeme/quiz-show.md). Figuren sind die Karten-Sprites, kein 3D. WENN dieselbe Frage nochmal kommt (Verbindung war weg), DANN schickt die App ihre Antwort erneut.
- **Sprint, Kompass, Länder-Kompass, Schütteln und Liga Real-Life (27.12.):** Messung und Zeiten wie [Real-Life-Challenges](../systeme/real-life-challenges.md). Code: `battle/SensorChallenges.kt`, Regeln mit Tests in `logic/SensorRules.kt`.
  WENN das Handy keinen Magnetfeld-Sensor hat, DANN fehlen beide Kompass-Challenges in der Auswahl und in `X-App-Features`. Der Server lost sie in der Liga trotzdem aus ([Offene Punkte](../offene-punkte.md)).
- **Server-Vorarbeit live seit 10.12.** (PR #175 `ab25f71`, #176): Header `X-App-Platform`/`X-App-Version`, Liga Real-Life ohne Schrei/Liegestütz/Foto bei Android,
  Seiten `/konto-loeschen.html` + `/delete-account.html`, Push über FCM ([Backend](backend.md)).
- **Keycloak-Client `challengr-android`** (laut Basti am 10.12. angelegt): Client authentication aus, Standard flow an, Direct access grants aus,
  Redirect `com.challengrapp.challengr:/callback`, PKCE S256.
- **Firebase-Projekt** `challengr-e9de8`, Dienstkonto-Schlüssel im Schlüsselbund „Challengr Firebase Dienstkonto“.
- **Google Play:** Entwicklerkonto als Organisation Arachne Web e.U. (D-U-N-S 303259306) mit challengrapp.official@gmail.com angelegt (damit keine 12-Tester-Pflicht).
- **Sichtbarkeit und Alter ab 14 (23.12.):** Auswahl im Onboarding und einmalige Frage wie auf iOS ([Karte](../systeme/karte.md)).
- **Einstellungen, Melden und Blockieren (28.12.):** Zahnrad auf der Karte → Sichtbarkeit ändern (gilt sofort), blockierte Spieler freigeben, Abmelden. Im Spieler-Popup „⋮“ → Melden oder Blockieren, Regeln wie [Sicherheit](sicherheit.md) (B2).
  WENN während des Meldens eine Anfrage kommt, DANN bleibt das Blatt offen (sonst wäre der Text weg); erst ein laufendes Battle schließt es.
  Konto löschen fehlt noch in den Einstellungen, das Onboarding verspricht es aber.

Offen: [Offene Punkte](../offene-punkte.md), Abschnitt Android.
