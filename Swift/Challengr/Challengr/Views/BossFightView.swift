import SwiftUI
import CoreMotion
import Combine

/// Kampf gegen den Riss-Wächter: den Boss antippen und das Handy schütteln macht Schaden, beim Riss-Schlag
/// zur Seite wischen, im Finale schreien alle gleichzeitig. Allein ist er nicht zu schaffen.
struct BossFightView: View {
    @ObservedObject var model: BossFightModel
    let socket: GameSocketService
    let onClose: () -> Void

    @StateObject private var shake = BossShakeCounter()
    @StateObject private var meter = SoundMeter()
    @State private var pendingUnits = 0
    @State private var screamSent = false
    /// Zählt jeden eigenen Schlag (Vibration, Knopf-Animation)
    @State private var strikes = 0
    @State private var combo = 0
    @State private var lastStrike = Date.distantPast
    @State private var sparks: [TapSpark] = []
    /// Bildschirm rutscht beim Ausweichen kurz zur Seite
    @State private var dodgeShift: CGFloat = 0
    @State private var swiping = false
    /// Roter Blitz, wenn der Riss-Schlag trifft
    @State private var hurt = false
    /// Belohnung erst zeigen, wenn er zerbrochen bzw. versunken ist
    @State private var showsResult = false
    /// Letztes Bühnen-Ereignis, auf das schon mit Ton und Vibration reagiert wurde
    @State private var reactedId = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var voiceOver

    private let sendTimer = Timer.publish(every: 0.4, on: .main, in: .common).autoconnect()

    var body: some View {
        TimelineView(.animation(minimumInterval: 0.05, paused: false)) { context in
            let now = context.date
            ZStack {
                RiftBackdrop(time: reduceMotion ? 0 : now.timeIntervalSinceReferenceDate, color: moodColor)
                VStack(spacing: 10) {
                    header(now: now)
                    hpBar
                    arena(now: now)
                        .padding(.horizontal, -18)   // die Arena reicht bis an den Bildschirmrand
                    controls(now: now)
                }
                .padding(.horizontal, 18)
                .padding(.vertical, 12)
                .offset(x: dodgeShift)

                // offen bis zum Ablauf, nach der Antwort noch kurz mit Auflösung
                if let q = model.question, q.deadline.addingTimeInterval(q.correctIndex == nil ? 0 : 1.5) > now, isFighting {
                    VStack {
                        Spacer()
                        questionCard(q, now: now)
                            .padding(.bottom, 28)
                    }
                }

                if let deadline = model.slamDeadline, deadline > now, isFighting {
                    slamWarning(deadline: deadline, now: now)
                }

                let banner = model.banner.flatMap { $0.until > now ? $0 : nil }
                ZStack {
                    if let banner { bannerView(banner).id(banner.id) }
                }
                .animation(.spring(response: 0.3, dampingFraction: 0.55), value: banner?.id)
                .allowsHitTesting(false)

                Color.red.opacity(hurt ? 0.45 : 0).ignoresSafeArea().allowsHitTesting(false)

                if showsResult, case .won = model.stage {
                    ConfettiView().allowsHitTesting(false)
                }
            }
        }
        // Ausweichen: irgendwo zur Seite wischen
        .simultaneousGesture(DragGesture(minimumDistance: 24)
            .onChanged { value in
                guard !swiping, abs(value.translation.width) > 44, abs(value.translation.width) > abs(value.translation.height) else { return }
                swiping = true
                dodge(left: value.translation.width < 0)
            }
            .onEnded { _ in swiping = false })
        .sensoryFeedback(.impact(weight: .medium, intensity: 0.7), trigger: strikes)
        .onReceive(sendTimer) { _ in flushHits() }
        .onReceive(shake.$count) { total in
            guard isFighting, total > 0 else { return }
            strike(at: nil)
        }
        .onChange(of: model.stageEvents) { _, events in
            for event in events where event.id > reactedId {
                reactedId = event.id
                react(to: event.kind)
            }
        }
        .onChange(of: model.stage) { _, stage in
            switch stage {
            case .fight, .rage: shake.start()
            case .finale: shake.stop(); startScream()
            default: shake.stop(); meter.stop()
            }
            // erst zerbricht bzw. versinkt er, dann kommt die Karte mit dem Ergebnis
            switch stage {
            case .won:
                UINotificationFeedbackGenerator().notificationOccurred(.success)
                DispatchQueue.main.asyncAfter(deadline: .now() + 2.2) {
                    SoundManager.shared.play(.win)
                    withAnimation(.spring(response: 0.4, dampingFraction: 0.6)) { showsResult = true }
                }
            case .escaped:
                SoundManager.shared.play(.lose)
                DispatchQueue.main.asyncAfter(deadline: .now() + 2.4) {
                    withAnimation(.easeOut(duration: 0.3)) { showsResult = true }
                }
            default:
                break
            }
        }
        .onAppear {
            socket.sendBossJoin(bossId: model.bossId)
            if isFighting { shake.start() }
        }
        .onDisappear { shake.stop(); meter.stop() }
    }

