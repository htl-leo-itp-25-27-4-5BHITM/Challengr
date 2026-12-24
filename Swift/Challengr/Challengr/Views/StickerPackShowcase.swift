import SwiftUI

/// Sticker-Paket als große Schaukarte (Shop): Tüte mit herausragenden Stickern, Inhalt, Preis.
/// Reichen die Coins nicht, zeigt sie den Fortschritt und führt zu den Aufgaben.
struct StickerPackShowcase: View {
    let price: Int
    /// nil = noch nicht geladen
    let coins: Int?
    let buying: Bool
    let onBuy: () -> Void
    let onGetCoins: () -> Void

    private var missing: Int { max(0, price - (coins ?? price)) }

    var body: some View {
        VStack(spacing: 14) {
            StickerPackArt(height: GameScreen.isSmall ? 190 : 310)

            VStack(spacing: 6) {
                Text("Sticker-Paket")
                    .textCase(.uppercase)
                    .gameFont(.hero, .black)
                    .foregroundStyle(.white)
                    .accessibilityAddTraits(.isHeader)
                Text("\(StickerCollection.packSize) zufällige Sticker für dein Album. Etwa jeder \(StickerCollection.rareOneIn). ist selten und bewegt sich.")
                    .gameFont(.body, .medium)
                    .foregroundStyle(GameStyle.secondaryText)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .multilineTextAlignment(.center)

            if missing > 0 { savings } else { buyButton }
        }
        .padding(16)
        .frame(maxWidth: .infinity)
        .background(EllipticalGradient(colors: [Color.challengrYellow.opacity(0.28), .clear],
                                       center: UnitPoint(x: 0.5, y: 0.3), endRadiusFraction: 0.55))
        .gameOverlayCard()
    }

    private var buyButton: some View {
        Button(action: onBuy) {
            HStack(spacing: 8) {
                if buying {
                    ProgressView().tint(.challengrDark)
                } else {
                    Text("KAUFEN")
                    Image("MenuCoin").resizable().scaledToFit().frame(width: 22, height: 22)
                    Text("\(price)")
                }
            }
        }
        .buttonStyle(GameButtonStyle(fullWidth: true))
        .disabled(buying)
        .accessibilityLabel("Sticker-Paket für \(price) Coins kaufen")
    }

    private var savings: some View {
        VStack(spacing: 10) {
            AlbumProgressBar(found: price - missing, total: price)
                .accessibilityHidden(true)
            HStack(spacing: 5) {
                Image("MenuCoin").resizable().scaledToFit().frame(width: 18, height: 18).accessibilityHidden(true)
                Text("Noch \(missing) Coins bis zum Paket")
                    .gameFont(.small, .black)
                    .foregroundStyle(.white)
            }
            GamePrimaryButton(title: String(localized: "Coins holen"), icon: "checklist", action: onGetCoins)
        }
    }
}

/// Aufgerissene Tüte, aus der drei Sticker herausschauen; der mittlere bewegt sich.
struct StickerPackArt: View {
    let height: CGFloat

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var floating = false

    /// links, rechts, Mitte (die Mitte liegt vorne). Nur der untere Rand steckt in der Tüte, sonst ist der Text verdeckt.
    private static let picks: [(id: String, x: CGFloat, y: CGFloat, angle: Double)] = [
        ("baba", -0.30, 0.05, -12), ("mvp", 0.30, 0.05, 12), ("aura", 0, 0, 0)
    ]
    private static let lightRed = Color(red: 0.95, green: 0.24, blue: 0.27)
    private static let darkRed = Color(red: 0.55, green: 0.05, blue: 0.15)

    var body: some View {
        ZStack(alignment: .top) {
            // Rückseite der Öffnung: die Sticker stecken dazwischen
            PouchShape()
                .fill(Color(red: 0.32, green: 0.02, blue: 0.09))
                .frame(width: height * 0.88, height: height * 0.3)
                .offset(y: height * 0.38)
            ForEach(Array(Self.picks.enumerated()), id: \.offset) { i, pick in
                if let sticker = Stickers.byId(pick.id) {
                    StickerImage(sticker: sticker, size: height * 0.46, animated: i == 2)
                        .rotationEffect(.degrees(pick.angle))
                        .shadow(color: .black.opacity(0.45), radius: 6, y: 3)
                        .offset(x: height * pick.x, y: height * pick.y + (floating ? -4 : 2))
                        .animation(reduceMotion ? nil : .easeInOut(duration: 1.7).repeatForever().delay(Double(i) * 0.35),
                                   value: floating)
                }
            }
            pouch
                .frame(width: height * 0.92, height: height * 0.54)
                .offset(y: height * 0.46)
        }
        .frame(maxWidth: .infinity)
        .frame(height: height, alignment: .top)
        .onAppear { if !reduceMotion { floating = true } }
        .accessibilityHidden(true)
    }

