import SwiftUI

/// Aufgaben: täglich neue Aufgaben (bringen Challengr Coins) und Events mit eigenen Challenges (z. B. Beta-Event → Figur).
struct QuestsView: View {
    enum Tab: String, CaseIterable, Identifiable {
        case daily = "Täglich"
        case events = "Events"
        var id: String { rawValue }
        var title: String {
            switch self {
            case .daily: return String(localized: "Täglich")
            case .events: return String(localized: "Events")
            }
        }
    }

    /// Nach dem Abholen einer Event-Figur direkt in die Figurenwahl
    var onOpenCharacter: (GameCharacter) -> Void = { _ in }
    /// Neuer Stand für die Zahl am Menü-Knopf
    var onBoardChanged: (QuestBoard) -> Void = { _ in }

    @Environment(\.dismiss) private var dismiss
    @Environment(\.dynamicTypeSize) private var typeSize
    @State var tab: Tab = .daily
    /// Vorbelegt nur für Vorschau/Tests – sonst lädt die Ansicht selbst
    @State var board: QuestBoard?
    var scrolls = true
    @State private var failed = false
    @State private var claiming: String?
    @State private var celebrate = false
    @State private var errorText: String?
    /// "Schau vorbei" bringt einen Sticker – der wird gleich groß gezeigt
    @State private var stickerReward: StickerReward?

    private let service = QuestService()

    var body: some View {
        ZStack {
            GameStyle.background.ignoresSafeArea()

            VStack(spacing: 0) {
                header
                tabPicker
                    .padding(.bottom, 14)

                if let board {
                    if scrolls {
                        ScrollView { content(board) }
                            .refreshable { await load() }
                    } else {
                        content(board)  // Testbilder: ImageRenderer zeichnet keine ScrollView
                        Spacer(minLength: 0)
                    }
                } else if failed {
                    Spacer()
                    VStack(spacing: 10) {
                        Text("Aufgaben konnten nicht geladen werden.")
                            .gameFont(.body, .bold)
                            .foregroundColor(.white)
                        GamePillButton(icon: "arrow.clockwise", title: String(localized: "Nochmal")) { Task { await load() } }
                    }
                    Spacer()
                } else {
                    Spacer()
                    ProgressView().tint(.white)
                    Spacer()
                }
            }

            if celebrate {
                ConfettiView().allowsHitTesting(false).ignoresSafeArea()
            }
        }
        .task { if board == nil { await load() } }
        .sheet(item: $stickerReward) { StickerRewardSheet(reward: $0) }
    }

    private func content(_ board: QuestBoard) -> some View {
        VStack(spacing: 12) {
            if let errorText {
                Text(errorText).gameFont(.small, .medium).foregroundColor(.challengrRed)
            }
            switch tab {
            case .daily: dailyList(board)
            case .events: eventList(board)
            }
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 20)
    }

    // MARK: - Kopf

    private var header: some View {
        GameHeader(String(localized: "AUFGABEN"), coins: board?.coins) { dismiss() }
    }

