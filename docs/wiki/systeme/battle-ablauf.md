---
titel: Battle-Ablauf – Anfrage, Status, Auswertung
stand: 2026-12-29 20:32
code:
  - Backend/challengrbackend/src/main/java/boundary/GameSocket.java
  - Backend/challengrbackend/src/main/java/boundary/BattleService.java
  - Backend/challengrbackend/src/main/java/boundary/BattleRequestExpiryJob.java
  - Backend/challengrbackend/src/main/java/boundary/MetricResults.java
  - Backend/challengrbackend/src/main/java/boundary/MissedResults.java
  - Backend/challengrbackend/src/main/java/control/BattleMode.java
  - Swift/Challengr/Challengr/WebSocket/GameSocketService.swift
  - Swift/Challengr/Challengr/Logic/Rematch.swift
quellen: [Code (Explore-Abgleich 14.12.)]
---

# Battle-Ablauf

Alles läuft über den WebSocket `/ws/game`. Der Server entscheidet, die App zeigt nur an. Trophäen und Strafen: [Liga und Trophäen](liga-trophaeen.md).

## Modi
`control/BattleMode.java`: `RANKED_REALLIFE` (Liga, zufällige Challenge aus Kategorie „iPhone“), `RANKED_KNOWLEDGE` (Liga, [Quiz-Show](quiz-show.md)),
`FRIENDLY` (Kategorie und Challenge frei wählbar, keine Trophäen), `FRIENDLY_QUIZ` (Quiz-Show ohne Einsatz). Feld `mode` in `create-battle`;
fehlt es, gilt `FRIENDLY`. Gespeichert in `Battle.type`.

## Regeln
- WENN A herausfordert (`create-battle` mit `toId`, `mode`, bei Friendly `challengeId`), DANN legt der Server das Battle mit Status `REQUESTED` an,
  schickt beiden `battle-requested` (mit `expiresInSeconds`, in der Liga auch `rated`/`ratedLeft`, siehe [Tageslimit](liga-trophaeen.md)) und A zusätzlich `battle-created`. Ist B offline, geht ein Push raus.
- WENN B annimmt oder ablehnt bzw. A abbricht (`update-battle-status` mit `ACCEPTED`/`DECLINED`/`CANCELLED`), DANN bekommen beide `battle-updated`.
  Nur B darf annehmen/ablehnen, nur A abbrechen; sonst bekommt nur der Absender den aktuellen Status zurück.
- WENN B annimmt, DANN zieht der Server alle anderen noch offenen Anfragen zurück, die A oder B selbst geschickt haben (`CANCELLED`, `withdrawOtherRequests`,
  live seit 29.12.). Sonst nimmt später jemand an und ein Spieler steckt in zwei Battles. Android zieht beim Battle-Start die eigene offene Anfrage auch selbst zurück.
- WENN eine Anfrage 60 s offen ist, DANN setzt ein Job (alle 10 s) sie auf `EXPIRED` und schickt beiden `battle-updated`. Annehmen danach schlägt fehl.
- WENN ein Spieler sich (neu) verbindet, DANN bekommt er offene Anfragen (eigene und an ihn) erneut als `battle-requested` und laufende Battles als
  `battle-running` mit der aktuellen Frage.
- WENN A und B keine Freunde sind (Übungs-Bot ausgenommen, seit 23.12.), DANN geht die Anfrage nur, wenn B für andere sichtbar ist (gleiche Regel wie auf der
  [Karte](karte.md): für alle sichtbar, in den letzten 5 min aktiv oder App offen), höchstens 400 m weg ist (mit Bs gerundeter Position), B in den letzten 10 min keine Anfrage von A abgelehnt hat und A in der
  letzten Stunde weniger als 20 Anfragen an Fremde geschickt hat. B darf nach einer Ablehnung selbst sofort herausfordern.
- WENN A und B keine Freunde sind, DANN gibt es keine Mutproben (Kategorie „Mutprobe“). Die App bietet sie dort nicht an (`ChallengeModePicker.categories`, ab Build `2612231920`), der Server lehnt sie ab.
- WENN die Anfrage ungültig ist, DANN kommt `battle-rejected` mit `reason` (Text als Banner in der App), siehe Tabelle.
- WENN eine Messwert-Challenge läuft und der erste Wert ankommt, DANN bekommt der Absender `battle-pending`; nach spätestens 45 s wird ausgewertet.
  Fehlender Wert = schlechtester Wert, der Spieler verliert. Der erste Wert zählt, spätere überschreiben ihn nicht.
