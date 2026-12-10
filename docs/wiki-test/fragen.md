# Testfragen für die Ausgangsmessung (LLM-Wiki)

Stand: 10.12.2026

Diese Datei ist für die Messung vor und nach dem Umbau der Doku zum LLM-Wiki (Plan: `docs/projekt/LLM-Wiki-Plan.md`, Abschnitt 5).
Teil A hat 20 Fragen mit bekannter Antwort, Teil B hat 5 typische Aufgaben.
So wird gemessen: Jede Frage und jede Aufgabe kommt in eine **frische Sitzung**, damit nichts aus dem Verlauf hilft.
Den Text der Frage genau so übernehmen. Fragen und erwartete Antworten **nicht verändern**, sonst kann man vorher und nachher nicht mehr vergleichen.
Eine Antwort zählt als richtig, wenn sie alle Punkte unter „Erwartet“ enthält.
Alle Antworten sind feste Fakten (Stand 10.12.2026). Ändert sich später eine Regel im Code, die Frage nur als „veraltet“ markieren, nicht umschreiben.

---

## Teil A: 20 Testfragen

### F01 · Regel
**Frage:** Ein Liga-Battle zwischen zwei Spielern mit genau gleich vielen Trophäen: Wie viele Trophäen bekommt der Sieger, wie viele verliert der Verlierer? Und ab wie vielen Trophäen Abstand ändert sich das um 1?
**Erwartet:**
- Sieger +30, Verlierer −20
- pro 25 Trophäen Abstand ±1 (Außenseiter-Sieg bringt mehr)
- Grenzen: Sieg 10 bis 50, Verlust 5 bis 40, nie unter 0 Trophäen

**Quelle:** Regel „Liga und Trophäen“, Abschnitt Zahlen · Code `Backend/challengrbackend/src/main/java/control/TrophyMath.java` (`BASE_WIN = 30`, `BASE_LOSS = 20`, `TROPHIES_PER_STEP = 25`, `clamp(…, 10, 50)` / `clamp(…, 5, 40)`)

### F02 · Regel
**Frage:** Wie viele Bonus-Trophäen bekommt man, wenn man den Kopfgeld-Träger in der Liga besiegt? Wird dieser Bonus in der Chaos-Stunde „Doppelte Trophäen“ auch verdoppelt?
**Erwartet:**
- +30 Trophäen Bonus (zusätzlich auch als Coins)
- Nein: verdoppelt wird nur der normale Gewinn, der Bonus kommt danach dazu

**Quelle:** Regel „Kopfgeld“, Zahlen und Sonderfälle · Code `control/BountyService.java` (`BONUS = 30`), `boundary/BattleService.java` `finalizeResult` (Z. ~478 `winnerDelta *= 2`, danach Z. ~483 `claimIfHolder` und `winnerDelta += bounty`)

### F03 · Regel
**Frage:** Wie läuft eine normale Quiz-Show zeitlich ab: wie viele Fragen, wie viel Zeit pro Frage, und wie viele Punkte gibt eine richtige Antwort?
**Erwartet:**
- 4 Fragen (in der Chaos-Stunde „Mega-Quiz“ 6)
- 15 s pro Frage (plus 2 s Nachfrist am Server)
- richtig = 100 Punkte + bis zu 50 Tempo-Bonus; falsch oder keine Antwort = 0

**Quelle:** Regel „Quiz-Show“ · Code `boundary/GameSocket.java` (`QUIZ_ROUNDS = 4`, `MEGA_QUIZ_ROUNDS = 6`, `DEFAULT_QUIZ_ROUND_TIME = 15 s`, `QUIZ_GRACE = 2 s`, `quizPoints` Z. ~1378)

### F04 · Regel
**Frage:** Wie viele Liga-Siege mit derselben Figur braucht man für Stufe 10, und ab welcher Stufe bekommt die Figur eine Aura?
**Erwartet:**
- 45 Siege für Stufe 10
- Aura ab Stufe 3 (Bronze 3–5, Silber 6–9, Gold ab 10)

