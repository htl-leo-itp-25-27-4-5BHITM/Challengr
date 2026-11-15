# Challengr – Projektstand und Übergabe

Stand: **15. November 2026** · Branch `feature/liga-modus` (auf GitHub) · `main` am 05.11. per PR #160 auf denselben Stand gemergt (`7b212b5`)

Diese Datei fasst zusammen, worum es geht, wie alles läuft, was offen ist und worauf man achten muss.
Sie ist zum Weitermachen gedacht – für das Team und für eine neue Claude-Sitzung
(„Lies `docs/PROJEKT_STAND.md` und mach bei *Offene Punkte* weiter“).
Die Geschichte (alle Features mit Commits, frühere Deploys, Backups und Builds, die wichtigsten Aufträge) steht in `docs/projekt/CHRONIK.md` –
nur lesen, wenn man etwas Altes sucht.

---

## 1. Worum es geht

**Challengr** ist ein ortsbasiertes Multiplayer-Spiel fürs iPhone: Spieler sehen andere Spieler in der Nähe
auf einer 3D-Karte und fordern sie heraus.

- **Liga** (um Trophäen) mit zwei Spielarten:
  - **Quiz-Show**: 4 Wissensfragen à 15 s im animierten 3D-Fernsehstudio, Punkte für richtig + Tempo.
  - **Real-Life-Challenge**: der Server lost eine Challenge aus, die das iPhone misst (Sprint, Lautstärke, Kompass, Schütteln, Liegestütze, Kamera, Check-in-Spot).
- **Friendly**: Kategorie und Challenge frei wählbar, es geht um nichts; „Geschafft“/„Aufgeben“, kein Voting mehr. Die Quiz-Show gibt es seit 08.11. auch als eigene Friendly-Kachel (ohne Trophäen).
- Dazu: 10 freischaltbare 3D-Figuren (4 davon nur über Ränge der Trophy Road), Freunde, Geschenke, Shop (zurzeit geschlossen),
  Hotspot an der Schule mit täglichem Check-in, Emotes, animierte Trophy Road, Profil, Tag/Nacht-Zyklus auf der Karte.
  Seit 08.11. außerdem: Kopfgeld, Erzfeind, Chaos-Stunde, Figuren-Stufen, geheime Figur und der Co-op-Boss Riss-Wächter.

**Aktuelles Ziel:** Öffentlicher **TestFlight-Test an der eigenen Schule** (viele Tester, viele minderjährig).
Danach irgendwann App Store – dafür ist ein eigener Server statt der Schul-Cloud geplant.

**Vorgaben vom Team (wichtig für Entscheidungen):**
- Es soll ein **eigenes Projekt** sein, die Schule nicht nennen (Bundle-ID, Texte). Ausnahmen, die bleiben dürfen:
  die Server-URL `it220257.cloud.htl-leonding.ac.at` (bis zum eigenen Server) und der Hotspot „HTL Leonding“ im Spiel.
- Commits sind ausdrücklich erlaubt, sobald ein Teilschritt fertig und getestet ist. **Pushen nur nach Rückfrage.**
- Antworten/Doku auf Deutsch.

---

## 2. Aufbau

| Teil | Ort | Technik |
|---|---|---|
| iOS-App | `Swift/Challengr/` | SwiftUI, MapKit, SceneKit (3D-Figuren), Default Actor Isolation = MainActor |
| Backend | `Backend/challengrbackend/` | Quarkus 3.28 (Java 25), REST + Jakarta-WebSocket `/ws/game`, Hibernate/Panache, PostgreSQL, OIDC (Keycloak) |
| Admin-Dashboard | `Dashboard/` | Angular 21 mit SSR (Node-Server), Keycloak-Login (PKCE), liefert auch `/datenschutz.html` aus |
| WebApp | `WebApp/` | Vite; **für TestFlight abgeschaltet** (`k8s/webapp.yaml` → `replicas: 0`), schickt noch keinen Login |
| Deployment | `k8s/`, `scripts/` | Leo Cloud (Kubernetes, Namespace `student-it220257`), Images auf ghcr.io |

**Server:** `https://it220257.cloud.htl-leonding.ac.at` – Ingress: `/auth` → Keycloak, `/api` + `/ws` → Backend, `/` → Dashboard.

**Auth:** Keycloak-Realm `challengr`. Spieler-ID = Token-Claim `sub`. Clients: `challengr-ios` (App, PKCE),
`challengr-dashboard` (Dashboard, PKCE), `challengr-backend` (Token-Prüfung), `challengr-admin-api`
(Service-Account mit `manage-users`/`view-users` für Sperren und Konto-Löschen). Realm-Rolle `admin` = Dashboard-Zugriff
(aktuell Benutzer `test`; besser: eigene Konten mit Rolle `admin`).

---

## 3. Was gebaut wurde

Alle Features mit Commits stehen chronologisch in `docs/projekt/CHRONIK.md`. Hier nur die Regeln, die man zum Arbeiten braucht.

**Trophäen-Regel (`control/TrophyMath`):** Sieg +30 / Niederlage −20 bei gleich vielen Trophäen; pro 25 Trophäen, die der Verlierer
mehr hat, +1 für beide Seiten (Außenseiter-Sieg bringt mehr, Favorit verliert mehr). Sieg 10–50, Verlust 5–40, nie unter 0.
Unentschieden/Friendly: nichts. Ränge (`reference-data.sql`): Quitter 0, Punchbag 100, Scrapper 200 (Start), Contender 350,
Tryhard 600, Brawler 950, Dueler 1400, Challengr 2000+ (nach oben offen).

