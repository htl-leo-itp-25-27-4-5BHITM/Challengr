# Challengr – Projektstand und Übergabe

Stand: **10. Dezember 2026** · Branch `feature/liga-modus` (auf GitHub) · `main` am 05.11. per PR #160 auf denselben Stand gemergt (`7b212b5`)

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
  Seit 08.11. außerdem: Kopfgeld, Erzfeind, Chaos-Stunde, Figuren-Stufen und geheime Figur. Der Co-op-Boss Riss-Wächter ist seit 02.12. wieder ausgebaut (Sicherung: Branch `backup/riss-waechter`, Tag `riss-waechter-letzter-stand`).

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

**Leo Cloud** – Backend seit 10.12. (~11:06) mit Stand `8fd681b` (Push für Android über FCM: `FcmClient`, `PushService.fcmMessage` schickt reine Daten-Nachrichten; Secret `challengr-firebase` mit `FIREBASE_SERVICE_ACCOUNT` und Umgebungsvariable per `kubectl apply -f k8s/backend.yaml`; kein Backup nötig, keine neuen Spalten; geprüft: Pod ohne Restarts, `FIREBASE_SERVICE_ACCOUNT` und APNs-Variablen gesetzt, `POST /api/push/token` ohne Login 401, `/delete-account.html` 200; Befund: harmloser Hibernate-DDL-Fehler zu `push_token.platform` im Startlog, behoben im Commit nach `8fd681b`, kommt mit dem nächsten Deploy). Dashboard seit 10.12. (~10:00) mit Stand `d1c05e4` („Konto löschen“ `DELETE /api/admin/accounts/{id}`). Keycloak-Theme mit Englisch seit 09.12. angewendet (Login-Seite folgt `ui_locales`). Frühere Deploys: `docs/projekt/CHRONIK.md`.
- Backend, Dashboard (ruhiges Design, Analysen unter `/`, Feedback unter `/feedback` mit PDF-/ZIP-Export), Keycloak, Postgres laufen; WebApp aus.
- **TestFlight-Feedback ist eingerichtet und funktioniert** (19.10.): API-Schlüssel „Challengr Dashboard“, Rolle Developer, Key-ID `5837P8K647`, Issuer-ID `e9807cf3-c20e-4a1d-b21e-036f205c8e5d` (beide nicht geheim; geheim ist nur die .p8-Datei). Liegt im Secret `challengr-asc`.
- Tagesaktivität (`player_activity`) wird erst seit 16.10. erfasst – Verläufe davor sind aus Battles/Check-ins nachgerechnet.
- Postgres- und Keycloak-Admin-Passwort am 12.10. neu gesetzt (`rotate-secrets.sh`).
- Keycloak 24 (läuft mit `start-dev`, Daten in Postgres): Selbst-Registrierung **an**, „Verify email“ **aus** (kein Mailserver eingetragen).
  Admin mit 2FA (Authenticator-App). Benutzer `test` (Admin-Rolle): am 15.10. sollte 2FA entfernt und ein neues Passwort gesetzt werden –
  falls erledigt, liegt es im Schlüsselbund „Challengr Dashboard test“.
- Spieler (Stand 14.10.): 8 Konten. `bin_der_dominik` wurde zum Testen per Hand auf 1342 Trophäen gesetzt → daraufhin
  **offene Meldung** von `mskes07` („zu viele Trophäen“) im Dashboard – einfach „Erledigt“, nicht sperren.
- Backups vor jedem Deploy in `~/Developer/ChallengrProjekt/Backups/` (lokal, nicht im Repo), neuestes `challengr-20261210-0941-vor-android-vorarbeit.sql.gz`; dazu nächtliche Backups im Volume `challengr-backup-pvc`. Alle Backups: `docs/projekt/CHRONIK.md`.

