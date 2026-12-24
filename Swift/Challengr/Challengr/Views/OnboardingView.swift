import SwiftUI

struct OnboardingStep {
    enum Scene { case map, battle, trophyRoad }
    let scene: Scene
    let title: String
    let text: String
}

/// Shown once after the very first login so new players understand the core
/// loop (find someone nearby -> send a challenge -> earn points -> spend them
/// in the shop) before they're dropped onto an empty-looking map.
struct OnboardingView: View {
    let playerId: String
    let onFinish: () -> Void

    @State private var pageIndex = 0

    private let steps: [OnboardingStep] = [
        OnboardingStep(
            scene: .map,
            title: String(localized: "Finde Spieler in deiner Nähe"),
            text: String(localized: "Auf der Karte siehst du Spieler in deiner Umgebung. Tippe auf einen Spieler, um ihm ein Emote zu schicken oder ihn herauszufordern.")
        ),
        OnboardingStep(
            scene: .battle,
            title: String(localized: "Liga oder Friendly"),
            text: String(localized: "In der Liga spielst du um Trophäen – als Quiz-Show oder als Real-Life-Challenge, die dein iPhone misst. Im Friendly wählst du die Challenge selbst, und es geht um nichts.")
        ),
        OnboardingStep(
            scene: .trophyRoad,
            title: String(localized: "Trophäen & Trophy Road"),
            text: String(localized: "Siege in der Liga bringen Trophäen und lassen dich auf der Trophy Road aufsteigen. Mit neuen Rängen schaltest du neue Figuren frei.")
        )
    ]

    /// Die letzten zwei Seiten kann man nicht überspringen: Datenschutz + Alter, dann die Sichtbarkeit
    private var privacyIndex: Int { steps.count }
    private var visibilityIndex: Int { steps.count + 1 }
    @State private var ageConfirmed = false
    @State private var visibility: MapVisibility?
    @State private var isSaving = false
    @State private var saveError: String?

    private var canContinue: Bool {
        switch pageIndex {
        case privacyIndex: ageConfirmed
        case visibilityIndex: visibility != nil && !isSaving
        default: true
        }
    }

    var body: some View {
        ZStack {
            EntryBackground()

            VStack(spacing: 0) {
                HStack {
                    Spacer()
                    // Überspringen führt zum Datenschutz-Schritt – der muss bestätigt werden
                    Button { withAnimation { pageIndex = privacyIndex } } label: {
                        Text("ÜBERSPRINGEN")
                            .gameFont(.small, .bold)
                            .tracking(1)
                            .foregroundColor(GameStyle.secondaryText)
                    }
                    .opacity(pageIndex >= privacyIndex ? 0 : 1)
                    .disabled(pageIndex >= privacyIndex)
                }
                .padding(.horizontal, 20)
                .padding(.top, 16)

                TabView(selection: $pageIndex) {
                    ForEach(steps.indices, id: \.self) { idx in
                        stepView(steps[idx], isActive: idx == pageIndex).padding(.bottom, 48).tag(idx)
                    }
                    // Unten Platz lassen, sonst liegen die Seitenpunkte auf kleinen iPhones über dem Text
                    privacyView.padding(.bottom, 48).tag(privacyIndex)
                    VisibilityPage(selection: $visibility).padding(.bottom, 48).tag(visibilityIndex)
                }
                .tabViewStyle(.page(indexDisplayMode: .always))
                .indexViewStyle(.page(backgroundDisplayMode: .always))

                if pageIndex == visibilityIndex, let saveError { VisibilityErrorText(text: saveError) }

                GamePrimaryButton(
                    title: pageIndex == visibilityIndex ? String(localized: "Los geht's") : String(localized: "Weiter"),
                    color: .challengrYellow
                ) {
                    guard canContinue else { return }
                    if pageIndex == visibilityIndex {
                        finish()
                    } else {
                        withAnimation(.easeInOut(duration: 0.25)) {
                            pageIndex += 1
                        }
                    }
                }
                .opacity(canContinue ? 1 : 0.45)
                .padding(.horizontal, 28)
                .padding(.bottom, 40)
            }
        }
    }

