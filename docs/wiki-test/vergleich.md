# Vorher/nachher: LLM-Wiki (Etappe 0 gegen Etappe 3)

Beide Messungen vom 10.12.2026, gleiches Modell (`claude-sonnet-5-5`), gleiche Prompts, gleiches Skript `messen.py`.
Vorher: 13:20, vor dem Umbau. Nachher: ab 14:40, mit `docs/wiki/` (34 Seiten).
Rohdaten: `ergebnisse/2026-12-10-vorher/` und `ergebnisse/2026-12-10-nachher/` (dort auch `zusatz.json` für Gedächtnis, Aktualität und die committete `CLAUDE.md`).

## Übersicht

| Messgröße | Ziel | vorher | nachher | Ergebnis |
|---|---|---:|---:|---|
| Kontext beim Einstieg (Pflichtdateien) | −60 %, höchstens 8.181 | 20.453 | 6.941 | **−66 %, erreicht** |
| Startkontext jeder Sitzung (Median) | – | 46.167 | 42.610 | −3.557, davon nur −839 durchs Wiki |
| Tokens pro Testfrage (gesamt) | nicht mehr als vorher | 119.229 | 127.736 | **+7 %, knapp verfehlt** |
| Tokens pro Aufgabe (gesamt) | nicht mehr als vorher | 296.951 | 277.934 | −6 %, erreicht |
| Kosten pro Aufgabe | – | 0,203 $ | 0,273 $ | +34 %, schlechter (Cache, siehe unten) |
| Antwortqualität Fragen | mindestens gleich | 16 richtig, 4 teilweise | 17 richtig, 3 teilweise | gleich gut (45 → 46 von 49 Punkten) |
| Antwortqualität Aufgaben | mindestens gleich | 5 richtig | 4 richtig, 1 teilweise | 1 echter Fehler (A4), 23 → 22 von 23 Punkten |
| Aktualität | 0 veraltete Seiten nach Pflegelauf | – | 1 gemeldet → 0 | **erreicht** |
| Lese-Aufrufe große Doku in echten Chats | deutlich weniger | 183 auf `PROJEKT_STAND.md` in 30 Tagen | noch nicht messbar | am 10.01.2027 wiederholen |

## 1. Kontext beim Einstieg

| Datei | vorher | nachher |
|---|---:|---:|
| `CLAUDE.md` (automatisch geladen) | 3.611 | 2.772 |
| `docs/PROJEKT_STAND.md` | 16.842 | – (nur noch Verweis) |
| `docs/wiki/index.md` | – | 2.296 |
| `docs/wiki/ueberblick.md` | – | 1.873 |
| **Summe** | **20.453** | **6.941** (−66 %) |

- Gemessen wurde die Arbeitskopie von `CLAUDE.md` mit offener Tabellen-Ausrichtung (5.985 Byte). Die committete Fassung (4.922 Byte)
  hat 2.654 Tokens, die Summe wäre dann 6.823 (−67 %).
- `ueberblick.md`: Der erste Lauf ergab 1.873, 4.790 und 4.813. Die zwei hohen Werte enthalten rund 2.900 Tokens, die mitten in der
  Sitzung dazukamen (siehe Störfaktoren). Eine Wiederholung ergab dreimal 1.873.
- Der Index ist mit 2.296 Tokens größer als das Ziel von 1.500 aus dem Plan.

## 2. Startkontext und das aufgeräumte Gedächtnis

Jede Sitzung startet mit Systemanweisung, Werkzeugen, globaler Anleitung, `CLAUDE.md` und dem Gedächtnis (`MEMORY.md`),
noch bevor Claude etwas liest. Dieser Startkontext sank von 46.167 auf 42.610 Tokens (Median, −3.557).

| Anteil | vorher | nachher | Unterschied | Ursache |
|---|---:|---:|---:|---|
| `CLAUDE.md` | 3.611 | 2.772 | −839 | **Wiki** (Schema statt Sammelstelle) |
| Gedächtnis `MEMORY.md` | ≈ 3.900 (geschätzt) | 1.015 | ≈ −2.900 | **nicht Wiki:** Aufräumen am 10.12. |
| Rest (globale Anleitung, CLI) | | | ≈ +170 | nicht Wiki |
| **Summe** | | | **−3.557** | |

- Die alte `MEMORY.md` (≈ 6.400 Zeichen) gibt es nicht mehr. Ihre Tokens sind mit dem Verhältnis der heutigen Fassung hochgerechnet
  (1.015 Tokens auf 1.664 Zeichen). Ohne diese Schätzung bleibt die Restgröße: −3.557 − (−839) = −2.718 für Gedächtnis und Sonstiges.
