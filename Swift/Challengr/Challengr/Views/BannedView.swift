import SwiftUI

/// Gesperrtes Konto: bis wann und warum. Fragt jede Minute nach und geht von selbst weg, wenn die Sperre vorbei ist.
struct BannedView: View {
    let ban: BanInfo
    @ObservedObject var auth: KeycloakAuthService

    @Environment(\.scenePhase) private var scenePhase
    @State private var confirmDelete = false
    @State private var isDeleting = false
    @State private var deleteFailed = false

    var body: some View {
        ZStack {
            GameStyle.background.ignoresSafeArea()
            ScrollView {
                VStack(spacing: 18) {
                    Image(systemName: "lock.fill")
                        .font(.system(size: 52, weight: .black))
                        .foregroundStyle(Color.challengrYellow)
                        .accessibilityHidden(true)
                    Text("Dein Konto ist gesperrt")
                        .gameFont(.title, .black)
                        .multilineTextAlignment(.center)
                        .accessibilityAddTraits(.isHeader)
                    if let until = ban.until {
                        Text(isForever(until) ? String(localized: "Dauerhaft")
                                              : String(localized: "Bis \(until.formatted(date: .long, time: .shortened))"))
                            .gameFont(.headline, .bold)
                            .multilineTextAlignment(.center)
                    }
                    if !ban.reason.isEmpty {
                        Text("Grund: \(ban.reason)")
                            .gameFont(.body, .medium)
                            .multilineTextAlignment(.center)
                    }
                    Button(String(localized: "Abmelden")) { auth.logout() }
                        .buttonStyle(GameButtonStyle(quiet: true))
                        .padding(.top, 24)
                    // Löschen geht auch gesperrt
                    Button(isDeleting ? String(localized: "Wird gelöscht …") : String(localized: "Konto löschen")) { confirmDelete = true }
                        .gameFont(.body, .bold)
                        .foregroundStyle(.white.opacity(0.8))
                        .frame(minHeight: 44)
                        .disabled(isDeleting)
                        .confirmationDialog("Konto wirklich löschen?", isPresented: $confirmDelete, titleVisibility: .visible) {
                            Button("Endgültig löschen", role: .destructive) { deleteAccount() }
                            Button("Abbrechen", role: .cancel) {}
                        } message: {
                            Text("Das kann nicht rückgängig gemacht werden.")
                        }
                    if deleteFailed {
                        Text("Löschen fehlgeschlagen – bitte später nochmal versuchen.")
                            .gameFont(.small, .bold)
                            .foregroundStyle(Color.challengrYellow)
                            .multilineTextAlignment(.center)
                    }
                }
                .foregroundStyle(.white)
                .padding(32)
                .frame(maxWidth: 440)
                .frame(maxWidth: .infinity)
                .containerRelativeFrame(.vertical, alignment: .center) { height, _ in height }
            }
        }
        .task(id: scenePhase) {
            guard scenePhase == .active else { return }
            while !Task.isCancelled {
                await auth.checkBan()
                try? await Task.sleep(for: .seconds(60))
            }
        }
    }

    /// Dauerhaft trägt das Dashboard als viele Jahre ein
    private func isForever(_ until: Date) -> Bool { until.timeIntervalSinceNow > 365 * 86_400 }

    private func deleteAccount() {
        isDeleting = true
        deleteFailed = false
        Task {
            do {
                try await PlayerLocationService().deleteOwnAccount()
                auth.accountDeleted()
            } catch {
                isDeleting = false
                deleteFailed = true
            }
        }
    }
}
