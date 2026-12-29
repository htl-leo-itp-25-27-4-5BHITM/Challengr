import Foundation
import Combine

final class GameSocketService: ObservableObject {

    private static let ownershipQueue = DispatchQueue(label: "gamesocket.ownership.queue")
    private static var activeOwnerByPlayerId: [String: UUID] = [:]

    // MARK: - Configuration (Konfiguration)

    private let playerId: String
    private let instanceId = UUID()
    private var webSocketTask: URLSessionWebSocketTask?
    private let urlSession = URLSession(configuration: .default)
    private var reconnectWorkItem: DispatchWorkItem?
    private var isManualDisconnect = false
    private var reconnectAttempt: Int = 0
    private var pendingMessages: [String] = []
    private let maxPendingMessages = 30
    private var pingTimer: DispatchSourceTimer?

    // MARK: - Event callbacks (Event-Callbacks)

    /// Called when a battle request arrives (Aufgerufen bei Battle-Anfrage)
    /// Parameters: battleId, fromId, toId, challengeId, challengeText, challengeCategory, targetLat, targetLon
    /// challengeText/challengeCategory come from the backend (nil for older backends).
    var onChallengeReceived: ((Int64, String, String, Int64, String?, String?, Double?, Double?) -> Void)?
    /// Called when a battle reaches ACCEPTED (Aufgerufen bei Status ACCEPTED)
    var onBattleAccepted: ((Int64) -> Void)?
    /// Laufendes Battle nach einem Neustart: battleId, fromId, toId, challengeId, text, category, status
    var onBattleRunning: ((Int64, String, String, Int64, String?, String?, String) -> Void)?
    /// Called when the battle is ready for voting (Bereit fürs Voting)
    var onReadyForVoting: ((Int64) -> Void)?
    /// Called on generic status updates (Generische Status-Updates)
    var onBattleUpdatedStatus: ((Int64, String) -> Void)?
    /// Called when the backend refuses a new challenge (z.B. schon offene Anfrage). Parameter: reason
    var onBattleRejected: ((String) -> Void)?
    /// Called when battle is pending (Battle pending)
    var onBattlePending: ((Int64) -> Void)?
    /// Called when a knowledge question arrives (Wissensfrage empfangen)
    /// battleId, question, time limit in seconds (nil for old backends)
    var onKnowledgeQuestion: ((Int64, ChallengeDTO, Int?) -> Void)?
    /// battleId, correct – the player's own answer was checked (wrong answers only)
    var onKnowledgeAnswerFeedback: ((Int64, Bool) -> Void)?

    // MARK: - Realtime social / map callbacks

    /// Friend request created/resend (both sender and receiver get it)
    var onFriendRequestCreated: ((Int64, String, String) -> Void)?
    /// Friend request status changed (ACCEPTED/DECLINED)
    var onFriendRequestUpdated: ((Int64, String, String, String) -> Void)?
    /// Friendship removed (both sides get it)
    var onFriendRemoved: ((String, String) -> Void)?
    /// Any player updated their position; clients can decide if it matters (friends/radius)
    var onPlayerPositionUpdated: ((String, Double?, Double?) -> Void)?



    
    init(playerId: String) {
        self.playerId = playerId
    }
    
    var onBattleResult: ((BattleResultData) -> Void)?
    private var lastResultBattleId: Int64?
    /// Dasselbe Konto ist auf einem anderen Gerät offen; verbindet sich erst wieder mit `connect()`
    var onReplaced: (() -> Void)?
    private(set) var isReplaced = false
    private static let closedReplaced = 4001
    /// Emote von einem anderen Spieler: fromId, Emoji/Sticker, battleId (nil = auf der Karte)
    var onEmote: ((String, EmoteEvent, Int64?) -> Void)?
    /// Neuer Stand eines Stickers nach dem Verschicken: stickerId, wie viele noch übrig sind
    var onStickerStock: ((String, Int) -> Void)?
    /// Ein Freund hat ein Geschenk geschickt: fromId
    var onGiftReceived: ((String) -> Void)?
    /// Quiz-Show (Liga Wissen)
    var onQuizQuestion: ((QuizQuestion) -> Void)?
    var onQuizRoundResult: ((QuizRoundResult) -> Void)?
    var onQuizOpponentAnswered: ((Int64, Int) -> Void)?
    /// Friendly: der Gegner hat "Geschafft" getippt
    var onOpponentFinished: ((Int64) -> Void)?

