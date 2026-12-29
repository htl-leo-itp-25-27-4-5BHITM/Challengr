import SwiftUI
import AVFoundation

/// Was vor einer gemessenen Challenge erklärt wird – damit jeder weiß, was zu tun ist.
struct ChallengeIntro: Equatable {
    let title: String
    let icon: String
    let steps: [String]
    /// Wer gewinnt
    let goal: String
    /// Nach „Los“ noch so viele Sekunden zum In-Position-Gehen
    var getReadySeconds: Int = 3
    /// Sicherheitshinweis; steht in der Erklärung und bleibt im Countdown stehen
    var warning: String? = nil
    /// Schon bei der Erklärung fragen; sonst läuft die Messung, während die Systemfrage noch offen ist
    var sensor: Sensor? = nil

    enum Sensor {
        case microphone, camera

        /// Kehrt sofort zurück, wenn schon entschieden ist
        func askIfNeeded() async {
            switch self {
            case .microphone:
                guard AVAudioApplication.shared.recordPermission == .undetermined else { return }
                _ = await AVAudioApplication.requestRecordPermission()
            case .camera:
                guard AVCaptureDevice.authorizationStatus(for: .video) == .notDetermined else { return }
                _ = await AVCaptureDevice.requestAccess(for: .video)
            }
        }
    }

    /// Erklärung zur Challenge-Art; nil = keine (Wissen, Friendly ohne Messung)
    static func `for`(_ screen: BattleScreen) -> ChallengeIntro? {
        switch screen {
        case .sprint:
            return ChallengeIntro(title: "Sprint", icon: "figure.run", steps: [
                String(localized: "Halte dein Handy in der Hand und such dir freie Bahn."),
                String(localized: "Nach einem kurzen Countdown hast du 15 Sekunden."),
                String(localized: "Lauf so weit du kannst – das GPS misst deine Meter."),
            ], goal: String(localized: "Wer weiter läuft, gewinnt."), getReadySeconds: 5)
        case .loudness:
            return ChallengeIntro(title: String(localized: "Schrei-Challenge"), icon: "speaker.wave.3.fill", steps: [
                String(localized: "Halte das Handy vor dich – das Mikrofon misst."),
                String(localized: "Nach dem Countdown hast du 10 Sekunden."),
                String(localized: "Sei so laut wie möglich: schreien, klatschen, jubeln. Pass auf deine Ohren auf!"),
            ], goal: String(localized: "Wer lauter ist, gewinnt."), getReadySeconds: 5,
               warning: String(localized: "Achtung: Zu lautes oder längeres Schreien kann deine Stimme und dein Gehör schädigen. Schreie verantwortungsvoll und brich sofort ab, wenn du Schmerzen hast."), sensor: .microphone)
        case .compass:
            return ChallengeIntro(title: String(localized: "Kompass"), icon: "safari.fill", steps: [
                String(localized: "Halte dein Handy flach vor dir, Display nach oben."),
                String(localized: "Zuerst siehst du, wohin du schaust: 0° = Norden, 90° = Osten, 180° = Süden, 270° = Westen."),
                String(localized: "Dann kommt ein Zielwinkel und die Anzeige verschwindet – dreh dich aus dem Gefühl dorthin."),
                String(localized: "Nach 10 Sekunden wird gemessen, wohin du zeigst."),
            ], goal: String(localized: "Wer weniger Grad danebenliegt, gewinnt."))
        case .shake:
            return ChallengeIntro(title: String(localized: "Schütteln"), icon: "iphone.radiowaves.left.and.right", steps: [
                String(localized: "Halte dein Handy gut fest – nicht loslassen!"),
                String(localized: "Nach 3 Sekunden geht's los: 10 Sekunden so stark schütteln wie du kannst."),
            ], goal: String(localized: "Wer mehr Schüttel-Punkte hat, gewinnt."))
        case .pushup:
            return ChallengeIntro(title: String(localized: "Liegestütze"), icon: "figure.strengthtraining.traditional", steps: [
                String(localized: "Leg dein Handy flach auf den Boden, Display nach oben, genau unter dein Gesicht."),
                String(localized: "Geh in Liegestütz-Position über dem Handy."),
                String(localized: "Runter bis unter 25 cm über dem Handy, dann wieder ganz hoch – so zählt eine."),
                String(localized: "Nach „Los“ hast du 5 Sekunden, um in Position zu gehen."),
            ], goal: String(localized: "Wer mehr Liegestütze schafft, gewinnt."), getReadySeconds: 5, sensor: .camera)
        case .checkInSpot:
            return ChallengeIntro(title: String(localized: "Check-in-Spot"), icon: "mappin.and.ellipse", steps: [
                String(localized: "Auf der Karte erscheint ein Zielpunkt in der Nähe."),
                String(localized: "Lauf so schnell du kannst hin – sobald du im Kreis bist, zählt es."),
            ], goal: String(localized: "Wer zuerst ankommt, gewinnt."))
        case .country:
            return ChallengeIntro(title: String(localized: "Länder-Kompass"), icon: "globe.europe.africa.fill", steps: [
                String(localized: "Du siehst ein Land, z. B. Italien."),
                String(localized: "Halte dein Handy flach vor dir und dreh dich, bis es genau in Richtung des Landes zeigt."),
                String(localized: "Tippe auf „Hier!“ – oder nach 15 Sekunden wird automatisch gemessen."),
            ], goal: String(localized: "Wer genauer zeigt, gewinnt."))
        case .reaction:
            return ChallengeIntro(title: String(localized: "Reaktions-Test"), icon: "bolt.fill", steps: [
                String(localized: "Der Bildschirm ist rot – warte."),
                String(localized: "Sobald er grün wird: so schnell wie möglich irgendwo tippen."),
                String(localized: "Zu früh getippt gibt eine Sekunde Strafe. Es gibt 3 Runden."),
            ], goal: String(localized: "Wer im Schnitt schneller reagiert, gewinnt."))
        case .timing:
            return ChallengeIntro(title: String(localized: "Zeitgefühl"), icon: "stopwatch.fill", steps: [
                String(localized: "Du bekommst eine Zielzeit, z. B. 7 Sekunden."),
                String(localized: "Tippe auf Start – die Uhr läuft, aber du siehst sie nicht."),
                String(localized: "Zähl im Kopf mit und tippe Stopp, wenn du glaubst, die Zeit ist um."),
            ], goal: String(localized: "Wer näher an der Zielzeit stoppt, gewinnt."))
        case .knowledge, .camera, .generic:
            return nil
        }
    }
}

