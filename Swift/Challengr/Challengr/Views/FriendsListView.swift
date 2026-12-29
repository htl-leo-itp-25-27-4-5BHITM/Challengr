import SwiftUI
import CoreLocation
import UniformTypeIdentifiers

struct FriendsListView: View {
    private let challengrRed = Color(red: 0.73, green: 0.12, blue: 0.20)
    private let challengrDark = Color(red: 0.12, green: 0.00, blue: 0.05)
    private let cardBackground = GameStyle.panelFill

    // MVP inputs
    let ownPlayerId: String
    /// nil = kein Standort: Freunde, Anfragen und Geschenke gehen trotzdem, nur "In der Nähe" fehlt.
    let currentCoordinate: CLLocationCoordinate2D?
    var allChallenges: [ChallengeDTO] = []
    var socket: GameSocketService? = nil
    var radiusMeters: Double = 250
    /// Herausforderung abgeschickt – das Menü schließt sich, damit man die Karte sieht
    var onBattleSent: () -> Void = {}
    var onPractice: () -> Void = {}

    @StateObject private var vm = FriendsViewModel()

    @State private var searchText: String = ""
    @State private var appliedSearch: String = ""

    @State private var showAddFriendSheet: Bool = false
    /// Suche ohne Treffer in der Liste → gleich im ganzen Spiel danach suchen
    @State private var addFriendQuery = ""
    @State private var incoming: IncomingRequest?
    /// Wartet, bis „Freund hinzufügen“ zu ist
    @State private var pendingIncoming: IncomingRequest?
    /// Während das Popup offen war, kam noch eine Anfrage
    @State private var hasMoreIncoming = false

    private struct IncomingRequest: Identifiable {
        let id: Int64
        let fromName: String
    }
    @State private var selectedBattleFriend: PlayerDTO? = nil
    @State private var openedGift: OpenedGiftPresentation? = nil

    private let playerService = PlayerLocationService()

    init(
        ownPlayerId: String,
        currentCoordinate: CLLocationCoordinate2D?,
        allChallenges: [ChallengeDTO] = [],
        socket: GameSocketService? = nil,
        radiusMeters: Double = 250,
        onBattleSent: @escaping () -> Void = {},
        onPractice: @escaping () -> Void = {}
    ) {
        self.ownPlayerId = ownPlayerId
        self.currentCoordinate = currentCoordinate
        self.allChallenges = allChallenges
        self.socket = socket
        self.radiusMeters = radiusMeters
        self.onBattleSent = onBattleSent
        self.onPractice = onPractice
    }

    private var hasNoFriends: Bool { vm.hasLoaded && vm.friends.isEmpty }

