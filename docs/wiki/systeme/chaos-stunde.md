---
titel: Chaos-Stunde
stand: 2026-12-24 02:09
code:
  - Backend/challengrbackend/src/main/java/control/ChaosService.java
  - Swift/Challengr/Challengr/Services/ChaosService.swift
quellen: [git log -- docs/regeln/chaos-stunde.md]
---

# Chaos-Stunde

Einmal pro Tag gilt eine Stunde lang eine von fünf Sonderregeln. Zeit und Regel ergeben sich nur aus dem Datum (keine Tabelle, überlebt Neustarts). Vorher verrät der Server nichts.

> **Pausiert seit 23.12.2026** (Entscheidung Basti): `ChaosService.enabled = false`. `GET /api/chaos` meldet immer „nicht aktiv“, kein Push.
> Die Regeln unten gelten wieder, sobald der Schalter an ist (neuer Deploy). `ChaosService.override` wirkt in Tests trotzdem.

## Regeln
- WENN ein Tag beginnt (Zeitzone `Europe/Vienna`), DANN gilt für diesen Tag genau ein Fenster: `java.util.Random(epochDay * 7919 + 17)`;
  erst `startMinute = 14*60 + nextInt(300)`, danach `Rule = Rule.values()[nextInt(5)]` (Reihenfolge der Aufrufe zählt).
- WENN `jetzt >= Start` UND `jetzt < Start + 1 h`, DANN ist die Chaos-Stunde aktiv, sonst nicht.
- WENN die Regel `DOUBLE_TROPHIES` ist, DANN bekommt der Sieger eines Liga-Battles doppelt so viele Trophäen (nur `winnerDelta`; der Verlierer verliert normal). Der Kopfgeld-Bonus kommt danach dazu und wird nicht verdoppelt.
- WENN `SCREAM_ONLY` und ein Real-Life-Liga-Battle wird angelegt, DANN besteht der Challenge-Pool nur aus Aufgaben, deren Text mit „Schrei-Challenge“ beginnt (gibt es keine, bleibt der normale Pool).
- WENN `MEGA_QUIZ` und eine Quiz-Show startet, DANN hat sie 6 statt 4 Fragen (Anfragetext „Quiz-Show: 6 Fragen“).
- WENN `STICKER_RAIN` und jemand gewinnt ein Liga-Battle, DANN bekommt er sicher einen Sticker (sonst 25 %), höchstens 10 pro Tag (sonst 3).
- WENN `GIANTS`, DANN zeichnet die App alle Figuren auf der Karte riesig (140 statt 78 pt hoch). Das Backend tut nichts.
- WENN die Chaos-Stunde zum ersten Mal an diesem Tag aktiv gesehen wird, DANN geht ein Push „⚡ CHAOS-STUNDE: <Titel>“ (Text: Beschreibung + „Nur eine Stunde – los!“).
- WENN die App offen ist, DANN fragt sie jede Minute `GET /api/chaos` ab, zeigt oben auf der Karte einen Chip mit Titel und „noch N min“ und beim Wechsel auf aktiv einen Banner.

## Zahlen
| Was | Wert |
|---|---|
| Startfenster | 14:00 bis 18:59 (Wiener Zeit), Dauer 1 h, Ende also spätestens 19:59 |
| Regeln (je 1/5) | `DOUBLE_TROPHIES`, `SCREAM_ONLY`, `MEGA_QUIZ`, `GIANTS`, `STICKER_RAIN` |
| Titel | Doppelte Trophäen, Nur Schreien, Mega-Quiz, Riesen-Stunde, Sticker-Regen |
| Push-Empfänger | Spieler mit `lastSeenAt` in den letzten 7 Tagen, ohne Übungs-Bot |
| Push-Takt | Prüfung alle 60 s (erste nach 30 s) |
| Mega-Quiz | 6 Fragen (normal 4) |
| Sticker-Regen | 100 % Drop, 10/Tag (normal 25 %, 3/Tag) |

## Sonderfälle
- Die Regeln wirken nur auf Liga-Battles ohne Übungs-Bot. Friendly, Friendly-Quiz und Übung bleiben unberührt (Trophäen und Sticker); bei Mega-Quiz gilt die Regel für jede Quiz-Show, also auch Friendly und Übung.
- Maßgeblich ist der Zeitpunkt, an dem die Regel gebraucht wird: `SCREAM_ONLY` beim Anlegen der Anfrage, `MEGA_QUIZ` beim Anlegen und beim Start, `DOUBLE_TROPHIES` und `STICKER_RAIN` beim Ergebnis.
- Nur der Server rechnet das Fenster aus. Ein Client (auch Android) liest nur `GET /api/chaos` und muss `Random` nicht nachbauen.
- `endsAt` ist ein ISO-8601-`Instant` (mit oder ohne Sekundenbruchteile); `rule`, `title`, `description`, `endsAt` sind `null`, wenn nichts läuft.
- Push-Duplikatschutz liegt nur im Speicher (`pushedFor`): nach einem Neustart des Servers mitten in der Stunde geht der Push noch einmal raus. Außerdem kein Push an Spieler, die gerade per WebSocket online sind, ohne Gerät/Token, oder wenn derselbe Push-Typ in den letzten 30 s ging.
- Test-Haken `ChaosService.override` (statisch, nur im Code/in Tests): erzwingt eine Regel, Fenster beginnt vor 60 s und dauert 1 h; ist er gesetzt, läuft kein Push. Kein Endpunkt, kein Dashboard-Knopf. In `ChaosTest` zurücksetzen (`null`).
- Der Start ist Mitternacht (Wien) plus `startMinute` als echte Dauer (`plusMinutes`). Am Tag der Zeitumstellung verschiebt sich dadurch die Wanduhrzeit um 1 h (aus dem Code abgeleitet, nicht getestet).

## Wo im Code
- Backend: `control/ChaosService.java` (`windowFor`, `current`, `active`, `announce`), `boundary/ChaosResource.java` (`GET /api/chaos`), `boundary/BattleService.java:397` (Schreien), `:473` (Trophäen), `boundary/GameSocket.java:790` (Sticker), `:1338-1342` (Mega-Quiz), `control/StickerRepository.java:98` und `control/StickerCatalog.java:31-34`, `control/PushService.java:63`
- Tests: `src/test/java/boundary/ChaosTest.java`
- App: `Services/ChaosService.swift` (Status, Chip), `Views/MapView.swift:454` (Chip), `:1059`/`:1093` (Riesen), `:1826` (`refreshChaos`)

## Hängt zusammen mit
[Liga/Trophäen](liga-trophaeen.md), [Kopfgeld](kopfgeld.md), [Sticker](sticker.md), [Quiz-Show](quiz-show.md), [Push-Mitteilungen](../komponenten/backend.md)
