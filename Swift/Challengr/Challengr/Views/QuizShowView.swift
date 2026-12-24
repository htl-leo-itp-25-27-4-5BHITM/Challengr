import SwiftUI
import UIKit

/// Liga Wissen: animierte Quiz-Show mit 4 Fragen. Richtig gibt Punkte, schneller gibt Bonus.
struct QuizShowView: View {
    @ObservedObject var model: QuizShowModel
    let battleId: Int64
    let ownName: String
    let opponentName: String
    let ownCharacter: GameCharacter
    let opponentCharacter: GameCharacter
    let socket: GameSocketService
    /// Nach dem Aufgeben (Ergebnis kommt vom Server)
    let onSurrendered: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var introAppeared = false
    @State private var pointsPop = false
    /// „Frage melden“: Frage, für die das Auswahlfenster offen ist, und schon gemeldete Fragen
    @State private var reportingQuestionId: Int64?
    @State private var reportedIds: Set<Int64> = []
    /// Was das 3D-Studio gerade spielt
    @State private var stageEvent = QuizStageEvent(kind: .intro, id: 0)

    private static let answerColors: [Color] = [.challengrRed, .blue, .challengrYellow, .challengrGreen]
    private static let letters = ["A", "B", "C", "D"]

    var body: some View {
        ZStack {
            background

            VStack(spacing: 12) {
                studio
                    .frame(height: model.phase == .intro ? (GameScreen.isSmall ? 280 : 380) : (GameScreen.isSmall ? 170 : 210))
                    .padding(.top, 4)

                switch model.phase {
                case .intro:
                    intro
                    Spacer()
                case .question, .reveal:
                    if let q = model.question {
                        roundHeader(q)
                        questionCard(q)
                            .id(q.round)
                            .transition(.asymmetric(insertion: .scale(scale: 0.6).combined(with: .opacity),
                                                    removal: .opacity))
                        answers(q)
                        statusLine
                        Spacer(minLength: 0)
                    }
                }

                ChallengeSurrenderButton(battleId: battleId, socket: socket, onSurrendered: onSurrendered)
                    .padding(.bottom, 12)
            }
            .padding(.horizontal, 18)
            .animation(.spring(response: 0.45, dampingFraction: 0.75), value: model.question?.round)
            .animation(.easeInOut(duration: 0.25), value: model.phase)
        }
        .onAppear {
            model.start(battleId: battleId)
            withAnimation(.spring(response: 0.6, dampingFraction: 0.6)) { introAppeared = true }
        }
        .onChange(of: model.lastResult) { _, result in
            guard let result else { return }
            feedbackForReveal()
            stage(.reveal(ownCorrect: model.myRoundPoints > 0, opponentCorrect: model.opponentRoundPoints > 0))
            if result.last {
                let ownWins: Bool? = model.ownScore == model.opponentScore ? nil : model.ownScore > model.opponentScore
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.6) { stage(.finished(ownWins: ownWins)) }
            }
        }
        .onChange(of: model.question?.round) { _, round in
            if let round { stage(.question(round: round)) }
        }
        .onChange(of: model.myAnswer) { _, answer in
            if answer != nil { stage(.answered(own: true)) }
        }
        .onChange(of: model.opponentAnswered) { _, answered in
            if answered { stage(.answered(own: false)) }
        }
    }

    private func stage(_ kind: QuizStageEvent.Kind) {
        stageEvent = QuizStageEvent(kind: kind, id: stageEvent.id + 1)
    }

    // MARK: - 3D-Studio mit Punktestand über den Pulten

    private var studio: some View {
        QuizStageView(ownCharacter: ownCharacter, opponentCharacter: opponentCharacter, event: stageEvent)
            .overlay(alignment: .top) {
                HStack(alignment: .top) {
                    scoreSign(name: ownName, score: model.ownScore,
                              roundPoints: model.phase == .reveal ? model.myRoundPoints : nil,
                              color: .challengrYellow, answered: model.myAnswer != nil && model.phase == .question)
                    Spacer()
                    scoreSign(name: opponentName, score: model.opponentScore,
                              roundPoints: model.phase == .reveal ? model.opponentRoundPoints : nil,
                              color: .challengrRed, answered: model.opponentAnswered && model.phase == .question)
                }
                .padding(.horizontal, 6)
            }
            .clipShape(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous).stroke(Color.purple.opacity(0.6), lineWidth: 2))
    }

    /// Namensschild mit Punktestand (wie die Anzeige an einem TV-Pult)
    private func scoreSign(name: String, score: Int, roundPoints: Int?, color: Color, answered: Bool) -> some View {
        VStack(spacing: 1) {
            HStack(spacing: 4) {
                Text(name.uppercased())
                    .gameFont(.caption, .black)
                    .lineLimit(1)
                    .minimumScaleFactor(0.6)
                if answered {
                    Image(systemName: "checkmark.circle.fill")
                        .gameFont(.caption, .bold)
                        .foregroundStyle(.white, Color.challengrGreen)
                        .transition(.scale)
                }
            }
            .foregroundColor(.white.opacity(0.85))
            Text("\(score)")
                .gameFont(.screenTitle, .black)
                .monospacedDigit()
                .foregroundColor(color)
                .contentTransition(.numericText())
                .animation(.spring(response: 0.6), value: score)
            if let roundPoints {
                Text("+\(roundPoints)")
                    .gameFont(.caption, .black)
                    .foregroundColor(roundPoints > 0 ? .challengrGreen : .white.opacity(0.5))
                    .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .frame(width: 104)
        .padding(.vertical, 6)
        .background(RoundedRectangle(cornerRadius: GameRadius.small).fill(Color.black.opacity(0.55)))
        .overlay(RoundedRectangle(cornerRadius: GameRadius.small).stroke(color.opacity(0.8), lineWidth: 1.5))
        .padding(.top, 6)
        .accessibilityElement(children: .combine)
    }

    // MARK: - Hintergrund mit drehenden Scheinwerfern

    private var background: some View {
        ZStack {
            GameStyle.background
            TimelineView(.animation(minimumInterval: 1 / 30, paused: reduceMotion)) { context in
                let angle = reduceMotion ? 0 : context.date.timeIntervalSinceReferenceDate * 12
                AngularGradient(colors: [.purple.opacity(0.35), .clear, .challengrYellow.opacity(0.18), .clear,
                                         .purple.opacity(0.35), .clear, .challengrYellow.opacity(0.18), .clear],
                                center: .top)
                    .rotationEffect(.degrees(angle))
                    .scaleEffect(2.2)
                    .blur(radius: 30)
            }
            RadialGradient(colors: [.clear, .black.opacity(0.6)], center: .center, startRadius: 120, endRadius: 520)
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
    }

    // MARK: - Intro

    private var intro: some View {
        VStack(spacing: 12) {
            Text("QUIZ-SHOW")
                .font(.system(size: 44, weight: .black, design: .rounded))
                .tracking(2)
                .foregroundColor(.challengrYellow)
                .shadow(color: .challengrYellow.opacity(0.6), radius: 16)
                .scaleEffect(introAppeared ? 1 : 1.8)
                .opacity(introAppeared ? 1 : 0)
            Text("Wissensfragen · 15 Sekunden · Tempo zählt")
                .gameFont(.body, .bold)
                .foregroundColor(.white.opacity(0.8))
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            ProgressView().tint(.white)
            Text("Gleich geht's los …")
                .gameFont(.small, .semibold)
                .foregroundColor(GameStyle.secondaryText)
        }
    }

    // MARK: - Frage

    private func roundHeader(_ q: QuizQuestion) -> some View {
        VStack(spacing: 8) {
            HStack(spacing: 6) {
                ForEach(1...max(q.rounds, 1), id: \.self) { r in
                    Capsule()
                        .fill(r < q.round ? Color.challengrYellow : r == q.round ? Color.white : Color.white.opacity(0.2))
                        .frame(width: r == q.round ? 26 : 14, height: 6)
                }
            }
            Text("FRAGE \(q.round) VON \(q.rounds)")
                .gameFont(.small, .black)
                .tracking(1.5)
                .foregroundColor(.white.opacity(0.75))

            TimelineView(.periodic(from: .now, by: 0.1)) { context in
                let fraction = model.phase == .question ? model.timeFraction(now: context.date) : 0
                let seconds = model.phase == .question ? model.secondsLeft(now: context.date) : 0
                HStack(spacing: 8) {
                    GeometryReader { geo in
                        ZStack(alignment: .leading) {
                            Capsule().fill(Color.white.opacity(0.12))
                            Capsule()
                                .fill(fraction > 0.33 ? Color.challengrYellow : Color.challengrRed)
                                .frame(width: geo.size.width * fraction)
                        }
                    }
                    .frame(height: 10)
                    Text(model.phase == .question ? "\(seconds)" : "")
                        .gameFont(.headline, .black)
                        .monospacedDigit()
                        .foregroundColor(seconds <= 5 ? .challengrRed : .white)
                        .fixedSize()
                        .frame(minWidth: 28)
                }
                .accessibilityElement()
                .accessibilityLabel("Noch \(seconds) Sekunden")
            }
            .frame(minHeight: 20)
        }
    }

    private func questionCard(_ q: QuizQuestion) -> some View {
        Text(q.text)
            .gameFont(.title, .black)
            .multilineTextAlignment(.center)
            .foregroundColor(.challengrDark)
            .minimumScaleFactor(0.6)
            .frame(maxWidth: .infinity, minHeight: 84)
            .padding(16)
            .background(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous).fill(Color.white))
            .overlay(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous).stroke(Color.purple, lineWidth: 3))
            .shadow(color: .purple.opacity(0.5), radius: 14)
            .overlay(alignment: .topTrailing) { reportButton(q) }
    }

    /// Kleine Fahne: Frage melden (falsche Antwort, unklar, Tippfehler) – landet im Dashboard.
    @ViewBuilder
    private func reportButton(_ q: QuizQuestion) -> some View {
        if q.questionId > 0 {
            let done = reportedIds.contains(q.questionId)
            Button {
                guard !done else { return }
                SoundManager.shared.play(.click)
                reportingQuestionId = q.questionId
            } label: {
                Image(systemName: done ? "checkmark" : "flag.fill")
                    .gameFont(.caption, .black)
                    .foregroundStyle(done ? Color.challengrGreen : Color.purple.opacity(0.7))
                    .frame(width: 30, height: 30)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .padding(4)
            .accessibilityLabel(done ? "Frage gemeldet" : "Frage melden")
            .confirmationDialog("Was stimmt mit der Frage nicht?",
                                isPresented: Binding(get: { reportingQuestionId == q.questionId },
                                                     set: { if !$0 { reportingQuestionId = nil } }),
                                titleVisibility: .visible) {
                ForEach(QuizReportReason.allCases) { reason in
                    Button(reason.title) { report(q.questionId, reason) }
                }
                Button("Abbrechen", role: .cancel) {}
            } message: {
                Text("Danke! Wir schauen uns die Frage an.")
            }
        }
    }

    private func report(_ id: Int64, _ reason: QuizReportReason) {
        reportedIds.insert(id)
        Task { try? await AppContentService().reportQuestion(id: id, reason: reason) }
    }

    private func answers(_ q: QuizQuestion) -> some View {
        LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
            ForEach(Array(q.choices.enumerated()), id: \.offset) { index, choice in
                answerButton(index: index, text: choice)
            }
        }
    }

    /// "Mia" bzw. "Du" an der gewählten Antwort
    private func pickChip(name: String, character: GameCharacter?, ring: Color) -> some View {
        HStack(spacing: 4) {
            if let character {
                CharacterBadge(character: character, ringColor: ring, size: 22)
            }
            Text(name.uppercased())
                .gameFont(.caption, .black)
                .lineLimit(1)
                .frame(maxWidth: 70)
        }
        .foregroundColor(.challengrDark)
        .padding(.leading, character == nil ? 8 : 2).padding(.trailing, 8).padding(.vertical, 2)
        .background(Capsule().fill(Color.white))
        .shadow(color: .black.opacity(0.3), radius: 3, y: 2)
        .accessibilityLabel(character == nil ? "Deine Antwort" : "Antwort von \(name)")
    }

    private func answerButton(index: Int, text: String) -> some View {
        let reveal = model.phase == .reveal ? model.lastResult : nil
        let isCorrect = reveal?.correctIndex == index
        let isMine = model.myAnswer == index
        let isOpponents = reveal != nil && model.opponentRoundAnswer == index
        let dimmed = (model.myAnswer != nil && !isMine && reveal == nil) || (reveal != nil && !isCorrect && !isMine)
        let base = Self.answerColors[index % 4]
        let fill: Color = reveal == nil ? base : isCorrect ? .challengrGreen : isMine ? .challengrRed : base

        return Button {
            guard let answer = model.answer(index) else { return }
            UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            SoundManager.shared.play(.tap)
            socket.sendQuizAnswer(battleId: answer.battleId, round: answer.round, answerIndex: answer.index)
        } label: {
            HStack(spacing: 8) {
                Text(Self.letters[index % 4])
                    .gameFont(.body, .black)
                    .foregroundColor(base)
                    .frame(width: 26, height: 26)
                    .background(Circle().fill(Color.white))
                Text(text)
                    .gameFont(.body, .black)
                    .foregroundColor(.white)
                    .multilineTextAlignment(.leading)
                    .minimumScaleFactor(0.6)
                    .lineLimit(3)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 10)
            .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: GameRadius.medium, style: .continuous).fill(fill))
            .overlay(RoundedRectangle(cornerRadius: GameRadius.medium, style: .continuous)
                .stroke(Color.white, lineWidth: isMine ? 3 : 0))
            // Auf der Ecke statt in der Zeile, sonst bricht die Antwort bei der Auflösung um
            .overlay(alignment: .bottomTrailing) {
                if reveal != nil && (isCorrect || isMine) {
                    Image(systemName: isCorrect ? "checkmark.circle.fill" : "xmark.circle.fill")
                        .font(.game(.headline, .bold))
                        .foregroundStyle(isCorrect ? Color.challengrGreen : Color.challengrRed, .white)
                        .offset(x: 5, y: 5)
                }
            }
            .overlay(alignment: .topTrailing) {
                // Wahl des Gegners erst bei der Auflösung zeigen – mit Namen, damit man es sofort sieht (Feedback 23.10.)
                if isOpponents {
                    pickChip(name: opponentName, character: opponentCharacter, ring: .challengrRed)
                        .offset(x: 6, y: -12)
                        .transition(.scale)
                }
            }
            .overlay(alignment: .topLeading) {
                if reveal != nil && isMine {
                    pickChip(name: String(localized: "Du"), character: nil, ring: .white)
                        .offset(x: -6, y: -12)
                        .transition(.scale)
                }
            }
            .scaleEffect(reveal != nil && isCorrect && !reduceMotion ? 1.05 : 1)
            .opacity(dimmed ? 0.45 : 1)
            .shadow(color: reveal != nil && isCorrect ? Color.challengrGreen.opacity(0.8) : .clear, radius: 12)
        }
        .buttonStyle(.plain)
        .disabled(model.phase != .question || model.myAnswer != nil)
        .animation(.spring(response: 0.35, dampingFraction: 0.6), value: model.phase)
        .accessibilityLabel("Antwort \(Self.letters[index % 4]): \(text)\(reveal != nil && isCorrect ? String(localized: ", richtig") : "")")
    }

    private var statusLine: some View {
        Group {
            if model.phase == .reveal {
                let pts = model.myRoundPoints
                Text(pts > 0 ? "RICHTIG! +\(pts)" : (model.myAnswer == nil ? "ZU LANGSAM" : "FALSCH"))
                    .gameFont(.screenTitle, .black)
                    .foregroundColor(pts > 0 ? .challengrGreen : .challengrRed)
                    .scaleEffect(pointsPop ? 1.15 : 0.8)
                    .onAppear {
                        pointsPop = false
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.45)) { pointsPop = true }
                    }
                    .id(model.lastResult?.round)
            } else if model.myAnswer != nil {
                Label(model.opponentAnswered ? "Beide haben geantwortet" : "Warte auf \(opponentName) …",
                      systemImage: "hourglass")
                    .gameFont(.body, .bold)
                    .foregroundColor(.white.opacity(0.8))
            } else {
                Text("Schnell sein bringt Bonus!")
                    .gameFont(.small, .semibold)
                    .foregroundColor(GameStyle.secondaryText)
            }
        }
        .frame(minHeight: 30)
    }

    private func feedbackForReveal() {
        let correct = model.myRoundPoints > 0
        UINotificationFeedbackGenerator().notificationOccurred(correct ? .success : .error)
        SoundManager.shared.play(correct ? .purchase : .challengeClosed)
    }
}

#Preview {
    let model = QuizShowModel(ownPlayerId: "me")
    return QuizShowView(model: model, battleId: 1, ownName: "Basti", opponentName: "Mia",
                        ownCharacter: .junge, opponentCharacter: .maedchen,
                        socket: GameSocketService(playerId: "me"), onSurrendered: {})
}