    private func addFriend(query: String = "") {
        addFriendQuery = query
        showAddFriendSheet = true
    }
    
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                // Kopf: Titel + Hinzufügen
                HStack(alignment: .center) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("FREUNDE")
                            .gameFont(.hero, .black)
                            .tracking(1)
                            .foregroundColor(.white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.6)
                        Text(vm.friends.count == 1 ? "1 Freund" : "\(vm.friends.count) Freunde")
                            .gameFont(.small, .semibold)
                            .foregroundColor(GameStyle.secondaryText)
                            .opacity(vm.hasLoaded ? 1 : 0)
                    }
                    Spacer()
                    // Ohne Freunde steht der Knopf groß im leeren Zustand
                    if !hasNoFriends {
                        GamePillButton(icon: "person.badge.plus", title: String(localized: "Hinzufügen")) { addFriend() }
                    }
                }

                // Suche (filtert schon beim Tippen)
                if !hasNoFriends {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .foregroundColor(GameStyle.secondaryText)
                        TextField("Freund suchen", text: $searchText,
                                  prompt: Text("Freund suchen").foregroundStyle(GameStyle.secondaryText))
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .foregroundColor(.white)
                            .onChange(of: searchText) { _, value in appliedSearch = value }
                        if !searchText.isEmpty {
                            Button { searchText = "" } label: {
                                Image(systemName: "xmark.circle.fill").foregroundColor(GameStyle.secondaryText)
                            }
                            .accessibilityLabel("Suche löschen")
                        }
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 11)
                    .background(Capsule().fill(GameStyle.panelFill))
                    .overlay(Capsule().stroke(GameStyle.panelStroke, lineWidth: 1))
                }

                if FriendGifts.isEnabled && !vm.incomingGifts.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        GameSectionHeader(title: String(localized: "Geschenke"), count: vm.incomingGifts.count)

                        ForEach(vm.incomingGifts) { gift in
                            GiftInboxRow(senderName: giftSenderName(for: gift)) {
                                Task {
                                    let senderName = giftSenderName(for: gift)
                                    if let opened = await vm.claimGift(giftId: gift.id, ownPlayerId: ownPlayerId) {
                                        openedGift = OpenedGiftPresentation(senderName: senderName, sticker: opened.sticker,
                                                                            chosen: opened.chosen)
                                    }
                                }
                            }
                        }
                    }
                }

                // Freunde
                VStack(alignment: .leading, spacing: 10) {
                    GameSectionHeader(title: String(localized: "Deine Freunde"), count: filteredFriends.isEmpty ? nil : filteredFriends.count)

                    if hasNoFriends {
                        GameEmptyState(
                            title: String(localized: "Noch keine Freunde"),
                            text: String(localized: "Such sie per Namen oder zeig ihnen deinen QR-Code. Freunden kannst du Sticker schenken."),
                            actions: [.init(title: String(localized: "Freunde hinzufügen"), icon: "person.badge.plus") { addFriend() }]
                        )
                    } else if !vm.hasLoaded {
                        if vm.errorText == nil {
                            ProgressView().tint(.white).frame(maxWidth: .infinity).padding(.vertical, 20)
                        } else {
                            GameEmptyState(
                                title: String(localized: "Freunde konnten nicht geladen werden"),
                                text: String(localized: "Prüf deine Internetverbindung und versuch es noch einmal."),
                                actions: [.init(title: String(localized: "Nochmal"), icon: "arrow.clockwise", quiet: true) { reload() }]
                            )
                        }
                    } else if filteredFriends.isEmpty {
                        GameEmptyState(
                            title: String(localized: "Kein Freund passt zu „\(appliedSearch)“."),
                            text: String(localized: "Vielleicht seid ihr noch nicht befreundet."),
                            actions: [.init(title: String(localized: "Im ganzen Spiel suchen"), icon: "magnifyingglass", quiet: true) {
                                addFriend(query: appliedSearch)
                            }]
                        )
                    } else {
                        ForEach(filteredFriends) { friend in
                            let distanceMeters = distanceToFriend(friend)
                            FriendRow(
                                player: friend,
                                distanceText: distanceLabel(for: distanceMeters),
                                isNearby: isNearbyForBattle(distanceMeters),
                                showsBattleAction: isNearbyForBattle(distanceMeters) && socket != nil && !allChallenges.isEmpty,
                                onBattle: {
                                    selectedBattleFriend = friend
                                },
                                onSendGift: {
                                    Task {
                                        await vm.sendGift(ownPlayerId: ownPlayerId, to: friend.id, name: friend.name)
                                    }
                                },
                                onRemove: {
                                    Task {
                                        await vm.removeFriend(ownPlayerId: ownPlayerId, friendId: friend.id)
                                    }
                                }
                            )
                        }
                    }
                }

                // In der Nähe
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        GameSectionHeader(title: String(localized: "In der Nähe"), count: vm.nearbyPlayers.isEmpty ? nil : vm.nearbyPlayers.count)
                        if vm.isLoadingNearby {
                            ProgressView().tint(.white).scaleEffect(0.8)
                        } else {
                            Button {
                                reload()
                            } label: {
                                Image(systemName: "arrow.clockwise")
                                    .gameFont(.body, .black)
                                    .foregroundColor(.white.opacity(0.8))
                            }
                            .accessibilityLabel("Neu laden")
                        }
                    }

                    if vm.hasLoaded, let error = vm.errorText {
                        Text(error)
                            .gameFont(.small, .medium)
                            .foregroundColor(.challengrRed)
                    }
                    if let info = vm.infoText {
                        Text(info)
                            .gameFont(.small, .medium)
                            .foregroundColor(.challengrGreen)
                    }

                    if currentCoordinate == nil {
                        noLocationState
                    } else if vm.hasLoaded && vm.nearbyPlayers.isEmpty {
                        GameEmptyState(
                            character: PracticeBot.character,
                            title: String(localized: "Gerade niemand in der Nähe"),
                            text: String(localized: "Üb so lange gegen den Trainings-Dummy. Es geht um nichts."),
                            actions: [.init(title: String(localized: "Üben"), icon: "dumbbell.fill", quiet: true, run: onPractice)]
                        )
                    }

                    ForEach(vm.nearbyPlayers) { player in
                        NearbyPlayerRow(
                            player: player,
                            isPending: vm.pendingOutgoingToPlayerIds.contains(player.id)
                        ) {
                            Task {
                                await vm.sendRequest(ownPlayerId: ownPlayerId, to: player.id)
                            }
                        }
                    }
                }

                Spacer(minLength: 12)
            }
                .padding(.horizontal, 16)
                .padding(.top, 12)
                .padding(.bottom, 20)
            }
        }
        .background(GameStyle.background.ignoresSafeArea())
        .scrollContentBackground(.hidden)
        .sheet(isPresented: $showAddFriendSheet) {
            AddFriendSheet(
                ownPlayerId: ownPlayerId,
                friendIds: Set(vm.friends.map(\.id)),
                pendingIds: vm.pendingOutgoingToPlayerIds,
                query: addFriendQuery,
                onDidSendRequest: {
                    Task { await vm.loadAll(ownPlayerId: ownPlayerId, coordinate: currentCoordinate, radiusMeters: radiusMeters) }
                }
            )
            .presentationDetents([.medium, .large])
        }
        .task {
            await vm.loadAll(
                ownPlayerId: ownPlayerId,
                coordinate: currentCoordinate,
                radiusMeters: radiusMeters
            )
        }
        .task {
            // Lightweight polling while the view is visible.
            // This makes the sender see accept/remove changes without tapping "Neu laden".
            while !Task.isCancelled {
                await vm.loadAll(
                    ownPlayerId: ownPlayerId,
                    coordinate: currentCoordinate,
                    radiusMeters: radiusMeters
                )
                try? await Task.sleep(nanoseconds: 30_000_000_000) // 30s
            }
        }
        .task {
            // Poll incoming requests frequently so both app variants receive requests reliably.
            while !Task.isCancelled {
                await vm.pollIncomingOnce(playerId: ownPlayerId)
                try? await Task.sleep(nanoseconds: 5_000_000_000) // 5s
            }
        }
        .onChange(of: vm.incomingSignal) { _, _ in
            guard let req = vm.incomingRequest else { return }
            // Das offene Popup nie austauschen: Ein Tipp gälte sonst plötzlich jemand anderem
            guard incoming == nil else { hasMoreIncoming = true; return }

            Task {
                let name = (try? await playerService.loadPlayerById(id: req.fromPlayerId))?.name ?? req.fromPlayerId
                guard incoming == nil else { hasMoreIncoming = true; return }
                let request = IncomingRequest(id: req.id, fromName: name)
                if showAddFriendSheet { pendingIncoming = request } else { incoming = request }
            }
        }
        .onChange(of: showAddFriendSheet) { _, isPresented in
            if !isPresented, let request = pendingIncoming {
                pendingIncoming = nil
                incoming = request
            }
        }
        .sheet(item: $incoming, onDismiss: {
            guard hasMoreIncoming else { return }
            hasMoreIncoming = false
            vm.forgetIncoming()
            Task { await vm.refreshIfPossible() }
        }) { request in
            IncomingFriendRequestSheet(fromName: request.fromName) { accept in
                guard await vm.answerIncoming(requestId: request.id, accept: accept) else { return false }
                hasMoreIncoming = true // nach dem Schließen neu laden und die nächste Anfrage zeigen
                incoming = nil
                return true
            }
            .presentationDetents([.height(250)])
        }
        .sheet(item: $openedGift) { gift in
            GiftOpenedSheet(senderName: gift.senderName, sticker: gift.sticker, chosen: gift.chosen)
                .presentationDetents([.height(gift.sticker == nil ? 300 : 440)])
        }
        .overlay(friendBattleOverlay)
    }

    private func reload() {
        Task { await vm.loadAll(ownPlayerId: ownPlayerId, coordinate: currentCoordinate, radiusMeters: radiusMeters) }
    }

    /// Standort verboten → in die Einstellungen; sonst wird er nur noch gesucht.
    @ViewBuilder
    private var noLocationState: some View {
        if [.denied, .restricted].contains(CLLocationManager().authorizationStatus) {
            GameEmptyState(
                title: String(localized: "Standort ist aus"),
                text: String(localized: "Standort aktivieren, um Spieler in der Nähe zu sehen."),
                actions: [.init(title: String(localized: "Einstellungen öffnen"), icon: "location.fill", quiet: true) {
                    if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                }]
            )
        } else {
            Label("Dein Standort wird noch gesucht …", systemImage: "location")
                .gameFont(.small, .medium)
                .foregroundColor(GameStyle.secondaryText)
        }
    }

    private var filteredFriends: [PlayerDTO] {
        let normalizedQuery = appliedSearch.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !normalizedQuery.isEmpty else { return vm.friends }
        return vm.friends.filter {
            $0.name.localizedCaseInsensitiveContains(normalizedQuery) ||
            $0.id.localizedCaseInsensitiveContains(normalizedQuery)
        }
    }

    private var friendBattleOverlay: some View {
        Group {
            if let friend = selectedBattleFriend, let socket {
                ZStack {
                    Color.black.opacity(0.4)
                        .ignoresSafeArea()
                        .onTapGesture {
                            selectedBattleFriend = nil
                        }

                    ChallengeDialogView(
                        otherPlayerId: friend.id,
                        otherPlayerName: friend.name,
                        ownPlayerId: ownPlayerId,
                        allChallenges: allChallenges,
                        socket: socket,
                        onSent: onBattleSent
                    ) {
                        selectedBattleFriend = nil
                    }
                }
                .transition(.scale)
            }
        }
    }

    private func distanceToFriend(_ friend: PlayerDTO) -> Double? {
        guard let currentCoordinate, let lat = friend.latitude, let lon = friend.longitude else { return nil }
        let friendLocation = CLLocation(latitude: lat, longitude: lon)
        let ownLocation = CLLocation(latitude: currentCoordinate.latitude, longitude: currentCoordinate.longitude)
        return ownLocation.distance(from: friendLocation)
    }

    private func isNearbyForBattle(_ distanceMeters: Double?) -> Bool {
        guard let distanceMeters else { return false }
        return distanceMeters <= radiusMeters
    }

    private func distanceLabel(for distanceMeters: Double?) -> String {
        guard let distanceMeters else { return String(localized: "Standort unbekannt") }
        if distanceMeters <= radiusMeters {
            return String(localized: "In deiner Nähe")
        }
        if distanceMeters > 2_000 {
            return String(localized: "Über 2 km entfernt")
        }
        if distanceMeters >= 1_000 {
            return String(localized: "\(String(format: "%.1f", distanceMeters / 1_000)) km entfernt")
        }
        return String(localized: "\(Int(distanceMeters.rounded())) m entfernt")
    }

    private func giftSenderName(for gift: FriendGiftDTO) -> String {
        vm.friends.first(where: { $0.id == gift.fromPlayerId })?.name ?? String(localized: "Ein Freund")
    }
}