**Apple:**
- Apple Developer Program (Individual, Sebastian Lehner), **Team-ID `9CK2N38H9M`**, Verlängerung 13.10.2027 (Auto-Renew an).
- App Store Connect: App „Challengr“, SKU `challengr-ios`.
- TestFlight-Gruppen: intern **„Team“**, extern **„Schule“** (2 Tester). Testinformationen inkl. `applereview`-Login ausgefüllt.
- Aktueller Build: **`2612091527`** (09.12., 15:29 hochgeladen: Englisch, enthält alle Englisch-Commits bis `6558584`) – selbst testen, dann der Gruppe „Schule“ zuweisen (macht Basti). Das Backend dazu ist live. Text für „Was soll getestet werden?“: `docs/TESTFLIGHT_TESTER_TEXT.md`. Alle früheren Builds: `docs/projekt/CHRONIK.md`.

**Git:** `feature/liga-modus` ist auf GitHub aktuell und wurde am 02.12. per PR #172 nach `main` gemergt (Merge-Commit `5cb781d`, alle Einzel-Commits bleiben sichtbar; davor #160 am 05.11.). Backup-Branch `backup/riss-waechter` und Tag `riss-waechter-letzter-stand` liegen ebenfalls auf GitHub. GitHub-Insights (Commits-Grafik) zählt nur `main` – neue Arbeit also wieder per PR mergen.

**Wo die Passwörter liegen** (nie im Repo):
| Schlüsselbund-Eintrag (macOS) | Wofür |
|---|---|
| Challengr Leo Cloud Postgres | Datenbank |
| Challengr Leo Cloud Keycloak-Admin | Keycloak-Admin-Konsole (`…/auth/admin`, Benutzer `admin`) |
| Challengr Apple-Prüfer-Account | App-Login `applereview` |
| Challengr Dashboard test | Dashboard-Login `test` (nur, wenn am 15.10. so gespeichert) |
| Challengr Firebase Dienstkonto | Firebase-Projekt `challengr-e9de8` (FCM für Android), JSON als base64: `… -w \| base64 -d` |

Der **APNs-Push-Schlüssel** (Key ID `Q2JV5PL6S8`, Team `9CK2N38H9M`) liegt im Kubernetes-Secret `challengr-apns` (vom Nutzer angelegt, Claude darf keine Secrets schreiben).
Push für **Android (FCM)** liest die ganze Dienstkonto-JSON aus dem Kubernetes-Secret `challengr-firebase` (Schlüssel `FIREBASE_SERVICE_ACCOUNT`, optional – ohne ist Push für Android aus). Anlegen (Nutzer): `kubectl -n student-it220257 create secret generic challengr-firebase --from-literal=FIREBASE_SERVICE_ACCOUNT="$(security find-generic-password -s "Challengr Firebase Dienstkonto" -w | base64 -d)"`, danach Backend neu starten. Android bekommt reine Daten-Nachrichten (`title_key`/`body_key` + `*_args` als JSON-Liste, deutscher Rückfall in `title`/`body`), die App baut die Benachrichtigung selbst (`PushService.fcmMessage`).
**Bitwarden (in Arbeit):** Alle Challengr-Zugangsdaten sollen in den Bitwarden-Ordner „Challengr“ – Import-Skript `~/Developer/ChallengrProjekt/bitwarden_import.sh` (siehe Offene Punkte). Danach ist Bitwarden die Hauptquelle.
Der **App-Store-Connect-API-Schlüssel** (.p8) liegt nur im Kubernetes-Secret `challengr-asc` (Issuer-ID, Key-ID, Schlüssel) –
die .p8-Datei selbst sicher aufheben, Apple lässt sie nur einmal herunterladen.

Anzeigen: `security find-generic-password -s "<Eintrag>" -w`. Postgres/Keycloak-Admin stehen zusätzlich im
Kubernetes-Secret `challengr-secrets`. Verloren? `./scripts/rotate-secrets.sh` setzt neue.

---

## 5. Offene Punkte (in dieser Reihenfolge)

Stand 09.12. Der öffentliche TestFlight-Test läuft: Der Link ist aktiv, Schüler spielen bereits.
Ältere Status-Notizen (bis 11.11.) stehen im Archiv von `docs/projekt/CHRONIK.md`.

