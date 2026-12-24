import SwiftUI

/// Ranglisten: Top 10 aller Spieler und Freunde, darunter immer der eigene Platz.
struct LeaderboardView: View {
    /// Für „Freunde hinzufügen“ im leeren Freunde-Reiter
    let ownPlayerId: String
    enum Tab: String, CaseIterable, Identifiable {
        case top = "Top 10"
        case friends = "Freunde"
        var id: String { rawValue }
        var title: String {
            switch self {
            case .top: return String(localized: "Top 10")
            case .friends: return String(localized: "Freunde")
            }
        }
    }

    /// Ringfarbe nach Rang (wie auf der Karte)
    var rankColor: (String) -> Color = { _ in .challengrYellow }

    @Environment(\.dismiss) private var dismiss
    @State private var tab: Tab = .top
    @State private var board: Leaderboard?
    @State private var failed = false
    @State private var showAddFriend = false

    private let service = LeaderboardService()

    var body: some View {
        ZStack {
            GameStyle.background.ignoresSafeArea()

            VStack(spacing: 0) {
                header
                tabPicker
                    .padding(.bottom, 14)

                if let board {
                    ScrollView {
                        VStack(spacing: 8) {
                            ForEach(rows(of: board)) { row in
                                LeaderboardRowView(row: row, ringColor: rankColor(row.rankName))
                            }
                            if tab == .friends && board.friends.count <= 1 {
                                emptyFriends
                            }
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 12)
                    }
                    .refreshable { await load() }

                    // Eigener Platz – immer sichtbar, wenn man nicht schon in der Liste oben steht
                    if tab == .top, let me = board.me, !board.meIsInTop {
                        VStack(spacing: 6) {
                            Text("DEIN PLATZ VON \(board.totalPlayers)")
                                .gameFont(.caption, .black)
                                .tracking(1.2)
                                .foregroundColor(GameStyle.secondaryText)
                                .frame(maxWidth: .infinity, alignment: .leading)
                            LeaderboardRowView(row: me, ringColor: rankColor(me.rankName))
                        }
                        .padding(.horizontal, 16)
                        .padding(.bottom, 8)
                    }
                } else if failed {
                    Spacer()
                    VStack(spacing: 10) {
                        Text("Rangliste konnte nicht geladen werden.")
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
        }
        .task { await load() }
        .sheet(isPresented: $showAddFriend) {
            AddFriendSheet(ownPlayerId: ownPlayerId)
                .presentationDetents([.medium, .large])
        }
    }

    private var header: some View {
        GameHeader(String(localized: "RANGLISTE")) { dismiss() }
    }

    private var tabPicker: some View {
        HStack(spacing: 4) {
            ForEach(Tab.allCases) { t in
                Button {
                    SoundManager.shared.play(.click)
                    withAnimation(.easeOut(duration: 0.2)) { tab = t }
                } label: {
                    Text(t.title.uppercased())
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

    private var emptyFriends: some View {
        GameEmptyState(
            title: String(localized: "Hier fehlt Konkurrenz"),
            text: String(localized: "Füge Freunde hinzu und vergleicht eure Trophäen."),
            actions: [.init(title: String(localized: "Freunde hinzufügen"), icon: "person.badge.plus") { showAddFriend = true }]
        )
        .padding(.top, 6)
    }

    private func rows(of board: Leaderboard) -> [LeaderboardRow] {
        tab == .top ? board.school : board.friends
    }

    private func load() async {
        do {
            board = try await service.load()
            failed = false
        } catch {
            if board == nil { failed = true }
        }
    }
}

/// Eine Zeile: Platz (1–3 mit Medaille), Figur, Name, Rang, Trophäen. Die eigene Zeile ist gelb umrandet.
struct LeaderboardRowView: View {
    let row: LeaderboardRow
    var ringColor: Color = .challengrYellow

    @Environment(\.dynamicTypeSize) private var typeSize
    /// Große Schrift: Trophäen in die zweite Zeile, damit der Name die ganze Breite hat
    private var stacked: Bool { typeSize >= .xxLarge }

    private var medalColor: Color? {
        switch row.place {
        case 1: return .challengrYellow
        case 2: return Color(white: 0.78)
        case 3: return Color(red: 0.80, green: 0.50, blue: 0.25)
        default: return nil
        }
    }

    var body: some View {
        HStack(spacing: 12) {
            ZStack {
                if let medalColor {
                    Circle().fill(medalColor).frame(width: 30, height: 30)
                }
                Text("\(row.place)")
                    .gameFont(row.place > 99 ? .small : .body, .black)
                    .foregroundColor(medalColor == nil ? .white.opacity(0.8) : .challengrDark)
                    .minimumScaleFactor(0.6)
            }
            .frame(width: 34)

            CharacterBadge(character: GameCharacter.from(serverId: row.character) ?? .opponent,
                           ringColor: ringColor, size: 42)

            VStack(alignment: .leading, spacing: 2) {
                Text(row.me ? String(localized: "\(row.name) (Du)") : row.name)
                    .gameFont(.body, .black)
                    .foregroundColor(.white)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                HStack(spacing: 6) {
                    rankText
                    if stacked {
                        Spacer(minLength: 4)
                        trophies
                    } else if row.bounty == true {
                        bountyLabel
                    }
                }
                if stacked && row.bounty == true { bountyLabel }
            }
            if !stacked {
                Spacer(minLength: 4)
                trophies
            }
        }
        .gamePanel(padding: 10, cornerRadius: GameRadius.medium, highlight: row.me ? .challengrYellow : nil)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Platz \(row.place), \(row.name)\(row.me ? String(localized: ", du") : ""), \(row.rankName), \(row.trophies) Trophäen\(row.bounty == true ? String(localized: ", trägt das Kopfgeld") : "")")
    }

    private var rankText: some View {
        Text(row.rankName.uppercased())
            .gameFont(.caption, .black)
            .tracking(0.8)
            .lineLimit(1)
            .foregroundColor(ringColor)
    }

    private var bountyLabel: some View {
        Label("KOPFGELD", systemImage: "crown.fill")
            .gameFont(.caption, .black)
            .tracking(0.8)
            .lineLimit(1)
            .foregroundColor(Bounty.red)
    }

    private var trophies: some View {
        HStack(spacing: 4) {
            Image(systemName: "trophy.fill")
                .gameFont(.small, .bold)
                .foregroundColor(.challengrYellow)
            Text(row.trophies.formatted())
                .gameFont(.body, .black)
                .foregroundColor(.white)
                .monospacedDigit()
        }
        .fixedSize()
    }
}