/// Freunde per Name, QR oder AirDrop hinzufügen. Auch aus Rangliste und Sticker-Bereich erreichbar.
struct AddFriendSheet: View {
    let ownPlayerId: String
    var friendIds: Set<String> = []
    var pendingIds: Set<String> = []
    let onDidSendRequest: () -> Void

    @State private var query: String
    @State private var results: [PlayerDTO] = []
    @State private var searching = false
    @State private var sentIds: Set<String> = []
    @State private var searchError: String? = nil

    @Environment(\.dismiss) private var dismiss
    @State private var showQR: Bool = false
    @State private var showScanner: Bool = false
    @State private var showInviteImporter: Bool = false
    @State private var isImportingInvite: Bool = false
    @State private var shareInviteFile: ShareInviteFile? = nil
    @State private var importError: String? = nil
    @State private var shareError: String? = nil

    private let friendsService = FriendsService()

    init(ownPlayerId: String, friendIds: Set<String> = [], pendingIds: Set<String> = [],
         query: String = "", onDidSendRequest: @escaping () -> Void = {}) {
        self.ownPlayerId = ownPlayerId
        self.friendIds = friendIds
        self.pendingIds = pendingIds
        self.onDidSendRequest = onDidSendRequest
        _query = State(initialValue: query)
    }

