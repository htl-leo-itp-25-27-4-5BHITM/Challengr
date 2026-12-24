import SwiftUI

/// Kopfzeile aller Fenster (Shop, Aufgaben, Sticker, Figur, Trophy Road, Rangliste):
/// Titel links, rechts Coins, Zusatz-Knöpfe und ganz außen Schließen.
/// Sitzt fest über dem Inhalt, nicht in der ScrollView.
struct GameHeader<Extra: View>: View {
    let title: String
    var subtitle: String?
    /// nil = kein Coin-Stand (gehört nicht hierher oder ist noch nicht geladen)
    var coins: Int?
    let onClose: () -> Void
    @ViewBuilder let extra: Extra

    init(_ title: String, subtitle: String? = nil, coins: Int? = nil,
         onClose: @escaping () -> Void, @ViewBuilder extra: () -> Extra) {
        self.title = title
        self.subtitle = subtitle
        self.coins = coins
        self.onClose = onClose
        self.extra = extra()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 8) {
                Text(title)
                    .gameFont(.screenTitle, .black)
                    .tracking(1)
                    .foregroundStyle(.white)
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                    .accessibilityAddTraits(.isHeader)
                Spacer(minLength: 0)
                if let coins { CoinChip(coins: coins) }
                extra
                GameRoundButton.close(onClose)
            }
            if let subtitle {
                Text(subtitle)
                    .gameFont(.small, .semibold)
                    .foregroundStyle(GameStyle.secondaryText)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 18)
        .padding(.bottom, 10)
    }
}

extension GameHeader where Extra == EmptyView {
    init(_ title: String, subtitle: String? = nil, coins: Int? = nil, onClose: @escaping () -> Void) {
        self.init(title, subtitle: subtitle, coins: coins, onClose: onClose) { EmptyView() }
    }
}

/// Coin-Stand in Kopfzeilen
struct CoinChip: View {
    let coins: Int

    var body: some View {
        HStack(spacing: 5) {
            Image("MenuCoin").resizable().scaledToFit().frame(width: 18, height: 18)
            Text(coins.formatted())
                .gameFont(.body, .black)
                .foregroundColor(.white)
                .monospacedDigit()
                .contentTransition(.numericText(value: Double(coins)))
        }
        .lineLimit(1)
        .fixedSize()
        .padding(.horizontal, 10).padding(.vertical, 6)
        .background(Capsule().fill(GameStyle.panelFill))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(coins) Challengr Coins")
    }
}
