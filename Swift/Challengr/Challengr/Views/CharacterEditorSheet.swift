import SwiftUI

struct CharacterEditorSheet: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var store: AvatarCustomizationStore
    /// Für das Speichern am Server und den Freischalt-Stand.
    var playerId: String = ""
    /// Gerade freigeschaltete Figur (Tipp auf das Pop-up): gleich ausgewählt und ins Bild gescrollt.
    var highlight: GameCharacter? = nil

    @State private var selectedCategory: AvatarCategory = .outfits
    @State private var detent: PresentationDetent = .large
    @State private var showStory = false
    @State private var storyCharacter: GameCharacter?

    private let columns = [
        GridItem(.flexible(), spacing: 12),
        GridItem(.flexible(), spacing: 12)
    ]

    var body: some View {
        VStack(spacing: 16) {
            Capsule()
                .fill(Color.secondary.opacity(0.35))
                .frame(width: 44, height: 5)
                .padding(.top, 10)

            Text("FIGUR")
                .gameFont(.title, .black)
                .tracking(2)
                .frame(maxWidth: .infinity)
                .overlay(alignment: .trailing) {
                    Button { showStory = true } label: {
                        Label("STORY", systemImage: "book.fill")
                    }
                    .buttonStyle(GameButtonStyle(color: .challengrYellow, size: .small, quiet: true))
                    .padding(.trailing, 20)
                    .accessibilityLabel("Geschichte: \(ChallengrStory.title)")
                }

            // Preview
            ZStack {
                RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous)
                    .fill(RadialGradient(colors: [Color.challengrYellow.opacity(0.35), GameStyle.panelFill],
                                         center: .top, startRadius: 10, endRadius: 260))
                RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous)
                    .stroke(GameStyle.panelStroke, lineWidth: 1)

                if let character = store.selectedPreset.character {
                    Character3DView(character: character, allowsDragRotation: true)
                        .padding(.vertical, 8)
                        .accessibilityLabel(character.displayName)
                        .accessibilityHint("Zum Drehen wischen")
                } else {
                    Image(store.selectedPreset.imageName)
                        .resizable()
                        .scaledToFit()
                        .padding(18)
                }
            }
            .frame(height: GameScreen.isSmall ? 170 : 260)
            .padding(.horizontal, 20)

            if let character = store.selectedPreset.character {
                levelLine(character)
                HStack(spacing: 10) {
                    Text(character.tagline.uppercased())
                        .gameFont(.caption, .black)
                        .tracking(1.2)
                        .foregroundStyle(Color.secondary)
                    Button { storyCharacter = character } label: {
                        Label("STECKBRIEF", systemImage: "person.text.rectangle")
                            .gameFont(.caption, .black)
                            .tracking(1)
                            .foregroundStyle(.challengrYellow)
                            // größere Tippfläche, ohne die Zeile höher zu machen
                            .padding(14)
                            .contentShape(Rectangle())
                            .padding(-14)
                    }
                    .buttonStyle(.plain)
                }
            }

            // Category picker
            Picker("Kategorie", selection: $selectedCategory) {
                ForEach(AvatarCategory.allCases) { cat in
                    Text(cat.title).tag(cat)
                }
            }
            .pickerStyle(.segmented)
            .padding(.horizontal, 20)

            // Items grid
            ScrollViewReader { proxy in
            ScrollView {
                if selectedCategory == .outfits {
                    LazyVGrid(columns: columns, spacing: 12) {
                        ForEach(AvatarPresets.presets(for: .outfits)) { preset in
                            presetTile(preset)
                                .id(preset.id)
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 10)
                    .padding(.bottom, 10)
                    .task {
                        guard let highlight else { return }
                        try? await Task.sleep(for: .milliseconds(350))
                        withAnimation { proxy.scrollTo(highlight.rawValue, anchor: .center) }
                    }
                } else {
                    LazyVGrid(columns: columns, spacing: 12) {
                        ForEach(AvatarPresets.presets(for: .skins)) { preset in
                            presetTile(preset)
                                .id(preset.id)
                        }
                    }
                    .padding(.horizontal, 20)
                    .padding(.top, 10)

                    Text("Skins sind andere Looks einer Figur – selten und schwer zu bekommen. Weitere kommen bald.")
                        .gameFont(.small, .medium)
                        .foregroundStyle(Color.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 28)
                        .padding(.vertical, 10)
                }
            }
            }

            if let error = store.errorMessage {
                Text(error)
                    .gameFont(.small, .medium)
                    .foregroundColor(.red)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 20)
            }

            // Actions
            HStack(spacing: 12) {
                GamePrimaryButton(title: String(localized: "ABBRECHEN"), color: .white.opacity(0.4), quiet: true) {
                    store.load()
                    dismiss()
                }

                GamePrimaryButton(title: String(localized: "Speichern"), isLoading: store.isSaving) {
                    Task {
                        if await store.saveToServer(playerId: playerId) { dismiss() }
                    }
                }
                .disabled(store.isSaving)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 14)
        }
        .onAppear {
            // Always start in Outfits so the user sees their character immediately.
            selectedCategory = highlight?.isSkin == true ? .skins : .outfits
            store.load()
            if let highlight { store.selectedPresetId = highlight.rawValue }
            store.errorMessage = nil
        }
        .task { await store.loadUnlocks(playerId: playerId) }
        .sheet(isPresented: $showStory) {
            StoryView(isUnlocked: store.isUnlocked, lockedHint: store.progressText)
        }
        .sheet(item: $storyCharacter) { CharacterStoryView(character: $0) }
        .presentationDetents([.medium, .large], selection: $detent)
        .presentationDragIndicator(.visible)
        .background(GameStyle.background.ignoresSafeArea())
        .environment(\.colorScheme, .dark)
    }

    /// "STUFE 6 · SILBER-AURA" und Fortschritt bis zur nächsten Stufe
    private func levelLine(_ character: GameCharacter) -> some View {
        let level = store.level(character), tier = CharacterLevel.tier(level)
        return VStack(spacing: 3) {
            HStack(spacing: 6) {
                LevelPlate(level: level)
                Text("STUFE \(level)\(tier == .none ? "" : " · " + tier.name.uppercased())")
                    .gameFont(.small, .black)
                    .tracking(1)
                    .foregroundStyle(tier == .none ? Color.white : tier.color)
            }
            if let progress = store.levelProgressText(character) {
                Text(progress)
                    .gameFont(.caption, .semibold)
                    .foregroundStyle(Color.secondary)
            }
        }
        .accessibilityElement(children: .combine)
    }

    private func presetTile(_ preset: AvatarPreset) -> some View {
        let isSelected = store.selectedPresetId == preset.id
        let locked = preset.character.map { !store.isUnlocked($0) } ?? false

        return Button {
            // Gesperrte Figuren nicht wählbar (ohne .disabled, damit das Schloss gut lesbar bleibt)
            guard !locked else { return }
            store.selectedPresetId = preset.id
        } label: {
            VStack(spacing: 10) {
                ZStack {
                    RoundedRectangle(cornerRadius: GameRadius.medium, style: .continuous)
                        .fill(GameStyle.panelFill)

                    Image(preset.imageName)
                        .resizable()
                        .scaledToFit()
                        .padding(12)
                        // Gesperrte Figuren als Silhouette
                        .colorMultiply(locked ? .black : .white)
                        .opacity(locked ? 0.55 : 1)

                    if locked, let character = preset.character {
                        VStack(spacing: 4) {
                            Image(systemName: "lock.fill")
                                .gameFont(.screenTitle, .bold)
                            Text(store.progressText(character))
                                .gameFont(.caption, .black)
                        }
                        .foregroundColor(.white)
                        .padding(8)
                        .background(Capsule().fill(Color.black.opacity(0.65)))
                    }
                }
                .frame(height: 120)
                .overlay(
                    RoundedRectangle(cornerRadius: GameRadius.medium, style: .continuous)
                        .stroke(isSelected ? Color.challengrYellow : Color.black.opacity(0.06), lineWidth: isSelected ? 3 : 1)
                )
                .overlay(alignment: .bottomTrailing) {
                    if let c = preset.character, !locked, store.level(c) > 1 {
                        LevelPlate(level: store.level(c)).padding(8)
                    }
                }
                .overlay(alignment: .topLeading) {
                    if preset.character?.isSkin == true {
                        Label("LEGENDÄR", systemImage: "bolt.fill")
                            .gameFont(.caption, .black)
                            .foregroundColor(.black)
                            .padding(.horizontal, 7).padding(.vertical, 3)
                            .background(Capsule().fill(Color.challengrYellow))
                            .padding(8)
                    }
                }
                .shadow(color: .black.opacity(0.10), radius: 10, x: 0, y: 6)

                // Geheime Figur: nicht einmal der Name wird verraten
                Text(locked && preset.character?.requirement == .secret ? "???" : preset.title.uppercased())
                    .gameFont(.small, .black)
                    .tracking(1)
                    .foregroundColor(.secondary)
            }
            .padding(8)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(locked ? String(localized: "\(preset.title), gesperrt, \(preset.character.map(store.progressText) ?? "")") : preset.title)
    }
}
