import SwiftUI
import CoreLocation
import Combine

/// Riss-Wächter – übermächtiger Co-op-Boss (Backend: `control.RiftBossService`).
/// Taucht an einem öffentlichen Ort auf, allein nicht zu schaffen: mindestens zwei Spieler müssen beitreten.
struct BossView: Codable, Identifiable, Equatable {
    let id: Int64
    let name: String
    let place: String
    let latitude: Double
    let longitude: Double
    let hp: Int
    let maxHp: Int
    let phase: String
    let fighters: Int
    let minFighters: Int
    let expiresAt: String
    var fightEndsAt: String? = nil

    var coordinate: CLLocationCoordinate2D { .init(latitude: latitude, longitude: longitude) }
    var hpFraction: Double { maxHp > 0 ? Double(hp) / Double(maxHp) : 0 }
    var expiresDate: Date? { RiftBoss.date(expiresAt) }
}

struct BossNearby: Codable, Equatable {
    let bosses: [BossView]
    let shards: Int
}

enum RiftBoss {
    /// So nah muss man am Riss sein, um beizutreten (wie `JOIN_RADIUS_M`)
    static let joinRadius: CLLocationDistance = 250
    static let purple = Color(red: 0.7, green: 0.36, blue: 1.0)
    static let imageName = "RissWaechter"
    static let mapSheetName = "RissWaechterMapSheet"

    static func date(_ iso: String?) -> Date? {
        guard let iso else { return nil }
        return ISO8601DateFormatter.chaos.date(from: iso) ?? ISO8601DateFormatter().date(from: iso)
    }

    static func load() async throws -> BossNearby {
        let (data, response) = try await API.data(from: BackendConfig.apiURL("api/bosses/nearby"))
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { return BossNearby(bosses: [], shards: 0) }
        return try JSONDecoder().decode(BossNearby.self, from: data)
    }
}

/// Nachrichten vom Server während des Kampfs.
enum BossMessage: Equatable {
    case state(bossId: Int64, hp: Int, maxHp: Int, phase: String, fighters: Int, minFighters: Int, fightEndsAt: Date?)
    case phase(bossId: Int64, phase: String, roar: Bool)
    case slam(bossId: Int64, ms: Int)
    case finale(bossId: Int64, seconds: Double)
    /// `damage`/`rank`/`ranked`: eigener Schaden und Platz unter den Kämpfern (0 = vom Server nicht mitgeschickt)
    case end(bossId: Int64, defeated: Bool, shards: Int, coins: Int, damage: Int = 0, rank: Int = 0, ranked: Int = 0)
    case rejected(bossId: Int64, reason: String)
    /// Schwachstelle leuchtet an Position x/y (0…1 im Boss-Bild) für ms Millisekunden
    case weakspot(bossId: Int64, spotId: Int64, x: Double, y: Double, ms: Int)
    case crit(bossId: Int64, spotId: Int64, damage: Int)
    case question(bossId: Int64, questionId: Int64, text: String, options: [String], ms: Int)
    case answerResult(bossId: Int64, questionId: Int64, correct: Bool, correctIndex: Int, damage: Int)

