# Plan: LLM-Wiki für Challengr

Stand 10.12.2026. Grundlage: Andrej Karpathys Idee „LLM Wiki“
(https://gist.github.com/karpathy/442a6bf555914893e9891c11519de94f, 04.04.2026).
Ob das Wiki funktioniert, prüfen wir später mit dem Lehrer anhand einer FSD. Die Messgrößen dafür stehen in Abschnitt 5.

## 1. Ziel

Claude soll pro Aufgabe nur das Wissen lesen, das es braucht, statt jedes Mal große Doku-Dateien ganz.
Das spart Tokens, und die Antworten sollen dabei nicht schlechter werden.

Heute liest Claude bei jeder Projektarbeit `CLAUDE.md` (6,5 KB) und `docs/PROJEKT_STAND.md` (31 KB) ganz,
zusammen grob 10.000 Tokens, bevor die eigentliche Arbeit beginnt. Dazu kommen oft `STOLPERFALLEN.md` (14 KB)
und Teile der `CHRONIK.md` (65 KB).

## 2. Die Idee in Kürze

RAG sucht bei jeder Frage neu Textstücke zusammen, und nichts davon bleibt. Beim LLM-Wiki pflegt die KI
stattdessen kleine, verlinkte Markdown-Seiten. Wissen wird einmal aufbereitet und danach nur noch aktuell gehalten.

| Schicht | Bedeutung | Bei Challengr |
|---|---|---|
| Rohquellen | werden nie verändert, gelten als Wahrheit | Code, `git log`, Tester-Feedback, Sprints, FSD, Audit |
| Wiki | gehört der KI, kleine Seiten pro Thema | `docs/wiki/` (neu) |
| Schema | Anleitung für den Agenten | `CLAUDE.md` |

Sonderdateien:
- `index.md`: eine Zeile pro Seite (Link und Inhalt). Claude liest immer zuerst nur den Index.
- `log.md`: wird nur ergänzt, jeder Eintrag beginnt mit `## [JJJJ-MM-TT] typ | Titel`, damit man ihn mit grep findet.

Abläufe:
- **Einarbeiten (Ingest):** neue Quelle (Feature, Deploy, Feedback, Entscheidung) lesen, betroffene Seiten anpassen, Index und Log nachziehen.
- **Abfragen (Query):** Index lesen, dann gezielt die Seiten, mit Quellenangabe antworten. Gute Antworten als neue Seite ablegen.
- **Prüfen (Lint):** veraltete Seiten, Widersprüche, Seiten ohne eingehende Links und fehlende Querverweise finden.

Bekannte Schwäche: Wer nur das Wiki liest, verliert Details. Deshalb verlinkt jede Seite ihre Rohquellen (Code-Pfade, Commits),
und Claude darf jederzeit dorthin weiterlesen. Den Code findet Claude weiter über `graphify-out/`. Das Wiki ergänzt den Graphen
um Regeln, Stand und Entscheidungen.

## 3. Aufbau

```
docs/wiki/
  index.md          Katalog, Ziel unter ca. 1.500 Tokens
  log.md            Protokoll (ersetzt künftig die CHRONIK, die alte bleibt als Rohquelle)
  ueberblick.md     kurz: was live ist, was als Nächstes kommt
  systeme/          Spielregeln (heute docs/regeln/*.md)
  komponenten/      backend, ios, android, dashboard, deployment
  figuren/          eine Seite pro Figur
  events/           eine Seite pro Event bzw. Aufgabe
  stolperfallen/    STOLPERFALLEN.md nach Themen aufgeteilt
  entscheidungen/   warum etwas so gebaut ist
  befehle.md        Tests, Deploy, TestFlight (heute PROJEKT_STAND Abschnitt 6)
```

Jede Seite bekommt Frontmatter:

```yaml
---
titel: Kopfgeld
stand: 2026-12-10
code: [Backend/challengrbackend/src/main/java/.../BountyService.java]
quellen: [docs/projekt/CHRONIK.md, Commit abc1234]
---
```

## 4. Etappen (jeweils ein eigener Chat)

**Etappe 0: Ausgangsmessung (vor jedem Umbau!)**
Die Testfragen schreiben und die Messung im heutigen Zustand durchführen (siehe Abschnitt 5). Später gibt es sonst nichts zum Vergleichen.

**Etappe 1: Wiki anlegen**
- `docs/wiki/` mit Index, Log und Überblick anlegen.
- `PROJEKT_STAND.md`, `STOLPERFALLEN.md` und `regeln/` auf Seiten aufteilen. Die alten Dateien werden zu kurzen Verweisen oder kommen in die Rohquellen.
- `CLAUDE.md` als Schema umbauen: „zuerst `docs/wiki/index.md` lesen“, Regeln für Einarbeiten, Abfragen und Prüfen.

**Etappe 2: Pflege automatisieren**
- Prüf-Skript ohne KI (`scripts/wiki-lint`): prüft, ob die `code:`-Pfade existieren und ob `git log` sie seit `stand` geändert hat.
  Wenn ja, wird die Seite als veraltet gemeldet. Außerdem prüft es auf tote Links, Seiten ohne eingehende Links und Seiten, die im Index fehlen.
- `doku-pfleger` wird zum Wiki-Pfleger: arbeitet neue Arbeit ein und überarbeitet nur die als veraltet gemeldeten Seiten.

**Etappe 3: Nachmessung und FSD mit dem Lehrer**

## 5. Messgrößen für die FSD

| Kennzahl | Wie gemessen | Ziel |
|---|---|---|
| Kontext beim Einstieg | Tokens, die Claude vor der eigentlichen Arbeit liest (Pflichtdateien) | mindestens 60 % weniger als heute |
| Tokens pro Aufgabe | dieselben 5 typischen Aufgaben vorher und nachher, Verbrauch laut `/cost` bzw. Session-Log | spürbar weniger |
| Antwortqualität | 20 feste Testfragen mit bekannter Antwort (Regeln, Stand, Code-Ort, Stolperfallen, Entscheidungen), vorher und nachher | mindestens gleich viele richtig |
| Aktualität | Prüf-Skript meldet nach einem Feature-Commit die betroffenen Seiten | 0 veraltete Seiten nach einem Pflegelauf |

Die Testfragen und Antworten kommen nach `docs/wiki-test/fragen.md`. Jede Frage wird in einem frischen Chat gestellt,
damit nichts aus dem Verlauf mithilft.
