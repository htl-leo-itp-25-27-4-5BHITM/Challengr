# Stolperfallen

Alle bekannten Stolperfallen nach Themen. Die wichtigsten Einzeiler stehen zusätzlich in `docs/PROJEKT_STAND.md` Abschnitt 7 (hier jeweils die Langfassung). Vor dem Deployen, dem TestFlight-Upload und der Arbeit an Dashboard, Figuren, Stickern oder Tests den passenden Abschnitt lesen.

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
- **Push-Texte sind `loc-key`:** In `PushService` ist der deutsche Satz der Schlüssel im String-Katalog der App (`%@` = Name/Zahl aus `loc-args`). Neuer oder geänderter Push-Text → Eintrag mit Englisch per `node scripts/katalog.mjs eintragen` (wird `manual`), sonst sehen englische Spieler Deutsch; `node scripts/pruefen.mjs server` meldet fehlende. Chaos-Regeln haben pro Regel eigene Schlüssel (Titel und Beschreibung aus `ChaosService`).
- **Server-Texte in der App:** `throw new WebApplicationException("Text", status)` schickt einen **leeren Body**, der Text landet nur im Log – die App zeigt dort eigene Texte. In der App kommen nur an: `battle-rejected.reason` (`BattleRejectedException` im BattleService), Shop `PurchaseResultDTO.message`, Umbenennen (NameFilter-Texte, „Den Namen gibt es schon …“), `trashTalk`, Aufgaben/Events (`QuestCatalog`, Event-Tabelle), Chaos-Titel/-Beschreibung, Challenge-Texte und „Zuletzt aktiv: JJJJ-MM-TT“. Diese gehen in der App über `ServerText.localized(...)` (nur bei der Anzeige, die App vergleicht z. B. auf „Unentschieden!“/„GG!“) und brauchen einen Katalog-Eintrag mit Englisch (`katalog.mjs eintragen`). Neue Server-Texte dieser Art → `node scripts/pruefen.mjs server` meldet sie. Im Dashboard angelegte Events/Aufgaben bleiben auf Englisch deutsch.
- **Konfig-Defaults:** `${ENV:...}` in `@ConfigProperty(defaultValue=…)` wird **nicht** aufgelöst – solche Werte in `application.properties` setzen.
- **Prod-Wächter:** Das Backend startet in Prod absichtlich nicht mit Standard-Passwörtern oder mit
  `challengr.auth.trust-player-header=true`. Fehlt ein Secret → Pod in CrashLoop (so war es 10.–12.10.).
- **Dev/Test ohne Keycloak:** Im Test-Profil gilt der Header `X-Player-Id` (+ `X-Player-Roles: admin`) als Login;
  die App schickt ihn in Debug-Builds, wenn `AUDIT_PLAYER_ID` gesetzt ist. In Prod wirkungslos.
- **Name des Spielers:** nur über `PUT /api/players/{id}/name` änderbar. Die App schickt bei Standort-Updates und beim Login
  den Keycloak-Benutzernamen mit – der Server ignoriert ihn dort absichtlich (sonst würde jede Umbenennung überschrieben).
- **Postgres-Spaltennamen** in Prod ohne Unterstrich (`highesttrophies`, `winnerpointsdelta`, `reporterid` …).
- **Neue Umgebungsvariablen/Secrets brauchen `kubectl apply`:** `scripts/deploy-cloud.sh` macht nur einen `rollout restart` und übernimmt keine Änderungen aus `k8s/backend.yaml`. Neue Variable (z. B. aus einem neuen Secret) → erst `kubectl apply -f k8s/backend.yaml`, dann prüfen, ob sie im Pod gesetzt ist (nur den Namen anzeigen, nie den Wert).

## Dashboard

- **Dashboard:** CSS-Klasse `error` ist global (roter Kasten) – nicht für Status-Punkte verwenden; bei mehreren gleichzeitigen HTTP-Antworten `markForCheck()` statt `detectChanges()` (sonst NG0100). `package-lock.json` muss zu npm im Build-Container (node:20) passen – nach `npm install` ggf. per `docker run … node:20-alpine npm install --package-lock-only` neu erzeugen.
- **Test-Hilfen fürs Dashboard** (nur TestHarness): `TestHarness/harness-extras/` enthält erfundene Spieldaten und einen vorgetäuschten App-Store-Connect-Zugang – nach `sync_backend.sh` nach `backend/src/main/java/control/` kopieren.
- **Dashboard-Screenshot lokal:** `ng serve` mit einer Proxy-Datei auf `localhost:8080` (+ Header `X-Player-Id`/`X-Player-Roles: admin`)
  und vorher ein Fake-Token in `sessionStorage['challengr.dashboard.auth']` legen; neue Dateien in `public/` sieht `ng serve` erst nach Neustart.

## App & Swift

