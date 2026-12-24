---
titel: Stolperfallen: App, Swift und Karte
stand: 2026-12-24 02:40
code:
  - Swift/Challengr/Challengr/Logic/QuizShow.swift
  - Swift/Challengr/Challengr/Logic/ServerText.swift
  - scripts/pruefen.mjs
  - Swift/Challengr/Challengr/Views/MapView.swift
quellen: [git log -- docs/STOLPERFALLEN.md, docs/projekt/CHRONIK.md]
---

# Stolperfallen: App, Swift und Karte

- **Englisch – Text im Katalog, aber trotzdem deutsch:** Eigene Bausteine (`GamePrimaryButton(title:)`, `GameStatTile`, `ChallengeIntro` …) nehmen `String`, nicht `LocalizedStringKey`. Ein Literal dort, nach `return` in `var title: String`, in Tupeln, Closures, nach `??` oder in `Text(frei ? name : "???")` wird nicht übersetzt → `String(localized:)` drumherum. `node scripts/pruefen.mjs englisch` findet solche Stellen. Was bewusst deutsch bleibt: [Entscheidung Englisch](../entscheidungen/englisch.md).
- **Challenge-Erklärung (`ChallengeIntroGate`):** zwei getrennte Timer (Auto-Start / Bereit-Countdown) – ein gemeinsamer Timer ließ „Bereit machen“ hängen (Build `2610241107`).
- **Neue `ObservableObject`-Klassen immer `nonisolated final class`** (Default Actor Isolation = MainActor, sonst malloc-Absturz im Back-Deploy-Shim beim Freigeben, z. B. in Tests) – siehe `AvatarCustomizationStore`, `QuizShowModel`, `QuizStudio`, `AuthSession`; beim Feature-Paket betraf es auch `BossFightModel` und `BossShakeCounter`.
- Spalten in `battle` heißen ohne Unterstrich (`bountybonus`, `winnerlevelup`), siehe [Backend](backend.md).

## Karte

- **Karte:** `interactionModes [.rotate, .zoom]` + Zurückspringen auf den Spieler (`recenter`). `MapCameraBounds` nicht mit
  gleichem Min/Max setzen – dann landet der Spieler am Bildschirmrand.
- **`InfoPlist.xcstrings`:** Deutsche Texte mit Status „new“ landen nicht in `de.lproj`. Im deutschen Standort-Dialog stand deshalb der englische Text (gesehen im Simulator, behoben `b9424a7`). Neue Berechtigungstexte auf „translated“ setzen.