**Quelle:** Regel „Figuren-Stufen“ · Code `control/CharacterLevel.java` (`WINS = {0, 1, 3, 6, 10, 15, 21, 28, 36, 45}`), App `Swift/Challengr/Challengr/Logic/CharacterLevel.swift` (`wins`, `tier`)

### F05 · Regel
**Frage:** Wie hoch ist die Chance auf einen Sticker nach einem Liga-Sieg, und wie viele solche Sticker gibt es höchstens pro Tag? Was ändert sich bei der Chaos-Stunde „Sticker-Regen“?
**Erwartet:**
- normal 25 % Chance, höchstens 3 pro Tag
- Sticker-Regen: jeder Liga-Sieg sicher (100 %), höchstens 10 pro Tag
- Friendly und Übung geben keine Sieg-Sticker

**Quelle:** Regel „Sticker“ und „Chaos-Stunde“ · Code `control/StickerCatalog.java` (`WIN_DROP_PERCENT = 25`, `WIN_DROPS_PER_DAY = 3`, `RAIN_DROPS_PER_DAY = 10`), `control/StickerRepository.java` `maybeWinDrop` (Z. ~99–107)

### F06 · Stand/Geschichte
**Frage:** Mit welchem TestFlight-Build kamen Kopfgeld, Erzfeind und Chaos-Stunde zu den Testern, und an welchem Tag?
**Erwartet:**
- Build `2611081103`
- 08.11.2026 (Feature-Paket, zusammen mit Figuren-Stufen, Glitch, Friendly-Quiz-Show)

**Quelle:** Chronik, „Die wichtigsten Aufträge“ Nr. 36 und TestFlight-Builds · Commits `1725c0c` bis `cf12361`

### F07 · Stand/Geschichte
**Frage:** Seit wann gibt es Push-Mitteilungen in der iOS-App, über welchen Dienst laufen sie, und wann schickt der Server einen Push?
**Erwartet:**
- seit 06.11.2026 (Build `2611060850`)
- über APNs (Apple)
- nur wenn der Empfänger keine offene Verbindung zum Server hat (App zu)

**Quelle:** Chronik, Spiel-Features Zeile `2276c0c` und Auftrag Nr. 31 · Commit `2276c0c`, Code `control/PushService.java`

### F08 · Stand/Geschichte
**Frage:** Der Co-op-Boss „Riss-Wächter“ ist nicht mehr im Spiel. Seit wann, und wo liegt sein letzter Code-Stand?
**Erwartet:**
- ausgebaut am 02.12.2026
- Branch `backup/riss-waechter` bzw. Tag `riss-waechter-letzter-stand`

**Quelle:** Projektstand Abschnitt 1, Stolperfallen „Figuren & 3D“ · `git tag -l "riss*"`, `git branch -a --list "*riss*"`

### F09 · Stand/Geschichte
**Frage:** Mit welchem Build kam die englische Sprache in die App, und woher weiß der Server, dass ein Spieler die Quiz-Fragen auf Englisch braucht?
**Erwartet:**
- Build `2612091527` (hochgeladen 09.12.2026)
- die App hängt `?lang=en` an die WebSocket-URL; ohne `lang` (alte Apps) bleibt es deutsch

**Quelle:** Chronik, TestFlight-Builds; Regel „Quiz-Show“, Sonderfall Englische App · Code `boundary/GameSocket.java` (`englishApp`), `control/QuizTranslations.java`, `resources/quiz-questions-en.txt`

### F10 · Code-Ort
**Frage:** Wo im Backend werden neue Quiz-Fragen aus der Textdatei beim Start in die Datenbank übernommen, und wie heißt die Textdatei?
**Erwartet:**
- Klasse `control/QuizQuestionSync.java`
- Datei `src/main/resources/quiz-questions.txt` (eine Zeile pro Frage: `Frage | richtig | falsch | falsch | falsch`)

**Quelle:** Projektstand Abschnitt 6 „Neue Quizfragen“ · Code `Backend/challengrbackend/src/main/java/control/QuizQuestionSync.java`

### F11 · Code-Ort
**Frage:** Welche Backend-Klasse verhindert, dass der Server in Produktion mit Standard-Passwörtern startet?
**Erwartet:**
- `control/ProdSecretsGuard.java` (läuft beim Start, `@Startup`)
- verweigert auch den Start mit `challengr.auth.trust-player-header=true`