- Kontrolle: Mit abgeschaltetem Gedächtnis (`CLAUDE_CODE_DISABLE_AUTO_MEMORY=1`) startet eine Sitzung im Repo heute mit 40.838 statt
  42.500 Tokens. Das Gedächtnis samt Anleitung dazu kostet also heute rund 1.660 Tokens pro Sitzung.
- **Vom Rückgang des Startkontexts gehen nur etwa 24 % aufs Wiki, rund 76 % auf das aufgeräumte Gedächtnis.**
  Bei den Pflichtdateien (Abschnitt 1) ist das Gedächtnis nicht mitgezählt.

## 3. Tokens pro Frage und Aufgabe

| | Fragen vorher | Fragen nachher | Aufgaben vorher | Aufgaben nachher |
|---|---:|---:|---:|---:|
| Tokens gesamt (Schnitt) | 119.229 | 127.736 (+7 %) | 296.951 | 277.934 (−6 %) |
| davon neu (nicht aus dem Cache) | 24.929 | 24.381 (−2 %) | 34.887 | 53.396 (+53 %) |
| Modell-Aufrufe | 2,5 | 2,9 | 5,4 | 5,4 |
| Kontextzuwachs in der Sitzung (gelesener Inhalt) | 2.974 | 3.326 (+12 %) | 12.928 | 15.028 (+16 %) |
| Kosten (Listenpreis) | 0,111 $ | 0,110 $ | 0,203 $ | 0,273 $ (+34 %) |
| Antworten mit Quelle im Wiki | – | 16 von 20 | – | 5 von 5 |
| Antworten mit Quelle in alter Doku | 16 von 20 | 0 von 20 | 5 von 5 | 0 von 5 |

Befunde:
1. **Das Wiki wird benutzt.** Vorher nannten 21 von 25 Antworten `PROJEKT_STAND.md`, `STOLPERFALLEN.md`, `CHRONIK.md` oder `docs/regeln/`
   als Quelle, nachher 21 von 25 eine Wiki-Seite und keine mehr die alte Doku. Die übrigen 4 Fragen (F10–F12, F14, Code-Orte und Deploy) nennen direkt Code oder Skripte.
2. **Pro Frage wird mehr gelesen, nicht weniger.** Claude liest jetzt Index und ganze Wiki-Seiten, vorher meist nur grep-Treffer.
   Der Kontextzuwachs stieg um 12 bis 16 %, bei den Fragen gab es im Schnitt 0,4 Aufrufe mehr. Der kleinere Startkontext gleicht das bei
   den Fragen nicht aus (+7 %), bei den Aufgaben schon (−6 %).
3. **„Neu“ und Kosten sind wenig aussagekräftig.** Sie hängen davon ab, ob der Anfang einer Sitzung schon im Cache liegt. Nachher liefen
   Fragen und Aufgaben gleichzeitig (10 Sitzungen parallel), wie es vorher war, ist nicht festgehalten. Der Anstieg bei den Aufgaben
   (+53 % neu, +34 % Kosten) kommt zu einem Teil daher. Belastbar ist „Tokens gesamt“, weil es nicht vom Cache abhängt.
4. Wie in Befund 1 der Ausgangsmessung: Bei einer einzelnen Frage macht der Startkontext (≈ 42.600) den Großteil aus.
   Das Wiki kann die Tokens pro Frage deshalb kaum senken.

## 4. Antwortqualität

| | vorher | nachher |
|---|---|---|
| Fragen | 16 richtig, 4 teilweise, 0 falsch (45/49 Punkte) | 17 richtig, 3 teilweise, 0 falsch (46/49) |
| Aufgaben | 5 richtig (23/23) | 4 richtig, 1 teilweise (22/23) |
| Zusammen | 21 richtig, 68/72 Punkte | 21 richtig, 68/72 Punkte |

