---
titel: Aufgaben, Events und Check-ins
stand: 2026-12-23 19:22
code:
  - Backend/challengrbackend/src/main/java/control/QuestCatalog.java
  - Backend/challengrbackend/src/main/java/control/QuestService.java
  - Backend/challengrbackend/src/main/java/boundary/HotspotResource.java
  - Swift/Challengr/Challengr/Services/QuestService.swift
quellen: [git log -- docs/regeln/aufgaben-events.md]
---

# Aufgaben, Events und Check-ins

Jeden Tag gibt es drei Tagesaufgaben (Coins), dazu zeitlich begrenzte Events mit Figur als Belohnung und Check-in-Orte (Punkte/Coins). Fortschritt wird nie gespeichert, sondern aus Spieldaten berechnet; gespeichert wird nur das Abholen (`QuestClaim`, Schlüssel `daily:<Datum>:<Id>` bzw. `event:<Id>`).

## Regeln
- WENN ein neuer Tag beginnt (Wiener Mitternacht, `Europe/Vienna`), DANN gelten neue Tagesaufgaben: immer „VISIT“ (Schau vorbei) + 2 aus dem Pool, für alle Spieler gleich (Zufall aus Datum: `Random(epochDay * 7919)`).
- WENN der Spieler das Board lädt, DANN zählt „VISIT“ sofort (Spieltag wird eingetragen).
- WENN eine Aufgabe geschafft ist (Fortschritt >= Ziel) und noch nicht abgeholt, DANN kann er sie abholen: Coins + Abholen wird gespeichert. Bei „VISIT“ kommt zusätzlich ein Zufalls-Sticker.
- WENN alle Aufgaben eines Events geschafft sind, DANN kann er das Event abholen: Event-Coins; die Belohnungs-Figur gilt dauerhaft als frei, sobald das Abholen gespeichert ist.
- Fortschritt Tagesaufgabe = Zählung nur am heutigen Wiener Kalendertag; Fortschritt Event = Zählung im Event-Zeitraum (beide Tage inklusive).
- Zählarten: Spieltage, fertige Battles (alle Modi), gewonnene Liga-Battles, Quiz-Shows (Liga Wissen), Real-Life-Challenges (Liga), Friendlys (alles Nicht-Liga), Battles gegen Freunde, Hotspot-Check-ins, Freunde (aktueller Stand, nicht zeitgebunden), abgeholte Tagesaufgaben (im Zeitraum).
- Tages-Serie (Anzeige auf der Karte): Gezählt werden die Tage in Folge mit mindestens einem fertigen Battle, Übung zählt nicht.
  - WENN der Spieler heute noch nicht gespielt hat, DANN wird ab gestern gezählt. Die Serie hält also bis zum Ende des Tages.
  - Auf 0 fällt sie erst nach einem ganzen Tag ohne Battle.
  - Der Tag richtet sich hier nach der Server-Uhr, nicht ausdrücklich nach Wiener Zeit.
- WENN ein Spieler an einem Ort eincheckt, DANN nur im Radius des Orts und nur einmal pro Ort und Tag; der Bonus für den Ersten des Tages ist seit 23.12. überall abgeschaltet (`HotspotCatalog.firstOfDayBonusEnabled`, auch für eigene Orte), damit niemand um die Wette läuft. Punkte gehen direkt auf die Coins/Punkte des Spielers.
  Bei Bonus 0 zeigt die App „Heute war noch niemand hier.“ (`HotspotDTO.visitsText`, ab Build `2612231920`).

