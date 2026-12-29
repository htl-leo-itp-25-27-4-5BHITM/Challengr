---
titel: Rohquellen und weitere Doku
stand: 2026-12-14
code: []
quellen: [CLAUDE.md (Inhaltsverzeichnis bis 10.12.)]
---

# Rohquellen und weitere Doku

Dateien außerhalb des Wikis. Sie werden nicht umgeschrieben, sondern sind Quelle für Wiki-Seiten. Pfade relativ zu `docs/`.
Wird eine Doku-Datei angelegt, verschoben oder gelöscht, diese Tabelle anpassen (`node scripts/pruefen.mjs doku` prüft das).

| Datei | Inhalt | Lesen, wenn … |
|---|---|---|
| `PROJEKT_STAND.md`, `STOLPERFALLEN.md` | nur noch Verweise aufs Wiki; Inhalt bis 10.12. in `git log` | nie |
| `PERFORMANCE.md` | Lasttest mit 1000 Bots (Skript, Ablauf), Messergebnisse, erledigte und nächste Optimierungen | es um Performance, Lasttest oder viele Spieler gleichzeitig geht |
| `AGENTEN.md` | die 7 Helfer-Agenten mit Modell und Rechten | du Arbeit abgeben oder einen Agenten ändern willst |
| `TESTFLIGHT_TESTER_TEXT.md` | Text „Was soll getestet werden?“ zum aktuellen Build | ein neuer Build hochgeladen wird |
| `projekt/Plan-bis-Jaenner.md` | Plan 04.12. bis Ende Jänner: Englisch → Android → Release, was zum Start drin/draußen bleibt, Kosten | es um Zeitplan, Release, Android-Start oder Kosten geht |
| `projekt/CHRONIK.md` | Geschichte: Features mit Commits, alte Deploys, Backups, Builds, Aufträge | du wissen willst, wann oder warum etwas gebaut wurde |
| `audit/TESTFLIGHT_SECURITY_CHECKLIST.md` | Sicherheits- und Datenschutz-Checkliste mit Umsetzungsstand | es um Datenschutz, Sicherheit oder App-Review geht |
| `audit/TESTFLIGHT_ANLEITUNG.md` | Handgriffe bis zum öffentlichen TestFlight-Link (Stand 12.10.) | TestFlight-Einstellungen geändert werden |
| `projekt/App-Store-Guidelines.md` | Zusammenfassung der App-Review-Richtlinien | es Richtung App Store geht |
| `STICKER_EMOTES.md` | erledigter Auftrag Sticker-Emotes (04.11.), Vorlage für Auftrag-Dateien | du einen großen Auftrag als Datei schreibst |
| `projekt/LLM-Wiki-Plan.md` | Plan: Doku als LLM-Wiki (Index, Log, kleine Seiten) zum Token-Sparen, Etappen, Messgrößen und Ausgangsmessung (Abschnitt 6) für die FSD mit dem Lehrer | es um das Wiki, Token-Sparen oder dessen FSD geht |
| `projekt/FSD-LLM-Wiki.md` | kurze FSD zum LLM-Wiki für den Lehrer: Ziel, Idee, Aufbau, Messergebnis | es um die Schul-Abgabe zum Wiki geht |
| `wiki-test/` | Testfragen, Mess-Skript `messen.py` und Ergebnisse vorher/nachher fürs LLM-Wiki | gemessen wird (nie im Alltag lesen) |
| `projekt/Android-Handytest.md` | Checkliste für den Test am echten Android-Handy | Basti am Handy testet |
| `projekt/Android-Fable-Plan.md`, `Android-Roadmap.md`, `Android-Stand.md` | Plan, Technik und Stand der Android-Version (Code in `Android/Challengr`, erster Sprint seit 10.12.) | an Android gearbeitet wird |
| `projekt/Sensors_Swift.md` | iPhone-Sensoren (Core Motion, Core Location) für gemessene Challenges | du an gemessenen Challenges arbeitest |
| `projekt/Keycloak_Spezifikation.md` | Konzept der Keycloak-Anbindung (OIDC, PKCE) | du an Login oder Rollen arbeitest |
| `DOCKER_SETUP.md` | lokales Dashboard gegen die Cloud, lokaler Docker-Stack | du ohne TestHarness lokal startest |
| `projekt/Command-Cheatsheet.md` | ältere Befehlssammlung (21.10.) | selten, aktuelle Befehle stehen in [Befehle](befehle.md) |
| `projekt/RankingSystem.md` | ursprüngliches Punktesystem, veraltet (heute Trophäen über `TrophyMath`) | fast nie |
| `projekt/FSD.md`, `projekt/ProjectProposal.md` | Spezifikation und Projektantrag für die Schule (Englisch, FSD Stand 28.09.); Abgleich mit dem Wiki: [FSD-Abgleich](fsd-abgleich.md) | es um Schule, Sprint-Review oder Diplomarbeit geht |
| `projekt/Sprints/` | Sprint-Protokolle 10/2025 bis 05/2026 | es um Schule oder Projektgeschichte geht |
| `projekt/*.html`, `projekt/Retrospektive.docx` | Schul-Präsentationen und Retrospektive | nie für Code-Arbeit |
| `audit/` (Rest) | iOS-Audit vom 30.09. mit Logs und Screenshots, veraltet | fast nie |
