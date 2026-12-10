---
titel: Stolperfallen: Repo, Projektordner und Claude
stand: 2026-12-10
code: []
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: Repo, Projektordner und Claude

- **„Swift Kopie“ gibt es nicht mehr** (gelöscht am 13.10., in der Git-Historie bis `8ea2877`). Zum Testen mit
  zwei Geräten: TestFlight oder zwei Simulatoren mit verschiedenen Konten.
- **Nicht committen:** `…/xcuserdata/…/UserInterfaceState.xcuserstate`.
- **Projektordner nicht in iCloud:** Er lag früher auf dem iCloud-Desktop; bei vollem Speicher hat macOS Dateien
  ausgelagert und `.git/index` verloren. Jetzt unter `~/Developer/ChallengrProjekt`. Speicher frei halten.
- **Claude-Sicherheitsgrenzen:** Passwörter in Webformulare eintippen, Secrets/Schlüsselbund schreiben und
  Keycloak-Konto-Einstellungen ändern und **Schreiben in die Live-Datenbank** blockiert das Sicherheitssystem → dafür Befehle/Skripte
  vorbereiten, die der Nutzer selbst ausführt. Lesen (psql select, kubectl logs) geht.