**Punkte vs. Trophäen:** Trophäen = Liga-Rang – das Einzige, was die App zurzeit zeigt. Punkte (Währung für den späteren Shop) sammelt der Server weiter im Hintergrund (Liga-Sieg = Trophäen-Gewinn, Hotspot-Check-in), angezeigt werden sie erst wieder, wenn der Shop öffnet.

### TestFlight-Sicherheits-Checkliste (`docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md`)
| Punkt | Commit | Umsetzung |
|---|---|---|
| A1 Datenbank bleibt | `177e4dd` | `%prod`: `schema-management=update`; Stammdaten in `reference-data.sql`, `ReferenceDataSeeder` legt sie nur an, wenn sie fehlen |
| A2 Login-Pflicht | `53a775f`, `aa753fb` | alle persönlichen Endpoints `@Authenticated`, fremde IDs → 403 (`security/CurrentPlayer`); App: `Services/AuthSession.swift` (`API.data`) hängt Bearer-Token an, erneuert es, bei 401 zurück zum Login |
| A3 Admin nur für Admins | `53a775f`, `6726bd6` | `@RolesAllowed("admin")`; Dashboard mit Keycloak-Login |
| A4 WebSocket mit Login | `53a775f` | Login beim Upgrade, `?playerId=` wird ignoriert; Logs nur mit Nachrichtentyp |
| A5 Standortschutz | `53a775f` | nearby: eigene gespeicherte Position, max. 300 m, nur aktive/sichtbare, Koordinaten auf ~50 m gerundet; fremde Profile ohne Koordinaten; „Unsichtbar“ |
| A6 Secrets | `177e4dd`, `3399ed1` | keine Fallback-Passwörter in Prod; `ProdSecretsGuard` verweigert den Start mit Standardwerten; `scripts/rotate-secrets.sh` |
| A7 iOS | `1735fad` | Berechtigungstexte, `PrivacyInfo.xcprivacy`, `ITSAppUsesNonExemptEncryption = NO`, nur iPhone |
| B1 Konto löschen | `db3d4da` | `DELETE /api/players/me` + Keycloak-Konto; Battles anonymisiert („Gelöschter Spieler“) |
| B2 Melden/Blockieren | `b8d7f25` | `/api/safety/…`, Server setzt Blockierung überall durch, Namensfilter, Dashboard-Seite „Meldungen“ |
| B3 Datenschutz | `76b8085`, `918ffc8`, `892b3a0` | `/datenschutz.html` (Dashboard/public), Onboarding-Schritt mit Altersbestätigung ab 14 |
| B4 Speicherdauer | `db3d4da` | Konten nach 365 Tagen Inaktivität gelöscht |
| B5 Prüfer-Zugang | `05219c0` | Konto `applereview` + Übungsmodus gegen den Trainings-Dummy (Bot), kein zweiter Spieler nötig; offen: App-Review-Notiz in App Store Connect |

### TestFlight-Upload
| Commit | Inhalt |
|---|---|
| `1a98552`, `892b3a0` | Release-Bundle-ID **`com.challengrapp.challengr`** (Debug bleibt `at.htl.leonding.challengr.binder`), `scripts/upload-testflight.sh` |

---

## 4. Aktueller Stand (live)

**Leo Cloud** – Backend seit 15.11. (13:11) mit Stand `81ed8bd` (Riss-Wächter mit Gelenken und neuem Kampf-Bildschirm, `boss-end` schickt zusätzlich Platz `rank` und Kämpferzahl `ranked`; Backup vorher, Log ohne Fehler, keine neuen Spalten/Tabellen; laufende Bosse sind durch den Neustart weg), Dashboard seit 09.11. (23:02) mit Stand `76931f5` (Dashboard-Seite Riss-Wächter + temporäre Checkpoints). Frühere Deploys: `docs/projekt/CHRONIK.md`.
- Backend, Dashboard (ruhiges Design, Analysen unter `/`, Feedback unter `/feedback` mit PDF-/ZIP-Export), Keycloak, Postgres laufen; WebApp aus.
- **TestFlight-Feedback ist eingerichtet und funktioniert** (19.10.): API-Schlüssel „Challengr Dashboard“, Rolle Developer, Key-ID `5837P8K647`, Issuer-ID `e9807cf3-c20e-4a1d-b21e-036f205c8e5d` (beide nicht geheim; geheim ist nur die .p8-Datei). Liegt im Secret `challengr-asc`.
- Tagesaktivität (`player_activity`) wird erst seit 16.10. erfasst – Verläufe davor sind aus Battles/Check-ins nachgerechnet.
- Postgres- und Keycloak-Admin-Passwort am 12.10. neu gesetzt (`rotate-secrets.sh`).
- Keycloak 24 (läuft mit `start-dev`, Daten in Postgres): Selbst-Registrierung **an**, „Verify email“ **aus** (kein Mailserver eingetragen).
  Admin mit 2FA (Authenticator-App). Benutzer `test` (Admin-Rolle): am 15.10. sollte 2FA entfernt und ein neues Passwort gesetzt werden –
  falls erledigt, liegt es im Schlüsselbund „Challengr Dashboard test“.