/// Zeigt zuerst die Erklärung, dann (nach „Los“ oder automatisch) einen kurzen Countdown und erst dann die Challenge.
struct ChallengeIntroGate<Content: View>: View {
    let intro: ChallengeIntro?
    /// Beide Figuren auf der Bühne; nil = nur Text
    var duel: ChallengeDuel? = nil
    @ViewBuilder let content: () -> Content

    /// Spätestens dann geht es von selbst los (der Gegner wartet sonst)
    static var autoStartSeconds: Int { 20 }

    /// getReady(0) = „LOS!“, kurz bevor die Challenge beginnt. Nicht über der Challenge zeigen:
    /// Beim Reaktions-Test würde man sonst zu früh tippen.
    enum Stage: Equatable { case intro, getReady(Int), running }
    @State private var stage: Stage = .intro
    @State private var autoLeft = 20
    @State private var isAsking = false
    /// Zwei getrennte Timer: das Ende der Erklärung stoppt nur ihren eigenen
    /// (vorher teilten sie sich einen – dann blieb „Bereit machen“ hängen)
    @State private var autoTimer: Timer?
    @State private var readyTimer: Timer?
    @Environment(\.dynamicTypeSize) private var typeSize
    /// iPhone SE mit großer Schrift: jeder Punkt Höhe zählt für die Schritte
    private var tight: Bool { GameScreen.isSmall && typeSize >= .xxLarge }

    var body: some View {
        if let intro, stage != .running {
            beforeStart(intro)
                .task {
                    // Solange die Frage nach Mikrofon oder Kamera offen ist, steht die Uhr
                    if stage == .intro, let sensor = intro.sensor {
                        isAsking = true
                        await sensor.askIfNeeded()
                        isAsking = false
                    }
                    guard !Task.isCancelled else { return }
                    startAutoTimer(intro)
                }
                .onDisappear {
                    autoTimer?.invalidate()
                    readyTimer?.invalidate()
                }
        } else {
            content()
        }
    }

    /// Sekunden im Countdown; nil = Erklärung
    private var countdownLeft: Int? {
        if case .getReady(let n) = stage { return n }
        return nil
    }

    /// Erklärung und Countdown sind eine Ansicht, damit die Figuren stehen bleiben und nicht neu laden.
    private func beforeStart(_ intro: ChallengeIntro) -> some View {
        let left = countdownLeft
        let tension = left.map { ChallengeCountdown.tension(left: $0, total: intro.getReadySeconds) } ?? 0
        return GeometryReader { geo in
            ZStack {
                ChallengeDuelBackground(tension: tension)
                VStack(spacing: 0) {
                    if let left {
                        ChallengeCountdownNumber(left: left)
                            .frame(maxHeight: .infinity)
                    }
                    if let duel {
                        ChallengeDuelStage(duel: duel, icon: left == nil ? intro.icon : nil, tension: tension)
                            .frame(height: geo.size.height * (left == nil ? (tight ? 0.13 : GameScreen.isSmall ? 0.22 : 0.34) : intro.warning == nil ? 0.5 : 0.38))
                            .padding(.top, left == nil ? 12 : 0)
                            .padding(.bottom, left == nil ? 0 : 24)
                    }
                    if left != nil, let warning = intro.warning {
                        warningCard(warning).padding(.horizontal, 24).padding(.bottom, 16)
                    }
                    if left == nil {
                        explanation(intro)
                            .transition(.move(edge: .bottom).combined(with: .opacity))
                    }
                }
            }
        }
    }

