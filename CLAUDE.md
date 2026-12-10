# Challengr – Anleitung für Claude

Ortsbasiertes Multiplayer-Spiel fürs iPhone: Spieler in der Nähe sehen sich auf einer 3D-Karte und fordern sich heraus
(Liga um Trophäen, Friendly, Quiz-Show). Der öffentliche TestFlight-Test läuft, viele Tester sind minderjährig.

**Bei Arbeit am Projekt zuerst `docs/PROJEKT_STAND.md` lesen** (aktueller Stand, offene Punkte, Befehle, Stolperfallen).
Für kurze Fragen reicht diese Datei. Alles andere nur lesen, wenn das Inhaltsverzeichnis unten es nahelegt.

## Regeln

- Auf Deutsch antworten, Doku und Commit-Nachrichten auf Deutsch.
- Fertige und getestete Schritte selbst committen, gern klein und oft.
  **Pushen, Merge, Deploy und TestFlight-Upload nur nach Rückfrage.**
- Live-Datenbank nur lesen. Schreibzugriffe, Backups per kubectl und Passwort-Eingaben macht der Nutzer selbst
  (Befehle vorbereiten). Vor einem Deploy mit neuen Tabellen oder Spalten: Backup in `~/Developer/ChallengrProjekt/Backups/` prüfen.
- Nie Passwörter, Schlüssel oder Tokens in Code, Doku oder Commits. Sie liegen in Bitwarden (Ordner „Challengr“)
  und in Kubernetes-Secrets.
- Die Schule nicht nennen (Bundle-ID, Texte). Ausnahmen: die Server-URL `it220257.cloud.htl-leonding.ac.at`
  und der Hotspot „HTL Leonding“ im Spiel.
- Wegen minderjähriger Tester: Spielmechaniken nie an Tageszeit oder Nacht koppeln, nur öffentliche Orte, nichts Gefährliches.
- Ändert sich eine Spielregel im Code, die passende Datei in `docs/regeln/` im selben Commit anpassen.
- Mehrspieler-Features testet der Nutzer selbst in zwei Simulatoren (`sim-vorbereiter`), statt auf lange automatische Demos zu warten.

## Helfer-Agenten

In `.claude/agents/`, Übersicht in `docs/AGENTEN.md`: `test-laeufer` (Tests), `ui-pruefer` (Screenshots),
`sim-vorbereiter` (zwei Simulatoren), `live-check` (nach dem Deploy), `doku-pfleger` (Doku nach Feature, Deploy oder Build),
`feedback-sichter` (Tester-Feedback), `figuren-pipeline` (neue Figur spielbar machen).

## Wo der Code liegt

| Teil | Ordner | Technik |
|---|---|---|
| iOS-App | `Swift/Challengr/` | SwiftUI, MapKit, SceneKit (3D-Figuren) |
| Backend | `Backend/challengrbackend/` | Quarkus (Java 25), REST + WebSocket `/ws/game`, PostgreSQL, Keycloak |
| Dashboard | `Dashboard/` | Angular 21 mit SSR |
| WebApp | `WebApp/` | Vite, nur für Tests, im Betrieb abgeschaltet |
| Deployment | `k8s/`, `scripts/` | Leo Cloud (Kubernetes), Images auf ghcr.io |
| Design | `Design/` | Konzepte, Assets, Sounds |

Code zuerst über den Wissensgraphen in `graphify-out/` suchen. Befehle für Tests, Deploy und TestFlight stehen in
`docs/PROJEKT_STAND.md`, Abschnitt 6.

## Inhaltsverzeichnis `docs/`