    init?(json: [String: Any]) {
        guard let type = json["type"] as? String, let id = (json["bossId"] as? NSNumber)?.int64Value else { return nil }
        let int = { (k: String) in (json[k] as? NSNumber)?.intValue ?? 0 }
        switch type {
        case "boss-state":
            self = .state(bossId: id, hp: int("hp"), maxHp: int("maxHp"), phase: json["phase"] as? String ?? "WAITING",
                          fighters: int("fighters"), minFighters: int("minFighters"), fightEndsAt: RiftBoss.date(json["fightEndsAt"] as? String))
        case "boss-phase":
            self = .phase(bossId: id, phase: json["phase"] as? String ?? "", roar: json["roar"] as? Bool ?? false)
        case "boss-slam":
            self = .slam(bossId: id, ms: int("ms"))
        case "boss-finale":
            self = .finale(bossId: id, seconds: (json["seconds"] as? NSNumber)?.doubleValue ?? 6)
        case "boss-end":
            self = .end(bossId: id, defeated: json["result"] as? String == "DEFEATED", shards: int("shards"), coins: int("coins"),
                        damage: int("damage"), rank: int("rank"), ranked: int("ranked"))
        case "boss-rejected":
            self = .rejected(bossId: id, reason: json["reason"] as? String ?? "")
        case "boss-weakspot":
            self = .weakspot(bossId: id, spotId: (json["spotId"] as? NSNumber)?.int64Value ?? 0,
                             x: (json["x"] as? NSNumber)?.doubleValue ?? 0.5, y: (json["y"] as? NSNumber)?.doubleValue ?? 0.5, ms: int("ms"))
        case "boss-crit":
            self = .crit(bossId: id, spotId: (json["spotId"] as? NSNumber)?.int64Value ?? 0, damage: int("damage"))
        case "boss-question":
            self = .question(bossId: id, questionId: (json["questionId"] as? NSNumber)?.int64Value ?? 0,
                             text: json["text"] as? String ?? "", options: json["options"] as? [String] ?? [], ms: int("ms"))
        case "boss-answer-result":
            self = .answerResult(bossId: id, questionId: (json["questionId"] as? NSNumber)?.int64Value ?? 0,
                                 correct: json["correct"] as? Bool ?? false, correctIndex: int("correctIndex"), damage: int("damage"))
        default:
            return nil
        }
    }

    var bossId: Int64 {
        switch self {
        case .state(let id, _, _, _, _, _, _), .phase(let id, _, _), .slam(let id, _), .finale(let id, _),
             .end(let id, _, _, _, _, _, _), .rejected(let id, _), .weakspot(let id, _, _, _, _), .crit(let id, _, _),
             .question(let id, _, _, _, _), .answerResult(let id, _, _, _, _): return id
        }
    }
}

/// Was der 3D-Boss gerade tun soll. Die Bühne (`BossStage`) spielt jedes Ereignis genau einmal ab – `id` zählt hoch.
struct BossStageEvent: Equatable {
    enum Kind: Equatable {
        /// Der Kampf beginnt: er brüllt
        case fightStart
        case hit
        /// Schwachstelle getroffen oder Riss-Frage richtig: er taumelt
        case crit
        /// Riss-Schlag: er holt aus und schlägt nach `seconds` zu
        case slamWindup(seconds: Double)
        /// Einschlag – `hitPlayer`: der Spieler ist nicht ausgewichen
        case slamImpact(hitPlayer: Bool)
        case dodge(left: Bool)
        /// Raserei – `roar`: Finale verpatzt, er brüllt zurück und heilt sich
        case rage(roar: Bool)
        case finale
        case heal
        case defeated
        case escaped
    }

    let kind: Kind
    let id: Int
}

