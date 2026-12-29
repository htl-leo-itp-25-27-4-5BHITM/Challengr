import SwiftUI
import ImageIO

// Kleine Animationen, damit die Karte lebendig wirkt (alles rein lokal, kein Backend nötig).
// Bei "Bewegung reduzieren" bleiben die Pins ruhig.

/// Spieler als Figur auf der (gekippten) Karte: Animation aus dem 3D-Modell, darunter
/// Schatten und ein Bodenring in Rang-Farbe. Beim eigenen Spieler laufen Radar-Wellen über den Boden.
struct MapCharacterPin: View {
    let character: GameCharacter
    let ringColor: Color
    var sonar = false
    var seed: String = ""
    var height: CGFloat = 78
    /// Volles Sticker-Album: goldener Bodenring
    var goldFrame = false
    /// Kopfgeld: pulsierendes rotes Leuchten und Krone
    var bounty = false
    /// Figuren-Stufe: Aura ab 3, Plakette ab 2
    var level = 1

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.mapCrowded) private var crowded
    @Environment(\.mapNight) private var night

    var body: some View {
        TimelineView(.animation(minimumInterval: MapCrowd.spriteInterval(crowded: crowded, sonar: sonar), paused: reduceMotion)) { context in
            let t = context.date.timeIntervalSinceReferenceDate
            ZStack(alignment: .bottom) {
                // Boden: Wellen, Schatten, Ring – flach gedrückt, damit sie auf der Karte "liegen"
                if sonar && !reduceMotion {
                    ForEach(0..<2, id: \.self) { i in
                        let p = MapVibe.ripplePhase(time: t, offset: Double(i) * 0.5)
                        Ellipse()
                            .stroke(ringColor.opacity(0.8 * (1 - p)), lineWidth: 3)
                            .frame(width: 50 + 90 * p, height: (50 + 90 * p) * MapVibe.groundRatio)
                            .offset(y: (50 + 90 * p) * MapVibe.groundRatio / 2 - 12)
                    }
                }
                LevelAura(level: level, time: reduceMotion ? 0 : t)
                if bounty {
                    let pulse = reduceMotion ? 0.5 : (sin(t * 4) + 1) / 2
                    Ellipse()
                        .fill(Bounty.red.opacity(0.35 + 0.25 * pulse))
                        .frame(width: 70 + 14 * pulse, height: (70 + 14 * pulse) * MapVibe.groundRatio)
                        .blur(radius: 6)
                }
                if night > 0 {
                    // Lichtfleck am Boden, damit auch graue Ringe auf der dunklen Karte auffallen
                    Ellipse()
                        .fill(RadialGradient(colors: [MapSprites.rimColor.opacity(0.55), MapSprites.rimColor.opacity(0)],
                                             center: .center, startRadius: 8, endRadius: 46))
                        .frame(width: 92, height: 92)
                        .scaleEffect(y: MapVibe.groundRatio)
                        .frame(height: 54 * MapVibe.groundRatio)
                        .opacity(night)
                }
                Ellipse()
                    .fill(Color.black.opacity(0.3))
                    .frame(width: 42, height: 42 * MapVibe.groundRatio)
                    .blur(radius: 2)
                Ellipse()
                    .stroke(bounty ? AnyShapeStyle(Bounty.red) : goldFrame ? AnyShapeStyle(GoldFrame.gradient) : AnyShapeStyle(ringColor),
                            lineWidth: goldFrame || bounty ? 5 : 3 + night)
                    .frame(width: 54, height: 54 * MapVibe.groundRatio)
                    // nachts leuchtet der Ring, der goldene immer ein bisschen
                    .shadow(color: goldFrame ? Color.yellow.opacity(0.6 + 0.3 * night) : ringColor.opacity(0.9 * night),
                            radius: goldFrame || night > 0 ? 8 : 0)

                let index = reduceMotion ? 0 : MapVibe.spriteFrame(time: t, seed: seed)
                if let frame = MapSprites.frame(of: character, at: index) {
                    Image(uiImage: frame)
                        .resizable()
                        .scaledToFit()
                        // Gleicher Maßstab für alle: höhere Sheets (Merlos Hut) werden größer, nicht gestaucht
                        .frame(height: height * MapSprites.heightFactor(of: frame))
                        .background {
                            // nachts ein heller Rand um die Figur
                            if night > 0, let rim = MapSprites.rim(of: character, at: index) {
                                Image(uiImage: rim)
                                    .resizable()
                                    .padding(-MapSprites.rimPadding * height / MapSprites.referenceHeight)
                                    .opacity(night)
                            }
                        }
                        .shadow(color: bounty ? Bounty.red.opacity(0.9) : .clear, radius: bounty ? 6 : 0)
                        .offset(y: -7)
                        .overlay(alignment: .top) {
                            if bounty { Bounty.tag.offset(y: -22) }
                        }
                        .overlay(alignment: .bottomTrailing) {
                            if level > 1 { LevelPlate(level: level).offset(x: -height * 0.18, y: -4) }
                        }
                }
            }
            // Platz nach oben, damit nichts abgeschnitten wird (Hüte, Schwerter)
            .frame(width: height * 1.6, height: height * MapSprites.maxHeightFactor + 12, alignment: .bottom)
        }
        .accessibilityElement()
        .accessibilityLabel(character.displayName)
    }
}

