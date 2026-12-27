import SwiftUI

/// Ergebnis nach einem Battle: 3D-Siegerehrung (`ResultStageView`), Titel, der ins Bild knallt,
/// Trophäen-Zähler, Challenge-Werte und – nach einer Niederlage – Trash Talk.
struct BattleResultView: View {
    // MARK: - Input (Eingaben)
    let data: BattleResultData
    let ownPlayerName: String
    /// Kommt aus `didWin` (MapView): true = Sieg-Sicht, sonst Niederlage/Unentschieden/Konflikt.
    let ownWins: Bool
    let ownPlayerId: String
    /// nil = keine Revanche möglich (Gegner oder Challenge unbekannt)
    var rematch: RematchOffer? = nil
    let onClose: () -> Void

    // MARK: - Animation States
    @State private var titleShown = false
    @State private var detailsShown = false
    @State private var shownDelta = 0
    @State private var flash = 0.0
    /// Geheimnis gelüftet: Glitch bricht aus dem Dummy aus
    @State private var glitchShown = false
    @State private var shareFile: ShareFile?

    private struct ShareFile: Identifiable {
        let id = UUID()
        let url: URL
    }

    private enum Kind { case win, lose, draw, conflict }

    private var kind: Kind {
        if ownWins { return .win }
        if data.isDraw { return .draw }
        if data.outcome == "CONFLICT" { return .conflict }
        return .lose
    }

    private var accent: Color {
        switch kind {
        case .win: return .challengrYellow
        case .lose, .conflict: return .challengrRed
        case .draw: return .challengrYellow
        }
    }

    /// Eigener und gegnerischer Name (bei Unentschieden schickt das Backend "Niemand").
    private var names: (own: String, opponent: String) {
        switch kind {
        case .win: return (data.winnerName, data.loserName)
        case .lose: return (data.loserName, data.winnerName)
        case .draw, .conflict: return data.playerNames(ownPlayerName: ownPlayerName) ?? (ownPlayerName, String(localized: "Gegner"))
        }
    }

    /// Wer links (Podest 1) und rechts steht – bei Gleichstand links man selbst.
    private var stageNames: (left: String, right: String) {
        switch kind {
        case .win, .lose: return (data.winnerName, data.loserName)
        case .draw, .conflict: return (names.own, names.opponent)
        }
    }

    private var ownDelta: Int {
        switch kind {
        case .win: return data.winnerPointsDelta
        case .lose: return data.loserPointsDelta
        case .draw, .conflict: return 0
        }
    }

