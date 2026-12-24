import SwiftUI

/// Kompassrose, die sich mitdreht: Der gelbe Zeiger oben ist die Richtung, in die man schaut.
struct CompassRose: View {
    let heading: Double
    /// Durchmesser
    let side: CGFloat

    private static var points: [(degrees: Double, name: String)] {
        [(0, "N"), (90, String(localized: "O", comment: "Kompass: Osten")), (180, "S"), (270, "W")]
    }

    var body: some View {
        ZStack {
            ForEach(0..<36, id: \.self) { i in
                Capsule()
                    .fill(Color.white.opacity(i % 9 == 0 ? 0.9 : 0.35))
                    .frame(width: 2, height: i % 9 == 0 ? 14 : 7)
                    .offset(y: -side * 0.44)
                    .rotationEffect(.degrees(Double(i) * 10 - heading))
            }
            ForEach(Self.points, id: \.degrees) { point in
                VStack(spacing: 0) {
                    Text(verbatim: point.name)
                        .font(.game(.title, .black))
                        .foregroundColor(point.degrees == 0 ? .challengrRed : .white)
                    Text(verbatim: "\(Int(point.degrees))°")
                        .font(.game(.caption, .bold))
                        .foregroundColor(GameStyle.secondaryText)
                }
                // Buchstaben bleiben aufrecht
                .rotationEffect(.degrees(heading - point.degrees))
                .offset(y: -side * 0.33)
                .rotationEffect(.degrees(point.degrees - heading))
            }
            Text(verbatim: "\(Int(heading))°")
                .font(.system(size: side * 0.2, weight: .black, design: .rounded))
                .monospacedDigit()
                .foregroundColor(.challengrYellow)
        }
        .frame(width: side, height: side)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: "\(Int(heading))°"))
    }
}

/// Auflösung: deine Richtung (gelb) und die richtige (grün), darunter der Abstand.
struct CompassReveal: View {
    let yours: Double
    let target: Double
    var side: CGFloat = 190

    var body: some View {
        let off = angleBetween(yours, target)
        VStack(spacing: 14) {
            ZStack {
                Circle().fill(Color.black.opacity(0.35))
                Circle().stroke(Color.white.opacity(0.25), lineWidth: 2)
                Text(verbatim: "N").gameFont(.body, .black).foregroundColor(.challengrRed).offset(y: -side / 2 - 15)
                needle(color: .challengrGreen).rotationEffect(.degrees(target))
                needle(color: .challengrYellow).rotationEffect(.degrees(yours))
                Circle().fill(Color.white).frame(width: 10, height: 10)
            }
            .frame(width: side, height: side)
            .padding(20)
            HStack(spacing: 18) {
                Label("Richtig", systemImage: "circle.fill").foregroundColor(.challengrGreen)
                Label("Du", systemImage: "circle.fill").foregroundColor(.challengrYellow)
            }
            .gameFont(.small, .bold)
            Text("\(Int(off.rounded()))° daneben")
                .gameFont(.hero, .black)
                .foregroundColor(off < 20 ? .challengrGreen : .white)
        }
    }

    private func needle(color: Color) -> some View {
        Capsule().fill(color).frame(width: 6, height: side * 0.47).offset(y: -side * 0.235)
    }
}
