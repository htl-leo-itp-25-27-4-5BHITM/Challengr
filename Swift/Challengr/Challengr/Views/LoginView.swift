import SwiftUI

struct LoginView: View {

    @ObservedObject var auth: KeycloakAuthService

    @State private var pulsing = false

    var body: some View {
        ZStack {
            // MARK: Inhalt
            VStack(spacing: 0) {
                Spacer()

                // Logo / Icon
                ZStack {
                    Circle()
                        .fill(Color.challengrYellow.opacity(0.15))
                        .frame(width: pulsing ? 130 : 120, height: pulsing ? 130 : 120)
                        .blur(radius: 12)
                        .animation(.easeInOut(duration: 1.8).repeatForever(autoreverses: true), value: pulsing)

                    // App-Logo (gleich wie das App-Icon)
                    Image("AppLogo")
                        .resizable()
                        .scaledToFit()
                        .frame(width: 104, height: 104)
                        .clipShape(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous))
                        .shadow(color: Color.challengrYellow.opacity(0.5), radius: 20)
                        .accessibilityLabel("Challengr")
                }
                .padding(.bottom, 28)
                .onAppear { pulsing = true }

                // App-Name
                Text("CHALLENGR")
                    .gameFont(.display, .black)
                    .tracking(6)
                    .foregroundColor(.white)

                Text("Real-Life Battles. Überall.")
                    .gameFont(.body, .medium)
                    .foregroundColor(GameStyle.secondaryText)
                    .padding(.top, 6)

                Spacer()

                // MARK: Card
                VStack(spacing: 20) {

                    // Features
                    VStack(spacing: 12) {
                        featureRow(icon: "mappin.and.ellipse", text: String(localized: "Finde Spieler in deiner Nähe"))
                        featureRow(icon: "trophy.fill",        text: String(localized: "Sammle Trophäen & steig auf"))
                        featureRow(icon: "bolt.shield.fill",   text: String(localized: "Kompetitiv & fair"))
                    }
                    .padding(.bottom, 8)

                    // Login-Button
                    GamePrimaryButton(title: auth.isLoading ? String(localized: "Wird angemeldet…") : String(localized: "ANMELDEN"),
                                      icon: "person.badge.key.fill", isLoading: auth.isLoading) { auth.login() }
                    .disabled(auth.isLoading)

                    // Fehler-Anzeige
                    if let err = auth.errorMessage {
                        HStack(spacing: 6) {
                            Image(systemName: "exclamationmark.triangle.fill")
                                .gameFont(.small, .medium)
                            Text(err)
                                .gameFont(.small, .medium)
                        }
                        .foregroundColor(.red.opacity(0.85))
                        .multilineTextAlignment(.center)
                        .transition(.opacity)
                    }
                }
                .padding(28)
                .background(
                    RoundedRectangle(cornerRadius: GameRadius.large)
                        .fill(.ultraThinMaterial)
                        .overlay(
                            RoundedRectangle(cornerRadius: GameRadius.large)
                                .stroke(Color.white.opacity(0.08), lineWidth: 1)
                        )
                )
                .padding(.horizontal, 20)
                .padding(.bottom, 48)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        // Als Hintergrund: im ZStack zogen die Kreise die Box auf kleinen iPhones bis an den Rand
        .background {
            ZStack {
                // MARK: Hintergrund
                LinearGradient(
                    colors: [
                        Color(red: 0.08, green: 0.00, blue: 0.04),
                        Color(red: 0.18, green: 0.02, blue: 0.08),
                        Color(red: 0.73, green: 0.12, blue: 0.20).opacity(0.85)
                    ],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
                .ignoresSafeArea()

                // Dekorative Kreise im Hintergrund
                Circle()
                    .fill(Color.challengrYellow.opacity(0.08))
                    .frame(width: 420, height: 420)
                    .blur(radius: 60)
                    .offset(x: 120, y: -200)

                Circle()
                    .fill(Color.challengrRed.opacity(0.15))
                    .frame(width: 300, height: 300)
                    .blur(radius: 50)
                    .offset(x: -100, y: 250)
            }
            .ignoresSafeArea()
        }
        .animation(.easeInOut(duration: 0.3), value: auth.errorMessage)
        .animation(.easeInOut(duration: 0.3), value: auth.isLoading)
    }

    // MARK: - Feature Row
    private func featureRow(icon: String, text: String) -> some View {
        HStack(spacing: 14) {
            Image(systemName: icon)
                .gameFont(.headline, .semibold)
                .foregroundColor(.challengrYellow)
                .frame(width: 28)

            Text(text)
                .gameFont(.body, .medium)
                .foregroundColor(.white.opacity(0.85))

            Spacer()
        }
    }
}
