---
titel: Features testen: Chaos-Stunde, Übungsmodus, Tag/Nacht, Push
stand: 2026-12-29
code:
  - Backend/challengrbackend/src/main/java/control/ChaosService.java
  - Backend/challengrbackend/src/main/java/control/PracticeBot.java
  - Swift/Challengr/Challengr/Logic/SkyCycle.swift
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Features testen: Chaos-Stunde, Übungsmodus, Tag/Nacht, Push

- **Fremde herausfordern testen:** Der Server lehnt mit „Dieser Spieler ist nicht erreichbar“ ab, wenn der andere über 400 m weg, nicht für alle sichtbar oder nicht aktiv ist (App zu und über 5 min weg), nach einer Ablehnung (10 min) und ab 20 Anfragen pro Stunde. Zum schnellen Testen die zwei Konten befreunden ([Battle-Ablauf](../systeme/battle-ablauf.md)).
- **Chaos-Stunde testen:** Seit 23.12. pausiert (`ChaosService.enabled = false`). Start und Regel werden aus dem Datum berechnet (keine Tabelle) – in Tests mit `ChaosService.override` festlegen. `STICKER_RAIN` bringt höchstens 10 Sticker pro Tag.
- **Übungsmodus testen:** kein zweiter Spieler nötig – Münz-Menü → „Üben“ (Hantel). Der Bot `practice-bot` zählt nirgends (Trophäen, Sticker, Aufgaben, Events, Rangliste, Suche, Verlauf bleiben unberührt) – neue Auswertungen müssen ihn ebenfalls ausschließen. Der Server schickt seinen Namen immer deutsch, die App übersetzt ihn anhand der Id (`PracticeBot.displayName`).
- **Tag/Nacht testen:** Debug-Builds nehmen `AUDIT_FAKE_TIME` (ISO 8601) als Uhrzeit (`SkyCycle.now()`). Mit `AUDIT_TOON_DEMO=1` dazu zeigt die App nur die Karte mit Figuren, ohne Login.
- **Android-Mitteilung ohne Firebase** (nur Debug-Build, App im Hintergrund, Mitteilungen erlaubt und Gerät für einen Spieler angemeldet, das braucht `google-services.json`):
  `adb shell am broadcast -n com.challengrapp.challengr/.push.TestPushReceiver --es kind GIFT --es title …` (Felder wie `PushService.fcmMessage`).
- **Push testen ohne Apple-Schlüssel:** im Simulator `xcrun simctl push <UDID> at.htl.leonding.challengr.binder <datei>.json` mit `{"Simulator Target Bundle":"…","aps":{"alert":{"title":"…","body":"…"}},"kind":"GIFT"}` (App vorher in den Hintergrund). Der Server pusht nur an Spieler ohne offene Verbindung – zum Testen also die App ganz schließen. Herausforderungen verfallen nach 60 s; die Anfrage wird beim Öffnen nachgeliefert, wenn sie noch läuft.
- **Glitch nicht verraten:** Im Tester-Text steht nur „es gibt ein Geheimnis“ – wie man die geheime Figur freischaltet, wird nicht verraten (im Editor nur „???“). Nur *fertig gespielte* Übungs-Quiz-Shows zählen, Aufgeben nicht.
