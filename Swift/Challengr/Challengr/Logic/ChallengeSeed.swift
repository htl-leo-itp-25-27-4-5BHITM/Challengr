import Foundation
import CoreLocation

/// Gleicher „Zufall“ für beide Spieler eines Battles: aus der Battle-Nummer abgeleitet.
/// So bekommen beide dasselbe Land, denselben Zielwinkel, dieselbe Zielzeit und dieselben Wartezeiten.
struct ChallengeSeed {
    private var state: UInt64

    init(battleId: Int64, salt: UInt64 = 0) {
        state = UInt64(bitPattern: battleId) &* 0x9E37_79B9_7F4A_7C15 &+ salt &+ 0x1234_5678
    }

    /// SplitMix64 – auf jedem Gerät identisch (Swift's Zufall ist es nicht).
    mutating func next() -> UInt64 {
        state &+= 0x9E37_79B9_7F4A_7C15
        var z = state
        z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
        z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
        return z ^ (z >> 31)
    }

    mutating func int(in range: Range<Int>) -> Int {
        range.lowerBound + Int(next() % UInt64(range.count))
    }

    mutating func double(in range: ClosedRange<Double>) -> Double {
        range.lowerBound + Double(next() % 1_000_000) / 1_000_000 * (range.upperBound - range.lowerBound)
    }

    /// Zielwinkel der Kompass-Challenge
    static func compassTarget(battleId: Int64) -> Int {
        var s = ChallengeSeed(battleId: battleId, salt: 1)
        return s.int(in: 0..<360)
    }

    /// Land der Länder-Kompass-Challenge
    static func country(battleId: Int64) -> Country {
        var s = ChallengeSeed(battleId: battleId, salt: 2)
        return Country.all[s.int(in: 0..<Country.all.count)]
    }

    /// Wartezeiten bis „grün“ im Reaktions-Test (3 Runden, 1,5–4 s)
    static func reactionDelays(battleId: Int64) -> [Double] {
        var s = ChallengeSeed(battleId: battleId, salt: 3)
        return (0..<ReactionRules.rounds).map { _ in s.double(in: 1.5...4.0) }
    }

    /// Zielzeit des Zeitgefühls (5–10 s)
    static func timingTarget(battleId: Int64) -> Int {
        var s = ChallengeSeed(battleId: battleId, salt: 4)
        return [5, 6, 7, 8, 10][s.int(in: 0..<5)]
    }
}

/// Ein Land mit seiner Hauptstadt (dorthin zeigt man).
struct Country: Equatable {
    let name: String
    let flag: String
    let capital: String
    let latitude: Double
    let longitude: Double