/// Zerlegt die Sprite-Sheets einmal in Einzelbilder.
enum MapSprites {
    private static var cache: [GameCharacter: [UIImage]] = [:]

    static func frames(of character: GameCharacter) -> [UIImage] {
        if let cached = cache[character] { return cached }
        guard let sheet = UIImage(named: character.mapSheetName)?.cgImage else { return [] }
        let count = GameCharacter.mapSheetFrames
        let w = sheet.width / count
        let frames = (0..<count).compactMap { i in
            sheet.cropping(to: CGRect(x: i * w, y: 0, width: w, height: sheet.height)).map { UIImage(cgImage: $0) }
        }
        cache[character] = frames
        return frames
    }

    // MARK: Heller Rand (nachts)

    static let rimColor = Color(red: 1, green: 0.96, blue: 0.84)
    /// Platz um das Einzelbild für Rand und Schein (Pixel des Sheets)
    static let rimPadding: CGFloat = 14
    private static let rimWidth: CGFloat = 5
    private static var rimCache: [GameCharacter: [Int: UIImage]] = [:]

    /// Umriss der Figur, je Einzelbild einmal gerechnet (erst wenn es gezeigt wird, sonst ruckelt es
    /// beim ersten Mal) – Schatten bei jedem Zeichnen wären bei vielen Spielern zu teuer.
    static func rim(of character: GameCharacter, at index: Int) -> UIImage? {
        let all = frames(of: character)
        guard !all.isEmpty else { return nil }
        let i = index % all.count
        if let cached = rimCache[character]?[i] { return cached }
        let rim = makeRim(all[i])
        rimCache[character, default: [:]][i] = rim
        return rim
    }

    private static func makeRim(_ frame: UIImage) -> UIImage {
        let size = CGSize(width: frame.size.width + 2 * rimPadding, height: frame.size.height + 2 * rimPadding)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 0.5   // halbe Auflösung reicht für den Rand und spart Speicher
        format.opaque = false
        format.preferredRange = .standard
        let color = UIColor(rimColor)
        let shape = UIGraphicsImageRenderer(size: size, format: format).image { _ in
            frame.draw(at: CGPoint(x: rimPadding, y: rimPadding))
            color.setFill()
            UIRectFillUsingBlendMode(CGRect(origin: .zero, size: size), .sourceIn)
        }
        return UIGraphicsImageRenderer(size: size, format: format).image { context in
            // weicher Schein, darüber der klare Rand
            context.cgContext.saveGState()
            context.cgContext.setShadow(offset: .zero, blur: rimPadding / 2, color: color.cgColor)
            shape.draw(at: .zero)
            context.cgContext.restoreGState()
            for i in 0..<12 {
                let a = CGFloat(i) / 12 * 2 * .pi
                shape.draw(at: CGPoint(x: cos(a) * rimWidth, y: sin(a) * rimWidth))
            }
        }
    }

    /// Pixel-Höhe der meisten Sheets – entspricht `MapCharacterPin.height`.
    static let referenceHeight: CGFloat = 217
    /// Höchstes Sheet (Merlo, 265 px) im Verhältnis zur Referenz.
    static let maxHeightFactor: CGFloat = 265 / referenceHeight

    static func heightFactor(of frame: UIImage) -> CGFloat {
        Swift.max(1, frame.size.height * frame.scale / referenceHeight)
    }

