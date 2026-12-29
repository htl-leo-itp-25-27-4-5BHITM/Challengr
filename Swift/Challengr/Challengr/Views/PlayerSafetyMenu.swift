import SwiftUI

/// "…"-Menü an fremden Spielern: Melden oder Blockieren (Apple-Regel 1.2).
struct PlayerSafetyMenu: View {
    let playerId: String
    let playerName: String
    /// Nach erfolgreichem Blockieren (z. B. Popup schließen, Spieler von der Karte nehmen)
    var onBlocked: () -> Void = {}
    var tint: Color = .challengrBlack
    /// Runder Knopf im Spiel-Look (dunkle Ansichten) statt des iOS-Standardsymbols
    var gameStyle = false

    @State private var showReport = false
    @State private var confirmBlock = false
    @State private var info: String? = nil

    var body: some View {
        Menu {
            Button {
                showReport = true
            } label: {
                Label("Melden", systemImage: "exclamationmark.bubble")
            }
            Button(role: .destructive) {
                confirmBlock = true
            } label: {
                Label("Blockieren", systemImage: "hand.raised.fill")
            }
        } label: {
            if gameStyle {
                GameRoundIcon(systemName: "ellipsis")
            } else {
                Image(systemName: "ellipsis.circle.fill")
                    .gameFont(.screenTitle, .semibold)
                    .foregroundStyle(tint.opacity(0.7))
                    .frame(width: 36, height: 36)
                    .contentShape(Rectangle())
            }
        }
        .accessibilityLabel("Optionen für \(playerName)")
        .confirmationDialog("\(playerName) blockieren?", isPresented: $confirmBlock, titleVisibility: .visible) {
            Button("Blockieren", role: .destructive) { block() }
            Button("Abbrechen", role: .cancel) {}
        } message: {
            Text("Ihr seht euch nicht mehr auf der Karte, könnt euch nicht herausfordern und keine Freundschaft schließen. In den Einstellungen kannst du das wieder aufheben.")
        }
        .sheet(isPresented: $showReport) {
            ReportPlayerSheet(playerId: playerId, playerName: playerName)
        }
        .alert(info ?? "", isPresented: Binding(get: { info != nil }, set: { if !$0 { info = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private func block() {
        Task {
            do {
                try await SafetyService().block(playerId: playerId)
                onBlocked()
            } catch {
                info = String(localized: "Blockieren hat nicht geklappt – bitte nochmal versuchen.")
            }
        }
    }
}

/// Meldung mit Grund und optionalem Text.
struct ReportPlayerSheet: View {
    let playerId: String
    let playerName: String

    @Environment(\.dismiss) private var dismiss
    @State private var reason: ReportReason = .beleidigung
    @State private var comment = ""
    @State private var isSending = false
    @State private var sent = false
    @State private var error: String? = nil

    var body: some View {
        VStack(spacing: 0) {
            GameHeader(String(localized: "Spieler melden").uppercased(), onClose: { dismiss() })
            if sent { thanks } else { form }
        }
        .background(GameStyle.background.ignoresSafeArea())
        .environment(\.colorScheme, .dark)
        .presentationDragIndicator(.visible)
    }

    private var form: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                // Name nicht in Großbuchstaben: So sieht man genau, wen man meldet
                VStack(alignment: .leading, spacing: 10) {
                    Text("Warum meldest du \(playerName)?")
                        .gameFont(.headline, .black)
                        .foregroundStyle(.white)
                        .fixedSize(horizontal: false, vertical: true)
                        .accessibilityAddTraits(.isHeader)
                    reasonList
                }
                GameRowGroup(String(localized: "Was ist passiert? (optional)"),
                             footer: String(localized: "Das Team sieht sich jede Meldung an. Der gemeldete Spieler erfährt nicht, wer ihn gemeldet hat.")) {
                    TextField("Kurz beschreiben …", text: $comment,
                              prompt: Text("Kurz beschreiben …").foregroundStyle(GameStyle.secondaryText), axis: .vertical)
                        .gameFont(.body, .medium)
                        .foregroundStyle(.white)
                        .lineLimit(3...6)
                        .padding(14)
                }
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 20)
        }
        .scrollDismissesKeyboard(.interactively)
        .safeAreaInset(edge: .bottom, spacing: 0) { actionBar }
    }

    /// Bestätigung im selben Blatt statt eines iOS-Dialogs
    private var thanks: some View {
        VStack(spacing: 16) {
            Spacer(minLength: 0)
            Image(systemName: "checkmark.shield.fill")
                .gameFont(.display, .bold)
                .foregroundStyle(Color.challengrYellow)
                .accessibilityHidden(true)
            Text("Danke! Deine Meldung ist beim Team angekommen.")
                .gameFont(.headline, .black)
                .foregroundStyle(.white)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 0)
            GamePrimaryButton(title: String(localized: "Fertig")) { dismiss() }
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 8)
    }

    private var reasonList: some View {
        VStack(spacing: 0) {
            ForEach(ReportReason.allCases) { option in
                let isSelected = reason == option
                if option != ReportReason.allCases.first {
                    Rectangle().fill(GameStyle.panelStroke).frame(height: 1).padding(.leading, 14)
                }
                Button {
                    SoundManager.shared.play(.click)
                    reason = option
                } label: {
                    HStack(spacing: 12) {
                        Text(option.title)
                            .gameFont(.body, .bold)
                            .foregroundStyle(.white)
                            .multilineTextAlignment(.leading)
                            .fixedSize(horizontal: false, vertical: true)
                        Spacer(minLength: 0)
                        Image(systemName: isSelected ? "checkmark.circle.fill" : "circle")
                            .gameFont(.title, .bold)
                            .foregroundStyle(isSelected ? Color.challengrYellow : .white.opacity(0.35))
                            .accessibilityHidden(true)
                    }
                }
                .buttonStyle(GameRowButtonStyle())
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
        .gamePanel(padding: 0, cornerRadius: GameRadius.medium)
    }

    private var actionBar: some View {
        VStack(spacing: 8) {
            if let error {
                Text(error)
                    .gameFont(.body, .bold)
                    .foregroundStyle(Color.challengrYellow)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
            }
            GamePrimaryButton(title: String(localized: "Melden"), isLoading: isSending) { send() }
                .disabled(isSending)
        }
        .padding(.horizontal, 16)
        .padding(.top, 10)
        .padding(.bottom, 8)
        .background(Color.black.ignoresSafeArea())
        .overlay(alignment: .top) { Rectangle().fill(GameStyle.panelStroke).frame(height: 1) }
    }

    private func send() {
        isSending = true
        error = nil
        Task {
            do {
                try await SafetyService().report(playerId: playerId, reason: reason, comment: comment)
                withAnimation(.easeOut(duration: 0.2)) { sent = true }
            } catch {
                isSending = false
                self.error = String(localized: "Senden fehlgeschlagen – bitte nochmal versuchen.")
            }
        }
    }
}

/// Einstellungen → Blockierte Spieler (wieder freigeben).
struct BlockedPlayersView: View {
    @State private var players: [BlockedPlayerDTO] = []
    @State private var loaded = false
    @State private var failed = false
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            GameHeader(String(localized: "Blockierte Spieler").uppercased(), onClose: { dismiss() })
            ScrollView {
                VStack(spacing: 10) {
                    if failed {
                        GameEmptyState(
                            title: String(localized: "Das hat nicht geklappt"),
                            text: String(localized: "Schau, ob du Internet hast."),
                            actions: [.init(title: String(localized: "Nochmal"), icon: "arrow.clockwise") { Task { await load() } }]
                        )
                    } else if loaded && players.isEmpty {
                        VStack(spacing: 10) {
                            Image(systemName: "hand.raised.slash.fill")
                                .gameFont(.hero, .bold)
                                .foregroundStyle(Color.challengrYellow)
                                .accessibilityHidden(true)
                            Text("Du hast niemanden blockiert.")
                                .gameFont(.body, .bold)
                                .foregroundStyle(.white)
                                .multilineTextAlignment(.center)
                        }
                        .frame(maxWidth: .infinity)
                        .gamePanel(padding: 24)
                    }
                    ForEach(players) { player in
                        HStack(spacing: 12) {
                            Text(player.name)
                                .gameFont(.headline, .black)
                                .foregroundStyle(.white)
                                .lineLimit(1)
                            Spacer(minLength: 0)
                            Button(String(localized: "Freigeben").uppercased()) { unblock(player) }
                                .buttonStyle(GameButtonStyle(size: .small, quiet: true))
                        }
                        .gamePanel(padding: 12, cornerRadius: GameRadius.medium)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 20)
            }
        }
        .background(GameStyle.background.ignoresSafeArea())
        .environment(\.colorScheme, .dark)
        .task { await load() }
    }

    private func load() async {
        do {
            players = try await SafetyService().blockedPlayers()
            loaded = true
            failed = false
        } catch {
            if !Task.isCancelled { failed = true }
        }
    }

    private func unblock(_ player: BlockedPlayerDTO) {
        Task {
            do {
                try await SafetyService().unblock(playerId: player.id)
                await load()
            } catch {
                failed = true
            }
        }
    }
}
