---
titel: Stolperfallen: neue Sticker und Skins
stand: 2026-12-10 14:50
code:
  - Backend/challengrbackend/src/main/java/control/StickerCatalog.java
  - Backend/challengrbackend/src/main/java/control/CharacterCatalog.java
  - Swift/Challengr/Challengr/Logic/GameCharacter.swift
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: neue Sticker und Skins

- **Sticker:** Neuer Sticker = Eintrag in `Stickers.all` (App) **und** `control.StickerCatalog.FALLBACK` (Backend, Ersatz-Emoji muss in `GameSocket.EMOTES` stehen; bewegte zusätzlich in `ANIMATED` bzw. `Stickers.animatedIds`) + Imageset `Sticker_<id>` (256 px, `sips -Z 256` + `pngquant`); die Tests vergleichen beide Listen. Bei einem neuen Sticker auch die letzte Album-Stufe in `StickerCatalog.STAGES` (= volles Album, goldener Rahmen) auf die neue Anzahl setzen – ein Test prüft das; wer den Rahmen schon hat, behält ihn. Erst Backend deployen, dann App. Im Test-Harness ist `WIN_DROP_PERCENT` nach `sync_backend.sh` per Hand auf 100 gesetzt (jeder Liga-Sieg bringt einen Sticker), live bleibt es bei 25. `Werbevideo/fightvideo/sticker.mjs <ids>` nummeriert die Ausgabe neu ab `01_` (überschreibt also nicht, erzeugt aber falsch benannte Dateien) – WhatsApp-Originale gesichert in `Werbevideo/sticker/_sicherung_whatsapp_2026-11-04/`. Animierte für die App: Einzelbilder per ImageIO aus `animiert/*.webp` holen, auf 256 px, `img2webp -lossy -q 65 -d 100`.
- **Neuer Skin:** Eintrag in `CharacterCatalog` (Backend, Requirement TROPHIES) **und** `GameCharacter` (App, `skinOf`/`base`/`skins`); erst Backend deployen, dann App. Alte Apps zeigen statt des Skins eine Ersatzfigur. Gilt genauso für neue Figuren ([Figuren-Stufen](../systeme/figuren-stufen.md), [Figuren und 3D](figuren-3d.md)).

**Achtung:** Bei neuen Challenges und Nachrichtentypen ist es umgekehrt, erst App, dann Backend ([TestFlight](testflight.md)).
