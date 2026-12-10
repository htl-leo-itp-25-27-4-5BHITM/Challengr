import SwiftUI

// MARK: - View (UI)

struct BattleView: View {
    // MARK: - Input (Eingaben)
    let challengeName: String
    let category: String
    let playerLeft: String
    let playerRight: String
    /// Figur des Gegners (vom Server); ohne Angabe die Ersatz-Figur.
    var opponentCharacter: GameCharacter = .opponent
    /// Zuletzt gesendetes eigenes Emote und zuletzt empfangenes vom Gegner (Blasen über den Figuren).
    var ownEmote: EmoteEvent? = nil
    var opponentEmote: EmoteEvent? = nil
    /// nil = keine Emotes (z.B. Vorschau); bekommt ein Emoji oder einen Sticker als "stk:<id>"
    var onSendEmote: ((String) -> Void)? = nil
    let onClose: () -> Void
    let onSurrender: () -> Void
    let onFinished: () -> Void
    /// Selbst "Geschafft" gemeldet → warten, bis der Gegner es auch schafft oder aufgibt
    var waitingForOpponent: Bool = false
    /// Der Gegner hat "Geschafft" gemeldet
    var opponentFinished: Bool = false

    // MARK: - Entrance choreography (Eintritts-Animation)
    @State private var headerAppeared = false
    @State private var stripsAppeared = false
    @State private var vsAppeared = false
    @State private var vsFlash = false
    @State private var showEmotePicker = false
    @State private var showStickerPicker = false
    @ObservedObject private var stickers = StickerCollection.shared

    // MARK: - Body (UI-Aufbau)
    var body: some View {
        GeometryReader { geo in
            ZStack {
                vsaBackground
                    .ignoresSafeArea()

                ScrollView(.vertical, showsIndicators: false) {
                    VStack(spacing: 14) {
                        header
                            .opacity(headerAppeared ? 1 : 0)
                            .offset(y: headerAppeared ? 0 : -16)

                        // Give the challenge title more breathing room above the stage.
                        // (We intentionally push the stage down; there's free space below.)
                        Spacer(minLength: 44)

                        battleStage(layout: BattleStageLayout(
                            stageWidth: geo.size.width - BattleStageLayout.horizontalInsets,
                            stageHeight: cappedStageHeight(for: geo.size)
                        ))
                    }
                    .padding(.top, 6)
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                    .padding(.bottom, 14)
                    .frame(maxWidth: .infinity)
                }
                .scrollBounceBehavior(.basedOnSize)
                .safeAreaInset(edge: .bottom) {
                    bottomBar
                        .opacity(stripsAppeared ? 1 : 0)
                        .offset(y: stripsAppeared ? 0 : 24)
                        .padding(.horizontal, 16)
                        .padding(.bottom, 10)
                        .background(
                            LinearGradient(
                                colors: [
                                    Color.clear,
                                    Color.black.opacity(0.55)
                                ],
                                startPoint: .top,
                                endPoint: .bottom
                            )
                        )
                }
            }
        }
        .onAppear { playEntrance() }
    }

    private func playEntrance() {
        SoundManager.shared.play(.battleStart)
        withAnimation(.easeOut(duration: 0.35)) {
            headerAppeared = true
        }
        withAnimation(.spring(response: 0.55, dampingFraction: 0.72).delay(0.15)) {
            stripsAppeared = true
        }
        withAnimation(.spring(response: 0.4, dampingFraction: 0.55).delay(0.5)) {
            vsAppeared = true
        }
        withAnimation(.easeOut(duration: 0.6).delay(0.5)) {
            vsFlash = true
        }
    }

    private func cappedStageHeight(for size: CGSize) -> CGFloat {
        // Header, Abstand und Button-Leiste brauchen zusammen ca. 320 pt –
        // der Rest gehört der Bühne, damit sich Karten und Titel nicht überdecken.
        min(max(size.height - 320, 280), 560)
    }

