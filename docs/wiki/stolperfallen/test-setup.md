---
titel: Test-Setup: TestHarness, zwei Simulatoren, UI-Tests, Ports
stand: 2026-12-10
code:
  - Backend/challengrbackend/src/test/java/boundary/GameSocketTest.java
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Test-Setup: TestHarness, zwei Simulatoren, UI-Tests, Ports

- **Zwei Simulatoren zum Selbsttesten** (seit 06.11. mit Skripten im TestHarness): `./backend_neu.sh` (Backend aus dem Repo + Harness-Patch, startet, **leert die DB**), `./seed.sh` (Basti/Mia, Freundschaft, Coins, Sticker, Geschenk; `--crowd` = 10 Statisten), `./sims_starten.sh` (`--build` nach Swift-Änderungen). Simulatoren „Challengr Tests“ (A, Basti) und „Challengr Demo B“ (B, Mia). Oder den Agenten `sim-vorbereiter` beauftragen. Bildschirme automatisch prüfen: Agent `ui-pruefer` (UI-Test mit `Audit.shot`, `TEST_RUNNER_SHOT_DIR` genau so schreiben).
- **UI-Tests im TestHarness:** Sheets aus dem Münz-Menü (Trophy Road, Shop, Einstellungen) öffnen sich in XCUITests oft nicht –
  die Trophy Road lässt sich in der Harness-Kopie über `AUDIT_TROPHY_ROAD=<playerId>` direkt starten. NavigationLinks per Koordinate antippen.
  Das Harness-Backend wird von `sync_backend.sh` überschrieben (eigene Test-Patches dann neu einspielen).
- **Quiz-Tests und die echte Chaos-Stunde:** Die Chaos-Stunde richtet sich nach Datum und Uhrzeit (14–20 Uhr). Bei „Mega-Quiz“ hat die Quiz-Show 6 statt 4 Fragen, und Tests mit 4 Runden wurden rot (09.12., 14:43–15:43). `GameSocketTest` und `PracticeBotTest` setzen deshalb `ChaosService.override = GIANTS` (wirkt nur auf die Optik). Neue Test-Klassen mit Battles genauso.
- **Port 8080 lokal:** Manchmal läuft dort eine andere Anwendung (anderes Projekt). Das Test-Backend dann mit `-Dquarkus.http.port=8081` starten und die Proxy-Datei anpassen; die fremde Anwendung nicht beenden.
- **Entwickler-Demos ohne Login (nur Debug):** `AUDIT_TOON_DEMO=1` (Cartoon-Karte), `AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake` (Challenge mit Erklärung), `AUDIT_RESULT_DEMO=win|lose|draw|friendly` (Ergebnis-Screen, „Weiter“ spielt ihn erneut ab). Lokales Test-Backend auf Port **8081** (8080 belegt ein anderes Projekt).

**Lokales Test-Setup (nicht im Repo):** `~/Developer/ChallengrProjekt/TestHarness/` – Kopie der App mit UI-Test-Target,
lokales Backend (Test-Profil, Port 8080), scriptbarer Gegner `opponent.mjs` (Port 9099), UI-Tests
(`GameplayTests`, `LeagueTests`, `SafetyTests`, `DemoTests` für Zwei-Simulator-Demos). Ablauf in `TestHarness/README.md`.
Demo-Videos: `~/Developer/ChallengrProjekt/Challengr_Demo_1_Liga_und_Friendly.mp4`, `…_Demo_2_Privatsphaere.mp4`.