    static func frame(of character: GameCharacter, at index: Int) -> UIImage? {
        let all = frames(of: character)
        return all.isEmpty ? nil : all[index % all.count]
    }
}

/// Wer auf der Karte angezeigt wird. Leer = alle Spieler in der Nähe (TestFlight/Live).
/// Für eine Demo mit nur bestimmten Konten hier Namen eintragen.
enum MapPlayerFilter {
    static var allowedNames: [String] = []

    static func isVisible(name: String) -> Bool {
        guard !allowedNames.isEmpty else { return true }
        let n = name.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return allowedNames.contains { $0.lowercased() == n }
    }
}

/// Pin eines anderen Spielers: wippt leicht im eigenen Takt, ploppt beim Erscheinen auf
/// und zeigt ab und zu eine Emoji-Blase oder einen Sticker.
struct LivelyPin<Content: View>: View {
    let seed: String
    var bubble: EmoteEvent? = nil
    /// Figuren-Pins bewegen sich schon selbst
    var bobs = true
    @ViewBuilder let content: Content

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var appeared = false

    var body: some View {
        Group {
            if bobs && !reduceMotion {
                // Nur wippende Pins brauchen eine eigene Animationsschleife
                TimelineView(.animation(minimumInterval: 1 / 30)) { context in
                    pin(bob: MapVibe.bobOffset(time: context.date.timeIntervalSinceReferenceDate, seed: seed))
                }
            } else {
                pin(bob: 0)
            }
        }
        .scaleEffect(appeared || reduceMotion ? 1 : 0.2)
        .opacity(appeared || reduceMotion ? 1 : 0)
        .onAppear {
            withAnimation(.spring(response: 0.45, dampingFraction: 0.55)) { appeared = true }
        }
        .animation(.spring(response: 0.35, dampingFraction: 0.6), value: bubble)
    }

    private func pin(bob: Double) -> some View {
        content
            .offset(y: bob)
            .overlay(alignment: .top) {
                if let bubble {
                    Group {
                        if let sticker = bubble.sticker {
                            // groß genug zum Lesen; wächst nach oben, Unterkante wie bei der Emoji-Blase
                            StickerImage(sticker: sticker, size: 84, animated: true)
                                .shadow(color: .black.opacity(0.3), radius: 4, y: 2)
                                .frame(height: 30, alignment: .bottom)
                        } else {
                            Text(bubble.emoji)
                                .font(.game(.title, .medium))
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(Capsule().fill(.white))
                                .overlay(Capsule().stroke(Color.challengrBlack.opacity(0.15), lineWidth: 1))
                                .shadow(color: .black.opacity(0.25), radius: 4, y: 2)
                        }
                    }
                    .id(bubble.id)
                    .offset(y: (bobs ? -40 : -24) + bob)
                    .transition(.scale(scale: 0.3, anchor: .bottom).combined(with: .opacity))
                    .allowsHitTesting(false)
                }
            }
    }
}

/// Viele Spieler auf einem Fleck (z. B. Schulhof): ab hier laufen die Figuren-Animationen langsamer.
enum MapCrowd {
    static let threshold = 12

    /// Bilder pro Sekunde der Figuren-Animation: normal 15, bei Gedränge 6; der eigene Pin (Sonar) bleibt flüssig.
    static func spriteInterval(crowded: Bool, sonar: Bool) -> Double {
        crowded && !sonar ? 1.0 / 6 : 1.0 / 15
    }
}

private struct MapCrowdedKey: EnvironmentKey {
    static let defaultValue = false
}

extension EnvironmentValues {
    var mapCrowded: Bool {
        get { self[MapCrowdedKey.self] }
        set { self[MapCrowdedKey.self] = newValue }
    }
}

/// Reine Rechenlogik der Karten-Effekte (testbar).
enum MapVibe {
    /// Höhe:Breite eines Kreises auf dem Boden – passt zur gekippten Karte (55°), vorher zu flach.
    static let groundRatio: CGFloat = 0.5

    /// 0…1, eine Welle alle 2 Sekunden; `offset` verschiebt die zweite Welle.
    static func ripplePhase(time: TimeInterval, offset: Double = 0, period: Double = 2) -> Double {
        let x = (time / period + offset).truncatingRemainder(dividingBy: 1)
        return x < 0 ? x + 1 : x
    }