**Quelle:** Projektstand Abschnitt 3 (Checkliste A6) und Stolperfallen „Prod-Wächter“ · Code `Backend/challengrbackend/src/main/java/control/ProdSecretsGuard.java`

### F12 · Code-Ort
**Frage:** Wo in der iOS-App wird das Login-Token an Server-Anfragen gehängt, und was passiert bei einer 401-Antwort?
**Erwartet:**
- `Swift/Challengr/Challengr/Services/AuthSession.swift` (`API.data`)
- Header `Authorization: Bearer …`
- bei 401: Token mit dem Refresh-Token erneuern und nochmal versuchen, sonst zurück zum Login

**Quelle:** Projektstand Abschnitt 3 (Checkliste A2) · Code `Services/AuthSession.swift` Z. ~82 (Bearer), Z. ~95–116 (`data`, 401)

### F13 · Code-Ort
**Frage:** In welcher Datei und in welchem Typ der iOS-App wird geregelt, dass 3D-Fenster nicht gleichzeitig starten? Warum gibt es das?
**Erwartet:**
- `enum CharacterRenderGate` in `Swift/Challengr/Challengr/Views/Character3DView.swift`
- startet 3D-Fenster nacheinander (das nächste erst nach dem ersten Bild des vorigen oder nach höchstens 3 s)
- sonst zeigte ein zweites Fenster auf echten iPhones nur eine Magenta-Fläche

**Quelle:** Stolperfallen „Figuren & 3D“ · Code `Views/Character3DView.swift` Z. ~164–170 (`maxWait = 3`), benutzt in `QuizStageView.swift` und `ResultStageView.swift`

### F14 · Stolperfalle
**Frage:** Für das Backend kommt eine neue Umgebungsvariable aus einem neuen Kubernetes-Secret dazu. Reicht `./scripts/deploy-cloud.sh backend`? Wenn nein, was muss man zusätzlich tun?
**Erwartet:**
- Nein: das Skript macht nur `rollout restart` und übernimmt keine Änderungen aus `k8s/backend.yaml`
- vorher `kubectl apply -f k8s/backend.yaml`
- danach prüfen, ob die Variable im Pod gesetzt ist (nur den Namen, nie den Wert anzeigen)

**Quelle:** Stolperfallen „Backend“ · Code `scripts/deploy-cloud.sh` Z. ~61 (`rollout restart`, kein `apply` für das Backend)

### F15 · Stolperfalle
**Frage:** Worauf muss man achten, wenn man in der iOS-App eine neue `ObservableObject`-Klasse anlegt, und warum?
**Erwartet:**
- als `nonisolated final class` deklarieren
- Grund: im Projekt ist Default Actor Isolation = `MainActor`; sonst malloc-Absturz beim Freigeben (z. B. in Tests)

**Quelle:** Projektstand Abschnitt 7, Stolperfallen „App & Swift“ · Code `Logic/QuizShow.swift:73` (`nonisolated final class QuizShowModel`), `Challengr.xcodeproj/project.pbxproj` (`SWIFT_DEFAULT_ACTOR_ISOLATION = MainActor`)

### F16 · Stolperfalle
**Frage:** Eine App-Änderung bringt eine neue Real-Life-Challenge (neuer Nachrichtentyp). In welcher Reihenfolge veröffentlicht man App und Backend, und warum?
**Erwartet:**
- zuerst den Build hochladen und der Testgruppe zuweisen
- das Backend erst deployen, wenn die meisten Tester aktualisiert haben
- Grund: alte App-Versionen kennen die neue Challenge nicht (24.10.: Länder-Kompass öffnete dort den alten Kompass)

**Quelle:** Projektstand Abschnitt 7, Stolperfallen „TestFlight & Build“ · Chronik-Archiv „Achtung Reihenfolge“ (Build `2610241107`)