    var coordinate: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: latitude, longitude: longitude) }

    /// Gut bekannte Länder rund um die Welt (Richtungen bunt gemischt).
    static let all: [Country] = [
        Country(name: String(localized: "Italien"), flag: "🇮🇹", capital: String(localized: "Rom"), latitude: 41.90, longitude: 12.50),
        Country(name: String(localized: "Frankreich"), flag: "🇫🇷", capital: String(localized: "Paris"), latitude: 48.86, longitude: 2.35),
        Country(name: String(localized: "Spanien"), flag: "🇪🇸", capital: String(localized: "Madrid"), latitude: 40.42, longitude: -3.70),
        Country(name: String(localized: "England"), flag: "🇬🇧", capital: String(localized: "London"), latitude: 51.51, longitude: -0.13),
        Country(name: String(localized: "Deutschland"), flag: "🇩🇪", capital: String(localized: "Berlin"), latitude: 52.52, longitude: 13.40),
        Country(name: String(localized: "Polen"), flag: "🇵🇱", capital: String(localized: "Warschau"), latitude: 52.23, longitude: 21.01),
        Country(name: String(localized: "Griechenland"), flag: "🇬🇷", capital: String(localized: "Athen"), latitude: 37.98, longitude: 23.73),
        Country(name: String(localized: "Türkei"), flag: "🇹🇷", capital: String(localized: "Ankara"), latitude: 39.93, longitude: 32.86),
        Country(name: String(localized: "Schweden"), flag: "🇸🇪", capital: String(localized: "Stockholm"), latitude: 59.33, longitude: 18.07),
        Country(name: String(localized: "Norwegen"), flag: "🇳🇴", capital: String(localized: "Oslo"), latitude: 59.91, longitude: 10.75),
        Country(name: String(localized: "Island"), flag: "🇮🇸", capital: String(localized: "Reykjavík"), latitude: 64.15, longitude: -21.94),
        Country(name: String(localized: "Portugal"), flag: "🇵🇹", capital: String(localized: "Lissabon"), latitude: 38.72, longitude: -9.14),
        Country(name: String(localized: "Ägypten"), flag: "🇪🇬", capital: String(localized: "Kairo"), latitude: 30.04, longitude: 31.24),
        Country(name: String(localized: "Marokko"), flag: "🇲🇦", capital: String(localized: "Rabat"), latitude: 34.02, longitude: -6.83),
        Country(name: String(localized: "Südafrika"), flag: "🇿🇦", capital: String(localized: "Pretoria"), latitude: -25.75, longitude: 28.19),
        Country(name: String(localized: "Kenia"), flag: "🇰🇪", capital: String(localized: "Nairobi"), latitude: -1.29, longitude: 36.82),
        Country(name: String(localized: "USA"), flag: "🇺🇸", capital: String(localized: "Washington"), latitude: 38.91, longitude: -77.04),
        Country(name: String(localized: "Kanada"), flag: "🇨🇦", capital: String(localized: "Ottawa"), latitude: 45.42, longitude: -75.70),
        Country(name: String(localized: "Mexiko"), flag: "🇲🇽", capital: String(localized: "Mexiko-Stadt"), latitude: 19.43, longitude: -99.13),
        Country(name: String(localized: "Brasilien"), flag: "🇧🇷", capital: String(localized: "Brasília"), latitude: -15.79, longitude: -47.88),
        Country(name: String(localized: "Argentinien"), flag: "🇦🇷", capital: String(localized: "Buenos Aires"), latitude: -34.60, longitude: -58.38),
        Country(name: String(localized: "Japan"), flag: "🇯🇵", capital: String(localized: "Tokio"), latitude: 35.68, longitude: 139.69),
        Country(name: String(localized: "China"), flag: "🇨🇳", capital: String(localized: "Peking"), latitude: 39.90, longitude: 116.41),
        Country(name: String(localized: "Indien"), flag: "🇮🇳", capital: String(localized: "Neu-Delhi"), latitude: 28.61, longitude: 77.21),
        Country(name: String(localized: "Australien"), flag: "🇦🇺", capital: String(localized: "Canberra"), latitude: -35.28, longitude: 149.13),
        Country(name: String(localized: "Russland"), flag: "🇷🇺", capital: String(localized: "Moskau"), latitude: 55.76, longitude: 37.62),
        Country(name: String(localized: "Thailand"), flag: "🇹🇭", capital: String(localized: "Bangkok"), latitude: 13.76, longitude: 100.50),
        Country(name: String(localized: "Saudi-Arabien"), flag: "🇸🇦", capital: String(localized: "Riad"), latitude: 24.71, longitude: 46.68),
    ]

    /// Richtung (0° = Norden, 90° = Osten) vom Standort zur Hauptstadt – auf dem kürzesten Weg über die Erde.
    func bearing(from c: CLLocationCoordinate2D) -> Double {
        let φ1 = c.latitude * .pi / 180, φ2 = latitude * .pi / 180
        let Δλ = (longitude - c.longitude) * .pi / 180
        let y = sin(Δλ) * cos(φ2)
        let x = cos(φ1) * sin(φ2) - sin(φ1) * cos(φ2) * cos(Δλ)
        let deg = atan2(y, x) * 180 / .pi
        return (deg + 360).truncatingRemainder(dividingBy: 360)
    }
}

/// Kleinster Winkel zwischen zwei Richtungen (0–180°).
func angleBetween(_ a: Double, _ b: Double) -> Double {
    let d = abs(a - b).truncatingRemainder(dividingBy: 360)
    return min(d, 360 - d)
}

/// Regeln des Reaktions-Tests.
enum ReactionRules {
    static let rounds = 3
    /// Zu früh getippt oder gar nicht: diese Zeit zählt für die Runde
    static let penaltyMs = 1000.0
    /// Wer nach so langer Zeit nicht tippt, bekommt die Strafzeit
    static let maxWaitMs = 2000.0

    static func average(_ times: [Double]) -> Double {
        guard !times.isEmpty else { return penaltyMs }
        return times.reduce(0, +) / Double(times.count)
    }
}
