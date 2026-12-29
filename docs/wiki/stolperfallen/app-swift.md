---
titel: Stolperfallen: App, Swift und Karte
stand: 2026-12-29 20:32
code:
  - Swift/Challengr/Challengr/Logic/QuizShow.swift
  - Swift/Challengr/Challengr/Logic/ServerText.swift
  - scripts/pruefen.mjs
  - Swift/Challengr/Challengr/Views/MapView.swift
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: App, Swift und Karte

- **Englisch – Text im Katalog, aber trotzdem deutsch:** Eigene Bausteine (`GamePrimaryButton(title:)`, `GameStatTile`, `ChallengeIntro` …) nehmen `String`, nicht `LocalizedStringKey`. Ein Literal dort, nach `return` in `var title: String`, in Tupeln, Closures, nach `??` oder in `Text(frei ? name : "???")` wird nicht übersetzt → `String(localized:)` drumherum. `node scripts/pruefen.mjs englisch` findet solche Stellen. Was bewusst deutsch bleibt: [Entscheidung Englisch](../entscheidungen/englisch.md).
- **Challenge-Erklärung (`ChallengeIntroGate`):** zwei getrennte Timer (Auto-Start / Countdown) – ein gemeinsamer Timer ließ „Bereit machen“ hängen (Build `2610241107`).
- **Eigene Klassen brauchen `nonisolated deinit {}`** (oder gleich `nonisolated final class`): Mit Default Actor Isolation = MainActor läuft das Freigeben sonst über den Back-Deploy-Shim von Swift 6.2 und stürzt ab (malloc: „pointer being freed was not allocated“), sobald kein Swift-Task läuft. Seit 29.12. haben es alle Klassen außer reinen Singletons; `DeinitTests` stellt den Absturz nach, neue Klassen dort eintragen.
- Spalten in `battle` heißen ohne Unterstrich (`bountybonus`, `winnerlevelup`), siehe [Backend](backend.md).

## Karte

- **Karte:** `interactionModes [.rotate, .zoom]` + Zurückspringen auf den Spieler (`recenter`). `MapCameraBounds` nicht mit
  gleichem Min/Max setzen – dann landet der Spieler am Bildschirmrand.
- **`InfoPlist.xcstrings`:** Deutsche Texte mit Status „new“ landen nicht in `de.lproj`. Im deutschen Standort-Dialog stand deshalb der englische Text (gesehen im Simulator, behoben `b9424a7`). Neue Berechtigungstexte auf „translated“ setzen.
