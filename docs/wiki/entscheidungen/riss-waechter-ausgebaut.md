---
titel: Riss-Wächter ausgebaut
stand: 2026-12-10
code: []
quellen: [Commit ce6948b, Branch backup/riss-waechter, Tag riss-waechter-letzter-stand, docs/projekt/CHRONIK.md]
---

# Riss-Wächter ausgebaut (02.12.)

Der Co-op-Boss Riss-Wächter ist seit 02.12. wieder ausgebaut (`ce6948b`). Code, Kristall-Ragnar, Dashboard-Seite, Regeln und die
Stolperfallen dazu (Boss mit Gelenken neu bauen, live testen) liegen im Branch `backup/riss-waechter` bzw. Tag `riss-waechter-letzter-stand`
(`git show riss-waechter-letzter-stand:docs/STOLPERFALLEN.md`).
In der Live-DB bleiben die Spalten `player.rift_shards` und `custom_spot.expires_at` (alte Riss-Checkpoints zählen nach Ablauf nicht mehr).
`node scripts/pruefen.mjs` meldet Reste im Code. Wie er gebaut war: `docs/projekt/CHRONIK.md` (13.–15.11.).
