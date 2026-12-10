---
titel: Figuren-Stufen und Freischaltung
stand: 2026-12-10 14:50
code:
  - Backend/challengrbackend/src/main/java/control/CharacterLevel.java
  - Backend/challengrbackend/src/main/java/control/CharacterCatalog.java
  - Backend/challengrbackend/src/main/java/control/GlitchSecret.java
  - Swift/Challengr/Challengr/Logic/CharacterLevel.swift
  - Swift/Challengr/Challengr/Logic/GameCharacter.swift
quellen: [git log -- docs/regeln/figuren-stufen.md]
---

# Figuren-Stufen und Freischaltung

Jede Figur hat eine eigene Stufe 1–10, die nur aus Liga-Siegen mit genau dieser Figur wächst. Davon unabhängig schalten Fortschritte des Spielers (Siege, Trophäen, Kopfgelder …) die Figuren selbst frei.

## Regeln
- WENN ein Spieler ein Liga-Battle gewinnt (Liga Wissen oder Real-Life, kein Friendly, keine Übung gegen den Dummy), DANN zählt +1 Sieg für die Figur, die er in dem Moment gewählt hat (ohne Wahl: `junge`), und `Player.characterLevel` wird auf deren Stufe gesetzt.
- WENN dieser Sieg die Stufe erhöht, DANN meldet das Ergebnis `winnerLevelUp = neue Stufe` (sonst fehlt das Feld); ab Stufe 3 / 6 / 10 zeigt die App zusätzlich „Aura freigeschaltet“.
- WENN der Spieler die Figur wechselt (`POST /api/players/{id}/character`), DANN wird `characterLevel` auf die Stufe der neuen Figur neu gesetzt (0 Siege = Stufe 1).
- WENN der Spieler eine Figur wählen will, DANN muss sie frei sein: `Fortschritt >= required` (Typ NONE immer frei), sonst 403 „… ist noch gesperrt“; unbekannte Id = 400.
- WENN die App die Figur darstellt, DANN: Aura ab Stufe 3 (Bronze 3–5, Silber 6–9, Gold 10), Plakette mit der Zahl ab Stufe 2.

## Zahlen
| Stufe | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 |
|---|---|---|---|---|---|---|---|---|---|---|
| Siege ab | 0 | 1 | 3 | 6 | 10 | 15 | 21 | 28 | 36 | 45 |

