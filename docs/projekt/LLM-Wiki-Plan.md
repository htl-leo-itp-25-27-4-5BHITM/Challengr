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
  offene-punkte.md  offene Punkte (umgesetzt in Etappe 1)
  quellen.md        Doku außerhalb des Wikis mit „Lesen, wenn …“ (umgesetzt in Etappe 1)
  material.md       Material außerhalb des Repos (umgesetzt in Etappe 1)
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

_Erledigt am 10.12.2026._ Umgesetzt und abweichend vom Plan:
- 30 Seiten: `index.md`, `ueberblick.md`, `offene-punkte.md`, `befehle.md`, `log.md`, `quellen.md` (Doku außerhalb des Wikis, früher Tabelle in `CLAUDE.md`),
  `material.md`, `systeme/` (8 Regel-Dateien per `git mv`), `komponenten/` (backend, ios, android, dashboard, deployment, sicherheit),
  `stolperfallen/` (9 Themen, „Karte“ steckt in `app-swift.md`), `entscheidungen/` (4 Seiten).
- `figuren/` und `events/` gibt es noch nicht: Dafür stand nichts in den alten Dateien. Sie entstehen beim Einarbeiten.
- `PROJEKT_STAND.md` und `STOLPERFALLEN.md` sind kurze Verweise. Die `CHRONIK.md` bleibt als Rohquelle und wird nicht mehr ergänzt.
  Was im Projektstand stand, aber nicht in der Chronik (Bann- und Freunde-Fix 04.12., Riss-Wächter-Ausbau 02.12.), ist im `log.md` nachgetragen.
- `CLAUDE.md` ist das Schema (Abfragen, Einarbeiten, Prüfen), `doku-pfleger` arbeitet ins Wiki ein.
- `node scripts/pruefen.mjs doku` prüft schon tote Links, Seiten ohne Index-Eintrag, fehlende `code:`-Pfade und die Quellen-Liste.
  Für Etappe 2 fehlt noch: Seiten melden, deren `code:`-Dateien sich seit `stand` geändert haben, und Seiten ohne eingehende Links.
- Größe beim Einstieg: `CLAUDE.md` 4,6 KB + `index.md` 4,1 KB + `ueberblick.md` 2,7 KB = 11,3 KB (vorher 38,4 KB).
  Mit dem Verhältnis aus der Ausgangsmessung (rund 1,9 Byte pro Token) sind das etwa 6.000 Tokens, also rund −70 %. Gemessen wird in Etappe 3.
  Der Index liegt mit etwa 2.100 Tokens über der Schätzung von 1.500.

**Etappe 2: Pflege automatisieren**
- Prüf-Skript ohne KI (`scripts/wiki-lint`): prüft, ob die `code:`-Pfade existieren und ob `git log` sie seit `stand` geändert hat.
  Wenn ja, wird die Seite als veraltet gemeldet. Außerdem prüft es auf tote Links, Seiten ohne eingehende Links und Seiten, die im Index fehlen.
- `doku-pfleger` wird zum Wiki-Pfleger: arbeitet neue Arbeit ein und überarbeitet nur die als veraltet gemeldeten Seiten.

_Erledigt am 10.12.2026._ Umgesetzt und abweichend vom Plan:
- Kein eigenes `scripts/wiki-lint`: Die Prüfungen stecken in `node scripts/pruefen.mjs doku` (Funktion `wikiPflege`), weil dort schon
  tote Links, Index und `code:`-Pfade geprüft wurden. Neu: Frontmatter (`titel`, `stand`), Seiten ohne eingehenden Link
  (Links aus `index.md` und `log.md` zählen nicht) und veraltete Seiten. Läuft in unter 1 s.
- **Veraltet** heißt: `git log` findet Commits auf die `code:`-Pfade nach dem Commit, der die `stand:`-Zeile zuletzt geändert hat
  (`git log -G'^stand:'`). Ein reines Datum reicht dafür nicht, weil Code und Doku oft am selben Tag geändert werden.
  Deshalb darf `stand` eine Uhrzeit haben (`stand: 2026-12-10 14:30`), wenn eine Seite am selben Tag erneut geprüft wird.
  Seiten, die gerade bearbeitet werden (nicht committet, `stand` heute), gelten als aktuell.
- Erster Lauf: 1 veraltete Seite (`stolperfallen/app-swift.md` nach dem Karten-Commit `810406c`, war noch richtig) und
  7 Seiten ohne eingehenden Link, alle verlinkt. Im Test-Worktree geprüft: Änderung an `BountyService.java` → `systeme/kopfgeld.md`
  wird gemeldet, nach neuem `stand` nicht mehr.
