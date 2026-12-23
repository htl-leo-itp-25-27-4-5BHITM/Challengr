import Foundation

/// Was dieser Build kann. Der Server bekommt die Liste mit jeder Anfrage (Header `X-App-Features`) und schickt
/// Neues später nur an Apps, die es kennen. Neue Challenge oder neuer Modus: hier ergänzen.
/// Namen nie umbenennen, alte Builds schicken sie weiter. Die Messwert-Namen sind die aus `MetricResults.Kind` am Server.
nonisolated enum AppFeatures {
    static let all = [
        "quiz", "sprint", "loudness", "compass", "camera", "shake", "pushup", "country", "reaction", "timing",
    ]

    static let header = all.joined(separator: ",")
}
