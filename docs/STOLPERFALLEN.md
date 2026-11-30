# Stolperfallen

Alle bekannten Stolperfallen nach Themen. Die wichtigsten Einzeiler stehen zusätzlich in `docs/PROJEKT_STAND.md` Abschnitt 7 (hier jeweils die Langfassung). Vor dem Deployen, dem TestFlight-Upload und der Arbeit an Dashboard, Figuren, Stickern, Boss oder Tests den passenden Abschnitt lesen.

## TestFlight & Build

- **TestFlight-Upload scheitert mit `exportArchive Failed to Use Accounts`:** Die Apple-Anmeldung in Xcode ist abgelaufen (so am 13.–15.11.). Der Nutzer meldet sich in Xcode → Settings → Apple Accounts neu an; danach das Skript erneut starten. Ein schon gebautes Archiv lässt sich ohne Neubau hochladen (`xcodebuild -exportArchive -archivePath … -exportOptionsPlist … -allowProvisioningUpdates`) oder in Xcode über Organizer → Distribute App. Die Liste `DVTDeveloperAccountManagerAppleIDLists` (`defaults read com.apple.dt.Xcode`) war auch bei gültiger Anmeldung leer – nicht als Prüfung verwenden. Das Skript-Ende nicht durch `tail`/`grep` leiten, sonst geht der Fehlercode verloren.
- **Neue Challenges oder Nachrichtentypen:** erst den Build hochladen und der Gruppe zuweisen, das Backend erst deployen, wenn die meisten Tester aktualisiert haben – alte App-Versionen kennen sie nicht (24.10.: der Länder-Kompass öffnete dort den alten Kompass, Reaktion/Zeitgefühl das Friendly-Fenster).

## Repo, Projektordner & Claude

- **„Swift Kopie“ gibt es nicht mehr** (gelöscht am 13.10., in der Git-Historie bis `8ea2877`). Zum Testen mit
  zwei Geräten: TestFlight oder zwei Simulatoren mit verschiedenen Konten.
- **Nicht committen:** `…/xcuserdata/…/UserInterfaceState.xcuserstate`.
- **Projektordner nicht in iCloud:** Er lag früher auf dem iCloud-Desktop; bei vollem Speicher hat macOS Dateien
  ausgelagert und `.git/index` verloren. Jetzt unter `~/Developer/ChallengrProjekt`. Speicher frei halten.
- **Claude-Sicherheitsgrenzen:** Passwörter in Webformulare eintippen, Secrets/Schlüsselbund schreiben und
  Keycloak-Konto-Einstellungen ändern und **Schreiben in die Live-Datenbank** blockiert das Sicherheitssystem → dafür Befehle/Skripte
  vorbereiten, die der Nutzer selbst ausführt. Lesen (psql select, kubectl logs) geht.

## Backend

- **Pfad-Konflikte im Backend:** Eine Klasse mit `@Path("/api/admin/players")` (Sperren) „schluckt“ alle Pfade darunter – neue Admin-Endpunkte deshalb unter eigenem Pfad (z. B. `/api/admin/corrections/{id}`); Klassen mit `@Path("/api")` nicht mit `/api/admin/...` mischen (→ 404).
- **Konfig-Defaults:** `${ENV:...}` in `@ConfigProperty(defaultValue=…)` wird **nicht** aufgelöst – solche Werte in `application.properties` setzen.
- **Prod-Wächter:** Das Backend startet in Prod absichtlich nicht mit Standard-Passwörtern oder mit
  `challengr.auth.trust-player-header=true`. Fehlt ein Secret → Pod in CrashLoop (so war es 10.–12.10.).
- **Dev/Test ohne Keycloak:** Im Test-Profil gilt der Header `X-Player-Id` (+ `X-Player-Roles: admin`) als Login;
  die App schickt ihn in Debug-Builds, wenn `AUDIT_PLAYER_ID` gesetzt ist. In Prod wirkungslos.
- **Name des Spielers:** nur über `PUT /api/players/{id}/name` änderbar. Die App schickt bei Standort-Updates und beim Login
  den Keycloak-Benutzernamen mit – der Server ignoriert ihn dort absichtlich (sonst würde jede Umbenennung überschrieben).