    /// Leichtes Auf und Ab (±3 pt), jeder Spieler mit eigener Phase.
    static func bobOffset(time: TimeInterval, seed: String) -> CGFloat {
        let phase = Double(stableHash(seed) % 628) / 100
        return CGFloat(sin(time * 2.2 + phase) * 3)
    }

    /// Aktuelles Bild der Figuren-Animation (12 Bilder/s, jeder Spieler leicht versetzt).
    static func spriteFrame(time: TimeInterval, seed: String, fps: Double = 12,
                            frames: Int = GameCharacter.mapSheetFrames) -> Int {
        let offset = stableHash(seed) % frames
        return (Int(time * fps) + offset) % frames
    }

    /// Spieler, die neu im Radius sind (nicht beim allerersten Laden).
    static func newArrivals(previous: [String]?, current: [String]) -> [String] {
        guard let previous else { return [] }
        let known = Set(previous)
        return current.filter { !known.contains($0) }
    }

    /// Stabiler Hash (Swift's hashValue ändert sich bei jedem App-Start).
    static func stableHash(_ s: String) -> Int {
        var h: UInt64 = 5381
        for b in s.utf8 { h = (h &* 33) &+ UInt64(b) }
        return Int(h % UInt64(Int.max))
    }
}

// MARK: - Emotes

/// Emotes, die man schicken kann (muss zur Liste im Backend passen: GameSocket.EMOTES).
enum Emotes {
    /// Feste Auswahl statt aller Apple-Emojis (manche sind beleidigend, viele Spieler minderjährig) – wie GameSocket.EMOTES
    static let all = ["🔥", "😤", "💪", "👀", "🏆", "😂", "👋", "🥊", "😎", "🤝", "👏", "🙌", "😅", "🤔", "😱", "🥳", "🎉", "⚡", "🧠", "🏃", "👑", "🤯", "😴", "🙏",
                      "😁", "😆", "🤩", "😏", "🙄", "😬", "🥲", "😭", "😡", "🤫", "🫡", "🤠", "👍", "👎", "🤙", "💯", "🎯", "🚀", "💥", "⚽", "🏀", "🎮", "🐐", "🍕"]
    /// Leiste im Battle (passt in eine Zeile)
    static let battle = Array(all.prefix(8))
    /// Standard-Kurzwahl für die Karte (Begrüßen/Necken); jeder kann sie selbst ändern (EmoteFavorites).
    static let map = ["👋", "🔥", "😤", "💪"]
    /// Wie lange eine Emote-Blase sichtbar bleibt.
    static let visibleSeconds: Double = 2.5

    /// Für VoiceOver: "🔥" bzw. "Sticker: Oida"
    static func spokenName(_ token: String) -> String {
        Stickers.from(token: token).map { String(localized: "Sticker: \($0.label)") } ?? token
    }
}

/// Sticker mit Figuren aus dem Fight-Video (Bilder im Asset-Katalog unter "Sticker").
struct Sticker: Hashable, Identifiable {
    let id: String
    let label: String
    /// Was alte App-Versionen statt des Stickers zeigen (setzt der Server)
    let fallbackEmoji: String

    var assetName: String { "Sticker_\(id)" }
    /// So steht der Sticker in der Kurzwahl neben den Emojis
    var token: String { Stickers.tokenPrefix + id }

    /// Bewegte Fassung (animiertes WebP, Data-Asset "StickerAnim_<id>") – nur für einige Sticker
    var animationData: Data? {
        guard Stickers.animatedIds.contains(id) else { return nil }
        if let cached = Stickers.animationCache[id] { return cached }
        let data = NSDataAsset(name: "StickerAnim_\(id)")?.data
        Stickers.animationCache[id] = data
        return data
    }
}

