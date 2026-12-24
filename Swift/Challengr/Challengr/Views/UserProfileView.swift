//
//  UserProfileView.swift
//  Challengr
//
//  Created by Sebastian Lehner  on 04.03.26.
//
import SwiftUI
import Charts

// MARK: - Models (Modelle)

struct UserProfileData {
    let name: String
    let avatarImageName: String
    let rankName: String
    let dailyStreak: Int
    let totalChallenges: Int
    let wonChallenges: Int
    let points: Int
    /// Liga-Stände (nil bei alten Servern)
    /// Liga-Trophäen (nil bei alten Servern)
    var trophies: Int? = nil
}

private extension String {
    var isBlank: Bool {
        trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}

// MARK: - View (UI)

struct UserProfileView: View {
    var playerId: String = ""
    let data: UserProfileData
    let battleHistory: [BattleHistoryDTO]
    let profileStatusText: String?
    let profileBadges: [String]
    var rankColor: Color = .gray
    /// Stift neben dem Namen (öffnet "Name ändern"); nil = keiner
    var onEditName: (() -> Void)? = nil
    /// Nächster Schritt, solange noch nichts gespielt wurde (Profil zu, Üben auf)
    var onPractice: () -> Void = {}
    var onShowFriends: () -> Void = {}

    @State private var selectedDate: String? = nil
    @State private var selectedTrophies: Int? = nil
    @State private var isChartExpanded: Bool = true
    @State private var showCharacterEditor: Bool = false
    /// Verlauf eingeklappt: nur die letzten Battles, sonst wird das Profil endlos lang
    @State private var showAllBattles = false
    private static let collapsedBattleCount = 5

    @StateObject private var avatarStore = AvatarCustomizationStore()

    // MARK: - Body (Aufbau)

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                profileHero

                // Neu im Spiel: gleich unter der Figur der nächste Schritt, vor lauter Nullen
                if hasNoBattles { firstBattleState }

                HStack(spacing: 10) {
                    GameStatTile(icon: "flame.fill", value: "\(data.dailyStreak)", title: String(localized: "Streak"), color: .orange)
                    GameStatTile(icon: "flag.checkered", value: "\(data.totalChallenges)", title: String(localized: "Challenges"), color: .white)
                    GameStatTile(icon: "trophy.fill", value: "\(data.wonChallenges)", title: String(localized: "Siege"), color: .challengrYellow)
                    GameStatTile(icon: "percent", value: winRateText, title: String(localized: "Siegquote"), color: .challengrGreen)
                }
                .fixedSize(horizontal: false, vertical: true)

                leagueSection

