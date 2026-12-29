---
titel: Test-Setup: TestHarness, zwei Simulatoren, UI-Tests, Ports
stand: 2026-12-29 20:12
code:
  - Backend/challengrbackend/src/test/java/boundary/GameSocketTest.java
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/net/BackendConfig.kt
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Test-Setup: TestHarness, zwei Simulatoren, UI-Tests, Ports

- **Zwei Simulatoren zum Selbsttesten** (seit 06.11. mit Skripten im TestHarness): `./backend_neu.sh` (Backend aus dem Repo + Harness-Patch, startet, **leert die DB**), `./seed.sh` (Basti/Mia, Freundschaft, Coins, Sticker, Geschenk; `--crowd` = 10 Statisten), `./sims_starten.sh` (`--build` nach Swift-Änderungen). Simulatoren „Challengr Tests“ (A, Basti) und „Challengr Demo B“ (B, Mia). Oder den Agenten `sim-vorbereiter` beauftragen. Bildschirme automatisch prüfen: Agent `ui-pruefer` (UI-Test mit `Audit.shot`, `TEST_RUNNER_SHOT_DIR` genau so schreiben).
- **Android allein:** Der Debug-Build kann ohne Login ans lokale Backend (`--es testspieler`, Befehl in `docs/projekt/Android-Stand.md`). Liegt das Backend nicht auf 8080, dazu `--es testport 8085` (Port als Text).
- **iPhone + Android zusammen:** eingerichtet ist bisher nur der **Live-Server** mit echtem Login. Das iPhone nimmt dann die echte App aus dem Repo im Simulator „iPhone 17 Pro“, nicht die Harness-Kopie (die spricht mit `localhost:8080` und `X-Player-Id`). Beide Geräte mit Testkonten, Standort Linzer Hauptplatz; echte Tester in der Nähe sehen sie auch. Agent `sim-vorbereiter` mit „iPhone + Android“; Emulator-Screenshots über `ui-pruefer` (adb). Befehle: [Befehle](../befehle.md).
- **UI-Tests im TestHarness:** Sheets aus dem Münz-Menü (Trophy Road, Shop, Einstellungen) öffnen sich in XCUITests oft nicht –
  die Trophy Road lässt sich in der Harness-Kopie über `AUDIT_TROPHY_ROAD=<playerId>` direkt starten. NavigationLinks per Koordinate antippen.
  Das Harness-Backend wird von `sync_backend.sh` überschrieben (eigene Test-Patches dann neu einspielen).
- **Nach `backend_neu.sh` immer `seed.sh`:** Der Test-Login legt keinen Spieler an (die echte App macht das beim Login). Ohne `audit-1` scheitert das Speichern der Sichtbarkeit und GP01, GP02, SF03 erreichen die Karte nicht.
- **Sichtbarkeit am Server prüfen:** `./sichtbarkeit_pruefen.sh` zeigt je Stufe, ob Freundin und Fremder einen sehen (eigene Testspieler). Bilder vom kleinen iPhone: `VisibilitySmallShots` auf einem iPhone SE.
- **Tipp im UI-Test ohne oder mit falscher Wirkung:** Erst das Protokoll des Simulators ansehen, dort steht jede Berührung:
  `xcrun simctl spawn <UDID> log show --start "JJJJ-MM-TT HH:MM:SS" --end "…" --style compact --info --predicate 'process == "backboardd"'`.
  `touchstats ACEFADE…` ist eine Berührung, die nicht vom Test kommt (Mausklick ins Simulatorfenster). `skipping event` und `canceling paths` heißen: Der Simulator hat das Loslassen verschluckt, die App sah nur einen Abbruch.
  Beides kam am 24.12. je einmal vor (Profil statt Aufgaben, ANNEHMEN ohne Wirkung), die App war nicht schuld. Während UI-Tests also nicht in den Simulator klicken. Dauertest für Tipps: `R14Tipps` (Backend und `opponent.mjs`).
- **Unit-Tests hängen nach dem Bauen** (`xcodebuild` bei 0 % CPU, App startet nicht, gesehen 24.12. im frisch gestarteten „iPhone 17“): Lauf beenden, Simulator neu starten, `xcrun simctl bootstatus` abwarten, dann `test-without-building -parallel-testing-enabled NO`. Die 218 Tests brauchen selbst nur eine Sekunde.
- **Emulator und Simulatoren nicht gleichzeitig** testen lassen: Die Last stieg am 23.12. auf über 500, Abläufe scheiterten.
- **Quiz-Tests und die echte Chaos-Stunde:** Die Chaos-Stunde richtet sich nach Datum und Uhrzeit (14–20 Uhr). Bei „Mega-Quiz“ hat die Quiz-Show 6 statt 4 Fragen, und Tests mit 4 Runden wurden rot (09.12., 14:43–15:43). `GameSocketTest` und `PracticeBotTest` setzen deshalb `ChaosService.override = GIANTS` (wirkt nur auf die Optik). Neue Test-Klassen mit Battles genauso.
- **Backend-Tests mit Battles:** Die zwei Spieler vorher mit `friendships.createIfMissing(a, b)` befreunden, sonst greifen die Regeln für Fremde (400 m, 20 Anfragen/h, Pause nach Ablehnung). Diese selbst testet `StrangerRulesTest`.
- **Liga-Tests mit festen Spielern:** Pro Paar und Tag zählen nur 3 Battles, danach sind alle Deltas 0. Vorher `RatedLimitTest.forgetRated(battles, a, b)` aufrufen oder neue Spieler anlegen.
- **Port 8080 lokal:** Manchmal läuft dort eine andere Anwendung (anderes Projekt). Das Test-Backend dann mit `-Dquarkus.http.port=8081` starten und die Proxy-Datei anpassen; die fremde Anwendung nicht beenden.
- **Entwickler-Demos ohne Login (nur Debug):** `AUDIT_TOON_DEMO=1` (Cartoon-Karte), `AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake|pushup|sprint|loudness` (Challenge mit Erklärung; dazu `AUDIT_PUSHUP_DEMO=1`, weil der Simulator kein Gesicht erkennt), `AUDIT_RESULT_DEMO=win|lose|draw|friendly|unrated` (Ergebnis-Screen, „Weiter“ spielt ihn erneut ab; dazu `AUDIT_REMATCH=waiting|incoming|declined`). Lokales Test-Backend auf Port **8081** (8080 belegt ein anderes Projekt).

**Lokales Test-Setup (nicht im Repo):** `~/Developer/ChallengrProjekt/TestHarness/` – Kopie der App mit UI-Test-Target,
lokales Backend (Test-Profil, Port 8080), scriptbarer Gegner `opponent.mjs` (Port 9099), UI-Tests
(`GameplayTests`, `LeagueTests`, `SafetyTests`, `DemoTests` für Zwei-Simulator-Demos). Ablauf in `TestHarness/README.md`.
Demo-Videos: `~/Developer/ChallengrProjekt/Challengr_Demo_1_Liga_und_Friendly.mp4`, `…_Demo_2_Privatsphaere.mp4`.
