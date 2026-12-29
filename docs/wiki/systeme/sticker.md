---
titel: Sticker
stand: 2026-12-29 20:22
code:
  - Backend/challengrbackend/src/main/java/control/StickerCatalog.java
  - Backend/challengrbackend/src/main/java/control/StickerRepository.java
  - Swift/Challengr/Challengr/Services/StickerCollection.swift
quellen: [git log -- docs/regeln/sticker.md]
---

# Sticker

20 Sticker (Ids siehe `StickerCatalog.FALLBACK`) sind Sammelobjekte: Man besitzt eine Anzahl je Sticker, jedes Senden verbraucht einen. Dazu zählt, wie oft man jeden insgesamt bekam (fürs Album).

## Regeln
- WENN ein Spieler zum ersten Mal Sticker lädt oder bekommt (Bestand leer), DANN erhält er zuerst das Start-Paket aus Zufalls-Stickern.
- WENN er einen Sticker per Emote verschickt, DANN wird ein Stück abgezogen; hat er keinen, wird das Senden ignoriert. Der Absender bekommt `sticker-stock` mit neuem Stand.
- WENN der Empfänger nicht online ist (keine offene Socket-Verbindung), DANN wird nichts gesendet und nichts verbraucht.
- WENN ein Liga-Battle (nicht Friendly, nicht Training) gewonnen wird, DANN gibt es mit 25 % Chance einen Zufalls-Sticker für den Sieger, solange er heute noch unter dem Tageslimit liegt; pro Battle höchstens einer.
- WENN die Chaos-Stunde „Sticker-Regen“ läuft, DANN gibt jeder Liga-Sieg sicher einen Sticker, Tageslimit höher.
- WENN er die Tagesaufgabe „Schau vorbei“ abholt, DANN kommt ein Zufalls-Sticker dazu.
- WENN er im Shop ein Sticker-Paket kauft und genug Coins hat, DANN werden Coins abgezogen und er bekommt 3 Zufalls-Sticker.
- WENN er einem Freund ein Zufalls-Geschenk schickt, DANN ist der Sticker erst beim Öffnen durch den Empfänger ausgelost; eigener Sticker als Geschenk wird sofort abgezogen und kommt beim Öffnen in dessen Sammlung.
- WENN gefundene Sticker (mindestens einmal bekommen) die Stufe erreichen, DANN kann er sie abholen: Coins, bei 20 der goldene Rahmen (für alle sichtbar auf der Karte).

## Zahlen
| Was | Wert |
|---|---|
| Start-Paket | 3 Zufalls-Sticker (einmal) |
| Liga-Sieg-Drop | 25 %, max. 3 pro Tag (Sticker-Regen: sicher, max. 10 pro Tag) |
| Sticker-Paket | 3 Sticker für 100 Coins |
| Auslosung | normale Sticker Gewicht 3, animierte Gewicht 1 (1:3 seltener); zusammen etwa jeder 8. animiert, steht so im Shop (`StickerCollection.rareOneIn`) |
| Animierte | aura, gogogo, 1hit, oida, crazy, farming |
| Album-Stufen | 5 gefunden = 50 Coins; 10 = 100; 15 = 150; 20 = goldener Rahmen (0 Coins) |
| Zufalls-Geschenk | 1 pro Freund und Tag (Wiener Zeit), auch bei gleichzeitigen Anfragen |
| Emote-Abstand | 1,5 s zwischen zwei Emotes |

## Sonderfälle
- Gefunden zählt auch, wenn der Bestand gerade 0 ist (nur `receivedTotal > 0` zählt).
- Eigene Sticker verschenken hat kein Tageslimit (kostet ja einen Sticker); nur an Freunde. „Freund schenken“ bietet Freunde an, die den Sticker noch nie bekommen haben.
- Sticker an den Übungs-Bot werden nicht verbraucht; bei Blockierung in einer der beiden Richtungen wird nichts zugestellt. Mit `battleId` nur an den Gegner im selben Battle.
- Tageslimit der Sieg-Drops zählt über gespeicherte Abholungen `sticker-win:<battleId>`; die 25-%-Würfel kommen vor der Prüfung, Fehlwürfe zählen nicht. Album-Stufen stehen als `album:<Stufe>`; jede Stufe nur einmal.
- Geschenk wird beim Abholen ausgelost, Sticker kommt dann mit Start-Paket-Prüfung in den Bestand.
- App prüft „nur online“ nicht selbst; die Regel sitzt im Backend (nichts im App-Code gefunden).

## Wo im Code
- Backend: `control/StickerCatalog.java` (Zahlen, Auslosung), `control/StickerRepository.java` (`maybeWinDrop`, `buyPack`, `claimStage`, `consume`, `friendsMissing`), `boundary/StickerResource.java` (`/api/stickers`), `boundary/GameSocket.java:279` (`handleEmote`, Online-Prüfung Z. 318), `boundary/GameSocket.java:786` (Sieg-Drop), `boundary/FriendRequestResource.java:140` (`createGift`), `control/FriendGiftRepository.java` (`claim`), `control/QuestService.java:103` (VISIT-Sticker)
- App: `Services/StickerCollection.swift`, `Views/StickerHub.swift`, `Views/StickerPackShowcase.swift` (Paket im Shop), `Views/EmotePicker.swift`, `Views/MapLiveEffects.swift` (`Stickers.all`, Rahmen auf der Karte), `ViewModels/FriendsViewModel.swift` (Geschenke)

## Hängt zusammen mit
[Tagesaufgaben](aufgaben-events.md), [Chaos-Stunde](chaos-stunde.md), Shop/Coins, [Freunde](freunde.md), [Liga](liga-trophaeen.md); neuer Sticker: [Stolperfallen Sticker/Skins](../stolperfallen/sticker-skins.md)
