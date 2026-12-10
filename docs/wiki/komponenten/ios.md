---
titel: iOS-App und Apple
stand: 2026-12-10
code:
  - Swift/Challengr/Challengr/Services/AuthSession.swift
  - Swift/Challengr/Challengr/Logic/ServerText.swift
  - scripts/upload-testflight.sh
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), docs/projekt/CHRONIK.md]
---

# iOS-App und Apple

Ordner `Swift/Challengr/`. SwiftUI, MapKit, SceneKit (3D-Figuren), Default Actor Isolation = MainActor.
Login über `Services/AuthSession.swift` (`API.data` hängt das Bearer-Token an, erneuert es, bei 401 zurück zum Login).
Stolperfallen: [App, Swift und Karte](../stolperfallen/app-swift.md), [Figuren und 3D](../stolperfallen/figuren-3d.md), [TestFlight](../stolperfallen/testflight.md).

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