    private var tabPicker: some View {
        HStack(spacing: 4) {
            ForEach(Tab.allCases) { t in
                Button {
                    SoundManager.shared.play(.click)
                    withAnimation(.easeOut(duration: 0.2)) { tab = t }
                } label: {
                    HStack(spacing: 6) {
                        Text(t.title.uppercased())
                        if badge(for: t) > 0 {
                            Circle().fill(Color.challengrRed).frame(width: 8, height: 8)
                        }
                    }
                    .gameFont(.small, .black)
                    .tracking(0.8)
                    .foregroundColor(tab == t ? .challengrDark : .white.opacity(0.75))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
                    .background(Capsule().fill(tab == t ? Color.challengrYellow : .clear))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(tab == t ? .isSelected : [])
            }
        }
        .padding(4)
        .background(Capsule().fill(GameStyle.panelFill))
        .overlay(Capsule().stroke(GameStyle.panelStroke, lineWidth: 1))
        .padding(.horizontal, 16)
    }

    private func badge(for tab: Tab) -> Int {
        guard let board else { return 0 }
        switch tab {
        case .daily: return board.daily.filter { $0.done && !$0.claimed }.count
        case .events: return board.events.filter { $0.completed && !$0.claimed }.count
        }
    }

    // MARK: - Täglich

    @ViewBuilder
    private func dailyList(_ board: QuestBoard) -> some View {
        if let reset = board.resetDate {
            TimelineView(.periodic(from: .now, by: 60)) { ctx in
                Label("Neue Aufgaben in \(Self.duration(until: reset, now: ctx.date))", systemImage: "clock.fill")
                    .gameFont(.small, .bold)
                    .foregroundColor(GameStyle.secondaryText)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        ForEach(board.daily) { task in
            HStack(spacing: 12) {
                taskIcon(task)
                VStack(alignment: .leading, spacing: 6) {
                    Text(ServerText.localized(task.title))
                        .gameFont(.body, .black)
                        .foregroundColor(.white)
                    // Große Schrift: Belohnung in die Zeile des Balkens, der Titel braucht die ganze Breite
                    if typeSize > .xLarge {
                        HStack(spacing: 10) {
                            progressBar(task)
                            dailyAction(task)
                        }
                    } else {
                        progressBar(task)
                    }
                }
                if typeSize <= .xLarge {
                    Spacer(minLength: 4)
                    dailyAction(task)
                }
            }
            .gamePanel(padding: 12, cornerRadius: GameRadius.medium, highlight: task.done && !task.claimed ? .challengrYellow : nil)
            .opacity(task.claimed ? 0.6 : 1)
        }
        Text("Coins kannst du gegen Sticker-Pakete tauschen (Menü → Sticker oder Shop).")
            .gameFont(.small, .medium)
            .foregroundColor(GameStyle.secondaryText)
            .padding(.top, 4)
    }

    @ViewBuilder
    private func dailyAction(_ task: QuestTask) -> some View {
        if task.claimed {
            Image(systemName: "checkmark.circle.fill")
                .gameFont(.screenTitle, .medium)
                .foregroundStyle(.white, Color.challengrGreen)
                .accessibilityLabel("Abgeholt")
        } else if task.done {
            Button { claimDaily(task) } label: {
                HStack(spacing: 4) {
                    Image("MenuCoin").resizable().scaledToFit().frame(width: 16, height: 16)
                    Text("+\(task.coins)")
                    if task.sticker == true { stickerMark }
                }
            }
            .buttonStyle(GameButtonStyle(size: .small))
            .disabled(claiming != nil)
            .accessibilityLabel("\(task.coins) Coins\(task.sticker == true ? String(localized: " und einen Sticker") : "") abholen")
        } else {
            HStack(spacing: 3) {
                Image("MenuCoin").resizable().scaledToFit().frame(width: 14, height: 14).saturation(0.3)
                Text("\(task.coins)")
                if task.sticker == true { stickerMark }
            }
            .gameFont(.small, .black)
            .foregroundColor(GameStyle.secondaryText)
        }
    }

    /// "+ Sticker" an der Belohnung
    private var stickerMark: some View {
        HStack(spacing: 2) {
            Text("+")
            StickerImage(sticker: Stickers.all[0], size: 20)
        }
        .accessibilityHidden(true)
    }

    // MARK: - Events

    @ViewBuilder
    private func eventList(_ board: QuestBoard) -> some View {
        if board.events.isEmpty {
            GameEmptyState(
                title: String(localized: "Gerade läuft kein Event"),
                text: String(localized: "Bis zum nächsten bringen dir die Tagesaufgaben Coins."),
                actions: [.init(title: String(localized: "Zu den Tagesaufgaben"), icon: "checklist") {
                    withAnimation(.easeOut(duration: 0.2)) { tab = .daily }
                }]
            )
        }
        ForEach(board.events) { event in
            eventCard(event)
        }
    }

    private func eventCard(_ event: QuestEvent) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            // Kopf: Belohnung + Titel
            HStack(spacing: 14) {
                if let character = event.character {
                    Image(character.imageName)
                        .resizable().scaledToFit()
                        .frame(width: 92, height: 92)
                        .background(CharacterBackdrop(character: character).opacity(0.55))
                        .clipShape(RoundedRectangle(cornerRadius: GameRadius.medium, style: .continuous))
                        .saturation(event.claimed ? 1 : 0.85)
                }
                VStack(alignment: .leading, spacing: 4) {
                    Text("EVENT")
                        .gameFont(.caption, .black)
                        .tracking(1.5)
                        .foregroundColor(.challengrDark)
                        .padding(.horizontal, 8).padding(.vertical, 2)
                        .background(Capsule().fill(Color.challengrYellow))
                    Text(ServerText.localized(event.title))
                        .gameFont(.title, .black)
                        .foregroundColor(.white)
                        .fixedSize(horizontal: false, vertical: true)
                    Text(ServerText.localized(event.subtitle))
                        .gameFont(.small, .semibold)
                        .foregroundColor(GameStyle.secondaryText)
                        .fixedSize(horizontal: false, vertical: true)
                    if let end = event.endDate {
                        TimelineView(.periodic(from: .now, by: 60)) { ctx in
                            Label(event.active ? "Endet in \(Self.duration(until: end, now: ctx.date))" : "Event beendet",
                                  systemImage: "hourglass")
                                .gameFont(.caption, .bold)
                                .foregroundColor(event.active ? .challengrYellow : GameStyle.secondaryText)
                        }
                    }
                }
            }

            if let character = event.character {
                Text("Belohnung: \(character.displayName)\(event.rewardCoins > 0 ? String(localized: " + \(event.rewardCoins) Coins") : "")")
                    .gameFont(.small, .bold)
                    .foregroundColor(.white.opacity(0.85))
            }

            Text("\(event.doneCount)/\(event.tasks.count) CHALLENGES")
                .gameFont(.caption, .black)
                .tracking(1.2)
                .foregroundColor(GameStyle.secondaryText)

            ForEach(event.tasks) { task in
                HStack(spacing: 10) {
                    taskIcon(task, size: 34)
                    VStack(alignment: .leading, spacing: 5) {
                        Text(ServerText.localized(task.title))
                            .gameFont(.body, .bold)
                            .foregroundColor(.white)
                        progressBar(task)
                    }
                }
            }

            eventAction(event)
        }
        .gamePanel(padding: 14, cornerRadius: GameRadius.large, highlight: event.completed && !event.claimed ? .challengrYellow : nil)
    }

    @ViewBuilder
    private func eventAction(_ event: QuestEvent) -> some View {
        if event.claimed {
            if let character = event.character {
                GamePrimaryButton(title: String(localized: "\(character.displayName) auswählen")) {
                    dismiss()
                    onOpenCharacter(character)
                }
            }
        } else if event.completed {
            GamePrimaryButton(title: String(localized: "Belohnung abholen"), isLoading: claiming == event.id) {
                claimEvent(event)
            }
            .disabled(claiming != nil)
        } else if !event.active {
            Text("Leider nicht ganz geschafft – beim nächsten Event!")
                .gameFont(.small, .medium)
                .foregroundColor(GameStyle.secondaryText)
        }
    }

    // MARK: - Bausteine

    private func taskIcon(_ task: QuestTask, size: CGFloat = 42) -> some View {
        Image(systemName: task.done ? "checkmark" : task.icon)
            .font(.system(size: size * 0.4, weight: .black))
            .foregroundColor(task.done ? .white : .challengrYellow)
            .frame(width: size, height: size)
            .background(Circle().fill(task.done ? Color.challengrGreen : Color.white.opacity(0.08)))
            .accessibilityHidden(true)
    }

    private func progressBar(_ task: QuestTask) -> some View {
        HStack(spacing: 8) {
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.white.opacity(0.10))
                    Capsule()
                        .fill(task.done ? Color.challengrGreen : Color.challengrYellow)
                        .frame(width: max(6, geo.size.width * task.fraction))
                }
            }
            .frame(height: 7)
            Text("\(task.progress)/\(task.target)")
                .gameFont(.caption, .black)
                .foregroundColor(GameStyle.secondaryText)
                .monospacedDigit()
        }
        .accessibilityElement()
        .accessibilityLabel("\(task.progress) von \(task.target)")
    }

    /// "5 Std. 12 Min.", "3 Tage"
    static func duration(until end: Date, now: Date) -> String {
        let s = max(0, Int(end.timeIntervalSince(now)))
        let days = s / 86_400, hours = (s % 86_400) / 3600, minutes = (s % 3600) / 60
        if days >= 2 { return String(localized: "\(days) Tagen") }
        if days == 1 { return String(localized: "1 Tag \(hours) Std.") }
        if hours > 0 { return String(localized: "\(hours) Std. \(minutes) Min.") }
        return String(localized: "\(max(1, minutes)) Min.")
    }

    // MARK: - Laden und Abholen

    private func load() async {
        do {
            let loaded = try await service.load()
            board = loaded
            failed = false
            onBoardChanged(loaded)
        } catch {
            if board == nil { failed = true }
        }
    }

    private func claimDaily(_ task: QuestTask) {
        claiming = task.id
        Task {
            defer { claiming = nil }
            do {
                let updated = try await service.claimDaily(task.id)
                SoundManager.shared.play(.win)
                withAnimation(.spring(response: 0.4, dampingFraction: 0.8)) { board = updated }
                errorText = nil
                onBoardChanged(updated)
                if let sticker = Stickers.byId(updated.claimedSticker) {
                    StickerCollection.shared.received(sticker.id)
                    stickerReward = .single(sticker, from: String(localized: "Für's Vorbeischauen – morgen gibt's den nächsten."))
                }
            } catch {
                errorText = String(localized: "Abholen ging gerade nicht – zieh zum Neuladen nach unten.")
            }
        }
    }

    private func claimEvent(_ event: QuestEvent) {
        claiming = event.id
        Task {
            defer { claiming = nil }
            do {
                let updated = try await service.claimEvent(event.id)
                SoundManager.shared.play(.win)
                withAnimation(.spring(response: 0.4, dampingFraction: 0.8)) { board = updated }
                errorText = nil
                onBoardChanged(updated)
                celebrate = true
                try? await Task.sleep(for: .seconds(3))
                celebrate = false
            } catch {
                errorText = String(localized: "Abholen ging gerade nicht – zieh zum Neuladen nach unten.")
            }
        }
    }
}
