---
titel: Freunde, Profil und Badges
stand: 2026-12-29 20:22
code:
  - Swift/Challengr/Challengr/Services/FriendInviteTransfer.swift
  - Swift/Challengr/Challengr/Views/FriendInviteQRView.swift
  - Swift/Challengr/Challengr/Views/FriendInviteScannerView.swift
  - Swift/Challengr/Challengr/Views/FriendsListView.swift
  - Swift/Challengr/Challengr/Services/FriendsInboxStore.swift
  - Swift/Challengr/Challengr/Views/UserProfileView.swift
  - Swift/Challengr/Challengr/Logic/ProfileBadge.swift
  - Swift/Challengr/Challengr/Views/FriendProfileView.swift
  - Backend/challengrbackend/src/main/java/boundary/FriendRequestResource.java
  - Backend/challengrbackend/src/main/java/boundary/PlayerRessources.java
quellen: [Code (Explore-Abgleich 14.12.)]
---

# Freunde, Profil und Badges

## Freund hinzufügen
- **QR-Code** („QR anzeigen“): Inhalt `challengr://friend-invite?from=<playerId>`. Beide Apps nehmen nur dieses Format an, nie einen anderen Text (ein WLAN-Code enthält das Passwort). Wer scannt („QR scannen“), schickt die Anfrage **an** den QR-Besitzer. Android zeigt und liest denselben Code (Scanner von Google Play, ohne Kamera-Erlaubnis).
- **AirDrop** („Per AirDrop teilen“): Datei `*.challengrfriend` mit demselben Link; Öffnen auf dem anderen iPhone schickt die Anfrage.
  Nicht eingeloggt → Einladung wird gemerkt und nach dem Login gesendet. Nur das Schema `challengr://`, keine Universal Links.
- Außerdem: Suche nach Namen, Anfrage aus der Karte oder aus der Liste „In der Nähe“.

## Regeln
- WENN eine Anfrage gesendet wird (`POST /api/friends/requests`), DANN bekommt der Empfänger live `friend-request-created`: Banner auf der Karte
  „Neue Freundschaftsanfrage von …“, Sound, Zähler am Profil-Knopf, im Hintergrund lokale Mitteilung, offline Push.
- WENN der Empfänger annimmt (`POST …/requests/{id}/accept`), DANN entsteht die Freundschaft; der Absender bekommt Banner „… hat deine Anfrage angenommen“ (offline Push).
  Ablehnen (`…/decline`) meldet nur per WebSocket. Nur der Empfänger darf, nur bei Status `PENDING`, sonst 409. Hatten beide einander gefragt, ist die Gegenanfrage damit auch erledigt.
- WENN man sich selbst, einen Blockierten oder einen Freund anfragt, DANN 400 / 403 „Dieser Spieler ist nicht erreichbar“ / 409 „Ihr seid schon Freunde“; gibt es den Spieler nicht, 404.
- WENN man einen Freund entfernt (langes Drücken → „Freund entfernen“, `DELETE /api/friends/remove`), DANN verschwindet die Freundschaft bei beiden (`friend-removed`), offene Anfragen zwischen ihnen gelten als abgelehnt.
- WENN man jemanden blockiert, DANN enden auch offene Herausforderungen zwischen den beiden (`CANCELLED`).
- Geschenke an Freunde sind **Sticker**: eigener Sticker ohne Limit oder Zufalls-Geschenk 1 pro Freund und Tag; ausgelost beim Öffnen ([Sticker](sticker.md)).
- Herausfordern aus der Freundesliste nur, wenn der Freund im Radius ist (Blitz-Knopf, Standard 250 m). Standort von Freunden nur gerundet, sonst „Standort unbekannt“.

## Profil
- **Eigenes Profil** (Tabs „DU“ und „FREUNDE“): 3D-Figur, Name (umbenennbar), Rang, Status, Knopf „Figur“; Kacheln Streak (Tages-Serie), Challenges, Siege, Siegquote;
  Trophäen mit Rang, Trophäenverlauf, Badges, Battle-Liste (letzte 5, aufklappbar; Liga-Sieg über dem Tageslimit: „Ohne Wertung“). Einstellungen: [iOS](../komponenten/ios.md#einstellungen-sounds-benachrichtigungen).
- WENN jemand noch kein Battle hat, DANN stehen statt Verlauf und Battle-Liste direkt unter der Figur „Dein erstes Battle wartet“ und die Knöpfe „Üben“ und „Freunde“.
- **Fremdes Profil**: Figur, Name, Rang in Rangfarbe, Trophäen, Kacheln Trophäen/Battles/Siege/Siegquote, Melden/Blockieren. Ohne Badges, Verlauf und Standort.
- Endpunkte: `GET /api/players/{id}` und `/stats` auch für andere Spieler; `/profile`, `/battles`, `/points-history`, `/streak` nur fürs eigene Konto (sonst 403).

## Badges
| Code | Name in der App | Bedingung |
|---|---|---|
| `first_win` | Erster Sieg | ≥ 1 Sieg |
| `wins_3` | Siegeszug | ≥ 3 Siege |
| `battles_5` | Aktiv | ≥ 5 fertige Battles |
| `win_streak_3` | Streak | aktuelle Siegesserie ≥ 3 |

Berechnet bei jedem `GET …/profile`, gespeichert in `Player.badgesJson`; gezählt werden alle fertigen Battles (auch Friendly).
Das Profil zeigt immer alle vier: offene mit Schloss, Ziel und Stand („1/3“, in der App aus dem Battle-Verlauf gezählt). Neues Badge: Backend `computeProfile` und `ProfileBadge.swift`.

## Sonderfälle
- Keine Höchstzahl an Freunden. Abgelehnte oder alte Anfragen können erneut gesendet werden (Datensatz wieder `PENDING`).
- Freundesliste ohne Online-Anzeige; „Online“ im eigenen Profil heißt „heute ein Battle gespielt“.
- Liste lädt alle 30 s, eingehende Anfragen alle 5 s; der Zähler fragt als Rückfall alle 60 s.

## Wo im Code
- App: `Services/FriendInviteTransfer.swift` (Link, Datei, Empfang), `Views/FriendInviteQRView.swift`, `Views/FriendInviteScannerView.swift`, `Views/FriendsListView.swift`
  (Hinzufügen: `AddFriendSheet`, Zeile: `FriendRow`), `Services/FriendsInboxStore.swift` (Banner, Zähler), `Views/UserProfileView.swift`, `Logic/ProfileBadge.swift` (Badges), `Views/FriendProfileView.swift`
- Backend: `boundary/FriendRequestResource.java` (Anfragen 54–131, Geschenke 144–208, Entfernen 210–225), `boundary/PlayerRessources.java` (Badges `computeProfile` 729–764),
  `control/PushService.java` (Push-Texte)

## Hängt zusammen mit
[Sticker](sticker.md) (Geschenke), [Karte](karte.md), [Erzfeind](erzfeind.md) (nur auf der Karte, nicht im Profil), [Aufgaben und Events](aufgaben-events.md) (Tages-Serie), [Sicherheit](../komponenten/sicherheit.md) (Melden/Blockieren)