    private func stepView(_ step: OnboardingStep, isActive: Bool) -> some View {
        VStack(spacing: 12) {
            // Die Bühne nimmt den Platz, den der Text übrig lässt
            stage(step.scene, isActive: isActive)
                .padding(.top, 8)
                .padding(.bottom, 12)

            Text(step.title)
                .gameFont(.screenTitle, .black)
                .multilineTextAlignment(.center)
                .foregroundColor(.white)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 24)

            Text(step.text)
                .gameFont(.body, .medium)
                .multilineTextAlignment(.center)
                .foregroundColor(.white.opacity(0.8))
                .fixedSize(horizontal: false, vertical: true)
                .padding(.horizontal, 28)
        }
        .padding(.bottom, GameScreen.isSmall ? 0 : 24)
    }

    @ViewBuilder
    private func stage(_ scene: OnboardingStep.Scene, isActive: Bool) -> some View {
        switch scene {
        case .map:
            HeroStage(figures: [
                HeroFigure(character: .maedchen, x: 0.2, scale: 0.46, lift: 0.18, marker: "mappin"),
                HeroFigure(character: .kai, x: 0.8, scale: 0.46, lift: 0.18, marker: "mappin"),
                HeroFigure(character: .junge, x: 0.5, scale: 0.8, is3D: true),
            ], isActive: isActive) { HeroRadar(isActive: isActive) }
        case .battle:
            HeroStage(figures: [
                HeroFigure(character: .junge, facing: .right, x: 0.25, scale: 0.8, is3D: true),
                HeroFigure(character: .ragnar, facing: .left, x: 0.75, scale: 0.8, is3D: true),
            ], isActive: isActive, badge: "bolt.fill") { HeroGlow() }
        case .trophyRoad:
            TrophyStepsStage(isActive: isActive)
        }
    }

    /// B3: wer den Standort sieht, Link zur Datenschutzerklärung, Mindestalter 14
    private var privacyView: some View {
        VStack(spacing: 8) {
            HintedScrollView {
                VStack(alignment: .leading, spacing: GameScreen.isSmall ? 10 : 16) {
                    // Am kleinen iPhone läge sonst der Link zur Datenschutzerklärung unter dem Schalter
                    if !GameScreen.isSmall {
                        Image(systemName: "lock.shield.fill")
                            .font(.system(size: 44, weight: .bold))
                            .foregroundColor(.challengrYellow)
                            .frame(maxWidth: .infinity)
                            .padding(.top, 24)
                    }

                    Text("Dein Standort & deine Daten")
                        .gameFont(.screenTitle, .black)
                        .multilineTextAlignment(.center)
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)

                    privacyPoint("location.circle.fill", String(localized: "Andere sehen dich nur, wenn sie höchstens 300 m entfernt sind – und nur ungefähr (ca. 100 m), nie metergenau."))
                    privacyPoint("eye.slash.fill", String(localized: "Wer dich sieht, entscheidest du gleich selbst. Spieler kannst du jederzeit blockieren oder melden."))
                    privacyPoint("camera.fill", String(localized: "Kamera und Mikrofon werten nur auf deinem iPhone aus – nichts wird aufgenommen oder hochgeladen."))
                    privacyPoint("trash.fill", String(localized: "Du kannst dein Konto jederzeit in den Einstellungen löschen."))
                }
                .padding(.horizontal, 28)
                .padding(.bottom, 16)
            }

            // Fest unten: auf kleinen iPhones sah man sonst nur ein graues „Weiter“ und nicht, was fehlt.
            // Der Link steht mit drin, bei großer Schrift wäre er sonst nur per Scrollen zu finden.
            VStack(alignment: .leading, spacing: 4) {
                Link(destination: BackendConfig.privacyPolicyURL) {
                    Label("Datenschutzerklärung lesen", systemImage: "doc.text.fill")
                        .gameFont(.body, .bold)
                        .foregroundColor(.challengrYellow)
                        .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                        .contentShape(Rectangle())
                }
                Toggle(isOn: $ageConfirmed) {
                    Text("Ich bin mindestens 14 Jahre alt.")
                        .gameFont(.body, .semibold)
                        .foregroundColor(.white)
                }
                .tint(.challengrGreen)
            }
            .padding(.horizontal, 14)
            .padding(.top, 4)
            .padding(.bottom, 14)
            .background(RoundedRectangle(cornerRadius: GameRadius.medium).fill(Color.challengrDark))
            .padding(.horizontal, 20)
        }
    }

    private func privacyPoint(_ icon: String, _ text: String) -> some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: icon)
                .gameFont(.title, .bold)
                .foregroundColor(.challengrYellow)
                .frame(width: 26)
            Text(text)
                .gameFont(.body, .medium)
                .foregroundColor(.white.opacity(0.85))
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func finish() {
        // Man kann an der Datenschutz-Seite vorbeiwischen – ohne Bestätigung geht es dorthin zurück
        guard ageConfirmed else {
            withAnimation { pageIndex = privacyIndex }
            return
        }
        guard let visibility, !isSaving else { return }
        isSaving = true
        saveError = nil
        Task {
            do {
                _ = try await PlayerLocationService().setVisibility(id: playerId, visibility)
                UserDefaults.standard.set(true, forKey: OnboardingView.hasSeenOnboardingKey)
                onFinish()
            } catch {
                saveError = String(localized: "Konnte nicht gespeichert werden – bitte nochmal versuchen.")
            }
            isSaving = false
        }
    }

    static let hasSeenOnboardingKey = "hasSeenOnboarding"

    static var shouldShow: Bool {
        !UserDefaults.standard.bool(forKey: hasSeenOnboardingKey)
    }
}

#Preview {
    OnboardingView(playerId: "", onFinish: {})
}
