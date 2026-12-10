# Challengr – Anleitung für Claude

Ortsbasiertes Multiplayer-Spiel fürs iPhone (Android im Bau): Spieler in der Nähe sehen sich auf einer 3D-Karte und fordern sich heraus
(Liga um Trophäen, Friendly, Quiz-Show). Der öffentliche TestFlight-Test läuft, viele Tester sind minderjährig.

**Das Projektwissen steht im Wiki `docs/wiki/`. Bei Arbeit am Projekt zuerst `docs/wiki/index.md` lesen**, dann nur die Seiten,
die zur Aufgabe passen (Einstieg: `ueberblick.md`). Code findest du über den Wissensgraphen in `graphify-out/`, das Wiki ergänzt ihn
um Regeln, Stand und Entscheidungen. Für kurze Fragen reicht diese Datei.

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
- Mehrspieler-Features testet der Nutzer selbst in zwei Simulatoren (`sim-vorbereiter`), statt auf lange automatische Demos zu warten.

## Wiki pflegen

Das Wiki gehört dir: kleine Seiten pro Thema, untereinander verlinkt. Rohquellen (Code, `git log`, `docs/projekt/`, Feedback, Audit)
werden nicht umgeschrieben, sie sind die Wahrheit. Jede Seite hat Frontmatter: `titel`, `stand` (JJJJ-MM-TT), `code` (Pfade ab Repo-Wurzel), `quellen`.

- **Abfragen:** Index lesen, dann gezielt die Seiten. Reicht eine Seite nicht oder wirkt sie veraltet, in ihren `code:`-Pfaden
  und Quellen weiterlesen. Mit Seite oder Datei als Quelle antworten. Eine gute, wiederverwendbare Antwort als neue Seite ablegen.
- **Einarbeiten** (nach Feature, Fix, Deploy, Build, Backup, Entscheidung): betroffene Seiten im selben Commit anpassen und `stand`
  setzen, Erledigtes aus `offene-punkte.md` löschen, Eintrag oben in `log.md` (`## [JJJJ-MM-TT] typ | Titel`), neue Seite in `index.md`.
  Ändert sich eine Spielregel im Code, die Seite in `systeme/` anpassen (WENN/DANN, Zahlen, Sonderfälle, Wo im Code).
  Neue Stolperfalle → passende Seite in `stolperfallen/`. Lange Einarbeitungen kann der Agent `doku-pfleger` übernehmen.
- **Prüfen:** `node scripts/pruefen.mjs doku` meldet ohne KI tote Links, Seiten ohne Index-Eintrag, ohne Frontmatter oder ohne eingehenden Link,
  fehlende `code:`-Pfade und **veraltete Seiten** (ihr `code:` wurde seit dem Commit geändert, der `stand` zuletzt gesetzt hat).
  Veraltete Seiten gegen die gemeldeten Commits prüfen und `stand` neu setzen, auch wenn sich nichts ändert (am selben Tag mit Uhrzeit:
  `stand: 2026-12-10 14:30`). Widersprüche und fehlende Querverweise findet nur das Lesen; Pflegelauf: `doku-pfleger`.
- Seiten kurz halten (eine Seite = ein Thema). Lieber eine neue Seite als eine lange. Keine Geschichte in Themen-Seiten, die gehört ins Log.

## Helfer-Agenten

In `.claude/agents/`, Übersicht in `docs/AGENTEN.md`: `test-laeufer` (Tests), `ui-pruefer` (Screenshots),
`sim-vorbereiter` (zwei Simulatoren), `live-check` (nach dem Deploy), `doku-pfleger` (Wiki nach Feature, Deploy oder Build),
`feedback-sichter` (Tester-Feedback), `figuren-pipeline` (neue Figur spielbar machen).

## Wo der Code liegt

| Teil | Ordner | Technik |
|---|---|---|
| iOS-App | `Swift/Challengr/` | SwiftUI, MapKit, SceneKit (3D-Figuren) |
| Android-App | `Android/Challengr/` | Kotlin, MapLibre, AppAuth (Branch `feature/android`) |
| Backend | `Backend/challengrbackend/` | Quarkus (Java 25), REST + WebSocket `/ws/game`, PostgreSQL, Keycloak |
| Dashboard | `Dashboard/` | Angular 21 mit SSR |
| WebApp | `WebApp/` | Vite, nur für Tests, im Betrieb abgeschaltet |
| Deployment | `k8s/`, `scripts/` | Leo Cloud (Kubernetes), Images auf ghcr.io |
| Design | `Design/` | Konzepte, Assets, Sounds |

Befehle für Tests, Deploy und TestFlight: `docs/wiki/befehle.md`. Übrige Doku außerhalb des Wikis: `docs/wiki/quellen.md`.

## Außerhalb des Repos (`~/Developer/ChallengrProjekt/`)

| Ordner | Inhalt |
|---|---|
| `TestHarness/` | lokales Test-Backend, Testdaten, UI-Tests, Zwei-Simulator-Skripte (Ablauf in `TestHarness/README.md`) |
| `Character3D/` | 3D-Figuren-Pipeline: Entwürfe, Quellen, Export für die App |
| `Backups/` | Datenbank-Backups der Leo Cloud |
| `Werbevideo/`, `Sticker/`, `SocialMedia/` | Videos, WhatsApp-Sticker, Social-Media-Material |
