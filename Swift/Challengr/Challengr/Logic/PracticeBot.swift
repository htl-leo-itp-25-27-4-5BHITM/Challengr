import Foundation

/// Übungsgegner am Server (`control.PracticeBot`): nimmt jede Herausforderung an und spielt mit.
/// Übungs-Battles bringen keine Trophäen, Sticker oder Aufgaben-Fortschritt.
enum PracticeBot {
    static let id = "practice-bot"
    /// So heißt er am Server und in dessen Nachrichten, immer deutsch
    static let serverName = "Trainings-Dummy"
    static var name: String { String(localized: "Trainings-Dummy") }
    static let character: GameCharacter = .crashDummy

    static func isBot(_ playerId: String?) -> Bool { playerId == id }

    /// Name aus einer Server-Nachricht, der des Dummys in der App-Sprache.
    static func displayName(_ name: String, id: String?) -> String { isBot(id) ? self.name : name }
}

extension BattleParticipants {
    var isPractice: Bool { PracticeBot.isBot(fromId) || PracticeBot.isBot(toId) }
}
