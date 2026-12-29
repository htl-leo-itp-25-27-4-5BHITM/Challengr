import SwiftUI
import Combine

/// Shown briefly while the backend/voting decides a battle's outcome.
/// Replaces a static spinner with a bit of "juice" so the wait feels
/// like part of the game rather than a stalled loading screen.
struct ResultPendingCard: View {
    /// Kommt lange kein Ergebnis (Battle am Server schon beendet), geht es hier zurück zur Karte
    var onLeave: () -> Void = {}
    /// Die andere Seite hat nach dem ersten Messwert noch 45 Sekunden
    static let leaveAfterSeconds = 60.0

    @State var canLeave = false
    @State private var trophyScale: CGFloat = 0.9
    @State private var trophyRotation: Angle = .degrees(-8)
    @State private var dotCount: Int = 0

    private let dotTimer = Timer.publish(every: 0.35, on: .main, in: .common).autoconnect()

    private var dots: String {
        String(repeating: ".", count: dotCount)
    }

    var body: some View {
        VStack(spacing: 16) {
            ZStack {
                Circle()
                    .fill(Color.challengrYellow.opacity(0.18))
                    .frame(width: 88, height: 88)
                    .blur(radius: 6)

                Image(systemName: "trophy.fill")
                    .font(.system(size: 40, weight: .black))
                    .foregroundColor(.challengrYellow)
                    .scaleEffect(trophyScale)
                    .rotationEffect(trophyRotation)
            }

            Text("ERGEBNIS WIRD BERECHNET\(dots)")
                .gameFont(.body, .black)
                .tracking(1)
                .foregroundColor(.white)
                .multilineTextAlignment(.center)
                .frame(minWidth: 220)

            if canLeave {
                Text("Es kommt gerade kein Ergebnis. Steht es schon fest, findest du es im Profil.")
                    .gameFont(.small, .semibold)
                    .foregroundColor(.white.opacity(0.85))
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: 260)
                GamePrimaryButton(title: String(localized: "Zur Karte"), icon: "map.fill", action: onLeave)
                    .frame(maxWidth: 260)
            }
        }
        .padding(28)
        .background(
            RoundedRectangle(cornerRadius: GameRadius.large)
                .fill(.ultraThinMaterial)
        )
        .overlay(
            RoundedRectangle(cornerRadius: GameRadius.large)
                .stroke(Color.white.opacity(0.12), lineWidth: 1)
        )
        .shadow(radius: 16)
        .onAppear {
            withAnimation(.easeInOut(duration: 0.7).repeatForever(autoreverses: true)) {
                trophyScale = 1.12
                trophyRotation = .degrees(8)
            }
        }
        .task {
            try? await Task.sleep(for: .seconds(Self.leaveAfterSeconds))
            guard !Task.isCancelled else { return }
            withAnimation { canLeave = true }
        }
        .onReceive(dotTimer) { _ in
            dotCount = (dotCount + 1) % 4
        }
    }
}

#Preview {
    ZStack {
        Color.black.ignoresSafeArea()
        ResultPendingCard()
    }
}