    // MARK: - Body (UI-Aufbau)
    var body: some View {
        ZStack {
            GameStyle.background.ignoresSafeArea()
            RadialGradient(colors: [accent.opacity(kind == .win ? 0.35 : 0.22), .clear],
                           center: UnitPoint(x: 0.5, y: 0.35), startRadius: 10, endRadius: 360)
                .ignoresSafeArea()
            // kurzer heller Blitz bei der Landung
            Color.white.opacity(flash).ignoresSafeArea().allowsHitTesting(false)

            ScrollView(showsIndicators: false) {
                VStack(spacing: 14) {
                    modeChip
                        .padding(.horizontal, 50)   // Platz für „Teilen“ rechts
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .overlay(alignment: .trailing) { shareButton }
                        .padding(.top, 4)

                    if data.isRivalDuel {
                        rivalChip
                    }

                    if let bonus = data.bountyBonus, bonus > 0 {
                        bountyBanner(bonus)
                    }

                    if kind == .win, let level = data.winnerLevelUp {
                        levelUpBanner(level)
                    }

                    title

                    ZStack(alignment: .bottom) {
                        ResultStageView(winner: character(for: stageNames.left),
                                        loser: character(for: stageNames.right),
                                        focus: stageFocus)
                        nameRow
                    }
                    .frame(height: GameScreen.isSmall ? 250 : 360)
                    .padding(.horizontal, -24)   // Bühne bis an den Rand

                    trophyCounter
                        .opacity(detailsShown ? 1 : 0)

                    if kind == .win, let sticker = data.winnerSticker {
                        winnerSticker(sticker)
                            .scaleEffect(detailsShown ? 1 : 0.3)
                            .opacity(detailsShown ? 1 : 0)
                    }

                    Group {
                        if let quiz = data.quizScoreLine {
                            Label(quiz, systemImage: "brain.head.profile")
                                .gameFont(.body, .black)
                                .foregroundColor(.white.opacity(0.9))
                        }
                        if let metrics = data.metrics, !metrics.rows.isEmpty {
                            metricsSection(rows: metrics.rows)
                        }
                        if kind == .lose && !data.trashTalk.isEmpty && (!data.isUnrated || data.victoryQuote != nil) {
                            trashTalk
                        }
                    }
                    .opacity(detailsShown ? 1 : 0)
                    .offset(y: detailsShown ? 0 : 30)
                }
                .padding(.horizontal, 24)
                .padding(.bottom, 24)
                .frame(maxWidth: 440)
                .frame(maxWidth: .infinity)
            }
            // Gescrollter Text endet unter der Uhr statt darüber zu laufen
            .clipped()
            // Fest am unteren Rand: auf kleinen iPhones lag „Weiter“ sonst unter dem Bildschirm
            .safeAreaInset(edge: .bottom) {
                RematchBar(offer: rematch, onClose: onClose)
                    .padding(.horizontal, 24)
                    .padding(.vertical, 10)
                    .frame(maxWidth: 440)
                    .frame(maxWidth: .infinity)
                    .background(Color.black.ignoresSafeArea())
                    // Weicher Übergang: zeigt, dass es darunter weitergeht
                    .overlay(alignment: .top) {
                        LinearGradient(colors: [.clear, .black], startPoint: .top, endPoint: .bottom)
                            .frame(height: 44)
                            .offset(y: -43)   // 1 pt Überlappung, sonst bleibt eine feine Kante
                            .allowsHitTesting(false)
                    }
                    .opacity(detailsShown ? 1 : 0)
                    .allowsHitTesting(detailsShown)
            }
        }
        .overlay {
            if glitchShown { GlitchReveal { glitchShown = false } }
        }
        .sheet(item: $shareFile) { file in
            ShareSheet(activityItems: [file.url])
                .presentationDetents([.medium, .large])
        }
        .onAppear(perform: runSequence)
        .task {
            guard data.secretUnlocked == GameCharacter.glitch.rawValue else { return }
            try? await Task.sleep(for: .seconds(2.2))
            glitchShown = true
        }
    }

    // MARK: - Ablauf

    private var stageFocus: ResultStageView.Focus {
        switch kind {
        case .win: return .win
        case .lose: return .lose
        case .draw: return .even(happy: true)
        case .conflict: return .even(happy: false)
        }
    }

    private func runSequence() {
        SoundManager.shared.play(kind == .win ? .win : .lose)
        let landing = ResultStageView.landingTime
        DispatchQueue.main.asyncAfter(deadline: .now() + landing) {
            UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
            withAnimation(.spring(response: 0.32, dampingFraction: 0.55)) { titleShown = true }
            if kind == .win {
                flash = 0.35
                withAnimation(.easeOut(duration: 0.4)) { flash = 0 }
            }
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + landing + 0.5) {
            withAnimation(.easeOut(duration: 0.45)) { detailsShown = true }
            countTrophies()
        }
    }

