import SwiftUI
import Combine

// Lightweight local avatar customization (Fall B: presets only)

enum AvatarCategory: String, CaseIterable, Identifiable {
    case outfits = "Figuren"
    /// Andere Optik einer Figur (z. B. Blitzritter für Sir Brecht)
    case skins = "Skins"

    var id: String { rawValue }
    var title: String {
        switch self {
        case .outfits: return String(localized: "Figuren")
        case .skins: return String(localized: "Skins")
        }
    }
}

struct AvatarPreset: Identifiable, Hashable {
    let id: String
    let title: String
    let imageName: String
    /// Brustbild für runde Avatare (Map-Pin, Profil).
    let avatarImageName: String
    let category: AvatarCategory
    /// 3D-Figur, falls das Preset eine ist.
    var character: GameCharacter? = nil
}

/// Central place for available avatar presets.
/// Outfits sind die 3D-Figuren; ob eine Figur freigeschaltet ist, entscheidet der Server.
enum AvatarPresets {
    static let all: [AvatarPreset] = GameCharacter.allCases.map { character in
        AvatarPreset(
            id: character.rawValue,
            title: character.displayName,
            imageName: character.imageName,
            avatarImageName: character.avatarImageName,
            category: character.isSkin ? .skins : .outfits,
            character: character
        )
    }

    static func presets(for category: AvatarCategory) -> [AvatarPreset] {
        all.filter { $0.category == category }
    }

    static func preset(withId id: String) -> AvatarPreset? {
        all.first { $0.id == id }
    }

    static let defaultPresetId = GameCharacter.own.rawValue

    /// Persisted preset; falls back to the default (e.g. for old 2D preset ids).
    static func persistedPreset() -> AvatarPreset {
        let id = UserDefaults.standard.string(forKey: AvatarCustomizationStore.presetKey)
            ?? defaultPresetId
        return preset(withId: id) ?? preset(withId: defaultPresetId)!
    }

    /// Reads the persisted preset id and returns its `imageName`.
    /// Useful in views where we don't want to own an `ObservableObject`.
    static func persistedImageName() -> String {
        persistedPreset().imageName
    }

    /// Brustbild des gespeicherten Presets (für runde Avatare).
    static func persistedAvatarImageName() -> String {
        persistedPreset().avatarImageName
    }
}

/// Bewusst `nonisolated`: mit der Projekt-Einstellung "Default Actor Isolation = MainActor"
/// lief das Freigeben sonst über einen Back-Deploy-Shim, der abstürzte (malloc-Fehler im deinit).
nonisolated final class AvatarCustomizationStore: ObservableObject {
    static let presetKey = "avatarPresetId"

    /// Freischalt-Stand pro Figur (vom Server). Leer = noch nicht geladen.
    @Published var unlocks: [String: CharacterUnlockDTO] = [:]
    @Published var errorMessage: String? = nil
    @Published var isSaving = false

    private var storedPresetId: String {
        get {
            UserDefaults.standard.string(forKey: Self.presetKey) ?? AvatarPresets.defaultPresetId
        }
        set {
            UserDefaults.standard.set(newValue, forKey: Self.presetKey)
        }
    }

    @Published var selectedPresetId: String

    init() {
        // Don't access `storedPresetId` (computed) before `selectedPresetId` is initialized.
        let initial = UserDefaults.standard.string(forKey: Self.presetKey) ?? AvatarPresets.defaultPresetId
        self.selectedPresetId = initial
    }

    var selectedPreset: AvatarPreset {
        AvatarPresets.preset(withId: selectedPresetId)
            ?? AvatarPresets.preset(withId: AvatarPresets.defaultPresetId)!
    }

    func load() {
        selectedPresetId = storedPresetId
    }

    func save() {
        storedPresetId = selectedPresetId
    }

    /// Ist die Figur wählbar? Ohne Serverdaten gelten nur die Start-Figuren als frei.
    func isUnlocked(_ character: GameCharacter) -> Bool {
        unlocks[character.rawValue]?.unlocked ?? (character.requirement == .none)
    }

    /// Figuren-Stufe (1, wenn unbekannt)
    func level(_ character: GameCharacter) -> Int {
        unlocks[character.rawValue]?.level ?? 1
    }

    /// "4/6 Siege bis Stufe 4", "Höchste Stufe" – nil ohne Daten vom Server
    func levelProgressText(_ character: GameCharacter) -> String? {
        guard let u = unlocks[character.rawValue], let level = u.level, let wins = u.levelWins, let next = u.nextLevelWins else { return nil }
        return next < 0 ? String(localized: "Höchste Stufe") : String(localized: "\(wins)/\(next) Liga-Siege bis Stufe \(level + 1)")
    }

    /// "1/3 Siege", "2/5 Check-ins" … für gesperrte Figuren.
    func progressText(_ character: GameCharacter) -> String {
        character.requirement.text(progress: unlocks[character.rawValue]?.progress ?? 0)
    }

    @MainActor
    func loadUnlocks(playerId: String, service: CharacterService = CharacterService()) async {
        guard !playerId.isEmpty, let list = try? await service.loadCharacters(playerId: playerId) else { return }
        unlocks = Dictionary(uniqueKeysWithValues: list.map { ($0.id, $0) })
    }

    /// Speichert die Wahl am Server und erst bei Erfolg lokal.
    @MainActor
    func saveToServer(playerId: String, service: CharacterService = CharacterService()) async -> Bool {
        guard let character = selectedPreset.character else { save(); return true }
        isSaving = true
        defer { isSaving = false }
        do {
            if !playerId.isEmpty {
                try await service.selectCharacter(playerId: playerId, character: character)
            }
            save()
            errorMessage = nil
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }
}