    private var isFighting: Bool { model.stage == .fight || model.stage == .rage }

    /// Grundfarbe von Hintergrund und Leisten je nach Phase
    private var moodColor: Color {
        switch model.stage {
        case .rage: return Color(red: 1.0, green: 0.2, blue: 0.25)
        case .finale, .won: return .challengrYellow
        case .escaped, .rejected: return Color(white: 0.5)
        default: return RiftBoss.purple
        }
    }

    // MARK: - Kopfzeile und Lebensbalken

    private func header(now: Date) -> some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text("RISS-WÄCHTER")
                    .font(.system(size: 22, weight: .black, design: .rounded))
                    .foregroundColor(.white)
                Text(stageTitle)
                    .font(.system(size: 11, weight: .black, design: .rounded))
                    .tracking(1)
                    .foregroundColor(.challengrDark)
                    .padding(.horizontal, 8).padding(.vertical, 3)
                    .background(Capsule().fill(moodColor))
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 2) {
                if let end = model.fightEndsAt, isFighting || model.stage == .finale {
                    let left = max(0, Int(end.timeIntervalSince(now)))
                    Text(String(format: "%d:%02d", left / 60, left % 60))
                        .font(.system(size: 20, weight: .black, design: .monospaced))
                        .foregroundColor(left <= 30 ? .challengrRed : .white)
                        .accessibilityLabel("Noch \(left) Sekunden")
                }
                Label("\(model.fighters)", systemImage: "person.2.fill")
                    .font(.system(size: 12, weight: .black, design: .rounded))
                    .foregroundColor(.white.opacity(0.8))
                    .accessibilityLabel("\(model.fighters) Kämpfer")
            }
            Button(action: onClose) {
                Image(systemName: "xmark.circle.fill").font(.system(size: 26)).foregroundColor(.white.opacity(0.6))
            }
            .accessibilityLabel("Kampf verlassen")
        }
    }

    private var stageTitle: String {
        switch model.stage {
        case .waiting: return "WARTET AUF MITSTREITER"
        case .fight: return "ANGRIFF"
        case .rage: return "RASEREI"
        case .finale: return "FINALE – ALLE SCHREIEN"
        case .won: return "BESIEGT"
        case .escaped: return "ENTKOMMEN"
        case .rejected: return "KEIN ZUTRITT"
        }
    }

    /// Lebensbalken mit weißer Schadens-Spur und Marken für Raserei (50 %) und Finale (10 %).
    private var hpBar: some View {
        let fraction = CGFloat(max(0, min(1, Double(model.hp) / Double(max(1, model.maxHp)))))
        return GeometryReader { geo in
            ZStack(alignment: .leading) {
                Color.black.opacity(0.55)
                Color.white.opacity(0.9)
                    .frame(width: geo.size.width * fraction)
                    .animation(.easeOut(duration: 0.6).delay(0.25), value: model.hp)
                LinearGradient(colors: [moodColor.opacity(0.75), moodColor], startPoint: .leading, endPoint: .trailing)
                    .frame(width: geo.size.width * fraction)
                    .animation(.easeOut(duration: 0.15), value: model.hp)
                ForEach([0.5, 0.1], id: \.self) { mark in
                    Rectangle().fill(Color.white.opacity(0.7))
                        .frame(width: 2)
                        .offset(x: geo.size.width * mark - 1)
                }
                Text("\(model.hp)")
                    .font(.system(size: 12, weight: .black, design: .monospaced))
                    .foregroundColor(.white)
                    .shadow(color: .black, radius: 2)
                    .frame(maxWidth: .infinity)
            }
            .clipShape(Capsule())
            .overlay(Capsule().stroke(Color.white.opacity(0.35), lineWidth: 1.5))
        }
        .frame(height: 22)
        .accessibilityElement()
        .accessibilityLabel("Lebenspunkte \(model.hp) von \(model.maxHp)")
    }

    // MARK: - Arena

    /// 3D-Boss zum Antippen, darüber Schwachstelle, Funken, Schadenszahlen und Combo.
    private func arena(now: Date) -> some View {
        GeometryReader { geo in
            ZStack {
                Boss3DView(events: model.stageEvents)

                ForEach(sparks) { spark in
                    TapSparkView().position(spark.point)
                }

                if let spot = model.weakSpot, spot.deadline > now, isFighting {
                    weakSpotButton(spot, now: now)
                        .position(x: geo.size.width * spot.x, y: geo.size.height * spot.y)
                }

                ForEach(model.pops) { pop in
                    DamagePopView(pop: pop)
                        .position(x: geo.size.width * pop.x, y: geo.size.height * 0.3)
                }

                if combo >= 5, now.timeIntervalSince(lastStrike) < 1 {
                    comboBadge
                        .position(x: geo.size.width - 54, y: 36)
                }

                if let until = model.debuffUntil, until > now, isFighting {
                    Label("GESCHWÄCHT \(Int(ceil(until.timeIntervalSince(now)))) s", systemImage: "bolt.slash.fill")
                        .font(.system(size: 11, weight: .black, design: .rounded))
                        .foregroundColor(.white)
                        .padding(.horizontal, 9).padding(.vertical, 5)
                        .background(Capsule().fill(Color.challengrRed))
                        .position(x: 76, y: 20)
                        .accessibilityLabel("Geschwächt: halber Schaden")
                }
            }
            .contentShape(Rectangle())
            .gesture(SpatialTapGesture().onEnded { tap in
                guard isFighting else { return }
                strike(at: tap.location)
            })
        }
        .frame(maxHeight: .infinity)
    }

    private var comboBadge: some View {
        let tier = combo >= 50 ? 3 : combo >= 25 ? 2 : combo >= 10 ? 1 : 0
        let color: Color = [.white, .challengrYellow, .orange, .challengrRed][tier]
        return VStack(spacing: -2) {
            Text("\(combo)×")
                .font(.system(size: CGFloat(26 + tier * 5), weight: .black, design: .rounded))
            Text(["COMBO", "STARK!", "WILD!", "RASEND!"][tier])
                .font(.system(size: 11, weight: .black, design: .rounded))
                .tracking(1)
        }
        .foregroundColor(color)
        .shadow(color: .black.opacity(0.8), radius: 3)
        .rotationEffect(.degrees(8))
        .scaleEffect(reduceMotion ? 1 : 1 + 0.12 * max(0, 1 - Date().timeIntervalSince(lastStrike) * 6))
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// Leuchtender Kristall mit Ring, der sich zuzieht – wer ihn rechtzeitig trifft, landet einen kritischen Treffer.
    private func weakSpotButton(_ spot: BossFightModel.WeakSpot, now: Date) -> some View {
        let left = max(0, min(1, spot.deadline.timeIntervalSince(now) / 2))
        let pulse = reduceMotion ? 1 : 1 + 0.12 * sin(now.timeIntervalSinceReferenceDate * 12)
        return Button {
            socket.sendBossCrit(bossId: model.bossId, spotId: spot.id)
            model.weakSpot = nil
        } label: {
            ZStack {
                Circle().stroke(Color.white, lineWidth: 3)
                    .frame(width: 60 + 70 * left, height: 60 + 70 * left)
                    .opacity(0.9 - 0.5 * left)
                Circle().fill(RadialGradient(colors: [.white, .challengrYellow, .challengrYellow.opacity(0)],
                                             center: .center, startRadius: 2, endRadius: 40))
                    .frame(width: 80, height: 80)
                Image(systemName: "diamond.fill")
                    .font(.system(size: 30, weight: .black))
                    .foregroundStyle(.white)
                    .shadow(color: .challengrYellow, radius: 10)
            }
            .scaleEffect(pulse)
            .frame(width: 130, height: 130)
            .contentShape(Circle())
        }
        .buttonStyle(.plain)
        .sensoryFeedback(.impact(weight: .medium), trigger: spot.id)
        .accessibilityLabel("Schwachstelle – jetzt antippen")
    }

    // MARK: - Schriftzüge und Warnungen

    private func bannerView(_ banner: BossFightModel.Banner) -> some View {
        VStack(spacing: 6) {
            Text(banner.title)
                .font(.system(size: 46, weight: .black, design: .rounded))
                .minimumScaleFactor(0.5)
                .lineLimit(1)
                .foregroundColor(.white)
                .shadow(color: moodColor, radius: 0, x: 3, y: 3)
                .shadow(color: .black.opacity(0.7), radius: 8)
            Text(banner.text)
                .font(.system(size: 15, weight: .black, design: .rounded))
                .foregroundColor(.challengrDark)
                .padding(.horizontal, 12).padding(.vertical, 6)
                .background(Capsule().fill(Color.white))
        }
        .padding(.horizontal, 20)
        .rotationEffect(.degrees(-4))
        .transition(.scale(scale: 2.2).combined(with: .opacity))
        .accessibilityElement(children: .combine)
    }

    /// Riss-Schlag: der Boss bleibt sichtbar (er holt aus) – roter Rand, Hinweis zum Wischen, Zeitleiste.
    private func slamWarning(deadline: Date, now: Date) -> some View {
        let left = max(0, deadline.timeIntervalSince(now))
        let nudge = reduceMotion ? 0 : CGFloat(sin(now.timeIntervalSinceReferenceDate * 14)) * 8
        return ZStack {
            RoundedRectangle(cornerRadius: 44)
                .stroke(Color.red, lineWidth: 26)
                .blur(radius: 18)
                .opacity(model.slamDodged ? 0.25 : 0.9)
                .ignoresSafeArea()
                .allowsHitTesting(false)
            VStack(spacing: 10) {
                Spacer()
                if model.slamDodged {
                    Label("AUSGEWICHEN", systemImage: "checkmark.circle.fill")
                        .font(.system(size: 26, weight: .black, design: .rounded))
                        .foregroundColor(.challengrGreen)
                        .shadow(color: .black, radius: 4)
                } else {
                    Text("RISS-SCHLAG!")
                        .font(.system(size: 38, weight: .black, design: .rounded))
                        .foregroundColor(.white)
                        .shadow(color: .red, radius: 0, x: 3, y: 3)
                    HStack(spacing: 14) {
                        Image(systemName: "chevron.left.2").offset(x: -nudge)
                        Text("ZUR SEITE WISCHEN")
                        Image(systemName: "chevron.right.2").offset(x: nudge)
                    }
                    .font(.system(size: 20, weight: .black, design: .rounded))
                    .foregroundColor(.red)
                    .padding(.horizontal, 18).padding(.vertical, 12)
                    .background(Capsule().fill(Color.white))
                    if voiceOver {
                        // mit VoiceOver gehört das Wischen dem System – dann ein Knopf
                        Button("Ausweichen") { dodge(left: true) }
                            .font(.system(size: 20, weight: .black, design: .rounded))
                            .foregroundColor(.white)
                    }
                    ProgressView(value: min(1, left / 1.35))
                        .tint(.white)
                        .frame(width: 200)
                        .accessibilityHidden(true)
                }
            }
            .padding(.bottom, 190)
            .allowsHitTesting(voiceOver)
        }
        .sensoryFeedback(.warning, trigger: deadline)
    }

    /// Riss-Frage: vier Antworten, kurze Zeit. Richtig schadet ihm, falsch heilt ihn.
    private func questionCard(_ q: BossFightModel.Question, now: Date) -> some View {
        VStack(spacing: 10) {
            HStack {
                Label("RISS-FRAGE", systemImage: "questionmark.diamond.fill")
                    .font(.system(size: 12, weight: .black, design: .rounded))
                    .foregroundColor(RiftBoss.purple)
                Spacer()
                Text("\(max(0, Int(ceil(q.deadline.timeIntervalSince(now))))) s")
                    .font(.system(size: 13, weight: .black, design: .monospaced))
                    .foregroundColor(.white)
            }
            Text(q.text)
                .font(.system(size: 16, weight: .bold, design: .rounded))
                .multilineTextAlignment(.center)
                .foregroundColor(.white)
            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                ForEach(Array(q.options.enumerated()), id: \.offset) { index, option in
                    Button {
                        guard q.picked == nil else { return }
                        model.pick(index)
                        socket.sendBossAnswer(bossId: model.bossId, questionId: q.id, index: index)
                    } label: {
                        Text(option)
                            .font(.system(size: 13, weight: .bold, design: .rounded))
                            .multilineTextAlignment(.center)
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity, minHeight: 44)
                            .padding(6)
                            .background(RoundedRectangle(cornerRadius: 12).fill(answerColor(q, index)))
                    }
                    .buttonStyle(.plain)
                }
            }
            Text("Richtig: −200 für ihn · Falsch: er heilt sich")
                .font(.system(size: 10, weight: .bold, design: .rounded))
                .foregroundColor(.white.opacity(0.6))
        }
        .padding(14)
        .background(RoundedRectangle(cornerRadius: 20).fill(Color(red: 0.07, green: 0.04, blue: 0.13)))
        .overlay(RoundedRectangle(cornerRadius: 20).stroke(RiftBoss.purple, lineWidth: 2))
        .padding(.horizontal, 16)
        .transition(.move(edge: .bottom).combined(with: .opacity))
    }

    private func answerColor(_ q: BossFightModel.Question, _ index: Int) -> Color {
        if let correct = q.correctIndex {
            if index == correct { return .challengrGreen }
            if index == q.picked { return .challengrRed }
        } else if index == q.picked {
            return RiftBoss.purple
        }
        return Color.white.opacity(0.12)
    }

    // MARK: - Unterer Bereich

    @ViewBuilder
    private func controls(now: Date) -> some View {
        switch model.stage {
        case .waiting:
            VStack(spacing: 10) {
                infoCard(title: "Allein ist er nicht zu schaffen",
                         text: "\(model.fighters)/\(model.minFighters) Kämpfer – hol jemanden dazu! Der Kampf startet, sobald ihr zu zweit seid.")
                VStack(alignment: .leading, spacing: 7) {
                    tip("hand.tap.fill", "Tippt ihn an und schüttelt das Handy")
                    tip("diamond.fill", "Leuchtende Schwachstelle = kritischer Treffer")
                    tip("arrow.left.and.right", "Holt er aus: zur Seite wischen")
                    tip("questionmark.diamond.fill", "Riss-Fragen richtig beantworten")
                    tip("waveform", "Im Finale schreien alle gleichzeitig")
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
                .background(RoundedRectangle(cornerRadius: 20).fill(Color.black.opacity(0.45)))
            }
        case .fight, .rage:
            Button {
                strike(at: nil)
            } label: {
                VStack(spacing: 2) {
                    Text("SCHLAG!")
                        .font(.system(size: 32, weight: .black, design: .rounded))
                    Text("oder ihn antippen · Handy schütteln")
                        .font(.system(size: 11, weight: .bold, design: .rounded))
                        .opacity(0.7)
                }
                .foregroundColor(.challengrDark)
                .frame(maxWidth: .infinity)
                .frame(height: 92)
                .background(RoundedRectangle(cornerRadius: 26).fill(Color.challengrYellow))
                .overlay(RoundedRectangle(cornerRadius: 26).stroke(Color.white.opacity(0.5), lineWidth: 2))
                .scaleEffect(strikes % 2 == 0 ? 1 : 0.96)
                .animation(.spring(response: 0.12, dampingFraction: 0.5), value: strikes)
            }
            .buttonStyle(.plain)
        case .finale:
            screamMeter(now: now)
        case let .won(shards, coins):
            if showsResult {
                VStack(spacing: 10) {
                    Text("BESIEGT!")
                        .font(.system(size: 40, weight: .black, design: .rounded))
                        .foregroundColor(.challengrYellow)
                        .shadow(color: .black.opacity(0.6), radius: 6)
                    HStack(spacing: 10) {
                        GameStatTile(icon: "diamond.fill", value: "+\(shards)", title: "Riss-Splitter", color: RiftBoss.purple)
                        GameStatTile(icon: "circle.hexagongrid.fill", value: "+\(coins)", title: "Coins")
                        if let damage = model.ownDamage, let rank = model.rank, let ranked = model.ranked {
                            GameStatTile(icon: "flame.fill", value: "\(damage)", title: "Schaden · \(rank)./\(ranked)", color: .challengrRed)
                        }
                    }
                    GamePrimaryButton(title: "Weiter", color: .challengrYellow, action: onClose)
                }
                .transition(.scale(scale: 0.6).combined(with: .opacity))
            } else {
                Color.clear.frame(height: 92)
            }
        case .escaped:
            if showsResult {
                VStack(spacing: 10) {
                    infoCard(title: "Er ist entkommen …", text: "Er lacht und verschwindet im Riss. Beim nächsten Mal mit mehr Leuten!")
                    GamePrimaryButton(title: "Zurück", color: .white, action: onClose)
                }
                .transition(.opacity)
            } else {
                Color.clear.frame(height: 92)
            }
        case let .rejected(reason):
            VStack(spacing: 10) {
                infoCard(title: "Kein Zutritt", text: reason)
                GamePrimaryButton(title: "Zurück", color: .white, action: onClose)
            }
        }
    }

    private func tip(_ icon: String, _ text: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: icon)
                .font(.system(size: 13, weight: .black))
                .foregroundColor(.challengrYellow)
                .frame(width: 22)
            Text(text)
                .font(.system(size: 13, weight: .semibold, design: .rounded))
                .foregroundColor(.white.opacity(0.9))
        }
    }

    /// Finale: Pegel mit Marke – erst ab der Marke zählt der Schrei (wie `SCREAM_THRESHOLD_DB` am Server).
    private func screamMeter(now: Date) -> some View {
        let level = CGFloat(max(0, min(1, (Double(meter.level) + 60) / 60)))
        let threshold: CGFloat = 35.0 / 60
        let loud = level >= threshold
        return VStack(spacing: 10) {
            HStack {
                Image(systemName: "waveform")
                Text(loud ? "LAUT GENUG – WEITER!" : "SCHREIT ALLE GLEICHZEITIG!")
                Spacer()
                if let deadline = model.finaleDeadline {
                    Text("\(max(0, Int(ceil(deadline.timeIntervalSince(now))))) s")
                        .font(.system(size: 18, weight: .black, design: .monospaced))
                        .foregroundColor(.white)
                }
            }
            .font(.system(size: 17, weight: .black, design: .rounded))
            .foregroundColor(loud ? .challengrGreen : .challengrYellow)
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Color.white.opacity(0.14)
                    (loud ? Color.challengrGreen : Color.challengrYellow)
                        .frame(width: geo.size.width * level)
                        .animation(.linear(duration: 0.1), value: level)
                    Rectangle().fill(Color.white)
                        .frame(width: 3)
                        .offset(x: geo.size.width * threshold)
                }
                .clipShape(Capsule())
            }
            .frame(height: 26)
            .accessibilityLabel(loud ? "Laut genug" : "Noch zu leise")
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 20).fill(Color.black.opacity(0.5)))
    }

    private func infoCard(title: String, text: String) -> some View {
        VStack(spacing: 6) {
            Text(title)
                .font(.system(size: 17, weight: .black, design: .rounded))
                .multilineTextAlignment(.center)
                .foregroundColor(.white)
            Text(text)
                .font(.system(size: 14, weight: .semibold, design: .rounded))
                .multilineTextAlignment(.center)
                .foregroundColor(.white.opacity(0.85))
        }
        .frame(maxWidth: .infinity)
        .padding(16)
        .background(RoundedRectangle(cornerRadius: 20).fill(Color.black.opacity(0.45)))
    }

    // MARK: - Aktionen

    /// Ein eigener Schlag: zählt für den Server, der Boss zuckt sofort, Funken an der Tipp-Stelle.
    private func strike(at point: CGPoint?) {
        guard isFighting else { return }
        pendingUnits += 1
        strikes += 1
        let now = Date()
        combo = now.timeIntervalSince(lastStrike) < 1 ? combo + 1 : 1
        lastStrike = now
        model.emit(.hit)
        if let point {
            sparks.append(TapSpark(id: strikes, point: point))
            if sparks.count > 8 { sparks.removeFirst(sparks.count - 8) }
        }
    }

    private func dodge(left: Bool) {
        guard model.dodge(left: left) else { return }
        socket.sendBossDodge(bossId: model.bossId)
        SoundManager.shared.play(.challengeAccepted)
        guard !reduceMotion else { return }
        withAnimation(.easeOut(duration: 0.16)) { dodgeShift = left ? -70 : 70 }
    }

    /// Ton, Vibration und Bildschirm-Effekte zu dem, was der Boss gerade tut.
    private func react(to kind: BossStageEvent.Kind) {
        switch kind {
        case .fightStart:
            SoundManager.shared.play(.battleStart)
            UINotificationFeedbackGenerator().notificationOccurred(.warning)
        case .crit:
            SoundManager.shared.play(.countdownGo)
            UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
        case .slamImpact(let hitPlayer):
            withAnimation(.spring(response: 0.4, dampingFraction: 0.7).delay(0.35)) { dodgeShift = 0 }
            if hitPlayer {
                SoundManager.shared.play(.challengeClosed)
                UINotificationFeedbackGenerator().notificationOccurred(.error)
                hurt = true
                withAnimation(.easeOut(duration: 0.5)) { hurt = false }
            } else {
                UIImpactFeedbackGenerator(style: .rigid).impactOccurred()
            }
        case .rage:
            SoundManager.shared.play(.challengeIncoming)
            UINotificationFeedbackGenerator().notificationOccurred(.warning)
        case .finale:
            SoundManager.shared.play(.countdownTick)
            UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
        case .hit, .heal, .dodge, .slamWindup, .defeated, .escaped:
            break
        }
    }

    private func flushHits() {
        guard isFighting, pendingUnits > 0 else { return }
        socket.sendBossHit(bossId: model.bossId, units: pendingUnits)
        pendingUnits = 0
    }

    private func startScream() {
        guard !screamSent else { return }
        meter.start()
        let deadline = model.finaleDeadline ?? Date().addingTimeInterval(6)
        Task {
            // zweimal melden: der Server nimmt den lautesten Wert
            try? await Task.sleep(for: .seconds(max(0.5, deadline.timeIntervalSinceNow - 2)))
            socket.sendBossScream(bossId: model.bossId, db: Double(meter.getMaxLevel()))
            try? await Task.sleep(for: .seconds(1.2))
            socket.sendBossScream(bossId: model.bossId, db: Double(meter.getMaxLevel()))
            meter.stop()
            screamSent = false
        }
        screamSent = true
    }
}

