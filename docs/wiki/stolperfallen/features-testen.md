---
titel: Features testen: Chaos-Stunde, Übungsmodus, Tag/Nacht, Push
stand: 2026-12-10
code:
  - Backend/challengrbackend/src/main/java/control/ChaosService.java
  - Backend/challengrbackend/src/main/java/control/PracticeBot.java
  - Swift/Challengr/Challengr/Logic/SkyCycle.swift
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Features testen: Chaos-Stunde, Übungsmodus, Tag/Nacht, Push

- **Chaos-Stunde testen:** Start und Regel werden aus dem Datum berechnet (keine Tabelle) – in Tests mit `ChaosService.override` festlegen. `STICKER_RAIN` bringt höchstens 10 Sticker pro Tag.
- **Übungsmodus testen:** kein zweiter Spieler nötig – Münz-Menü → „Üben“ (Hantel). Der Bot `practice-bot` zählt nirgends (Trophäen, Sticker, Aufgaben, Events, Rangliste, Suche, Verlauf bleiben unberührt) – neue Auswertungen müssen ihn ebenfalls ausschließen.
- **Tag/Nacht testen:** Debug-Builds nehmen `AUDIT_FAKE_TIME` (ISO 8601) als Uhrzeit (`SkyCycle.now()`).
- **Push testen ohne Apple-Schlüssel:** im Simulator `xcrun simctl push <UDID> at.htl.leonding.challengr.binder <datei>.json` mit `{"Simulator Target Bundle":"…","aps":{"alert":{"title":"…","body":"…"}},"kind":"GIFT"}` (App vorher in den Hintergrund). Der Server pusht nur an Spieler ohne offene Verbindung – zum Testen also die App ganz schließen. Herausforderungen verfallen nach 60 s; die Anfrage wird beim Öffnen nachgeliefert, wenn sie noch läuft.
- **Glitch nicht verraten:** Im Tester-Text steht nur „es gibt ein Geheimnis“ – wie man die geheime Figur freischaltet, wird nicht verraten (im Editor nur „???“). Nur *fertig gespielte* Übungs-Quiz-Shows zählen, Aufgeben nicht.
