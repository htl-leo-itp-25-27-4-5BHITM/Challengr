import SwiftUI
import SceneKit

/// Riss-Wächter als 3D-Modell mit Gelenken in seiner Arena: steigt aus dem Riss, brüllt, zuckt bei Treffern,
/// holt zum Riss-Schlag aus, taumelt im Finale und zerbricht am Ende. Bis das erste Bild gezeichnet ist
/// (oder falls SceneKit nur Magenta zeichnet), ist das gerenderte Bild zu sehen – wie bei `Character3DView`.
struct Boss3DView: View {
    let events: [BossStageEvent]

    @State private var showsModel = false

    var body: some View {
        ZStack {
            if !showsModel {
                Image(RiftBoss.imageName).resizable().scaledToFit().padding(.vertical, 24)
            }
            BossSceneView(events: events) { ok in
                showsModel = ok
            }
            .opacity(showsModel ? 1 : 0.011)
        }
        .accessibilityElement()
        .accessibilityLabel("Der Riss-Wächter")
    }
}

private struct BossSceneView: UIViewRepresentable {
    let events: [BossStageEvent]
    let onResult: (Bool) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onResult: onResult) }

    func makeUIView(context: Context) -> SCNView {
        let view = SCNView()
        view.backgroundColor = .clear
        view.isOpaque = false
        view.antialiasingMode = .multisampling4X
        view.preferredFramesPerSecond = 30
        view.isPlaying = true
        view.isUserInteractionEnabled = false
        view.delegate = context.coordinator
        context.coordinator.view = view

        guard let stage = BossStage.build() else {
            print("❌ Boss-Arena konnte nicht gebaut werden")
            DispatchQueue.main.async { onResult(false) }
            return view
        }
        let coordinator = context.coordinator
        coordinator.stage = stage
        coordinator.pending = events
        CharacterRenderGate.enqueue { release in
            coordinator.release = release
            view.prepare([stage.scene]) { _ in
                DispatchQueue.main.async {
                    coordinator.awaitingFirstFrame = true
                    view.scene = stage.scene
                    view.pointOfView = stage.camera
                    stage.rise()
                    coordinator.play(coordinator.pending)
                }
            }
        }
        return view
    }

    func updateUIView(_ view: SCNView, context: Context) {
        context.coordinator.onResult = onResult
        context.coordinator.play(events)
    }

    static func dismantleUIView(_ view: SCNView, coordinator: Coordinator) {
        coordinator.releaseGate()
    }

    final class Coordinator: NSObject, SCNSceneRendererDelegate {
        weak var view: SCNView?
        var stage: BossStage?
        var onResult: (Bool) -> Void
        var release: (() -> Void)?
        var awaitingFirstFrame = false
        /// Ereignisse, die ankamen, bevor die Szene bereit war
        var pending: [BossStageEvent] = []
        private var lastEventId = 0

        init(onResult: @escaping (Bool) -> Void) { self.onResult = onResult }

        func play(_ events: [BossStageEvent]) {
            guard let stage, view?.scene != nil else {
                pending = events
                return
            }
            for event in events where event.id > lastEventId {
                lastEventId = event.id
                stage.play(event.kind)
            }
        }

        func releaseGate() {
            release?()
            release = nil
        }

        func renderer(_ renderer: SCNSceneRenderer, didRenderScene scene: SCNScene, atTime time: TimeInterval) {
            guard awaitingFirstFrame else { return }
            awaitingFirstFrame = false
            DispatchQueue.main.async { self.checkFirstFrame() }
        }

        private func checkFirstFrame() {
            defer { releaseGate() }
            guard let view else { return }
            if let image = view.snapshot().cgImage, MagentaCheck.isMostlyMagenta(image) {
                print("⚠️ Boss-Arena zeichnet Magenta – Bild bleibt")
                view.scene = nil
                onResult(false)
            } else {
                onResult(true)
            }
        }
    }
}

// MARK: - Arena und Animationen