/// Hintergrund der Arena: Lichtschein hinter dem Boss, langsam drehende Strahlen, aufsteigende Funken.
private struct RiftBackdrop: View {
    let time: TimeInterval
    let color: Color

    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(red: 0.10, green: 0.03, blue: 0.19), .black], startPoint: .top, endPoint: .bottom)
            Canvas { context, size in
                let center = CGPoint(x: size.width / 2, y: size.height * 0.42)
                let reach = size.height * 0.75
                context.fill(Path(CGRect(origin: .zero, size: size)),
                             with: .radialGradient(Gradient(colors: [color.opacity(0.5), color.opacity(0.12), .clear]),
                                                   center: center, startRadius: 0, endRadius: size.width * 0.85))
                for i in 0..<10 {
                    let angle = Double(i) / 10 * 2 * .pi + time * 0.1
                    var ray = Path()
                    ray.move(to: center)
                    ray.addLine(to: CGPoint(x: center.x + cos(angle - 0.08) * reach, y: center.y + sin(angle - 0.08) * reach))
                    ray.addLine(to: CGPoint(x: center.x + cos(angle + 0.08) * reach, y: center.y + sin(angle + 0.08) * reach))
                    ray.closeSubpath()
                    context.fill(ray, with: .color(color.opacity(0.06)))
                }
                for i in 0..<28 {
                    // feste Zufallswerte pro Funke
                    let a = (sin(Double(i) * 12.9898) * 43758.5453).truncatingRemainder(dividingBy: 1).magnitude
                    let b = (sin(Double(i) * 78.233) * 12543.123).truncatingRemainder(dividingBy: 1).magnitude
                    let rise = (time * (0.04 + 0.06 * b) + a * 7).truncatingRemainder(dividingBy: 1)
                    let x = size.width * (a + 0.03 * sin(time * (0.6 + b) + Double(i)))
                    let y = size.height * (1 - rise)
                    let r = 1.5 + 2.5 * b
                    context.fill(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: r * 2, height: r * 2)),
                                 with: .color(color.opacity(0.55 * sin(rise * .pi))))
                }
            }
        }
        .ignoresSafeArea()
        .animation(.easeInOut(duration: 0.6), value: color)
        .accessibilityHidden(true)
    }
}