- Spieler (Stand 14.10.): 8 Konten. `bin_der_dominik` wurde zum Testen per Hand auf 1342 Trophäen gesetzt → daraufhin
  **offene Meldung** von `mskes07` („zu viele Trophäen“) im Dashboard – einfach „Erledigt“, nicht sperren.
- Backups vor jedem Deploy in `~/Developer/ChallengrProjekt/Backups/` (lokal, nicht im Repo), neuestes `challengr-20261115-1308-vor-boss-animation.sql.gz`; dazu nächtliche Backups im Volume `challengr-backup-pvc`. Alle Backups: `docs/projekt/CHRONIK.md`.

**Apple:**
- Apple Developer Program (Individual, Sebastian Lehner), **Team-ID `9CK2N38H9M`**, Verlängerung 13.10.2027 (Auto-Renew an).
- App Store Connect: App „Challengr“, SKU `challengr-ios`.
- TestFlight-Gruppen: intern **„Team“**, extern **„Schule“** (2 Tester). Testinformationen inkl. `applereview`-Login ausgefüllt.
- Aktueller Build: **`2611151315`** (15.11., 13:25 hochgeladen: Riss-Wächter mit beweglichem Boss und neuem Kampf-Bildschirm, ersetzt `2611112301`) – selbst testen, dann der Gruppe „Schule“ zuweisen. Das Backend dazu ist live und mit alter wie neuer App verträglich. Text für „Was soll getestet werden?“: `docs/TESTFLIGHT_TESTER_TEXT.md`. Alle früheren Builds: `docs/projekt/CHRONIK.md`.

**Git:** `feature/liga-modus` ist auf GitHub bis `d786ead` (11.11.) aktuell (lokal 6 Commits davor, noch nicht gepusht: Riss-Wächter `4ac56f4`, `81ed8bd`, `c710fdd` und Doku) und wurde am 05.11. per PR #160 nach `main` gemergt (Merge-Commit, alle Einzel-Commits bleiben sichtbar). GitHub-Insights (Commits-Grafik) zählt nur `main` – neue Arbeit also wieder per PR mergen.

**Wo die Passwörter liegen** (nie im Repo):
| Schlüsselbund-Eintrag (macOS) | Wofür |
|---|---|
| Challengr Leo Cloud Postgres | Datenbank |
| Challengr Leo Cloud Keycloak-Admin | Keycloak-Admin-Konsole (`…/auth/admin`, Benutzer `admin`) |
| Challengr Apple-Prüfer-Account | App-Login `applereview` |
| Challengr Dashboard test | Dashboard-Login `test` (nur, wenn am 15.10. so gespeichert) |

Der **APNs-Push-Schlüssel** (Key ID `Q2JV5PL6S8`, Team `9CK2N38H9M`) liegt im Kubernetes-Secret `challengr-apns` (vom Nutzer angelegt, Claude darf keine Secrets schreiben).
**Bitwarden (in Arbeit):** Alle Challengr-Zugangsdaten sollen in den Bitwarden-Ordner „Challengr“ – Import-Skript `~/Developer/ChallengrProjekt/bitwarden_import.sh` (siehe Offene Punkte). Danach ist Bitwarden die Hauptquelle.
Der **App-Store-Connect-API-Schlüssel** (.p8) liegt nur im Kubernetes-Secret `challengr-asc` (Issuer-ID, Key-ID, Schlüssel) –
die .p8-Datei selbst sicher aufheben, Apple lässt sie nur einmal herunterladen.

Anzeigen: `security find-generic-password -s "<Eintrag>" -w`. Postgres/Keycloak-Admin stehen zusätzlich im
Kubernetes-Secret `challengr-secrets`. Verloren? `./scripts/rotate-secrets.sh` setzt neue.

---

## 5. Offene Punkte (in dieser Reihenfolge)

Stand 15.11. Der öffentliche TestFlight-Test läuft: Der Link ist aktiv, Schüler spielen bereits.
Ältere Status-Notizen (bis 11.11.) stehen im Archiv von `docs/projekt/CHRONIK.md`.

**Erledigt der Nutzer (Claude kann oder darf es nicht):**
1. **Build `2611151315` zu zweit am echten iPhone testen:** Boss antippen, beim Riss-Schlag zur Seite wischen, Schreien im Finale,
   flüssige Animation, kein Magenta. Der neue Kampf wurde bisher nur in der Simulator-Demo (alle Szenen) angesehen, nicht auf einem
   iPhone und nicht mit zwei Spielern gegen den echten Server. Riss-Wächter zum Testen: Dashboard → Riss-Wächter → „Riss hier öffnen“.
   Push gleich mitprüfen (steckt seit `2611060850` im Build): Mitteilungen erlauben, App *ganz schließen*, sich von einem Freund
   herausfordern/beschenken lassen → kommt die Mitteilung, öffnet ein Tipp das Richtige? Danach kann Claude prüfen, ob sich das
   Gerät angemeldet hat (`select count(*) from push_token;` > 0).
2. **Den neuen Build der Gruppe „Schule“ zuweisen** und den Tester-Text aus `docs/TESTFLIGHT_TESTER_TEXT.md` einfügen.
3. **App-Review-Notiz in App Store Connect** (B5), falls noch nicht geschehen: „Tap the coin button at the bottom → dumbbell icon
   (Üben) to play a full battle against a bot – no second player needed.“
4. **Pushen und PR `feature/liga-modus` → `main`:** Lokal liegen 6 Commits vor `origin` (Pushen nur nach Rückfrage). Seit dem Merge
   von #160 (05.11.) liegen neue Commits nur auf `feature/liga-modus`, GitHub-Insights zählt aber nur `main`.
