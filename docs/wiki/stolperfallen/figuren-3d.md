---
titel: Stolperfallen: Figuren und 3D
stand: 2026-12-10 14:50
code:
  - Backend/challengrbackend/src/main/java/control/CharacterCatalog.java
  - Swift/Challengr/Challengr/Logic/GameCharacter.swift
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: Figuren und 3D

- **3D:** keine eigenen SceneKit-Shader (Magenta auf echten Geräten); nur ein 3D-Fenster gleichzeitig (`CharacterRenderGate`).
- **Neue Figur oder Skin veröffentlichen:** **erst Backend deployen, dann App hochladen** (Backend lehnt unbekannte Figuren-Ids mit 400 ab; alte Apps zeigen statt einer neuen Figur eine Ersatzfigur). Das ist umgekehrt wie bei neuen Challenges und Nachrichtentypen (erst App, dann Backend, siehe [TestFlight](../stolperfallen/testflight.md)). Einträge in Backend und App: [Sticker und Skins](sticker-skins.md), ganzer Ablauf: Agent `figuren-pipeline`.
- **Figuren ändern:** Quelle ist `Character3D/pipeline/char/preview/upgrade.js`, exportiert von `char/export.html` (Reihenfolge = roster + starter, danach SKINS). Nach jeder Änderung Prüfblatt mit `char/review.mjs` (mehrere Winkel) bzw. `char/compare.mjs` (alt gegen neu) ansehen. `Character3D` ist **kein git-Repo** – vor größeren Änderungen selbst sichern (zuletzt `Character3D/_backup_char_2611071`). Karten-Sprites hoher Figuren (Merlo, Hayato) mit der H=400-Variante von `render_map` rendern und oben zuschneiden – die App erlaubt höchstens 265 px.
- **Skins aus Spielerfolgen (08.11.):** Requirement `BOUNTIES` (Kopfgeldjäger, 5 kassierte Kopfgelder) und `SECRET` (Glitch) in `CharacterCatalog`. Export-Index in der `SKINS`-Liste von `upgrade.js`: 10 Blitzritter, 11 Kopfgeldjäger, 12 Glitch, 13 Riss-Wächter, 14 Kristall-Ragnar. Der Boss-Sprite ist mit einer Kopie von `render_map` gerendert (W 384, H 480, Sheet 6144×377), die Pipeline-Datei selbst blieb unverändert.
- **Riss-Wächter (Co-op-Boss) ausgebaut (02.12.):** Code, Kristall-Ragnar, Dashboard-Seite, Regeln und die Stolperfallen dazu (Boss mit Gelenken neu bauen, live testen) liegen im Branch `backup/riss-waechter` bzw. Tag `riss-waechter-letzter-stand` (`git show riss-waechter-letzter-stand:docs/STOLPERFALLEN.md`). In der Live-DB bleiben die Spalte `player.rift_shards` und `custom_spot.expires_at` (alte Riss-Checkpoints zählen nach Ablauf nicht mehr).