- `doku-pfleger` hat einen Abschnitt „Pflegelauf“ (nur gemeldete Seiten, Diffs der `code:`-Dateien statt ganzer Dateien, `stand` immer neu setzen)
  und lässt sich auch nur mit „Pflegelauf“ aufrufen. `CLAUDE.md` (Prüfen), `docs/AGENTEN.md` und `befehle.md` sind nachgezogen.
- Grenze: Widersprüche zwischen Seiten und fehlende Querverweise findet das Skript nicht, das bleibt Lesearbeit. Seiten ohne `code:`
  (z. B. `ueberblick.md`, `offene-punkte.md`) werden nie als veraltet gemeldet.

**Etappe 3: Nachmessung und FSD mit dem Lehrer**

_Nachmessung erledigt am 10.12.2026_, Ergebnisse in Abschnitt 7, ausführlich in `docs/wiki-test/vergleich.md`.
Unterlage für die FSD: `docs/projekt/FSD-LLM-Wiki.md`. Die FSD selbst steht noch aus.

**Etappe 4: Agenten und Skills für iOS und Android – erledigt 10.12.** (Vorschlag des Lehrers, 10.12.; unabhängig von Etappe 3, darf auch vorher laufen)
Ziel: Wiederkehrende Arbeit an beiden Apps läuft über Helfer statt über lange Erklärungen im Chat.
Ein Agent arbeitet getrennt und meldet nur das Ergebnis (spart Tokens bei langen Logs), ein Skill ist eine Anleitung, die Claude im Chat lädt.
Stand 10.12.: 7 Agenten in `.claude/agents/`, keiner kann Android; keine Skills (`.claude/skills/` fehlt).
Abläufe stehen heute nur als Text in `docs/wiki/befehle.md` und `docs/projekt/Android-Stand.md` („So testet man“).
- Agenten erweitern statt verdoppeln:
  - `test-laeufer`: Android-Tests (`./gradlew :app:testDebugUnitTest`).
  - `ui-pruefer`: Screenshots aus dem Emulator (`adb screencap`).
  - `sim-vorbereiter`: Option „iPhone + Android“ (Emulator `Pixel_10` mit Standort) für den Test zwischen beiden Plattformen.
  - **4a erledigt 10.12.:** alle drei erweitert und ausprobiert, `docs/AGENTEN.md` und `befehle.md` nachgezogen. Erkenntnis: iPhone + Android geht nur über den Live-Server,
    solange die Android-App kein lokales Backend kennt.
- Skills in `.claude/skills/`:
  - `ios-release`: Build-Nummer, TestFlight-Upload, Tester-Text, App vor Backend, danach `doku-pfleger`.
  - `android-release`: AAB bauen, interner Test in der Play Console (erst, wenn Play bereit ist).
  - `feature-beide-plattformen`: Checkliste Backend, iOS, Android, Ausschlüsse über `X-App-Platform`, Reihenfolge bei neuen Nachrichtentypen.
  - `deploy`: Backup prüfen, `deploy-cloud.sh`, danach `live-check`.
  - **4b erledigt 10.12.:** alle vier in `.claude/skills/<name>/SKILL.md` (Frontmatter, Grenzen, nummerierte Checkliste mit Verweisen ins Wiki),
    `android-release` nur als Gerüst („noch nicht benutzbar“: Signierung, Play-Eintrag, Datenschutz offen). Übersicht in `docs/AGENTEN.md`, Hinweis in `befehle.md`.
- Grenzen: Push, Merge, Deploy und Uploads bleiben Rückfrage-Schritte, auch in Skills. `docs/AGENTEN.md` und `befehle.md` nachziehen.
- Für die FSD: kurz zeigen, welcher Helfer wofür da ist; Messung nicht nötig.

## 5. Messgrößen für die FSD

| Kennzahl | Wie gemessen | Ziel |
|---|---|---|
| Kontext beim Einstieg | Tokens, die Claude vor der eigentlichen Arbeit liest (Pflichtdateien) | mindestens 60 % weniger als heute |
| Tokens pro Aufgabe | dieselben 5 typischen Aufgaben vorher und nachher, Verbrauch laut `/cost` bzw. Session-Log | spürbar weniger |
| Antwortqualität | 20 feste Testfragen mit bekannter Antwort (Regeln, Stand, Code-Ort, Stolperfallen, Entscheidungen), vorher und nachher | mindestens gleich viele richtig |
| Aktualität | Prüf-Skript meldet nach einem Feature-Commit die betroffenen Seiten | 0 veraltete Seiten nach einem Pflegelauf |

