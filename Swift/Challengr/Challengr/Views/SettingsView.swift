import SwiftUI

struct SettingsView: View {
    @Environment(\.dismiss) private var dismiss
    let auth: KeycloakAuthService
    /// Über den Stift am Namen im Profil geöffnet → gleich "Name ändern"
    var startWithRename = false
    
    @AppStorage("isSoundEnabled") private var isSoundEnabled = true
    @AppStorage("isMusicEnabled") private var isMusicEnabled = true
    @AppStorage("notificationsEnabled") private var notificationsEnabled = true
    /// Stand vom Server (nil = noch nicht geladen)
    @State private var visibility: MapVisibility? = nil
    @State private var privacyError: String? = nil
    @State private var confirmDelete = false
    @State private var isDeleting = false
    @State private var deleteError: String? = nil
    /// Spielname vom Server (kann vom Keycloak-Benutzernamen abweichen)
    @State private var ownName: String? = nil
    @State private var showRename = false
    @State private var showBlocked = false
    @State private var newName = ""
    @State private var renameMessage: String? = nil
    @AppStorage(ToonMapSettings.key) private var useToonMap = ToonMapSettings.defaultOn
    private let playerService = PlayerLocationService()

    var body: some View {
        VStack(spacing: 0) {
            GameHeader(String(localized: "Einstellungen").uppercased(), onClose: {
                SoundManager.shared.play(.click)
                dismiss()
            })
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    soundSection
                    mapSection
                    notificationSection
                    visibilitySection
                    privacySection
                    accountSection
                    aboutSection
                }
                .padding(.horizontal, 16)
                .padding(.top, 6)
                .padding(.bottom, 28)
            }
        }
        // Spiel-Look wie Profil und Freunde: dunkel, Gelb als Akzent
        .background(GameStyle.background.ignoresSafeArea())
        .tint(.challengrYellow)
        .environment(\.colorScheme, .dark)
        .task { await loadVisibility() }
        .sheet(isPresented: $showBlocked) { BlockedPlayersView() }
        .alert("Name ändern", isPresented: $showRename) {
            TextField("Neuer Name", text: $newName)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            Button("Speichern") { rename() }
            Button("Abbrechen", role: .cancel) {}
        } message: {
            Text("3–20 Zeichen: Buchstaben, Zahlen, Leerzeichen, _ . und -")
        }
        .alert(renameMessage ?? "", isPresented: Binding(get: { renameMessage != nil },
                                                         set: { if !$0 { renameMessage = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    // MARK: - Abschnitte

    private var soundSection: some View {
        GameRowGroup(String(localized: "Töne & Musik")) {
            Toggle(isOn: $isSoundEnabled) {
                GameRowLabel(icon: "speaker.wave.2.fill", title: String(localized: "Soundeffekte"))
            }
            .gameRow()
            // beim Einschalten hört man gleich, dass es wieder Töne gibt
            .onChange(of: isSoundEnabled) { _, _ in SoundManager.shared.play(.click) }

            GameRowDivider()

            Toggle(isOn: $isMusicEnabled) {
                GameRowLabel(icon: "music.note", title: String(localized: "Hintergrundmusik"))
            }
            .gameRow()
            .onChange(of: isMusicEnabled) { _, _ in
                SoundManager.shared.play(.click)
                SoundManager.shared.updateMusic()
            }
        }
    }

    private var mapSection: some View {
        VStack(alignment: .leading, spacing: 4) {
            GameRowGroup(String(localized: "Karte"),
                         footer: String(localized: "Lädt die Cartoon-Karte nicht, zeigt die App automatisch die Apple-Karte.")) {
                Toggle(isOn: $useToonMap) {
                    GameRowLabel(icon: "map.fill", title: String(localized: "Cartoon-Karte"))
                }
                .gameRow()
                .onChange(of: useToonMap) { _, _ in SoundManager.shared.play(.click) }
            }
            // eigene Zeile, sonst trennt iOS den Namen („OpenS-treetMap“)
            GameFootnote(String(localized: "Kartendaten: © OpenStreetMap"))
        }
    }

    private var notificationSection: some View {
        GameRowGroup(String(localized: "Benachrichtigungen")) {
            Toggle(isOn: $notificationsEnabled) {
                GameRowLabel(icon: "bell.badge.fill", title: String(localized: "Mitteilungen"))
            }
            .gameRow()
            .onChange(of: notificationsEnabled) { _, enabled in
                SoundManager.shared.play(.click)
                if enabled {
                    NotificationManager.shared.requestAuthorizationIfNeeded()
                } else {
                    PushRegistration.shared.unregister()
                }
            }
        }
    }

    /// Dieselbe Auswahl wie im Onboarding
    private var visibilitySection: some View {
        VStack(alignment: .leading, spacing: 8) {
            GameSectionHeader(title: String(localized: "Auf der Karte sieht mich"))
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("settings-visibility")
            VisibilityChooser(selection: Binding(get: { visibility }, set: { if let choice = $0 { setVisibility(choice) } }))
                .disabled(visibility == nil || auth.playerId == nil)
                .opacity(visibility == nil ? 0.5 : 1)
            if let privacyError { errorText(privacyError) }
            GameFootnote(String(localized: "Andere sehen dich nur in der Nähe (bis 300 m) und nur ungefähr (ca. 100 m genau). Bei „Nur Freunde“ und „Niemand“ können dich Fremde auch nicht herausfordern."))
        }
    }

    private var privacySection: some View {
        GameRowGroup(String(localized: "Privatsphäre")) {
            Button {
                SoundManager.shared.play(.click)
                showBlocked = true
            } label: {
                GameRowLabel(icon: "hand.raised.fill", title: String(localized: "Blockierte Spieler"), chevron: true)
            }
            .buttonStyle(GameRowButtonStyle())

            GameRowDivider()

            Link(destination: BackendConfig.privacyPolicyURL) {
                GameRowLabel(icon: "doc.text.fill", title: String(localized: "Datenschutzerklärung"), chevron: true)
            }
            .buttonStyle(GameRowButtonStyle())
        }
    }

    private var accountSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            GameRowGroup(String(localized: "Account")) {
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text("Dein Name im Spiel")
                            .gameFont(.small, .medium)
                            .foregroundStyle(GameStyle.secondaryText)
                        Text(ownName ?? auth.playerName)
                            .gameFont(.headline, .black)
                            .foregroundStyle(.white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                    }
                    Spacer(minLength: 0)
                    Button(String(localized: "Ändern").uppercased()) {
                        SoundManager.shared.play(.click)
                        newName = ownName ?? auth.playerName
                        showRename = true
                    }
                    .buttonStyle(GameButtonStyle(size: .small, quiet: true))
                    .disabled(ownName == nil)
                }
                .gameRow()

                GameRowDivider()

                Button {
                    dismiss()

                    // Wait a fraction of a second so the dismiss animation can finish
                    // before the root view transitions out
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) {
                        PushRegistration.shared.unregister() // keine Mitteilungen mehr fürs alte Konto
                        auth.logout()
                    }
                } label: {
                    GameRowLabel(icon: "rectangle.portrait.and.arrow.forward", title: String(localized: "Abmelden"))
                }
                .buttonStyle(GameRowButtonStyle())

                GameRowDivider()

                Button(role: .destructive) {
                    confirmDelete = true
                } label: {
                    GameRowLabel(icon: "trash.fill",
                                 title: isDeleting ? String(localized: "Wird gelöscht …") : String(localized: "Konto löschen"),
                                 destructive: true)
                }
                .buttonStyle(GameRowButtonStyle())
                .disabled(isDeleting || auth.playerId == nil)
                .confirmationDialog("Konto wirklich löschen?", isPresented: $confirmDelete, titleVisibility: .visible) {
                    Button("Endgültig löschen", role: .destructive) { deleteAccount() }
                    Button("Abbrechen", role: .cancel) {}
                } message: {
                    Text("Das kann nicht rückgängig gemacht werden.")
                }
            }
            if let deleteError { errorText(deleteError) }
            GameFootnote(String(localized: "„Konto löschen“ löscht dein Konto, deine Punkte, Trophäen, Figuren, Freunde und Check-ins endgültig. Vergangene Battles bleiben bei deinen Gegnern nur anonym als „Gelöschter Spieler“."))
        }
    }

    private var aboutSection: some View {
        GameRowGroup(String(localized: "Über")) {
            HStack {
                Text("Version").foregroundStyle(.white)
                Spacer()
                Text("1.0.0").foregroundStyle(GameStyle.secondaryText)
            }
            .gameFont(.body, .bold)
            .gameRow()
            .accessibilityElement(children: .combine)
        }
    }

    private func errorText(_ text: String) -> some View {
        Text(text)
            .gameFont(.small, .bold)
            .foregroundStyle(Color.challengrYellow)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 4)
    }

    private func deleteAccount() {
        isDeleting = true
        deleteError = nil
        Task {
            do {
                try await playerService.deleteOwnAccount()
                dismiss()
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) { auth.accountDeleted() }
            } catch {
                isDeleting = false
                deleteError = String(localized: "Löschen fehlgeschlagen – bitte später nochmal versuchen.")
            }
        }
    }

    private func loadVisibility() async {
        guard let id = auth.playerId, let me = try? await playerService.loadPlayerById(id: id) else { return }
        visibility = MapVisibility.current(of: me)
        ownName = me.name
        if startWithRename && !showRename {
            newName = me.name
            showRename = true
        }
    }

    private func rename() {
        let wanted = newName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let id = auth.playerId, !wanted.isEmpty, wanted != ownName else { return }
        Task {
            do {
                let me = try await playerService.rename(id: id, to: wanted)
                ownName = me.name
                renameMessage = String(localized: "Du heißt jetzt „\(me.name)“.")
            } catch {
                renameMessage = error.localizedDescription
            }
        }
    }

    private func setVisibility(_ choice: MapVisibility) {
        guard let id = auth.playerId, choice != visibility else { return }
        let previous = visibility
        visibility = choice
        privacyError = nil
        Task {
            do {
                _ = try await playerService.setVisibility(id: id, choice)
            } catch {
                visibility = previous
                privacyError = String(localized: "Konnte nicht gespeichert werden – bitte nochmal versuchen.")
            }
        }
    }
}