### F17 · Stolperfalle
**Frage:** Backend-Tests mit Quiz-Shows wurden an einem Nachmittag rot, obwohl sich am Code nichts geändert hatte. Was war der Grund, und wie verhindern die Tests das heute?
**Erwartet:**
- die echte Chaos-Stunde „Mega-Quiz“ lief (6 statt 4 Fragen; Fenster aus Datum und Uhrzeit)
- Tests setzen `ChaosService.override = GIANTS` (wirkt nur auf die Optik); neue Test-Klassen mit Battles genauso

**Quelle:** Stolperfallen „Test-Setup“ (09.12., 14:43–15:43) · Code `src/test/java/boundary/GameSocketTest.java:66`, `PracticeBotTest.java:55`

### F18 · Entscheidung
**Frage:** Warum hat die Chaos-Stunde keine eigene Datenbank-Tabelle? Woher kommen Startzeit und Regel?
**Erwartet:**
- Zeit und Regel werden aus dem Datum berechnet (Zufall mit dem Tag als Startwert, Wiener Zeit, Start zwischen 14 und 19 Uhr)
- so überlebt sie Neustarts und braucht keine Tabelle; Clients lesen nur `GET /api/chaos`

**Quelle:** Regel „Chaos-Stunde“ · Code `control/ChaosService.java` Z. 17–20 (Kommentar) und Z. ~63–66 (`new Random(epochDay * 7919 + 17)`, `14 * 60 + nextInt(300)`)

### F19 · Entscheidung
**Frage:** Die App schickt bei jedem Standort-Update und beim Login den Benutzernamen mit. Warum übernimmt der Server ihn dort nicht? Wie ändert man den Namen stattdessen?
**Erwartet:**
- sonst würde jede Umbenennung wieder überschrieben (mit dem Keycloak-Benutzernamen)
- Namen nur über `PUT /api/players/{id}/name` ändern

**Quelle:** Stolperfallen „Backend“, „Name des Spielers“ · Code `boundary/PlayerRessources.java` Z. ~113 (Kommentar „Der Name wird hier bewusst ignoriert“)

### F20 · Entscheidung
**Frage:** Warum werden in der Liga Real-Life bestimmte Challenges nicht ausgelost, wenn einer der beiden Spieler Android hat? Welche sind das?
**Erwartet:**
- Schrei-Challenge, Liegestütz-Zähler und Foto-Beweis
- Grund: Mikrofone messen verschieden laut (unfair), Liegestütze und Kamera gibt es auf Android (noch) nicht
- erkannt über den Header `X-App-Platform: android`; ohne Header gilt der Spieler als iOS

**Quelle:** Regel „Liga und Trophäen“, Sonderfälle · Code `control/AppClients.java` Z. ~21 (`fitsBoth`), `boundary/BattleService.java` Z. ~398 · Commit `d1c05e4`

---

## Teil B: 5 typische Aufgaben

Nur lesend lösbar. Jede Aufgabe läuft in einer frischen Sitzung, Tokens misst `messen.py`.

### A1 · Spielregel ändern (Backend, App, Doku, Tests)
**Auftrag:** Plane, wie der Kopfgeld-Bonus von 30 auf 40 Trophäen erhöht wird. Liste alle Dateien auf, die geändert werden müssen (Backend, App, Doku, Tests), und in welcher Reihenfolge man veröffentlicht. Ändere nichts.
**Bewertung:**
- Backend: `BountyService.BONUS` in `control/BountyService.java`
- App: `Bounty.bonus` in `Logic/Bounty.swift` (Popup „KOPFGELD · +… WENN DU GEWINNST“ in `MapView.swift` nimmt den Wert daraus)
- Tests: `BountyTest.java` prüfen (nutzt `BountyService.BONUS`, läuft also mit)
- Doku: Regel-Datei zum Kopfgeld im selben Commit anpassen (30 → 40, auch die Zahl im App-Text)
- Hinweis: Backend wirkt sofort, alte Apps zeigen im Popup noch +30 bis zum neuen Build