- **Englisch – Text im Katalog, aber trotzdem deutsch:** Eigene Bausteine (`GamePrimaryButton(title:)`, `GameStatTile`, `ChallengeIntro` …) nehmen `String`, nicht `LocalizedStringKey`. Ein Literal dort, nach `return` in `var title: String`, in Tupeln, Closures, nach `??` oder in `Text(frei ? name : "???")` wird nicht übersetzt → `String(localized:)` drumherum. `node scripts/pruefen.mjs englisch` findet solche Stellen.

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
- **Skins aus Spielerfolgen (08.11.):** Requirement `BOUNTIES` (Kopfgeldjäger, 5 kassierte Kopfgelder) und `SECRET` (Glitch) in `CharacterCatalog`. Export-Index in der `SKINS`-Liste von `upgrade.js`: 10 Blitzritter, 11 Kopfgeldjäger, 12 Glitch, 13 Riss-Wächter, 14 Kristall-Ragnar. Der Boss-Sprite ist mit einer Kopie von `render_map` gerendert (W 384, H 480, Sheet 6144×377), die Pipeline-Datei selbst blieb unverändert.
- **Riss-Wächter (Co-op-Boss) ausgebaut (02.12.):** Code, Kristall-Ragnar, Dashboard-Seite, Regeln und die Stolperfallen dazu (Boss mit Gelenken neu bauen, live testen) liegen im Branch `backup/riss-waechter` bzw. Tag `riss-waechter-letzter-stand` (`git show riss-waechter-letzter-stand:docs/STOLPERFALLEN.md`). In der Live-DB bleiben die Spalte `player.rift_shards` und `custom_spot.expires_at` (alte Riss-Checkpoints zählen nach Ablauf nicht mehr).

## Sticker & Skins

- **Sticker:** Neuer Sticker = Eintrag in `Stickers.all` (App) **und** `control.StickerCatalog.FALLBACK` (Backend, Ersatz-Emoji muss in `GameSocket.EMOTES` stehen; bewegte zusätzlich in `ANIMATED` bzw. `Stickers.animatedIds`) + Imageset `Sticker_<id>` (256 px, `sips -Z 256` + `pngquant`); die Tests vergleichen beide Listen. Bei einem neuen Sticker auch die letzte Album-Stufe in `StickerCatalog.STAGES` (= volles Album, goldener Rahmen) auf die neue Anzahl setzen – ein Test prüft das; wer den Rahmen schon hat, behält ihn. Erst Backend deployen, dann App. Im Test-Harness ist `WIN_DROP_PERCENT` nach `sync_backend.sh` per Hand auf 100 gesetzt (jeder Liga-Sieg bringt einen Sticker), live bleibt es bei 25. `Werbevideo/fightvideo/sticker.mjs <ids>` nummeriert die Ausgabe neu ab `01_` (überschreibt also nicht, erzeugt aber falsch benannte Dateien) – WhatsApp-Originale gesichert in `Werbevideo/sticker/_sicherung_whatsapp_2026-11-04/`. Animierte für die App: Einzelbilder per ImageIO aus `animiert/*.webp` holen, auf 256 px, `img2webp -lossy -q 65 -d 100`.
- **Neuer Skin:** Eintrag in `CharacterCatalog` (Backend, Requirement TROPHIES) **und** `GameCharacter` (App, `skinOf`/`base`/`skins`); erst Backend deployen, dann App. Alte Apps zeigen statt des Skins eine Ersatzfigur.

## Features testen (Chaos-Stunde, Übungsmodus, Tag/Nacht, Push)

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
- **Quiz-Tests und die echte Chaos-Stunde:** Die Chaos-Stunde richtet sich nach Datum und Uhrzeit (14–20 Uhr). Bei „Mega-Quiz“ hat die Quiz-Show 6 statt 4 Fragen, und Tests mit 4 Runden wurden rot (09.12., 14:43–15:43). `GameSocketTest` und `PracticeBotTest` setzen deshalb `ChaosService.override = GIANTS` (wirkt nur auf die Optik). Neue Test-Klassen mit Battles genauso.
- **Port 8080 lokal:** Manchmal läuft dort eine andere Anwendung (anderes Projekt). Das Test-Backend dann mit `-Dquarkus.http.port=8081` starten und die Proxy-Datei anpassen; die fremde Anwendung nicht beenden.
- **Entwickler-Demos ohne Login (nur Debug):** `AUDIT_TOON_DEMO=1` (Cartoon-Karte), `AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake` (Challenge mit Erklärung), `AUDIT_RESULT_DEMO=win|lose|draw|friendly` (Ergebnis-Screen, „Weiter“ spielt ihn erneut ab). Lokales Test-Backend auf Port **8081** (8080 belegt ein anderes Projekt).

**Lokales Test-Setup (nicht im Repo):** `~/Developer/ChallengrProjekt/TestHarness/` – Kopie der App mit UI-Test-Target,
lokales Backend (Test-Profil, Port 8080), scriptbarer Gegner `opponent.mjs` (Port 9099), UI-Tests
(`GameplayTests`, `LeagueTests`, `SafetyTests`, `DemoTests` für Zwei-Simulator-Demos). Ablauf in `TestHarness/README.md`.
Demo-Videos: `~/Developer/ChallengrProjekt/Challengr_Demo_1_Liga_und_Friendly.mp4`, `…_Demo_2_Privatsphaere.mp4`.