**Neu am 02.12. (live, PR #172 gemergt):** Riss-Wächter ausgebaut (`ce6948b`), Roadmap im Dashboard (`f872ea2`,
Seite `/roadmap`), Lasttest mit 1000 Bots und Performance-Verbesserungen (`f3a0dfd`, Ergebnisse und Anleitung in
`docs/PERFORMANCE.md`).

**Neu am 02.12. nachmittags (live seit 13:23, `3a3f1b7`): Roadmap mit GitHub-Verlauf, Tags und Dokumenten.**
Alle 22 alten User Stories aus GitHub (Sprint 1–14 plus die 11 am 02.12. nachgetragenen) mit ihren Tasks als Unterpunkte
(Bereich Swift/WebApp/Backend/…, Link aufs Issue), Stand im Code geprüft; Sprints 11–13 ohne GitHub-Story aus den Protokollen
nachgetragen; was auf GitHub offen ist und wirklich fehlt, steht in „Offene Reste aus den GitHub-Sprints“ (#115, #124, #69 –
#91, #94, #100, #112, #116, #146 waren gebaut und sind auf GitHub geschlossen). Ansichten Board / Verlauf (nach Sprint
bzw. Monat, mit Diagramm) / Dokumente; Tags und Suche filtern alles; Story-Details als Seitenleiste.
Dokumente (Tabelle `roadmap_doc`): Entscheidung, Zusammenfassung, Protokoll, Anleitung, Sonstiges; Markdown wird schön angezeigt,
PDFs und Bilder direkt, anderes als Download (höchstens 8 MB, HTML/SVG nie direkt). Startdokumente: 14 Sprint-Protokolle,
9 Entscheidungen, 2 Zusammenfassungen, 1 Anleitung (`roadmap-docs.json`). Knopf **„Abgleichen“** (`POST /api/admin/roadmap/sync`,
erst Vorschau) holt den Stand aus `roadmap-start.json`/`roadmap-docs.json`: legt Fehlendes an, hakt ab, schiebt nach „Erledigt“,
füllt leere Felder – überschreibt nie; alte Stories ohne Schlüssel werden über den Titel erkannt. Ersetzt „Startpaket laden“.
- Live abgeglichen (02.12. ~13:40): 30 neue Stories, 26 Dokumente; Story „Riss-Wächter ausbauen“ auf Wunsch gelöscht und aus
  `roadmap-start.json` genommen (`33c39d6`, Backend neu deployt), damit „Abgleichen“ sie nicht wieder anlegt. Stand: 49 Stories
  (34 erledigt), 26 Dokumente. PR #173 nach `main` gemergt.

**Neu am 03.12.: Roadmap neu gestaltet, Stunden wieder raus (auf Bastis Wunsch).**
Ansichten **Zeitstrahl** (Startansicht: Balken je Story über die Zeit, Bereiche als Zeilen, Sprints/Sommer/TestFlight/Geplant
als Abschnitte, Meilensteine, „Heute“-Linie, Zoom Weit/Normal/Nah, mit der Maus verschiebbar; offene Stories ab heute,
Länge aus Zeitpunkt oder Story Points), **Board** (Status-Kreise und Prioritäts-Balken wie in Linear), **Chronik** (Sprints und
Monate, Diagramm Unterpunkte je Bereich) und **Dokumente**; Überblick mit Ring und Status-Balken, Filter (Bereich, Tags) einklappbar,
Seitenleiste mit Eigenschaften, Unterpunkten, Commits als Git-Verlauf und Dokumenten. Commits pro Story bleiben
(`scripts/roadmap-commits.mjs` → `roadmap-commits.json`, `GET /api/admin/roadmap/commits`), Stunden und „Wer, wie viel“ sind
entfernt. Dokument-Auszüge ohne Überschriften und Kopfzeilen. Live-Roadmap abgeglichen: 53 Stories, 26 Dokumente.
- Live seit 03.12. 13:33, gepusht, PR #174 nach `main` gemergt (03.12.).
- **Neuer Build ohne Riss-Wächter** hochladen und der Gruppe „Schule“ zuweisen (Tester-Text anpassen).
- **Bann-Fix live seit 04.12. 16:20** (live-check grün): Der Bann-Filter griff nie (Pfad mit „/“ vorne), Gesperrte
  kamen an alle REST-Endpunkte außer Freunde/Quests; jetzt gesperrt bis auf Konto löschen. Außerdem: Entbannen erst in
  Keycloak, dann in der DB (sonst bei Keycloak-Ausfall für immer gesperrt), Bann ohne Grund gab 500. WebSocket: der Bann
  trennt die offene Verbindung, Gesperrte werden beim Verbinden gleich wieder getrennt. Tests: `BanTest`.
  Offen: Die App zeigt beim Bann keine eigene Meldung (nur Fehler; in Prod meldet Keycloak sie bald ab).
