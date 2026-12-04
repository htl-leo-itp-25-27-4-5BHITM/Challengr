import Foundation

/// Texte vom Server (Challenge-Texte, Kategorien, Aufgaben, Fehlermeldungen) kommen auf Deutsch und sind
/// zugleich Schlüssel (die App erkennt Challenges am Textanfang). Angezeigt werden sie über den String-Katalog;
/// was dort fehlt, bleibt wie es ist.
nonisolated enum ServerText {
    static func localized(_ text: String) -> String {
        Bundle.main.localizedString(forKey: text, value: text, table: nil)
    }
}
