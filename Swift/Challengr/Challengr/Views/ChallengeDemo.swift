#if DEBUG
import SwiftUI

/// Nur Entwickler-Builds: eine Challenge samt Erklär-Bildschirm ohne Gegner starten (AUDIT_CHALLENGE_DEMO=reaction|timing|country|compass|shake).
struct ChallengeDemo: View {
    let kind: String
    private let socket = GameSocketService(playerId: "demo")
    @State private var closed = false

    private var screen: BattleScreen {
        switch kind {
        case "timing": return .timing
        case "country": return .country
        case "compass": return .compass
        case "shake": return .shake
        default: return .reaction
        }
    }

    var body: some View {
        if closed {
            Text("CHALLENGE BEENDET").font(.largeTitle.bold())
        } else {
            ChallengeIntroGate(intro: ChallengeIntro.for(screen)) {
                switch screen {
                case .timing: TimingChallengeView(battleId: 7, socket: socket, onClose: { closed = true })
                case .country: CountryCompassView(battleId: 7, socket: socket, position: nil, onClose: { closed = true })
                case .compass: CompassChallengeView(battleId: 7, playerId: "demo", socket: socket, onClose: { closed = true })
                case .shake: ShakeChallengeView(battleId: 7, socket: socket, onClose: { closed = true })
                default: ReactionChallengeView(battleId: 7, socket: socket, onClose: { closed = true })
                }
            }
        }
    }
}
#endif

#if DEBUG
import SwiftUI

/// Nur Entwickler-Builds: Ergebnis-Bildschirm ohne Battle (AUDIT_RESULT_DEMO=win|lose|draw|friendly).
struct ResultDemo: View {
    let kind: String
    @State private var round = 0

    var body: some View {
        BattleResultView(data: data, ownPlayerName: "Basti", ownWins: kind == "win" || kind == "friendly") {
            round += 1   // "Weiter" spielt die Animation erneut ab
        }
        .id(round)
    }

    private var data: BattleResultData {
        let ownWins = kind == "win" || kind == "friendly"
        var d = BattleResultData(
            winnerName: ownWins ? "Basti" : "Mia", winnerAvatar: "", winnerPointsDelta: kind == "draw" ? 0 : 28,
            loserName: ownWins ? "Mia" : "Basti", loserAvatar: "", loserPointsDelta: kind == "draw" ? 0 : -20,
            trashTalk: "Nächstes Mal vielleicht mit Aufwärmen?",
            metrics: BattleMetrics(sprint: nil, loudness: nil, compass: nil, shake: nil, pushup: nil, reaction: BattleMetricPair(winner: 212, loser: 305)))
        d.outcome = kind == "draw" ? "DRAW" : "WIN"
        d.mode = kind == "friendly" ? .friendly : .rankedRealLife
        d.participants = BattleParticipants(fromId: "a", toId: "b", fromName: "Basti", toName: "Mia",
                                            fromCharacter: .junge, toCharacter: .maedchen)
        return d
    }
}
#endif

#if DEBUG
/// Nur Entwickler-Builds: Kampf gegen den Riss-Wächter ohne Server und Mitspieler
/// (AUDIT_BOSS_DEMO=full|waiting|fight|slam|finale|roar|won|escaped). `full` spielt einen ganzen Kampf durch,
/// die anderen bleiben in ihrer Szene stehen. Der Schaden läuft von selbst – eigene Schläge zählen hier nicht.
struct BossFightDemo: View {
    let kind: String
    @StateObject private var model = BossFightModel(boss: BossView(
        id: 1, name: "Riss-Wächter", place: "Hauptplatz", latitude: 0, longitude: 0, hp: 6000, maxHp: 6000,
        phase: "WAITING", fighters: 1, minFighters: 2, expiresAt: ""))
    private let socket = GameSocketService(playerId: "demo")
    @State private var hp = 6000

    var body: some View {
        BossFightView(model: model, socket: socket, onClose: {})
            .task { await run() }
    }

    private func send(_ type: String, _ fields: [String: Any] = [:]) {
        var json = fields
        json["type"] = "boss-" + type
        json["bossId"] = 1
        if let message = BossMessage(json: json) { model.apply(message) }
    }

    private func state(_ phase: String) {
        send("state", ["hp": hp, "maxHp": 6000, "phase": phase, "fighters": 3, "minFighters": 2,
                       "fightEndsAt": ISO8601DateFormatter().string(from: Date().addingTimeInterval(170))])
    }

    private func pause(_ seconds: Double) async {
        try? await Task.sleep(for: .seconds(seconds))
    }

    /// Schaden der Mitstreiter: alle 0,4 s ein Treffer, bis `floor` erreicht ist
    private func drain(to floor: Int, phase: String, step: Int = 45) async {
        while hp > floor {
            hp = max(floor, hp - step)
            state(phase)
            await pause(0.4)
        }
    }

    private func run() async {
        await pause(kind == "waiting" ? 3600 : 2.5)
        state("FIGHT")
        switch kind {
        case "fight":
            await pause(2)
            send("weakspot", ["spotId": 1, "x": 0.62, "y": 0.45, "ms": 600_000])
            await drain(to: 3100, phase: "FIGHT", step: 12)
        case "question":
            await pause(2)
            send("question", ["questionId": 1, "text": "Wie heißt die Hauptstadt von Australien?",
                              "options": ["Sydney", "Canberra", "Melbourne", "Perth"], "ms": 600_000])
        case "slam":
            hp = 2900
            send("phase", ["phase": "RAGE"])
            state("RAGE")
            while !Task.isCancelled {
                await pause(4)
                send("slam", ["ms": 1500])
                await pause(2)
                hp += 150
                state("RAGE")
            }
        case "finale", "roar":
            hp = 590
            send("finale", ["seconds": kind == "roar" ? 3.0 : 600.0])
            state("FINALE")
            guard kind == "roar" else { return }
            await pause(3)
            hp = 1500
            send("phase", ["phase": "RAGE", "roar": true])
            state("RAGE")
        case "won":
            await pause(2)
            send("end", ["result": "DEFEATED", "shards": 16, "coins": 50, "damage": 2140, "rank": 1, "ranked": 3])
        case "escaped":
            await pause(2)
            send("end", ["result": "ESCAPED"])
        default:
            // ganzer Kampf im Zeitraffer
            await drain(to: 5300, phase: "FIGHT")
            send("weakspot", ["spotId": 1, "x": 0.6, "y": 0.45, "ms": 2000])
            await drain(to: 4600, phase: "FIGHT")
            send("crit", ["spotId": 1, "damage": 120])
            hp -= 120
            await drain(to: 4000, phase: "FIGHT")
            send("question", ["questionId": 1, "text": "Wie heißt die Hauptstadt von Australien?",
                              "options": ["Sydney", "Canberra", "Melbourne", "Perth"], "ms": 5000])
            await drain(to: 3000, phase: "FIGHT")
            send("phase", ["phase": "RAGE"])
            state("RAGE")
            await pause(2.5)
            send("slam", ["ms": 1500])
            await pause(2)
            hp += 150
            state("RAGE")
            await drain(to: 600, phase: "RAGE", step: 90)
            send("finale", ["seconds": 5.0])
            state("FINALE")
            await pause(5)
            send("end", ["result": "DEFEATED", "shards": 16, "coins": 50, "damage": 2140, "rank": 1, "ranked": 3])
        }
    }
}
#endif