    private func warningCard(_ text: String) -> some View {
        Label(text, systemImage: "exclamationmark.triangle.fill")
            .gameFont(.small, .semibold)
            .foregroundColor(.white)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
            .gamePanel(padding: 12, cornerRadius: GameRadius.medium, highlight: .challengrRed)
    }

    private func explanation(_ intro: ChallengeIntro) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: tight ? 8 : 14) {
                VStack(alignment: .leading, spacing: 4) {
                    if !tight {
                        Text("SO GEHT'S").gameFont(.small, .black).tracking(1.5)
                            .foregroundColor(GameStyle.secondaryText)
                    }
                    Text(intro.title).gameFont(.hero, .black).foregroundColor(.white)
                        .fixedSize(horizontal: false, vertical: true)
                    Label(intro.goal, systemImage: "trophy.fill")
                        .gameFont(.headline, .bold)
                        .foregroundColor(.challengrYellow)
                        .fixedSize(horizontal: false, vertical: true)
                }
                if let warning = intro.warning { warningCard(warning) }
                VStack(alignment: .leading, spacing: tight ? 8 : 12) {
                    ForEach(Array(intro.steps.enumerated()), id: \.offset) { i, step in
                        HStack(alignment: .top, spacing: 12) {
                            Text("\(i + 1)")
                                .gameFont(.body, .black)
                                .foregroundColor(.challengrDark)
                                .frame(width: 26, height: 26)
                                .background(Circle().fill(Color.white.opacity(0.9)))
                            Text(step)
                                .gameFont(tight ? .body : .headline, .semibold)
                                .foregroundColor(.white)
                                .fixedSize(horizontal: false, vertical: true)
                            Spacer(minLength: 0)
                        }
                    }
                }
                .gamePanel(padding: tight ? 12 : 16)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 24)
            .padding(.vertical, tight ? 8 : 16)
        }
        .scrollBounceBehavior(.basedOnSize)
        // Fest unten, damit man den Knopf auch bei großer Schrift sieht
        .safeAreaInset(edge: .bottom) {
            VStack(spacing: 10) {
                GamePrimaryButton(title: String(localized: "Los geht's")) { go(intro) }
                Text("Startet automatisch in \(autoLeft) s")
                    .gameFont(.small, .semibold)
                    .foregroundColor(autoLeft <= 5 ? .challengrYellow : GameStyle.secondaryText)
                    .frame(maxWidth: .infinity)
                    .monospacedDigit()
            }
            .padding(.horizontal, 24)
            .padding(.top, tight ? 20 : 32)
            .padding(.bottom, 12)
            // Text läuft weich aus: So sieht man, dass es darunter weitergeht
            .background(alignment: .top) {
                VStack(spacing: 0) {
                    LinearGradient(colors: [.black.opacity(0), .black], startPoint: .top, endPoint: .bottom)
                        .frame(height: tight ? 20 : 32)
                    Color.black
                }
                .ignoresSafeArea(edges: .bottom)
            }
        }
    }

    private func startAutoTimer(_ intro: ChallengeIntro) {
        guard stage == .intro else { return }
        autoTimer?.invalidate()
        autoLeft = Self.autoStartSeconds
        autoTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { _ in
            Task { @MainActor in
                autoLeft -= 1
                if autoLeft <= 0 { go(intro) }
            }
        }
    }

    private func go(_ intro: ChallengeIntro) {
        guard stage == .intro, !isAsking else { return }
        autoTimer?.invalidate()
        SoundManager.shared.play(.click)
        var left = intro.getReadySeconds
        guard left > 0 else {
            stage = .running
            return
        }
        withAnimation(.spring(response: 0.5, dampingFraction: 0.8)) { stage = .getReady(left) }
        readyTimer?.invalidate()
        readyTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { t in
            Task { @MainActor in
                left -= 1
                if left > 0 {
                    SoundManager.shared.play(.countdownTick)
                    UIImpactFeedbackGenerator(style: left == 1 ? .heavy : .medium).impactOccurred()
                    withAnimation(.spring(response: 0.32, dampingFraction: 0.62)) { stage = .getReady(left) }
                } else {
                    t.invalidate()
                    SoundManager.shared.play(.countdownGo)
                    UINotificationFeedbackGenerator().notificationOccurred(.success)
                    withAnimation(.spring(response: 0.25, dampingFraction: 0.55)) { stage = .getReady(0) }
                    // „LOS!“ kurz stehen lassen, dann beginnt die Messung
                    readyTimer = Timer.scheduledTimer(withTimeInterval: 0.6, repeats: false) { _ in
                        Task { @MainActor in stage = .running }
                    }
                }
            }
        }
    }
}