- **Freunde-Fix live seit 04.12. 16:35** (Pod ohne Fehler, Health 200): erledigte Anfragen lassen sich nicht mehr erneut annehmen
  (sonst nach dem Entfernen ohne Zustimmung wieder befreundet), Anfrage an sich selbst 400 statt 500. Neue Tests
  `FriendsTest`, `ShopTest`, `ProfileTest`; Abdeckung 79 % → 84 % Zeilen, 253 Tests.
- **Englische Sprache: Backend + Dashboard live seit 09.12. (`841597e`), Build `2612091527` hochgeladen** (Commits und Inhalt: `docs/projekt/CHRONIK.md`; 258 Backend- und 200 App-Tests grün, `node scripts/pruefen.mjs englisch server` grün bis auf „Datenschutz-Seite erwähnt Android“). Offen dazu:
  1. ~~Keycloak~~ erledigt 09.12.: Theme-ConfigMap angewendet, Realm-Localization `de` + `en` (Login-Seite englisch geprüft).
  2. ~~Build zuweisen~~ erledigt (Basti, 10.12.).
  3. **Datenschutz:** Android (und ggf. Firebase/Google) ergänzen, wenn die Android-Version gebaut wird; Basti liest die geänderte Push-Passage gegen.
  4. Quiz-Frage „Wer leitete die erste Weltumsegelung? → Magellan“ bleibt (Basti, 10.12.).
  5. Im Dashboard angelegte Events/Aufgaben und „Gelöschter Spieler“ bleiben auch bei englischer App deutsch (bewusst).