- **Postgres-Spaltennamen** in Prod ohne Unterstrich (`highesttrophies`, `winnerpointsdelta`, `reporterid` …).

## Dashboard

- **Dashboard:** CSS-Klasse `error` ist global (roter Kasten) – nicht für Status-Punkte verwenden; bei mehreren gleichzeitigen HTTP-Antworten `markForCheck()` statt `detectChanges()` (sonst NG0100). `package-lock.json` muss zu npm im Build-Container (node:20) passen – nach `npm install` ggf. per `docker run … node:20-alpine npm install --package-lock-only` neu erzeugen.
- **Test-Hilfen fürs Dashboard** (nur TestHarness): `TestHarness/harness-extras/` enthält erfundene Spieldaten und einen vorgetäuschten App-Store-Connect-Zugang – nach `sync_backend.sh` nach `backend/src/main/java/control/` kopieren.
- **Dashboard-Screenshot lokal:** `ng serve` mit einer Proxy-Datei auf `localhost:8080` (+ Header `X-Player-Id`/`X-Player-Roles: admin`)
  und vorher ein Fake-Token in `sessionStorage['challengr.dashboard.auth']` legen; neue Dateien in `public/` sieht `ng serve` erst nach Neustart.

## App & Swift

- **Challenge-Erklärung (`ChallengeIntroGate`):** zwei getrennte Timer (Auto-Start / Bereit-Countdown) – ein gemeinsamer Timer ließ „Bereit machen“ hängen (Build `2610241107`).
- **SwiftUI/Swift 6:** `ObservableObject`-Klassen, die in Tests freigegeben werden, als `nonisolated final class`
  deklarieren (sonst malloc-Absturz im Back-Deploy-Shim) – siehe `AvatarCustomizationStore`, `QuizShowModel`, `QuizStudio`, `AuthSession`.
- **Neue `ObservableObject`-Klassen immer `nonisolated final class`** (Default Actor Isolation = MainActor, sonst malloc-Absturz beim Freigeben) – beim Feature-Paket betraf das `BossFightModel` und `BossShakeCounter`, wie schon `AvatarCustomizationStore`. Spalten in `battle` heißen ohne Unterstrich (`bountybonus`, `winnerlevelup`).

## Karte

- **Karte:** `interactionModes [.rotate, .zoom]` + Zurückspringen auf den Spieler (`recenter`). `MapCameraBounds` nicht mit
  gleichem Min/Max setzen – dann landet der Spieler am Bildschirmrand.

## Figuren & 3D

- **3D:** keine eigenen SceneKit-Shader (Magenta auf echten Geräten); nur ein 3D-Fenster gleichzeitig (`CharacterRenderGate`).
- **Figuren ändern:** Quelle ist `Character3D/pipeline/char/preview/upgrade.js`, exportiert von `char/export.html` (Reihenfolge = roster + starter, danach SKINS). Nach jeder Änderung Prüfblatt mit `char/review.mjs` (mehrere Winkel) bzw. `char/compare.mjs` (alt gegen neu) ansehen. `Character3D` ist **kein git-Repo** – vor größeren Änderungen selbst sichern (zuletzt `Character3D/_backup_char_2611071`). Karten-Sprites hoher Figuren (Merlo, Hayato) mit der H=400-Variante von `render_map` rendern und oben zuschneiden – die App erlaubt höchstens 265 px.
- **Skins aus Spielerfolgen (08.11.):** Requirement `BOUNTIES` (Kopfgeldjäger, 5 kassierte Kopfgelder), `SHARDS` (Kristall-Ragnar, 60 Riss-Splitter) und `SECRET` (Glitch) in `CharacterCatalog`. Export-Index in der `SKINS`-Liste von `upgrade.js`: 10 Blitzritter, 11 Kopfgeldjäger, 12 Glitch, 13 Riss-Wächter, 14 Kristall-Ragnar. Der Boss-Sprite ist mit einer Kopie von `render_map` gerendert (W 384, H 480, Sheet 6144×377), die Pipeline-Datei selbst blieb unverändert.
- **Riss-Wächter neu bauen (Gelenke):** Das Modell `Characters/RissWaechter.scn` hat einen Knoten pro Glied (torso, head, eye, pupil, jaw, cracks, armL/R, foreL/R, legL/R, rift), `BossStage.build()` (`Views/Boss3DView.swift`) sucht „torso“. Den Boss deshalb **nicht** mit dem normalen Export (`export.mjs` + `build_scn.swift`) neu bauen – ohne Glied-Knoten findet die Bühne keinen „torso“ und die App zeigt nur das Standbild. Richtig, aus `Character3D/pipeline/char/`: `node export_rig.mjs '[[13,"RissWaechter"]]'` → `export/RissWaechterRig.json`, dann `swift ../build_rig_scn.swift export RissWaechter` → `export/RissWaechter.scn`, nach `Swift/Challengr/Challengr/Characters/` kopieren. Quelle der Glieder: in `upgrade.js` hat jedes Teil des Boss-Eintrags ein `limb`, die Gelenke stehen in `RISS_RIG` (Glied → Elternglied + Drehpunkt, `rig: RISS_RIG` im `SKINS`-Eintrag); `export.html` hat dafür `exportRigJSON` (der normale Export ignoriert `limb`). Sicherung vorher: `Character3D/_backup_riss_2611131`.