private struct TapSpark: Identifiable, Equatable {
    let id: Int
    let point: CGPoint
}

/// Kurzer Stern an der Stelle, an der man den Boss getroffen hat.
private struct TapSparkView: View {
    @State private var burst = false

    var body: some View {
        ZStack {
            ForEach(0..<6, id: \.self) { i in
                Capsule()
                    .fill(Color.white)
                    .frame(width: 4, height: burst ? 6 : 16)
                    .offset(y: burst ? -34 : -8)
                    .rotationEffect(.degrees(Double(i) * 60))
            }
            Circle().fill(Color.challengrYellow)
                .frame(width: burst ? 4 : 26, height: burst ? 4 : 26)
        }
        .opacity(burst ? 0 : 1)
        .onAppear { withAnimation(.easeOut(duration: 0.3)) { burst = true } }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Zählt kräftige Schüttler (Beschleunigung über 2,2 g, höchstens ~6 pro Sekunde).
/// `nonisolated` wie `BossFightModel` (Absturz beim Freigeben sonst).
nonisolated final class BossShakeCounter: ObservableObject {
    @Published var count = 0
    private let motion = CMMotionManager()
    private var last = Date.distantPast

    func start() {
        guard motion.isAccelerometerAvailable, !motion.isAccelerometerActive else { return }
        motion.accelerometerUpdateInterval = 1.0 / 30
        motion.startAccelerometerUpdates(to: .main) { [weak self] data, _ in
            guard let self, let a = data?.acceleration else { return }
            let g = sqrt(a.x * a.x + a.y * a.y + a.z * a.z)
            let now = Date()
            if g > 2.2, now.timeIntervalSince(self.last) > 0.15 {
                self.last = now
                self.count += 1
            }
        }
    }

    func stop() {
        motion.stopAccelerometerUpdates()
    }
}

/// Schadenszahl, die nach oben schwebt und verblasst.
private struct DamagePopView: View {
    let pop: BossFightModel.Pop
    @State private var risen = false

    var body: some View {
        Text(pop.text)
            .font(.system(size: pop.big ? 28 : 18, weight: .black, design: .rounded))
            .foregroundColor(pop.heal ? .challengrGreen : pop.big && !pop.bad ? .challengrYellow : .white)
            .shadow(color: pop.bad ? .challengrRed : .clear, radius: 0, x: 2, y: 2)
            .shadow(color: .black.opacity(0.8), radius: 3)
            .offset(y: risen ? -90 : 0)
            .opacity(risen ? 0 : 1)
            .scaleEffect(risen ? 1.2 : 0.8)
            .onAppear { withAnimation(.easeOut(duration: 1.2)) { risen = true } }
            .allowsHitTesting(false)
    }
}
