import XCTest
import CoreLocation
@testable import Challengr

final class ToonMapTests: XCTestCase {

    func testZoomMatchesTheAppleMapDistance() {
        XCTAssertEqual(ToonCamera.zoom(distance: 700), 16.4, accuracy: 0.001)
        XCTAssertEqual(ToonCamera.zoom(distance: 1400), 15.4, accuracy: 0.001, "doppelter Abstand = eine Stufe weniger")
        // Zoom-Grenzen der Karte (200 m – 2,5 km) liegen im erlaubten Bereich von MapLibre (12–19)
        XCTAssertLessThan(ToonCamera.zoom(distance: 200), 19)
        XCTAssertGreaterThan(ToonCamera.zoom(distance: 2500), 12)
    }

    func testCirclePolygonHasTheRightRadius() {
        let center = CLLocationCoordinate2D(latitude: 48.26832, longitude: 14.25138)
        let poly = ToonCamera.polygon(center: center, radius: 200)
        XCTAssertEqual(poly.first?.latitude, poly.last?.latitude, "geschlossen")
        let c = CLLocation(latitude: center.latitude, longitude: center.longitude)
        for p in poly {
            XCTAssertEqual(CLLocation(latitude: p.latitude, longitude: p.longitude).distance(from: c), 200, accuracy: 3)
        }
    }

    func testOverlappingLabelsHideTheLessImportantOne() {
        let hidden = ToonLabels.hidden([
            (id: "hotspot", point: CGPoint(x: 200, y: 400), priority: 0),
            (id: "me", point: CGPoint(x: 205, y: 402), priority: 2),
            (id: "far", point: CGPoint(x: 50, y: 100), priority: 1)
        ])
        XCTAssertEqual(hidden, ["hotspot"])
    }

    func testCartoonMapIsOnByDefaultAndStyleIsBundled() throws {
        XCTAssertTrue(ToonMapSettings.defaultOn)
        let url = try XCTUnwrap(Bundle.main.url(forResource: "ToonMapStyle", withExtension: "json"))
        let style = try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any]
        let layers = try XCTUnwrap(style?["layers"] as? [[String: Any]])
        XCTAssertTrue(layers.contains { $0["id"] as? String == "bld" }, "Gebäude-Ebene – Kreise werden darunter eingefügt")
    }

    // MARK: Nachtfarben

    func testEveryMapColorHasANightColor() {
        func colors(_ value: Any) -> [String] {
            if let list = value as? [Any] { return list.flatMap(colors) }
            return (value as? String).map { $0.hasPrefix("#") ? [$0] : [] } ?? []
        }
        XCTAssertFalse(ToonMapNight.dayColors.isEmpty)
        for entry in ToonMapNight.dayColors {
            let palette = entry.property.hasPrefix("text") ? ToonMapNight.textPalette : ToonMapNight.palette
            for color in colors(entry.value) {
                XCTAssertNotNil(palette[color], "\(entry.layer) \(entry.property): \(color) fehlt in ToonMapNight")
            }
        }
    }

    func testNightRecolorsNestedExpressions() {
        let road: [Any] = ["match", ["get", "class"], ["primary"], "#ffd23f", "#ffffff"]
        let night = ToonMapNight.recolor(road, night: 1, text: false) as? NSArray
        XCTAssertEqual(night, ["match", ["get", "class"], ["primary"], "#c99a3c", "#6f7db3"] as NSArray)
        let day = ToonMapNight.recolor(road, night: 0, text: false) as? NSArray
        XCTAssertEqual(day, road as NSArray)
        XCTAssertEqual(ToonMapNight.recolor("#2a1418", night: 1, text: true) as? String, "#ffffff")
        XCTAssertEqual(ToonMapNight.key("fill-extrusion-color"), "fillExtrusionColor")
    }

    func testGlowGrowsWithTheDusk() {
        XCTAssertEqual(ToonMapNight.glow(0), 0)
        XCTAssertEqual(ToonMapNight.glow(0.2), 0)
        XCTAssertEqual(ToonMapNight.glow(0.5), 0.5, accuracy: 0.001)
        XCTAssertEqual(ToonMapNight.glow(0.8), 1)
        XCTAssertEqual(ToonMapNight.glow(1), 1)
    }

    func testLayerColorsBelongToExistingLayers() {
        for layer in ToonMapNight.layerPalette.keys {
            XCTAssertTrue(ToonMapNight.dayColors.contains { $0.layer == layer }, "\(layer) gibt es im Kartenstil nicht")
        }
    }

    @MainActor
    func testNightRimIsLargerThanTheFigure() throws {
        let frame = try XCTUnwrap(MapSprites.frame(of: .kage, at: 0))
        let rim = try XCTUnwrap(MapSprites.rim(of: .kage, at: 0))
        // halbe Auflösung: auf ganze Pixel gerundet, also höchstens 1 daneben
        XCTAssertEqual(rim.size.width, frame.size.width + 2 * MapSprites.rimPadding, accuracy: 1)
        XCTAssertEqual(rim.size.height, frame.size.height + 2 * MapSprites.rimPadding, accuracy: 1)
    }
}