Freischaltung (Reihenfolge wie `CharacterCatalog.ALL`):
| Id | Name | Art | Wert |
|---|---|---|---|
| `junge`, `maedchen` | Junge, Mädchen | NONE | frei |
| `sir-brecht` | Sir Brecht | WINS | 1 |
| `ragnar` | Ragnar | WINS | 3 |
| `merlo` | Merlo | KNOWLEDGE_WINS | 3 |
| `lyra` | Lyra | CHECKINS | 5 |
| `kaeptn-rex` | Käpt'n Rex | TROPHIES | 350 (Rang Contender) |
| `hayato` | Hayato | TROPHIES | 600 (Tryhard) |
| `kai` | Kai | TROPHIES | 950 (Brawler) |
| `kage` | Kage | TROPHIES | 1400 (Dueler) |
| `sir-brecht-blitz` | Blitzritter (Skin von Sir Brecht) | TROPHIES | 2000 (Challengr) |
| `kaeptn-rex-jaeger` | Kopfgeldjäger (Skin von Käpt'n Rex) | BOUNTIES | 5 |
| `glitch` | Glitch (geheim) | SECRET | 1 |
| `crash-dummy` | Crash-Test-Dummy | EVENT | Event `beta` |
| `frost` | Frost | EVENT | Event `winter` |

Bedeutung der Art: WINS = gewonnene Liga-Battles gesamt; KNOWLEDGE_WINS = gewonnene Liga-Wissen-Battles; CHECKINS = Hotspot-Check-ins insgesamt; TROPHIES = höchster je erreichter Trophäen-Stand (`highestTrophies`, Start 200), nicht der aktuelle; BOUNTIES = kassierte Kopfgelder; EVENT = Event-Belohnung dieser Figur abgeholt; SECRET = Geheimnis gelüftet.

## Sonderfälle
- Neue Figur oder neuer Skin: Reihenfolge beim Veröffentlichen: **erst Backend deployen, dann App hochladen** (Backend lehnt unbekannte Figuren-Ids mit 400 ab; alte Apps zeigen statt einer neuen Figur eine Ersatzfigur). Das ist umgekehrt wie bei neuen Challenges und Nachrichtentypen (erst App, dann Backend, siehe [TestFlight](../stolperfallen/testflight.md)). Welche Listen: [Sticker und Skins](../stolperfallen/sticker-skins.md).
- Skins sind eigene Figuren mit eigener Siegeszählung und Stufe: ein Skin startet bei Stufe 1, auch wenn die Basisfigur hoch ist.
- Siege für die Freischaltung (WINS, KNOWLEDGE_WINS) zählen nur abgeschlossene Liga-Battles (Status DONE, Sieger = Spieler), ohne den Übungs-Bot; Friendly zählt nicht. Das sind andere Zähler als die Stufen-Siege je Figur.
- Eine einmal gewählte Figur bleibt wählbar, auch wenn die Regel (z. B. nach einer Änderung) nicht mehr erfüllt wäre.
- EVENT-Figuren bleiben nach dem Abholen für immer frei (Backend: Schlüssel `event:<id>` in den abgeholten Belohnungen; welche Figur ein Event vergibt, steht im Event und wird im Dashboard gepflegt, muss aber ein EVENT-Eintrag im Katalog sein).
- Glitch: WENN ein Spieler eine Übungs-Quiz-Show gegen den Dummy zu Ende spielt (nicht aufgegeben) UND dabei 0 Punkte hat, DANN +1 auf `glitchStreak`; bei mehr als 0 Punkten Reset auf 0; bei 3 in Folge `glitchUnlocked = true` und das Ergebnis enthält `secretUnlocked: "glitch"`. Aufgegebene Partien zählen weder noch setzen sie zurück. Danach wird nicht mehr gezählt. Die App zeigt „???“ als Bedingung; die Bedingung wird den Spielern nicht verraten.
- App: Aura/Plakette werden aus `characterLevel` des Servers gezeichnet; die Siegtabelle steht in der App noch einmal (`CharacterLevel.wins`). Kein Widerspruch, aber doppelt gepflegt: Änderungen an beiden Stellen machen.
- Fortschrittstext in der App: „n/m Liga-Siege bis Stufe x“ oder „Höchste Stufe“ (`nextLevelWins = -1`).

## Wo im Code
- Backend: `control/CharacterLevel.java` (`WINS`, `addWin`, `refreshCurrent`), `control/CharacterCatalog.java` (`ALL`, `isUnlocked`), `control/GlitchSecret.java`, `boundary/PlayerRessources.java:472` (`progressOf`), `:489` (`isUnlockedFor`), `:527` (Figur wählen), `boundary/BattleService.java:487` (`addWin`), `boundary/GameSocket.java:1573` (`buildSecretJson`)
- App: `Logic/CharacterLevel.swift` (Stufen, Aura, Plakette), `Logic/GameCharacter.swift:107` (Regeln als Text, `UnlockRequirement`), `Views/BattleResultView.swift:351` (Aufstiegs-Banner), `Views/MapLiveEffects.swift:73`, `Views/AvatarCustomization.swift:120`

## Hängt zusammen mit
[Liga/Trophäen](liga-trophaeen.md), Trophy Road (Ränge), [Kopfgeld](kopfgeld.md), [Aufgaben/Events](aufgaben-events.md), [Übungsmodus](../stolperfallen/features-testen.md), [Figuren und 3D](../stolperfallen/figuren-3d.md), [Sticker und Skins](../stolperfallen/sticker-skins.md)