Was sich geändert hat:
- **Besser:** F05 (Sieg-Sticker) und F09 (englische Quiz-Fragen) jetzt vollständig.
- **Schlechter, ohne echten Fehler:** F02 (Kopfgeld) lässt aus, dass der Bonus auch als Coins gutgeschrieben wird. Das ist die Grenze von höchstens 5 Sätzen, wie bei den 4 „teilweise“ vorher.
- **Schlechter, echter Fehler:** A4 (neue Figur einbauen) nennt die Reihenfolge beim Veröffentlichen falsch: „erst App, dann Backend“
  statt „erst Backend, dann App“. Ursache im Wiki: Die Regel für Figuren und Skins steht nur in `stolperfallen/sticker-skins.md`.
  `stolperfallen/testflight.md` und `komponenten/ios.md` sagen „erst App, dann Backend“, aber für neue Challenges und Nachrichtentypen.
  Im Index steht bei testflight nur „Reihenfolge App vor Backend“, und auf den Figuren-Seiten steht keine Reihenfolge.
  Vorher stand alles in einer Datei (`STOLPERFALLEN.md`), da fiel der Unterschied auf.
  **Das ist die bekannte Schwäche aufgeteilter Seiten: Eine Regel mit Ausnahme wird auf zwei Seiten verteilt.**
  **Behoben (10.12., Commit `6882a9d`):** Regel auf beide Figuren-Seiten, `sticker-skins.md` und `testflight.md` gegenseitig verlinkt,
  Index-Zeile genauer. Nachmessung nur A4, Lauf `2026-12-10-nachher-fix`: **richtig, 5/5 Punkte** (vorher 4/5), 5 statt 6 Aufrufe,
  270.232 statt 319.793 Tokens gesamt, 0,22 $.
- Unverändert teilweise: F01 (Grenze „nie unter 0“ fehlt) und F14 (Prüfung nach dem Deploy fehlt).

Keine Frage war veraltet: Seit der Ausgangsmessung hat sich keine abgefragte Regel im Code geändert.

## 5. Aktualität

Test in einem temporären Worktree (danach gelöscht, das echte Wiki blieb unverändert):
1. Feature-Commit zum Schein: Kopfgeld-Bonus 30 → 40 in `BountyService.java` und `Bounty.swift`.
2. `node scripts/pruefen.mjs doku` meldet genau 1 veraltete Seite: `systeme/kopfgeld.md`. Andere Seiten nennen den Wert nicht (mit grep geprüft,
   die +30 in `liga-trophaeen.md` sind der normale Ligagewinn).
3. Pflegelauf mit `doku-pfleger`: 17 s, 4 Werkzeug-Aufrufe, rund 22.000 Tokens. Er hat 5 Textstellen, `stand` (mit Uhrzeit) und `log.md` angepasst.
   Alle Änderungen sind richtig, auch das Popup „+40, WENN DU GEWINNST“, denn `MapView.swift` liest `Bounty.bonus`.
4. Prüf-Skript danach: **0 veraltete Seiten.**

Grenzen: Gemeldet wird nur, wo der Pfad in `code:` steht. Seiten ohne `code:` (`ueberblick.md`, `offene-punkte.md`) und Widersprüche
zwischen Seiten (siehe A4) findet das Skript nicht.

## 6. Echte Chats

Seit dem Start des Wikis (10.12., 13:42) gab es erst 5 Chats, und das waren Umbau- und Mess-Chats. Sie lesen die alten Dateien absichtlich, um sie umzuziehen.
Die Zahl (`ergebnisse/2026-12-10-nachher/sitzungen.json`) sagt deshalb nichts aus. Wiederholen am 10.01.2027:
```
python3 docs/wiki-test/messen.py sitzungen --seit 2026-12-10T13:42 --bis 2027-01-10 --lauf 2027-01-10-chats
```

## Störfaktoren

- **Gedächtnis aufgeräumt** (≈ −2.900 Tokens pro Sitzung), siehe Abschnitt 2. Nicht dem Wiki zugerechnet.
- **Globale Anleitung** `~/.claude/CLAUDE.md` wurde um 14:23 geändert, also zwischen den Messungen. Sie steckt im „Rest“ (≈ +170).
- **Offene Änderung an `CLAUDE.md`** (Tabelle mit Leerzeichen ausgerichtet): +118 Tokens gegenüber der committeten Fassung.
- **Sprung von rund 2.850 Tokens:** Der Startkontext liegt in beiden Messungen mal bei ≈ 46.200 bzw. 42.600, mal bei ≈ 43.300 bzw. 39.800.
  Vermutlich hängt es davon ab, ob die MCP-Werkzeuge schon verbunden sind. Deshalb steht hier der Median. Beide Stufen sanken um denselben Betrag (−3.550).
- **Zufall:** Jede Frage lief nur einmal. Einzelne Wechsel zwischen „richtig“ und „teilweise“ (F02, F05, F09) können Zufall sein.
- **Fragen aus der alten Doku:** Die Testfragen entstanden in Etappe 0 aus genau den Dateien, aus denen das Wiki gebaut wurde.
  Wissen, das nirgends dokumentiert war, prüft der Test nicht.

Kosten der Nachmessung: rund 4 $ zum Listenpreis (Fragen 2,19 $, Aufgaben 1,36 $, Rest kleine Läufe und Pflegelauf), über das Abo.