/// Sticker, die man schicken kann (muss zur Liste im Backend passen: StickerCatalog.FALLBACK).
enum Stickers {
    static let all: [Sticker] = [
        Sticker(id: "aura", label: String(localized: "+1000 Aura"), fallbackEmoji: "🔥"),
        Sticker(id: "gogogo", label: "Gogogo", fallbackEmoji: "⚡"),
        Sticker(id: "1hit", label: String(localized: "1 Hit"), fallbackEmoji: "🥊"),
        Sticker(id: "locked", label: String(localized: "Locked in"), fallbackEmoji: "😤"),
        Sticker(id: "mvp", label: "MVP", fallbackEmoji: "🏆"),
        Sticker(id: "schularbeit", label: String(localized: "Nach der Schularbeit"), fallbackEmoji: "😴"),
        Sticker(id: "vorbei", label: String(localized: "Noch nicht vorbei"), fallbackEmoji: "💪"),
        Sticker(id: "farming", label: String(localized: "Aura Farming"), fallbackEmoji: "😎"),
        Sticker(id: "skillissue", label: String(localized: "Skill Issue"), fallbackEmoji: "😂"),
        Sticker(id: "oida", label: "Oida", fallbackEmoji: "😤"),
        Sticker(id: "minusaura", label: String(localized: "-1000 Aura"), fallbackEmoji: "😅"),
        Sticker(id: "brodachte", label: String(localized: "Bro dachte"), fallbackEmoji: "😂"),
        Sticker(id: "diskussion", label: String(localized: "Diskussion beendet"), fallbackEmoji: "👑"),
        Sticker(id: "baba", label: "Baba", fallbackEmoji: "👋"),
        Sticker(id: "hue", label: String(localized: "Hü? Nie gsehn"), fallbackEmoji: "🤔"),
        Sticker(id: "crazy", label: String(localized: "Das crazy"), fallbackEmoji: "🤯"),
        Sticker(id: "1v1", label: String(localized: "1v1 mich"), fallbackEmoji: "🥊"),
        Sticker(id: "bigbrain", label: String(localized: "Big Brain"), fallbackEmoji: "🧠"),
        Sticker(id: "zauber", label: String(localized: "Lernen? Ich zauber"), fallbackEmoji: "⚡"),
        Sticker(id: "naechste", label: String(localized: "Wer ist der Nächste?"), fallbackEmoji: "👀"),
    ]
    static let tokenPrefix = "stk:"
    /// Sticker bleiben etwas länger stehen als Emojis
    static let visibleSeconds: Double = 3
    /// Diese bewegen sich in der Blase (10 fps, 1,6–2 s in Schleife); in der Auswahl reicht das Standbild
    static let animatedIds: Set<String> = ["aura", "gogogo", "1hit", "oida", "crazy", "farming"]
    fileprivate static var animationCache: [String: Data?] = [:]

    static func byId(_ id: String?) -> Sticker? {
        all.first { $0.id == id }
    }

    /// "stk:aura" → Sticker; Emojis und unbekannte Sticker → nil
    static func from(token: String) -> Sticker? {
        guard token.hasPrefix(tokenPrefix) else { return nil }
        return byId(String(token.dropFirst(tokenPrefix.count)))
    }
}

/// Ein angezeigtes Emote (Emoji oder Sticker); die id sorgt dafür, dass dasselbe Emote zweimal hintereinander neu aufploppt.
struct EmoteEvent: Equatable {
    let id = UUID()
    let emoji: String
    var sticker: Sticker? = nil

    var visibleSeconds: Double { sticker == nil ? Emotes.visibleSeconds : Stickers.visibleSeconds }
}

extension EmoteEvent {
    /// Aus Auswahl oder Kurzwahl: Emoji oder "stk:<id>"
    init(token: String) {
        if let sticker = Stickers.from(token: token) {
            self.init(emoji: sticker.fallbackEmoji, sticker: sticker)
        } else {
            self.init(emoji: token)
        }
    }
}

/// Sticker-Bild (hat schon einen weißen Rand, braucht keine Blase); `animated` spielt die bewegte Fassung, falls es eine gibt.
struct StickerImage: View {
    let sticker: Sticker
    var size: CGFloat
    var animated = false

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Group {
            if animated, !reduceMotion, let data = sticker.animationData {
                AnimatedStickerImage(data: data, still: sticker.assetName)
            } else {
                Image(sticker.assetName)
                    .resizable()
                    .scaledToFit()
            }
        }
        .frame(width: size, height: size)
        .accessibilityLabel("Sticker: \(sticker.label)")
    }
}

/// Spielt ein animiertes WebP ab (ImageIO liefert die Bilder im Takt der Datei); bis zum ersten Bild das Standbild.
private struct AnimatedStickerImage: View {
    let data: Data
    let still: String

    @State private var frame: CGImage?
    @State private var player = StickerPlayer()

    var body: some View {
        Group {
            if let frame {
                Image(decorative: frame, scale: 1).resizable().scaledToFit()
            } else {
                Image(still).resizable().scaledToFit()
            }
        }
        .onAppear { player.play(data) { frame = $0 } }
        .onDisappear { player.stop() }
    }
}