## Sticker & Skins

- **Sticker:** Neuer Sticker = Eintrag in `Stickers.all` (App) **und** `control.StickerCatalog.FALLBACK` (Backend, Ersatz-Emoji muss in `GameSocket.EMOTES` stehen; bewegte zusätzlich in `ANIMATED` bzw. `Stickers.animatedIds`) + Imageset `Sticker_<id>` (256 px, `sips -Z 256` + `pngquant`); die Tests vergleichen beide Listen. Bei einem neuen Sticker auch die letzte Album-Stufe in `StickerCatalog.STAGES` (= volles Album, goldener Rahmen) auf die neue Anzahl setzen – ein Test prüft das; wer den Rahmen schon hat, behält ihn. Erst Backend deployen, dann App. Im Test-Harness ist `WIN_DROP_PERCENT` nach `sync_backend.sh` per Hand auf 100 gesetzt (jeder Liga-Sieg bringt einen Sticker), live bleibt es bei 25. `Werbevideo/fightvideo/sticker.mjs <ids>` nummeriert die Ausgabe neu ab `01_` (überschreibt also nicht, erzeugt aber falsch benannte Dateien) – WhatsApp-Originale gesichert in `Werbevideo/sticker/_sicherung_whatsapp_2026-11-04/`. Animierte für die App: Einzelbilder per ImageIO aus `animiert/*.webp` holen, auf 256 px, `img2webp -lossy -q 65 -d 100`.
- **Neuer Skin:** Eintrag in `CharacterCatalog` (Backend, Requirement TROPHIES) **und** `GameCharacter` (App, `skinOf`/`base`/`skins`); erst Backend deployen, dann App. Alte Apps zeigen statt des Skins eine Ersatzfigur.

## Features testen (Riss-Wächter, Chaos-Stunde, Übungsmodus, Tag/Nacht, Push)

- **Riss-Wächter live testen:** Bosse tauchen nur 15–20 Uhr zufällig auf – zum Testen `POST /api/bosses/spawn` mit **Admin-Login** (Realm-Rolle `admin`) und Body `{"place","latitude","longitude"}` (noch kein Knopf im Dashboard). Beitritt nur im Umkreis von 250 m der **Server-Position**, der Kampf startet erst ab 2 Kämpfern (allein ist er nicht zu schaffen). Bosse liegen nur im Speicher: Nach einem Neustart des Backends (z. B. Deploy) sind alle Bosse weg.
- **Ausweichen beim Riss-Schlag:** Wischen zur Seite (mit VoiceOver ein Knopf). Die App beendet das Ausweich-Fenster 0,15 s früher als der Server (`BossFightModel.slamSafety`), weil der Server ab dem Abschicken zählt.
- **Chaos-Stunde testen:** Start und Regel werden aus dem Datum berechnet (keine Tabelle) – in Tests mit `ChaosService.override` festlegen. `STICKER_RAIN` bringt höchstens 10 Sticker pro Tag.
- **Übungsmodus testen:** kein zweiter Spieler nötig – Münz-Menü → „Üben“ (Hantel). Der Bot `practice-bot` zählt nirgends (Trophäen, Sticker, Aufgaben, Events, Rangliste, Suche, Verlauf bleiben unberührt) – neue Auswertungen müssen ihn ebenfalls ausschließen.
- **Tag/Nacht testen:** Debug-Builds nehmen `AUDIT_FAKE_TIME` (ISO 8601) als Uhrzeit (`SkyCycle.now()`).
- **Push testen ohne Apple-Schlüssel:** im Simulator `xcrun simctl push <UDID> at.htl.leonding.challengr.binder <datei>.json` mit `{"Simulator Target Bundle":"…","aps":{"alert":{"title":"…","body":"…"}},"kind":"GIFT"}` (App vorher in den Hintergrund). Der Server pusht nur an Spieler ohne offene Verbindung – zum Testen also die App ganz schließen. Herausforderungen verfallen nach 60 s; die Anfrage wird beim Öffnen nachgeliefert, wenn sie noch läuft.
- **Glitch nicht verraten:** Im Tester-Text steht nur „es gibt ein Geheimnis“ – wie man die geheime Figur freischaltet, wird nicht verraten (im Editor nur „???“). Nur *fertig gespielte* Übungs-Quiz-Shows zählen, Aufgeben nicht.

