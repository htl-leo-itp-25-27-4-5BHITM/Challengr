import SwiftUI

/// Die drei Stufen zum Antippen. Ohne Vorauswahl: `selection` ist nil, bis der Spieler selbst wählt.
struct VisibilityChooser: View {
    @Binding var selection: MapVisibility?

    var body: some View {
        VStack(spacing: 12) {
            ForEach(MapVisibility.allCases) { option in
                let isSelected = selection == option
                Button {
                    SoundManager.shared.play(.click)
                    selection = option
                } label: {
                    HStack(spacing: 14) {
                        Image(systemName: option.icon)
                            .font(.system(size: 20, weight: .bold))
                            .foregroundColor(.challengrYellow)
                            .frame(width: 34)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(option.title)
                                .font(.system(size: 17, weight: .black, design: .rounded))
                                .foregroundColor(.white)
                            Text(option.explanation)
                                .font(.system(size: 13, weight: .medium, design: .rounded))
                                .foregroundColor(.white.opacity(0.75))
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        Spacer(minLength: 0)
                        Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                            .font(.system(size: 22, weight: .bold))
                            .foregroundColor(isSelected ? .challengrYellow : .white.opacity(0.35))
                    }
                    .multilineTextAlignment(.leading)
                    .padding(14)
                    .background(RoundedRectangle(cornerRadius: 16).fill(Color.white.opacity(isSelected ? 0.16 : 0.08)))
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(isSelected ? Color.challengrYellow : .clear, lineWidth: 2))
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("visibility-\(option.rawValue)")
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
    }
}

/// Überschrift, Erklärung und Auswahl – im Onboarding und als einmalige Frage gleich.
struct VisibilityPage: View {
    @Binding var selection: MapVisibility?

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                Image(systemName: "eye.fill")
                    .font(.system(size: 44, weight: .bold))
                    .foregroundColor(.challengrYellow)
                    .padding(.top, 24)
                Text("Wer darf dich auf der Karte sehen?")
                    .font(.system(size: 22, weight: .black, design: .rounded))
                    .multilineTextAlignment(.center)
                    .foregroundColor(.white)
                Text("Immer nur, wer höchstens 300 m entfernt ist – und nur ungefähr (ca. 100 m), nie metergenau.")
                    .font(.system(size: 14, weight: .medium, design: .rounded))
                    .multilineTextAlignment(.center)
                    .foregroundColor(.white.opacity(0.8))
                    .fixedSize(horizontal: false, vertical: true)
                VisibilityChooser(selection: $selection)
                Text("Du kannst das jederzeit in den Einstellungen ändern.")
                    .font(.system(size: 13, weight: .medium, design: .rounded))
                    .foregroundColor(.white.opacity(0.65))
            }
            .padding(.horizontal, 28)
            .padding(.bottom, 40)
        }
    }
}

/// Fehler beim Speichern. Steht direkt über dem Knopf, im Scrollbereich sähe man ihn auf kleinen iPhones nicht.
struct VisibilityErrorText: View {
    let text: String

    var body: some View {
        Text(text)
            .font(.system(size: 14, weight: .bold, design: .rounded))
            .foregroundColor(.challengrYellow)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 28)
            .padding(.vertical, 10)
            .accessibilityIdentifier("visibility-error")
    }
}

/// Einmalige Frage an bestehende Spieler. Bis zur Antwort gilt ihre bisherige Einstellung.
struct VisibilityQuestionView: View {
    let playerId: String
    let onFinish: () -> Void

    /// Nur für UI-Tests: Startargument „-skipVisibilityQuestion YES“, sonst liegt die Frage über der Karte
    static var isSkipped: Bool {
        #if DEBUG
        UserDefaults.standard.bool(forKey: "skipVisibilityQuestion")
        #else
        false
        #endif
    }

    @State private var selection: MapVisibility?
    @State private var isSaving = false
    @State private var errorText: String?

    var body: some View {
        ZStack {
            GameStyle.background.ignoresSafeArea()
            VStack(spacing: 0) {
                VisibilityPage(selection: $selection)
                if let errorText { VisibilityErrorText(text: errorText) }
                GamePrimaryButton(title: String(localized: "Speichern"), color: .challengrYellow) { save() }
                    // Ohne .disabled: das dunkelt noch einmal ab, dann ist der Text nicht lesbar. save() prüft selbst.
                    .opacity(selection == nil || isSaving ? 0.55 : 1)
                    .padding(.horizontal, 28)
                    .padding(.bottom, 24)
            }
        }
    }

    private func save() {
        guard let selection, !isSaving else { return }
        isSaving = true
        errorText = nil
        Task {
            do {
                _ = try await PlayerLocationService().setVisibility(id: playerId, selection)
                onFinish()
            } catch {
                errorText = String(localized: "Konnte nicht gespeichert werden – bitte nochmal versuchen.")
            }
            isSaving = false
        }
    }
}

#Preview {
    VisibilityQuestionView(playerId: "", onFinish: {})
}
