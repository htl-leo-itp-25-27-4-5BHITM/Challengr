import SwiftUI

/// Inhalt des Bildes zum Teilen. Der Name des Gegners fehlt mit Absicht: Viele Spieler sind minderjährig,
/// und das Bild landet außerhalb der App. Zu sehen ist nur seine Figur.
struct ResultShareContent: Equatable {
    enum Outcome { case win, lose, draw, conflict }

    let outcome: Outcome
    let ownName: String
    let ownCharacter: GameCharacter
    let opponentCharacter: GameCharacter
    /// „LIGA · QUIZ-SHOW“, „ÜBUNG“ …
    let modeText: String
    /// nil, wenn es um keine Trophäen ging
    let trophies: Int?
    /// Punkte oder Messwert, eigener Wert zuerst
    var valueTitle: String? = nil
    var ownValue: String? = nil
    var opponentValue: String? = nil

    static func make(result: BattleResultData, outcome: Outcome, ownPlayerId: String, ownName: String,
                     ownCharacter: GameCharacter, opponentCharacter: GameCharacter) -> ResultShareContent {
        let delta = outcome == .win ? result.winnerPointsDelta : outcome == .lose ? result.loserPointsDelta : 0
        var content = ResultShareContent(
            outcome: outcome, ownName: ownName, ownCharacter: ownCharacter, opponentCharacter: opponentCharacter,
            modeText: result.isPractice ? String(localized: "ÜBUNG") : result.mode.title.uppercased(),
            trophies: result.countsForLeague && delta != 0 ? delta : nil)

        if let from = result.quizFromScore, let to = result.quizToScore, let players = result.participants {
            let ownIsFrom = players.fromId == ownPlayerId
            content.valueTitle = String(localized: "PUNKTE")
            content.ownValue = "\(ownIsFrom ? from : to)"
            content.opponentValue = "\(ownIsFrom ? to : from)"
        } else if outcome == .win || outcome == .lose, let row = result.metrics?.rows.first {
            content.valueTitle = row.title
            content.ownValue = outcome == .win ? row.winner : row.loser
            content.opponentValue = outcome == .win ? row.loser : row.winner
        }
        return content
    }
}

/// Das Bild selbst, 4:5 (passt in Chats und in Beiträge). Feste Schriftgrößen: Es ist ein Bild, keine Oberfläche.
struct ResultShareCard: View {
    let content: ResultShareContent

    static let size = CGSize(width: 360, height: 450)

    private var accent: Color {
        content.outcome == .win || content.outcome == .draw ? .challengrYellow : .challengrRed
    }

    private var title: String {
        switch content.outcome {
        case .win: return String(localized: "SIEG!")
        case .lose: return String(localized: "NIEDERLAGE")
        case .draw: return String(localized: "UNENTSCHIEDEN")
        case .conflict: return String(localized: "KONFLIKT")
        }
    }

    var body: some View {
        ZStack {
            GameStyle.background
            RadialGradient(colors: [accent.opacity(0.42), .clear], center: UnitPoint(x: 0.5, y: 0.42),
                           startRadius: 10, endRadius: 270)

            VStack(spacing: 0) {
                // Trophäen hier oben: Zwischen den Figuren verdeckt sie sonst ein hoher Helm
                HStack(spacing: 10) {
                    Text(content.modeText)
                        .font(.game(.small, .black))
                        .tracking(1.6)
                        .foregroundStyle(GameStyle.secondaryText)
                    trophies
                }
                .frame(height: 30)
                Text(title)
                    .font(.system(size: 46, weight: .black, design: .rounded))
                    .tracking(2)
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                    .foregroundStyle(content.outcome == .draw ? .white : accent)
                    .shadow(color: accent.opacity(0.7), radius: 14)
                    .rotationEffect(.degrees(-3))
                    .padding(.top, 4)

                HStack(alignment: .bottom, spacing: 0) {
                    fighter(content.ownCharacter, name: content.ownName, value: content.ownValue, own: true)
                    fighter(content.opponentCharacter, name: String(localized: "Gegner"), value: content.opponentValue, own: false)
                }
                .frame(maxHeight: .infinity, alignment: .bottom)

                footer
                    .padding(.top, 14)
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 20)
        }
        .frame(width: Self.size.width, height: Self.size.height)
        .environment(\.colorScheme, .dark)
        .dynamicTypeSize(.large)
    }