## Test-Setup (TestHarness, zwei Simulatoren, UI-Tests, Port 8080)

- **Zwei Simulatoren zum Selbsttesten** (seit 06.11. mit Skripten im TestHarness): `./backend_neu.sh` (Backend aus dem Repo + Harness-Patch, startet, **leert die DB**), `./seed.sh` (Basti/Mia, Freundschaft, Coins, Sticker, Geschenk; `--crowd` = 10 Statisten), `./sims_starten.sh` (`--build` nach Swift-Änderungen). Simulatoren „Challengr Tests“ (A, Basti) und „Challengr Demo B“ (B, Mia). Oder den Agenten `sim-vorbereiter` beauftragen. Bildschirme automatisch prüfen: Agent `ui-pruefer` (UI-Test mit `Audit.shot`, `TEST_RUNNER_SHOT_DIR` genau so schreiben).
- **UI-Tests im TestHarness:** Sheets aus dem Münz-Menü (Trophy Road, Shop, Einstellungen) öffnen sich in XCUITests oft nicht –
  die Trophy Road lässt sich in der Harness-Kopie über `AUDIT_TROPHY_ROAD=<playerId>` direkt starten. NavigationLinks per Koordinate antippen.
  Das Harness-Backend wird von `sync_backend.sh` überschrieben (eigene Test-Patches dann neu einspielen).
- **Port 8080 lokal:** Manchmal läuft dort eine andere Anwendung (anderes Projekt). Das Test-Backend dann mit `-Dquarkus.http.port=8081` starten und die Proxy-Datei anpassen; die fremde Anwendung nicht beenden.
- **Entwickler-Demos ohne Login (nur Debug):** `AUDIT_TOON_DEMO=1` (Cartoon-Karte), `AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake` (Challenge mit Erklärung), `AUDIT_RESULT_DEMO=win|lose|draw|friendly` (Ergebnis-Screen, „Weiter“ spielt ihn erneut ab), `AUDIT_BOSS_DEMO=full|waiting|fight|question|slam|finale|roar|won|escaped` (Riss-Wächter-Kampf ohne Server, `BossFightDemo` in `Views/ChallengeDemo.swift`: `full` spielt einen ganzen Kampf im Zeitraffer, die anderen bleiben in ihrer Szene; eigene Schläge zählen dort nicht). Lokales Test-Backend auf Port **8081** (8080 belegt ein anderes Projekt).

**Lokales Test-Setup (nicht im Repo):** `~/Developer/ChallengrProjekt/TestHarness/` – Kopie der App mit UI-Test-Target,
lokales Backend (Test-Profil, Port 8080), scriptbarer Gegner `opponent.mjs` (Port 9099), UI-Tests
(`GameplayTests`, `LeagueTests`, `SafetyTests`, `DemoTests` für Zwei-Simulator-Demos). Ablauf in `TestHarness/README.md`.
Demo-Videos: `~/Developer/ChallengrProjekt/Challengr_Demo_1_Liga_und_Friendly.mp4`, `…_Demo_2_Privatsphaere.mp4`.