/// Arena, Licht, Kamera und der Boss mit seinen Gliedern (Knoten aus `RissWaechter.scn`: torso, head, eye, pupil,
/// jaw, cracks, armL/R, foreL/R, legL/R, rift – jeder sitzt an seinem Gelenk).
/// Nur Standard-Materialien und -Lichter (keine eigenen Shader, keine Partikelsysteme).
/// `nonisolated` wie `QuizStudio`: sonst stürzt das Freigeben im Back-Deploy-Shim ab. Aufrufe nur vom Main-Thread.
nonisolated final class BossStage {
    let scene: SCNScene
    let camera: SCNNode

    private let root: SCNNode
    /// Hoch und runter: aus dem Riss steigen, springen, einknicken, versinken
    private let lift: SCNNode
    /// Zucken bei Treffern (immer um den Nullpunkt)
    private let body: SCNNode
    private let rig: SCNNode
    private var limbs: [String: SCNNode] = [:]
    /// Seitwärts-Schritt beim Ausweichen
    private let cameraRig: SCNNode
    private let glowLight: SCNNode
    private let flashLight: SCNNode
    private let warnRing: SCNNode
    private let shards: SCNNode
    /// Violette Kristalle (Krone, Schultern, Auge, Splitter, Arena) – wechseln mit der Stimmung die Farbe
    private var crystalMaterials: [SCNMaterial] = []

    private enum Mood { case calm, rage, finale, gone }
    private var mood = Mood.calm
    /// Er holt gerade aus: Glieder bleiben oben, bis der Schlag einschlägt
    private var holding = false
    private var moveToken = 0
    private var lastHit: TimeInterval = 0

    static let rift = UIColor(red: 0.71, green: 0.36, blue: 1.0, alpha: 1)
    static let rageRed = UIColor(red: 1.0, green: 0.20, blue: 0.24, alpha: 1)
    static let gold = UIColor(red: 1.0, green: 0.82, blue: 0.10, alpha: 1)
    static let healGreen = UIColor(red: 0.30, green: 0.95, blue: 0.50, alpha: 1)

    static let cameraHome = SCNVector3(0, 1.45, 6.6)
    static let lookAt = SCNVector3(0, 1.0, 0)

    private init(scene: SCNScene, camera: SCNNode, cameraRig: SCNNode, lift: SCNNode, body: SCNNode, rig: SCNNode,
                 glowLight: SCNNode, flashLight: SCNNode, warnRing: SCNNode, shards: SCNNode) {
        self.scene = scene
        self.camera = camera
        self.cameraRig = cameraRig
        self.root = scene.rootNode
        self.lift = lift
        self.body = body
        self.rig = rig
        self.glowLight = glowLight
        self.flashLight = flashLight
        self.warnRing = warnRing
        self.shards = shards
    }

    static func build() -> BossStage? {
        guard let url = Bundle.main.url(forResource: "RissWaechter", withExtension: "scn"),
              let loaded = try? SCNScene(url: url),
              let rig = loaded.rootNode.childNodes.first,
              rig.childNode(withName: "torso", recursively: true) != nil else { return nil }

        let scene = SCNScene()
        scene.background.contents = UIColor.clear
        let root = scene.rootNode

        // Boden: dunkle Scheibe mit leuchtendem Rand und einem Runenkreis, der sich langsam dreht
        let floor = SCNNode(geometry: SCNCylinder(radius: 2.5, height: 0.06))
        floor.geometry?.firstMaterial = material(UIColor(red: 0.09, green: 0.04, blue: 0.17, alpha: 1))
        floor.position = SCNVector3(0, -0.035, 0)
        root.addChildNode(floor)
        let crystal = glow(rift)
        let rim = SCNNode(geometry: SCNTorus(ringRadius: 2.5, pipeRadius: 0.03))
        rim.geometry?.firstMaterial = crystal
        root.addChildNode(rim)
        let runes = SCNNode()
        let circle = SCNNode(geometry: SCNTorus(ringRadius: 1.8, pipeRadius: 0.012))
        circle.geometry?.firstMaterial = crystal
        runes.addChildNode(circle)
        for i in 0..<16 {
            let a = Float(i) / 16 * .pi * 2
            let mark = SCNNode(geometry: SCNBox(width: i % 4 == 0 ? 0.30 : 0.12, height: 0.012, length: 0.05, chamferRadius: 0))
            mark.geometry?.firstMaterial = crystal
            mark.position = SCNVector3(1.8 * cos(a), 0.005, 1.8 * sin(a))
            mark.eulerAngles.y = -a
            runes.addChildNode(mark)
        }
        runes.runAction(.repeatForever(.rotateBy(x: 0, y: .pi * 2, z: 0, duration: 40)))
        root.addChildNode(runes)

        // Kristall-Zacken im Hintergrund – geben der Arena Tiefe
        let rock = material(UIColor(red: 0.13, green: 0.10, blue: 0.20, alpha: 1))
        for (x, z, h, tilt) in [(-1.9, -1.3, 2.6, 0.16), (-1.1, -2.0, 1.7, 0.08), (-2.3, -0.3, 1.3, 0.24),
                                (1.9, -1.4, 2.3, -0.14), (1.1, -2.1, 1.5, -0.06), (2.3, -0.4, 1.5, -0.22)] {
            let spire = SCNNode(geometry: SCNCone(topRadius: 0, bottomRadius: h * 0.16, height: h))
            spire.geometry?.firstMaterial = rock
            spire.position = SCNVector3(Float(x), Float(h / 2), Float(z))
            spire.eulerAngles.z = Float(tilt)
            let tip = SCNNode(geometry: SCNCone(topRadius: 0, bottomRadius: h * 0.05, height: h * 0.3))
            tip.geometry?.firstMaterial = crystal
            tip.position = SCNVector3(0, Float(h * 0.36), 0)
            spire.addChildNode(tip)
            root.addChildNode(spire)
        }

        // Schwebende Splitter kreisen um den Boss
        let shards = SCNNode()
        for i in 0..<12 {
            let a = Float(i) / 12 * .pi * 2
            let radius: Float = 1.5 + Float(i % 3) * 0.32
            let shard = SCNNode(geometry: SCNPyramid(width: 0.07, height: 0.2, length: 0.07))
            shard.geometry?.firstMaterial = crystal
            shard.position = SCNVector3(radius * cos(a), 0.5 + Float(i % 5) * 0.42, radius * sin(a))
            shard.eulerAngles = SCNVector3(Float(i) * 0.7, 0, Float(i) * 0.4)
            let bob = SCNAction.sequence([.moveBy(x: 0, y: 0.14, z: 0, duration: 1.1 + Double(i % 4) * 0.2),
                                          .moveBy(x: 0, y: -0.14, z: 0, duration: 1.1 + Double(i % 4) * 0.2)])
            bob.timingMode = .easeInEaseOut
            shard.runAction(.repeatForever(bob))
            shard.runAction(.repeatForever(.rotateBy(x: 0, y: .pi * 2, z: 0, duration: 3 + Double(i % 3))))
            shards.addChildNode(shard)
        }
        root.addChildNode(shards)

        // Roter Warnkreis für den Riss-Schlag, anfangs unsichtbar
        let warnRing = SCNNode(geometry: SCNTorus(ringRadius: 1, pipeRadius: 0.035))
        warnRing.geometry?.firstMaterial = glow(rageRed)
        warnRing.position = SCNVector3(0, 0.03, 0)
        warnRing.opacity = 0
        root.addChildNode(warnRing)

        // Boss: holder (Platz + Blickrichtung) → lift → body → rig
        let holder = SCNNode()
        holder.eulerAngles.y = -0.12
        let lift = SCNNode()
        let body = SCNNode()
        body.addChildNode(rig)
        lift.addChildNode(body)
        holder.addChildNode(lift)
        root.addChildNode(holder)

        // Licht
        let ambient = SCNNode()
        ambient.light = SCNLight()
        ambient.light?.type = .ambient
        ambient.light?.intensity = 420
        ambient.light?.color = UIColor(red: 0.85, green: 0.8, blue: 1.0, alpha: 1)
        root.addChildNode(ambient)
        let key = SCNNode()
        key.light = SCNLight()
        key.light?.type = .directional
        key.light?.intensity = 650
        key.eulerAngles = SCNVector3(-0.75, -0.5, 0)
        root.addChildNode(key)
        // Kantenlicht von hinten in der Farbe des Risses
        for x: Float in [-2.4, 2.4] {
            let back = SCNNode()
            back.light = SCNLight()
            back.light?.type = .omni
            back.light?.color = rift
            back.light?.intensity = 700
            back.position = SCNVector3(x, 2.2, -1.6)
            root.addChildNode(back)
        }
        // Stimmungslicht von vorn unten (Raserei rot, Finale gold) und Blitzlicht für Treffer – beide anfangs aus
        let glowLight = SCNNode()
        glowLight.light = SCNLight()
        glowLight.light?.type = .omni
        glowLight.light?.color = rageRed
        glowLight.light?.intensity = 0
        glowLight.position = SCNVector3(0, 0.4, 1.8)
        root.addChildNode(glowLight)
        let flashLight = SCNNode()
        flashLight.light = SCNLight()
        flashLight.light?.type = .omni
        flashLight.light?.color = UIColor.white
        flashLight.light?.intensity = 0
        flashLight.position = SCNVector3(0, 1.4, 2.4)
        root.addChildNode(flashLight)

        let cameraRig = SCNNode()
        let camera = SCNNode()
        camera.camera = SCNCamera()
        camera.camera?.fieldOfView = 36
        camera.position = cameraHome
        camera.look(at: lookAt)
        cameraRig.addChildNode(camera)
        root.addChildNode(cameraRig)

        let stage = BossStage(scene: scene, camera: camera, cameraRig: cameraRig, lift: lift, body: body, rig: rig,
                              glowLight: glowLight, flashLight: flashLight, warnRing: warnRing, shards: shards)
        stage.crystalMaterials = [crystal]
        rig.enumerateHierarchy { node, _ in
            if let name = node.name, node.geometry == nil { stage.limbs[name] = node }
            // violette Leucht-Materialien des Modells merken (Krone, Schultern, Auge, Riss am Boden)
            for m in node.geometry?.materials ?? [] where m.name == "glow" {
                var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
                (m.diffuse.contents as? UIColor)?.getRed(&r, green: &g, blue: &b, alpha: &a)
                if b > 0.8, g < 0.6 { stage.crystalMaterials.append(m) }
            }
        }
        stage.shards.runAction(.repeatForever(.rotateBy(x: 0, y: .pi * 2, z: 0, duration: 24)), forKey: "orbit")
        return stage
    }

    // MARK: Ereignisse

    func play(_ kind: BossStageEvent.Kind) {
        guard mood != .gone else { return }
        switch kind {
        case .fightStart:
            roar(duration: 1.1)
        case .hit:
            flinch()
        case .crit:
            stagger()
        case .slamWindup(let seconds):
            windUp(seconds: seconds)
        case .slamImpact(let hitPlayer):
            slam(hitPlayer: hitPlayer)
        case .dodge(let left):
            let step = SCNAction.moveBy(x: left ? -1.1 : 1.1, y: 0, z: 0, duration: 0.16)
            step.timingMode = .easeOut
            cameraRig.runAction(step, forKey: "dodge")
        case .rage(let roared):
            enterRage(healed: roared)
        case .finale:
            enterFinale()
        case .heal:
            healRings()
        case .defeated:
            shatter()
        case .escaped:
            escape()
        }
    }

    /// Auftritt: er steigt mit erhobenen Armen aus dem Riss.
    func rise() {
        lift.position.y = -2.7
        pose("armL", x: -2.5, z: -0.35, duration: 0)
        pose("armR", x: -2.5, z: 0.35, duration: 0)
        let up = SCNAction.moveBy(x: 0, y: 2.7, z: 0, duration: 1.2)
        up.timingMode = .easeOut
        lift.runAction(up, forKey: "lift")
        if let ring = limbs["rift"] {
            ring.scale = SCNVector3(0.2, 1, 0.2)
            let open = SCNAction.scale(to: 1, duration: 0.5)
            open.timingMode = .easeOut
            ring.runAction(.sequence([open, .run { node in BossStage.pulse(node) }]))
        }
        shockwave(color: BossStage.rift, delay: 0.1, scale: 3.2)
        for i in 0..<3 { burst(at: SCNVector3(0, 0.1, 0.5), count: 6, color: BossStage.rift, speed: 2.4, delay: Double(i) * 0.3) }
        shake(amplitude: 0.05, duration: 1.2)
        breathe()
        settle(after: 1.0)
    }

    // MARK: Bewegungen

    /// Brüllen: zurücklehnen, Arme ausbreiten, Maul auf.
    private func roar(duration: TimeInterval) {
        perform(duration: duration)
        pose("torso", x: -0.2, duration: 0.18)
        pose("head", x: -0.42, duration: 0.18)
        pose("armL", x: -0.55, z: -0.95, duration: 0.2)
        pose("armR", x: -0.55, z: 0.95, duration: 0.2)
        pose("foreL", x: -0.7, duration: 0.2)
        pose("foreR", x: -0.7, duration: 0.2)
        openJaw(for: duration - 0.2)
        shockwave(color: mood == .rage ? BossStage.rageRed : BossStage.rift, delay: 0.15, scale: 3.4)
        shake(amplitude: 0.07, duration: duration * 0.8)
        // Kamera kurz heran
        let push = SCNAction.sequence([.move(to: SCNVector3(0, 1.4, 5.7), duration: 0.2),
                                       .wait(duration: duration - 0.45),
                                       .move(to: BossStage.cameraHome, duration: 0.4)])
        push.timingMode = .easeInEaseOut
        camera.runAction(push, forKey: "push")
    }

    /// Kleiner Treffer: kurz zurückzucken, Funken spritzen.
    private func flinch() {
        let now = CACurrentMediaTime()
        guard now - lastHit > 0.12 else { return }
        lastHit = now
        let back = SCNAction.move(to: SCNVector3(Float.random(in: -0.04...0.04), 0, -0.07), duration: 0.05)
        let home = SCNAction.move(to: SCNVector3(0, 0, 0), duration: 0.14)
        home.timingMode = .easeOut
        body.runAction(.sequence([back, home]), forKey: "flinch")
        limbs["eye"]?.runAction(.sequence([BossStage.squash(from: 1, to: 0.45, duration: 0.05),
                                           BossStage.squash(from: 0.45, to: 1, duration: 0.15)]), forKey: "blink")
        burst(at: SCNVector3(Float.random(in: -0.4...0.4), Float.random(in: 0.6...1.3), 0.4), count: 3,
              color: BossStage.gold, speed: 1.8)
    }

    /// Kritischer Treffer: er taumelt nach hinten, Blitz, viele Funken.
    private func stagger() {
        flash(1800)
        burst(at: SCNVector3(0, 1.0, 0.45), count: 16, color: BossStage.gold, speed: 3.2)
        shockwave(color: BossStage.gold, delay: 0, scale: 2.2)
        shake(amplitude: 0.09, duration: 0.3)
        let back = SCNAction.move(to: SCNVector3(0, 0, -0.28), duration: 0.08)
        let home = SCNAction.move(to: SCNVector3(0, 0, 0), duration: 0.45)
        home.timingMode = .easeInEaseOut
        body.runAction(.sequence([back, .wait(duration: 0.2), home]), forKey: "flinch")
        // Glieder nur bewegen, wenn er nicht gerade ausholt
        guard !holding else { return }
        perform(duration: 0.7)
        pose("torso", x: -0.32, z: 0.08, duration: 0.1)
        pose("head", x: -0.5, z: -0.15, duration: 0.1)
        pose("armL", x: -0.9, z: -0.7, duration: 0.12)
        pose("armR", x: -0.4, z: 1.0, duration: 0.12)
        openJaw(for: 0.5)
    }

    /// Riss-Schlag, Teil 1: beide Fäuste über den Kopf, der Warnkreis wächst.
    private func windUp(seconds: TimeInterval) {
        holding = true
        perform(duration: seconds + 1.5)   // falls der Einschlag nie kommt
        let d = min(0.5, seconds * 0.5)
        pose("torso", x: -0.22, duration: d)
        pose("head", x: -0.3, duration: d)
        pose("armL", x: -2.75, z: -0.25, duration: d)
        pose("armR", x: -2.75, z: 0.25, duration: d)
        pose("foreL", x: -0.5, duration: d)
        pose("foreR", x: -0.5, duration: d)
        openJaw(for: seconds)
        // Fäuste zittern vor Kraft
        let tremble = SCNAction.repeatForever(.sequence([.moveBy(x: 0.012, y: 0, z: 0, duration: 0.04),
                                                         .moveBy(x: -0.012, y: 0, z: 0, duration: 0.04)]))
        rig.runAction(.sequence([.wait(duration: d), tremble]), forKey: "tremble")
        warnRing.removeAllActions()
        warnRing.scale = SCNVector3(0.6, 1, 0.6)
        warnRing.opacity = 1
        let grow = SCNAction.customAction(duration: seconds) { node, t in
            let k = Float(t / seconds)
            let s = 0.6 + 2.6 * k
            node.scale = SCNVector3(s, 1, s)
            node.opacity = CGFloat(0.55 + 0.45 * sin(Double(t) * 18))
        }
        warnRing.runAction(grow)
        glowLight.light?.color = BossStage.rageRed
        glowLight.runAction(.customAction(duration: seconds) { node, t in
            node.light?.intensity = 900 + 900 * CGFloat(t / seconds)
        }, forKey: "mood")
    }

    /// Riss-Schlag, Teil 2: Fäuste krachen auf den Boden, Druckwelle rollt nach vorn.
    private func slam(hitPlayer: Bool) {
        holding = false
        rig.removeAction(forKey: "tremble")
        rig.position = SCNVector3(0, 0, 0)
        perform(duration: 0.75)
        pose("torso", x: 0.55, duration: 0.1)
        pose("head", x: 0.1, duration: 0.1)
        pose("armL", x: -1.05, z: -0.1, duration: 0.1)
        pose("armR", x: -1.05, z: 0.1, duration: 0.1)
        pose("foreL", x: -0.15, duration: 0.1)
        pose("foreR", x: -0.15, duration: 0.1)
        closeJaw()
        let duck = SCNAction.sequence([.moveBy(x: 0, y: -0.22, z: 0, duration: 0.1), .wait(duration: 0.35),
                                       .moveBy(x: 0, y: 0.22, z: 0, duration: 0.3)])
        lift.runAction(duck, forKey: "duck")
        warnRing.removeAllActions()
        warnRing.runAction(.fadeOut(duration: 0.1))
        let color = hitPlayer ? BossStage.rageRed : UIColor.white
        shockwave(color: color, delay: 0.1, scale: 5.5, origin: SCNVector3(0, 0.04, 1.0))
        shockwave(color: color, delay: 0.22, scale: 4.0, origin: SCNVector3(0, 0.04, 1.0))
        for x: Float in [-0.7, 0.7] { burst(at: SCNVector3(x, 0.1, 1.0), count: 8, color: BossStage.rift, speed: 3.0, delay: 0.1) }
        shake(amplitude: hitPlayer ? 0.22 : 0.1, duration: 0.5, delay: 0.1)
        if hitPlayer { flash(2200, color: BossStage.rageRed, delay: 0.1) }
        moodLight()
        // nach dem Ausweich-Schritt zurück in die Mitte
        let back = SCNAction.move(to: SCNVector3(0, 0, 0), duration: 0.4)
        back.timingMode = .easeInEaseOut
        cameraRig.runAction(.sequence([.wait(duration: 0.45), back]), forKey: "dodge")
    }

    private func enterRage(healed: Bool) {
        mood = .rage
        holding = false
        lift.removeAction(forKey: "duck")
        lift.runAction(.move(to: SCNVector3(0, 0, 0), duration: 0.3), forKey: "lift")
        tint(BossStage.rageRed)
        moodLight()
        shards.runAction(.repeatForever(.rotateBy(x: 0, y: .pi * 2, z: 0, duration: 9)), forKey: "orbit")
        roar(duration: 1.4)
        let grow = SCNAction.scale(to: 1.08, duration: 0.5)
        grow.timingMode = .easeOut
        body.runAction(grow, forKey: "grow")
        if healed { healRings() }
    }

    /// Finale: fast am Ende – er sackt zusammen, zittert und glüht golden.
    private func enterFinale() {
        mood = .finale
        holding = false
        rig.removeAction(forKey: "tremble")
        warnRing.removeAllActions()
        warnRing.opacity = 0
        tint(UIColor(red: 1.0, green: 0.86, blue: 0.45, alpha: 1))
        moodLight()
        flash(1500, color: BossStage.gold)
        burst(at: SCNVector3(0, 1.0, 0.45), count: 12, color: BossStage.gold, speed: 2.6)
        let sag = SCNAction.move(to: SCNVector3(0, -0.14, 0), duration: 0.5)
        sag.timingMode = .easeIn
        lift.removeAction(forKey: "duck")
        lift.runAction(sag, forKey: "lift")
        closeJaw()
        settle(after: 0)
    }

    /// Sieg: er bebt, die Risse brechen auf, dann fliegen alle Glieder auseinander.
    private func shatter() {
        mood = .gone
        holding = false
        moveToken += 1
        stopIdle()
        rig.removeAction(forKey: "tremble")
        warnRing.removeAllActions()
        warnRing.opacity = 0
        tint(.white)
        let quake = SCNAction.repeat(.sequence([.move(to: SCNVector3(0.06, 0, 0), duration: 0.035),
                                                .move(to: SCNVector3(-0.06, 0, 0), duration: 0.035)]), count: 13)
        body.runAction(quake, forKey: "flinch")
        pose("head", x: -0.5, duration: 0.25)
        pose("armL", x: -0.4, z: -1.2, duration: 0.25)
        pose("armR", x: -0.4, z: 1.2, duration: 0.25)
        pose("torso", x: -0.25, duration: 0.25)
        openJaw(for: 5)
        for i in 0..<3 {
            flash(1400, color: BossStage.gold, delay: Double(i) * 0.3)
            burst(at: SCNVector3(Float.random(in: -0.3...0.3), 1.0, 0.45), count: 8, color: BossStage.gold, speed: 3, delay: Double(i) * 0.3)
        }
        shake(amplitude: 0.06, duration: 0.9)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.95) { [self] in explode() }
    }

    private func explode() {
        flash(3200)
        shockwave(color: .white, delay: 0, scale: 6)
        shockwave(color: BossStage.gold, delay: 0.12, scale: 4.5)
        burst(at: SCNVector3(0, 1.1, 0.2), count: 40, color: BossStage.gold, speed: 4.5)
        burst(at: SCNVector3(0, 1.1, 0.2), count: 20, color: BossStage.rift, speed: 3.5)
        shake(amplitude: 0.25, duration: 0.6)
        // Glieder lösen sich: Kinder zuerst, damit jedes für sich fliegt
        for name in ["pupil", "eye", "jaw", "cracks", "head", "foreL", "foreR", "armL", "armR", "torso", "legL", "legR"] {
            guard let limb = limbs[name] else { continue }
            let world = limb.presentation.worldTransform
            limb.removeAllActions()
            limb.removeFromParentNode()
            limb.transform = world
            root.addChildNode(limb)
            let start = limb.position
            var v = SCNVector3(start.x * 2.6 + Float.random(in: -0.8...0.8), 2.2 + Float.random(in: 0...2.2), 0.6 + Float.random(in: -0.6...1.6))
            if name.hasPrefix("leg") { v.y = 1.2 }
            let fly = SCNAction.customAction(duration: 1.3) { node, t in
                let s = Float(t)
                node.position = SCNVector3(start.x + v.x * s, max(0.05, start.y + v.y * s - 4.2 * s * s), start.z + v.z * s)
            }
            let spin = SCNAction.rotateBy(x: CGFloat.random(in: -6...6), y: CGFloat.random(in: -4...4), z: CGFloat.random(in: -6...6), duration: 1.3)
            limb.runAction(.sequence([.group([fly, spin, .sequence([.wait(duration: 0.9), .fadeOut(duration: 0.4)])]),
                                      .removeFromParentNode()]))
        }
        // der Riss fällt in sich zusammen, die Splitter regnen herab, warmes Licht bleibt
        limbs["rift"]?.removeAllActions()
        limbs["rift"]?.runAction(.sequence([.wait(duration: 0.3), .scale(to: 0.01, duration: 0.5), .removeFromParentNode()]))
        shards.removeAction(forKey: "orbit")
        for shard in shards.childNodes {
            shard.removeAllActions()
            let fall = SCNAction.move(to: SCNVector3(shard.position.x, 0.06, shard.position.z), duration: Double.random(in: 0.5...1.1))
            fall.timingMode = .easeIn
            shard.runAction(.sequence([.wait(duration: Double.random(in: 0...0.3)), fall]))
        }
        tint(BossStage.gold)
        glowLight.removeAction(forKey: "mood")
        glowLight.light?.color = BossStage.gold
        glowLight.runAction(.customAction(duration: 0.8) { node, t in node.light?.intensity = 1300 * t / 0.8 }, forKey: "mood")
    }

    /// Zeit abgelaufen: er lacht und versinkt wieder im Riss.
    private func escape() {
        mood = .gone
        holding = false
        moveToken += 1
        stopIdle()
        rig.removeAction(forKey: "tremble")
        warnRing.removeAllActions()
        warnRing.opacity = 0
        pose("head", x: -0.35, duration: 0.2)
        pose("torso", x: -0.1, duration: 0.2)
        pose("armL", x: 0, z: -0.3, duration: 0.2)
        pose("armR", x: 0, z: 0.3, duration: 0.2)
        openJaw(for: 5)
        // Lachen: die Schultern hüpfen
        let chuckle = SCNAction.repeat(.sequence([.moveBy(x: 0, y: 0.07, z: 0, duration: 0.09),
                                                  .moveBy(x: 0, y: -0.07, z: 0, duration: 0.09)]), count: 6)
        let sink = SCNAction.moveBy(x: 0, y: -3.0, z: 0, duration: 1.2)
        sink.timingMode = .easeIn
        lift.runAction(.sequence([chuckle, sink]), forKey: "lift")
        limbs["rift"]?.removeAllActions()
        limbs["rift"]?.runAction(.sequence([.wait(duration: 1.9), .scale(to: 0.01, duration: 0.5)]))
        shockwave(color: BossStage.rift, delay: 2.2, scale: 3)
        glowLight.removeAction(forKey: "mood")
        glowLight.runAction(.customAction(duration: 1) { node, t in node.light?.intensity = 600 * (1 - t) }, forKey: "mood")
        shards.runAction(.fadeOpacity(to: 0.25, duration: 2))
    }

    // MARK: Bausteine

    /// Grundhaltung eines Glieds je nach Stimmung (Raserei: breitbeinig drohend, Finale: zusammengesackt).
    private func home(_ limb: String) -> SCNVector3 {
        switch (mood, limb) {
        case (.rage, "torso"): return SCNVector3(0.1, 0, 0)
        case (.rage, "head"): return SCNVector3(0.1, 0, 0)
        case (.rage, "armL"): return SCNVector3(-0.15, 0, -0.3)
        case (.rage, "armR"): return SCNVector3(-0.15, 0, 0.3)
        case (.rage, "foreL"), (.rage, "foreR"): return SCNVector3(-0.5, 0, 0)
        case (.finale, "torso"): return SCNVector3(0.36, 0, 0.05)
        case (.finale, "head"): return SCNVector3(0.3, 0, -0.12)
        case (.finale, "armL"): return SCNVector3(-0.3, 0, -0.08)
        case (.finale, "armR"): return SCNVector3(-0.3, 0, 0.08)
        default: return SCNVector3(0, 0, 0)
        }
    }

    private static let jointed = ["torso", "head", "armL", "armR", "foreL", "foreR"]

    private func pose(_ limb: String, x: CGFloat = 0, y: CGFloat = 0, z: CGFloat = 0, duration: TimeInterval) {
        let turn = SCNAction.rotateTo(x: x, y: y, z: z, duration: duration, usesShortestUnitArc: true)
        turn.timingMode = .easeOut
        limbs[limb]?.runAction(turn, forKey: "pose")
    }

    /// Wiegen um die Grundhaltung – läuft, bis eine Bewegung es anhält.
    private func sway(_ limb: String, x: Float = 0, y: Float = 0, z: Float = 0, period: TimeInterval) {
        let h = home(limb)
        let a = SCNAction.rotateTo(x: CGFloat(h.x + x), y: CGFloat(h.y + y), z: CGFloat(h.z + z), duration: period / 2, usesShortestUnitArc: true)
        let b = SCNAction.rotateTo(x: CGFloat(h.x - x), y: CGFloat(h.y - y), z: CGFloat(h.z - z), duration: period / 2, usesShortestUnitArc: true)
        a.timingMode = .easeInEaseOut
        b.timingMode = .easeInEaseOut
        limbs[limb]?.runAction(.repeatForever(.sequence([a, b])), forKey: "pose")
    }

    private func startIdle() {
        switch mood {
        case .gone:
            return
        case .finale:
            // am Ende: schnelles Zittern, Kopf pendelt
            sway("torso", x: 0.012, z: 0.03, period: 0.22)
            sway("head", x: 0.06, y: 0.12, period: 1.4)
            sway("armL", x: 0.05, period: 0.6)
            sway("armR", x: -0.05, period: 0.6)
            sway("foreL", x: 0.05, period: 0.7)
            sway("foreR", x: 0.05, period: 0.7)
        case .calm, .rage:
            let p = mood == .rage ? 0.55 : 1.0
            sway("torso", x: 0.03, z: 0.025, period: 3.0 * p)
            sway("head", x: 0.04, y: 0.25, period: 4.4 * p)
            sway("armL", x: 0.12, z: 0.03, period: 3.0 * p)
            sway("armR", x: -0.12, z: 0.03, period: 3.0 * p)
            sway("foreL", x: 0.1, period: 3.0 * p)
            sway("foreR", x: -0.1, period: 3.0 * p)
        }
    }

    private func stopIdle() {
        for limb in BossStage.jointed { limbs[limb]?.removeAction(forKey: "pose") }
    }

    /// Eine Bewegung beginnt: Wiegen anhalten, nach `duration` zurück in die Grundhaltung.
    private func perform(duration: TimeInterval) {
        stopIdle()
        settle(after: duration)
    }

    private func settle(after delay: TimeInterval) {
        moveToken += 1
        let token = moveToken
        DispatchQueue.main.asyncAfter(deadline: .now() + delay) { [self] in
            guard token == moveToken, mood != .gone else { return }
            holding = false
            rig.removeAction(forKey: "tremble")
            rig.position = SCNVector3(0, 0, 0)
            for limb in BossStage.jointed {
                let h = home(limb)
                pose(limb, x: CGFloat(h.x), y: CGFloat(h.y), z: CGFloat(h.z), duration: 0.35)
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.36) { [self] in
                guard token == moveToken else { return }
                startIdle()
            }
        }
    }

    /// Atmen, Blinzeln, wandernde Pupille – läuft die ganze Zeit.
    private func breathe() {
        let breath = SCNAction.sequence([.scale(to: 1.025, duration: 1.3), .scale(to: 1.0, duration: 1.3)])
        breath.timingMode = .easeInEaseOut
        rig.runAction(.repeatForever(breath), forKey: "breath")
        limbs["eye"]?.runAction(.repeatForever(.sequence([.wait(duration: 2.6, withRange: 2),
                                                          BossStage.squash(from: 1, to: 0.08, duration: 0.07),
                                                          BossStage.squash(from: 0.08, to: 1, duration: 0.1)])))
        let look = SCNAction.sequence([.moveBy(x: 0.035, y: 0, z: 0, duration: 0.25), .wait(duration: 1.4, withRange: 1),
                                       .moveBy(x: -0.07, y: 0, z: 0, duration: 0.3), .wait(duration: 1.2, withRange: 1),
                                       .moveBy(x: 0.035, y: 0, z: 0, duration: 0.25), .wait(duration: 1.8, withRange: 1.5)])
        limbs["pupil"]?.runAction(.repeatForever(look))
    }

    private static func pulse(_ ring: SCNNode) {
        let beat = SCNAction.sequence([.scale(to: 1.08, duration: 0.9), .scale(to: 1.0, duration: 0.9)])
        beat.timingMode = .easeInEaseOut
        ring.runAction(.repeatForever(beat))
        ring.runAction(.repeatForever(.rotateBy(x: 0, y: .pi * 2, z: 0, duration: 12)))
    }

    /// Nur in der Höhe stauchen/strecken (Blinzeln, Maul) – von einem bekannten Wert zu einem anderen.
    private static func squash(from: Float, to: Float, wide: Float = 1, duration: TimeInterval) -> SCNAction {
        .customAction(duration: duration) { node, t in
            let k = duration > 0 ? Float(t / duration) : 1
            node.scale = SCNVector3(1 + (wide - 1) * (to > from ? k : 1 - k), from + (to - from) * k, 1)
        }
    }

    private func openJaw(for seconds: TimeInterval) {
        limbs["jaw"]?.runAction(.sequence([BossStage.squash(from: 1, to: 5, wide: 1.25, duration: 0.12),
                                           .wait(duration: max(0, seconds - 0.25)),
                                           BossStage.squash(from: 5, to: 1, wide: 1.25, duration: 0.13)]), forKey: "jaw")
    }

    private func closeJaw() {
        limbs["jaw"]?.runAction(BossStage.squash(from: 5, to: 1, wide: 1.25, duration: 0.08), forKey: "jaw")
    }

    /// Kristalle, Auge und Arena wechseln die Farbe.
    private func tint(_ color: UIColor) {
        SCNTransaction.begin()
        SCNTransaction.animationDuration = 0.5
        for m in crystalMaterials {
            m.diffuse.contents = color
            m.emission.contents = color
        }
        SCNTransaction.commit()
    }

    /// Stimmungslicht passend zur Phase: aus, rot pulsierend (Raserei) oder golden flackernd (Finale).
    private func moodLight() {
        glowLight.removeAction(forKey: "mood")
        switch mood {
        case .calm, .gone:
            glowLight.light?.intensity = 0
        case .rage:
            glowLight.light?.color = BossStage.rageRed
            glowLight.runAction(.repeatForever(.customAction(duration: 1.6) { node, t in
                node.light?.intensity = 1000 + 400 * CGFloat(sin(Double(t) / 1.6 * 2 * .pi))
            }), forKey: "mood")
        case .finale:
            glowLight.light?.color = BossStage.gold
            glowLight.runAction(.repeatForever(.customAction(duration: 0.5) { node, t in
                node.light?.intensity = 1500 + 700 * CGFloat(sin(Double(t) / 0.5 * 2 * .pi))
            }), forKey: "mood")
        }
    }

    private func flash(_ intensity: CGFloat, color: UIColor = .white, delay: TimeInterval = 0) {
        flashLight.runAction(.sequence([.wait(duration: delay),
                                        .run { node in node.light?.color = color },
                                        .customAction(duration: 0.3) { node, t in node.light?.intensity = intensity * (1 - t / 0.3) }]))
    }

    /// Kamera wackelt und beruhigt sich wieder.
    private func shake(amplitude: Float, duration: TimeInterval, delay: TimeInterval = 0) {
        let home = BossStage.cameraHome
        let wobble = SCNAction.customAction(duration: duration) { node, t in
            let k = amplitude * (1 - Float(t / duration))
            node.position = SCNVector3(home.x + Float.random(in: -k...k), home.y + Float.random(in: -k...k), node.position.z)
        }
        camera.runAction(.sequence([.wait(duration: delay), wobble,
                                    .run { node in node.position = SCNVector3(home.x, home.y, node.position.z) }]), forKey: "shake")
    }

    /// Leuchtender Ring, der sich am Boden ausbreitet.
    private func shockwave(color: UIColor, delay: TimeInterval, scale: CGFloat, origin: SCNVector3 = SCNVector3(0, 0.04, 0)) {
        let ring = SCNNode(geometry: SCNTorus(ringRadius: 0.5, pipeRadius: 0.03))
        ring.geometry?.firstMaterial = BossStage.glow(color)
        ring.position = origin
        ring.opacity = 0
        root.addChildNode(ring)
        ring.runAction(.sequence([.wait(duration: delay), .fadeIn(duration: 0),
                                  .group([.scale(to: scale, duration: 0.55), .fadeOut(duration: 0.55)]),
                                  .removeFromParentNode()]))
    }

    /// Funken: kleine leuchtende Splitter fliegen im Bogen davon.
    private func burst(at origin: SCNVector3, count: Int, color: UIColor, speed: Float, delay: TimeInterval = 0) {
        let material = BossStage.glow(color)
        for _ in 0..<count {
            let spark = SCNNode(geometry: SCNPyramid(width: 0.045, height: 0.09, length: 0.045))
            spark.geometry?.firstMaterial = material
            spark.position = origin
            spark.opacity = 0
            let v = SCNVector3(Float.random(in: -1...1) * speed * 0.6, Float.random(in: 0.3...1) * speed, Float.random(in: 0...1) * speed * 0.6)
            let life = Double.random(in: 0.45...0.8)
            let fly = SCNAction.customAction(duration: life) { node, t in
                let s = Float(t)
                node.position = SCNVector3(origin.x + v.x * s, max(0.03, origin.y + v.y * s - 4.5 * s * s), origin.z + v.z * s)
            }
            let spin = SCNAction.rotateBy(x: CGFloat.random(in: -8...8), y: 0, z: CGFloat.random(in: -8...8), duration: life)
            root.addChildNode(spark)
            spark.runAction(.sequence([.wait(duration: delay), .fadeIn(duration: 0),
                                       .group([fly, spin, .sequence([.wait(duration: life * 0.6), .fadeOut(duration: life * 0.4)])]),
                                       .removeFromParentNode()]))
        }
    }

    /// Heilung: grüne Ringe steigen an ihm hoch.
    private func healRings() {
        for i in 0..<3 {
            let ring = SCNNode(geometry: SCNTorus(ringRadius: 0.95, pipeRadius: 0.025))
            ring.geometry?.firstMaterial = BossStage.glow(BossStage.healGreen)
            ring.position = SCNVector3(0, 0.15, 0)
            ring.opacity = 0
            root.addChildNode(ring)
            let up = SCNAction.moveBy(x: 0, y: 1.9, z: 0, duration: 0.8)
            up.timingMode = .easeOut
            ring.runAction(.sequence([.wait(duration: Double(i) * 0.15), .fadeIn(duration: 0.05),
                                      .group([up, .sequence([.wait(duration: 0.45), .fadeOut(duration: 0.35)])]),
                                      .removeFromParentNode()]))
        }
        flash(900, color: BossStage.healGreen)
    }

    private static func material(_ color: UIColor) -> SCNMaterial {
        let m = SCNMaterial()
        m.lightingModel = .lambert
        m.diffuse.contents = color
        return m
    }

    /// Selbstleuchtend (ohne Shader – nur Emission)
    private static func glow(_ color: UIColor) -> SCNMaterial {
        let m = SCNMaterial()
        m.lightingModel = .constant
        m.diffuse.contents = color
        m.emission.contents = color
        return m
    }
}

#Preview {
    Boss3DView(events: [])
        .frame(height: 420)
        .background(Color.black)
}
