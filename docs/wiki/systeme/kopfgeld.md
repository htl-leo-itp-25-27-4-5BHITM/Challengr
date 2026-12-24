---
titel: Kopfgeld
stand: 2026-12-24 02:09
code:
  - Backend/challengrbackend/src/main/java/control/BountyService.java
  - Backend/challengrbackend/src/main/java/boundary/BattleService.java
  - Swift/Challengr/Challengr/Logic/Bounty.swift
quellen: [git log -- docs/regeln/kopfgeld.md]
---

# Kopfgeld

Immer höchstens ein Spieler trägt das Kopfgeld. Wer ihn in der Liga besiegt, bekommt Bonus-Trophäen und trägt es dann selbst.

> **Pausiert seit 23.12.2026** (Entscheidung Basti): `BountyService.enabled = false`. Niemand trägt es (der Server nimmt es dem letzten Träger beim nächsten Check ab),
> kein Bonus, kein Push; der Skin „Kopfgeldjäger“ ist so lange nicht neu erreichbar. Die Regeln unten gelten wieder, sobald der Schalter an ist (neuer Deploy).

## Regeln
- WENN niemand das Kopfgeld trägt, DANN bekommt es der Spieler mit den meisten Trophäen (Platz 1), aber nur unter Spielern, die es tragen dürfen (siehe Sonderfälle).
- WENN jemand den Träger in einem **Liga**-Battle besiegt (Quiz-Show oder Real-Life, auch durch Aufgeben des Trägers),
  DANN bekommt er +30 Trophäen extra, trägt ab jetzt das Kopfgeld und sein Zähler „kassierte Kopfgelder“ steigt um 1.
- WENN der Träger 24 h nicht in der App war, DANN geht es beim nächsten Server-Check an den aktuellen Platz 1.
- WENN der Träger gesperrt ist, DANN verliert er das Kopfgeld beim nächsten Check; es geht an Platz 1.
- WENN mehrere Spieler das Kopfgeld tragen (Datenfehler), DANN behält es der erste berechtigte, bei den anderen wird es gelöscht.
- WENN jemand 5 Kopfgelder kassiert hat, DANN ist der Skin „Kopfgeldjäger“ (Käpt'n Rex) frei (`BOUNTIES`, 5).

## Zahlen
| Was | Wert |
|---|---|
| Bonus für den Sieger | 30 Trophäen (+ als Coins gutgeschrieben) |
| Inaktiv-Grenze | 24 h seit `lastSeenAt` |
| Server prüft den Träger | alle 5 min (erster Lauf nach 1 min) |
| Skin „Kopfgeldjäger“ | 5 kassierte Kopfgelder |

## Sonderfälle
- Kandidat für Platz 1 braucht mehr als 0 Trophäen, darf nicht gesperrt sein, muss in den letzten 24 h aktiv gewesen sein (ohne `lastSeenAt` nie) und darf weder der Trainings-Dummy noch das gelöschte Konto sein.
- Gleichstand bei Platz 1: zuerst mehr aktuelle Trophäen, dann höchster je erreichter Stand, dann der Name in alphabetischer Reihenfolge (zuerst vorne, groß/klein unterschieden).
- ⚠️ Abweichung: Die Rangliste sortiert Gleichstand nach Name ohne Groß/Klein, das Kopfgeld mit. Außerdem zeigt die Rangliste auch Inaktive und Spieler mit 0 Trophäen; das Kopfgeld trägt nicht automatisch der angezeigte Platz 1.
- Nur Liga zählt: Friendly, Friendly-Quiz und Übung geben nichts. Unentschieden, Konflikt und Battles über dem [Tageslimit](liga-trophaeen.md) auch nicht.
- Der Trainings-Dummy kann das Kopfgeld weder tragen noch kassieren.
- Der Bonus wird nur gezahlt, wenn der **Verlierer** gerade den Träger-Status hat; er wird nach der normalen Trophäen-Rechnung addiert (Chaos „Doppelte Trophäen“ verdoppelt nur den normalen Gewinn, nicht die +30).
- Der Bonus steht im Ergebnis als `bountyBonus` und steckt in `winnerPointsDelta`. Sieger bekommt ihn auch als Coins.
- Push: nur der Spieler, der es **verliert**, bekommt „Kopfgeld kassiert“ (Name des Jägers). „Kopfgeld auf dich“ geht an den, der es beim Server-Check automatisch bekommt, nicht an den Sieger im Battle.
- Die Wechsel durch Inaktivität oder Sperre passieren nur im 5-Minuten-Takt, nicht sofort.

## Wo im Code
- Backend: `control/BountyService.java` (`refresh`, `claimIfHolder`, `canHold`), `boundary/BattleService.java:478` (Bonus beim Sieg in `finalizeResult`), `control/PushService.java:67-75`, `boundary/GameSocket.java` (`buildBountyJson`)
- App: `Logic/Bounty.swift` (Bonus 30, rotes Schild), `Views/BattleResultView.swift` `bountyBanner()`, `Views/MapLiveEffects.swift` (roter Ring + Schild am Pin), `Views/MapView.swift` (Popup „+30, WENN DU GEWINNST“), `Views/LeaderboardView.swift`
- Skin: `control/CharacterCatalog.java` → `Requirement.BOUNTIES`
- Test: `src/test/java/boundary/BountyTest.java`

## Hängt zusammen mit
[Liga/Trophäen](liga-trophaeen.md), [Chaos-Stunde](chaos-stunde.md), [Figuren-Stufen](figuren-stufen.md), [Push-Mitteilungen](../komponenten/backend.md)
