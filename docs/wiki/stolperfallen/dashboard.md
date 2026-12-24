---
titel: Stolperfallen: Dashboard
stand: 2026-12-24 23:18
code:
  - Dashboard/package-lock.json
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: Dashboard

- **Dashboard:** CSS-Klasse `error` ist global (roter Kasten) – nicht für Status-Punkte verwenden; bei mehreren gleichzeitigen HTTP-Antworten `markForCheck()` statt `detectChanges()` (sonst NG0100). `package-lock.json` muss zu npm im Build-Container (node:20) passen – nach `npm install` ggf. per `docker run … node:20-alpine npm install --package-lock-only` neu erzeugen.
- **Ohne Zone.js:** Nach `await` oder in Antworten vom Server `markForCheck()` aufrufen, sonst bleibt die Anzeige stehen.
- **Vorrendern:** Beim Build gibt es kein Login. Der `AuthInterceptor` lädt dort nichts, sonst stünden Fehlermeldungen im ausgelieferten HTML.
- **Alle Seiten fotografieren und durchklicken:** `TestHarness/shots_dashboard/shoot.mjs <Ordner> [Seiten]` (3 Breiten, Dialoge, Serverfehler, Messwerte) und `klick.mjs`, beide brauchen `puppeteer-core`, das Dashboard auf 4300 und ein Test-Backend auf 8090. `klick.mjs` ändert Daten, nie gegen den Live-Server.
- **Test-Hilfen fürs Dashboard** (nur TestHarness): `TestHarness/harness-extras/` enthält erfundene Spieldaten und einen vorgetäuschten App-Store-Connect-Zugang – nach `sync_backend.sh` nach `backend/src/main/java/control/` kopieren.
- **Dashboard-Screenshot lokal:** `ng serve` mit einer Proxy-Datei auf `localhost:8080` (+ Header `X-Player-Id`/`X-Player-Roles: admin`)
  und vorher ein Fake-Token in `sessionStorage['challengr.dashboard.auth']` legen; neue Dateien in `public/` sieht `ng serve` erst nach Neustart.