/// Hält das Abspielen an, sobald die Blase verschwindet (sonst liefe ImageIO in der Schleife weiter).
private final class StickerPlayer {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    private var running = false

    func play(_ data: Data, onFrame: @escaping (CGImage) -> Void) {
        guard !running else { return }
        running = true
        // Block kommt auf der Main-Queue
        CGAnimateImageDataWithBlock(data as CFData, nil) { [weak self] _, image, stop in
            guard let self, self.running else { stop.pointee = true; return }
            onFrame(image)
        }
    }

    func stop() { running = false }
}

/// Emoji oder Sticker in Kurzwahl und Auswahl ("🔥" oder "stk:aura").
struct EmoteGlyph: View {
    let token: String
    var emojiSize: CGFloat = 22
    var stickerSize: CGFloat = 40

    var body: some View {
        if let sticker = Stickers.from(token: token) {
            StickerImage(sticker: sticker, size: stickerSize)
        } else {
            Text(token).font(.system(size: emojiSize))
        }
    }
}

/// Sprechblase mit Emote über einer Figur (Battle, eigener Pin auf der Karte).
/// Sticker stehen ohne Kreis und wachsen nach oben – die Unterkante bleibt dort, wo die Emoji-Blase endet.
struct EmoteBubble: View {
    let event: EmoteEvent?
    var stickerSize: CGFloat = 104

    /// Höhe der Emoji-Blase (34 pt Emoji + Rand)
    private static let emojiBubbleHeight: CGFloat = 60

    var body: some View {
        ZStack {
            if let event {
                Group {
                    if let sticker = event.sticker {
                        StickerImage(sticker: sticker, size: stickerSize, animated: true)
                            .shadow(color: .black.opacity(0.35), radius: 6, y: 3)
                            .frame(height: Self.emojiBubbleHeight, alignment: .bottom)
                    } else {
                        Text(event.emoji)
                            .font(.game(.display, .medium))
                            .padding(10)
                            .background(Circle().fill(.white))
                            .overlay(Circle().stroke(Color.challengrDark.opacity(0.2), lineWidth: 1))
                            .shadow(color: .black.opacity(0.35), radius: 6, y: 3)
                    }
                }
                .id(event.id)
                .transition(.scale(scale: 0.2, anchor: .bottom).combined(with: .opacity))
            }
        }
        .animation(.spring(response: 0.35, dampingFraction: 0.55), value: event)
        .allowsHitTesting(false)
    }
}

// MARK: - Hotspot

/// Hotspot auf der Karte: gelbe Raute mit Fahne (bzw. Ortssymbol) schwebt hoch über einem Lichtstrahl und einer
/// gelben Bodenplatte – so hebt sie sich klar von Spielern und von der Menü-Münze ab. Grau mit Haken, wenn heute erledigt.
/// Ein Tipp darauf checkt ein, wenn man in Reichweite ist.
struct HotspotMarker: View {
    let name: String
    let checkedIn: Bool
    /// Orte aus OpenStreetMap: Symbol (Park, Brunnen …) – kleiner und niedriger als die Schule, damit die Karte ruhig bleibt
    var symbol: String? = nil
    /// Man steht gerade im Kreis und kann einchecken
    var inRange: Bool = false

    /// Wie hoch das Zeichen über dem Boden schwebt (höher als eine Figur)
    static let coinLift: CGFloat = 96
    private var lift: CGFloat { symbol == nil ? Self.coinLift : 58 }
    private var coinSize: CGFloat { symbol == nil ? 50 : 38 }

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Environment(\.mapNight) private var night