    private var pouch: some View {
        let shape = PouchShape()
        return shape
            .fill(LinearGradient(colors: [Self.lightRed, Self.darkRed], startPoint: .top, endPoint: .bottom))
            // Wölbung: Ränder dunkler, Folien-Glanz links
            .overlay {
                LinearGradient(stops: [.init(color: .black.opacity(0.4), location: 0), .init(color: .clear, location: 0.14),
                                       .init(color: .white.opacity(0.3), location: 0.22), .init(color: .clear, location: 0.32),
                                       .init(color: .clear, location: 0.82), .init(color: .black.opacity(0.4), location: 1)],
                               startPoint: .leading, endPoint: .trailing)
            }
            // geriffelte Schweißnaht unten
            .overlay(alignment: .bottom) {
                HStack(spacing: 0) {
                    ForEach(0..<30, id: \.self) { i in
                        Rectangle().fill(i.isMultiple(of: 2) ? Color.black.opacity(0.3) : Color.white.opacity(0.14))
                    }
                }
                .frame(height: height * 0.085)
            }
            .clipShape(shape)
            .overlay(shape.stroke(.white.opacity(0.3), lineWidth: 1.5))
            .overlay {
                // Aufdruck auf dem Bild, wächst darum nicht mit der Schriftgröße
                Text("\(StickerCollection.packSize) STICKER")
                    .font(.system(size: height * 0.105, weight: .black, design: .rounded))
                    .foregroundStyle(Color.challengrDark)
                    .lineLimit(1)
                    .fixedSize()
                    .padding(.horizontal, height * 0.06)
                    .padding(.vertical, height * 0.02)
                    .background(RoundedRectangle(cornerRadius: GameRadius.bar).fill(Color.challengrYellow))
                    .rotationEffect(.degrees(-5))
                    .shadow(color: .black.opacity(0.35), radius: 4, y: 3)
            }
            .shadow(color: .black.opacity(0.5), radius: 12, y: 8)
    }
}

/// Folien-Tüte: oben und unten gezackt, in der Mitte leicht bauchig
struct PouchShape: Shape {
    var teeth = 15

    func path(in rect: CGRect) -> Path {
        let inset = rect.width * 0.03
        let tooth = (rect.width - 2 * inset) / CGFloat(teeth)
        let depth = tooth * 0.5
        let left = rect.minX + inset, right = rect.maxX - inset
        var path = Path()
        path.move(to: CGPoint(x: left, y: rect.minY + depth))
        for i in 0..<teeth {
            let x = left + CGFloat(i) * tooth
            path.addLine(to: CGPoint(x: x + tooth / 2, y: rect.minY))
            path.addLine(to: CGPoint(x: x + tooth, y: rect.minY + depth))
        }
        path.addQuadCurve(to: CGPoint(x: right, y: rect.maxY - depth), control: CGPoint(x: right + 2 * inset, y: rect.midY))
        for i in 0..<teeth {
            let x = right - CGFloat(i) * tooth
            path.addLine(to: CGPoint(x: x - tooth / 2, y: rect.maxY))
            path.addLine(to: CGPoint(x: x - tooth, y: rect.maxY - depth))
        }
        path.addQuadCurve(to: CGPoint(x: left, y: rect.minY + depth), control: CGPoint(x: left - 2 * inset, y: rect.midY))
        path.closeSubpath()
        return path
    }
}

/// Album-Stand im Shop: wofür sich das Paket lohnt. Tipp öffnet den Sticker-Bereich.
struct AlbumTeaser: View {
    let onOpen: () -> Void

    @ObservedObject private var collection = StickerCollection.shared

    var body: some View {
        Button(action: onOpen) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    Text("Dein Album")
                        .gameFont(.headline, .black)
                    Spacer(minLength: 0)
                    Text("\(collection.foundCount) von \(Stickers.all.count)")
                        .gameFont(.body, .black)
                        .monospacedDigit()
                    Image(systemName: "chevron.right")
                        .gameFont(.small, .black)
                        .foregroundStyle(GameStyle.secondaryText)
                }
                .foregroundStyle(.white)
                AlbumProgressBar(found: collection.foundCount, total: Stickers.all.count)
                if let hint {
                    Text(hint)
                        .gameFont(.small, .semibold)
                        .foregroundStyle(collection.claimableStages.isEmpty ? GameStyle.secondaryText : Color.challengrYellow)
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .gamePanel(cornerRadius: GameRadius.medium,
                       highlight: collection.claimableStages.isEmpty ? nil : .challengrYellow)
        }
        .buttonStyle(GameTileStyle())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
    }

    private var hint: String? {
        if !collection.claimableStages.isEmpty { return String(localized: "Belohnung wartet – hol sie dir im Album ab!") }
        guard let next = collection.stages.first(where: { !$0.claimed }) else { return nil }
        return next.goldFrame
            ? String(localized: "Volles Album: goldener Rahmen auf der Karte")
            : String(localized: "Bei \(next.found) Stickern gibt's \(next.coins) Coins")
    }
}