    /// Modus je Battle (aus battle-requested/-running). Nur auf dem Main-Thread lesen.
    private(set) var modeByBattle: [Int64: BattleMode] = [:]

    /// Noch freie gewertete Liga-Battles des Paars, das angefragte mitgezählt (0 = ohne Wertung; fehlt bei Friendly).
    private(set) var ratedLeftByBattle: [Int64: Int] = [:]

    /// Spieler (Name + Figur) je Battle, aus battle-requested/-running. Nur auf dem Main-Thread lesen.
    private(set) var participantsByBattle: [Int64: BattleParticipants] = [:]
    /// Challenge je Battle (für die Revanche im Friendly). Nur auf dem Main-Thread lesen.
    private(set) var challengeIdByBattle: [Int64: Int64] = [:]
    /// Zielpunkt und Abgabe-Status laufender Battles nach einem Neustart.
    private(set) var runningExtras: [Int64: RunningBattleExtras] = [:]

    private func claimSocketOwnership() {
        Self.ownershipQueue.sync {
            Self.activeOwnerByPlayerId[playerId] = instanceId
        }
    }

    private func releaseSocketOwnershipIfNeeded() {
        Self.ownershipQueue.sync {
            if Self.activeOwnerByPlayerId[playerId] == instanceId {
                Self.activeOwnerByPlayerId[playerId] = nil
            }
        }
    }

    private func isCurrentOwner() -> Bool {
        Self.ownershipQueue.sync {
            Self.activeOwnerByPlayerId[playerId] == instanceId
        }
    }

    private func openConnectionIfNeeded() {
        guard webSocketTask == nil else { return }

        // Login beim Verbindungsaufbau (A4): abgelaufenes Token vorher erneuern
        if AuthSession.shared.needsRefresh() {
            Task { [weak self] in
                await AuthSession.shared.refreshIfNeeded()
                await MainActor.run { self?.openAuthorizedConnection() }
            }
            return
        }
        openAuthorizedConnection()
    }

