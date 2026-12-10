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

            Text("CHARAKTER")
                .font(.system(size: 18, weight: .black, design: .rounded))
                .tracking(2)
                .frame(maxWidth: .infinity)
                .overlay(alignment: .trailing) {
                    Button { showStory = true } label: {
                        Label("STORY", systemImage: "book.fill")
                            .font(.system(size: 12, weight: .black, design: .rounded))
                            .foregroundStyle(.challengrYellow)
                    }
                    .buttonStyle(.plain)
                    .padding(.trailing, 20)
                    .accessibilityLabel("Geschichte: \(ChallengrStory.title)")
                }

            // Preview
            ZStack {
                RoundedRectangle(cornerRadius: 24, style: .continuous)
                    .fill(RadialGradient(colors: [Color.challengrYellow.opacity(0.35), GameStyle.panelFill],
                                         center: .top, startRadius: 10, endRadius: 260))
                RoundedRectangle(cornerRadius: 24, style: .continuous)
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
            .frame(height: 260)
            .padding(.horizontal, 20)

            if let character = store.selectedPreset.character {
                levelLine(character)
                HStack(spacing: 10) {
                    Text(character.tagline.uppercased())
                        .font(.system(size: 11, weight: .black, design: .rounded))
                        .tracking(1.2)
                        .foregroundStyle(Color.secondary)
                    Button { storyCharacter = character } label: {
                        Label("STECKBRIEF", systemImage: "person.text.rectangle")
                            .font(.system(size: 11, weight: .black, design: .rounded))
                            .tracking(1)
                            .foregroundStyle(.challengrYellow)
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
                        .font(.system(size: 12, weight: .medium, design: .rounded))
                        .foregroundStyle(Color.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 28)
                        .padding(.vertical, 10)
                }
            }
            }

            if let error = store.errorMessage {
                Text(error)
                    .font(.footnote)
                    .foregroundColor(.red)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 20)
            }

            // Actions
            HStack(spacing: 12) {
                Button {
                    store.load()
                    dismiss()
                } label: {
                    Text("ABBRECHEN")
                        .font(.system(size: 15, weight: .black, design: .rounded))
                        .tracking(1)
                        .foregroundColor(.secondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(
                            RoundedRectangle(cornerRadius: 18, style: .continuous)
                                .fill(Color(.secondarySystemBackground))
                        )
                }
                .buttonStyle(.plain)

                GamePrimaryButton(title: store.isSaving ? "…" : String(localized: "Speichern"), color: .challengrGreen) {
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
                    .font(.system(size: 12, weight: .black, design: .rounded))
                    .tracking(1)
                    .foregroundStyle(tier == .none ? Color.white : tier.color)
            }
            if let progress = store.levelProgressText(character) {
                Text(progress)
                    .font(.system(size: 11, weight: .semibold, design: .rounded))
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
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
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
                                .font(.system(size: 22, weight: .bold))
                            Text(store.progressText(character))
                                .font(.system(size: 11, weight: .black, design: .rounded))
                        }
                        .foregroundColor(.white)
                        .padding(8)
                        .background(Capsule().fill(Color.black.opacity(0.65)))
                    }
                }
                .frame(height: 120)
                .overlay(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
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
                            .font(.system(size: 9, weight: .black, design: .rounded))
                            .foregroundColor(.black)
                            .padding(.horizontal, 7).padding(.vertical, 3)
                            .background(Capsule().fill(Color.challengrYellow))
                            .padding(8)
                    }
                }
                .shadow(color: .black.opacity(0.10), radius: 10, x: 0, y: 6)

                // Geheime Figur: nicht einmal der Name wird verraten
                Text(locked && preset.character?.requirement == .secret ? "???" : preset.title.uppercased())
                    .font(.system(size: 12, weight: .black, design: .rounded))
                    .tracking(1)
                    .foregroundColor(.secondary)
            }
            .padding(8)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(locked ? String(localized: "\(preset.title), gesperrt, \(preset.character.map(store.progressText) ?? "")") : preset.title)
    }
}