    var body: some View {
        // Erledigt: nur noch jede halbe Minute neu zeichnen (Countdown), sonst flüssig schweben
        TimelineView(.animation(minimumInterval: checkedIn ? 30 : 1 / 20, paused: reduceMotion && !checkedIn)) { context in
            let t = context.date.timeIntervalSinceReferenceDate
            let hover = (reduceMotion || checkedIn) ? 0 : CGFloat(sin(t * 2.4) * 4)
            let pulse = MapVibe.ripplePhase(time: t, period: 1.6)
            let accent = checkedIn ? Color.gray : Color.challengrYellow
            ZStack(alignment: .bottom) {
                if !checkedIn && !reduceMotion {
                    Ellipse()
                        .stroke(Color.challengrYellow.opacity(0.9 * (1 - pulse)), lineWidth: 3)
                        .frame(width: 60 + 50 * pulse, height: (60 + 50 * pulse) * MapVibe.groundRatio)
                        .offset(y: (60 + 50 * pulse) * MapVibe.groundRatio / 2 - 14)
                }
                // Bodenplatte
                Ellipse()
                    .fill(accent.opacity(0.35))
                    .overlay(Ellipse().stroke(accent, style: StrokeStyle(lineWidth: 2.5, dash: [6, 4])))
                    .frame(width: 62, height: 62 * MapVibe.groundRatio)
                // Lichtstrahl vom Boden zum Zeichen
                LinearGradient(colors: [accent.opacity(0), accent.opacity(checkedIn ? 0.35 : 0.75)],
                               startPoint: .top, endPoint: .bottom)
                    .frame(width: 10, height: lift)
                    .clipShape(Capsule())
                    .offset(y: -14)
                HotspotBadge(symbol: symbol ?? HotspotBadge.defaultSymbol, size: coinSize, done: checkedIn)
                    // nachts glüht das Zeichen
                    .shadow(color: night > 0 && !checkedIn ? Color.challengrYellow.opacity(0.9 * night) : .black.opacity(0.25),
                            radius: night > 0 ? 4 + 8 * night : 4, y: night > 0 ? 0 : 3)
                    .offset(y: -lift + hover)
                    .overlay(alignment: .top) {
                        // In Reichweite: Hinweis, dass ein Tipp eincheckt (es gibt keinen eigenen Knopf mehr)
                        if inRange && !checkedIn {
                            Text("TIPPEN")
                                .font(.game(.caption, .black))
                                .tracking(0.8)
                                .foregroundColor(.challengrDark)
                                .padding(.horizontal, 7).padding(.vertical, 3)
                                .background(Capsule().fill(Color.white))
                                .overlay(Capsule().stroke(Color.challengrDark, lineWidth: 1.5))
                                .fixedSize()
                                .offset(y: -lift + hover - 26)
                        }
                    }
                    .overlay(alignment: .topTrailing) {
                        if checkedIn {
                            Image(systemName: "checkmark.circle.fill")
                                .font(.game(.title, .bold))
                                .foregroundStyle(.white, Color.challengrGreen)
                                .offset(x: 4, y: -lift)
                        }
                    }
                    .overlay(alignment: .top) {
                        // Countdown bis man wieder einchecken kann
                        if checkedIn {
                            Label(HotspotSchedule.shortText(until: HotspotSchedule.nextCheckin(after: context.date), now: context.date),
                                  systemImage: "clock.fill")
                                .font(.game(.caption, .black))
                                .foregroundColor(.white)
                                .padding(.horizontal, 6).padding(.vertical, 2)
                                .background(Capsule().fill(Color.challengrDark.opacity(0.85)))
                                .fixedSize()
                                .offset(y: -lift - 18)
                        }
                    }
            }
            .frame(width: 110, height: lift + 76, alignment: .bottom)
        }
        .accessibilityElement()
        .accessibilityLabel("Hotspot \(name)\(checkedIn ? String(localized: ", heute erledigt") : "")")
        .accessibilityHint(inRange && !checkedIn ? String(localized: "Tippen zum Einchecken") : "")
    }
}

/// Zeichen eines Hotspots: gelbe Raute mit Symbol – bewusst keine Münze, damit man es nicht mit dem Menü verwechselt.
struct HotspotBadge: View {
    static let defaultSymbol = "flag.fill"
    let symbol: String
    var size: CGFloat = 50
    var done: Bool = false

    var body: some View {
        let side = size * 0.74
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.16)
                .fill(LinearGradient(colors: done ? [Color(white: 0.8), Color(white: 0.6)]
                                                  : [Color.challengrYellow, Color.challengrYellow.opacity(0.75)],
                                     startPoint: .top, endPoint: .bottom))
                .overlay(RoundedRectangle(cornerRadius: size * 0.16).stroke(Color.challengrDark, lineWidth: max(2, size * 0.05)))
                .frame(width: side, height: side)
                .rotationEffect(.degrees(45))
            Image(systemName: symbol)
                .font(.system(size: size * 0.36, weight: .black))
                .foregroundStyle(Color.challengrDark.opacity(done ? 0.6 : 1))
        }
        .frame(width: size, height: size)
    }
}
