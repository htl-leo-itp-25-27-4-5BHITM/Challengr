---
titel: Liga und Trophäen
stand: 2026-12-29 20:22
code:
  - Backend/challengrbackend/src/main/java/control/TrophyMath.java
  - Backend/challengrbackend/src/main/java/boundary/BattleService.java
  - Backend/challengrbackend/src/main/java/entity/Player.java
  - Swift/Challengr/Challengr/Logic/TrophyRoadMath.swift
  - Swift/Challengr/Challengr/Logic/RatedLimit.swift
quellen: [git log -- docs/regeln/liga-trophaeen.md]
---

# Liga und Trophäen

Es gibt **eine** Liga: Quiz-Show und Real-Life-Challenge zählen auf denselben Trophäen-Stand (`Player.trophies`). Friendly und Übung zählen nirgends.

## Regeln
- WENN ein Liga-Battle (`RANKED_KNOWLEDGE` oder `RANKED_REALLIFE`) einen Sieger hat, DANN bekommt der Sieger `winnerDelta`, der Verlierer `loserDelta` (aus `TrophyMath.delta`).
- `shift = round((Trophäen Verlierer − Trophäen Sieger) / 25)`; Sieg = `30 + shift` (10…50), Verlust = `20 + shift` (5…40). Außenseiter-Sieg bringt mehr, Favoriten-Sieg weniger.
- Der Verlierer verliert höchstens so viel, wie er hat: Trophäen sinken nie unter 0 (Abzug = `min(Verlust, Trophäen)`; `setTrophies` klemmt zusätzlich bei 0).
- WENN dasselbe Paar an einem Tag (Wien) schon 3 gewertete Liga-Battles hatte, DANN zählt jedes weitere nicht: Deltas 0 für beide, keine Coins,
  keine Figuren-Stufe, kein Sticker, kein Kopfgeld. Sieger und Bilanz (Erzfeind, Tagesaufgaben) bleiben. Herausforderer, Sieger und Liga (Quiz oder Real-Life) sind egal.
- WENN ein Battle unentschieden, Konflikt oder Friendly ist, DANN verbraucht es keins der drei. Es zählt der Tag der **Anfrage**, damit über Mitternacht gilt, was vorher angezeigt wurde.
- WENN Unentschieden (Gleichstand in der Quiz-Show, beide falsch, gleicher Messwert), DANN ändert sich nichts.
- WENN Aufgeben, DANN gewinnt der andere ganz normal (Trophäen wie bei jedem Sieg).
- WENN der Konflikt-Fall eintritt (nur Liegestütze mit gleichem Wert, oder zwei verschiedene Sieger-Stimmen), DANN gibt es keine Trophäen; ab dem 3. Konflikt in Folge Abzug von (n−2)·10 **Coins**, nie unter 0. Ein normales Ergebnis setzt den Zähler zurück.
- Der Sieger bekommt seinen Gewinn (inkl. Kopfgeld-Bonus) zusätzlich als Coins (`Player.points`). Der Verlierer verliert keine Coins.
- Rang = Eintrag der Tabelle `rank` mit `min ≤ Trophäen`; der höchste Rang ist nach oben offen.
- `highestTrophies` = höchster je erreichter Stand, steigt bei jeder Trophäen-Änderung, sinkt nie (nur per Admin-Korrektur).
- WENN `highestTrophies` die Grenze erreicht, DANN ist die Rang-Figur frei und bleibt es auch nach dem Abrutschen.
- Liga-Sieg: Figuren-Stufe +1 Sieg, 25 % Sticker-Chance (Details in den Dateien der Figuren-/Sticker-Systeme).

## Zahlen
| Was | Wert |
|---|---|
| Start | 200 Trophäen, 200 Coins |
| Gleich starke Spieler | +30 / −20 |
| Schritt | 25 Trophäen Abstand = ±1 |
| Sieg (min/max) | 10 / 50 |
| Verlust (min/max) | 5 / 40 |
| Gewertete Liga-Battles pro Paar und Tag | 3 (`BattleService.RATED_PER_PAIR_AND_DAY`) |
| Ränge (min–max) | Quitter 0–99, Punchbag 100–199, Scrapper 200–349, Contender 350–599, Tryhard 600–949, Brawler 950–1399, Dueler 1400–1999, Challengr ab 2000 (max 2800 zählt nur als Anzeige-Länge) |
| Rang-Figuren | Käpt'n Rex 350, Hayato 600, Kai 950, Kage 1400, Blitzritter (Skin Sir Brecht) 2000 |