    /// Zähler läuft von 0 bis zum Trophäen-Gewinn bzw. -Verlust
    private func countTrophies() {
        let target = ownDelta
        guard data.countsForLeague, target != 0 else { return }
        let steps = min(abs(target), 30)
        for i in 1...steps {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.8 * Double(i) / Double(steps)) {
                shownDelta = target * i / steps
                if i == steps { UIImpactFeedbackGenerator(style: .medium).impactOccurred() }
            }
        }
    }

    // MARK: - Subviews (Unteransichten)

    /// Liga-Sieg: manchmal gibt's einen Sticker dazu
    private func winnerSticker(_ sticker: Sticker) -> some View {
        HStack(spacing: 12) {
            StickerImage(sticker: sticker, size: 64, animated: true)
            VStack(alignment: .leading, spacing: 2) {
                Text("+1 STICKER")
                    .gameFont(.headline, .black)
                    .foregroundColor(.challengrYellow)
                Text("„\(sticker.label)“ ist jetzt in deinem Album")
                    .gameFont(.small, .semibold)
                    .foregroundColor(.white.opacity(0.85))
            }
            Spacer(minLength: 0)
        }
        .gamePanel(padding: 12, cornerRadius: GameRadius.medium, highlight: .challengrYellow)
        .accessibilityElement(children: .combine)
    }

    private var shareButton: some View {
        GameRoundButton(systemName: "square.and.arrow.up", label: String(localized: "Ergebnis teilen")) {
            SoundManager.shared.play(.tap)
            shareFile = ResultShareCard.writeImage(shareContent).map { ShareFile(url: $0) }
        }
        .opacity(detailsShown ? 1 : 0)
        .allowsHitTesting(detailsShown)
    }

    private var shareContent: ResultShareContent {
        let outcome: ResultShareContent.Outcome
        switch kind {
        case .win: outcome = .win
        case .lose: outcome = .lose
        case .draw: outcome = .draw
        case .conflict: outcome = .conflict
        }
        return .make(result: data, outcome: outcome, ownPlayerId: ownPlayerId, ownName: ownPlayerName,
                     ownCharacter: character(for: names.own), opponentCharacter: character(for: names.opponent))
    }

    private var modeChip: some View {
        Text(data.isPractice ? String(localized: "ÜBUNG · \(data.mode.shortTitle.uppercased())") : data.mode.title.uppercased())
            .gameFont(.caption, .black)
            .tracking(1.6)
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            .foregroundColor(.white.opacity(0.75))
            .padding(.horizontal, 12).padding(.vertical, 5)
            .background(Capsule().fill(Color.white.opacity(0.08)))
    }

    private var title: some View {
        VStack(spacing: 6) {
            Text(titleText)
                .font(.system(size: 44, weight: .black, design: .rounded))
                .tracking(2)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                .foregroundColor(kind == .win ? .challengrYellow : kind == .draw ? .white : .challengrRed)
                .shadow(color: accent.opacity(0.8), radius: 18)
                .shadow(color: .black.opacity(0.6), radius: 2, y: 3)
            Text(subtitleText)
                .gameFont(.body, .semibold)
                .multilineTextAlignment(.center)
                .foregroundColor(.white.opacity(0.85))
        }
        .scaleEffect(titleShown ? 1 : 2.4)
        .rotationEffect(.degrees(titleShown ? -3 : -12))
        .opacity(titleShown ? 1 : 0)
        .frame(minHeight: 84)
    }

    private var titleText: String {
        switch kind {
        case .win: return String(localized: "SIEG!")
        case .lose: return String(localized: "NIEDERLAGE")
        case .draw: return String(localized: "UNENTSCHIEDEN")
        case .conflict: return String(localized: "KONFLIKT")
        }
    }

    private var subtitleText: String {
        switch kind {
        case .win: return String(localized: "\(names.opponent) ist geschlagen!")
        case .lose: return String(localized: "\(names.opponent) war diesmal stärker. Kopf hoch!")
        case .draw:
            if data.isPractice { return String(localized: "Keiner hat gewonnen – war ja nur Training.") }
            return data.mode.isRanked ? String(localized: "Keiner hat gewonnen – keine Trophäen.") : String(localized: "Keiner hat gewonnen – war ja nur ein Friendly.")
        case .conflict: return String(localized: "Ihr habt unterschiedlich abgestimmt – keine Einigung.")
        }
    }

    /// Namen unter den Podesten (Sieger links, Verlierer rechts)
    private var nameRow: some View {
        HStack(alignment: .bottom) {
            nameTag(stageNames.left, crown: kind == .win || kind == .lose,
                    color: kind == .lose || kind == .win ? .challengrYellow : .white)
            Spacer()
            nameTag(stageNames.right, crown: false, color: .white.opacity(0.8))
        }
        .padding(.horizontal, 30)
        .padding(.bottom, 4)
        .opacity(titleShown ? 1 : 0)
    }

    private func nameTag(_ name: String, crown: Bool, color: Color) -> some View {
        HStack(spacing: 5) {
            if crown {
                Image(systemName: "crown.fill").gameFont(.caption, .black).foregroundColor(.challengrYellow)
            }
            Text(name == ownPlayerName ? String(localized: "\(name) (du)") : name)
                .gameFont(.small, .black)
                .lineLimit(1)
                .foregroundColor(color)
        }
        .padding(.horizontal, 10).padding(.vertical, 5)
        .background(Capsule().fill(Color.black.opacity(0.55)))
        .frame(maxWidth: 160)
    }

    @ViewBuilder
    private var trophyCounter: some View {
        if data.countsForLeague && ownDelta != 0 {
            HStack(spacing: 10) {
                Image(systemName: "trophy.fill")
                    .gameFont(.hero, .black)
                    .foregroundColor(.challengrYellow)
                Text("\(shownDelta > 0 ? "+" : "")\(shownDelta)")
                    .font(.system(size: 40, weight: .black, design: .rounded))
                    .monospacedDigit()
                    .contentTransition(.numericText(value: Double(shownDelta)))
                    .foregroundColor(ownDelta > 0 ? .challengrGreen : .challengrRed)
                Text("TROPHÄEN")
                    .gameFont(.small, .black)
                    .tracking(1.2)
                    .foregroundColor(GameStyle.secondaryText)
            }
            .padding(.horizontal, 20).padding(.vertical, 8)
            .background(Capsule().fill(Color.white.opacity(0.07)))
            .overlay(Capsule().stroke((ownDelta > 0 ? Color.challengrGreen : .challengrRed).opacity(0.5), lineWidth: 2))
        } else if data.isUnrated {
            VStack(spacing: 4) {
                Text("OHNE WERTUNG")
                    .gameFont(.title, .black)
                    .tracking(1.2)
                    .foregroundColor(.white)
                Text("Tageslimit erreicht. Morgen geht es wieder um Trophäen.")
                    .gameFont(.small, .semibold)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .foregroundColor(.white.opacity(0.75))
            }
            .padding(.horizontal, 20).padding(.vertical, 10)
            .background(RoundedRectangle(cornerRadius: GameRadius.medium).fill(Color.white.opacity(0.07)))
            .accessibilityElement(children: .combine)
        } else {
            Text(data.isPractice ? String(localized: "ÜBUNG – ES GING UM NICHTS")
                 : data.mode.isRanked ? String(localized: "KEINE TROPHÄEN VERÄNDERT") : data.mode.trophyText(delta: 0).uppercased())
                .gameFont(.body, .black)
                .tracking(1)
                .multilineTextAlignment(.center)
                .foregroundColor(.white.opacity(0.75))
        }
    }

    private func metricsSection(rows: [(title: String, winner: String, loser: String)]) -> some View {
        VStack(spacing: 8) {
            GameSectionHeader(title: String(localized: "Challenge-Werte"))
            ForEach(rows, id: \.title) { row in
                VStack(spacing: 6) {
                    Text(row.title)
                        .gameFont(.caption, .black)
                        .tracking(1)
                        .foregroundColor(GameStyle.secondaryText)
                    HStack {
                        metricValue(name: data.winnerName, value: row.winner, color: .challengrGreen, alignment: .leading)
                        Spacer()
                        Text("VS")
                            .gameFont(.caption, .black)
                            .foregroundColor(.white.opacity(0.4))
                        Spacer()
                        metricValue(name: data.loserName, value: row.loser, color: .challengrRed, alignment: .trailing)
                    }
                }
                .gamePanel(padding: 12, cornerRadius: GameRadius.medium)
            }
        }
    }

    private func metricValue(name: String, value: String, color: Color, alignment: HorizontalAlignment) -> some View {
        VStack(alignment: alignment, spacing: 2) {
            Text(name.uppercased())
                .gameFont(.caption, .bold)
                .tracking(1)
                .lineLimit(1)
            Text(value)
                .gameFont(.headline, .black)
        }
        .foregroundColor(color)
    }

    /// Eigene Figur eine Stufe höher – bei 3/6/10 mit neuer Aura.
    private func levelUpBanner(_ level: Int) -> some View {
        let tier = CharacterLevel.tier(level), newAura = [3, 6, 10].contains(level)
        return Label(newAura ? "STUFE \(level) · \(tier.name.uppercased()) FREIGESCHALTET" : "FIGUR AUF STUFE \(level)",
                     systemImage: "arrow.up.circle.fill")
            .gameFont(.caption, .black)
            .tracking(1)
            .foregroundColor(tier == .none ? .white : .challengrDark)
            .padding(.horizontal, 12).padding(.vertical, 6)
            .background(Capsule().fill(tier == .none ? Color.white.opacity(0.18) : tier.color))
            .shadow(color: tier.color.opacity(0.7), radius: newAura ? 12 : 0)
            .scaleEffect(titleShown ? 1 : 0.4)
            .opacity(titleShown ? 1 : 0)
    }

    /// Kopfgeld kassiert (Sieger) oder verloren (Verlierer).
    private func bountyBanner(_ bonus: Int) -> some View {
        Label(kind == .win ? "KOPFGELD KASSIERT · +\(bonus) 🏆 · JETZT JAGEN SIE DICH" : "DEIN KOPFGELD IST WEG",
              systemImage: "crown.fill")
            .gameFont(.caption, .black)
            .tracking(1)
            .foregroundColor(.white)
            .padding(.horizontal, 12).padding(.vertical, 6)
            .background(Capsule().fill(Bounty.red))
            .shadow(color: Bounty.red.opacity(0.7), radius: 10)
            .scaleEffect(titleShown ? 1 : 0.4)
            .opacity(titleShown ? 1 : 0)
    }

    /// Erzrivalen aus der Geschichte (z. B. Sir Brecht gegen Ragnar).
    private var rivalChip: some View {
        Label("RIVALEN-DUELL", systemImage: "bolt.fill")
            .gameFont(.caption, .black)
            .tracking(1.6)
            .foregroundColor(.white)
            .padding(.horizontal, 12).padding(.vertical, 5)
            .background(Capsule().fill(Color.challengrRed.opacity(0.85)))
            .scaleEffect(titleShown ? 1 : 0.4)
            .opacity(titleShown ? 1 : 0)
    }

    private var trashTalk: some View {
        let quote = data.victoryQuote
        return VStack(spacing: 8) {
            Text(quote.map { String(localized: "\($0.speaker.displayName.uppercased()) SAGT") } ?? String(localized: "TRASH TALK"))
                .gameFont(.caption, .black)
                .tracking(2)
                .foregroundColor(GameStyle.secondaryText)
            Text(quote.map { "„\($0.text)“" } ?? ServerText.localized(data.trashTalk))
                .gameFont(.body, .semibold)
                .multilineTextAlignment(.center)
                .foregroundColor(.white.opacity(0.9))
        }
        .frame(maxWidth: .infinity)
        .gamePanel(padding: 16, cornerRadius: GameRadius.large, highlight: .challengrRed)
    }

    // MARK: - Helpers (Hilfsfunktionen)

    /// Echte Figur des Spielers (vom Server); ohne Angabe eigene bzw. Ersatz-Figur.
    private func character(for playerName: String) -> GameCharacter {
        data.character(forPlayerName: playerName, ownPlayerName: ownPlayerName)
    }
}
