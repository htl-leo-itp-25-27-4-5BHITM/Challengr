---
titel: Erzfeind
stand: 2026-12-24 02:09
code:
  - Backend/challengrbackend/src/main/java/boundary/NemesisResource.java
  - Swift/Challengr/Challengr/Services/NemesisService.swift
quellen: [git log -- docs/regeln/erzfeind.md]
---

# Erzfeind

Der Erzfeind ist der Gegner, gegen den man bisher am häufigsten gespielt hat – mit Bilanz. Er wird nur angezeigt, nichts ändert sich im Spiel.

## Regeln
- WENN man gegen einen Spieler mindestens 3 beendete Battles (`DONE`) hat, DANN kann er Erzfeind sein.
- Erzfeind = der Gegner mit den meisten Battles; bei gleicher Zahl der, mit dem das jüngste Battle (höchste Battle-ID) war.
- Bilanz: `Siege : Niederlagen` aus Sicht des Spielers. Unentschieden zählen als Battle, aber weder als Sieg noch als Niederlage.
- WENN es keinen Gegner mit 3 Battles gibt, DANN antwortet der Server mit 204 und die App zeigt nichts.
- Bilanz-Text: gleich → „4 : 4 – Gleichstand“, mehr Siege → „7 : 6 für dich“, sonst „2 : 5 für <Name>“.
- Anzeige in der App:
  - Flammen-Abzeichen am Kartenpin des Erzfeinds.
  - Zeile „ERZFEIND · <Bilanz>“ in seinem Spieler-Popup.
  - WENN der Erzfeind neu in den Radius kommt (nicht beim allerersten Laden), DANN Meldung „Dein Erzfeind <Name> ist in der Nähe! Bilanz …“ für 5 s; Tipp öffnet sein Popup. Sie ersetzt die normale „in der Nähe“-Meldung.
  - Die Meldung kommt nur, wenn kein Vollbild und kein Spieler-Popup offen ist.
- Die App lädt den Erzfeind beim Öffnen der Karte und nach jedem Battle-Ergebnis neu.

## Zahlen
| Was | Wert |
|---|---|
| Mindestzahl Battles | 3 |
| Meldung sichtbar | 5 s |
| Endpunkt | `GET /api/nemesis` (nur angemeldet; 200 oder 204) |

## Sonderfälle
- Es zählen **alle** beendeten Battles, auch Friendly und Friendly-Quiz, nicht nur die Liga.
- Der Trainings-Dummy (Übung), gelöschte Konten und blockierte Spieler (in beide Richtungen) zählen nicht.
- Abgebrochene oder abgelaufene Battles (nicht `DONE`) zählen nicht; Konflikt-Battles schon, wenn `DONE` ohne Sieger.
- Der Erzfeind kann wechseln, sobald ein anderer Gegner mehr Battles hat.
- Er hängt an keiner Liga-Regel: kein Bonus, keine Trophäen.

## Wo im Code
- Backend: `boundary/NemesisResource.java` (`MIN_BATTLES`, `find`), `control/PlayerRepository.java` `findDoneBattlesForPlayer`
- App: `Services/NemesisService.swift` (`Nemesis.recordText`, `NemesisBadge`), `Views/MapView.swift` (`refreshNemesis`, `announceArrivals`, Popup-Zeile), `Views/MapLiveEffects.swift` (`newArrivals`)
- Test: `src/test/java/boundary/NemesisTest.java`

## Hängt zusammen mit
[Liga/Trophäen](liga-trophaeen.md) (Battles), Karte „in der Nähe“, Freunde/Blockieren
