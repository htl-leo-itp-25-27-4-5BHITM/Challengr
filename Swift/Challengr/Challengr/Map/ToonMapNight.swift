import MapLibre
import SwiftUI

/// Nachtfarben der Cartoon-Karte: eigene Farbpalette statt einer dunklen Folie über allem.
/// Straßen bleiben heller als der Boden, Häuser dunkler als die Figuren – so findet man Spieler auch nachts.
/// Rein dekorativ wie `SkyCycle`.
enum ToonMapNight {
    /// Tagfarbe aus ToonMapStyle.json → Nachtfarbe. Neue Farbe im Stil: hier eintragen (ToonMapTests prüft das).
    static let palette: [String: String] = [
        "#f7e7c6": "#232a4d", "#f3dcb4": "#28305a",                         // Boden, Wohngebiet
        "#5fbf4a": "#1d4a4a", "#9be06a": "#27595a", "#7fd85a": "#235550",   // Wald, Wiese, Park
        "#ffd76a": "#4d4568", "#ffb36b": "#54406a", "#5cc96a": "#256158",   // Schule, Spielplatz, Sportplatz
        "#4fc3ff": "#2a6cc4", "#1b7fd1": "#5aa2ee",                         // Wasser, Ufer
        "#8a6b5a": "#5a5478", "#e9b97a": "#6a6590",                         // Schienen, Wege
        "#2a1418": "#12152e", "#ffffff": "#6f7db3", "#ffd23f": "#c99a3c",   // Straßenrand, Straße, Hauptstraße
        "#ff8a7a": "#5d4373", "#ffc46b": "#63537a", "#c9a2ff": "#51478c", "#8fd3ff": "#384372",   // Häuser
    ]
    /// Eigene Nachtfarbe für einzelne Ebenen: Ein schmaler Bach geht in der Farbe der Seen unter.
    static let layerPalette: [String: String] = ["river": "#5aa2ee"]
    /// Schrift dreht sich um: hell auf dunklem Rand.
    static let textPalette: [String: String] = ["#2a1418": "#ffffff", "#ffffff": "#12152e"]

    /// In 5-%-Stufen, damit die Karte in der Dämmerung nicht ständig neu gefärbt wird.
    static func step(_ night: Double) -> Double { (min(1, max(0, night)) * 20).rounded() / 20 }

    /// Schein um Figuren und Hotspots: kommt mit der Dämmerung und ist voll da, wenn die Karte dunkel ist.
    static func glow(_ night: Double) -> Double { step((night - 0.2) / 0.6) }

    /// Reichweiten-Kreis: Das dunkle Rot vom Tag geht auf dunklem Boden unter, nachts heller und kräftiger.
    static func rangeColor(_ night: Double) -> UIColor {
        let c = rgb(blend("#ba1f33", "#ff6b74", night)).map { CGFloat($0) / 255 }
        return UIColor(red: c[0], green: c[1], blue: c[2], alpha: 1)
    }

    /// Ersetzt alle Farben in einem Stil-Ausdruck (auch verschachtelt in „match“).
    static func recolor(_ value: Any, night: Double, text: Bool) -> Any {
        if let list = value as? [Any] { return list.map { recolor($0, night: night, text: text) } }
        guard let day = value as? String, let dark = (text ? textPalette : palette)[day] else { return value }
        // Schrift springt um, dazwischen wäre sie grau auf grau
        return blend(day, dark, text ? (night >= 0.5 ? 1 : 0) : night)
    }

    static func blend(_ a: String, _ b: String, _ t: Double) -> String {
        let (x, y) = (rgb(a), rgb(b))
        let mixed = zip(x, y).map { Int((Double($0) + (Double($1) - Double($0)) * t).rounded()) }
        return String(format: "#%02x%02x%02x", mixed[0], mixed[1], mixed[2])
    }

    static func rgb(_ hex: String) -> [Int] {
        let v = Int(hex.dropFirst(), radix: 16) ?? 0
        return [v >> 16 & 255, v >> 8 & 255, v & 255]
    }

    /// Alle Farb-Eigenschaften des mitgelieferten Stils: Ebene → (Name wie „fill-color“, Tagwert).
    static let dayColors: [(layer: String, property: String, value: Any)] = {
        guard let url = Bundle.main.url(forResource: "ToonMapStyle", withExtension: "json"),
              let data = try? Data(contentsOf: url),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let layers = json["layers"] as? [[String: Any]] else { return [] }
        return layers.flatMap { layer -> [(layer: String, property: String, value: Any)] in
            guard let id = layer["id"] as? String, let paint = layer["paint"] as? [String: Any] else { return [] }
            return paint.filter { $0.key.hasSuffix("-color") }.map { (layer: id, property: $0.key, value: $0.value) }
        }
    }()

    /// „fill-extrusion-color“ → „fillExtrusionColor“ (Name der Eigenschaft in MapLibre)
    static func key(_ property: String) -> String {
        let parts = property.split(separator: "-")
        return parts.dropFirst().reduce(String(parts[0])) { $0 + $1.capitalized }
    }

    @MainActor
    static func apply(_ night: Double, to style: MLNStyle) {
        for color in dayColors {
            guard let layer = style.layer(withIdentifier: color.layer) else { continue }
            let value: Any = if let day = color.value as? String, let dark = layerPalette[color.layer] {
                blend(day, dark, night)
            } else {
                recolor(color.value, night: night, text: color.property.hasPrefix("text"))
            }
            let expression: NSExpression
            if let hex = value as? String {
                // feste Farben erwartet MapLibre als UIColor, nicht als Text
                let c = rgb(hex).map { CGFloat($0) / 255 }
                expression = NSExpression(forConstantValue: UIColor(red: c[0], green: c[1], blue: c[2], alpha: 1))
            } else {
                expression = NSExpression(mglJSONObject: value)
            }
            layer.setValue(expression, forKey: key(color.property))
        }
        let range = rangeColor(night)
        if let fill = style.layer(withIdentifier: "challengr-range-fill") as? MLNFillStyleLayer {
            fill.fillColor = NSExpression(forConstantValue: range.withAlphaComponent(0.12 + 0.04 * night))
        }
        if let line = style.layer(withIdentifier: "challengr-range-line") as? MLNLineStyleLayer {
            line.lineColor = NSExpression(forConstantValue: range.withAlphaComponent(0.8 + 0.2 * night))
            line.lineWidth = NSExpression(forConstantValue: 2.5 + night)
        }
    }
}