## Zahlen
| Was | Wert |
|---|---|
| Tagesaufgaben pro Tag | 3 (VISIT + 2 gelost) |
| VISIT | 10 Coins + 1 Sticker |
| Pool (Ziel, Coins) | PLAY_2 Battles 2 / 20; WIN_1 Liga-Sieg 1 / 30; QUIZ_1 1 / 20; REALLIFE_1 1 / 20; FRIENDLY_1 1 / 15; FRIEND_1 1 / 25; CHECKIN_1 1 / 25 |
| Event „beta“ (13.10.2026–30.11.2026) | Figur `crash-dummy`, 100 Coins; 5 Spieltage, 10 Battles, 3 Quiz-Shows, 2 Check-ins, 1 Freund, 6 Tagesaufgaben |
| Event „winter“ (06.11.2026–06.01.2027) | Figur `frost`, 150 Coins; 7 Spieltage, 15 Battles, 5 Liga-Siege, 3 Real-Life, 3 Freund-Battles, 10 Tagesaufgaben |
| Event-Aufgaben | je 0 Coins (nur die Event-Belohnung zählt) |
| Event sichtbar | von Start bis Ende + 7 Tage |
| Schul-Hotspot „htl-leonding“ (48.26832, 14.25138) | Radius 60 m, 10 Punkte (Bonus 15 abgeschaltet) |
| OpenStreetMap-Orte | 5 Punkte (Bonus 5 abgeschaltet); Radius 45 m (Punkt) / 80 m (Fläche, Park, Platz); höchstens 5 Orte pro Tag und Spieler |
| OSM-Auswahl | sichtbar im Umkreis 1500 m, max. 25; pro Kachel (0,02° x 0,03°) max. 12, Mindestabstand 250 m (auch zur Schule); Kachel-Cache 30 Tage, Fehlversuch nach 10 min neu |

## Sonderfälle
- Events liegen in der Datenbank (Dashboard pflegt sie); Beta wird beim ersten Start angelegt, Winter einmal nachgereicht, falls es fehlt und noch nicht vorbei ist.
- Event-Abholen ist auch nach dem Enddatum möglich (bis das Event aus dem Board verschwindet, +7 Tage), nur nicht vor dem Start. Beim Abholen zählt der Fortschritt im Event-Zeitraum.
- Battles gegen den Übungs-Bot (`PracticeBot`) zählen nirgends. Battles zählen nach `statusChangedAt` (Status DONE), umgerechnet von Wiener Zeit in die Server-Zeitzone.
- Doppeltes gleichzeitiges Abholen fängt eine Unique-Constraint ab (409 „Schon abgeholt“).
- Fehlercodes Check-in: außerhalb Radius 403, heute schon da 409, Tageslimit Orte 429. OSM-Orte erscheinen nur, wenn der Server eine Position des Spielers kennt; die Orte werden nicht vom Client bestimmt.
- Gedenk-/ernste Orte (Friedhof, Mahnmal …), private/„customers“-Zugänge und Orte ohne Namen werden aussortiert; ausgeblendete Orte (Dashboard) zählen nicht. Eigene Orte aus dem Dashboard (`CustomSpot`) haben eigene Punkte/Bonus und können ablaufen.
- Check-in-Orte zählen für die Zählart „Check-ins“ und die Figuren-Freischaltung per Anzahl Check-ins (alle Orte).

## Wo im Code
- Backend: `control/QuestCatalog.java` (Pool, Events, `dailyFor`), `control/QuestService.java` (`board`, `claimDaily`, `claimEvent`, `Counter`), `control/QuestEventStore.java` (Seed), `boundary/QuestResource.java` (`/api/quests`)
- Figur aus Event: `boundary/PlayerRessources.java:482` (`claimedRewardCharacters`), `control/CharacterCatalog.java:90`
- Tages-Serie: `boundary/PlayerRessources.java` (`getStreak`), Test `ProfileTest`
- Check-in: `boundary/HotspotResource.java:95` (`checkin`), `control/HotspotCatalog.java` (Zahlen), `control/LandmarkRules.java`, `control/LandmarkService.java`
- App: `Services/QuestService.swift`, `Views/QuestsView.swift`, `Services/HotspotService.swift`

## Hängt zusammen mit
[Sticker](sticker.md) (VISIT-Sticker, Shop-Pack), [Figuren-Freischaltung](figuren-stufen.md), Karte, [Liga](liga-trophaeen.md)