    private func openAuthorizedConnection() {
        guard webSocketTask == nil, !isManualDisconnect else { return }
        var request = URLRequest(url: BackendConfig.gameWebSocketURL())
        AuthSession.shared.authorize(&request)
        let task = urlSession.webSocketTask(with: request)
        webSocketTask = task
        task.resume()

        print("🔌 WS connect für Player \(playerId)")

        startPing()
        receive(on: task)

        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) { [weak self] in
            self?.flushPendingMessages()
        }
    }

    // MARK: - Connect / Disconnect (Verbinden / Trennen)

    func connect() {
        isManualDisconnect = false
        isReplaced = false
        reconnectWorkItem?.cancel()
        reconnectWorkItem = nil
        claimSocketOwnership()
        openConnectionIfNeeded()
    }

    private func flushPendingMessages() {
        guard let task = webSocketTask else { return }
        guard !pendingMessages.isEmpty else { return }

        let toSend = pendingMessages
        pendingMessages.removeAll()
        print("📦 WS flush queued messages: \(toSend.count)")

        for text in toSend {
            task.send(.string(text)) { error in
                if let error = error {
                    print("❌ WS flush send error:", error)
                    guard self.webSocketTask === task else { return }
                    self.webSocketTask = nil
                    self.scheduleReconnect()
                }
            }
        }
    }

    func disconnect() {
        isManualDisconnect = true
        reconnectWorkItem?.cancel()
        reconnectWorkItem = nil
        reconnectAttempt = 0
        stopPing()
        webSocketTask?.cancel(with: .goingAway, reason: nil)
        webSocketTask = nil
        releaseSocketOwnershipIfNeeded()
    }

    private func scheduleReconnect() {
        guard !isManualDisconnect else { return }
        guard isCurrentOwner() else { return }
        guard reconnectWorkItem == nil else { return }

        stopPing()

        // Cancel any existing task so we always reconnect from a clean state.
        webSocketTask?.cancel(with: .goingAway, reason: nil)
        webSocketTask = nil

        reconnectAttempt = min(reconnectAttempt + 1, 6)
        // 1s, 2s, 4s, 8s, 16s, 30s...
        let delay = min(pow(2.0, Double(reconnectAttempt - 1)), 30.0)

        let work = DispatchWorkItem { [weak self] in
            guard let self else { return }
            self.reconnectWorkItem = nil
            guard self.isCurrentOwner(), !self.isManualDisconnect else { return }
            self.openConnectionIfNeeded()
        }

        reconnectWorkItem = work
        DispatchQueue.main.asyncAfter(deadline: .now() + delay, execute: work)
        print("🔁 WS reconnect scheduled for player \(playerId) in \(delay)s (attempt \(reconnectAttempt))")
    }

    // MARK: - Keepalive ping

    private func startPing() {
        stopPing()

        let timer = DispatchSource.makeTimerSource(queue: .main)
        timer.schedule(deadline: .now() + 10, repeating: 10)
        timer.setEventHandler { [weak self] in
            guard let self else { return }
            self.sendPing()
        }
        pingTimer = timer
        timer.resume()
    }

    private func stopPing() {
        pingTimer?.setEventHandler {}
        pingTimer?.cancel()
        pingTimer = nil
    }

    private func sendPing() {
        guard let task = webSocketTask else { return }
        task.sendPing { [weak self] error in
            guard let self else { return }
            if let error {
                print("🏓 WS ping failed:", error)
                self.webSocketTask = nil
                self.scheduleReconnect()
            }
        }
    }

    // MARK: - Send messages (Senden)

    /// Herausfordern. Liga: der Server wählt die Challenge (challengeId nil). Friendly: gewählte Challenge.
    func sendCreateBattle(fromId: String, toId: String, mode: BattleMode = .friendly, challengeId: Int64? = nil) {
        var payload: [String: Any] = [
            "type": "create-battle",
            "fromId": fromId,
            "toId": toId,
            "mode": mode.rawValue
        ]
        if let challengeId { payload["challengeId"] = challengeId }
        send(json: payload)
    }

    /// Antwort in der Quiz-Show (Runde ab 1).
    func sendQuizAnswer(battleId: Int64, round: Int, answerIndex: Int) {
        send(json: ["type": "quiz-answer", "battleId": battleId, "round": round, "answerIndex": answerIndex])
    }

    /// Friendly ohne Messung: "Geschafft" – schaffen es beide, ist es unentschieden.
    func sendFriendlyFinished(battleId: Int64) {
        send(json: ["type": "friendly-finished", "battleId": battleId])
    }

    func sendUpdateBattleStatus(battleId: Int64, status: String) {
        let payload: [String: Any] = [
            "type": "update-battle-status",
            "battleId": battleId,
            "status": status
        ]
        send(json: payload)
    }

    private func send(json: [String: Any]) {
        guard let task = webSocketTask else {
            // Queue and auto-connect (prevents lost messages when connection isn't up yet)
            do {
                let data = try JSONSerialization.data(withJSONObject: json, options: [])
                let text = String(data: data, encoding: .utf8) ?? ""

                if pendingMessages.count >= maxPendingMessages {
                    pendingMessages.removeFirst()
                }
                pendingMessages.append(text)

                if let type = json["type"] as? String {
                    print("⚠️ WS not connected yet, queued (\(type))")
                } else {
                    print("⚠️ WS not connected yet, queued message")
                }

                // Try to connect if not connected
                connect()
            } catch {
                print("❌ JSON serialisation error:", error)
            }
            return
        }
        // Ensure the underlying task is running (at least resumed)
        // URLSessionWebSocketTask doesn't expose a public readyState, but we can
        // still try-catch send errors and log the task description for debugging.
        do {
            let data = try JSONSerialization.data(withJSONObject: json, options: [])
            let text = String(data: data, encoding: .utf8) ?? ""

            // Debug: log outgoing messages (helps verify button actions are really sending)
            if let type = json["type"] as? String {
                print("📤 WS send (\(type)): \(text)")
            } else {
                print("📤 WS send: \(text)")
            }

            task.send(.string(text)) { error in
                if let error = error {
                    print("❌ WS send error:", error)
                    // If send failed due to disconnected socket, nil out and schedule reconnect
                    self.webSocketTask = nil
                    self.scheduleReconnect()

                    // Queue the message so it can be sent after reconnect
                    if self.pendingMessages.count >= self.maxPendingMessages {
                        self.pendingMessages.removeFirst()
                    }
                    self.pendingMessages.append(text)
                } else {
                    print("✅ WS send ok")
                }
            }
        } catch {
            print("❌ JSON serialisation error:", error)
        }
    }
    
    func sendVote(battleId: Int64, winnerId: String, winnerName: String) {
        let payload: [String: Any] = [
            "type": "battle-vote",
            "battleId": battleId,
            "winnerId": winnerId,       // eindeutig, auch bei gleichen Namen
            "winnerName": winnerName    // nur noch für ältere Backends
        ]
        send(json: payload)
    }
    
    /// Emote an einen Spieler: im Battle (battleId) an den Gegner, sonst an den angetippten Spieler auf der Karte.
    /// Bei einem Sticker bleibt `emoji` als Ersatz für alte App-Versionen drin.
    func sendEmote(toId: String, emoji: String, sticker: String? = nil, battleId: Int64? = nil) {
        var payload: [String: Any] = ["type": "send-emote", "toId": toId, "emoji": emoji]
        if let sticker { payload["sticker"] = sticker }
        if let battleId { payload["battleId"] = battleId }
        send(json: payload)
    }

    func sendKnowledgeAnswer(battleId: Int64, answerIndex: Int) {
        let payload: [String: Any] = [
            "type": "battle-answer",
            "battleId": battleId,
            "answerIndex": answerIndex
        ]
        send(json: payload)
    }
    
    func sendSprintResult(battleId: Int64, distance: Double) {
        let payload: [String: Any] = [
            "type": "sprint-result",
            "battleId": battleId,
            "distance": distance
        ]
        print("📤 sendSprintResult:", payload)    // Debug
        send(json: payload)
    }
    
    func sendLoudnessResult(battleId: Int64, loudness: Double) {
        let payload: [String: Any] = [
            "type": "loudness-result",
            "battleId": battleId,
            "loudness": loudness
        ]
        print("📤 sendLoudnessResult:", payload)    // Debug
        send(json: payload)
    }

    func sendShakeResult(battleId: Int64, shakes: Int) {
        let payload: [String: Any] = [
            "type": "shake-result",
            "battleId": battleId,
            "shakes": shakes
        ]
        print("📤 sendShakeResult:", payload)
        send(json: payload)
    }

    func sendPushupResult(battleId: Int64, reps: Int) {
        let payload: [String: Any] = [
            "type": "pushup-result",
            "battleId": battleId,
            "reps": reps
        ]
        print("📤 sendPushupResult:", payload)
        send(json: payload)
    }

    /// Neue Real-Life-Challenges: "country-result" (deviation), "reaction-result" (ms), "timing-result" (ms)
    func sendMetricResult(type: String, battleId: Int64, field: String, value: Double) {
        send(json: ["type": type, "battleId": battleId, field: value])
    }

    func sendCompassResult(battleId: Int64, distance: Double) {
        let payload: [String: Any] = [
            "type": "compass-result",
            "battleId": battleId,
            "distance": distance
        ]
        print("📤 sendCompassResult:", payload)
        send(json: payload)
    }

    func sendCameraResult(battleId: Int64, score: Double) {
        let payload: [String: Any] = [
            "type": "camera-result",
            "battleId": battleId,
            "score": score
        ]
        print("📤 sendCameraResult:", payload)
        send(json: payload)
    }

    // MARK: - Receive messages (Empfangen)

    private func receive(on task: URLSessionWebSocketTask) {
        task.receive { [weak self] result in
            guard let self else { return }
            switch result {
            case .failure(let error):
                print("WS receive error:", error)
                DispatchQueue.main.async {
                    guard self.webSocketTask === task else { return }
                    if task.closeCode.rawValue == Self.closedReplaced {
                        // Sonst werfen sich zwei Handys mit demselben Konto abwechselnd raus
                        self.disconnect()
                        self.isReplaced = true
                        self.onReplaced?()
                        return
                    }
                    self.webSocketTask = nil
                    self.scheduleReconnect()
                }
                return
            case .success(let message):
                guard self.webSocketTask === task else { return }
                switch message {
                case .string(let text):
                    print("WS message:", text)
                    self.handleIncoming(text: text)
                case .data(let data):
                    print("WS binary, bytes:", data.count)
                @unknown default:
                    break
                }
            }
            self.receive(on: task)
        }
    }

    // Whenever we get any message, we know the socket is alive; flush any queued sends.
    /// Parses one server message and fires the matching callback.
    /// Internal (not private) so unit tests can feed JSON directly.
    func handleIncoming(text: String) {
        // Any incoming message proves the socket is alive.
        // Reset reconnect backoff so future disconnects start at attempt 1.
        reconnectAttempt = 0

        flushPendingMessages()

        guard let data = text.data(using: .utf8) else { return }
        do {
            guard let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let type = json["type"] as? String else {
                return
            }

            if type == "battle-requested" {
                let battleId    = (json["battleId"] as? NSNumber)?.int64Value ?? 0
                let fromId      = parsePlayerId(json["fromPlayerId"])
                let toId        = parsePlayerId(json["toPlayerId"])
                let challengeId = (json["challengeId"] as? NSNumber)?.int64Value ?? 0
                let challengeText     = json["challengeText"] as? String
                let challengeCategory = json["challengeCategory"] as? String

                let targetLat   = json["targetLatitude"] as? Double
                let targetLon   = json["targetLongitude"] as? Double

                print("🔹 battle-requested battle=\(battleId) challenge=\(challengeId) targetLat=\(targetLat as Any), targetLon=\(targetLon as Any)")
                let participants = BattleParticipants.parse(json)
                let mode = BattleMode(serverValue: json["mode"] as? String)
                let ratedLeft = json["ratedLeft"] as? Int

                DispatchQueue.main.async {
                    if let participants { self.participantsByBattle[battleId] = participants }
                    self.modeByBattle[battleId] = mode
                    self.ratedLeftByBattle[battleId] = ratedLeft
                    self.challengeIdByBattle[battleId] = challengeId
                    self.onChallengeReceived?(battleId, fromId, toId, challengeId, challengeText, challengeCategory, targetLat, targetLon)
                }
            }

            if type == "battle-running" {
                let battleId    = (json["battleId"] as? NSNumber)?.int64Value ?? 0
                let fromId      = parsePlayerId(json["fromPlayerId"])
                let toId        = parsePlayerId(json["toPlayerId"])
                let challengeId = (json["challengeId"] as? NSNumber)?.int64Value ?? 0
                let challengeText     = json["challengeText"] as? String
                let challengeCategory = json["challengeCategory"] as? String
                let status      = json["status"] as? String ?? "ACCEPTED"
                let participants = BattleParticipants.parse(json)
                let extras = RunningBattleExtras(
                    targetLatitude: json["targetLatitude"] as? Double,
                    targetLongitude: json["targetLongitude"] as? Double,
                    submitted: json["submitted"] as? Bool ?? false
                )
                let mode = BattleMode(serverValue: json["mode"] as? String)
                DispatchQueue.main.async {
                    if let participants { self.participantsByBattle[battleId] = participants }
                    self.modeByBattle[battleId] = mode
                    self.runningExtras[battleId] = extras
                    self.challengeIdByBattle[battleId] = challengeId
                    self.onBattleRunning?(battleId, fromId, toId, challengeId, challengeText, challengeCategory, status)
                }
            }

            // Friends realtime events
            if type == "friend-request-created" {
                let requestId = (json["requestId"] as? NSNumber)?.int64Value ?? 0
                let fromId = parsePlayerId(json["fromPlayerId"])
                let toId = parsePlayerId(json["toPlayerId"])
                DispatchQueue.main.async {
                    self.onFriendRequestCreated?(requestId, fromId, toId)
                }
            }

            if type == "friend-request-updated" {
                let requestId = (json["requestId"] as? NSNumber)?.int64Value ?? 0
                let fromId = parsePlayerId(json["fromPlayerId"])
                let toId = parsePlayerId(json["toPlayerId"])
                let status = json["status"] as? String ?? ""
                DispatchQueue.main.async {
                    self.onFriendRequestUpdated?(requestId, fromId, toId, status)
                }
            }

            if type == "friend-removed" {
                let playerId = parsePlayerId(json["playerId"])
                let friendId = parsePlayerId(json["friendId"])
                DispatchQueue.main.async {
                    self.onFriendRemoved?(playerId, friendId)
                }
            }

            // Position realtime events
            if type == "player-position-updated" {
                let pid = parsePlayerId(json["playerId"])
                let lat = json["latitude"] as? Double
                let lon = json["longitude"] as? Double
                DispatchQueue.main.async {
                    self.onPlayerPositionUpdated?(pid, lat, lon)
                }
            }

            if type == "battle-updated" {
                let battleId = (json["battleId"] as? NSNumber)?.int64Value ?? 0
                let status   = json["status"] as? String ?? ""

                print("🔁 battle-updated empfangen:", battleId, status)

                if status == "ACCEPTED" {
                    DispatchQueue.main.async { self.onBattleAccepted?(battleId) }
                } else if status == "READY_FOR_VOTING" {
                    DispatchQueue.main.async { self.onReadyForVoting?(battleId) }
                } else {
                    DispatchQueue.main.async {
                        self.onBattleUpdatedStatus?(battleId, status)
                    }
                }
            }

            if type == "battle-pending" {
                let battleId = (json["battleId"] as? NSNumber)?.int64Value ?? 0
                print("🔄 battle-pending empfangen:", battleId)   // <--
                DispatchQueue.main.async {
                    self.onBattlePending?(battleId)
                }
            }

            // Result after voting (Ergebnis nach Voting)
            if type == "battle-result" {
                let winnerName = PracticeBot.displayName(json["winnerName"] as? String ?? "", id: json["winnerId"] as? String)
                let loserName  = PracticeBot.displayName(json["loserName"]  as? String ?? "", id: json["loserId"]  as? String)
                let winnerDelta = json["winnerPointsDelta"] as? Int ?? 0
                let loserDelta  = json["loserPointsDelta"]  as? Int ?? 0
                let trashTalk   = json["trashTalk"] as? String ?? String(localized: "Good game!")
                let metrics = parseBattleMetrics(from: json)

                var result = BattleResultData(
                    winnerName: winnerName,
                    winnerAvatar: "opponentAvatar",
                    winnerPointsDelta: winnerDelta,
                    loserName: loserName,
                    loserAvatar: "ownAvatar",
                    loserPointsDelta: loserDelta,
                    trashTalk: trashTalk,
                    metrics: metrics
                )
                result.battleId = (json["battleId"] as? NSNumber)?.int64Value
                result.winnerId = json["winnerId"] as? String
                result.loserId  = json["loserId"] as? String
                result.outcome  = json["outcome"] as? String
                result.participants = BattleParticipants.parse(json, fromKey: "fromId", toKey: "toId")
                result.mode = BattleMode(serverValue: json["mode"] as? String)
                result.winnerSticker = Stickers.byId(json["winnerSticker"] as? String)
                result.bountyBonus = json["bountyBonus"] as? Int
                result.winnerLevelUp = json["winnerLevelUp"] as? Int
                result.secretUnlocked = json["secretUnlocked"] as? String
                result.rated = json["rated"] as? Bool
                if let quiz = json["quiz"] as? [String: Any] {
                    result.quizFromScore = quiz["fromScore"] as? Int
                    result.quizToScore = quiz["toScore"] as? Int
                }

                DispatchQueue.main.async {
                    // Nach einem Verbindungsabbruch liefert der Server das Ergebnis eventuell noch einmal
                    if let id = result.battleId {
                        if self.webSocketTask != nil { self.send(json: ["type": "result-received", "battleId": id]) }
                        guard id != self.lastResultBattleId else { return }
                        self.lastResultBattleId = id
                    }
                    self.onBattleResult?(result)
                }
            }

            if type == "quiz-question", let q = QuizQuestion.parse(json) {
                DispatchQueue.main.async { self.onQuizQuestion?(q) }
            }

            if type == "quiz-round-result", let r = QuizRoundResult.parse(json) {
                DispatchQueue.main.async { self.onQuizRoundResult?(r) }
            }

            if type == "quiz-opponent-answered" {
                let battleId = (json["battleId"] as? NSNumber)?.int64Value ?? 0
                let round = json["round"] as? Int ?? 0
                DispatchQueue.main.async { self.onQuizOpponentAnswered?(battleId, round) }
            }

            if type == "opponent-finished" {
                let battleId = (json["battleId"] as? NSNumber)?.int64Value ?? 0
                DispatchQueue.main.async { self.onOpponentFinished?(battleId) }
            }

            if type == "emote" {
                let fromId = parsePlayerId(json["fromId"])
                let emoji = json["emoji"] as? String ?? ""
                let battleId = (json["battleId"] as? NSNumber)?.int64Value
                guard !emoji.isEmpty else { return }
                // Sticker, den diese App-Version nicht kennt → einfach das Ersatz-Emoji zeigen
                let event = EmoteEvent(emoji: emoji, sticker: Stickers.byId(json["sticker"] as? String))
                DispatchQueue.main.async {
                    self.onEmote?(fromId, event, battleId)
                }
            }

            if type == "sticker-stock", let sticker = json["sticker"] as? String {
                let count = (json["count"] as? NSNumber)?.intValue ?? 0
                DispatchQueue.main.async { self.onStickerStock?(sticker, count) }
            }

            if type == "gift-received" {
                let fromId = parsePlayerId(json["fromPlayerId"])
                DispatchQueue.main.async { self.onGiftReceived?(fromId) }
            }

            if type == "battle-rejected" {
                let reason = json["reason"] as? String ?? String(localized: "Challenge nicht möglich")
                DispatchQueue.main.async {
                    self.onBattleRejected?(reason)
                }
            }

            if type == "battle-question" {
                let battleId = (json["battleId"] as? NSNumber)?.int64Value ?? 0

                guard let challengeJson = json["challenge"] as? [String: Any] else { return }

                let id       = (challengeJson["id"] as? NSNumber)?.int64Value ?? 0
                let text     = challengeJson["text"] as? String ?? ""
                let category = challengeJson["category"] as? String ?? ""
                let choices  = challengeJson["choices"] as? [String]
                let correct  = challengeJson["correctIndex"] as? Int

                let dto = ChallengeDTO(
                    id: id,
                    text: text,
                    category: category,
                    choices: choices,
                    correctIndex: correct
                )

                let timeLimit = (json["timeLimitSeconds"] as? NSNumber)?.intValue

                DispatchQueue.main.async {
                    self.onKnowledgeQuestion?(battleId, dto, timeLimit)
                }
            }

            if type == "battle-answer-feedback" {
                let battleId = (json["battleId"] as? NSNumber)?.int64Value ?? 0
                let correct  = json["correct"] as? Bool ?? false
                DispatchQueue.main.async {
                    self.onKnowledgeAnswerFeedback?(battleId, correct)
                }
            }

        } catch {
            print("Error parsing WS JSON:", error)
        }
    }

    deinit {
        disconnect()
    }

    private func parsePlayerId(_ value: Any?) -> String {
        if let str = value as? String { return str }
        if let num = value as? NSNumber { return num.stringValue }
        return ""
    }

    private func parseBattleMetrics(from json: [String: Any]) -> BattleMetrics? {
        guard let metricsJson = json["metrics"] as? [String: Any] else { return nil }

        let sprint = parseDoubleMetric(metricsJson["sprint"])
        let loudness = parseDoubleMetric(metricsJson["loudness"])
        let compass = parseDoubleMetric(metricsJson["compass"])
        let shake = parseIntMetric(metricsJson["shake"])
        let pushup = parseIntMetric(metricsJson["pushup"])
        let country = parseDoubleMetric(metricsJson["country"])
        let reaction = parseIntMetric(metricsJson["reaction"])
        let timing = parseIntMetric(metricsJson["timing"])

        if sprint == nil, loudness == nil, compass == nil, shake == nil, pushup == nil,
           country == nil, reaction == nil, timing == nil {
            return nil
        }

        return BattleMetrics(
            sprint: sprint,
            loudness: loudness,
            compass: compass,
            shake: shake,
            pushup: pushup,
            country: country,
            reaction: reaction,
            timing: timing
        )
    }

    private func parseDoubleMetric(_ value: Any?) -> BattleMetricPair<Double>? {
        guard let dict = value as? [String: Any],
              let winner = (dict["winner"] as? NSNumber)?.doubleValue,
              let loser = (dict["loser"] as? NSNumber)?.doubleValue else { return nil }
        return BattleMetricPair(winner: winner, loser: loser)
    }

    private func parseIntMetric(_ value: Any?) -> BattleMetricPair<Int>? {
        guard let dict = value as? [String: Any],
              let winner = (dict["winner"] as? NSNumber)?.intValue,
              let loser = (dict["loser"] as? NSNumber)?.intValue else { return nil }
        return BattleMetricPair(winner: winner, loser: loser)
    }
}
