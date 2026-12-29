---
titel: Stolperfallen: Backend
stand: 2026-12-29 20:12
code:
  - Backend/challengrbackend/src/main/java/control/PushService.java
  - Backend/challengrbackend/src/main/java/control/ProdSecretsGuard.java
  - Backend/challengrbackend/src/main/java/boundary/PlayerRessources.java
  - Backend/challengrbackend/src/main/java/control/PlayerRepository.java
  - Backend/challengrbackend/src/main/java/entity/Player.java
  - scripts/deploy-cloud.sh
  - k8s/backend.yaml
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: Backend

- **Pfad-Konflikte im Backend:** Eine Klasse mit `@Path("/api/admin/players")` (Sperren) „schluckt“ alle Pfade darunter – neue Admin-Endpunkte deshalb unter eigenem Pfad (z. B. `/api/admin/corrections/{id}`); Klassen mit `@Path("/api")` nicht mit `/api/admin/...` mischen (→ 404).
- **Push-Texte sind `loc-key`:** In `PushService` ist der deutsche Satz der Schlüssel im String-Katalog der App (`%@` = Name/Zahl aus `loc-args`). Neuer oder geänderter Push-Text → Eintrag mit Englisch per `node scripts/katalog.mjs eintragen` (wird `manual`), sonst sehen englische Spieler Deutsch; `node scripts/pruefen.mjs server` meldet fehlende. Chaos-Regeln haben pro Regel eigene Schlüssel (Titel und Beschreibung aus `ChaosService`).
- **FCM-Daten ohne `from`:** Der Name ist bei Firebase reserviert, Google lehnt solche Nachrichten ab. Das Feld heißt `from_id` (`PushService.fcmMessage`, seit 29.12.).
- **Server-Texte in der App:** `throw new WebApplicationException("Text", status)` schickt einen **leeren Body**, der Text landet nur im Log – die App zeigt dort eigene Texte. In der App kommen nur an: `battle-rejected.reason` (`BattleRejectedException` im BattleService), Shop `PurchaseResultDTO.message`, Umbenennen (NameFilter-Texte, „Den Namen gibt es schon …“), `trashTalk`, Aufgaben/Events (`QuestCatalog`, Event-Tabelle), Chaos-Titel/-Beschreibung, Challenge-Texte und „Zuletzt aktiv: JJJJ-MM-TT“. Diese gehen in der App über `ServerText.localized(...)` (nur bei der Anzeige, die App vergleicht z. B. auf „Unentschieden!“/„GG!“) und brauchen einen Katalog-Eintrag mit Englisch (`katalog.mjs eintragen`). Neue Server-Texte dieser Art → `node scripts/pruefen.mjs server` meldet sie. Im Dashboard angelegte Events/Aufgaben bleiben auf Englisch deutsch.
- **Coins und Trophäen buchen:** immer über `PlayerRepository.lockFresh(id)` (sperrt und lädt neu), bei zwei Spielern nach ID sortiert. Ein `find` mit Sperre reicht nicht: War der Spieler in der Transaktion schon geladen, rechnet man mit dem alten Wert. `Player` hat `@DynamicUpdate`, damit Standort-Meldungen nur ihre eigenen Spalten schreiben; nicht entfernen (Tests: `ParallelBookingTest`, `PlayerConcurrentUpdateTest`).
- **„Nur einmal“-Regeln** (Geschenk abholen, 1 Geschenk pro Freund und Tag, Start-Paket) genauso: erst den Spieler oder die Zeile sperren, dann prüfen, dann schreiben. Vorher gab ein Geschenk bei gleichzeitigen Anfragen bis zu 6 Sticker (Test: `StickerRaceTest`).
- **H2 ist bei Sperren ungenau:** Nach dem Warten auf eine Zeilensperre sieht H2 in etwa 0,5 % der Fälle noch den alten Stand (270 von 51.012), PostgreSQL nie (0 von 1.852, gemessen am 29.12.). Solche Tests dürfen einzelne Ausreißer haben; im Zweifel gegen einen PostgreSQL-Container prüfen (`-Dquarkus.datasource.db-kind=postgresql` und JDBC-Adresse).
- **Konfig-Defaults:** `${ENV:...}` in `@ConfigProperty(defaultValue=…)` wird **nicht** aufgelöst – solche Werte in `application.properties` setzen.
- **Prod-Wächter:** Das Backend startet in Prod absichtlich nicht mit Standard-Passwörtern oder mit
  `challengr.auth.trust-player-header=true`. Fehlt ein Secret → Pod in CrashLoop (so war es 10.–12.10.).
- **Dev/Test ohne Keycloak:** Im Test-Profil gilt der Header `X-Player-Id` (+ `X-Player-Roles: admin`) als Login;
  die App schickt ihn in Debug-Builds, wenn `AUDIT_PLAYER_ID` gesetzt ist. In Prod wirkungslos.
- **Name des Spielers:** nur über `PUT /api/players/{id}/name` änderbar. Die App schickt bei Standort-Updates und beim Login
  den Keycloak-Benutzernamen mit – der Server ignoriert ihn dort absichtlich (sonst würde jede Umbenennung überschrieben).
- **Postgres-Spaltennamen** in Prod ohne Unterstrich (`highesttrophies`, `winnerpointsdelta`, `reporterid` …).
- **Neue Umgebungsvariablen/Secrets brauchen `kubectl apply`:** `scripts/deploy-cloud.sh` macht nur einen `rollout restart` und übernimmt keine Änderungen aus `k8s/backend.yaml`. Neue Variable (z. B. aus einem neuen Secret) → erst `kubectl apply -f k8s/backend.yaml`, dann prüfen, ob sie im Pod gesetzt ist (nur den Namen anzeigen, nie den Wert).
