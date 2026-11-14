# Challengr – Projektstand und Übergabe

Stand: **11. November 2026** · Branch `feature/liga-modus` (auf GitHub) · `main` am 05.11. per PR #160 auf denselben Stand gemergt (`7b212b5`)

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

**Leo Cloud** – Backend seit 11.11. (23:00) mit Stand `d786ead` (Boss überarbeitet; Backup vorher, Log ohne Fehler), Dashboard seit 09.11. (23:02) mit Stand `76931f5` (Dashboard-Seite Riss-Wächter + temporäre Checkpoints). Frühere Deploys: `docs/projekt/CHRONIK.md`.
- Backend, Dashboard (ruhiges Design, Analysen unter `/`, Feedback unter `/feedback` mit PDF-/ZIP-Export), Keycloak, Postgres laufen; WebApp aus.
- **TestFlight-Feedback ist eingerichtet und funktioniert** (19.10.): API-Schlüssel „Challengr Dashboard“, Rolle Developer, Key-ID `5837P8K647`, Issuer-ID `e9807cf3-c20e-4a1d-b21e-036f205c8e5d` (beide nicht geheim; geheim ist nur die .p8-Datei). Liegt im Secret `challengr-asc`.
- Tagesaktivität (`player_activity`) wird erst seit 16.10. erfasst – Verläufe davor sind aus Battles/Check-ins nachgerechnet.
- Postgres- und Keycloak-Admin-Passwort am 12.10. neu gesetzt (`rotate-secrets.sh`).
- Keycloak 24 (läuft mit `start-dev`, Daten in Postgres): Selbst-Registrierung **an**, „Verify email“ **aus** (kein Mailserver eingetragen).
  Admin mit 2FA (Authenticator-App). Benutzer `test` (Admin-Rolle): am 15.10. sollte 2FA entfernt und ein neues Passwort gesetzt werden –
  falls erledigt, liegt es im Schlüsselbund „Challengr Dashboard test“.
- Spieler (Stand 14.10.): 8 Konten. `bin_der_dominik` wurde zum Testen per Hand auf 1342 Trophäen gesetzt → daraufhin
  **offene Meldung** von `mskes07` („zu viele Trophäen“) im Dashboard – einfach „Erledigt“, nicht sperren.
- Backups vor jedem Deploy in `~/Developer/ChallengrProjekt/Backups/` (lokal, nicht im Repo), neuestes `challengr-20261111-2259-vor-boss-update.sql.gz`; dazu nächtliche Backups im Volume `challengr-backup-pvc`. Alle Backups: `docs/projekt/CHRONIK.md`.

**Apple:**
- Apple Developer Program (Individual, Sebastian Lehner), **Team-ID `9CK2N38H9M`**, Verlängerung 13.10.2027 (Auto-Renew an).
- App Store Connect: App „Challengr“, SKU `challengr-ios`.
- TestFlight-Gruppen: intern **„Team“**, extern **„Schule“** (2 Tester). Testinformationen inkl. `applereview`-Login ausgefüllt.
- Aktueller Build: **`2611112301`** (11.11., 23:04 hochgeladen: Riss-Wächter überarbeitet, ersetzt `2611081103`) – **selbst testen, dann der Gruppe „Schule“ zuweisen**. Text für „Was soll getestet werden?“: `docs/TESTFLIGHT_TESTER_TEXT.md`. Alle früheren Builds: `docs/projekt/CHRONIK.md`.

**Git:** `feature/liga-modus` ist auf GitHub bis `d786ead` (11.11.) aktuell und wurde am 05.11. per PR #160 nach `main` gemergt (Merge-Commit, alle Einzel-Commits bleiben sichtbar). GitHub-Insights (Commits-Grafik) zählt nur `main` – neue Arbeit also wieder per PR mergen.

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

### Überblick – alles Offene auf einen Blick (Stand 10.11.)