    private func fighter(_ character: GameCharacter, name: String, value: String?, own: Bool) -> some View {
        let wins = content.outcome == .win && own || content.outcome == .lose && !own
        let loses = content.outcome == .win && !own || content.outcome == .lose && own
        // Ohne Werte darunter ist mehr Platz für die Figuren
        let height: CGFloat = (loses ? 145 : 190) + (value == nil ? 35 : 0)
        return VStack(spacing: 6) {
            Image(character.imageName)
                .resizable()
                .scaledToFit()
                .scaleEffect(x: own ? -1 : 1, y: 1)
                .frame(width: height, height: height)
                .frame(width: 160)   // quadratisches Bild mit leerem Rand, darf seitlich überstehen
                .saturation(loses ? 0.55 : 1)
                .opacity(loses ? 0.85 : 1)
            HStack(spacing: 5) {
                if wins { Image(systemName: "crown.fill").foregroundStyle(.challengrYellow) }
                Text(name)
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
            }
            .font(.game(.body, .black))
            .foregroundStyle(wins ? Color.challengrYellow : .white.opacity(0.85))
            .padding(.horizontal, 10).padding(.vertical, 5)
            .background(Capsule().fill(Color.black.opacity(0.55)))
            if let value {
                VStack(spacing: 0) {
                    Text(value)
                        .font(.game(.title, .black))
                        .foregroundStyle(wins ? Color.challengrGreen : .white)
                    Text(content.valueTitle ?? "")
                        .font(.game(.caption, .black))
                        .tracking(1)
                        .foregroundStyle(GameStyle.secondaryText)
                }
                .lineLimit(1)
                .minimumScaleFactor(0.6)
                // Nur bei zu wenig Breite schrumpfen, sonst sind die beiden Werte ungleich groß
                .fixedSize(horizontal: false, vertical: true)
            }
        }
        .frame(width: 160)
        .zIndex(loses ? 0 : 1)
    }

    @ViewBuilder
    private var trophies: some View {
        if let trophies = content.trophies {
            HStack(spacing: 6) {
                Image(systemName: "trophy.fill").foregroundStyle(.challengrYellow)
                Text("\(trophies > 0 ? "+" : "")\(trophies)")
                    .foregroundStyle(trophies > 0 ? Color.challengrGreen : .challengrRed)
            }
            .font(.game(.title, .black))
            .padding(.horizontal, 12).padding(.vertical, 4)
            .background(Capsule().fill(Color.black.opacity(0.55)))
        }
    }

    private var footer: some View {
        HStack(spacing: 8) {
            Image("AppLogo")
                .resizable()
                .scaledToFit()
                .frame(width: 30, height: 30)
                .clipShape(RoundedRectangle(cornerRadius: GameRadius.bar))
            Text(verbatim: "CHALLENGR")
                .font(.game(.body, .black))
                .tracking(1.6)
                .foregroundStyle(.white)
            Spacer(minLength: 8)
            Text("Traust du dich?")
                .font(.game(.body, .bold))
                .foregroundStyle(.challengrYellow)
        }
    }

    /// PNG im temporären Ordner (1080 × 1350). Als Datei zeigt das Teilen-Fenster Vorschau und Namen.
    @MainActor
    static func writeImage(_ content: ResultShareContent) -> URL? {
        let renderer = ImageRenderer(content: ResultShareCard(content: content))
        renderer.scale = 3
        renderer.isOpaque = true
        guard let data = renderer.uiImage?.pngData() else { return nil }
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("Challengr.png")
        do {
            try data.write(to: url, options: .atomic)
            return url
        } catch {
            print("Ergebnis-Bild konnte nicht gespeichert werden:", error)
            return nil
        }
    }
}
