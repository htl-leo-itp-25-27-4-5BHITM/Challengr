---
titel: Karte – Spieler in der Nähe
stand: 2026-12-23 09:30
code:
  - Swift/Challengr/Challengr/Views/MapView.swift
  - Swift/Challengr/Challengr/Views/MapLiveEffects.swift
  - Swift/Challengr/Challengr/Services/LocationHelper.swift
  - Swift/Challengr/Challengr/Services/PlayerLocationService.swift
  - Swift/Challengr/Challengr/Map/ToonMap.swift
  - Backend/challengrbackend/src/main/java/control/LocationPrivacy.java
  - Backend/challengrbackend/src/main/java/boundary/PlayerRessources.java
  - Backend/challengrbackend/src/main/java/control/HotspotCatalog.java
quellen: [Code (Explore-Abgleich 14.12.)]
---

# Karte

Die Startseite der App: eigene Position mit 200-m-Kreis, Spieler in der Nähe als Figuren-Pins. Standortschutz: [Sicherheit](../komponenten/sicherheit.md) (A5).

## Regeln
- WENN das GPS eine neue Position liefert, DANN schickt die App sie per REST (`PUT /api/players/{id}`), ohne festen Takt. Der WebSocket nimmt keine Positionen an.
- WENN sich ein Spieler bewegt, DANN schickt der Server `player-position-updated` **nur mit `playerId`, ohne Koordinaten**, an Spieler im Umkreis von
  300 m um alte und neue Position, höchstens alle 5 s pro Spieler. Die App lädt dann die Liste neu (höchstens alle 2 s).
- Zusätzlich fragt die App alle **4 s** `GET /api/players/nearby?radius=200` ab (Rückfall, falls kein Event kommt).
- Der Server sucht um die **gespeicherte** eigene Position (nicht die aus der Anfrage), Radius höchstens 300 m, höchstens 30 Spieler (die nächsten),
  ohne Blockierte, Unsichtbare, Gesperrte und Inaktive.
- WENN der Server Entfernungen zu anderen rechnet (Radius, Reihenfolge, Bewegungsmeldung), DANN immer mit deren **gerundeter** Position.
  Sonst ließe sich der genaue Standort aus „sichtbar / nicht sichtbar“ ausrechnen. Am Rand kann ein Spieler deshalb bis etwa 70 m früher oder später auftauchen.
- Fremde Positionen kommen gerundet (Raster 0,001° ≈ 111 m Breite / 75 m Länge); fremde Profile ganz ohne Standort. Nur das eigene Konto sieht die genaue Position.
- Aktiv = `lastSeenAt` jünger als 5 min oder offener WebSocket (`PlayerRessources.isVisibleNow`, gilt auch fürs Herausfordern durch Fremde). Schließt der WebSocket, fällt der Spieler sofort aus der Liste.
- WENN „Unsichtbar auf der Karte“ an ist, DANN sieht ihn niemand, weder in der Liste noch per Event.
- Pin-Farbe = Rangfarbe (Ring unter der Figur), Rang aus den Trophäen; unbekannter Rang grau.

## Zahlen
| Was | Wert |
|---|---|
| Kreis auf der Karte / Abfrage-Radius | 200 m |
| Server-Höchstradius, Bewegungsmeldung | 300 m |
| Abfrage der App (Polling) | alle 4 s |
| Server-Drosselung Bewegungsmeldung | 5 s pro Spieler |
| Höchstens angezeigt | 30 Spieler |
| Aktiv-Fenster | 5 min |
| Rundung | 0,001° (rund 100 m) |
| Rangfarben | Quitter grau, Punchbag rot, Scrapper grün, Contender gelb, Tryhard orange, Brawler rot, Dueler lila, Challengr gelb |
| Hotspot „HTL Leonding“ | Radius 60 m, 10 Coins/Tag, kein Bonus für den Ersten; OSM-Orte 5 Coins, max. 5/Tag ([Aufgaben und Events](aufgaben-events.md)) |

## Sonderfälle
- Zwei Karten: **Cartoon-Karte** (MapLibre mit OpenFreeMap, Standard, `Map/ToonMap.swift`) und Apple MapKit (3D, schräg) als Rückfall, wenn der Stil nicht lädt; Schalter in den Einstellungen.
- Figuren auf der Karte sind 2D-Sprite-Animationen (`MapCharacterPin`), SceneKit nur im Profil, Battle und Ergebnis.
- Mehrere Spieler am selben Fleck (unter 25 m) werden aufgefächert (`Map/MapSpots.swift`).
- Erzfeind und Kopfgeld erscheinen als Abzeichen am Pin ([Erzfeind](erzfeind.md), [Kopfgeld](kopfgeld.md)).

## Wo im Code
- App: `Views/MapView.swift` (Kreis Z. 807, Polling 935–945, Rangfarben 2517–2534, Neu-Laden 2597–2686), `Views/MapLiveEffects.swift` (`MapCharacterPin`),
  `Services/LocationHelper.swift`, `Services/PlayerLocationService.swift`, `Map/ToonMap.swift`, `Views/SettingsView.swift` (Unsichtbar)
- Backend: `control/LocationPrivacy.java` (Radius, Raster, Aktiv-Fenster), `boundary/PlayerRessources.java` (`nearby` 328–373, Bewegungsmeldung 787–803,
  Sichtbarkeit 172–191), `boundary/GameSocket.java` (Drosselung 1050–1085), `control/HotspotCatalog.java`, `control/LandmarkService.java`

## Hängt zusammen mit
[Battle-Ablauf](battle-ablauf.md), [Freunde](freunde.md), [Liga und Trophäen](liga-trophaeen.md) (Ränge), [Grundsätze](../entscheidungen/grundsaetze.md) (Minderjährige)