5. **Bitwarden:** `zsh ~/Developer/ChallengrProjekt/bitwarden_import.sh` ausführen → baut eine Import-Datei aus den Kubernetes-Secrets,
   dem Schlüsselbund und der APNs-.p8, in Bitwarden unter Einstellungen → Tresor → „Einträge importieren“ (Format „Bitwarden (json)“)
   einlesen, im Terminal Enter → Datei wird gelöscht. Danach `~/Downloads/AuthKey_Q2JV5PL6S8.p8` löschen, `AuthKey_5837P8K647.p8`
   (falls noch in den Downloads) ebenfalls in Bitwarden, und Claude Bescheid geben (dann: „Wo die Passwörter liegen“ auf Bitwarden
   umstellen, Skript löschen).
6. **Dashboard-Feedback abhaken:** erledigt sind „Overlay verbessern/schöner“ (2×), „Alle Emojis“ (→ 48), „Länderkompass hängt bei 3“,
   „Name schwer zu finden“, „Gegner-Antwort sehen“, „Spieler ineinander“, „keine Markierung bei Dailys“, „Beta-Skin“ und die
   9 Einträge vom 13.–19.10. Die Meldung von `mskes07` zu `bin_der_dominik` auf „Erledigt“ (nicht sperren).
7. **Nächtliches Backup bestätigen:** `BackupService` sichert seit 24.10. jede Nacht um 3:00 ins Volume `challengr-backup-pvc` –
   im Dashboard unter System → Backups nachsehen, ob täglich eins dazukommt.
8. **Dashboard-Zugang:** 2FA bei `test` löschen oder besser eigene Konten mit Rolle `admin`.
9. **Instagram `challengr.game` prüfen**, falls noch nicht geschehen: Am 14.10. lagen im Gmail-Postfach Mails „New login … Samsung
   SM-A556B/SM-A566B“ und „password has been changed“. War das nicht das Team: Passwort ändern, 2FA an.

**Vor dem Test an der ganzen Schule** (Testplan: erst die 5. Klassen für 1–2 Wochen, Link nur in deren Klassen-Chats, Tester-Limit
z. B. 150; dann die ganze Schule mit Plakat und Mail an den Professor):
- **Mailserver in Keycloak** (Realm **challengr** → Realm settings → Email; z. B. Gmail mit App-Passwort, `smtp.gmail.com:587`,
  StartTLS; *Save*, dann *Test connection*). Danach „Verify email“ wieder an. Ohne Mailserver geht „Passwort vergessen“ nicht –
  solche Fälle im Keycloak-Admin manuell zurücksetzen. Keycloak 24 kann keine Login-Codes per Mail – wer „einen Code“ verlangt
  bekommt, hat 2FA (Authenticator) am Konto. Danach möglich: Mail ans Team bei neuer Meldung (Backend bräuchte dasselbe
  Gmail-App-Passwort als Secret).
- **Keycloak auf `start` statt `start-dev`** (`k8s/` Keycloak-Deployment; braucht Hostname-/Proxy-Einstellungen, vorher Backup).
- **Moderation/Sicherheit:** eigene Admin-Konten, pflegbarer Namensfilter – Nutzer hat noch nicht entschieden.

**Demnächst:** Das Beta-Event endet am 30.11. – danach ist der Event-Tab leer bis zum nächsten Event (`QuestCatalog.EVENTS`).

**Android-Version:** Plan `docs/projekt/Android-Fable-Plan.md`, Stand `docs/projekt/Android-Stand.md` (Stand 14.11.: noch nicht begonnen).

**Braucht eine Entscheidung:**
- Nächste Figur (auch Feedback-Wunsch „mehr weibliche Figuren“): Entwürfe **Kira** (Kunoichi), **Riot** (Rockerin), **Valka** (Walküre)
  und Frost in `Character3D/entwuerfe_spielerinnen/` (Code `Character3D/pipeline/char/preview/entwuerfe.js`, rendern aus `char/`:
  `node preview/entwuerfe.mjs <ordner>`; ältere Vorlagen Vex/Blaze/Nova/Raven in `maedels.js`) – umsetzen mit dem Agenten
  `figuren-pipeline`, z. B. als Belohnung des nächsten Events.
- Aus dem Feedback: Trophäen für Events (Vorschlag: nein, verzerrt die Liga – lieber Sticker/Coins), Musik pro Challenge, eigene
  Quizfragen einreichen (mit Freigabe im Dashboard), eigene Hotspots (mit Freigabe), Sounds für alle Knöpfe, Trophy Road:
  Belohnungen antippen; „Spiele anklicken“ unklar – nachfragen.

**Nächste Feature-Ideen (Vorschlag in dieser Reihenfolge):** Revanche-Knopf im Ergebnis-Screen → Klassen-Duell (Rangliste der Klassen
pro Woche) → Saisons (Trophäen alle 6–8 Wochen zurück, Saison-Belohnung). Kleiner: eigene Boss-Sounds (Brüllen, Einschlag – bisher nur vorhandene Töne wiederverwendet), Karten-Sprite des Bosses mit Glieder-Animation neu rendern (jetzt möglich, auf der Karte wippt er noch), Sticker tauschen (Angebot gegen Angebot),
Hotspot-König, mehr Hotspots, Streak-Belohnung (7 Tage → seltener Sticker), weitere Skins (der Rahmen steht: `GameCharacter.skinOf`/`skins`,
`CharacterCatalog`), Shop-Items mit Wirkung (50:50-Joker, Revanche-Ticket, Trophäen-Schild, Tarnumhang), dann Shop öffnen.
**Bewusst noch nicht geplant (Nutzerwunsch):** Figuren-Emotes und die nächsten Events.
Grundsatz: Tageszeit/Nacht nie mit Spielvorteilen verknüpfen (viele Tester sind minderjährig).