Die Testfragen und Antworten kommen nach `docs/wiki-test/fragen.md`. Jede Frage wird in einem frischen Chat gestellt,
damit nichts aus dem Verlauf mithilft.

## 6. Ausgangsmessung (Etappe 0, 10.12.2026)

Alles liegt in `docs/wiki-test/`: Fragen und Aufgaben in `fragen.md`, Skript `messen.py`, Rohdaten und `bericht.md`
in `ergebnisse/2026-12-10-vorher/`.

**Methode.** Jede Frage und jede Aufgabe läuft in einer frischen Sitzung (`claude -p` im Repo) mit dem Modell `claude-sonnet-5-5`.
Erlaubt sind nur lesende Werkzeuge, keine Unter-Agenten. Die Tokens stammen aus der JSON-Ausgabe, also aus dem echten Tokenizer.
Ob eine Antwort stimmt, prüft ein zweiter Lauf ohne Werkzeuge gegen „Erwartet“ und vergibt richtig, teilweise oder falsch.
Die Größe einer Datei ergibt sich aus dem Kontext nach dem Lesen minus dem Kontext davor, dreimal gemessen, davon der Median.

| Kennzahl | Ausgangswert |
|---|---|
| Einstieg (Pflichtdateien) | **20.453 Tokens** = `CLAUDE.md` 3.611 (automatisch geladen) + `PROJEKT_STAND.md` 16.842 |
| weitere große Dateien | `STOLPERFALLEN.md` 7.463, `CHRONIK.md` 34.771, eine Regel-Datei (Kopfgeld) 1.968 |
| 20 Testfragen | 16 richtig, 4 teilweise (F01, F05, F09, F14), 0 falsch; im Schnitt 119.229 Tokens (davon 24.929 neu), 2,5 Aufrufe, 0,11 $ |
| 5 Aufgaben | 5 richtig; im Schnitt 296.951 Tokens (davon 34.887 neu), 5,4 Aufrufe, 0,20 $ |
| echte Chats 10.11.–09.12. | 83 Chats. `PROJEKT_STAND.md` wurde in 20 davon gelesen (183 Lese-Aufrufe), `CHRONIK.md` in 8 (57), `STOLPERFALLEN.md` in 7 (23), `regeln/` in 5 (41) |

Die ganze Messung kostete rund 3,50 $ zum Listenpreis und lief über das Abo.

**Befunde.**
1. In den Testläufen hat Claude `PROJEKT_STAND.md` nie gelesen. Es suchte gleich gezielt mit grep in Code und Doku.
   Eine Sitzung startet mit rund 46.000 Tokens. Davon ist `CLAUDE.md` nur 3.600, der Rest sind Systemanweisung, Werkzeuge,
   die globale Anleitung und die Erinnerungen. Das Wiki wird die Tokens pro Frage deshalb kaum senken.
2. Die Ersparnis zeigt sich dort, wo die großen Dateien wirklich gelesen werden: beim Einstieg nach Anleitung und in echten Chats
   (183 Lese-Aufrufe auf `PROJEKT_STAND.md` in einem Monat, oft in Teilen).
3. Die 4 Antworten mit „teilweise“ waren richtig, aber zu knapp, weil sie höchstens 5 Sätze haben durften.
   Bei der Nachmessung gilt dieselbe Grenze.

**Vorschlag für die Ziele in Abschnitt 5** (mit dem Lehrer abstimmen):
- Einstieg: höchstens 8.181 Tokens (−60 %), also `CLAUDE.md` + `wiki/index.md` + Überblick zusammen.
- Tokens pro Frage und Aufgabe: nicht mehr als vorher. „Spürbar weniger“ ist nach Befund 1 kaum erreichbar.
- Neue Kennzahl: Lese-Aufrufe auf große Doku-Dateien in echten Chats eines Monats (`messen.py sitzungen`), Ziel deutlich weniger.

**Nachmessung** mit denselben Befehlen, nur mit anderem Lauf-Namen:
```
python3 docs/wiki-test/messen.py einstieg CLAUDE.md docs/wiki/index.md docs/wiki/ueberblick.md --lauf JJJJ-MM-TT-nachher
python3 docs/wiki-test/messen.py fragen   --lauf JJJJ-MM-TT-nachher --parallel 5
python3 docs/wiki-test/messen.py aufgaben --lauf JJJJ-MM-TT-nachher --parallel 5
python3 docs/wiki-test/messen.py bewerten --lauf JJJJ-MM-TT-nachher --parallel 6
python3 docs/wiki-test/messen.py bericht  --lauf JJJJ-MM-TT-nachher
python3 docs/wiki-test/messen.py sitzungen --seit <Wiki-Start> --bis <+1 Monat> --lauf JJJJ-MM-TT-nachher
```
Wenn sich eine Regel im Code geändert hat, die betroffene Frage als „veraltet“ markieren und nicht mitzählen. Der Text der Frage bleibt.

