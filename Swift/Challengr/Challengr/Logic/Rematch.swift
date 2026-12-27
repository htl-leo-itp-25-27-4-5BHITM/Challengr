import Foundation

/// Gegen wen und womit es noch einmal geht: gleicher Gegner, gleiche Spielart, im Friendly dieselbe Challenge.
struct RematchTarget: Equatable {
    let opponentId: String
    let opponentName: String
    let mode: BattleMode
    /// Nur im Friendly gesetzt. In der Liga wählt der Server.
    let challengeId: Int64?

    /// nil, wenn der Gegner oder (im Friendly) die Challenge nicht bekannt ist: dann gibt es keine Revanche.
    static func make(result: BattleResultData, ownPlayerId: String, challengeId: Int64?) -> RematchTarget? {
        guard let players = result.participants,
              players.fromId == ownPlayerId || players.toId == ownPlayerId else { return nil }
        if result.mode == .friendly && challengeId == nil { return nil }
        return RematchTarget(opponentId: players.opponentId(ownId: ownPlayerId),
                             opponentName: players.opponentName(ownId: ownPlayerId) ?? String(localized: "Gegner"),
                             mode: result.mode,
                             challengeId: result.mode == .friendly ? challengeId : nil)
    }

    /// Beide tippen gleichzeitig: Der Server lässt nur eine Anfrage zu. Will der andere genau dasselbe, gilt sie als angenommen.
    func matches(fromId: String, mode: BattleMode, challengeId: Int64) -> Bool {
        fromId == opponentId && mode == self.mode && (self.challengeId == nil || self.challengeId == challengeId)
    }
}

/// Was unten im Ergebnis-Bildschirm steht.
enum RematchPhase: Equatable {
    case idle
    /// Abgeschickt, der Server hat noch nicht geantwortet
    case sending
    /// Der Gegner hat die Anfrage und überlegt
    case waiting
    /// Der Gegner will die Revanche
    case incoming(challenge: String, hint: String?)
    /// Daraus wurde nichts (abgelehnt, abgelaufen, nicht möglich)
    case closed(text: String, canRetry: Bool)
}

struct RematchNotice: Equatable {
    let text: String
    let canRetry: Bool
}

extension RematchPhase {
    /// Eine Anfrage des Gegners geht vor, dann die eigene, dann die letzte Absage.
    static func resolve(incoming: (challenge: String, hint: String?)?, hasOutgoing: Bool,
                        sent: Bool, notice: RematchNotice?) -> RematchPhase {
        if let incoming { return .incoming(challenge: incoming.challenge, hint: incoming.hint) }
        if hasOutgoing { return .waiting }
        if sent { return .sending }
        if let notice { return .closed(text: notice.text, canRetry: notice.canRetry) }
        return .idle
    }
}