**Laufender Betrieb:** Meldungen im Dashboard („Meldungen“) regelmäßig ansehen. TestFlight-Feedback: im Dashboard → Feedback →
„Markdown (ZIP)“ herunterladen und Claude den Pfad geben (Agent `feedback-sichter`), danach im Dashboard abhaken. Crashs in
App Store Connect prüfen. TestFlight-Builds laufen nach 90 Tagen ab → vorher neu hochladen und der Gruppe „Schule“ zuweisen.

**Später (App Store):** eigener Server + Domain, EU-Händlerstatus in App Store Connect, WebApp mit Login.

**Claude-Agenten:** Für wiederkehrende Aufgaben gibt es eigene Agenten auf Haiku/Sonnet (`.claude/agents/`, Übersicht in
`docs/AGENTEN.md`). Neue Agenten kennt Claude Code erst in einer neuen Sitzung.

---

## 6. Wichtige Befehle

```bash
cd ~/Developer/ChallengrProjekt/Challengr

./scripts/test-all.sh backend                   # Backend-Tests (Quarkus, H2)
./scripts/deploy-cloud.sh backend|dashboard     # bauen (inkl. Tests), Image pushen, auf der Leo Cloud neu starten
                                                # (braucht Docker Desktop und kubectl-Kontext "leocloud")
./scripts/upload-testflight.sh 9CK2N38H9M       # App archivieren + zu TestFlight hochladen (Build-Nr. automatisch)
./scripts/rotate-secrets.sh                     # neue Passwörter Postgres/Keycloak-Admin/applereview

kubectl -n student-it220257 get pods            # Status
kubectl -n student-it220257 logs deploy/challengr-backend --tail=100
kubectl -n student-it220257 exec deploy/challengr-postgres -- pg_dump -U postgres postgres > backup.sql
# Backup zurückspielen (nur per Hand, vorher Backend stoppen):
gunzip -c challengr-….sql.gz | kubectl -n student-it220257 exec -i deploy/challengr-postgres -- psql -U postgres postgres

# Spieler per Hand ändern (Claude darf nicht in die Live-DB schreiben → selbst ausführen). Spalten ohne Unterstrich!
kubectl -n student-it220257 exec deploy/challengr-postgres -- psql -U postgres -c \
  "update player set trophies=1342, highesttrophies=greatest(highesttrophies,1342) where name='…';"
```

**Neue Quizfragen:** Zeile in `Backend/challengrbackend/src/main/resources/quiz-questions.txt` anhängen
(`Frage | richtig | falsch | falsch | falsch`), dann `deploy-cloud.sh backend`. Bestehende Fragen nicht umformulieren (sonst doppelt).
**Dashboard lokal ansehen:** Test-Backend (TestHarness, Port 8080) + `npx ng serve --proxy-config <datei>` mit Proxy auf `localhost:8080` und Headern `X-Player-Id`/`X-Player-Roles: admin`; Login-Token vorher in `sessionStorage['challengr.dashboard.auth']` legen. Achtung: Tabellen in Angular-Templates immer mit `<thead>/<tbody>`, sonst bricht die Hydrierung (NG0500) und auf der Seite läuft kein Code.
**Dashboard-Meldungen:** `https://it220257.cloud.htl-leonding.ac.at/reports` (Login mit Admin-Rolle).

App-Unit-Tests: `xcodebuild -project Swift/Challengr/Challengr.xcodeproj -scheme Challengr -destination 'platform=iOS Simulator,name=iPhone 17 Pro' test -only-testing:ChallengrTests`

**Update-Regel:** Nur-Server-Änderungen (Backend/Dashboard, neue Fragen) → `deploy-cloud.sh`, sofort live, keine Apple-Prüfung.
App-Änderungen → `upload-testflight.sh`; intern sofort verfügbar, extern Build der Gruppe „Schule“ zuweisen
(gleiche Version 1.0 → meist ohne volle Prüfung).

---

## 7. Stolperfallen