## 7. Nachmessung (Etappe 3, 10.12.2026)

Gleiche Befehle, gleiches Modell und gleiche Prompts wie in Abschnitt 6, Lauf `2026-12-10-nachher`.
Ausführlich mit allen Tabellen: `docs/wiki-test/vergleich.md`.

| Messgröße | Ziel | vorher | nachher | Ergebnis |
|---|---|---:|---:|---|
| Einstieg (Pflichtdateien) | höchstens 8.181 | 20.453 | 6.941 | −66 %, erreicht |
| Tokens pro Frage | nicht mehr als vorher | 119.229 | 127.736 | +7 %, knapp verfehlt |
| Tokens pro Aufgabe | nicht mehr als vorher | 296.951 | 277.934 | −6 %, erreicht |
| Antwortqualität | mindestens gleich | 21 von 25 richtig, 68/72 Punkte | 21 von 25 richtig, 68/72 Punkte | gleich, aber 1 echter Fehler (A4) |
| Aktualität | 0 veraltete Seiten nach Pflegelauf | – | 1 gemeldet → 0 | erreicht |
| Lese-Aufrufe in echten Chats | deutlich weniger | 183 auf `PROJEKT_STAND.md` | – | erst am 10.01.2027 messbar |

Einstieg nachher: `CLAUDE.md` 2.772 (automatisch geladen) + `index.md` 2.296 + `ueberblick.md` 1.873.

**Gedächtnis getrennt ausgewiesen.** Am 10.12. wurde auch `MEMORY.md` im Challengr-Ordner aufgeräumt (≈ 6.400 → 1.664 Zeichen,
≈ 3.900 → 1.015 Tokens, der alte Wert ist hochgerechnet). Der Startkontext jeder Sitzung sank von 46.167 auf 42.610 Tokens (Median).
Davon gehen nur −839 auf `CLAUDE.md` (Wiki), etwa −2.900 auf das Gedächtnis, der Rest (≈ +170) auf die geänderte globale Anleitung.
In der Zeile „Einstieg“ ist das Gedächtnis nicht mitgezählt.

**Befunde.**
1. Das Wiki wird benutzt: 21 von 25 Antworten nennen eine Wiki-Seite als Quelle, keine mehr `PROJEKT_STAND.md`, `STOLPERFALLEN.md` oder `CHRONIK.md` (vorher 21 von 25).
2. Pro Frage liest Claude jetzt mehr: Index und ganze Seiten statt grep-Treffer (+12 bis +16 % Kontextzuwachs). Deshalb sinken die Tokens
   pro Frage nicht. Die Ersparnis bleibt beim Einstieg und in langen echten Chats.
3. Echter Fehler bei A4 (neue Figur): „erst App, dann Backend“ statt umgekehrt. Die Regel für Figuren steht nur in `stolperfallen/sticker-skins.md`,
   die gegenteilige für Nachrichtentypen in `testflight.md` und `ios.md`, und im Index steht nur „Reihenfolge App vor Backend“.
   Aufgeteilte Seiten können eine Regel von ihrer Ausnahme trennen. Das Prüf-Skript findet so etwas nicht.
4. Neue Tokens und Kosten pro Aufgabe stiegen (+53 % bzw. +34 %). Das hängt stark vom Cache ab (10 Sitzungen gleichzeitig) und ist
   kein belastbarer Vergleich. Belastbar ist „Tokens gesamt“.
5. Der Index ist mit 2.296 Tokens größer als die geplanten 1.500.

**Nächste Schritte** (Vorschlag, mit dem Lehrer abstimmen):
- A4 beheben: Reihenfolge „erst Backend, dann App“ auf die Figuren-Seiten, Index-Zeile zu `testflight.md` genauer
  („neue Nachrichtentypen: App vor Backend; Figuren und Skins: Backend vor App“).
- Am 10.01.2027 die echten Chats messen (Befehl in `vergleich.md`, Abschnitt 6).
- Gedächtnis klein halten: Es brachte am Startkontext mehr als das Wiki. Denkbar ist eine Warnung im Prüf-Skript, wenn `MEMORY.md` 2 KB überschreitet.
- Widersprüche zwischen Seiten regelmäßig durch Lesen suchen (`doku-pfleger`, Pflegelauf), weil das Skript sie nicht findet.