~~Riss-Wächter überarbeiten~~ – erledigt (`d786ead`, live, Build **`2611112301`** hochgeladen 11.11. 23:04 – selbst testen und der Gruppe „Schule“ zuweisen, ersetzt `2611081103`). **Nächster Schritt: Android-Woche mit Fable** nach `docs/projekt/Android-Fable-Plan.md` (Fable kostenlos bis 17.11.; vorher Keycloak-Client `challengr-android`, Android-Handy mit USB-Debugging, Android Studio einmal starten – Details im Plan, Abschnitt 2).


**Erledigt der Nutzer (Claude kann es nicht oder darf es nicht):**
0. **App-Review-Notiz in App Store Connect einfügen** (B5, Übungsmodus), falls noch nicht geschehen: „Tap the coin button at the bottom → dumbbell icon (Üben) to play a full battle against a bot – no second player needed.“
1. **Build `2611081103` testen** (enthält auch alles aus `2611071428`, `2611060850` und `2611051500`): neu Friendly-Quiz-Show (eigene Kachel), Kopfgeld, Erzfeind, Chaos-Stunde, Figuren-Stufen (Aura, Plakette, Aufstieg im Ergebnis), Skins Kopfgeldjäger und Kristall-Ragnar, Riss-Wächter (zum Testen live: `POST /api/bosses/spawn` mit Admin-Login, siehe Stolperfallen), dazu wie bisher Üben, Figuren-Looks, Story, Skin Blitzritter. Dazu Push prüfen: Mitteilungen erlauben, App *ganz schließen*, sich von einem Freund herausfordern/beschenken lassen → kommt die Mitteilung, öffnet ein Tipp das Richtige? Danach kann Claude prüfen, ob sich das Gerät angemeldet hat (`select count(*) from push_token;` > 0).
2. **Build `2611081103` der Gruppe „Schule“ zuweisen** und den Tester-Text aus `docs/TESTFLIGHT_TESTER_TEXT.md` einfügen (frühere Builds, auch `2611071428`, müssen nicht mehr extra zugewiesen werden).
2a. **PR `feature/liga-modus` → `main`** ist weiterhin offen (neue Commits seit dem Merge von #160).
2b. ~~Dashboard-Knopf „Riss öffnen“~~ – erledigt (`6330dea`, `76931f5`): Dashboard → Riss-Wächter.
3. **Bitwarden:** `zsh ~/Developer/ChallengrProjekt/bitwarden_import.sh` ausführen → baut eine Import-Datei aus den Kubernetes-Secrets, dem Schlüsselbund und der APNs-.p8, in Bitwarden unter Einstellungen → Tresor → „Einträge importieren“ (Format „Bitwarden (json)“) einlesen, im Terminal Enter → Datei wird gelöscht. Danach `~/Downloads/AuthKey_Q2JV5PL6S8.p8` löschen und Claude Bescheid geben (dann: „Wo die Passwörter liegen“ auf Bitwarden umstellen, Skript löschen).
4. **Dashboard-Feedback abhaken** (Liste weiter unten bei „Feedback (Dashboard, Stand 05.11.)“).
5. **Nächtliches Backup prüfen:** im Backend sichert `BackupService` jede Nacht um 3:00 – im Dashboard unter System → Backups nachsehen, ob täglich eins dazukommt. Dann Punkt 1 („Tägliches DB-Backup – dringend“) streichen.
6. **Mailserver in Keycloak** und **Keycloak auf `start`** (Punkte 2 und 4 unten) – vor dem Test an der ganzen Schule.

**Braucht eine Entscheidung:**
- Nächste Figur fürs Spiel: Entwürfe **Kira** (Kunoichi), **Riot** (Rockerin), **Valka** (Walküre) in `Character3D/entwuerfe_spielerinnen/` – umsetzen mit dem Agenten `figuren-pipeline`, z. B. als Belohnung des nächsten Events.
- Aus dem Feedback: Trophäen für Events (Vorschlag: nein, verzerrt die Liga – lieber Sticker/Coins), Musik pro Challenge, eigene Quizfragen einreichen (mit Freigabe im Dashboard), eigene Hotspots (mit Freigabe), Sounds für alle Knöpfe, Trophy Road: Belohnungen antippen; „Spiele anklicken“ unklar – nachfragen.

**Nächste Feature-Ideen (Vorschlag in dieser Reihenfolge):** Revanche-Knopf im Ergebnis-Screen → Klassen-Duell (Rangliste der Klassen pro Woche) → Saisons (Trophäen alle 6–8 Wochen zurück, Saison-Belohnung) → Android – **läuft ab 10.11.** (`docs/projekt/Android-Fable-Plan.md`, Stand in `docs/projekt/Android-Stand.md`). Kleiner: Sticker tauschen (Angebot gegen Angebot), Hotspot-König, Streak-Belohnung (7 Tage → seltener Sticker), weitere Skins (der Rahmen steht: `GameCharacter.skinOf`/`skins`, `CharacterCatalog`). **Bewusst noch nicht geplant (Nutzerwunsch):** Figuren-Emotes und die nächsten Events.

**Git:** Seit dem Merge von #160 (05.11.) liegen neue Commits nur auf `feature/liga-modus` – bei Gelegenheit wieder per PR nach `main` (GitHub-Insights zählt nur `main`).

**Claude-Agenten:** Für wiederkehrende Aufgaben gibt es eigene Agenten auf Haiku/Sonnet (`.claude/agents/`, Übersicht in `docs/AGENTEN.md`). Neue Agenten kennt Claude Code erst in einer neuen Sitzung.

**Der öffentliche TestFlight-Test läuft:** Neuester Build ist der externen Gruppe „Schule“ zugewiesen, der
öffentliche Link ist aktiv, Schüler spielen bereits.

**Sticker-Update (04.11.):** Sticker-Emotes + Sammeln/Geschenke – Backend live (Backups `Backups/backup-2026-11-04-sticker.sql` und `…-sticker-sammeln.sql`), gepusht, Build **`2611041538`** hochgeladen (15:47; erst nach Bestätigen des neuen Apple-Lizenzabkommens – bei „PLA Update available“ muss der Kontoinhaber unter developer.apple.com/account zustimmen). Tester-Text in `docs/TESTFLIGHT_TESTER_TEXT.md` ist aktualisiert.
**Offen:** Build in TestFlight erst selbst testen (Geschenk an einen Freund, öffnen, Sticker schicken, Album), dann der Gruppe „Schule“ zuweisen.
**Sticker-System + Feedback (05.11.):** Menü → Sticker, STICKER-Knopf, Sieg-/Aufgaben-Sticker, Paket, Album-Stufen, goldener Rahmen, Verschenken, Einstellungen im Profil, Gedränge, dunkle Popups, 48 Emojis – Backend live (14:59, Backup `Backups/backup-2026-11-05-sticker-system.sql`), gepusht, Build **`2611051500`** hochgeladen (15:02), Tester-Text aktualisiert. Neue Spalten `player.gold_frame`, `friend_gift.from_collection` sind live angelegt. **Offen:** Build selbst testen, dann der Gruppe „Schule“ zuweisen und Tester-Text einfügen; erledigtes Feedback im Dashboard abhaken.
**Winter-Event + Push (06.11.):** live seit 08:49 (Backup `Backups/backup-2026-11-06-winter-push.sql`), `k8s/backend.yaml` angewendet (APNS_* aus Secret `challengr-apns`, vom Nutzer angelegt), gepusht, Build **`2611060850`** hochgeladen, Tester-Text aktualisiert. Winter-Event `winter` steht in der Live-DB. APNs-Schlüssel vorab gegen Apple geprüft (Produktion + Sandbox antworten auf ein Test-Gerät mit „BadDeviceToken“ = Schlüssel gültig). **Offen:** Build selbst testen (App ganz schließen, von einem Freund herausfordern/beschenken lassen → Mitteilung? Danach `select count(*) from push_token;` > 0), dann der Gruppe „Schule“ zuweisen; .p8 aus den Downloads in den Passwort-Manager.

**Übungsmodus + Figuren + Skin (07.11.):** Backend + Dashboard live (Backups `Backups/challengr-20261107-1418-vor-uebungsmodus.sql.gz` und `…-1427-vor-skin.sql.gz`), alles auf `feature/liga-modus` gepusht, Build **`2611071428`** hochgeladen. Tests: Backend 209 grün, App 197 grün / 3 übersprungen (Snapshot). **Offen:** Build selbst testen, der Gruppe „Schule“ zuweisen, App-Review-Notiz eintragen.

**Feature-Paket (08.11.):** Friendly-Quiz-Show, Kopfgeld, Erzfeind, Chaos-Stunde, Figuren-Stufen, geheime Figur Glitch, Riss-Wächter (`1725c0c` … `cf12361`) – Backend live seit 11:02 (Backup `Backups/challengr-20261108-1101-vor-feature-paket.sql.gz`, Live-Check ok), gepusht bis `cf12361`, Build **`2611081103`** hochgeladen (11:03; ersetzt `2611071428`). Tests: Backend 228 grün (Katalog- und Boss-Tests zusätzlich einzeln), App 203 grün / 3 übersprungen. **Offen:** Build selbst testen und der Gruppe „Schule“ zuweisen (Tester-Text ist aktualisiert), PR nach `main`, optional Dashboard-Knopf „Riss öffnen“. Alte Apps können keine Friendly-Quiz-Show spielen.

**Feedback (Dashboard, Stand 05.11.):** erledigt bzw. mit dem nächsten Build erledigt und danach im Dashboard abhaken: „Overlay verbessern/schöner“ (2×), „Alle Emojis“ (→ 48), „Länderkompass hängt bei 3“ (Fix `0f8dc3e`, 24.10.), „Name schwer zu finden“ (Stift + Zahnrad), „Gegner-Antwort sehen“ (deutlicher), „Spieler ineinander“ (Gedränge), „keine Markierung bei Dailys“, „Beta-Skin“ (Crash-Test-Dummy). Offen/Entscheidung: Trophäen für Events (Vorschlag: nein, verzerrt die Liga), mehr weibliche Figuren (Entwürfe Frost/Kira/Riot/Valka vom 05.11. in `Character3D/entwuerfe_spielerinnen/`, Code `Character3D/pipeline/char/preview/entwuerfe.js`, Rendern aus `char/`: `node preview/entwuerfe.mjs <ordner>`; ältere Vorlagen Vex/Blaze/Nova/Raven in `maedels.js`), Musik pro Challenge, eigenes Quiz, eigene Hotspots, Sounds für alle Knöpfe, Trophy Road (Belohnungen antippen, „Spiele anklicken“ unklar).
Alte App-Versionen sehen keine Sticker; kommt einer bei ihnen an, zeigen sie das Ersatz-Emoji. Pull Request `feature/liga-modus` → `main` am 05.11. gemergt (#160).

Erledigt am 13.10.: hängende Keycloak-Konten freigeschaltet, Passwort von `test` geändert, 2FA für den
Keycloak-Admin eingerichtet, Kontakt-Mail bestätigt (`challengrapp.official@gmail.com`), alles gepusht,
Zustimmung der Schule liegt vor, Test mit zwei iPhones durchgeführt (Checkliste Teil C/D).

0. **Neue Real-Life-Challenges (live seit 24.10. 11:15, Build `2610241107`):** Länder-Kompass (`CountryCompassView`, Abweichung zur Hauptstadt-Richtung), Reaktions-Test (`ReactionChallengeView`, 3 Runden, zu früh = 1000 ms), Zeitgefühl (`TimingChallengeView`, Zielzeit 5–10 s ohne Uhr) – alle „weniger gewinnt“, Server `MetricResults.Kind.COUNTRY/REACTION/TIMING` mit Wertgrenzen, `RealLifeChallengeSync` legt sie in bestehenden DBs an (Text nicht ändern – App erkennt sie am Textanfang). Land, Zielwinkel, Zielzeit und Wartezeiten kommen aus der Battle-Nummer (`ChallengeSeed`) → beide Spieler gleich (der alte Kompass hatte pro Handy einen eigenen Zufallswinkel – behoben). **Erklär-Bildschirm** (`ChallengeIntroGate`) vor jeder gemessenen Challenge: Schritte + wer gewinnt, „Los geht's“ oder automatisch nach 20 s, dann 3 s (Liegestütze 5 s) Bereit-Countdown.
   **Achtung Reihenfolge:** Erst Build hochladen und der Gruppe zuweisen, Backend erst deployen, wenn die meisten Tester aktualisiert haben – alte App-Versionen kennen die neuen Challenges nicht (Länder-Kompass öffnet dort den alten Kompass, Reaktion/Zeitgefühl das Friendly-Fenster).
   **Dashboard-Ausbau (live seit 24.10., Build `2610241022` hochgeladen → der Gruppe „Schule“ zuweisen):** Server `09acf2d` … `1fa97ea`, Dashboard `9cd7fc1`, App `511e84b`.
   Neue Dashboard-Seiten: **Quiz** (Fragen anlegen/bearbeiten/abschalten, gemeldete und „fast alle falsch“ zuerst), **Events** (anlegen/bearbeiten, Fortschritt pro Challenge), **Orte** (Heatmap ~250-m-Felder ab 3 Spielern, beliebteste Orte, eigene Orte für alle sichtbar, OSM-Orte ausblenden), **System** (Status, Backups, Ankündigung, Protokoll); Spieler-Seite: Trophäen/Coins korrigieren (Grund Pflicht, Rekord optional zurücksetzen) + Verlauf.
   App: Fahne „Frage melden“ in der Quiz-Show, Ankündigungs-Banner beim Öffnen.
   **Deploy-Reihenfolge:** Backup per Hand → `kubectl apply -f k8s/backend.yaml` (neue PVC `challengr-backup-pvc` + Volume) → `./scripts/deploy-cloud.sh backend` (Image mit pg_dump 17) → `./scripts/deploy-cloud.sh dashboard` → im Dashboard unter System „Backup jetzt“ testen → `upload-testflight.sh`.
   Wiederherstellen eines Backups (nur per Hand): `gunzip -c challengr-….sql.gz | kubectl -n student-it220257 exec -i deploy/challengr-postgres -- psql -U postgres postgres` (vorher Backend stoppen).
   Offen: Sicherheit (eigene Admin-Konten, pflegbarer Namensfilter) – Nutzer hat noch nicht entschieden.
   **Aufgaben-Update:** Backend live (20.10., 11:30, Backup vorher), gepusht, Build `2610201127` hochgeladen, am 21.10. ersetzt durch `2610210821` (nur Sounds) → **`2610210821`** der Gruppe „Schule“ zuweisen, Tester-Text aus `docs/TESTFLIGHT_TESTER_TEXT.md` einfügen. Beta-Event endet am 30.11. – danach Event-Tab leer bis zum nächsten Event (z. B. Halloween in `QuestCatalog.EVENTS`).
   **Ranglisten-Update:** Backend ist live (20.10., 10:40), gepusht, Build `2610201041` hochgeladen → in App Store Connect der Gruppe „Schule“ zuweisen. Die 9 Feedback-Einträge vom 13.–19.10. im Dashboard abhaken. Vor dem Deploy konnte Claude kein Backup ziehen (gesperrt) – nachholen.
   Merlo-Sprites wurden mit einer Kopie von `Character3D/pipeline/render_map.swift` (H = 400, Sichtfeld mitskaliert) neu gerendert und oben auf 4 px zugeschnitten – die Pipeline-Datei selbst ist unverändert.
   **Feedback abarbeiten:** Im Dashboard → Feedback → „Markdown (ZIP)“ herunterladen und Claude den Pfad geben – Claude kann die ZIP lesen (Text, Screenshots, Absturzberichte) und das Feedback einarbeiten; danach im Dashboard abhaken. (Claude sieht das Feedback sonst nicht – es braucht Admin-Login bzw. den Apple-Schlüssel.)
   .p8-Datei `AuthKey_5837P8K647.p8` aus *Downloads* in den Passwort-Manager verschieben, falls noch nicht geschehen.
   **Kurzfristig:** Build `2610161702` der Gruppe „Schule“ zuweisen; dunkle Einstellungen und Drehen mit einem Finger am iPhone prüfen; neues Dashboard einmal mit echtem Admin-Login ansehen; Meldung zu `bin_der_dominik` im Dashboard auf „Erledigt“;
   Dashboard-Zugang klären (2FA bei `test` löschen oder eigenes Konto mit Rolle `admin`); **Instagram-Konto `challengr.game`
   prüfen** – im Gmail-Postfach lagen am 14.10. Mails „New login … Samsung SM-A556B/SM-A566B“ und „password has been changed“.
   Falls das nicht das Team war: Konto sichern, Passwort ändern, 2FA an.
   **Testplan:** erst die 5. Klassen (1–2 Wochen, Link nur in deren Klassen-Chats, Tester-Limit z. B. 150), parallel Backup/Mailserver/Moderation klären, dann die ganze Schule (Plakat, Mail an den Professor).
1. **Tägliches DB-Backup – vermutlich erledigt:** seit dem Dashboard-Ausbau (24.10.) sichert `BackupService` jede Nacht um 3:00 ins Volume `challengr-backup-pvc` – im Dashboard (System → Backups) bestätigen, dann diesen Punkt streichen. Ursprünglich: dringend, weil echte Spielerdaten anfallen (kein CronJob im Namespace).
   Z. B. Kubernetes-CronJob mit `pg_dump`, 7 Tage aufbewahren. Bis dahin regelmäßig manuell sichern (siehe Befehle).
2. **Mailserver in Keycloak** (Realm **challengr** → Realm settings → Email; z. B. Gmail mit App-Passwort,
   `smtp.gmail.com:587`, StartTLS; *Save*, dann *Test connection*). Danach „Verify email“ wieder an.
   Ohne Mailserver geht „Passwort vergessen“ nicht – solche Fälle im Keycloak-Admin manuell zurücksetzen.
   Keycloak 24 kann keine Login-Codes per Mail – wer „einen Code“ verlangt bekommt, hat 2FA (Authenticator) am Konto.
   Danach möglich: Mail ans Team bei neuer Meldung (Backend bräuchte dasselbe Gmail-App-Passwort als Secret).
3. **Laufender Betrieb:** Meldungen im Dashboard („Meldungen“) regelmäßig ansehen; TestFlight-Feedback/Crashs in
   App Store Connect prüfen; Build läuft nach 90 Tagen ab → vorher neu hochladen und der Gruppe „Schule“ zuweisen.
4. **Keycloak auf `start` statt `start-dev` umstellen** (`k8s/` Keycloak-Deployment; braucht Hostname-/Proxy-Einstellungen, vorher Backup).
5. **Nächste Spielideen** (Vorschlag, Reihenfolge): Ranglisten (Schule/Freunde) → Übungsmodus gegen Bot (zugleich B5) →
   tägliche Aufgaben + Shop-Items mit Wirkung (50:50-Joker, Revanche-Ticket, Trophäen-Schild, Tarnumhang), dann Shop öffnen →
   Push-Benachrichtigungen bei Herausforderungen → Hotspot-König, mehr Hotspots, Saisons, Fragen melden in der Quiz-Show,
   Dashboard: Trophäen setzen, Fragen verwalten. Grundsatz: Tageszeit/Nacht nie mit Spielvorteilen verknüpfen (Minderjährige).
6. Später (App Store): B5 Prüfer-Zugang ohne zweiten Spieler (Bot/Übungsmodus), eigener Server + Domain,
   EU-Händlerstatus in App Store Connect, WebApp mit Login.

**Ablauf:** TestFlight-Builds laufen nach 90 Tagen ab → vorher neu hochladen.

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

- **Pfad-Konflikte im Backend:** Eine Klasse mit `@Path("/api/admin/players")` (Sperren) „schluckt“ alle Pfade darunter – neue Admin-Endpunkte deshalb unter eigenem Pfad (z. B. `/api/admin/corrections/{id}`); Klassen mit `@Path("/api")` nicht mit `/api/admin/...` mischen (→ 404).
- **Konfig-Defaults:** `${ENV:...}` in `@ConfigProperty(defaultValue=…)` wird **nicht** aufgelöst – solche Werte in `application.properties` setzen.
- **Dashboard:** CSS-Klasse `error` ist global (roter Kasten) – nicht für Status-Punkte verwenden; bei mehreren gleichzeitigen HTTP-Antworten `markForCheck()` statt `detectChanges()` (sonst NG0100). `package-lock.json` muss zu npm im Build-Container (node:20) passen – nach `npm install` ggf. per `docker run … node:20-alpine npm install --package-lock-only` neu erzeugen.
- **Challenge-Erklärung (`ChallengeIntroGate`):** zwei getrennte Timer (Auto-Start / Bereit-Countdown) – ein gemeinsamer Timer ließ „Bereit machen“ hängen (Build `2610241107`).
- **Entwickler-Demos ohne Login (nur Debug):** `AUDIT_TOON_DEMO=1` (Cartoon-Karte), `AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake` (Challenge mit Erklärung), `AUDIT_RESULT_DEMO=win|lose|draw|friendly` (Ergebnis-Screen, „Weiter“ spielt ihn erneut ab). Lokales Test-Backend auf Port **8081** (8080 belegt ein anderes Projekt).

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
- **Skins aus Spielerfolgen (08.11.):** Requirement `BOUNTIES` (Kopfgeldjäger, 5 kassierte Kopfgelder), `SHARDS` (Kristall-Ragnar, 60 Riss-Splitter) und `SECRET` (Glitch) in `CharacterCatalog`. Export-Index in der `SKINS`-Liste von `upgrade.js`: 10 Blitzritter, 11 Kopfgeldjäger, 12 Glitch, 13 Riss-Wächter, 14 Kristall-Ragnar. Der Boss-Sprite ist mit einer Kopie von `render_map` gerendert (W 384, H 480, Sheet 6144×377), die Pipeline-Datei selbst blieb unverändert.
- **Neue `ObservableObject`-Klassen immer `nonisolated final class`** (Default Actor Isolation = MainActor, sonst malloc-Absturz beim Freigeben) – beim Feature-Paket betraf das `BossFightModel` und `BossShakeCounter`, wie schon `AvatarCustomizationStore`. Spalten in `battle` heißen ohne Unterstrich (`bountybonus`, `winnerlevelup`).
- **Riss-Wächter live testen:** Bosse tauchen nur 15–20 Uhr zufällig auf – zum Testen `POST /api/bosses/spawn` mit **Admin-Login** (Realm-Rolle `admin`) und Body `{"place","latitude","longitude"}` (noch kein Knopf im Dashboard). Beitritt nur im Umkreis von 250 m der **Server-Position**, der Kampf startet erst ab 2 Kämpfern (allein ist er nicht zu schaffen). Bosse liegen nur im Speicher: Nach einem Neustart des Backends (z. B. Deploy) sind alle Bosse weg.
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