    var body: some View {
        VStack(spacing: 0) {
            GameHeader(String(localized: "Hinzufügen").uppercased(), onClose: { dismiss() })
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    searchSection
                    inviteSection
                }
                .padding(.horizontal, 16)
                .padding(.top, 6)
                .padding(.bottom, 24)
            }
            .scrollDismissesKeyboard(.interactively)
        }
        .background(GameStyle.background.ignoresSafeArea())
        .tint(.challengrYellow)
        .environment(\.colorScheme, .dark)
        // kurz warten, bis man fertig getippt hat – nicht bei jedem Buchstaben fragen
        .task(id: query) {
            let q = query.trimmingCharacters(in: .whitespaces)
            guard q.count >= 2 else { results = []; searchError = nil; return }
            try? await Task.sleep(for: .milliseconds(300))
            guard !Task.isCancelled else { return }
            searching = true
            defer { searching = false }
            do {
                let found = try await friendsService.searchPlayers(query: q)
                guard !Task.isCancelled else { return }
                results = found
                searchError = nil
            } catch {
                if !Task.isCancelled { searchError = String(localized: "Suche gerade nicht möglich.") }
            }
        }
        .sheet(item: $shareInviteFile) { shareFile in
            ShareSheet(activityItems: [shareFile.url])
        }
        .fileImporter(
            isPresented: $showInviteImporter,
            allowedContentTypes: [.challengrFriendInvite, .data, .plainText]
        ) { result in
            importInvite(from: result)
        }
        .alert("Teilen fehlgeschlagen", isPresented: Binding(
            get: { shareError != nil },
            set: { if !$0 { shareError = nil } }
        )) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(shareError ?? "")
        }
        .alert("Import fehlgeschlagen", isPresented: Binding(
            get: { importError != nil },
            set: { if !$0 { importError = nil } }
        )) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(importError ?? "")
        }
        .sheet(isPresented: $showQR) {
            FriendInviteQRView(ownPlayerId: ownPlayerId)
        }
        .sheet(isPresented: $showScanner) {
            FriendInviteScannerView(ownPlayerId: ownPlayerId) {
                onDidSendRequest()
                dismiss()
            }
        }
    }

    private var searchSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            GameSectionHeader(title: String(localized: "Per Namen suchen"))
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .foregroundStyle(GameStyle.secondaryText)
                    .accessibilityHidden(true)
                TextField("Name eingeben", text: $query,
                          prompt: Text("Name eingeben").foregroundStyle(GameStyle.secondaryText))
                    .gameFont(.body, .medium)
                    .foregroundStyle(.white)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .submitLabel(.search)
                if searching { ProgressView().tint(.white) }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 11)
            .frame(minHeight: 44)
            .background(Capsule().fill(GameStyle.panelFill))
            .overlay(Capsule().stroke(GameStyle.panelStroke, lineWidth: 1))

            ForEach(results) { player in
                searchRow(player)
            }
            if let searchError {
                Text(searchError).gameFont(.small, .bold).foregroundStyle(Color.challengrYellow)
            } else if !searching && results.isEmpty && query.trimmingCharacters(in: .whitespaces).count >= 2 {
                GameFootnote(String(localized: "Niemand mit diesem Namen gefunden."))
            }
        }
    }

    private var inviteSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            GameSectionHeader(title: String(localized: "Oder per Einladung"))
            // Der schnellste Weg, wenn man nebeneinander steht
            HStack(spacing: 10) {
                inviteTile(icon: "qrcode", title: String(localized: "QR anzeigen")) { showQR = true }
                inviteTile(icon: "camera.viewfinder", title: String(localized: "QR scannen")) { showScanner = true }
            }
            .fixedSize(horizontal: false, vertical: true)

            GameRowGroup(footer: String(localized: "Du kannst eine Einladung als QR zeigen, per AirDrop teilen oder den QR von jemand anderem scannen. Wenn AirDrop nur eine Datei lädt, öffne sie hier.")) {
                Button { prepareShareInvite() } label: {
                    GameRowLabel(icon: "square.and.arrow.up", title: String(localized: "Per AirDrop teilen"), chevron: true)
                }
                .buttonStyle(GameRowButtonStyle())

                GameRowDivider()

                Button { showInviteImporter = true } label: {
                    GameRowLabel(icon: "square.and.arrow.down", title: String(localized: "AirDrop-Datei öffnen"), chevron: true)
                }
                .buttonStyle(GameRowButtonStyle())
                .disabled(isImportingInvite)
            }
        }
    }

    private func inviteTile(icon: String, title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 8) {
                Image(systemName: icon)
                    .gameFont(.hero, .bold)
                    .foregroundStyle(Color.challengrYellow)
                    .accessibilityHidden(true)
                Text(title)
                    .gameFont(.body, .black)
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.center)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .gamePanel(padding: 14, cornerRadius: GameRadius.medium)
            .contentShape(Rectangle())
        }
        .buttonStyle(GameTileStyle())
    }

    @ViewBuilder
    private func searchRow(_ player: PlayerDTO) -> some View {
        HStack(spacing: 12) {
            CharacterBadge(character: GameCharacter.from(serverId: player.character) ?? .opponent, size: 42)
            VStack(alignment: .leading, spacing: 2) {
                Text(player.name).gameFont(.body, .black).foregroundStyle(.white).lineLimit(1)
                Text("\(player.rankName) · \(player.trophies ?? 0) Trophäen")
                    .gameFont(.small, .medium)
                    .foregroundColor(GameStyle.secondaryText)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
            Spacer()
            if friendIds.contains(player.id) {
                Label("Freund", systemImage: "checkmark").gameFont(.small, .bold).foregroundColor(GameStyle.secondaryText)
            } else if sentIds.contains(player.id) || pendingIds.contains(player.id) {
                Label("Gesendet", systemImage: "checkmark").gameFont(.small, .bold).foregroundColor(.challengrGreen)
            } else {
                GamePillButton(icon: "person.badge.plus") {
                    Task {
                        do {
                            try await friendsService.sendFriendRequest(from: ownPlayerId, to: player.id)
                            sentIds.insert(player.id)
                            SoundManager.shared.play(.tap)
                            onDidSendRequest()
                        } catch {
                            searchError = String(localized: "Anfrage an \(player.name) ging nicht.")
                        }
                    }
                }
                .accessibilityLabel("\(player.name) als Freund hinzufügen")
            }
        }
        .gamePanel(padding: 12, cornerRadius: GameRadius.medium)
    }

    private func prepareShareInvite() {
        do {
            shareError = nil
            shareInviteFile = ShareInviteFile(url: try FriendInviteTransfer.makeTemporaryInviteFile(fromPlayerId: ownPlayerId))
        } catch {
            shareError = String(localized: "Die AirDrop-Einladung konnte nicht erstellt werden.")
        }
    }

    private func importInvite(from result: Result<URL, Error>) {
        guard !isImportingInvite else { return }

        switch result {
        case .success(let url):
            isImportingInvite = true
            importError = nil

            Task {
                do {
                    let fromPlayerId = try FriendInvitePayload.parseIncomingURL(url)

                    guard fromPlayerId != ownPlayerId else {
                        await MainActor.run {
                            isImportingInvite = false
                            importError = String(localized: "Das ist deine eigene Einladung.")
                        }
                        return
                    }

                    try await friendsService.sendFriendRequest(from: ownPlayerId, to: fromPlayerId)

                    await MainActor.run {
                        isImportingInvite = false
                        onDidSendRequest()
                        dismiss()
                    }
                } catch {
                    await MainActor.run {
                        isImportingInvite = false
                        importError = (error as? LocalizedError)?.errorDescription ?? String(localized: "Die Einladung konnte nicht importiert werden.")
                    }
                }
            }
        case .failure:
            importError = String(localized: "Die Einladung konnte nicht geöffnet werden.")
        }
    }

    private struct ShareInviteFile: Identifiable {
        let id = UUID()
        let url: URL
    }
}