    private var vsaBackground: some View {
        ZStack {
            // Subtle, readable overall background (photo should be only inside player strips)
            LinearGradient(
                colors: [
                    Color.black,
                    Color.black.opacity(0.92),
                    Color.black
                ],
                startPoint: .top,
                endPoint: .bottom
            )

            // Soft left / right accent so it still feels like a "VS" screen.
            HStack(spacing: 0) {
                LinearGradient(
                    colors: [
                        Color.challengrYellow.opacity(0.16),
                        Color.clear
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )

                LinearGradient(
                    colors: [
                        Color.challengrRed.opacity(0.16),
                        Color.clear
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
            }

            RadialGradient(
                colors: [
                    Color.white.opacity(0.06),
                    Color.black.opacity(0.85)
                ],
                center: .top,
                startRadius: 50,
                endRadius: 520
            )
        }
    }

    private var header: some View {
        VStack(spacing: 8) {
            HStack {
                Text(category.uppercased())
                    .font(.system(size: 12, weight: .black, design: .rounded))
                    .tracking(1.6)
                    .foregroundColor(.challengrYellow)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(
                        Capsule()
                            .fill(Color.white.opacity(0.10))
                    )

                Spacer()
            }

            Text(ServerText.localized(challengeName))
                .font(.system(size: 21, weight: .black, design: .rounded))
                .multilineTextAlignment(.center)
                .foregroundColor(.white)
                .lineLimit(4)
                .minimumScaleFactor(0.72)
                .padding(.horizontal, 4)
        }
        .padding(.horizontal, 6)
    }

    private var bottomBar: some View {
        VStack(spacing: 12) {
            if opponentFinished {
                Label("\(playerRight) hat's geschafft!", systemImage: "flag.checkered")
                    .font(.system(size: 13, weight: .black, design: .rounded))
                    .foregroundColor(.challengrDark)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(Capsule().fill(Color.challengrYellow))
                    .transition(.scale.combined(with: .opacity))
            }

            Text(waitingForOpponent ? "GESCHAFFT – WARTE AUF \(playerRight.uppercased())" : "CHALLENGE GESCHAFFT?")
                .font(.system(size: 14, weight: .black, design: .rounded))
                .tracking(1.2)
                .foregroundColor(.white.opacity(0.85))
                .multilineTextAlignment(.center)

            HStack(spacing: 14) {
                if waitingForOpponent {
                    HStack(spacing: 8) {
                        ProgressView().tint(.white)
                        Text("WARTEN …")
                            .font(.system(size: 15, weight: .black, design: .rounded))
                            .foregroundColor(.white)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(RoundedRectangle(cornerRadius: 20, style: .continuous)
                        .fill(Color.challengrGreen.opacity(0.35)))
                } else {
                    GamePrimaryButton(title: String(localized: "Geschafft"), color: .challengrGreen) {
                        onFinished()
                    }
                }

                Button(action: onSurrender) {
                    HStack(spacing: 8) {
                        Text("AUFGEBEN")
                            .font(.system(size: 17, weight: .black, design: .rounded))
                            .tracking(1)
                        Text("✖")
                            .font(.system(size: 17, weight: .black, design: .rounded))
                    }
                    .foregroundColor(.white.opacity(0.92))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
                    .background(
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .fill(
                                LinearGradient(
                                    colors: [
                                        Color.black.opacity(0.55),
                                        Color.black.opacity(0.30)
                                    ],
                                    startPoint: .top,
                                    endPoint: .bottom
                                )
                            )
                    )
                    .overlay(
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .stroke(
                                LinearGradient(
                                    colors: [
                                        Color.challengrRed,
                                        Color.challengrRed.opacity(0.55)
                                    ],
                                    startPoint: .topLeading,
                                    endPoint: .bottomTrailing
                                ),
                                lineWidth: 2
                            )
                    )
                    .shadow(color: .black.opacity(0.55), radius: 18, x: 0, y: 12)
                    .shadow(color: Color.challengrRed.opacity(0.35), radius: 18, x: 0, y: 0)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(14)
        .background(
            RoundedRectangle(cornerRadius: 26, style: .continuous)
                .fill(Color.white.opacity(0.06))
        )
        .overlay(
            RoundedRectangle(cornerRadius: 26, style: .continuous)
                .stroke(Color.white.opacity(0.10), lineWidth: 1)
        )
        .shadow(color: .black.opacity(0.35), radius: 18, x: 0, y: 10)
        .animation(.spring(response: 0.4, dampingFraction: 0.7), value: opponentFinished)
        .animation(.easeInOut(duration: 0.2), value: waitingForOpponent)
    }

    // MARK: - Subviews (Unteransichten)
    // MARK: - Battle stage (Kampf-Bühne)

    private func battleStage(layout: BattleStageLayout) -> some View {
        ZStack {
            VStack {
                HStack {
                    playerStrip(
                        name: playerLeft,
                        color: .challengrYellow,
                        character: AvatarPresets.persistedPreset().character ?? .own,
                        facing: .right,
                        alignRight: false,
                        layout: layout
                    )
                    .offset(x: stripsAppeared ? 0 : -260)
                    .opacity(stripsAppeared ? 1 : 0)

                    Spacer(minLength: 0)
                }

                Spacer(minLength: 0)

                vsCenter

                Spacer(minLength: 0)

                HStack {
                    Spacer(minLength: 0)

                    playerStrip(
                        name: playerRight,
                        color: .challengrRed,
                        character: opponentCharacter,
                        facing: .left,
                        alignRight: true,
                        layout: layout
                    )
                    .offset(x: stripsAppeared ? 0 : 260)
                    .opacity(stripsAppeared ? 1 : 0)
                }
            }
            .padding(.horizontal, 8)
            .padding(.vertical, 6)

            // Emote-Auswahl über allem (sonst liegt das VS-Logo darüber)
            emoteControl
                .frame(maxWidth: .infinity, alignment: .leading)
                .zIndex(10)
        }
        .frame(height: layout.stageHeight)
        .padding(.top, 4)
    }

    private func playerStrip(
        name: String,
        color: Color,
        character: GameCharacter,
        facing: Character3DView.Facing,
        alignRight: Bool,
        layout: BattleStageLayout
    ) -> some View {
        let modelSize = layout.avatarSize
        let stripHeight = layout.stripHeight
        let nameFont: CGFloat = layout.compact ? 12 : 13

        return HStack(alignment: .bottom, spacing: 12) {
            if alignRight {
                Text(name.uppercased())
                    .font(.system(size: nameFont, weight: .black, design: .rounded))
                    .tracking(1)
                    .foregroundColor(.white.opacity(0.9))
                    .lineLimit(1)
                    .minimumScaleFactor(0.45)
                    .allowsTightening(true)
                    .frame(maxWidth: layout.nameMaxWidth, alignment: .leading)
                    .layoutPriority(1)
                    .padding(.leading, 16)
                    .padding(.top, 10)
                    .padding(.bottom, 4)

                CharacterAvatarView(character: character, facing: facing)
                    .overlay(alignment: .top) {
                        EmoteBubble(event: alignRight ? opponentEmote : ownEmote).offset(y: 4)
                    }
                    .frame(width: modelSize.width, height: modelSize.height, alignment: .bottom)
                    .padding(.trailing, 6)
            } else {
                CharacterAvatarView(character: character, facing: facing)
                    .overlay(alignment: .top) {
                        EmoteBubble(event: alignRight ? opponentEmote : ownEmote).offset(y: 4)
                    }
                    .frame(width: modelSize.width, height: modelSize.height, alignment: .bottom)
                    .padding(.leading, 6)

                Text(name.uppercased())
                    .font(.system(size: nameFont, weight: .black, design: .rounded))
                    .tracking(1)
                    .foregroundColor(.white.opacity(0.9))
                    .lineLimit(1)
                    .minimumScaleFactor(0.45)
                    .allowsTightening(true)
                    .frame(maxWidth: layout.nameMaxWidth, alignment: .trailing)
                    .layoutPriority(1)
                    .padding(.trailing, 16)
                    .padding(.top, 10)
                    .padding(.bottom, 4)
            }
        }
        .frame(height: stripHeight)
        .frame(maxWidth: layout.stageWidth, alignment: alignRight ? .trailing : .leading)
        .background {
            ZStack {
                battleStripBackground(color: color, alignRight: alignRight)

                // Readability + team tint
                Color.black.opacity(0.45)

                LinearGradient(
                    colors: [
                        color.opacity(0.32),
                        Color.clear
                    ],
                    startPoint: alignRight ? .trailing : .leading,
                    endPoint: alignRight ? .leading : .trailing
                )

                // Slight highlight to keep it from looking flat
                LinearGradient(
                    colors: [
                        Color.white.opacity(0.10),
                        Color.clear
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
            }
            .clipped() // prevent any image bleed
        }
        .clipShape(ChamferedCard(alignRight: alignRight))
        .overlay(
            ChamferedCard(alignRight: alignRight)
                .stroke(color.opacity(0.45), lineWidth: 1.5)
        )
    }

    /// On-brand player strip backdrop: dark base + team-colored glow + faint
    /// diagonal speed lines. Replaces a mismatched stock "war photo" image.
    private func battleStripBackground(color: Color, alignRight: Bool) -> some View {
        ZStack {
            LinearGradient(
                colors: [Color.challengrDark, Color.black],
                startPoint: .top,
                endPoint: .bottom
            )

            RadialGradient(
                colors: [color.opacity(0.45), Color.clear],
                center: alignRight ? .bottomLeading : .bottomTrailing,
                startRadius: 4,
                endRadius: 220
            )

            GeometryReader { geo in
                Path { path in
                    let spacing: CGFloat = 22
                    var x: CGFloat = -geo.size.height
                    while x < geo.size.width {
                        path.move(to: CGPoint(x: x, y: 0))
                        path.addLine(to: CGPoint(x: x + geo.size.height, y: geo.size.height))
                        x += spacing
                    }
                }
                .stroke(Color.white.opacity(0.05), lineWidth: 3)
            }
        }
    }

    /// Emoji- und Sticker-Button links neben dem VS – klappen die Emote-Auswahl auf.
    @ViewBuilder
    private var emoteControl: some View {
        if let onSendEmote {
            HStack(spacing: 6) {
                Button {
                    withAnimation(.spring(response: 0.3, dampingFraction: 0.75)) {
                        showEmotePicker.toggle()
                        showStickerPicker = false
                    }
                } label: {
                    Image(systemName: showEmotePicker ? "xmark" : "face.smiling.inverse")
                        .font(.system(size: 20, weight: .bold))
                        .foregroundColor(.challengrDark)
                        .frame(width: 44, height: 44)
                        .background(Circle().fill(Color.challengrYellow))
                        .shadow(color: .black.opacity(0.35), radius: 6, y: 3)
                }
                .accessibilityLabel(showEmotePicker ? "Emotes schließen" : "Emote senden")

                if !showEmotePicker {
                    Button {
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.75)) { showStickerPicker.toggle() }
                    } label: {
                        Group {
                            if showStickerPicker {
                                Image(systemName: "xmark")
                                    .font(.system(size: 20, weight: .bold))
                                    .foregroundColor(.challengrDark)
                            } else {
                                StickerImage(sticker: Stickers.all[0], size: 42)
                            }
                        }
                        .frame(width: 44, height: 44)
                        .background(Circle().fill(showStickerPicker ? Color.challengrYellow : Color.white))
                        .shadow(color: .black.opacity(0.35), radius: 6, y: 3)
                        // wie auf der Karte: wie viele man noch schicken kann
                        .overlay(alignment: .topTrailing) {
                            if !showStickerPicker { StickerCountBadge(count: stickers.sendableCount) }
                        }
                    }
                    .accessibilityLabel(showStickerPicker ? "Sticker schließen" : "Sticker senden, \(stickers.sendableCount) übrig")
                    .transition(.scale.combined(with: .opacity))
                }

                if showEmotePicker {
                    HStack(spacing: 2) {
                        ForEach(Emotes.battle, id: \.self) { emoji in
                            Button {
                                onSendEmote(emoji)
                                withAnimation { showEmotePicker = false }
                            } label: {
                                Text(emoji).font(.system(size: 24)).frame(width: 34, height: 40)
                            }
                            .accessibilityLabel("Emote \(emoji)")
                        }
                    }
                    .padding(.horizontal, 6)
                    .background(Capsule().fill(Color.white))
                    .shadow(color: .black.opacity(0.35), radius: 6, y: 3)
                    .transition(.scale(scale: 0.3, anchor: .leading).combined(with: .opacity))
                }
            }
            // Sticker-Raster klappt unter den Knöpfen auf, ohne die Leiste zu verschieben (leere bleiben grau)
            .overlay(alignment: .topLeading) {
                if showStickerPicker {
                    Group {
                        if stickers.found.isEmpty {
                            Text("Noch keine Sticker – wie du welche bekommst, steht im Menü unter „Sticker“.")
                                .font(.system(size: 13, weight: .semibold, design: .rounded))
                                .foregroundColor(.white.opacity(0.85))
                                .frame(width: 220, alignment: .leading)
                                .padding(6)
                        } else {
                            LazyVGrid(columns: Array(repeating: GridItem(.fixed(54), spacing: 4), count: 5), spacing: 4) {
                                ForEach(stickers.found) { sticker in
                                    let count = stickers.count(of: sticker.id)
                                    Button {
                                        onSendEmote(sticker.token)
                                        withAnimation { showStickerPicker = false }
                                    } label: {
                                        StickerImage(sticker: sticker, size: 54)
                                            .opacity(count > 0 ? 1 : 0.35)
                                            .overlay(alignment: .topTrailing) {
                                                StickerCountBadge(count: count)
                                            }
                                    }
                                    .disabled(count == 0)
                                    .accessibilityLabel("Sticker: \(sticker.label), \(count) übrig")
                                }
                            }
                        }
                    }
                    .padding(8)
                    .background(RoundedRectangle(cornerRadius: 18).fill(Color.challengrDark.opacity(0.96)))
                    .overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.white.opacity(0.15), lineWidth: 1))
                    .shadow(color: .black.opacity(0.45), radius: 10, y: 4)
                    .fixedSize()
                    .offset(y: 52)
                    .transition(.scale(scale: 0.3, anchor: .topLeading).combined(with: .opacity))
                }
            }
            .padding(.leading, 10)
        }
    }

    private var vsCenter: some View {
        ZStack {
            // Expanding impact ring on entrance.
            Circle()
                .stroke(Color.white.opacity(vsFlash ? 0 : 0.85), lineWidth: 3)
                .frame(width: vsFlash ? 150 : 40, height: vsFlash ? 150 : 40)

            // Split-color disc (each fighter's color) glowing behind the badge,
            // instead of a busy radiating pattern.
            Circle()
                .fill(
                    AngularGradient(
                        colors: [
                            .challengrYellow, .challengrYellow,
                            .challengrRed, .challengrRed,
                            .challengrYellow
                        ],
                        center: .center
                    )
                )
                .frame(width: 84, height: 84)
                .blur(radius: 18)
                .opacity(0.55)

            RoundedRectangle(cornerRadius: 18, style: .continuous)
                .fill(
                    LinearGradient(
                        colors: [
                            Color.black.opacity(0.35),
                            Color.black.opacity(0.20)
                        ],
                        startPoint: .top,
                        endPoint: .bottom
                    )
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 18, style: .continuous)
                        .stroke(Color.white.opacity(0.18), lineWidth: 1)
                )
                .shadow(color: .black.opacity(0.5), radius: 12, x: 0, y: 8)
                .shadow(color: Color.challengrYellow.opacity(0.12), radius: 18, x: 0, y: 0)
                .shadow(color: Color.challengrRed.opacity(0.12), radius: 18, x: 0, y: 0)

            Text("VS")
                .font(.system(size: 28, weight: .black, design: .rounded))
                .tracking(1.2)
                .foregroundColor(.white)
        }
        .frame(width: 70, height: 66)
        .scaleEffect(vsAppeared ? 1 : 0.2)
        .opacity(vsAppeared ? 1 : 0)
        .accessibilityLabel("VS")
    }
}

/// Größen der Spielerkarten aus dem verfügbaren Platz.
/// Früher waren sie fest (Avatar 250 pt + Name min. 110 pt ≈ 394 pt) und liefen
/// auf allen iPhones rechts über den Rand; die Karten überdeckten zudem den Titel.
struct BattleStageLayout: Equatable {
    /// Äußeres Padding (2 × 16) + Bühnen-Padding (2 × 8).
    static let horizontalInsets: CGFloat = 48
    static let vsHeight: CGFloat = 66
    static let nameMinWidth: CGFloat = 72
    /// Name-Padding (16) + Abstand (12) + Avatar-Padding (6).
    static let stripChrome: CGFloat = 34
    static let avatarAspect: CGFloat = 250.0 / 185.0
    static let maxAvatarWidth: CGFloat = 250

    let stageWidth: CGFloat
    let stageHeight: CGFloat
    let avatarSize: CGSize
    let stripHeight: CGFloat
    let nameMaxWidth: CGFloat
    let compact: Bool

    init(stageWidth: CGFloat, stageHeight: CGFloat) {
        self.stageWidth = stageWidth
        self.stageHeight = stageHeight
        // Zwei Karten + VS-Abzeichen übereinander müssen in die Bühne passen
        let maxStripHeight = (stageHeight - Self.vsHeight) / 2
        let maxAvatarHeight = max(80, maxStripHeight - 34)
        let maxAvatarWidth = max(90, stageWidth - Self.nameMinWidth - Self.stripChrome)
        let width = min(Self.maxAvatarWidth, maxAvatarWidth, maxAvatarHeight * Self.avatarAspect)
        let height = width / Self.avatarAspect
        avatarSize = CGSize(width: width, height: height)
        stripHeight = height + 34
        nameMaxWidth = max(Self.nameMinWidth, stageWidth - width - Self.stripChrome)
        compact = height < 160
    }

    /// Breite einer ganzen Spielerkarte (Avatar + Name + Abstände).
    var stripWidth: CGFloat { avatarSize.width + Self.nameMinWidth + Self.stripChrome }
}

/// Card shape with one corner chamfered off, angled toward the VS badge.
/// Gives the two fighter cards a "clash" feel instead of two plain boxes.
private struct ChamferedCard: Shape {
    let alignRight: Bool
    var chamfer: CGFloat = 30

    func path(in rect: CGRect) -> Path {
        let c = min(chamfer, min(rect.width, rect.height) * 0.35)
        var path = Path()

        if alignRight {
            // Bottom-right card: chamfer the top-left corner (faces up/left toward VS).
            path.move(to: CGPoint(x: c, y: 0))
            path.addLine(to: CGPoint(x: rect.width, y: 0))
            path.addLine(to: CGPoint(x: rect.width, y: rect.height))
            path.addLine(to: CGPoint(x: 0, y: rect.height))
            path.addLine(to: CGPoint(x: 0, y: c))
            path.closeSubpath()
        } else {
            // Top-left card: chamfer the bottom-right corner (faces down/right toward VS).
            path.move(to: CGPoint(x: 0, y: 0))
            path.addLine(to: CGPoint(x: rect.width, y: 0))
            path.addLine(to: CGPoint(x: rect.width, y: rect.height - c))
            path.addLine(to: CGPoint(x: rect.width - c, y: rect.height))
            path.addLine(to: CGPoint(x: 0, y: rect.height))
            path.closeSubpath()
        }

        return path
    }
}

/// A player's 3D character, planted on a grounding shadow. The model brings its
/// own idle animation, so the VS screen doesn't feel static.
private struct CharacterAvatarView: View {
    let character: GameCharacter
    let facing: Character3DView.Facing

    var body: some View {
        ZStack(alignment: .bottom) {
            Capsule()
                .fill(Color.black.opacity(0.35))
                .frame(width: 96, height: 18)
                .blur(radius: 8)
                .offset(y: 12)

            Character3DView(character: character, facing: facing)
        }
    }
}