- **TestFlight-Upload scheitert mit `exportArchive Failed to Use Accounts`:** Die Apple-Anmeldung in Xcode ist abgelaufen (so am 13.–15.11.). Der Nutzer meldet sich in Xcode → Settings → Apple Accounts neu an; danach das Skript erneut starten. Ein schon gebautes Archiv lässt sich ohne Neubau hochladen (`xcodebuild -exportArchive -archivePath … -exportOptionsPlist … -allowProvisioningUpdates`) oder in Xcode über Organizer → Distribute App. Die Liste `DVTDeveloperAccountManagerAppleIDLists` (`defaults read com.apple.dt.Xcode`) war auch bei gültiger Anmeldung leer – nicht als Prüfung verwenden. Das Skript-Ende nicht durch `tail`/`grep` leiten, sonst geht der Fehlercode verloren.
- **Pfad-Konflikte im Backend:** Eine Klasse mit `@Path("/api/admin/players")` (Sperren) „schluckt“ alle Pfade darunter – neue Admin-Endpunkte deshalb unter eigenem Pfad (z. B. `/api/admin/corrections/{id}`); Klassen mit `@Path("/api")` nicht mit `/api/admin/...` mischen (→ 404).
- **Konfig-Defaults:** `${ENV:...}` in `@ConfigProperty(defaultValue=…)` wird **nicht** aufgelöst – solche Werte in `application.properties` setzen.
- **Dashboard:** CSS-Klasse `error` ist global (roter Kasten) – nicht für Status-Punkte verwenden; bei mehreren gleichzeitigen HTTP-Antworten `markForCheck()` statt `detectChanges()` (sonst NG0100). `package-lock.json` muss zu npm im Build-Container (node:20) passen – nach `npm install` ggf. per `docker run … node:20-alpine npm install --package-lock-only` neu erzeugen.
- **Challenge-Erklärung (`ChallengeIntroGate`):** zwei getrennte Timer (Auto-Start / Bereit-Countdown) – ein gemeinsamer Timer ließ „Bereit machen“ hängen (Build `2610241107`).
- **Entwickler-Demos ohne Login (nur Debug):** `AUDIT_TOON_DEMO=1` (Cartoon-Karte), `AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake` (Challenge mit Erklärung), `AUDIT_RESULT_DEMO=win|lose|draw|friendly` (Ergebnis-Screen, „Weiter“ spielt ihn erneut ab), `AUDIT_BOSS_DEMO=full|waiting|fight|question|slam|finale|roar|won|escaped` (Riss-Wächter-Kampf ohne Server, `BossFightDemo` in `Views/ChallengeDemo.swift`: `full` spielt einen ganzen Kampf im Zeitraffer, die anderen bleiben in ihrer Szene; eigene Schläge zählen dort nicht). Lokales Test-Backend auf Port **8081** (8080 belegt ein anderes Projekt).

- **„Swift Kopie“ gibt es nicht mehr** (gelöscht am 13.10., in der Git-Historie bis `8ea2877`). Zum Testen mit
  zwei Geräten: TestFlight oder zwei Simulatoren mit verschiedenen Konten.
- **Nicht committen:** `…/xcuserdata/…/UserInterfaceState.xcuserstate`.
- **Prod-Wächter:** Das Backend startet in Prod absichtlich nicht mit Standard-Passwörtern oder mit
  `challengr.auth.trust-player-header=true`. Fehlt ein Secret → Pod in CrashLoop (so war es 10.–12.10.).
- **Dev/Test ohne Keycloak:** Im Test-Profil gilt der Header `X-Player-Id` (+ `X-Player-Roles: admin`) als Login;
  die App schickt ihn in Debug-Builds, wenn `AUDIT_PLAYER_ID` gesetzt ist. In Prod wirkungslos.
- **SwiftUI/Swift 6:** `ObservableObject`-Klassen, die in Tests freigegeben werden, als `nonisolated final class`
  deklarieren (sonst malloc-Absturz im Back-Deploy-Shim) – siehe `AvatarCustomizationStore`, `QuizShowModel`, `QuizStudio`, `AuthSession`.
- **3D:** keine eigenen SceneKit-Shader (Magenta auf echten Geräten); nur ein 3D-Fenster gleichzeitig (`CharacterRenderGate`).
- **Projektordner nicht in iCloud:** Er lag früher auf dem iCloud-Desktop; bei vollem Speicher hat macOS Dateien
  ausgelagert und `.git/index` verloren. Jetzt unter `~/Developer/ChallengrProjekt`. Speicher frei halten.
- **Name des Spielers:** nur über `PUT /api/players/{id}/name` änderbar. Die App schickt bei Standort-Updates und beim Login
  den Keycloak-Benutzernamen mit – der Server ignoriert ihn dort absichtlich (sonst würde jede Umbenennung überschrieben).
- **Postgres-Spaltennamen** in Prod ohne Unterstrich (`highesttrophies`, `winnerpointsdelta`, `reporterid` …).
- **Karte:** `interactionModes [.rotate, .zoom]` + Zurückspringen auf den Spieler (`recenter`). `MapCameraBounds` nicht mit
  gleichem Min/Max setzen – dann landet der Spieler am Bildschirmrand.