## Sonderfälle
- Friendly, Friendly-Quiz und Übung gegen den Trainings-Dummy: Deltas 0, keine Coins, kein Kopfgeld, keine Stufe.
- Chaos-Stunde „Doppelte Trophäen“: nur `winnerDelta` ×2 (vor dem Kopfgeld-Bonus), wirkt auch auf die Coins. Verlierer-Abzug bleibt gleich (⚠️ der Kommentar im Code sagt „verliert nicht mehr“, der Code tut es nicht).
- Der Verlust wird gegen den Stand **vor** dem Battle gedeckelt; Rundung `Math.round` auf Float (−0,5 rundet nach oben).
- Rang-Figur gilt als frei, wenn sie schon gewählt ist (auch nach Regeländerung).
- ⚠️ Abweichung: Die Rangliste sortiert nach Trophäen, dann höchster Stand, dann Name (klein geschrieben); Gleiche Trophäen = gleicher Platz. Die Rangliste zeigt auch Spieler mit 0 und Inaktive, das Kopfgeld nicht (siehe `kopfgeld.md`).
- Die App rechnet keine Trophäen selbst: sie zeigt `winnerPointsDelta`/`loserPointsDelta` aus `battle-result` und holt den Stand vom Server. Der Trophäenverlauf rechnet rückwärts vom aktuellen Stand (Friendly ausgenommen, Minimum 0).
- Liga Real-Life mit Android: WENN einer der beiden zuletzt mit `X-App-Platform: android` gefragt hat, DANN werden Schrei-Challenge, Liegestütz-Zähler und Foto-Beweis nicht ausgelost (Mikrofone messen verschieden laut, Liegestütze und Kamera fehlen auf Android). Ohne Header (alte iOS-Builds) gilt der Spieler als iOS. Bei der Chaos-Stunde „Nur Schreien“ fällt die Auslosung dann auf die übrigen Challenges zurück. Plattform und Version merkt sich `control/AppClients.java` nur im Speicher.
- WENN ein Handy laut `X-App-Features` etwas nicht messen kann (z. B. Kompass ohne Sensor), DANN wird diese Challenge in der Liga auch nicht ausgelost (live seit 29.12.).
- Tageslimit ohne eigene Spalte: gewertet = `DONE`, Liga-Modus und `winnerPointsDelta > 0` (ein Liga-Sieg bringt mindestens 10).
- Felder vom Server: `GET /api/league/rated-left/{gegnerId}` → `{"left": 0–3, "limit": 3}` (Übungs-Bot 204).
  `battle-requested`, `battle-running` und `battle-result` tragen in der Liga `rated` und `ratedLeft` (noch frei, dieses Battle mitgezählt; 0 = zählt nicht).
  Alte Builds zeigen nur dem Verlierer den Text „Ohne Wertung: …“, bei englischer App auf Deutsch.
- Anzeige in der App (ab Build `2612231920`): unter der Spielart-Auswahl „Heute noch 2 von 3 gewerteten Liga-Battles“, beim letzten
  „Letztes gewertetes Liga-Battle heute“, danach „Ohne Wertung: Tageslimit erreicht“ und kein Pokal auf den Kacheln. In der Anfrage steht der Hinweis nur beim letzten und danach.
  Ergebnis bei `rated: false`: „OHNE WERTUNG“ mit Erklärung, statt des Server-Texts der Siegesspruch. Ohne Antwort vom Server bleibt die Zeile leer.
- Im Ergebnis (ab 29.12.) spricht der Hinweis von der Revanche („Revanche ohne Wertung: Tageslimit erreicht“), damit das gespielte Battle nicht ungewertet wirkt.
- Trophy Road: Tipp auf eine Figur zeigt ihren Steckbrief.
- Kampf-Verlauf: nur ein Liga-Sieg mit 0 zeigt „Ohne Wertung“. Eine Niederlage mit 0 zeigt weiter 0, weil man mit 0 Trophäen auch gewertet nichts verliert.
- Trophy Road: jeder Rang ist ein gleich langes Wegstück; im höchsten Rang höchstens 90 % Fortschritt. Roter Punkt bei neuem Rang seit dem letzten Öffnen.

## Wo im Code
- Backend: `control/TrophyMath.java` (Formel), `boundary/BattleService.java` `finalizeResult`, `ratedLeft`, `boundary/RatedLeftResource.java`, `entity/Player.java` (`setTrophies`, `getHighestTrophies`, `trophiesFor`), `boundary/GameSocket.java` `computeAndBroadcastResult`, Tests `RatedLimitTest`, `control/BattleMode.java`, `control/RankRepository.java` `rankForPoints`
- Daten: `resources/reference-data.sql` (Tabelle `rank`), `control/CharacterCatalog.java` (`Requirement.TROPHIES`)
- App: `Logic/RatedLimit.swift`, `Services/RatedLimitService.swift` (Tests `RatedLimitTests`), `Logic/TrophyRoadMath.swift`, `Views/TrophyRoadView.swift`, `Logic/TrophyHistory.swift`, `Logic/BattleMode.swift`, `Views/BattleResultView.swift`

## Hängt zusammen mit
[Battle-Ablauf](battle-ablauf.md), [Real-Life-Challenges](real-life-challenges.md), [Quiz-Show](quiz-show.md), [Kopfgeld](kopfgeld.md), [Chaos-Stunde](chaos-stunde.md), [Figuren-Stufen](figuren-stufen.md), [Sticker](sticker.md), [Tagesaufgaben](aufgaben-events.md), [Warum nur Trophäen](../entscheidungen/punkte-vs-trophaeen.md)
