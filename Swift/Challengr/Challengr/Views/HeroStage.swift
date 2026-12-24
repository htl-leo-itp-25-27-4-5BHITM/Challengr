import SwiftUI

/// Eine Figur auf der Bühne von Login und Onboarding.
struct HeroFigure: Identifiable {
    let character: GameCharacter
    var facing: Character3DView.Facing = .front
    /// Mitte der Figur, 0 = links, 1 = rechts
    let x: CGFloat
    /// Größe gemessen an der Bühne
    var scale: CGFloat = 1
    /// Wie weit die Figur hinten steht (Anteil der Bühnenhöhe nach oben)
    var lift: CGFloat = 0
    /// Nur die vorderen Figuren sind 3D, hinten reicht das Bild aus demselben Modell
    var is3D = false
    /// Symbol über dem Kopf, z. B. die Nadel auf der Karte
    var marker: String? = nil

    var id: String { character.rawValue }
}

/// Figuren als Held des Bildschirms. Reihenfolge = von hinten nach vorne.
struct HeroStage<Ground: View>: View {
    let figures: [HeroFigure]
    /// Nur die sichtbare Seite zeichnet 3D, sonst laufen beim Blättern bis zu vier 3D-Fenster gleichzeitig
    var isActive = true
    /// Figuren kommen beim Öffnen von der Seite herein
    var entrance = false
    /// Symbol zwischen zwei Figuren, auf Höhe der Köpfe (weiter unten verdeckt es Fäuste und Waffen)
    var badge: String? = nil
    @ViewBuilder let ground: Ground

    @State private var entered = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { geo in
            let base = min(geo.size.height, geo.size.width * 1.1)
            ZStack(alignment: .bottom) {
                ground
                    .frame(width: geo.size.width, height: base * 0.34)
                ForEach(figures) { figure in
                    let size = base * figure.scale
                    HeroFigureView(figure: figure, size: size, isActive: isActive)
                        .offset(x: (figure.x - 0.5) * geo.size.width + entranceOffset(figure, width: geo.size.width),
                                y: -base * (0.08 + figure.lift))
                }
                if let badge {
                    Image(systemName: badge)
                        .font(.game(.screenTitle, .black))
                        .foregroundColor(.challengrDark)
                        .frame(width: 52, height: 52)
                        .background(Circle().fill(Color.challengrYellow))
                        .shadow(color: .black.opacity(0.5), radius: 8, y: 4)
                        .offset(y: -base * 0.66)
                }
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .bottom)
        }
        .onAppear {
            guard entrance, !reduceMotion else { entered = true; return }
            withAnimation(.spring(response: 0.6, dampingFraction: 0.75).delay(0.1)) { entered = true }
        }
        .accessibilityHidden(true)
    }

    private func entranceOffset(_ figure: HeroFigure, width: CGFloat) -> CGFloat {
        guard entrance, !entered, figure.x != 0.5 else { return 0 }
        return figure.x < 0.5 ? -width * 0.6 : width * 0.6
    }
}

private struct HeroFigureView: View {
    let figure: HeroFigure
    let size: CGFloat
    let isActive: Bool

    var body: some View {
        CharacterPicture(character: figure.character, facing: figure.facing, is3D: figure.is3D && isActive)
            .frame(width: size, height: size)
            .background(alignment: .bottom) {
                Ellipse()
                    .fill(Color.black.opacity(0.45))
                    .frame(width: size * 0.5, height: size * 0.11)
                    .blur(radius: 5)
                    .offset(y: -size * 0.04)
            }
            .overlay(alignment: .top) {
                if let marker = figure.marker {
                    Image(systemName: marker)
                        .font(.game(.headline, .black))
                        .foregroundColor(.challengrDark)
                        .frame(width: 32, height: 32)
                        .background(Circle().fill(Color.challengrYellow))
                        .shadow(color: .black.opacity(0.4), radius: 4, y: 2)
                        .offset(y: -20)
                }
            }
    }
}

/// 3D-Modell oder das daraus gerenderte Bild, beides im selben Ausschnitt.
private struct CharacterPicture: View {
    let character: GameCharacter
    var facing: Character3DView.Facing = .front
    let is3D: Bool

    var body: some View {
        if is3D {
            Character3DView(character: character, facing: facing)
        } else {
            Image(character.imageName)
                .resizable()
                .scaledToFit()
                .scaleEffect(x: facing == .right ? -1 : 1, y: 1)
        }
    }
}