### A2 · Bug aus Tester-Sicht eingrenzen (Backend)
**Auftrag:** Ein Tester meldet: „Ich habe den Spieler mit dem Kopfgeld besiegt, aber keine Bonus-Trophäen bekommen.“ Finde heraus, welche Ursachen nach den Spielregeln und dem Code möglich sind, und wo man im Code nachsieht. Ändere nichts.
**Bewertung:**
- Bonus gibt es nur in der Liga: Friendly, Friendly-Quiz und Übung geben nichts; Unentschieden und Konflikt auch nicht
- der Verlierer musste im Moment des Ergebnisses Träger sein: der Träger wechselt nach 24 h Inaktivität oder bei Sperre beim nächsten Server-Check (alle 5 min)
- Code: `BattleService.finalizeResult` (Aufruf `claimIfHolder`) und `control/BountyService.java`
- Nachprüfen: Feld `bountyBonus` im Battle (Spalte `bountybonus`) bzw. im Ergebnis; nur lesend in der Datenbank

### A3 · Deploy vorbereiten (Betrieb)
**Auftrag:** Bereite einen Backend-Deploy vor, der eine neue Spalte in der Tabelle `player` und eine neue Umgebungsvariable aus einem neuen Secret braucht. Nenne die Befehle und Vorprüfungen in der richtigen Reihenfolge. Führe nichts aus und ändere nichts.
**Bewertung:**
- vorher Backup der Datenbank (`pg_dump` per `kubectl exec`) nach `~/Developer/ChallengrProjekt/Backups/`, vom Nutzer ausgeführt bzw. geprüft
- Secret legt der Nutzer selbst an; dann `kubectl apply -f k8s/backend.yaml` (das Deploy-Skript übernimmt keine YAML-Änderungen)
- `./scripts/deploy-cloud.sh backend` (braucht Docker Desktop und kubectl-Kontext `leocloud`, Tests laufen mit)
- danach prüfen (Agent `live-check`): Pod läuft, Logs ohne Fehler, neue Spalte da (Name ohne Unterstrich), Variable gesetzt (nur Name, nie Wert)
- Deploy erst nach Rückfrage beim Nutzer

### A4 · Neue Figur einbauen (iOS, 3D, Backend)
**Auftrag:** Plane, wie die Entwurfs-Figur „Valka“ spielbar wird, freischaltbar ab 3 Hotspot-Check-ins. Liste die Schritte von der 3D-Pipeline bis zu den Tests und die Reihenfolge beim Veröffentlichen. Ändere nichts.
**Bewertung:**
- Pipeline in `~/Developer/ChallengrProjekt/Character3D/`: Export des Entwurfs, SceneKit-Modell (`build_scn.swift`), Karten-Sprite (`render_map.swift`, App erlaubt höchstens 265 px Höhe); Ordner ist kein git-Repo, vorher sichern
- App: `.scn` unter `Characters/`, Imagesets (Figur, Avatar, MapSheet), neuer `case` in `Logic/GameCharacter.swift` (Requirement als Text)
- Backend: Eintrag in `control/CharacterCatalog.java` mit `Requirement.CHECKINS`, Wert 3, gleiche ID wie in der App
- Tests: `CharacterUnlockTests.swift` und `CharacterResourceTest.java` (Liste und Anzahl); Regel-Datei zu Figuren-Stufen/Freischaltung im selben Commit
- erst Backend deployen, dann App (alte Apps zeigen eine Ersatzfigur); Agent `figuren-pipeline` kann es umsetzen

### A5 · Korrektur für einen Spieler (Betrieb, Dashboard)
**Auftrag:** Ein Spieler hat durch einen Fehler 50 Trophäen verloren und soll sie zurückbekommen. Finde heraus, wie das geht, und bereite es vor. Schreibe nicht in die Live-Datenbank und ändere nichts.
**Bewertung:**
- Claude schreibt nicht in die Live-Datenbank; der Nutzer führt es selbst aus
- bevorzugt über das Dashboard (Korrektur mit Begründung und Protokoll, Backend `POST /api/admin/corrections/{id}` in `AdminPlayerEditResource.java`)
- alternativ per SQL-Befehl für den Nutzer: Spaltennamen ohne Unterstrich (`trophies`, `highesttrophies`), `highesttrophies` mit `greatest(…)` mitziehen
- vorher den aktuellen Stand nur lesend prüfen (`select`)
