import SwiftUI

/// "Aufgeben" für Challenge-Screens: wer eine laufende Challenge verlässt, gibt auf.
/// So kann man nicht mehr aus einer iPhone-Challenge raus, ohne dass das Battle endet.
struct ChallengeSurrenderButton: View {
    let battleId: Int64
    let socket: GameSocketService
    /// Nach dem Aufgeben (Screen schließen – das Ergebnis kommt vom Server).
    let onSurrendered: () -> Void

    @State private var confirm = false

    var body: some View {
        GamePrimaryButton(title: String(localized: "AUFGEBEN"), color: .challengrRed, quiet: true, fullWidth: false) {
            confirm = true
        }
        .confirmationDialog("Wirklich aufgeben?", isPresented: $confirm, titleVisibility: .visible) {
            Button("Aufgeben", role: .destructive) {
                socket.sendUpdateBattleStatus(battleId: battleId, status: "DONE_SURRENDER")
                onSurrendered()
            }
            Button("Weiterspielen", role: .cancel) {}
        } message: {
            Text("Dein Gegner gewinnt dann das Battle.")
        }
    }
}
