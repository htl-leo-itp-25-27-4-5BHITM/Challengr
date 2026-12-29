---
titel: iOS-App und Apple
stand: 2026-12-29 20:12
code:
  - Swift/Challengr/Challengr/Services/AuthSession.swift
  - Swift/Challengr/Challengr/Views/SettingsView.swift
  - Swift/Challengr/Challengr/Services/SoundManager.swift
  - Swift/Challengr/Challengr/Services/NotificationManager.swift
  - Swift/Challengr/Challengr/WebSocket/GameSocketService.swift
  - Swift/Challengr/Challengr/Logic/ServerText.swift
  - scripts/upload-testflight.sh
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), docs/projekt/CHRONIK.md]
---

# iOS-App und Apple

Ordner `Swift/Challengr/`. SwiftUI, MapKit, SceneKit (3D-Figuren), Default Actor Isolation = MainActor.
Login über `Services/AuthSession.swift` (`API.data` hängt das Bearer-Token an, erneuert es, bei abgelehntem Login zurück zum Login)
und die Header `X-App-Platform`, `X-App-Version` und `X-App-Features` ([was die App kann](../systeme/real-life-challenges.md#was-eine-app-kann-x-app-features)).
Läuft ab **iOS 17.6** (App-Targets, `IPHONEOS_DEPLOYMENT_TARGET` in `project.pbxproj`). Spielregeln der App: [Battle-Ablauf](../systeme/battle-ablauf.md),
[Real-Life-Challenges](../systeme/real-life-challenges.md), [Karte](../systeme/karte.md), [Freunde](../systeme/freunde.md).
Aussehen (Knöpfe, Schrift, Ecken): [Design-Regeln](design-ios.md).
Seit 29.12. im Code (kommt mit dem nächsten Build, nicht am Bildschirm geprüft):
- WENN die Token-Erneuerung an Netz oder Störung scheitert, DANN bleibt man angemeldet. Nur 400 und 401 von Keycloak melden ab. Ein Start ohne Netz versucht es weiter.
- WENN der Server „banned“ meldet, DANN zeigt `Views/BannedView.swift` Ende und Grund, mit Abmelden und Konto löschen. Sie fragt jede Minute nach.
- WENN der WebSocket mit 4001 schließt (Konto auf anderem Handy), DANN Hinweis statt Neuverbinden, bis die App wieder aktiv wird.

Stolperfallen: [App, Swift und Karte](../stolperfallen/app-swift.md), [Figuren und 3D](../stolperfallen/figuren-3d.md), [TestFlight](../stolperfallen/testflight.md).

## Einstellungen, Sounds, Benachrichtigungen

- **Einstellungen** (`Views/SettingsView.swift`): Schalter für Sounds (`isSoundEnabled`), Musik, Toon-Karte, Benachrichtigungen (`notificationsEnabled`)
  und Sichtbarkeit ([Karte](../systeme/karte.md)); Knopf **„Abmelden“** ruft `auth.logout()`.
- **Sounds** (`Services/SoundManager.swift`, `enum SoundEffect` Z. 10): Klick, Anfrage gesendet/erhalten/angenommen, abgelehnt/abgebrochen/abgelaufen,
  Battle-Start, Countdown, Sieg, Niederlage, Kauf (und Fehlkauf), Geschenk senden/öffnen, Freundschaftsanfrage/-annahme. Aus = alle Effekte stumm. Während das Mikrofon misst, spielt nichts.
- **Lokale Benachrichtigungen** (`Services/NotificationManager.swift`): `notifyIfInBackground` zeigt nur, wenn die App nicht aktiv ist und der Schalter an ist;
  `beginBackgroundWindow` hält die Verbindung die ~30 s offen, die iOS nach dem Verlassen erlaubt. Danach kommen Anfragen nur noch per Push
  ([Backend → Push](backend.md#push)) oder beim nächsten Öffnen.
- **WebSocket** (`WebSocket/GameSocketService.swift`): bei Abbruch neu verbinden mit wachsender Wartezeit 1, 2, 4 … höchstens 30 s (Z. 200–215);
  Nachrichten ohne Verbindung landen in `pendingMessages` (Z. 18) und werden nach dem Verbinden gesendet (Z. 161).

## Bundle-IDs

Release **`com.challengrapp.challengr`** (Commits `1a98552`, `892b3a0`), Debug bleibt `at.htl.leonding.challengr.binder`.

## Apple

- Apple Developer Program (Individual, Sebastian Lehner), **Team-ID `9CK2N38H9M`**, Verlängerung 13.10.2027 (Auto-Renew an).
- App Store Connect: App „Challengr“, SKU `challengr-ios`.
- TestFlight-Gruppen: intern **„Team“**, extern **„Schule“**. Testinformationen inkl. `applereview`-Login ausgefüllt.
  Öffentlicher Link aktiv, Schüler spielen. Handgriffe: `docs/audit/TESTFLIGHT_ANLEITUNG.md`.
- Aktueller Build: siehe [Überblick](../ueberblick.md). Text für „Was soll getestet werden?“: `docs/TESTFLIGHT_TESTER_TEXT.md`. Frühere Builds: `docs/projekt/CHRONIK.md`.
- TestFlight-Builds laufen nach 90 Tagen ab (`node scripts/pruefen.mjs` zeigt das Datum) → vorher neu hochladen und der Gruppe „Schule“ zuweisen.
- App-Store-Connect-API-Schlüssel (.p8) für das Dashboard-Feedback: siehe [Deployment](deployment.md).

## Update-Regel

Nur-Server-Änderungen (Backend/Dashboard, neue Fragen) → `deploy-cloud.sh`, sofort live, keine Apple-Prüfung.
App-Änderungen → `upload-testflight.sh`; intern sofort verfügbar, extern Build der Gruppe „Schule“ zuweisen
(gleiche Version 1.0 → meist ohne volle Prüfung). Neue Challenges oder Nachrichtentypen: erst App, dann Backend ([TestFlight](../stolperfallen/testflight.md)); neue Figuren, Skins und Sticker: erst Backend, dann App ([Sticker und Skins](../stolperfallen/sticker-skins.md)).
Befehle: [Befehle](../befehle.md).
