# FSD: LLM-Wiki für Challengr

Stand 10.12.2026. Ausführlich: Plan `docs/projekt/LLM-Wiki-Plan.md`, Messung `docs/wiki-test/vergleich.md`.

## Ziel

Claude (KI-Assistent beim Programmieren) soll pro Aufgabe nur das Projektwissen lesen, das es braucht,
statt jedes Mal große Doku-Dateien ganz. Das spart Tokens, und die Antworten sollen dabei nicht schlechter werden.

Vorher musste Claude vor jeder Arbeit `CLAUDE.md` und `PROJEKT_STAND.md` lesen, zusammen rund 20.000 Tokens.
Dazu kamen oft `STOLPERFALLEN.md` (7.500) und die `CHRONIK.md` (35.000).

## Idee: LLM-Wiki nach Andrej Karpathy

RAG sucht bei jeder Frage neu Textstücke zusammen, und nichts davon bleibt. Beim LLM-Wiki pflegt die KI selbst ein Wiki aus
kleinen, verlinkten Markdown-Seiten. Wissen wird einmal aufbereitet und danach nur noch aktuell gehalten.

| Schicht | Rolle | Bei Challengr |
|---|---|---|
| Rohquellen | Wahrheit, wird nie umgeschrieben | Code, `git log`, Tester-Feedback, Chronik |
| Wiki | gehört der KI, eine Seite pro Thema | `docs/wiki/` |
| Schema | Anleitung, wie die KI das Wiki benutzt und pflegt | `CLAUDE.md` |

Drei Abläufe: **Einarbeiten** (nach Feature, Fix oder Deploy die betroffenen Seiten anpassen), **Abfragen** (Index lesen, dann gezielt Seiten)
und **Prüfen** (veraltete Seiten und tote Links finden).

## Aufbau

- 34 Seiten in `docs/wiki/`: `index.md` (eine Zeile pro Seite), `ueberblick.md`, `log.md`, `offene-punkte.md`, `befehle.md`,
  dazu die Ordner `systeme/` (Spielregeln), `komponenten/`, `stolperfallen/` und `entscheidungen/`.
- Jede Seite hat Frontmatter mit `stand` (Datum) und `code:` (zugehörige Code-Dateien).
- Prüf-Skript ohne KI (`node scripts/pruefen.mjs doku`, unter 1 s): Eine Seite ist **veraltet**, wenn Git nach ihrem letzten
  `stand` einen Commit auf ihre `code:`-Dateien findet. Außerdem meldet es tote Links, fehlende Index-Einträge und Seiten ohne eingehenden Link.
- Helfer-Agent `doku-pfleger`: Er arbeitet neue Arbeit ein und zieht im „Pflegelauf“ nur die gemeldeten Seiten nach.

## Messung vorher/nachher

Methode: 20 Testfragen mit bekannter Antwort und 5 typische Aufgaben. Jede läuft in einer frischen Sitzung, mit gleichem Modell und
gleichen Prompts. Die Tokens kommen aus der echten Zählung der API. Ob eine Antwort stimmt, prüft ein zweiter KI-Lauf gegen die erwartete Antwort.

| Messgröße | Ziel | vorher | nachher | |
|---|---|---:|---:|---|
| Kontext beim Einstieg | −60 % | 20.453 Tokens | 6.941 Tokens | **−66 %** ✓ |
| Tokens pro Testfrage | nicht mehr | 119.229 | 127.736 | +7 % ✗ |
| Tokens pro Aufgabe | nicht mehr | 296.951 | 277.934 | −6 % ✓ |
| Antwortqualität | mindestens gleich | 21/25 richtig (68/72 Punkte) | 21/25 richtig (68/72 Punkte) | gleich ✓, aber 1 echter Fehler |
| Aktualität | 0 veraltete Seiten nach Pflegelauf | – | 1 gemeldet → 0 | ✓ |

**Getrennt ausgewiesen:** Am selben Tag wurde auch das Gedächtnis der KI aufgeräumt (≈ −2.900 Tokens pro Sitzung).
Das hat mit dem Wiki nichts zu tun und ist oben nicht mitgezählt. Vom Rückgang des Startkontexts jeder Sitzung (−3.557 Tokens)
gehen nur rund 24 % aufs Wiki.

## Was wir gelernt haben (Grenzen)

1. **Die Ersparnis liegt beim Einstieg, nicht bei der einzelnen Frage.** Jede Sitzung startet ohnehin mit rund 42.000 Tokens
   (Systemanweisung, Werkzeuge). Pro Frage liest Claude jetzt sogar etwas mehr, weil es ganze Wiki-Seiten statt einzelner Suchtreffer liest.
2. **Das Wiki wird benutzt:** 21 von 25 Antworten nennen jetzt eine Wiki-Seite als Quelle, vorher 21 von 25 die alten großen Dateien.
3. **Aufteilen hat einen Preis:** Bei „neue Figur einbauen“ nannte Claude die Reihenfolge beim Veröffentlichen falsch. Die Regel
   (Figuren: erst Backend) und die Gegenregel (neue Nachrichtentypen: erst App) stehen auf verschiedenen Seiten. Das Prüf-Skript
   findet nur veraltete Seiten, keine Widersprüche.
4. **Messunsicherheit:** Jede Frage lief nur einmal, Kosten hängen vom Cache ab, und die Testfragen stammen aus der alten Doku.
   Ob in echten Chats seltener große Dateien gelesen werden, lässt sich erst nach einem Monat sagen.

## Nächste Schritte

- Den Fehler aus Punkt 3 im Wiki beheben und Regeln mit Ausnahmen auf beiden Seiten verlinken.
- Am 10.01.2027 die echten Chats eines Monats auswerten (Ziel: deutlich weniger Lese-Aufrufe auf große Doku-Dateien).
- Etappe 4: Agenten und Skills für iOS und Android (Vorschlag aus der letzten Besprechung).
- Offene Frage an den Lehrer: Soll „Tokens pro Frage“ als Ziel bleiben, obwohl der feste Startkontext sie dominiert,
  oder zählen wir stattdessen den Verbrauch in echten Chats?
