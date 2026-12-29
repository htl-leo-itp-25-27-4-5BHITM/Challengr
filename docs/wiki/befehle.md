---
titel: Befehle – Tests, Deploy, TestFlight, Datenbank
stand: 2026-12-29
code:
  - scripts/test-all.sh
  - scripts/deploy-cloud.sh
  - scripts/upload-testflight.sh
  - scripts/pruefen.mjs
  - scripts/katalog.mjs
  - scripts/wiki-ansicht.mjs
  - scripts/db-tunnel-start.sh
  - .claude/agents/test-laeufer.md
  - .claude/agents/ui-pruefer.md
  - .claude/agents/sim-vorbereiter.md
  - .claude/skills/ios-release/SKILL.md
  - .claude/skills/deploy/SKILL.md
quellen: [docs/PROJEKT_STAND.md Abschnitt 6 (bis 10.12.)]
---

# Befehle

```bash
cd ~/Developer/ChallengrProjekt/Challengr

./scripts/test-all.sh backend                   # Backend-Tests (Quarkus, H2); danach Testabdeckung in
                                                # Backend/challengrbackend/target/jacoco-report/index.html (04.12.: 84 % Zeilen)
./scripts/deploy-cloud.sh backend|dashboard     # bauen (inkl. Tests), Image pushen, auf der Leo Cloud neu starten
                                                # (braucht Docker Desktop und kubectl-Kontext "leocloud")
./scripts/upload-testflight.sh 9CK2N38H9M       # App archivieren + zu TestFlight hochladen (Build-Nr. automatisch)
./scripts/rotate-secrets.sh                     # neue Passwörter Postgres/Keycloak-Admin/applereview

kubectl -n student-it220257 get pods            # Status
kubectl -n student-it220257 logs deploy/challengr-backend --tail=100
kubectl -n student-it220257 exec deploy/challengr-postgres -- pg_dump -U postgres postgres > backup.sql
# Backup zurückspielen (nur per Hand, vorher Backend stoppen):
gunzip -c challengr-….sql.gz | kubectl -n student-it220257 exec -i deploy/challengr-postgres -- psql -U postgres postgres

# Live-DB in DBeaver ansehen: Tunnel localhost:15432 → challengr-postgres-service (läuft im Hintergrund)
./scripts/db-tunnel-start.sh                    # DBeaver-Verbindung „Challengr LIVE (Leo Cloud, nur lesen)“, User postgres, DB postgres
                                                # Keycloak-Tabellen liegen im selben Schema public → fürs ERD nur die Challengr-Tabellen wählen

# Spieler per Hand ändern (Claude darf nicht in die Live-DB schreiben → selbst ausführen). Spalten ohne Unterstrich!
kubectl -n student-it220257 exec deploy/challengr-postgres -- psql -U postgres -c \
  "update player set trophies=1342, highesttrophies=greatest(highesttrophies,1342) where name='…';"
```

**Deploy und Tests:** `deploy-cloud.sh backend` baut mit `./mvnw clean package`, also mit allen Backend-Tests (In-Memory-DB); **schlägt ein Test fehl,
bricht das Skript ab und es wird nichts deployt** (`scripts/deploy-cloud.sh` Z. 44–52). `SKIP_TESTS=1 ./scripts/deploy-cloud.sh backend` überspringt die Tests,
nur im Notfall.

**Abläufe als Skills** (Checklisten, die Claude im Chat lädt; Übersicht in `docs/AGENTEN.md`, Abschnitt „Skills“): `ios-release` (TestFlight-Build),
`deploy` (Backup, `deploy-cloud.sh`, `live-check`), `feature-beide-plattformen` (Backend → iOS → Android), `android-release` (noch Gerüst, Play nicht bereit).

App-Unit-Tests: `xcodebuild -project Swift/Challengr/Challengr.xcodeproj -scheme Challengr -destination 'platform=iOS Simulator,name=iPhone 17 Pro' test -only-testing:ChallengrTests`
(besser über den Agenten `test-laeufer`).