private struct FriendRow: View {
    let player: PlayerDTO
    let distanceText: String
    let isNearby: Bool
    let showsBattleAction: Bool
    let onBattle: () -> Void
    let onSendGift: () -> Void
    let onRemove: () -> Void

    @State private var confirmRemove = false

    var body: some View {
        HStack(spacing: 12) {
            NavigationLink {
                FriendProfileView(friend: player)
            } label: {
                HStack(spacing: 12) {
                    CharacterBadge(character: GameCharacter.from(serverId: player.character) ?? .opponent,
                                   ringColor: isNearby ? .challengrGreen : .challengrYellow)

                    VStack(alignment: .leading, spacing: 3) {
                        Text(player.name)
                            .gameFont(.headline, .black)
                            .foregroundColor(.white)
                            .lineLimit(1)
                        Text("\(player.rankName) · \(player.trophies ?? 0) 🏆")
                            .gameFont(.small, .semibold)
                            .foregroundColor(GameStyle.secondaryText)
                        Label(distanceText, systemImage: isNearby ? "location.fill" : "location")
                            .gameFont(.caption, .bold)
                            .foregroundColor(isNearby ? .challengrGreen : GameStyle.secondaryText)
                    }
                    Spacer(minLength: 0)
                }
            }
            .buttonStyle(.plain)

            if showsBattleAction {
                GamePillButton(icon: "bolt.fill", color: .challengrGreen, action: onBattle)
                    .accessibilityLabel("\(player.name) herausfordern")
            }
            if FriendGifts.isEnabled {
                GamePillButton(icon: "gift.fill", color: .challengrRed, action: onSendGift)
                    .accessibilityLabel("Geschenk an \(player.name)")
            }
        }
        .gamePanel(padding: 12, cornerRadius: GameRadius.medium, highlight: isNearby ? .challengrGreen : nil)
        .contextMenu {
            Button(role: .destructive) { confirmRemove = true } label: {
                Label("Freund entfernen", systemImage: "person.fill.xmark")
            }
        }
        .confirmationDialog("\(player.name) als Freund entfernen?", isPresented: $confirmRemove, titleVisibility: .visible) {
            Button("Entfernen", role: .destructive, action: onRemove)
            Button("Abbrechen", role: .cancel) {}
        }
    }
}

