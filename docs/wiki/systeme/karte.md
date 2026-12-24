---
titel: Karte – Spieler in der Nähe
stand: 2026-12-24 22:54
code:
  - Swift/Challengr/Challengr/Views/MapView.swift
  - Swift/Challengr/Challengr/Views/MapLiveEffects.swift
  - Swift/Challengr/Challengr/Services/LocationHelper.swift
  - Swift/Challengr/Challengr/Services/PlayerLocationService.swift
  - Swift/Challengr/Challengr/Map/ToonMap.swift
  - Swift/Challengr/Challengr/Map/ToonMapNight.swift
  - Swift/Challengr/Challengr/Views/SkyOverlay.swift
  - Swift/Challengr/Challengr/Logic/MapVisibility.swift
  - Swift/Challengr/Challengr/Views/VisibilityQuestionView.swift
  - Backend/challengrbackend/src/main/java/entity/MapVisibility.java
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
  ohne Blockierte, Gesperrte, Inaktive und alle, deren Sichtbarkeit es nicht zulässt.
- WENN der Server Entfernungen zu anderen rechnet (Radius, Reihenfolge, Bewegungsmeldung), DANN immer mit deren **gerundeter** Position.
  Sonst ließe sich der genaue Standort aus „sichtbar / nicht sichtbar“ ausrechnen. Am Rand kann ein Spieler deshalb bis etwa 70 m früher oder später auftauchen.
- Fremde Positionen kommen gerundet (Raster 0,001° ≈ 111 m Breite / 75 m Länge); fremde Profile ganz ohne Standort. Nur das eigene Konto sieht die genaue Position.
- Aktiv = `lastSeenAt` jünger als 5 min oder offener WebSocket (`PlayerRessources.isVisibleNow`, gilt auch fürs Herausfordern durch Fremde). Schließt der WebSocket, fällt der Spieler sofort aus der Liste.
- **Sichtbarkeit wählt der Spieler selbst** (`map_visibility`): `EVERYONE` = alle in der Nähe, `FRIENDS` = nur Freunde, `NOBODY` = niemand. Gilt für die Liste und für Bewegungsmeldungen.
- WENN „Nur Freunde“ oder „Niemand“ gewählt ist, DANN können Fremde nicht herausfordern ([Battle-Ablauf](battle-ablauf.md)).
- WENN ein Spieler noch nie gewählt hat (`map_visibility` null), DANN gilt seine alte Einstellung (Standard: alle), und die App fragt einmal. Es ist nichts vorausgewählt.
- Neue Spieler wählen im Onboarding nach der Altersbestätigung (ab 14, ohne Ausnahme). Die Karte startet erst danach, vorher schickt die App keinen Standort.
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
- **Alte Builds** kennen nur `{"invisible": true|false}`: „Nur Freunde“ sehen sie als unsichtbar, Ausschalten heißt „Alle“. Der alte Schalter zählt nicht als Antwort auf die Frage.
  `invisible` ist bei „Nur Freunde“ auch in der Datenbank gesetzt: Code, der die Stufe nicht kennt, zeigt zu wenig statt zu viel.
- Zwei Karten: **Cartoon-Karte** (MapLibre mit OpenFreeMap, Standard, `Map/ToonMap.swift`) und Apple MapKit (3D, schräg) als Rückfall, wenn der Stil nicht lädt; Schalter in den Einstellungen.
- **Nacht (nur Optik, nach Sonnenstand):** Die Cartoon-Karte wechselt stufenweise auf eigene Nachtfarben (`Map/ToonMapNight.swift`). Neue Farbe in `ToonMapStyle.json` → dort eintragen, sonst schlägt `ToonMapTests` fehl.
  Figuren bekommen einen hellen Rand (`MapSprites.rim`) und einen Lichtfleck am Boden. Beides wird mit der Dämmerung stärker (`ToonMapNight.glow`).
  Bach und Reichweiten-Kreis haben eigene, hellere Nachtfarben (`layerPalette`, `rangeColor`). Der Himmel liegt unter den Figuren, bei der Apple-Karte darüber.
- Figuren auf der Karte sind 2D-Sprite-Animationen (`MapCharacterPin`), SceneKit nur im Profil, Battle und Ergebnis.
- Mehrere Spieler am selben Fleck (unter 25 m) werden aufgefächert (`Map/MapSpots.swift`).
- Erzfeind und Kopfgeld erscheinen als Abzeichen am Pin ([Erzfeind](erzfeind.md), [Kopfgeld](kopfgeld.md)).

## Wo im Code
- App: `Views/MapView.swift` (Kreis `MapCircle`, 4-s-Abfrage, `rankColor(for:)`, `refreshNearbyPlayers`), `Views/MapLiveEffects.swift` (`MapCharacterPin`),
  `Services/LocationHelper.swift`, `Services/PlayerLocationService.swift`, `Map/ToonMap.swift`, `Views/SettingsView.swift`, `Views/VisibilityQuestionView.swift` und `Logic/MapVisibility.swift` (Sichtbarkeit)
- Backend: `control/LocationPrivacy.java` (Radius, Raster, Aktiv-Fenster), `boundary/PlayerRessources.java` (`nearby` 328–373, Bewegungsmeldung 787–803,
  Sichtbarkeit 172–191), `boundary/GameSocket.java` (Drosselung 1050–1085), `control/HotspotCatalog.java`, `control/LandmarkService.java`

## Hängt zusammen mit
[Battle-Ablauf](battle-ablauf.md), [Freunde](freunde.md), [Liga und Trophäen](liga-trophaeen.md) (Ränge), [Grundsätze](../entscheidungen/grundsaetze.md) (Minderjährige)