/// Licht am Boden unter den Figuren.
struct HeroGlow: View {
    var body: some View {
        Ellipse()
            // Elliptisch: ein runder Verlauf hätte oben und unten eine harte Kante
            .fill(EllipticalGradient(colors: [.challengrYellow.opacity(0.5), .challengrYellow.opacity(0)],
                                     center: .center, startRadiusFraction: 0, endRadiusFraction: 0.5))
    }
}

/// Umkreis auf der Karte: Ringe, die von der eigenen Figur nach außen laufen.
struct HeroRadar: View {
    var isActive = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        TimelineView(.animation(minimumInterval: 1 / 30, paused: reduceMotion || !isActive)) { timeline in
            let phase = reduceMotion ? 0.5 : timeline.date.timeIntervalSinceReferenceDate
                .truncatingRemainder(dividingBy: 3) / 3
            ZStack {
                Ellipse().fill(Color.challengrYellow.opacity(0.10))
                Ellipse().stroke(Color.challengrYellow.opacity(0.55), lineWidth: 2)
                ForEach(0..<2, id: \.self) { i in
                    let p = (phase + Double(i) / 2).truncatingRemainder(dividingBy: 1)
                    Ellipse()
                        .stroke(Color.challengrYellow.opacity(0.6 * (1 - p)), lineWidth: 2)
                        .scaleEffect(p)
                }
            }
        }
        .padding(.horizontal, 16)
    }
}

/// Stufen der Trophy Road, auf jeder steht die Figur, die man dort bekommt.
struct TrophyStepsStage: View {
    var isActive = true

    private let characters: [GameCharacter] = [.junge, .kaeptnRex, .hayato]
    /// Anteil der höchsten Stufe
    private let heights: [CGFloat] = [0.45, 0.72, 1]

    var body: some View {
        GeometryReader { geo in
            let column = (geo.size.width - 40) / 3
            // Höchste Stufe plus Figur müssen in die Bühne passen
            let size = min(column * 1.45, geo.size.height * 0.64)
            let top = min(geo.size.height * 0.5, geo.size.height - size * 0.92)
            HStack(alignment: .bottom, spacing: 0) {
                ForEach(characters.indices, id: \.self) { i in
                    VStack(spacing: 0) {
                        CharacterPicture(character: characters[i], is3D: isActive && i == characters.count - 1)
                            .frame(width: size, height: size)
                            .background {
                                // Dunkle Figuren heben sich sonst nicht vom Hintergrund ab
                                if i == characters.count - 1 { HeroGlow() }
                            }
                            // Die Füße stehen im Bild etwas über dem unteren Rand
                            .padding(.bottom, -size * 0.08)
                            .zIndex(1)
                        step(trophies: characters[i].requirement.required, isTop: i == characters.count - 1)
                            .frame(height: top * heights[i])
                    }
                    .frame(width: column)
                }
            }
            .frame(width: geo.size.width, height: geo.size.height, alignment: .bottom)
        }
        .accessibilityHidden(true)
    }

    private func step(trophies: Int, isTop: Bool) -> some View {
        UnevenRoundedRectangle(topLeadingRadius: GameRadius.small, topTrailingRadius: GameRadius.small)
            .fill(LinearGradient(colors: isTop ? [.challengrYellow, .challengrYellow.opacity(0.55)]
                                               : [.white.opacity(0.28), .white.opacity(0.10)],
                                 startPoint: .top, endPoint: .bottom))
            .overlay(alignment: .top) {
                HStack(spacing: 4) {
                    Image(systemName: "trophy.fill")
                    Text(verbatim: "\(trophies)")
                }
                .font(.game(.body, .black))
                .foregroundColor(isTop ? .challengrDark : .white)
                .padding(.top, 14)
            }
            .padding(.horizontal, 3)
    }
}

/// Roter Marken-Verlauf für Login und Onboarding.
struct EntryBackground: View {
    var body: some View {
        LinearGradient(
            colors: [
                Color(red: 0.08, green: 0.00, blue: 0.04),
                Color(red: 0.18, green: 0.02, blue: 0.08),
                Color(red: 0.73, green: 0.12, blue: 0.20).opacity(0.85)
            ],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
        .ignoresSafeArea()
    }
}