- **Test-Hilfen fürs Dashboard** (nur TestHarness): `TestHarness/harness-extras/` enthält erfundene Spieldaten und einen vorgetäuschten App-Store-Connect-Zugang – nach `sync_backend.sh` nach `backend/src/main/java/control/` kopieren.
- **Port 8080 lokal:** Manchmal läuft dort eine andere Anwendung (anderes Projekt). Das Test-Backend dann mit `-Dquarkus.http.port=8081` starten und die Proxy-Datei anpassen; die fremde Anwendung nicht beenden.
- **Push testen ohne Apple-Schlüssel:** im Simulator `xcrun simctl push <UDID> at.htl.leonding.challengr.binder <datei>.json` mit `{"Simulator Target Bundle":"…","aps":{"alert":{"title":"…","body":"…"}},"kind":"GIFT"}` (App vorher in den Hintergrund). Der Server pusht nur an Spieler ohne offene Verbindung – zum Testen also die App ganz schließen. Herausforderungen verfallen nach 60 s; die Anfrage wird beim Öffnen nachgeliefert, wenn sie noch läuft.
- **Sticker:** Neuer Sticker = Eintrag in `Stickers.all` (App) **und** `control.StickerCatalog.FALLBACK` (Backend, Ersatz-Emoji muss in `GameSocket.EMOTES` stehen; bewegte zusätzlich in `ANIMATED` bzw. `Stickers.animatedIds`) + Imageset `Sticker_<id>` (256 px, `sips -Z 256` + `pngquant`); die Tests vergleichen beide Listen. Bei einem neuen Sticker auch die letzte Album-Stufe in `StickerCatalog.STAGES` (= volles Album, goldener Rahmen) auf die neue Anzahl setzen – ein Test prüft das; wer den Rahmen schon hat, behält ihn. Erst Backend deployen, dann App. Im Test-Harness ist `WIN_DROP_PERCENT` nach `sync_backend.sh` per Hand auf 100 gesetzt (jeder Liga-Sieg bringt einen Sticker), live bleibt es bei 25. `Werbevideo/fightvideo/sticker.mjs <ids>` nummeriert die Ausgabe neu ab `01_` (überschreibt also nicht, erzeugt aber falsch benannte Dateien) – WhatsApp-Originale gesichert in `Werbevideo/sticker/_sicherung_whatsapp_2026-11-04/`. Animierte für die App: Einzelbilder per ImageIO aus `animiert/*.webp` holen, auf 256 px, `img2webp -lossy -q 65 -d 100`.
- **Übungsmodus testen:** kein zweiter Spieler nötig – Münz-Menü → „Üben“ (Hantel). Der Bot `practice-bot` zählt nirgends (Trophäen, Sticker, Aufgaben, Events, Rangliste, Suche, Verlauf bleiben unberührt) – neue Auswertungen müssen ihn ebenfalls ausschließen.
- **Figuren ändern:** Quelle ist `Character3D/pipeline/char/preview/upgrade.js`, exportiert von `char/export.html` (Reihenfolge = roster + starter, danach SKINS). Nach jeder Änderung Prüfblatt mit `char/review.mjs` (mehrere Winkel) bzw. `char/compare.mjs` (alt gegen neu) ansehen. `Character3D` ist **kein git-Repo** – vor größeren Änderungen selbst sichern (zuletzt `Character3D/_backup_char_2611071`). Karten-Sprites hoher Figuren (Merlo, Hayato) mit der H=400-Variante von `render_map` rendern und oben zuschneiden – die App erlaubt höchstens 265 px.
- **Neuer Skin:** Eintrag in `CharacterCatalog` (Backend, Requirement TROPHIES) **und** `GameCharacter` (App, `skinOf`/`base`/`skins`); erst Backend deployen, dann App. Alte Apps zeigen statt des Skins eine Ersatzfigur.
- **Neue Challenges oder Nachrichtentypen:** erst den Build hochladen und der Gruppe zuweisen, das Backend erst deployen, wenn die meisten Tester aktualisiert haben – alte App-Versionen kennen sie nicht (24.10.: der Länder-Kompass öffnete dort den alten Kompass, Reaktion/Zeitgefühl das Friendly-Fenster).
- **Skins aus Spielerfolgen (08.11.):** Requirement `BOUNTIES` (Kopfgeldjäger, 5 kassierte Kopfgelder), `SHARDS` (Kristall-Ragnar, 60 Riss-Splitter) und `SECRET` (Glitch) in `CharacterCatalog`. Export-Index in der `SKINS`-Liste von `upgrade.js`: 10 Blitzritter, 11 Kopfgeldjäger, 12 Glitch, 13 Riss-Wächter, 14 Kristall-Ragnar. Der Boss-Sprite ist mit einer Kopie von `render_map` gerendert (W 384, H 480, Sheet 6144×377), die Pipeline-Datei selbst blieb unverändert.
- **Neue `ObservableObject`-Klassen immer `nonisolated final class`** (Default Actor Isolation = MainActor, sonst malloc-Absturz beim Freigeben) – beim Feature-Paket betraf das `BossFightModel` und `BossShakeCounter`, wie schon `AvatarCustomizationStore`. Spalten in `battle` heißen ohne Unterstrich (`bountybonus`, `winnerlevelup`).
- **Riss-Wächter live testen:** Bosse tauchen nur 15–20 Uhr zufällig auf – zum Testen `POST /api/bosses/spawn` mit **Admin-Login** (Realm-Rolle `admin`) und Body `{"place","latitude","longitude"}` (noch kein Knopf im Dashboard). Beitritt nur im Umkreis von 250 m der **Server-Position**, der Kampf startet erst ab 2 Kämpfern (allein ist er nicht zu schaffen). Bosse liegen nur im Speicher: Nach einem Neustart des Backends (z. B. Deploy) sind alle Bosse weg.
- **Riss-Wächter neu bauen (Gelenke):** Das Modell `Characters/RissWaechter.scn` hat einen Knoten pro Glied (torso, head, eye, pupil, jaw, cracks, armL/R, foreL/R, legL/R, rift), `BossStage.build()` (`Views/Boss3DView.swift`) sucht „torso“. Den Boss deshalb **nicht** mit dem normalen Export (`export.mjs` + `build_scn.swift`) neu bauen – ohne Glied-Knoten findet die Bühne keinen „torso“ und die App zeigt nur das Standbild. Richtig, aus `Character3D/pipeline/char/`: `node export_rig.mjs '[[13,"RissWaechter"]]'` → `export/RissWaechterRig.json`, dann `swift ../build_rig_scn.swift export RissWaechter` → `export/RissWaechter.scn`, nach `Swift/Challengr/Challengr/Characters/` kopieren. Quelle der Glieder: in `upgrade.js` hat jedes Teil des Boss-Eintrags ein `limb`, die Gelenke stehen in `RISS_RIG` (Glied → Elternglied + Drehpunkt, `rig: RISS_RIG` im `SKINS`-Eintrag); `export.html` hat dafür `exportRigJSON` (der normale Export ignoriert `limb`). Sicherung vorher: `Character3D/_backup_riss_2611131`.
- **Ausweichen beim Riss-Schlag:** Wischen zur Seite (mit VoiceOver ein Knopf). Die App beendet das Ausweich-Fenster 0,15 s früher als der Server (`BossFightModel.slamSafety`), weil der Server ab dem Abschicken zählt.
- **Chaos-Stunde testen:** Start und Regel werden aus dem Datum berechnet (keine Tabelle) – in Tests mit `ChaosService.override` festlegen. `STICKER_RAIN` bringt höchstens 10 Sticker pro Tag.
- **Glitch nicht verraten:** Im Tester-Text steht nur „es gibt ein Geheimnis“ – wie man die geheime Figur freischaltet, wird nicht verraten (im Editor nur „???“). Nur *fertig gespielte* Übungs-Quiz-Shows zählen, Aufgeben nicht.
- **Zwei Simulatoren zum Selbsttesten** (seit 06.11. mit Skripten im TestHarness): `./backend_neu.sh` (Backend aus dem Repo + Harness-Patch, startet, **leert die DB**), `./seed.sh` (Basti/Mia, Freundschaft, Coins, Sticker, Geschenk; `--crowd` = 10 Statisten), `./sims_starten.sh` (`--build` nach Swift-Änderungen). Simulatoren „Challengr Tests“ (A, Basti) und „Challengr Demo B“ (B, Mia). Oder den Agenten `sim-vorbereiter` beauftragen. Bildschirme automatisch prüfen: Agent `ui-pruefer` (UI-Test mit `Audit.shot`, `TEST_RUNNER_SHOT_DIR` genau so schreiben).
- **Tag/Nacht testen:** Debug-Builds nehmen `AUDIT_FAKE_TIME` (ISO 8601) als Uhrzeit (`SkyCycle.now()`).
- **UI-Tests im TestHarness:** Sheets aus dem Münz-Menü (Trophy Road, Shop, Einstellungen) öffnen sich in XCUITests oft nicht –
  die Trophy Road lässt sich in der Harness-Kopie über `AUDIT_TROPHY_ROAD=<playerId>` direkt starten. NavigationLinks per Koordinate antippen.
  Das Harness-Backend wird von `sync_backend.sh` überschrieben (eigene Test-Patches dann neu einspielen).
