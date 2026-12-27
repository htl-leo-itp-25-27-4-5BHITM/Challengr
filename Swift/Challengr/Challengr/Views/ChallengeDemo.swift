#if DEBUG
import SwiftUI
import Combine
import CoreLocation

/// Nur Entwickler-Builds: eine Challenge samt Erklär-Bildschirm ohne Gegner starten (AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake|pushup|sprint|loudness).
struct ChallengeDemo: View {
    let kind: String
    private let socket = GameSocketService(playerId: "demo")
    @State private var closed = false

    /// Läufer für den Sprint: jede Sekunde rund 5 m nach Norden
    private static let runner: AnyPublisher<CLLocationCoordinate2D?, Never> = Timer.publish(every: 1, on: .main, in: .common)
        .autoconnect()
        .scan(0) { steps, _ in steps + 1 }
        .map { CLLocationCoordinate2D(latitude: 48.3 + Double($0) * 0.000045, longitude: 14.3) }
        .eraseToAnyPublisher()

    private var screen: BattleScreen {
        switch kind {
        case "timing": return .timing
        case "country": return .country
        case "compass": return .compass
        case "shake": return .shake
        case "pushup": return .pushup
        case "sprint": return .sprint
        case "loudness": return .loudness
        default: return .reaction
        }
    }

    var body: some View {
        if closed {
            Text("CHALLENGE BEENDET").gameFont(.display, .bold)
        } else {
            ChallengeIntroGate(intro: ChallengeIntro.for(screen),
                               duel: ChallengeDuel(ownName: "Basti", ownCharacter: .sirBrecht,
                                                   opponentName: "Mia", opponentCharacter: .lyra)) {
                switch screen {
                case .timing: TimingChallengeView(battleId: 7, socket: socket, onClose: { closed = true })
                case .country: CountryCompassView(battleId: 7, socket: socket, position: nil, onClose: { closed = true })
                case .compass: CompassChallengeView(battleId: 7, playerId: "demo", socket: socket, onClose: { closed = true })
                case .shake: ShakeChallengeView(battleId: 7, socket: socket, onClose: { closed = true })
                case .pushup: PushupChallengeView(battleId: 7, socket: socket, onClose: { closed = true })
                case .sprint: SprintChallengeView(battleId: 7, socket: socket, locations: Self.runner, onClose: { closed = true })
                case .loudness: LoudnessChallengeView(battleId: 7, playerId: "demo", socket: socket, onClose: { closed = true })
                default: ReactionChallengeView(battleId: 7, socket: socket, onClose: { closed = true })
                }
            }
        }
    }
}
#endif

#if DEBUG
import SwiftUI

/// Nur Entwickler-Builds: Ergebnis-Bildschirm ohne Battle (AUDIT_RESULT_DEMO=win|lose|draw|friendly|unrated).
struct ResultDemo: View {
    let kind: String
    @State private var round = 0
    /// AUDIT_REMATCH=waiting|incoming|declined startet gleich in diesem Stand, sonst wechselt der Knopf nur auf „Warte“
    @State private var phase: RematchPhase = {
        switch ProcessInfo.processInfo.environment["AUDIT_REMATCH"] {
        case "waiting": return .waiting
        case "incoming": return .incoming(challenge: ServerText.localized("Shake-Challenge: Schüttle das iPhone 5 Sekunden lang maximal."),
                                          hint: RatedLimit.requestText(left: 1))
        case "declined": return .closed(text: String(localized: "Challenge wurde abgelehnt"), canRetry: false)
        default: return .idle
        }
    }()

    private var rematch: RematchOffer {
        RematchOffer(target: RematchTarget(opponentId: "b", opponentName: "Mia", mode: data.mode, challengeId: 1), phase: phase,
                     onRequest: { phase = .waiting }, onCancel: { phase = .idle },
                     onAccept: { phase = .idle }, onDecline: { phase = .idle })
    }

    var body: some View {
        BattleResultView(data: data, ownPlayerName: "Basti", ownWins: kind == "win" || kind == "friendly",
                         ownPlayerId: "a", rematch: rematch) {
            round += 1   // "Weiter" spielt die Animation erneut ab
        }
        .id(round)
    }

    private var data: BattleResultData {
        let ownWins = kind == "win" || kind == "friendly"
        let noDelta = kind == "draw" || kind == "unrated"
        var d = BattleResultData(
            winnerName: ownWins ? "Basti" : "Mia", winnerAvatar: "", winnerPointsDelta: noDelta ? 0 : 28,
            loserName: ownWins ? "Mia" : "Basti", loserAvatar: "", loserPointsDelta: noDelta ? 0 : -20,
            trashTalk: String(localized: "Nächstes Mal vielleicht mit Aufwärmen?"),
            metrics: BattleMetrics(sprint: nil, loudness: nil, compass: nil, shake: nil, pushup: nil, reaction: BattleMetricPair(winner: 212, loser: 305)))
        d.outcome = kind == "draw" ? "DRAW" : "WIN"
        if kind == "unrated" { d.rated = false }
        d.mode = kind == "friendly" ? .friendly : .rankedRealLife
        d.participants = BattleParticipants(fromId: "a", toId: "b", fromName: "Basti", toName: "Mia",
                                            fromCharacter: .junge, toCharacter: .maedchen)
        return d
    }
}
#endif