                // Ohne Battles kein leerer Graph und keine leere Liste
                if hasNoBattles {
                    badgesSection
                } else {
                    trophyChart
                    badgesSection
                    battleDetailList(for: selectedDate)
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 4)
            .padding(.bottom, 24)
        }
        .background(GameStyle.background.ignoresSafeArea())
        .sheet(isPresented: $showCharacterEditor, onDismiss: { avatarStore.load() }) {
            CharacterEditorSheet(store: avatarStore, playerId: playerId)
        }
    }

    // MARK: - Noch kein Battle

    /// Auch die Statistik muss 0 sein: Ein leerer Verlauf allein kann ein Ladefehler sein.
    private var hasNoBattles: Bool { battleHistory.isEmpty && data.totalChallenges == 0 }

    /// Neu im Spiel am SE: kleinere Bühne, damit „Üben“ ohne Scrollen zu sehen ist
    private var compactHero: Bool { hasNoBattles && GameScreen.isSmall }

    private var firstBattleState: some View {
        GameEmptyState(
            character: PracticeBot.character,
            title: String(localized: "Dein erstes Battle wartet"),
            text: String(localized: "Tipp auf der Karte auf einen Spieler. Ist gerade niemand da, üb gegen den Trainings-Dummy."),
            actions: [
                .init(title: String(localized: "Üben"), icon: "dumbbell.fill", run: onPractice),
                .init(title: String(localized: "Freunde"), icon: "person.2.fill", quiet: true, run: onShowFriends)
            ]
        )
    }

    // MARK: - Liga (Trophäen)

    @ViewBuilder
    private var leagueSection: some View {
        if let trophies = data.trophies {
            HStack(spacing: 14) {
                Image(systemName: "trophy.fill")
                    .gameFont(.hero, .bold)
                    .foregroundColor(.challengrYellow)
                VStack(alignment: .leading, spacing: 4) {
                    // Rang in der Kopfzeile, damit die Trophäen darunter die ganze Breite haben
                    HStack {
                        Text("LIGA")
                            .gameFont(.caption, .black)
                            .tracking(1.2)
                            .foregroundColor(GameStyle.secondaryText)
                        Spacer(minLength: 8)
                        Text(data.rankName.uppercased())
                            .gameFont(.small, .black)
                            .foregroundColor(.challengrDark)
                            .lineLimit(1)
                            .fixedSize()
                            .padding(.horizontal, 10).padding(.vertical, 5)
                            .background(Capsule().fill(rankColor))
                    }
                    Text("\(trophies) Trophäen")
                        .gameFont(.screenTitle, .black)
                        .foregroundColor(.white)
                        .lineLimit(1)
                        .minimumScaleFactor(0.6)
                    Text("Quiz-Show und Real-Life zählen zusammen")
                        .gameFont(.caption, .semibold)
                        .foregroundColor(GameStyle.secondaryText)
                }
            }
            // Symbol, Trophäen und Rang nebeneinander: mehr Wachstum hat keinen Platz
            .dynamicTypeSize(...DynamicTypeSize.xLarge)
            .gamePanel(padding: 14, cornerRadius: GameRadius.medium, highlight: .challengrYellow)
            .accessibilityElement(children: .combine)
        }
    }

    // MARK: - Hero (Figur, Name, Rang)

    private var winRateText: String {
        guard data.totalChallenges > 0 else { return "–" }
        return "\(Int((Double(data.wonChallenges) / Double(data.totalChallenges) * 100).rounded()))%"
    }

    /// Bühne mit der eigenen 3D-Figur (zum Drehen wischen), darunter Name, Rang und Punkte.
    private var profileHero: some View {
        ZStack(alignment: .bottom) {
            RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous)
                .fill(RadialGradient(colors: [rankColor.opacity(0.55), Color.challengrDark.opacity(0.9)],
                                     center: .top, startRadius: 10, endRadius: 300))
            RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous)
                .stroke(rankColor.opacity(0.6), lineWidth: 2)

            VStack(spacing: 8) {
                Character3DView(character: avatarStore.selectedPreset.character ?? .current, allowsDragRotation: true)
                    .frame(height: compactHero ? 120 : 210)
                    .accessibilityLabel("Deine Figur")
                    .accessibilityHint("Zum Drehen wischen")

                HStack(spacing: 8) {
                    Text(data.name.uppercased())
                        .gameFont(.hero, .black)
                        .tracking(1)
                        .foregroundColor(.white)
                        .lineLimit(1)
                        .minimumScaleFactor(0.6)
                    if let onEditName {
                        Button(action: onEditName) {
                            Image(systemName: "pencil")
                                .gameFont(.body, .black)
                                .foregroundColor(.challengrDark)
                                .frame(width: 30, height: 30)
                                .background(Circle().fill(Color.challengrYellow))
                                .frame(width: 44, height: 44)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(GameTileStyle())
                        .accessibilityLabel("Name ändern")
                    }
                }

                // Passt nicht alles in eine Zeile, rutscht der Status darunter
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 8) {
                        rankAndTrophies
                        statusChip
                    }
                    VStack(spacing: 8) {
                        HStack(spacing: 8) { rankAndTrophies }
                        statusChip
                    }
                }
                .lineLimit(1)
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 16)
        }
        .frame(minHeight: compactHero ? 0 : 340)
        .overlay(alignment: .topTrailing) {
            Group {
                // Auf der kleinen Bühne läge der Knopf mit Text über dem Kopf der Figur
                if compactHero {
                    GameRoundButton(systemName: "paintbrush.pointed.fill", label: String(localized: "Figur")) { showCharacterEditor = true }
                } else {
                    GamePillButton(icon: "paintbrush.pointed.fill", title: String(localized: "Figur")) { showCharacterEditor = true }
                }
            }
            .padding(14)
        }
    }

    @ViewBuilder
    private var rankAndTrophies: some View {
        Text(data.rankName.uppercased())
            .gameFont(.small, .black)
            .tracking(1)
            .foregroundColor(.challengrDark)
            .fixedSize()
            .padding(.horizontal, 10).padding(.vertical, 5)
            .background(Capsule().fill(rankColor))
        Label("\(data.trophies ?? 0)", systemImage: "trophy.fill")
            .accessibilityLabel("\(data.trophies ?? 0) Trophäen")
            .gameFont(.body, .black)
            .foregroundColor(.challengrYellow)
            .fixedSize()
    }

    // MARK: - Trophy chart (Trophäenverlauf)

    private var trophyChart: some View {
        let sortedHistory = TrophyHistory.daily(battles: battleHistory, current: data.trophies ?? 0)

        return VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text("TROPHÄENVERLAUF")
                    .gameFont(.small, .black)
                    .tracking(1.2)
                    .foregroundColor(.secondary)
                Spacer()
                if !sortedHistory.isEmpty {
                    Button {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            isChartExpanded.toggle()
                        }
                    } label: {
                        Image(systemName: isChartExpanded ? "chevron.up" : "chevron.down")
                            .gameFont(.small, .bold)
                            .foregroundColor(.secondary)
                    }
                }
            }

            if sortedHistory.isEmpty {
                Text("Spiel Quiz-Show oder Real-Life gegen jemanden auf der Karte, dann siehst du hier deine Trophäen wachsen.")
                    .gameFont(.small, .medium)
                    .foregroundColor(GameStyle.secondaryText)
                    .frame(maxWidth: .infinity, alignment: .leading)
            } else if isChartExpanded {
                Chart(sortedHistory) { entry in
                    LineMark(
                        x: .value("Datum", entry.date),
                        y: .value("Trophäen", entry.trophies)
                    )
                    .foregroundStyle(
                        LinearGradient(
                            colors: [Color.accentColor, Color.challengrYellow],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                    )
                    .lineStyle(StrokeStyle(lineWidth: 3, lineCap: .round))

                    PointMark(
                        x: .value("Datum", entry.date),
                        y: .value("Trophäen", entry.trophies)
                    )
                    .foregroundStyle(entry.date == selectedDate ? Color.challengrYellow : Color.accentColor)
                    .symbolSize(entry.date == selectedDate ? 90 : 40)
                }
                // Rand links und rechts, sonst sind das erste und letzte Datum abgeschnitten
                .chartXScale(range: .plotDimension(padding: 20))
                .chartXAxis {
                    AxisMarks(values: axisDates(sortedHistory.map(\.date))) { value in
                        AxisGridLine()
                        AxisValueLabel {
                            if let day = value.as(String.self) {
                                Text(parseDate(day)?.formatted(.dateTime.day().month(.defaultDigits)) ?? day)
                                    .fixedSize()
                            }
                        }
                    }
                }
                .frame(height: 150)
                .chartOverlay { proxy in
                    GeometryReader { geometry in
                        let plotFrame = geometry[proxy.plotAreaFrame]
                        Rectangle()
                            .fill(.clear)
                            .contentShape(Rectangle())
                            .gesture(
                                DragGesture(minimumDistance: 0)
                                    .onChanged { value in
                                        let relativeX = value.location.x - plotFrame.minX
                                        if let date: String = proxy.value(atX: relativeX) {
                                            selectedDate = date
                                            selectedTrophies = sortedHistory.first { $0.date == date }?.trophies
                                        }
                                    }
                            )
                    }
                }
                .chartOverlay { proxy in
                    GeometryReader { geometry in
                        if let selectedDate,
                           let selectedTrophies,
                           let xPosition = proxy.position(forX: selectedDate),
                           let yPosition = proxy.position(forY: selectedTrophies) {
                            let plotFrame = geometry[proxy.plotAreaFrame]
                            let point = CGPoint(x: xPosition + plotFrame.minX, y: yPosition + plotFrame.minY)

                            Circle()
                                .fill(Color.challengrYellow)
                                .frame(width: 10, height: 10)
                                .position(point)

                            VStack(spacing: 2) {
                                Text(parseDate(selectedDate)?.formatted(date: .numeric, time: .omitted) ?? selectedDate)
                                    .gameFont(.caption, .semibold)
                                Text("\(selectedTrophies) Trophäen")
                                    .gameFont(.caption, .medium)
                            }
                            .padding(.horizontal, 8)
                            .padding(.vertical, 6)
                            .background(
                                RoundedRectangle(cornerRadius: GameRadius.small)
                                    .fill(GameStyle.panelFill)
                                    .shadow(color: .black.opacity(0.12), radius: 6, x: 0, y: 3)
                            )
                            .offset(x: -6, y: -36)
                            .position(point)
                        }
                    }
                }
                .chartOverlay { proxy in
                    GeometryReader { geometry in
                        if let selectedDate,
                           let xPosition = proxy.position(forX: selectedDate) {
                            let plotFrame = geometry[proxy.plotAreaFrame]
                            let xPoint = xPosition + plotFrame.minX

                            Path { path in
                                path.move(to: CGPoint(x: xPoint, y: plotFrame.minY))
                                path.addLine(to: CGPoint(x: xPoint, y: plotFrame.maxY))
                            }
                            .stroke(Color.secondary.opacity(0.35), style: StrokeStyle(lineWidth: 1, dash: [4]))
                        }
                    }
                }
            }
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: GameRadius.medium)
                .fill(GameStyle.panelFill)
                .shadow(color: .black.opacity(0.08), radius: 8, x: 0, y: 4)
        )
        .padding(.top, 12)
    }

    // MARK: - Status & badges (Status & Badges)

    private var statusChip: some View {
        let status = profileStatus
        return HStack(spacing: 6) {
            Circle()
                .fill(status.isOnline ? Color.challengrGreen : Color.gray)
                .frame(width: 8, height: 8)
            Text(status.text)
                .gameFont(.small, .semibold)
                .foregroundColor(.white.opacity(0.8))
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 5)
        .background(
            Capsule()
                .fill(GameStyle.panelFill)
                .shadow(color: .black.opacity(0.08), radius: 4, x: 0, y: 2)
        )
    }

    /// Alle Badges, offene grau mit Ziel und Stand – so weiß man, was als Nächstes kommt.
    private var badgesSection: some View {
        let stats = ProfileBadge.Stats(battles: battleHistory.count,
                                       wins: battleHistory.filter(\.won).count,
                                       winStreak: currentWinStreak)

        return VStack(alignment: .leading, spacing: 10) {
            Text("BADGES")
                .gameFont(.small, .black)
                .tracking(1.2)
                .foregroundColor(.secondary)

            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible())], spacing: 10) {
                ForEach(ProfileBadge.allCases) { badge in
                    badgeTile(badge, stats: stats)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: GameRadius.medium)
                .fill(GameStyle.panelFill)
                .shadow(color: .black.opacity(0.08), radius: 8, x: 0, y: 4)
        )
    }

    private func badgeTile(_ badge: ProfileBadge, stats: ProfileBadge.Stats) -> some View {
        let earned = badge.isEarned(codes: profileBadges, stats: stats)
        return HStack(spacing: 8) {
            Image(systemName: earned ? badge.icon : "lock.fill")
                .gameFont(.headline, .bold)
                .foregroundColor(earned ? badge.color : .white.opacity(0.45))
                .frame(width: 24)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 2) {
                Text(badge.title)
                    .gameFont(.small, .semibold)
                    .foregroundColor(earned ? .white : GameStyle.secondaryText)
                Text(earned ? badge.earnedText : badge.goalText)
                    .gameFont(.caption, .medium)
                    .foregroundColor(GameStyle.secondaryText)
                if !earned {
                    Text(verbatim: "\(badge.progress(stats))/\(badge.goal)")
                        .gameFont(.caption, .black)
                        .monospacedDigit()
                        .foregroundColor(.challengrYellow)
                }
            }
        }
        .padding(10)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(RoundedRectangle(cornerRadius: GameRadius.small).fill(GameStyle.panelFill))
        .accessibilityElement(children: .combine)
    }

    // MARK: - Battle list (Battle-Liste)

    private func battleDetailList(for date: String?) -> some View {
        let filtered = battleHistory.filter { battle in
            guard let date else { return true }
            return battle.createdAt.hasPrefix(date)
        }

        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(filteredTitle(for: date))
                        .gameFont(.headline, .bold)
                    if date != nil || (isChartExpanded && !TrophyHistory.daily(battles: battleHistory, current: data.trophies ?? 0).isEmpty) {
                        Text(date == nil ? "Tippe auf einen Punkt im Graphen" : "Nur Challenges dieses Tages")
                            .gameFont(.small, .medium)
                            .foregroundColor(.secondary)
                    }
                }
                Spacer()
                if date != nil {
                    Button("Alles anzeigen") {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            selectedDate = nil
                            selectedTrophies = nil
                        }
                    }
                    .gameFont(.small, .semibold)
                    .foregroundColor(.accentColor)
                }
            }

            if !filtered.isEmpty { legendView }

            if filtered.isEmpty {
                // Ohne Datum nur bei einem Ladefehler: Wer noch nie gespielt hat, sieht `firstBattleState`
                Text(date == nil ? "Deine Battles konnten nicht geladen werden." : "Keine Battles an diesem Tag")
                    .gameFont(.small, .medium)
                    .foregroundColor(.secondary)
            } else {
                // Ein Tag gewählt: alle Battles des Tages; sonst eingeklappt auf die letzten paar
                let shown = date != nil || showAllBattles ? filtered : Array(filtered.prefix(Self.collapsedBattleCount))
                ForEach(shown) { battle in
                    let deltaColor: Color = battle.pointsDelta >= 0 ? .challengrGreen : .challengrRed
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(alignment: .top, spacing: 10) {
                            Image(systemName: categoryIcon(for: battle.category))
                                .gameFont(.headline, .semibold)
                                .foregroundColor(categoryColor(for: battle.category))
                                .frame(width: 22)
                            VStack(alignment: .leading, spacing: 4) {
                                Text(ServerText.localized(battle.challengeText))
                                    .gameFont(.body, .semibold)
                                    .foregroundColor(.primary)

                                Text("Gegner: \(battle.opponentName)")
                                    .gameFont(.small, .medium)
                                    .foregroundColor(.secondary)
                            }
                            Spacer()
                            Text(battle.category)
                                .gameFont(.caption, .semibold)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(categoryColor(for: battle.category).opacity(0.18))
                                .foregroundColor(categoryColor(for: battle.category))
                                .clipShape(Capsule())
                        }

                        HStack(spacing: 8) {
                            Text(battle.won ? "Gewonnen" : battle.isDraw ? "Unentschieden" : "Verloren")
                                .gameFont(.small, .medium)
                                .foregroundColor(battle.won ? .challengrGreen : battle.isDraw ? .secondary : .challengrRed)

                            if battle.mode == "FRIENDLY" {
                                Text("Friendly")
                                    .gameFont(.small, .medium)
                                    .foregroundColor(.secondary)
                            } else if battle.isUnratedWin {
                                Text("Ohne Wertung")
                                    .gameFont(.small, .medium)
                                    .foregroundColor(.secondary)
                            } else {
                                Label("\(battle.pointsDelta > 0 ? "+" : "")\(battle.pointsDelta)", systemImage: "trophy.fill")
                                    .gameFont(.small, .medium)
                                    .foregroundColor(deltaColor)
                            }
                        }
                    }
                    .padding(10)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(
                        RoundedRectangle(cornerRadius: GameRadius.small)
                            .fill(GameStyle.panelFill)
                            .shadow(color: .black.opacity(0.06), radius: 6, x: 0, y: 3)
                    )
                }
                if date == nil && filtered.count > Self.collapsedBattleCount {
                    Button {
                        withAnimation(.easeInOut(duration: 0.25)) { showAllBattles.toggle() }
                    } label: {
                        Label(showAllBattles ? "Weniger anzeigen" : "Alle \(filtered.count) Battles anzeigen",
                              systemImage: showAllBattles ? "chevron.up" : "chevron.down")
                            .gameFont(.small, .bold)
                            .foregroundColor(.challengrYellow)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(Capsule().fill(GameStyle.panelFill))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding(12)
        .background(
            RoundedRectangle(cornerRadius: GameRadius.medium)
                .fill(GameStyle.panelFill)
                .shadow(color: .black.opacity(0.06), radius: 8, x: 0, y: 4)
        )
        .padding(.top, 8)
    }

    // MARK: - Helpers (Hilfsfunktionen)

    private func filteredTitle(for date: String?) -> String {
        if let date {
            let day = parseDate(date)?.formatted(date: .numeric, time: .omitted) ?? date
            return String(localized: "Battles am \(day)")
        }
        return String(localized: "Alle Battles")
    }

    private func categoryIcon(for category: String) -> String {
        switch category.lowercased() {
        case "wissen":
            return "book.closed"
        case "fitness":
            return "figure.run"
        case "mutprobe":
            return "flame"
        case "iphone":
            return "iphone"
        case "customer":
            return "person.2"
        default:
            return "flag.checkered"
        }
    }

    private func categoryColor(for category: String) -> Color {
        switch category.lowercased() {
        case "wissen":
            return .challengrGreen
        case "fitness":
            return .challengrYellow
        case "mutprobe":
            return .challengrRed
        case "iphone":
            return .blue
        case "customer":
            return .purple
        default:
            return .secondary
        }
    }

    private var profileStatus: (text: String, isOnline: Bool) {
        if let statusText = profileStatusText, !statusText.isBlank {
            let isOnline = statusText.lowercased() == "online"
            // Server schickt „Zuletzt aktiv: JJJJ-MM-TT“ fest auf Deutsch → wie unten mit Datum in der App-Sprache
            let prefix = "Zuletzt aktiv: "
            if statusText.hasPrefix(prefix), let day = parseDate(String(statusText.dropFirst(prefix.count))) {
                return (lastActiveText(day), false)
            }
            return (ServerText.localized(statusText), isOnline)
        }
        guard let lastBattleDate = battleHistory
            .compactMap({ parseDate($0.createdAt) })
            .sorted()
            .last else {
            return (String(localized: "Noch keine Aktivität"), false)
        }

        let calendar = Calendar.current
        if calendar.isDateInToday(lastBattleDate) {
            return (String(localized: "Online"), true)
        }

        return (lastActiveText(lastBattleDate), false)
    }

    private func lastActiveText(_ day: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateStyle = .short
        formatter.timeStyle = .none
        return String(localized: "Zuletzt aktiv: \(formatter.string(from: day))")
    }

    private var currentWinStreak: Int {
        let ordered = battleHistory
            .compactMap { battle -> (Date, Bool)? in
                guard let date = parseDate(battle.createdAt) else { return nil }
                return (date, battle.won)
            }
            .sorted { $0.0 > $1.0 }

        var streak = 0
        for (_, won) in ordered {
            if won {
                streak += 1
            } else {
                break
            }
        }
        return streak
    }

    /// Höchstens fünf Tage beschriften, gleichmäßig verteilt, sonst überlappen die Daten.
    private func axisDates(_ dates: [String]) -> [String] {
        let step = max(1, Int((Double(dates.count) / 5).rounded(.up)))
        return dates.enumerated().filter { $0.offset % step == 0 }.map(\.element)
    }

    private func parseDate(_ value: String) -> Date? {
        let formatter = ISO8601DateFormatter()
        if let date = formatter.date(from: value) {
            return date
        }

        let plainFormatter = DateFormatter()
        plainFormatter.dateFormat = "yyyy-MM-dd"
        return plainFormatter.date(from: String(value.prefix(10)))
    }

    private var legendView: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 100), alignment: .leading)], alignment: .leading, spacing: 6) {
            legendItem(icon: "book.closed", title: String(localized: "Wissen"), color: categoryColor(for: "Wissen"))
            legendItem(icon: "figure.run", title: String(localized: "Fitness"), color: categoryColor(for: "Fitness"))
            legendItem(icon: "flame", title: String(localized: "Mutprobe"), color: categoryColor(for: "Mutprobe"))
            legendItem(icon: "iphone", title: String(localized: "iPhone"), color: categoryColor(for: "iPhone"))
            legendItem(icon: "person.2", title: String(localized: "Customer"), color: categoryColor(for: "Customer"))
        }
        .gameFont(.caption, .medium)
        .foregroundColor(.secondary)
        .padding(.vertical, 4)
    }

    private func legendItem(icon: String, title: String, color: Color) -> some View {
        HStack(spacing: 4) {
            Image(systemName: icon)
                .foregroundColor(color)
            Text(title).lineLimit(1)
        }
    }
}

struct StatBox: View {
    let title: String
    let value: String
    var valueColor: Color = .primary

    var body: some View {
        VStack(spacing: 6) {
            Text(value)
                .gameFont(.headline, .black)
                .foregroundColor(valueColor)
            Text(title.uppercased())
                .gameFont(.caption, .bold)
                .tracking(0.5)
                .foregroundColor(.secondary)
        }
        .frame(maxWidth: .infinity)
        .padding(10)
        .background(
            RoundedRectangle(cornerRadius: GameRadius.medium)
                .fill(GameStyle.panelFill)
                .shadow(color: .black.opacity(0.08),
                        radius: 6, x: 0, y: 3)
        )
    }
}
