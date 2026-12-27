import SwiftUI

/// Alles für die Revanche im Ergebnis-Bildschirm. Den Stand hält `MapView`, dort kommen die Server-Nachrichten an.
struct RematchOffer {
    let target: RematchTarget
    let phase: RematchPhase
    let onRequest: () -> Void
    let onCancel: () -> Void
    let onAccept: () -> Void
    let onDecline: () -> Void
}

/// Fest am unteren Rand des Ergebnisses: Revanche und Weiter. Ohne Revanche nur „Weiter“ wie früher.
struct RematchBar: View {
    let offer: RematchOffer?
    let onClose: () -> Void

    /// Tageslimit gegen diesen Spieler (nil = unbekannt oder egal)
    @State private var ratedLimit: RatedLimit?

    private static let quietColor = Color.white.opacity(0.4)

    var body: some View {
        VStack(spacing: 8) {
            if let offer {
                status(offer)
                HStack(spacing: 10) { buttons(offer) }
                    // Zwei Knöpfe nebeneinander: Mit größerer Schrift schrumpft sonst jeder für sich, und sie sind ungleich
                    .dynamicTypeSize(...DynamicTypeSize.large)
            } else {
                closeButton(quiet: false)
            }
        }
        .animation(.easeOut(duration: 0.2), value: offer?.phase)
        .task(id: offer?.target.opponentId) {
            guard let target = offer?.target, target.mode.isRanked, !PracticeBot.isBot(target.opponentId) else { return }
            ratedLimit = await RatedLimitService().load(opponentId: target.opponentId)
        }
    }

    // MARK: - Zeile über den Knöpfen

    @ViewBuilder
    private func status(_ offer: RematchOffer) -> some View {
        let name = offer.target.opponentName
        switch offer.phase {
        case .idle:
            if let hint = RatedLimit.requestText(left: ratedLimit?.left) { line(hint) }
        case .sending:
            line(String(localized: "Revanche wird gesendet"), busy: true)
        case .waiting:
            line(String(localized: "Warte auf \(name)"), busy: true)
        case .incoming(let challenge, let hint):
            VStack(spacing: 3) {
                Text("\(name) will eine Revanche!")
                    .gameFont(.headline, .black)
                    .foregroundStyle(.challengrYellow)
                Text(challenge)
                    .gameFont(.small, .semibold)
                    .foregroundStyle(.white)
                    .lineLimit(3)
                if let hint { line(hint) }
            }
            .multilineTextAlignment(.center)
            .accessibilityElement(children: .combine)
        case .closed(let text, _):
            line(text)
        }
    }

    private func line(_ text: String, busy: Bool = false) -> some View {
        HStack(spacing: 8) {
            if busy { ProgressView().controlSize(.small).tint(.white) }
            Text(text)
                .gameFont(.small, .bold)
                .multilineTextAlignment(.center)
        }
        .foregroundStyle(GameStyle.secondaryText)
        .accessibilityElement(children: .combine)
    }

    // MARK: - Knöpfe

    @ViewBuilder
    private func buttons(_ offer: RematchOffer) -> some View {
        switch offer.phase {
        case .idle, .closed(_, canRetry: true):
            GamePrimaryButton(title: PracticeBot.isBot(offer.target.opponentId) ? String(localized: "Nochmal") : String(localized: "Revanche"),
                              action: offer.onRequest)
            closeButton(quiet: true)
        case .closed(_, canRetry: false):
            closeButton(quiet: false)
        case .sending:
            closeButton(quiet: true)
        case .waiting:
            GamePrimaryButton(title: String(localized: "Abbrechen"), color: Self.quietColor, quiet: true, action: offer.onCancel)
            closeButton(quiet: true)
        case .incoming:
            GamePrimaryButton(title: String(localized: "Annehmen"), color: .challengrGreen, action: offer.onAccept)
            GamePrimaryButton(title: String(localized: "Ablehnen"), color: Self.quietColor, quiet: true, action: offer.onDecline)
        }
    }

    private func closeButton(quiet: Bool) -> some View {
        GamePrimaryButton(title: String(localized: "Weiter"), color: quiet ? Self.quietColor : .challengrYellow,
                          quiet: quiet, action: onClose)
    }
}
