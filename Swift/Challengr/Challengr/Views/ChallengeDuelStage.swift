import SwiftUI

/// Wer gegen wen antritt – für die Erklärung und den Countdown vor einer Challenge.
struct ChallengeDuel: Equatable {
    let ownName: String
    let ownCharacter: GameCharacter
    let opponentName: String
    let opponentCharacter: GameCharacter
}

/// Rechnung für den Countdown (testbar ohne UI).
enum ChallengeCountdown {
    /// 0 = Countdown beginnt, 1 = „LOS!“. Damit rücken die Figuren zusammen und das Licht wird stärker.
    static func tension(left: Int, total: Int) -> Double {
        guard total > 0 else { return 1 }
        return min(1, max(0, 1 - Double(left) / Double(total)))
    }

    /// Die letzten drei Sekunden werden von Gelb zu Rot, davor bleibt die Zahl weiß.
    static func color(left: Int) -> Color {
        switch left {
        case 0: return .challengrGreen
        case 1: return Color(red: 1.0, green: 0.36, blue: 0.32)
        case 2: return .orange
        case 3: return .challengrYellow
        default: return .white
        }
    }
}

/// Beide Figuren stehen sich gegenüber. Bleibt von der Erklärung bis „LOS!“ dieselbe Ansicht,
/// damit die 3D-Modelle nicht neu laden.
struct ChallengeDuelStage: View {
    let duel: ChallengeDuel
    /// Symbol der Challenge zwischen den Figuren; nil = Countdown läuft
    let icon: String?
    /// 0 … 1, siehe `ChallengeCountdown.tension`
    let tension: Double

    @State private var entered = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .bottom) {
                HStack(spacing: 0) {
                    fighter(duel.ownCharacter, name: duel.ownName, color: .challengrYellow, isOwn: true, width: geo.size.width / 2)
                    fighter(duel.opponentCharacter, name: duel.opponentName, color: .challengrRed, isOwn: false, width: geo.size.width / 2)
                }
                if let icon {
                    Image(systemName: icon)
                        .font(.game(.screenTitle, .bold))
                        .foregroundColor(.challengrDark)
                        .frame(width: 56, height: 56)
                        .background(Circle().fill(Color.challengrYellow))
                        .shadow(color: .black.opacity(0.5), radius: 8, y: 4)
                        .frame(maxHeight: .infinity)
                        .scaleEffect(entered ? 1 : 0.2)
                        .opacity(entered ? 1 : 0)
                        .transition(.opacity.animation(.easeOut(duration: 0.12)))
                        .accessibilityHidden(true)
                }
            }
        }
        .onAppear {
            guard !reduceMotion else { entered = true; return }
            withAnimation(.spring(response: 0.55, dampingFraction: 0.7).delay(0.1)) { entered = true }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(duel.ownName) gegen \(duel.opponentName)")
    }

    private func fighter(_ character: GameCharacter, name: String, color: Color, isOwn: Bool, width: CGFloat) -> some View {
        let side: CGFloat = isOwn ? -1 : 1
        let lean = reduceMotion ? 0 : tension
        return VStack(spacing: 6) {
            Character3DView(character: character, facing: isOwn ? .right : .left)
                // Breiter als die halbe Bühne, sonst schneidet die 3D-Ansicht Schild und Umhang ab
                .padding(.horizontal, -width * 0.2)
                .background(alignment: .bottom) {
                    Ellipse()
                        .fill(RadialGradient(colors: [color.opacity(0.35 + 0.35 * tension), .clear],
                                             center: .center, startRadius: 2, endRadius: width * 0.5))
                        .frame(height: 44)
                        .offset(y: 8)
                }
                // Mit jeder Sekunde einen Schritt aufeinander zu, aber nur so weit, dass sich
                // Faust und Schild bei „LOS!“ nicht berühren und der Umhang nicht am Bildrand endet
                .scaleEffect(0.95 + 0.06 * lean, anchor: .bottom)
                .offset(x: -side * width * 0.025 * lean)
            Text(name.uppercased())
                .gameFont(.small, .black)
                .tracking(0.8)
                .foregroundColor(.white)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .padding(.horizontal, 12)
                .padding(.vertical, 4)
                .background(Capsule().fill(Color.black.opacity(0.45)))
                .overlay(Capsule().stroke(color, lineWidth: 1.5))
                .padding(.horizontal, 8)
        }
        .frame(width: width)
        .offset(x: entered ? 0 : side * width)
    }
}

/// Dunkler Grund mit Licht in den Farben beider Seiten; im Countdown wird es stärker.
struct ChallengeDuelBackground: View {
    let tension: Double

    var body: some View {
        ZStack {
            GameStyle.background
            // Ein einziger Verlauf, zwei nebeneinander ergeben eine Naht in der Mitte
            LinearGradient(stops: [
                .init(color: .challengrYellow.opacity(glow), location: 0),
                .init(color: .challengrYellow.opacity(0), location: 0.5),
                .init(color: .challengrRed.opacity(0), location: 0.5),
                .init(color: .challengrRed.opacity(glow), location: 1),
            ], startPoint: .leading, endPoint: .trailing)
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }

    private var glow: Double { 0.14 + 0.36 * tension }
}

/// Die große Zahl: springt mit jeder Sekunde neu herein, dahinter läuft ein Ring nach außen.
struct ChallengeCountdownNumber: View {
    /// 0 = „LOS!“
    let left: Int
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(spacing: 20) {
            Text("BEREIT MACHEN")
                .gameFont(.headline, .black).tracking(2)
                .foregroundColor(.white)
                .opacity(left > 0 ? 1 : 0)
            ZStack {
                if !reduceMotion { ShockRing(color: ChallengeCountdown.color(left: left)).id(left) }
                Group {
                    if left > 0 { Text(verbatim: "\(left)") } else { Text("LOS!") }
                }
                .font(.system(size: left > 0 ? 150 : 104, weight: .black, design: .rounded))
                .foregroundColor(ChallengeCountdown.color(left: left))
                .shadow(color: ChallengeCountdown.color(left: left).opacity(0.6), radius: 24)
                .lineLimit(1)
                .id(left)
                .transition(reduceMotion ? .opacity : .asymmetric(
                    insertion: .scale(scale: 1.9).combined(with: .opacity),
                    removal: .scale(scale: 0.5).combined(with: .opacity)))
            }
            .frame(height: 170)
        }
        .frame(maxWidth: .infinity)
    }

    private struct ShockRing: View {
        let color: Color
        @State private var expanded = false

        var body: some View {
            Circle()
                .stroke(color.opacity(expanded ? 0 : 0.8), lineWidth: expanded ? 2 : 10)
                .frame(width: 150, height: 150)
                // Größer liefe der Ring durch „BEREIT MACHEN“
                .scaleEffect(expanded ? 1.33 : 0.6)
                .onAppear { withAnimation(.easeOut(duration: 0.8)) { expanded = true } }
                .accessibilityHidden(true)
        }
    }
}
