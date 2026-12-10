---
titel: Stolperfallen: TestFlight und Build
stand: 2026-12-10
code:
  - scripts/upload-testflight.sh
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: TestFlight und Build

Bundle-IDs, Apple-Konto und TestFlight-Gruppen: [iOS](../komponenten/ios.md).

- **TestFlight-Upload scheitert mit `exportArchive Failed to Use Accounts`:** Die Apple-Anmeldung in Xcode ist abgelaufen (so am 13.–15.11.). Der Nutzer meldet sich in Xcode → Settings → Apple Accounts neu an; danach das Skript erneut starten. Ein schon gebautes Archiv lässt sich ohne Neubau hochladen (`xcodebuild -exportArchive -archivePath … -exportOptionsPlist … -allowProvisioningUpdates`) oder in Xcode über Organizer → Distribute App. Die Liste `DVTDeveloperAccountManagerAppleIDLists` (`defaults read com.apple.dt.Xcode`) war auch bei gültiger Anmeldung leer – nicht als Prüfung verwenden. Das Skript-Ende nicht durch `tail`/`grep` leiten, sonst geht der Fehlercode verloren.
- **Neue Challenges oder Nachrichtentypen:** erst den Build hochladen und der Gruppe zuweisen, das Backend erst deployen, wenn die meisten Tester aktualisiert haben – alte App-Versionen kennen sie nicht (24.10.: der Länder-Kompass öffnete dort den alten Kompass, Reaktion/Zeitgefühl das Friendly-Fenster).