- **Dashboard-Screenshot lokal:** `ng serve` mit einer Proxy-Datei auf `localhost:8080` (+ Header `X-Player-Id`/`X-Player-Roles: admin`)
  und vorher ein Fake-Token in `sessionStorage['challengr.dashboard.auth']` legen; neue Dateien in `public/` sieht `ng serve` erst nach Neustart.
- **Claude-Sicherheitsgrenzen:** Passwörter in Webformulare eintippen, Secrets/Schlüsselbund schreiben und
  Keycloak-Konto-Einstellungen ändern und **Schreiben in die Live-Datenbank** blockiert das Sicherheitssystem → dafür Befehle/Skripte
  vorbereiten, die der Nutzer selbst ausführt. Lesen (psql select, kubectl logs) geht.

**Lokales Test-Setup (nicht im Repo):** `~/Developer/ChallengrProjekt/TestHarness/` – Kopie der App mit UI-Test-Target,
lokales Backend (Test-Profil, Port 8080), scriptbarer Gegner `opponent.mjs` (Port 9099), UI-Tests
(`GameplayTests`, `LeagueTests`, `SafetyTests`, `DemoTests` für Zwei-Simulator-Demos). Ablauf in `TestHarness/README.md`.
Demo-Videos: `~/Developer/ChallengrProjekt/Challengr_Demo_1_Liga_und_Friendly.mp4`, `…_Demo_2_Privatsphaere.mp4`.

---

## 8. Die wichtigsten Aufträge

Stehen sinngemäß und in Reihenfolge in `docs/projekt/CHRONIK.md` (neue dort anhängen).

**Material außerhalb des Repos:** Präsentation „Challengr – Entwicklung seit September“: https://claude.ai/artifact/38ZBn5HvMEeupkN5L6ZfDd (privat, über „Teilen“ freigeben). WhatsApp-Sticker (32, zwei Pakete als `.wastickers` + PNG-ZIP): `~/Developer/ChallengrProjekt/Sticker/pakete/` (Skripte zum Neu-Erzeugen lagen nur im Scratchpad – Sticker = Figuren-Renders aus `Character3D/app_modelle/*_full.png` + Arial Rounded Bold, Apple-Emojis nur für privaten Gebrauch). Karten-Konzept und Verlauf-Screenshots: `~/Developer/ChallengrProjekt/Karten_Konzept/`, Beta-Figur-Konzepte: `~/Developer/ChallengrProjekt/BetaSkin_Konzepte/`.

Weitere Doku: `docs/audit/TESTFLIGHT_ANLEITUNG.md` (Handgriffe bis zum öffentlichen Link),
`docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md` (Checkliste mit Umsetzungsstand), übrige Audit-Berichte in `docs/audit/`.