- WENN ein Messwert gewertet wird (Übung ausgenommen), DANN bleibt er in `battle_metric` gespeichert ([Real-Life](real-life-challenges.md#gespeicherte-messwerte)).
- WENN ein Messwert nicht zur gespielten Challenge passt (oder eine Quiz-Show läuft), DANN wird er ignoriert. Welcher Wert gilt, liest der Server
  am Text ab (`MetricResults.Kind.forChallenge`, gleich wie `BattleScreen.swift` in der App).
- Abgestimmt wird nicht mehr (seit 23.12.): `battle-vote` und der Status `READY_FOR_VOTING` werden ignoriert.
- WENN die App bei einem laufenden Battle einen anderen Status als `DONE_SURRENDER` oder `CHECKIN_DONE` schickt, DANN wird er ignoriert.
  Endzustände setzt nur der Server.
- WENN einer aufgibt (`DONE_SURRENDER`), DANN gewinnt der andere. `CHECKIN_DONE` gilt nur beim Check-In-Spot: wer zuerst eincheckt, gewinnt.
- WENN im `FRIENDLY` beide „Geschafft“ (`friendly-finished`) schicken, DANN ist es unentschieden; der Gegner sieht jeweils `opponent-finished`.
- WENN ein angenommenes Battle 10 min keinen Fortschritt hat, DANN setzt ein Job (alle 60 s) es auf `ABANDONED`, verwirft den Zwischenstand,
  keine Punkte; beide bekommen `battle-updated`.
- Ein Battle wird **genau einmal** ausgewertet: `markDone` sperrt die Zeile (`PESSIMISTIC_WRITE`) und gibt nur beim ersten Aufruf `true` zurück.
  `battle-result` (`outcome` `WIN`, `DRAW` oder `CONFLICT`) geht nur an die zwei Spieler.

## Verbindung weg oder zweites Handy
- WENN jemand in einem schon beendeten Battle aufgibt, DANN schickt der Server ihm den aktuellen Status (`battle-updated`), damit die App den Battle-Bildschirm schließt.
- WENN „Annehmen“ zu spät kommt (abgelaufen, zurückgezogen), DANN geht es mit Hinweis zurück zur Karte. Fehlt das Ergebnis nach 60 s, bietet das iPhone „Zur Karte“ an.
- WENN das Battle beginnt, DANN schließt das iPhone offene Fenster (Profil, Shop …); der Bildschirm bleibt im Battle an.
- WENN eine neue App (`?ack=1` an der WebSocket-URL) ein `battle-result` bekommt, DANN bestätigt sie es mit `result-received` und `battleId`. Ohne Bestätigung
  liefert der Server es bei jedem Verbinden nach, vor den offenen Anfragen, höchstens 30 min, nur im Speicher (`MissedResults`).
- WENN eine alte App (ohne `ack`) beim Ergebnis nicht verbunden war oder das Senden fehlschlug, DANN bekommt sie es beim nächsten Verbinden genau einmal nach.
  War es nur vielleicht verloren, kommt nichts nach, weil alte Apps ein doppeltes Ergebnis noch einmal zeigen würden, auch mitten im nächsten Battle.
- Die Trophäen sind unabhängig davon gebucht.
- WENN dasselbe Ergebnis zweimal ankommt, DANN zeigt die App es einmal.
- WENN sich derselbe Spieler auf einem zweiten Gerät verbindet, DANN schließt der Server die alte Verbindung mit Code **4001** (live seit 29.12.).
  Die ersetzte App verbindet sich nicht neu (sonst würfen sich beide abwechselnd raus), sondern zeigt einen Hinweis und verbindet erst, wenn sie wieder
  geöffnet wird. iPhone ab dem nächsten Build.

## Revanche (seit 27.12., Android seit 29.12.)
Eine ganz normale Anfrage (`create-battle`), der Server kennt keine Revanche. Alle Regeln oben gelten, auch Tageslimit und Regeln für Fremde.
- WENN man im Ergebnis auf „Revanche“ tippt, DANN geht dieselbe Spielart an denselben Gegner, im Friendly mit derselben Challenge. In der Liga wählt der Server neu.
- WENN der Gegner noch im Ergebnis steht, DANN fragt ihn die Leiste dort („… will eine Revanche!“, Annehmen/Ablehnen). Sonst kommt das normale Fenster auf der Karte.
- WENN man mit „Weiter“ geht, DANN läuft die eigene Anfrage auf der Karte weiter (Leiste „Warte auf …“).
- WENN beide gleichzeitig tippen, DANN lehnt der Server die zweite Anfrage ab; deren App nimmt die erste sofort an, wenn Spielart und Challenge gleich sind (`RematchTarget.matches`).
- WENN abgelehnt wurde, DANN gibt es in diesem Ergebnis keinen zweiten Versuch. Bei abgelaufen, zurückgezogen, nicht möglich oder keiner Antwort nach 8 s schon.
- WENN Gegner oder Challenge unbekannt sind, DANN steht dort nur „Weiter“. Gegen den Dummy heißt der Knopf „Nochmal“.
- WENN ein anderer Spieler anfragt, während das Ergebnis offen ist, DANN erscheint seine Anfrage erst nach „Weiter“.

## Zahlen
| Was | Wert |
|---|---|
| Anfrage läuft ab | 60 s (`REQUEST_TIMEOUT`), Prüfung alle 10 s |
| Fremde herausfordern | bis 400 m, 20 Anfragen/h, 10 min Pause nach Ablehnung (`STRANGER_…` in `BattleService`) |
| Warten auf zweiten Messwert | 45 s (`DEFAULT_RESULT_WAIT`) |
| Battle ohne Fortschritt → `ABANDONED` | 10 min (`ACTIVE_BATTLE_TIMEOUT`), Prüfung alle 60 s |
| Quiz-Show | 4 Runden à 15 s (+2 s Puffer), Chaos „Mega-Quiz“ 6 |
| Konfliktstrafe | ab 3. Konflikt in Folge (n−2)·10 Coins (`points`), beide Spieler |

## Status-Werte
`REQUESTED` → `ACCEPTED` / `DECLINED` / `CANCELLED` / `EXPIRED`. Laufend: `CHECKIN_DONE`, `DONE_SURRENDER`.
Endzustände (`FINAL_STATUSES`): `DONE`, `EXPIRED`, `CANCELLED`, `DECLINED`, `ABANDONED`.

## Ablehnungsgründe (`battle-rejected.reason`)
| Fall | `reason` |
|---|---|
| sich selbst herausfordern | „Du kannst dich nicht selbst herausfordern“ |
| falsche Absender-ID (fremder Name) | „Ungültiger Absender“ |
| schon offene Anfrage zwischen beiden (egal welche Richtung) | „Mit diesem Spieler läuft schon eine offene Challenge“ |
| Gegner bzw. man selbst im Battle | „Spieler ist gerade in einem Battle“ / „Du bist gerade in einem Battle“ |
| Blockierung; Fremder zu weit weg, unsichtbar, inaktiv, Pause nach Ablehnung oder Stundenlimit | „Dieser Spieler ist nicht erreichbar“ |
| Friendly ohne Challenge / Challenge gesperrt oder Mutprobe mit Fremden | „Bitte eine Challenge wählen“ / „Diese Challenge ist gerade nicht verfügbar“ |
| Liga ohne Challenges | „Für diese Liga gibt es noch keine Challenges“ |

Unbekannter Spieler oder unbekannte Challenge → allgemeine `error`-Nachricht statt `battle-rejected`.

## Sonderfälle
- Fremde bekommen immer denselben Grund, damit niemand erfährt, woran es liegt, und alte Builds den Text übersetzen. Unsichtbare und Inaktive sind
  gesperrt, weil sich sonst über „geht / geht nicht“ ihr Standort eingrenzen ließe. Tests: `StrangerRulesTest`.
- Messwert-Gleichstand = Unentschieden, nur bei Liegestützen Konflikt. Gegen den Übungs-Bot nie Konflikt.
- Quiz-Anfragen verraten die Frage nicht (`challengeText` = „Quiz-Show: N Fragen“).
- Unbekannter Nachrichtentyp → `error` „Unknown type“, der Server stürzt nicht ab.

## Wo im Code
- Backend: `boundary/GameSocket.java` (Weiche ab Z. 243, `create-battle` ab 357, Status ab 584, Reconnect `deliverPendingRequests` ab 557,
  Auswertung `computeAndBroadcastResult` ab 703, Nachliefern `sendResult` ab 837, Messwerte ab 1645), `boundary/MissedResults.java`, `boundary/BattleService.java` (Ablehnungen ab Z. 109, Regeln für Fremde `checkStrangerRules`, Konflikt `applyConflict` 82,
  Timeouts `abandonStaleBattles`/`expireStaleRequests`, Übergänge ab 297, `withdrawOtherRequests` 325, `markDone` 415), `boundary/BattleRequestExpiryJob.java`, `boundary/MetricResults.java` (schlechteste Werte)
- App: `WebSocket/GameSocketService.swift`, `Views/MapView.swift` (Anfrage-Overlays), `Views/ChallengeDialogView.swift`, `Views/ResultPendingCard.swift`,
  `Views/BattleVotingView.swift`, `Views/BattleResultView.swift`, `Logic/Rematch.swift`, `Views/RematchBar.swift`

## Hängt zusammen mit
[Real-Life-Challenges](real-life-challenges.md), [Quiz-Show](quiz-show.md), [Liga und Trophäen](liga-trophaeen.md), [Karte](karte.md), [Sicherheit](../komponenten/sicherheit.md)