/// Zustand eines Kampfs in der App.
/// Bewusst `nonisolated` wie `AvatarCustomizationStore`: sonst stürzt das Freigeben ab (malloc-Fehler im deinit).
nonisolated final class BossFightModel: ObservableObject {
    enum Stage: Equatable { case waiting, fight, rage, finale, won(shards: Int, coins: Int), escaped, rejected(String) }

    let bossId: Int64
    @Published var hp: Int
    @Published var maxHp: Int
    @Published var fighters = 1
    @Published var minFighters = 2
    @Published var stage: Stage = .waiting
    @Published var fightEndsAt: Date?
    /// Riss-Schlag: bis wann man ausweichen muss
    @Published var slamDeadline: Date?
    /// Finale: bis wann alle schreien müssen
    @Published var finaleDeadline: Date?
    @Published var roared = false
    /// Dem laufenden Riss-Schlag schon ausgewichen
    @Published var slamDodged = false
    /// Vom Riss-Schlag getroffen: bis dahin macht man nur halben Schaden (wie `debuffTime` am Server)
    @Published var debuffUntil: Date?
    /// Ereignisse für den 3D-Boss (nur die letzten paar)
    @Published private(set) var stageEvents: [BossStageEvent] = []
    /// Großer Schriftzug bei einem Phasenwechsel ("RASEREI!")
    @Published var banner: Banner?
    /// Nach dem Sieg: eigener Schaden und Platz unter den Kämpfern (nil = Server hat es nicht mitgeschickt)
    @Published var ownDamage: Int?
    @Published var rank: Int?
    @Published var ranked: Int?

    /// So viel früher endet das Ausweichen in der App – der Server zählt ab dem Abschicken, nicht ab der Ankunft
    static let slamSafety: TimeInterval = 0.15
    static let debuffSeconds: TimeInterval = 10

    struct Banner: Equatable { let id: Int; let title: String; let text: String; let until: Date }

    struct WeakSpot: Equatable { let id: Int64; let x: Double; let y: Double; let deadline: Date }
    struct Question: Equatable {
        let id: Int64; let text: String; let options: [String]; let deadline: Date
        var picked: Int? = nil
        var correctIndex: Int? = nil
    }
    /// Schwebende Schadenszahl ("-120", "+100")
    struct Pop: Identifiable, Equatable { let id: Int; let text: String; let big: Bool; let heal: Bool; let x: Double; var bad = false }

    @Published var weakSpot: WeakSpot?
    @Published var question: Question?
    @Published var pops: [Pop] = []
    private var popCounter = 0
    private var eventCounter = 0
    /// Schon als "KRITISCH"/"RICHTIG" angezeigt → die gleiche Änderung im nächsten Stand nicht nochmal zeigen
    private var shownChange: Int?

    func pop(_ text: String, big: Bool = false, heal: Bool = false, bad: Bool = false, x: Double = 0.5) {
        popCounter += 1
        pops.append(Pop(id: popCounter, text: text, big: big, heal: heal, x: x, bad: bad))
        if pops.count > 8 { pops.removeFirst(pops.count - 8) }
    }

    func emit(_ kind: BossStageEvent.Kind) {
        eventCounter += 1
        stageEvents.append(BossStageEvent(kind: kind, id: eventCounter))
        if stageEvents.count > 16 { stageEvents.removeFirst(stageEvents.count - 16) }
    }

    private func show(_ title: String, _ text: String, now: Date) {
        banner = Banner(id: eventCounter, title: title, text: text, until: now.addingTimeInterval(2.2))
    }

    /// Phasenwechsel: der 3D-Boss reagiert, ein Schriftzug sagt, was jetzt zu tun ist.
    private func enter(_ new: Stage, roar: Bool = false, now: Date) {
        guard new != stage || roar else { return }
        let old = stage
        stage = new
        switch new {
        case .fight:
            guard old == .waiting else { return }
            emit(.fightStart)
            show("KAMPF!", "Tippt ihn an und schüttelt das Handy!", now: now)
        case .rage:
            emit(.rage(roar: roar))
            if roar {
                show("ER BRÜLLT ZURÜCK!", "Nicht laut genug – er heilt sich", now: now)
            } else {
                show("RASEREI!", "Holt er aus: zur Seite wischen!", now: now)
            }
        case .finale:
            emit(.finale)
            show("FINALE!", "Alle schreien – gleichzeitig!", now: now)
        case .won:
            hp = 0   // nach dem letzten Treffer schickt der Server keinen Stand mehr
            banner = nil
            emit(.defeated)
        case .escaped:
            banner = nil
            emit(.escaped)
        case .waiting, .rejected:
            break
        }
    }

    /// Ausweichen (zur Seite wischen) – zählt nur, solange er ausholt. true = dem Server melden.
    @discardableResult
    func dodge(left: Bool, now: Date = Date()) -> Bool {
        guard let deadline = slamDeadline, deadline > now, !slamDodged else { return false }
        slamDodged = true
        emit(.dodge(left: left))
        return true
    }

    /// Der Riss-Schlag schlägt ein: wer nicht ausgewichen ist, ist eine Weile geschwächt.
    func resolveSlam(_ deadline: Date, now: Date = Date()) {
        guard slamDeadline == deadline else { return }
        slamDeadline = nil
        emit(.slamImpact(hitPlayer: !slamDodged))
        if slamDodged {
            pop("AUSGEWICHEN!", big: true)
        } else {
            debuffUntil = now.addingTimeInterval(Self.debuffSeconds)
            pop("GETROFFEN!", big: true, bad: true)
        }
    }

    /// Antwort auf die Riss-Frage gewählt (Ergebnis kommt vom Server)
    func pick(_ index: Int) { question?.picked = index }

    init(boss: BossView) {
        bossId = boss.id
        hp = boss.hp
        maxHp = boss.maxHp
        fighters = boss.fighters
        minFighters = boss.minFighters
    }

    func apply(_ message: BossMessage, now: Date = Date()) {
        guard message.bossId == bossId else { return }
        switch message {
        case let .state(_, hp, maxHp, phase, fighters, minFighters, fightEndsAt):
            let change = hp - self.hp
            if change != 0, change == shownChange {
                shownChange = nil
            } else if change < 0 {
                emit(.hit)
                pop("-\(-change)", x: Double.random(in: 0.3...0.7))
            } else if change > 0, stage == .rage || stage == .fight {
                emit(.heal)
                pop("+\(change)", heal: true, x: Double.random(in: 0.3...0.7))
            }
            self.hp = hp
            self.maxHp = maxHp
            self.fighters = fighters
            self.minFighters = minFighters
            self.fightEndsAt = fightEndsAt ?? self.fightEndsAt
            if case .won = stage { return }
            if stage == .escaped { return }
            switch phase {
            case "FIGHT": enter(.fight, now: now)
            case "RAGE": if stage != .finale { enter(.rage, now: now) }
            case "FINALE": enter(.finale, now: now)
            default: stage = .waiting
            }
        case let .phase(_, phase, roar):
            roared = roar
            if phase == "RAGE" {
                finaleDeadline = nil
                enter(.rage, roar: roar, now: now)
            }
        case let .slam(_, ms):
            let seconds = max(0.3, Double(ms) / 1000 - Self.slamSafety)
            let deadline = now.addingTimeInterval(seconds)
            slamDeadline = deadline
            slamDodged = false
            emit(.slamWindup(seconds: seconds))
            DispatchQueue.main.asyncAfter(deadline: .now() + seconds) { [weak self] in self?.resolveSlam(deadline) }
        case let .finale(_, seconds):
            slamDeadline = nil
            finaleDeadline = now.addingTimeInterval(seconds)
            enter(.finale, now: now)
        case let .end(_, defeated, shards, coins, damage, rank, ranked):
            slamDeadline = nil
            finaleDeadline = nil
            if defeated, rank > 0 {
                ownDamage = damage
                self.rank = rank
                self.ranked = ranked
            }
            enter(defeated ? .won(shards: shards, coins: coins) : .escaped, now: now)
        case let .rejected(_, reason):
            stage = .rejected(reason)
        case let .weakspot(_, spotId, x, y, ms):
            weakSpot = WeakSpot(id: spotId, x: x, y: y, deadline: now.addingTimeInterval(Double(ms) / 1000))
        case let .crit(_, spotId, damage):
            if weakSpot?.id == spotId { weakSpot = nil }
            shownChange = -damage
            emit(.crit)
            pop("KRITISCH -\(damage)", big: true, x: 0.5)
        case let .question(_, questionId, text, options, ms):
            question = Question(id: questionId, text: text, options: options, deadline: now.addingTimeInterval(Double(ms) / 1000))
        case let .answerResult(_, questionId, correct, correctIndex, damage):
            guard question?.id == questionId else { return }
            question?.correctIndex = correctIndex
            shownChange = -damage
            emit(correct ? .crit : .heal)
            pop(correct ? "RICHTIG -\(damage)" : "FALSCH +\(-damage)", big: true, heal: !correct)
        }
    }
}