**Android (Server-Vorarbeit live seit 10.12., PR #175 `ab25f71` und #176 gemergt):** Firebase-Projekt `challengr-e9de8` angelegt, Dienstkonto-Schlüssel im Schlüsselbund. Offen:
1. FCM-Versand im Backend (`FcmClient`, Secret `challengr-firebase`) live seit 10.12. ~11:06. Offen: beim nächsten Deploy prüfen, ob der Hibernate-DDL-Fehler zu `push_token.platform` im Startlog weg ist (Fix `9df242a`).
2. ~~Keycloak-Client `challengr-android`~~ laut Basti am 10.12. angelegt (Client authentication aus, Standard flow an, Direct access grants aus, Redirect `com.challengrapp.challengr:/callback`, PKCE S256). Google-Play-Entwicklerkonto als Organisation Arachne Web e.U. (D-U-N-S 303259306) mit challengrapp.official@gmail.com angelegt (damit keine 12-Tester-Pflicht). Noch offen bei Basti: Identität bestätigen, Händlerstatus (Händler), Website per Search Console bestätigen, danach Telefonnummern.
3. EU-Händlerstatus mit GISA-Auszug als Namensnachweis (Basti).
4. Android-Projekt: erster Sprint gebaut (10.12., Branch `feature/android`, `Android/Challengr`): Login (AppAuth/PKCE), HTTP + WebSocket, Spieler anlegen, Onboarding, Cartoon-Karte mit eigener Figur, Seed-Kreuztest grün. Offen: Login am Emulator durch Basti testen, dann Phase 2 (Karte). Details: `docs/projekt/Android-Stand.md`.

**Erledigt der Nutzer (Claude kann oder darf es nicht):**
1. **Push am echten iPhone prüfen (steckt seit `2611060850` im Build): Mitteilungen erlauben, App *ganz schließen*, sich von einem Freund
   herausfordern/beschenken lassen → kommt die Mitteilung, öffnet ein Tipp das Richtige? Danach kann Claude prüfen, ob sich das
   Gerät angemeldet hat (`select count(*) from push_token;` > 0).
2. **Den neuen Build der Gruppe „Schule“ zuweisen** und den Tester-Text aus `docs/TESTFLIGHT_TESTER_TEXT.md` einfügen.
3. **App-Review-Notiz in App Store Connect** (B5), falls noch nicht geschehen: „Tap the coin button at the bottom → dumbbell icon
   (Üben) to play a full battle against a bot – no second player needed.“
4. **Schlüssel-Fragmente beim Live-Check (02.12.):** Beim Auflisten der Umgebungsvariablen im Backend-Pod sind Bruchstücke von
   `APNS_PRIVATE_KEY` bzw. `ASC_PRIVATE_KEY` in die Ausgabe des Agenten geraten (nur lokal im Claude-Verlauf, nicht veröffentlicht,
   keine vollständigen Schlüssel). Entscheiden, ob APNs-Schlüssel und App-Store-Connect-Schlüssel neu erstellt werden
   (Apple Developer → Keys, dann Secrets `challengr-apns` bzw. `challengr-asc` neu setzen).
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

**Android-Version:** Plan und Technik `docs/projekt/Android-Roadmap.md`, Stand `docs/projekt/Android-Stand.md` (10.12.: erster Sprint gebaut, Branch `feature/android`).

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

# Spieler per Hand ändern (Claude darf nicht in die Live-DB schreiben → selbst ausführen). Spalten ohne Unterstrich!
kubectl -n student-it220257 exec deploy/challengr-postgres -- psql -U postgres -c \
  "update player set trophies=1342, highesttrophies=greatest(highesttrophies,1342) where name='…';"
```

**Neue Quizfragen:** Zeile in `Backend/challengrbackend/src/main/resources/quiz-questions.txt` anhängen
(`Frage | richtig | falsch | falsch | falsch`), dann `deploy-cloud.sh backend`. Bestehende Fragen nicht umformulieren (sonst doppelt).
**Projekt prüfen (Token sparen):** `node scripts/pruefen.mjs` (unter 1 s) listet offene Punkte und typische Fehler: Englisch (Katalog, Texte ohne Katalog, Server), Android-Vorarbeit, Start-Blocker, Stolperfallen, veraltete Doku. Erst das laufen lassen, dann nur die genannten Stellen lesen; `node scripts/pruefen.mjs englisch --voll` zeigt alle Fundstellen eines Bereichs. Neue Prüfungen dort ergänzen.
**Englisch, String-Katalog:** `node scripts/katalog.mjs abgleichen > neu.txt` (ca. 15 s, Xcode übernimmt neue Texte; `build` tut das nicht) → Englisch hinter das `|` schreiben → `node scripts/katalog.mjs eintragen neu.txt` (prüft Platzhalter, sortiert wie Xcode; Schlüssel, die nicht im Code stehen, z. B. Server-Texte für `ServerText.localized` oder Push-`loc-key`, werden `manual`). `offen` = nur die Liste ohne Xcode.
**Roadmap-Commits neu zuordnen:** `node scripts/roadmap-commits.mjs` (1 s) → `roadmap-commits.json` committen, Backend deployen.
Neue Features brauchen eine Regel in `REGELN` im Skript.
**Dashboard lokal ansehen:** Test-Backend (TestHarness `sync_backend.sh`, dann `quarkus:dev` mit `-Dquarkus.profile=test -Dquarkus.http.port=8090`; Port 8080 ist Bastis `securitydemo`, nicht beenden – darum nicht `backend_neu.sh`) + `npx ng serve --port 4300 --proxy-config <datei>` mit Proxy auf `127.0.0.1:8090` und Headern `X-Player-Id`/`X-Player-Roles: admin`/`Origin: http://127.0.0.1:8090`; Login-Token vorher in `sessionStorage['challengr.dashboard.auth']` legen. Achtung: Tabellen in Angular-Templates immer mit `<thead>/<tbody>`, sonst bricht die Hydrierung (NG0500) und auf der Seite läuft kein Code.
**Dashboard-Meldungen:** `https://it220257.cloud.htl-leonding.ac.at/reports` (Login mit Admin-Rolle).

App-Unit-Tests: `xcodebuild -project Swift/Challengr/Challengr.xcodeproj -scheme Challengr -destination 'platform=iOS Simulator,name=iPhone 17 Pro' test -only-testing:ChallengrTests`

**Update-Regel:** Nur-Server-Änderungen (Backend/Dashboard, neue Fragen) → `deploy-cloud.sh`, sofort live, keine Apple-Prüfung.
App-Änderungen → `upload-testflight.sh`; intern sofort verfügbar, extern Build der Gruppe „Schule“ zuweisen
(gleiche Version 1.0 → meist ohne volle Prüfung).

---

## 7. Stolperfallen

- **Neue `ObservableObject`-Klassen immer `nonisolated final class`** (sonst malloc-Absturz beim Freigeben).
- **3D:** keine eigenen SceneKit-Shader (Magenta auf echten Geräten).
- **Postgres-Spaltennamen** in Prod ohne Unterstrich (`highesttrophies`, `winnerpointsdelta`, `reporterid` …).
- **Neue Challenges oder Nachrichtentypen:** erst den Build hochladen und der Gruppe zuweisen, das Backend erst deployen, wenn die meisten Tester aktualisiert haben – alte App-Versionen kennen sie nicht.
- **Prod-Wächter:** Das Backend startet in Prod absichtlich nicht mit Standard-Passwörtern oder mit `challengr.auth.trust-player-header=true` (fehlt ein Secret → CrashLoop).
- **Nicht committen:** `…/xcuserdata/…/UserInterfaceState.xcuserstate`.
- **Projektordner nicht in iCloud** (bei vollem Speicher ging dort `.git/index` verloren); er liegt unter `~/Developer/ChallengrProjekt`.
- **Claude-Sicherheitsgrenzen:** Passwörter eintippen, Secrets/Schlüsselbund schreiben, Keycloak-Konto ändern und Schreiben in die Live-Datenbank blockiert das Sicherheitssystem → Befehle/Skripte für den Nutzer vorbereiten; Lesen (psql select, kubectl logs) geht.

Alle weiteren Stolperfallen nach Themen: `docs/STOLPERFALLEN.md` – lesen, bevor du deployst, TestFlight hochlädst oder an Dashboard, Figuren, Stickern, Boss oder Tests arbeitest.

---

## 8. Die wichtigsten Aufträge

Stehen sinngemäß und in Reihenfolge in `docs/projekt/CHRONIK.md` (neue dort anhängen).

**Material außerhalb des Repos:** Präsentation „Challengr – Entwicklung seit September“: https://claude.ai/artifact/38ZBn5HvMEeupkN5L6ZfDd (privat, über „Teilen“ freigeben). WhatsApp-Sticker (32, zwei Pakete als `.wastickers` + PNG-ZIP): `~/Developer/ChallengrProjekt/Sticker/pakete/` (Skripte zum Neu-Erzeugen lagen nur im Scratchpad – Sticker = Figuren-Renders aus `Character3D/app_modelle/*_full.png` + Arial Rounded Bold, Apple-Emojis nur für privaten Gebrauch). Karten-Konzept und Verlauf-Screenshots: `~/Developer/ChallengrProjekt/Karten_Konzept/`, Beta-Figur-Konzepte: `~/Developer/ChallengrProjekt/BetaSkin_Konzepte/`.

Weitere Doku: `docs/audit/TESTFLIGHT_ANLEITUNG.md` (Handgriffe bis zum öffentlichen Link),
`docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md` (Checkliste mit Umsetzungsstand), übrige Audit-Berichte in `docs/audit/`.