**Android** (in `Android/Challengr`, JDK 25 systemweit reicht): `./gradlew :app:testDebugUnitTest` (Unit-Tests ohne Emulator, auch über `test-laeufer`),
`./gradlew :app:assembleDebug` (APK in `app/build/outputs/apk/debug/`). Emulator: `~/Library/Android/sdk/emulator/emulator -avd Pixel_10 &`,
dann `adb install -r app/build/outputs/apk/debug/app-debug.apk`, Standort `adb emu geo fix 14.2858 48.3069` (Länge zuerst), Screenshot
`adb exec-out screencap -p > bild.png` (`adb` liegt in `~/Library/Android/sdk/platform-tools/`). Zweiter Emulator `Pixel_10_B`, Geräte mit `adb -s emulator-5554 …`
bzw. `-s emulator-5556`. Mit echtem Login spricht die App mit dem Live-Server; Debug-Builds gehen mit `--es testspieler <id>` ohne Login ans lokale Test-Backend. Screenshots prüft `ui-pruefer`, iPhone + Android zum Selbsttesten startet `sim-vorbereiter`.
Mehr: [Android-App](komponenten/android.md), `docs/projekt/Android-Stand.md` („So testet man“).

**Projekt prüfen (Token sparen):** `node scripts/pruefen.mjs` (unter 1 s) listet offene Punkte und typische Fehler: Englisch (Katalog, Texte ohne Katalog, Server),
Android-Vorarbeit, Start-Blocker, Stolperfallen, veraltete Doku. Erst das laufen lassen, dann nur die genannten Stellen lesen;
`node scripts/pruefen.mjs englisch --voll` zeigt alle Fundstellen eines Bereichs. Neue Prüfungen dort ergänzen.
Wiki prüfen: `node scripts/pruefen.mjs doku --voll` (tote Links, Index, Frontmatter, Seiten ohne eingehenden Link, veraltete Seiten mit den Commits seit `stand`).
**Wiki zum Herzeigen:** `node scripts/wiki-ansicht.mjs <ziel.html>` baut eine einzelne Seite mit Netz-Graph, Suche und allen Seiten (Vorlage `scripts/wiki-ansicht.html`);
veröffentlicht als privates Claude-Artifact „Challengr-Wiki“ (Slug `db9ec3b0-7da7-4a4d-a381-28b8f0fd6a17`) – nach Wiki-Änderungen neu erzeugen und dorthin neu veröffentlichen.

**Neue Quizfragen:** Zeile in `Backend/challengrbackend/src/main/resources/quiz-questions.txt` anhängen (`Frage | richtig | falsch | falsch | falsch`),
dann `deploy-cloud.sh backend`. Bestehende Fragen nicht umformulieren (sonst doppelt). Englisch: `quiz-questions-en.txt` ([Quiz-Show](systeme/quiz-show.md)).

**Englisch, String-Katalog:** `node scripts/katalog.mjs abgleichen > neu.txt` (ca. 15 s, Xcode übernimmt neue Texte; `build` tut das nicht) → Englisch hinter das `|` schreiben →
`node scripts/katalog.mjs eintragen neu.txt` (prüft Platzhalter, sortiert wie Xcode; Schlüssel, die nicht im Code stehen, z. B. Server-Texte für `ServerText.localized`
oder Push-`loc-key`, werden `manual`). `offen` = nur die Liste ohne Xcode.

**Roadmap-Commits neu zuordnen:** `node scripts/roadmap-commits.mjs` (1 s) → `roadmap-commits.json` committen, Backend deployen. Neue Features brauchen eine Regel in `REGELN` im Skript.

**Dashboard lokal ansehen:** Test-Backend (TestHarness `sync_backend.sh`, dann `quarkus:dev` mit `-Dquarkus.profile=test -Dquarkus.http.port=8090`;
Port 8080 ist Bastis `securitydemo`, nicht beenden – darum nicht `backend_neu.sh`) + `npx ng serve --port 4300 --proxy-config <datei>` mit Proxy auf `127.0.0.1:8090`
und Headern `X-Player-Id`/`X-Player-Roles: admin`/`Origin: http://127.0.0.1:8090`; Login-Token vorher in `sessionStorage['challengr.dashboard.auth']` legen.
Tabellen in Angular-Templates immer mit `<thead>/<tbody>`, sonst bricht die Hydrierung (NG0500).

**Zwei Simulatoren, UI-Tests, Lasttest:** [Test-Setup](stolperfallen/test-setup.md), `docs/PERFORMANCE.md`.
