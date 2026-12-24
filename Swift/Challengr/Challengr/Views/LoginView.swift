import SwiftUI

struct LoginView: View {

    @ObservedObject var auth: KeycloakAuthService

    private let heroes = [
        // Brechts Schwert zeigt nach links oben: Dort steht die schmale Lyra weit hinten, mit dem Gesicht über der Spitze
        HeroFigure(character: .lyra, facing: .right, x: 0.17, scale: 0.6, lift: 0.32),
        HeroFigure(character: .ragnar, facing: .left, x: 0.81, scale: 0.6, lift: 0.26),
        HeroFigure(character: .sirBrecht, x: 0.54, scale: 0.78, is3D: true),
    ]

    var body: some View {
        VStack(spacing: 0) {
            // Nimmt den Platz, den Text und Knopf übrig lassen
            HeroStage(figures: heroes, entrance: true) { HeroGlow() }
                .padding(.top, 12)

            VStack(spacing: 6) {
                Text("CHALLENGR")
                    .gameFont(.display, .black)
                    .tracking(6)
                    .foregroundColor(.white)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)

                Text("Real-Life Battles. Überall.")
                    .gameFont(.body, .medium)
                    .foregroundColor(GameStyle.secondaryText)
                    .multilineTextAlignment(.center)
            }
            .padding(.top, 8)
            .padding(.horizontal, 20)

            HStack(alignment: .top, spacing: 8) {
                feature(icon: "mappin.and.ellipse", text: String(localized: "Finde Spieler in deiner Nähe"))
                feature(icon: "trophy.fill", text: String(localized: "Sammle Trophäen & steig auf"))
                feature(icon: "bolt.shield.fill", text: String(localized: "Kompetitiv & fair"))
            }
            .padding(.horizontal, 20)
            .padding(.vertical, GameScreen.isSmall ? 18 : 28)

            if let err = auth.errorMessage {
                Label(err, systemImage: "exclamationmark.triangle.fill")
                    .gameFont(.small, .bold)
                    .foregroundColor(.challengrYellow)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 28)
                    .padding(.bottom, 12)
                    .transition(.opacity)
            }

            GamePrimaryButton(title: auth.isLoading ? String(localized: "Wird angemeldet…") : String(localized: "ANMELDEN"),
                              icon: "person.badge.key.fill", isLoading: auth.isLoading) { auth.login() }
                .disabled(auth.isLoading)
                .padding(.horizontal, 28)
                .padding(.bottom, GameScreen.isSmall ? 20 : 32)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background { EntryBackground() }
        .animation(.easeInOut(duration: 0.3), value: auth.errorMessage)
        .animation(.easeInOut(duration: 0.3), value: auth.isLoading)
    }

    private func feature(icon: String, text: String) -> some View {
        VStack(spacing: 8) {
            Image(systemName: icon)
                .gameFont(.title, .bold)
                .foregroundColor(.challengrYellow)
                .frame(minHeight: 26)
            Text(text)
                .gameFont(.small, .semibold)
                .foregroundColor(.white.opacity(0.85))
                .multilineTextAlignment(.center)
                .minimumScaleFactor(0.8)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .combine)
    }
}