| Datei | Inhalt | Lesen, wenn … |
|---|---|---|
| `PROJEKT_STAND.md` | aktueller Stand, was live ist, offene Punkte, Befehle, wichtigste Stolperfallen | du am Projekt arbeitest (immer zuerst) |
| `regeln/*.md` | Spielregeln pro System (WENN/DANN, Zahlen, Sonderfälle, Wo im Code): `liga-trophaeen`, `quiz-show`, `kopfgeld`, `erzfeind`, `chaos-stunde`, `figuren-stufen`, `aufgaben-events`, `sticker` | du eine Spielregel brauchst oder änderst (vor dem Code lesen) |
| `PERFORMANCE.md` | Lasttest mit 1000 Bots (Skript, Ablauf), Messergebnisse, erledigte und nächste Optimierungen | es um Performance, Lasttest oder viele Spieler gleichzeitig geht |
| `STOLPERFALLEN.md` | alle Stolperfallen nach Themen: TestFlight, Backend, Dashboard, App, Karte, Figuren, Sticker, Features testen, Test-Setup | du deployst, TestFlight hochlädst oder an Dashboard, Figuren, Stickern oder Tests arbeitest |
| `AGENTEN.md` | die 7 Helfer-Agenten mit Modell und Rechten | du Arbeit abgeben oder einen Agenten ändern willst |
| `TESTFLIGHT_TESTER_TEXT.md` | Text „Was soll getestet werden?“ zum aktuellen Build | ein neuer Build hochgeladen wird |
| `projekt/Plan-bis-Jaenner.md` | Plan 04.12. bis Ende Jänner: Englisch → Android → Release, was zum Start drin/draußen bleibt, Kosten | es um Zeitplan, Release, Android-Start oder Kosten geht |
| `projekt/CHRONIK.md` | Geschichte: Features mit Commits, alte Deploys, Backups, Builds, Aufträge | du wissen willst, wann oder warum etwas gebaut wurde |
| `audit/TESTFLIGHT_SECURITY_CHECKLIST.md` | Sicherheits- und Datenschutz-Checkliste mit Umsetzungsstand | es um Datenschutz, Sicherheit oder App-Review geht |
| `audit/TESTFLIGHT_ANLEITUNG.md` | Handgriffe bis zum öffentlichen TestFlight-Link (Stand 12.10.) | TestFlight-Einstellungen geändert werden |
| `projekt/App-Store-Guidelines.md` | Zusammenfassung der App-Review-Richtlinien | es Richtung App Store geht |
| `STICKER_EMOTES.md` | erledigter Auftrag Sticker-Emotes (04.11.), Vorlage für Auftrag-Dateien | du einen großen Auftrag als Datei schreibst |
| `projekt/LLM-Wiki-Plan.md` | Plan: Doku als LLM-Wiki (Index, Log, kleine Seiten) zum Token-Sparen, Etappen, Messgrößen und Ausgangsmessung (Abschnitt 6) für die FSD mit dem Lehrer | es um das Wiki, Token-Sparen oder dessen FSD geht |
| `wiki-test/` | Testfragen, Mess-Skript `messen.py` und Ergebnisse vorher/nachher fürs LLM-Wiki | gemessen wird (nie im Alltag lesen) |
| `projekt/Android-Fable-Plan.md`, `Android-Roadmap.md`, `Android-Stand.md` | Plan, Technik und Stand der Android-Version (Code in `Android/Challengr`, erster Sprint seit 10.12.) | an Android gearbeitet wird |
| `projekt/Sensors_Swift.md` | iPhone-Sensoren (Core Motion, Core Location) für gemessene Challenges | du an gemessenen Challenges arbeitest |
| `projekt/Keycloak_Spezifikation.md` | Konzept der Keycloak-Anbindung (OIDC, PKCE) | du an Login oder Rollen arbeitest |
| `DOCKER_SETUP.md` | lokales Dashboard gegen die Cloud, lokaler Docker-Stack | du ohne TestHarness lokal startest |
| `projekt/Command-Cheatsheet.md` | ältere Befehlssammlung (21.10.) | selten, aktuelle Befehle stehen im Projektstand |
| `projekt/RankingSystem.md` | ursprüngliches Punktesystem, veraltet (heute Trophäen über `TrophyMath`) | fast nie |
| `projekt/FSD.md`, `projekt/ProjectProposal.md` | Spezifikation und Projektantrag für die Schule (Englisch, Stand 21.10.) | es um Schule oder Diplomarbeit geht |
| `projekt/Sprints/` | Sprint-Protokolle 10/2025 bis 05/2026 | es um Schule oder Projektgeschichte geht |
| `projekt/*.html`, `projekt/Retrospektive.docx` | Schul-Präsentationen und Retrospektive | nie für Code-Arbeit |
| `audit/` (Rest) | iOS-Audit vom 30.09. mit Logs und Screenshots, veraltet | fast nie |

Wird eine Doku-Datei angelegt, verschoben oder gelöscht, diese Tabelle mit anpassen.

## Außerhalb des Repos (`~/Developer/ChallengrProjekt/`)

| Ordner | Inhalt |
|---|---|
| `TestHarness/` | lokales Test-Backend, Testdaten, UI-Tests, Zwei-Simulator-Skripte (Ablauf in `TestHarness/README.md`) |
| `Character3D/` | 3D-Figuren-Pipeline: Entwürfe, Quellen, Export für die App |
| `Backups/` | Datenbank-Backups der Leo Cloud |
| `Werbevideo/`, `Sticker/`, `SocialMedia/` | Videos, WhatsApp-Sticker, Social-Media-Material |