/// Riss-Wächter auf der Karte: großes Sprite über einem violetten Riss, Lebensbalken und Kämpfer-Zahl.
struct BossMapPin: View {
    let boss: BossView

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 12, paused: reduceMotion)) { context in
            let t = context.date.timeIntervalSinceReferenceDate
            let pulse = reduceMotion ? 0.5 : (sin(t * 3) + 1) / 2
            VStack(spacing: 4) {
                VStack(spacing: 2) {
                    Text("RISS-WÄCHTER")
                        .font(.system(size: 10, weight: .black, design: .rounded))
                        .foregroundColor(.white)
                    ProgressView(value: boss.hpFraction)
                        .tint(RiftBoss.purple)
                        .frame(width: 80)
                    Text("\(boss.fighters)/\(boss.minFighters) Kämpfer")
                        .font(.system(size: 9, weight: .bold, design: .rounded))
                        .foregroundColor(.white.opacity(0.85))
                }
                .padding(.horizontal, 8).padding(.vertical, 5)
                .background(Capsule().fill(Color.black.opacity(0.7)))

                ZStack(alignment: .bottom) {
                    // Lichtsäule aus dem Riss – von Weitem auf der Karte zu sehen
                    LinearGradient(colors: [RiftBoss.purple.opacity(0.0), RiftBoss.purple.opacity(0.55 + 0.25 * pulse), RiftBoss.purple.opacity(0.9)],
                                   startPoint: .top, endPoint: .bottom)
                        .frame(width: 46 + 10 * pulse, height: 300)
                        .blur(radius: 8)
                        .offset(y: -20)
                    Ellipse()
                        .fill(RadialGradient(colors: [RiftBoss.purple.opacity(0.95), .clear], center: .center, startRadius: 2, endRadius: 95))
                        .frame(width: 190 + 24 * pulse, height: (190 + 24 * pulse) * MapVibe.groundRatio)
                    Ellipse()
                        .stroke(Color.challengrYellow.opacity(0.8), lineWidth: 3)
                        .frame(width: 120, height: 120 * MapVibe.groundRatio)
                    if let frame = MapSprites.frame(sheet: RiftBoss.mapSheetName, at: reduceMotion ? 0 : Int(t * 8)) {
                        Image(uiImage: frame)
                            .resizable()
                            .scaledToFit()
                            .frame(height: 215)
                            .shadow(color: RiftBoss.purple, radius: 12)
                            .offset(y: -10)
                    }
                }
            }
        }
        .accessibilityElement()
        .accessibilityLabel("Riss-Wächter bei \(boss.place), \(boss.fighters) von \(boss.minFighters) Kämpfern")
    }
}

extension MapSprites {
    private static var sheetCache: [String: [UIImage]] = [:]

    /// Einzelbilder eines beliebigen Sprite-Sheets (z. B. Boss) mit `GameCharacter.mapSheetFrames` Bildern.
    static func frame(sheet name: String, at index: Int) -> UIImage? {
        if sheetCache[name] == nil, let sheet = UIImage(named: name)?.cgImage {
            let count = GameCharacter.mapSheetFrames, w = sheet.width / count
            sheetCache[name] = (0..<count).compactMap { i in
                sheet.cropping(to: CGRect(x: i * w, y: 0, width: w, height: sheet.height)).map { UIImage(cgImage: $0) }
            }
        }
        guard let frames = sheetCache[name], !frames.isEmpty else { return nil }
        return frames[index % frames.count]
    }
}