private struct IncomingFriendRequestSheet: View {
    let fromName: String
    /// true = annehmen; meldet zurück, ob es geklappt hat
    let onAnswer: (Bool) async -> Bool

    @State private var isSending = false
    @State private var failed = false

    private func answer(_ accept: Bool) {
        guard !isSending else { return }
        isSending = true
        failed = false
        Task {
            failed = await !onAnswer(accept)
            isSending = false
        }
    }

    var body: some View {
        VStack(spacing: 16) {
            HStack(spacing: 12) {
                Image(systemName: "person.crop.circle.badge.plus")
                    .gameFont(.hero, .bold)
                    .foregroundColor(.challengrYellow)
                    .frame(width: 52, height: 52)
                    .background(Circle().fill(GameStyle.panelFill))

                VStack(alignment: .leading, spacing: 2) {
                    Text("FREUNDSCHAFTSANFRAGE")
                        .gameFont(.caption, .black)
                        .tracking(1.2)
                        .foregroundColor(GameStyle.secondaryText)
                    Text(fromName)
                        .gameFont(.screenTitle, .black)
                        .foregroundColor(.white)
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                }
                Spacer()
            }
            .padding(.horizontal, 20)
            .padding(.top, 24)

            // Annehmen grün und rechts (wie überall im Spiel), Ablehnen neutral – nicht aus Versehen ablehnen
            HStack(spacing: 12) {
                GamePrimaryButton(title: String(localized: "Ablehnen"), icon: "xmark", color: .white.opacity(0.4), quiet: true) { answer(false) }

                GamePrimaryButton(title: String(localized: "Annehmen"), icon: "checkmark", color: .challengrGreen) { answer(true) }
            }
            .padding(.horizontal, 20)
            .disabled(isSending)
            .opacity(isSending ? 0.6 : 1)

            if failed {
                Text("Das hat nicht geklappt. Versuch es nochmal.")
                    .gameFont(.small, .bold)
                    .foregroundStyle(.white)
            }

            Spacer(minLength: 8)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(GameStyle.background.ignoresSafeArea())
        .presentationDragIndicator(.visible)
    }
}

/// Geschenke an Freunde: eins pro Freund und Tag, drin ist ein zufälliger Sticker für die Sammlung.
enum FriendGifts {
    static let isEnabled = true
}

private struct NearbyPlayerRow: View {
    let player: PlayerDTO
    let isPending: Bool
    let onRequest: () -> Void

    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        HStack(spacing: 12) {
            CharacterBadge(character: GameCharacter.from(serverId: player.character) ?? .opponent,
                           ringColor: .white.opacity(0.5), size: 46)
            VStack(alignment: .leading, spacing: 3) {
                Text(player.name)
                    .gameFont(.body, .black)
                    .foregroundColor(.white)
                    .lineLimit(1)
                Text("\(player.rankName) · \(player.trophies ?? 0) 🏆")
                    .gameFont(.small, .semibold)
                    .foregroundColor(GameStyle.secondaryText)
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
            Spacer()
            if isPending {
                Label("Gesendet", systemImage: "checkmark")
                    .gameFont(.small, .black)
                    .foregroundColor(GameStyle.secondaryText)
            } else {
                // Große Schrift: nur das Symbol, sonst wird aus dem Text „ANFRA…“
                GamePillButton(icon: "person.badge.plus", title: typeSize > .xLarge ? nil : String(localized: "Anfragen"), action: onRequest)
                    .accessibilityLabel("Anfragen")
            }
        }
        .gamePanel(padding: 12, cornerRadius: GameRadius.medium)
    }
}
