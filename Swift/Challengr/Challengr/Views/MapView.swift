// MARK: - Imports (Importe)

import SwiftUI
import MapKit
import CoreLocation
import CoreLocationUI
import Combine
import UIKit

extension Color {
    static let challengrRed     = Color(red: 0.73, green: 0.12, blue: 0.20)   // #BA1F33
    static let challengrDark    = Color(red: 0.12, green: 0.00, blue: 0.05)   // #1E000E
    static let challengrSurface = Color(red: 0.98, green: 0.98, blue: 0.98)   // #F9F9F9

    /// Schrift direkt auf dem System-Hintergrund: hell = Challengr-Dunkel, dunkel = Weiß.
    /// (Auf den festen, hellen Spielkarten bleibt es beim festen challengrDark.)
    static let challengrInk = Color(uiColor: UIColor { traits in
        traits.userInterfaceStyle == .dark
            ? .white
            : UIColor(red: 0.12, green: 0.00, blue: 0.05, alpha: 1)
    })

    /// Markenrot, im Dark Mode etwas heller für genug Kontrast auf dunklem Grund.
    static let challengrRedInk = Color(uiColor: UIColor { traits in
        traits.userInterfaceStyle == .dark
            ? UIColor(red: 1.00, green: 0.36, blue: 0.43, alpha: 1)
            : UIColor(red: 0.73, green: 0.12, blue: 0.20, alpha: 1)
    })
}

// MARK: - Models (Modelle)

/// Simple model to represent a player as a map annotation.
struct PlayerAnnotation: Identifiable {
    /// Stabil pro Spieler, damit Pins beim Aktualisieren nicht neu entstehen (Bewegung wird animiert).
    var id: String { playerId }
    let playerId: String
    let coordinate: CLLocationCoordinate2D
    let title: String
    let rankName: String
    /// Gewählte Figur des Spielers (nil = unbekannt, z.B. alte App-Version).
    var character: GameCharacter? = nil
    /// Volles Sticker-Album → goldener Ring
    var goldFrame = false
    /// Trägt das Kopfgeld → leuchtet rot
    var bounty = false
    /// Stufe der Figur (Aura)
    var level = 1
}

enum ActiveFullScreen {
    case none
    case battle
    case voting
    case win
    case lose
}

enum ActiveOverlay {
    case none
    case resultPending   // 2–3 Sekunden nach Voting/Surrender
}




struct MapView: View {
    
    // MARK: - State & Services + Helpers (State & Services + Helfer)
    
    /// Helper that provides the current user location
    @StateObject private var locationHelper: LocationHelper
    
    /// Services to load from the backend
    private let playerService = PlayerLocationService()
    private let challengesService = ChallengesService()

    /// static player id
    let ownPlayerId: String

    /// Auth is needed for Settings/Logout. Optional for preview/default init.
    private let auth: KeycloakAuthService?
    

    @State private var allChallenges: [ChallengeDTO] = []
    /// Newest battle-requested id per direction; older async resolves must not overwrite it.
    /// (Separate for incoming/outgoing – after a reconnect the server re-sends both.)
    @State private var latestIncomingRequestId: Int64? = nil
    @State private var latestOutgoingRequestId: Int64? = nil

    /// WebSocket
    @StateObject private var socket: GameSocketService

    /// Incoming friend requests (Banner + Badge), live via WebSocket.
    @StateObject private var friendsInbox = FriendsInboxStore()
    @Environment(\.scenePhase) private var scenePhase

    // Lebendige Karte: Emoji-Blasen über Spielern und "neu in der Nähe"-Hinweise
    /// Echte Emotes anderer Spieler auf der Karte (playerId → Emoji/Sticker)
    @State private var pinBubbles: [String: EmoteEvent] = [:]
    /// Eigenes zuletzt gesendetes Emote (Karte)
    @State private var ownMapEmote: EmoteEvent? = nil
    /// Emotes im laufenden Battle
    @State private var ownBattleEmote: EmoteEvent? = nil
    @State private var opponentBattleEmote: EmoteEvent? = nil

    // Hotspots (z.B. die Schule): täglicher Check-in mit Bonus
    @State private var hotspots: [HotspotDTO] = []
    @State private var selectedHotspotId: String? = nil
    @State private var isCheckingIn = false
    @State private var announcedHotspotIds: Set<String> = []
    @State private var lastHotspotLoad: Date? = nil
    @State private var lastHotspotLoadAt: CLLocationCoordinate2D? = nil
    @State private var knownNearbyIds: [String]? = nil
    /// Figur des Gegners im laufenden Battle
    @State private var battleOpponentCharacter: GameCharacter? = nil
    /// Modus des laufenden Battles (Liga Wissen → Quiz-Show, Friendly → Geschafft ohne Voting)
    @State private var battleMode: BattleMode = .friendly
    /// Friendly: selbst "Geschafft" gemeldet bzw. der Gegner hat es geschafft
    @State private var friendlyWaiting = false
    @State private var opponentFinished = false
    /// Quiz-Show lebt hier, damit keine Frage verloren geht, bevor der Screen offen ist
    @StateObject private var quizModel: QuizShowModel

    /// Short info banner at the top of the map (z.B. "Anfrage abgelaufen").
    /// Hinweis oben auf der Karte; mit `action` lässt er sich antippen (z. B. neue Figur → Figurenwahl)
    @State private var mapBanner: (icon: String, text: String, action: (() -> Void)?)? = nil
    @State private var chipsBottom: CGFloat = 120
    @State private var mapBannerHideTask: Task<Void, Never>? = nil
    
    /// Information about an incoming challenge from another player.
    @State private var incomingChallenge: (
        battleId: Int64,
        fromId: String,
        challengeId: Int64,
        name: String,
        category: String
    )? = nil
    
    @State private var outgoingBattleInfo: (
        battleId: Int64,
        opponentId: String,
        challengeName: String,
        category: String
    )? = nil


    /// Battle Infos and Settings.
    @State private var currentBattleId: Int64? = nil
    @State private var activeBattleInfo: (challengeName: String,
                                          category: String,
                                          playerA: String,
                                          playerB: String,
                                          opponentId: String)? = nil
    @State private var activeFullScreen: ActiveFullScreen = .none
    @State private var resultData: BattleResultData? = nil
    /// Revanche im Ergebnis-Bildschirm: gesendet, aber noch ohne Antwort vom Server / letzte Absage
    @State private var rematchSent = false
    @State private var rematchNotice: RematchNotice? = nil

    /// Static ownPlayerName & coordinates
    /// Eigenes Kopfgeld (man wird gejagt)
    @State private var ownHasBounty = false
    /// Stufe der eigenen Figur (Aura auf der Karte)
    @State private var ownCharacterLevel = 1
    /// Meistgespielter Gegner mit Bilanz (nil = noch keiner)
    @State private var nemesis: Nemesis?
    /// Läuft gerade eine Chaos-Stunde?
    @State private var chaos: ChaosStatus = .off
    @State private var ownPlayerName: String
    @State private var ownCoordinate: CLLocationCoordinate2D? = nil
    
    @State private var ownRankName: String = "-"
    @State private var ownDailyStreak: Int = 0
    @State private var ownTotalChallenges: Int = 0
    @State private var ownWonChallenges: Int = 0
    @State private var ownPoints: Int = 0
    /// Liga-Trophäen (Quiz-Show und Real-Life gemeinsam)
    @State private var ownTrophies: Int? = nil
    @State private var battleHistory: [BattleHistoryDTO] = []
    @State private var profileStatusText: String? = nil
    @State private var profileBadges: [String] = []
    
    @State private var showProfile = false
    @State private var showShop = false
    /// Wohin es nach dem Schließen des Shops geht (Aufgaben oder Sticker), zwei Fenster zugleich gehen nicht
    @State private var afterShop: (() -> Void)? = nil
    @State private var afterProfile: (() -> Void)? = nil
    @State private var currentTargetCoordinate: CLLocationCoordinate2D? = nil

    
    @State private var lastKnowledgeQuestion: (battleId: Int64, text: String, choices: [String], timeLimit: Int?)?


    /// Fallback (Default Map: Vienna)
    private let startCoordinate = CLLocationCoordinate2D(latitude: 48.2082, longitude: 16.3738)

    @available(*, unavailable, message: "Use MapView(ownPlayerId:ownPlayerName:auth:) so each device connects with its real Keycloak playerId.")
    init() {
        fatalError("Unavailable")
    }

    init(ownPlayerId: Int64, ownPlayerName: String, auth: KeycloakAuthService) {
        let resolvedPlayerName = ownPlayerName.isEmpty ? "Player" : ownPlayerName
        let resolvedPlayerId = String(ownPlayerId)

        self.ownPlayerId = resolvedPlayerId
        self.auth = auth
        _ownPlayerName = State(initialValue: resolvedPlayerName)
        _locationHelper = StateObject(wrappedValue: LocationHelper(playerId: resolvedPlayerId, playerName: resolvedPlayerName))
        _socket = StateObject(wrappedValue: GameSocketService(playerId: resolvedPlayerId))
        _quizModel = StateObject(wrappedValue: QuizShowModel(ownPlayerId: resolvedPlayerId))
    }

    init(ownPlayerId: String, ownPlayerName: String, auth: KeycloakAuthService) {
        let resolvedPlayerName = ownPlayerName.isEmpty ? "Player" : ownPlayerName

        self.ownPlayerId = ownPlayerId
        self.auth = auth
        _ownPlayerName = State(initialValue: resolvedPlayerName)
        _locationHelper = StateObject(wrappedValue: LocationHelper(playerId: ownPlayerId, playerName: resolvedPlayerName))
        _socket = StateObject(wrappedValue: GameSocketService(playerId: ownPlayerId))
        _quizModel = StateObject(wrappedValue: QuizShowModel(ownPlayerId: ownPlayerId))
    }

    
    /// Current map camera position and Zoom
    @State private var position: MapCameraPosition = .camera(
        MapCamera(
            centerCoordinate: CLLocationCoordinate2D(latitude: 48.2082, longitude: 16.3738),
            distance: 1000,
            heading: 0,
            pitch: MapView.mapPitch
        )
    )

    /// Karte schräg von der Seite (isometrisch wirkend) statt direkt von oben.
    static let mapPitch: Double = 55
    
    @State private var myVote: String? = nil
    @State private var opponentVote: String? = nil

    @State private var activeOverlay: ActiveOverlay = .none
    @State private var hasCenteredOnUser = false
    @State private var currentZoomDistance: CLLocationDistance = 1000
    @State private var isProgrammaticCameraUpdate = false
    @State private var isFollowingUser = true
    @State private var hasCapturedInitialZoom = false

    let minDistance: CLLocationDistance = 200
    let maxDistance: CLLocationDistance = 2500

    /// Uhrzeit für den Himmel (jede Minute neu)
    @State private var skyClock = SkyCycle.now()
    private var sky: SkyState {
        SkyCycle.sky(at: skyClock, coordinate: ownCoordinate ?? CLLocationCoordinate2D(latitude: 48.268, longitude: 14.251))
    }

    /// Drehen mit einem Finger (wie Pokémon GO): Kamera beim Start, zuletzt gesehener Winkel des Fingers
    /// um die Kartenmitte und wie weit seitdem gedreht wurde
    @State private var dragStartCamera: MapCamera?
    @State private var dragLastAngle: Double?
    @State private var dragTurned: Double = 0
    /// Zwei Finger (Zoomen/Drehen von MapKit) – dann dreht das Wischen nicht mit
    @State private var twoFingerGesture = false
    @State private var mapSize: CGSize = .zero

    /// Wo zuletzt auf die Karte getippt wurde – kurze Welle als Rückmeldung.
    @State private var mapTaps: [MapTapMark] = []

    
    /// All players that should be displayed
    @State private var annotations: [PlayerAnnotation] = []
    /// Alle Spieler in der Nähe laut Server (auf der Karte stehen höchstens die 30 nächsten)
    @State private var nearbyTotal = 0

    /// Rank name -> rank color, used to tint player pins on the map.
    @State private var rankColorsByName: [String: Color] = [:]
    private let rankService = RankService()
    
    /// Challenge Infos Window
    @State private var showChallengeView = false
    @State private var showTrophyRoad = false
    @State private var showMainMenu = false
    @State private var showCharacterEditor = false
    @State private var showQuests = false
    /// Cartoon-Karte (Einstellungen → Karte); fällt bei Ladefehlern für diese Sitzung auf die Apple-Karte zurück
    @AppStorage(ToonMapSettings.key) private var useToonMap = ToonMapSettings.defaultOn
    @State private var toonMapFailed = false
    /// Kamera beim Start einer Zwei-Finger-Geste auf der Cartoon-Karte
    @State private var toonGestureStart: MapCamera? = nil
    /// Ränge (für den roten Punkt am Trophäen-Chip) und zuletzt in der Trophy Road gesehener Stand
    @State private var allRanks: [TrophyRank] = []
    @State private var trophyRoadLastSeen: Int? = nil
    /// Abholbereite Belohnungen (Zahl am Aufgaben-Knopf)
    @State private var questClaimable = 0
    @State private var characterEditorHighlight: GameCharacter? = nil
    @State private var profileStartTab = 0
    @StateObject private var menuAvatarStore = AvatarCustomizationStore()

    /// Player Selected Infos
    @State private var selectedPlayer: PlayerAnnotation? = nil
    @State private var showPlayerPopup = false
    /// Freunde und gerade angefragte Spieler – für den Freund-Knopf im Spieler-Popup
    @State private var mapFriendIds: Set<String> = []
    @State private var requestedFriendIds: Set<String> = []
    /// Eigene Emote-Kurzwahl und für wen das Emote-Fenster offen ist
    @State private var emoteFavorites = EmoteFavorites.load()
    /// Gesammelte Sticker (jeder Versand verbraucht einen)
    @ObservedObject private var stickers = StickerCollection.shared
    @State private var emotePickerTarget: PlayerAnnotation? = nil
    /// Über den STICKER-Knopf geöffnet → die Auswahl startet bei den Stickern
    @State private var emotePickerStickers = false
    /// Sticker-Bereich (Menü → Sticker)
    @State private var showStickerHub = false
    /// Volle Flecken auf der Karte: Liste "Spieler hier"
    @State private var crowdChooser: MapSpots.Crowd? = nil
    /// Einmaliger Hinweis "Du hast Sticker!"
    @AppStorage("stickerHintShown") private var stickerHintShown = false
    /// Menü → Üben (gegen den Trainings-Dummy)
    @State private var showPractice = false
    /// Einmaliger Hinweis "Niemand in der Nähe? Üben"
    @AppStorage("practiceHintShown") private var practiceHintShown = false

    @State private var showNearbyText = true

    // Periodic refresh so newly appearing players are shown even if our own GPS
    // coordinate does not change (simulator often stays constant).
    @State private var nearbyRefreshTask: Task<Void, Never>? = nil

    // WebSocket-driven refresh (throttled/debounced) for truly live nearby updates.
    @State private var wsNearbyRefreshTask: Task<Void, Never>? = nil
    @State private var lastWsNearbyRefreshAt: Date? = nil

    
    /// Resolves a challenge text + category for a given ID (Challenge-Infos für ID)
    /// Resolves the challenge that the backend actually stored for a battle.
    /// Order: payload from backend -> local cache -> fetch by id (never guess).
    @MainActor
    private func resolveChallengeInfo(id: Int64, text: String?, category: String?) async -> (name: String, category: String) {
        let service = challengesService
        let resolved = await ChallengeResolver.resolve(
            id: id,
            text: text,
            category: category,
            cached: allChallenges,
            fetch: { try await service.loadChallenge(id: $0) }
        )
        if let fetched = resolved.fetched, !allChallenges.contains(where: { $0.id == fetched.id }) {
            allChallenges.append(fetched)
        }
        return (resolved.name, resolved.category)
    }


    /// Triggers a success haptic feedback (Haptisches Feedback)
    private func vibrate() {
        let generator = UINotificationFeedbackGenerator()
        generator.notificationOccurred(.success)
    }

    // MARK: - Body (UI-Aufbau)

    @State private var compassAngle: Angle = .zero
    @State private var lastMapCamera: MapCamera? = nil
    
    var body: some View {
        
        ZStack {
            // Map-Ebene
            mapLayer
                // Voller Schulhof: Figuren-Animationen sparsamer, damit die Karte flüssig bleibt
                .environment(\.mapCrowded, annotations.count > MapCrowd.threshold)
                // Tag/Nacht nach echtem Sonnenstand (nur Optik)
                .environment(\.colorScheme, sky.isDark ? .dark : .light)
                .environment(\.mapNight, ToonMapNight.glow(sky.night))

            // Die Cartoon-Karte zeichnet den Himmel selbst (unter den Figuren), bei MapKit geht nur darüber
            if !showsToonMap {
                SkyOverlay(sky: sky)
                    .environment(\.mapCrowded, annotations.count > MapCrowd.threshold)
                    .ignoresSafeArea()
            }

            VStack {
                HStack {
                    // LINKS: Capsule "Spieler in meiner Nähe" (ausklappbar). Eingeklappt steht die Zahl auf dem Symbol.
                    let nearbyCount = max(nearbyTotal, annotations.count)
                    Button {
                        SoundManager.shared.play(.tap)
                        withAnimation(.spring(response: 0.3, dampingFraction: 0.85)) { showNearbyText.toggle() }
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "person.2.fill")
                                .gameFont(.small, .bold)
                                .foregroundColor(.challengrDark)
                                .frame(width: 30, height: 30)
                                .background(Circle().fill(Color.challengrYellow))
                                .overlay(alignment: .topTrailing) {
                                    if !showNearbyText {
                                        Text("\(nearbyCount)")
                                            .gameFont(.caption, .black)
                                            .monospacedDigit()
                                            .foregroundColor(.white)
                                            .padding(.horizontal, 4)
                                            .frame(minWidth: 18, minHeight: 18)
                                            .background(Capsule().fill(Color.challengrDark))
                                            .overlay(Capsule().stroke(Color.white, lineWidth: 1.5))
                                            .fixedSize()
                                            .offset(x: 7, y: -7)
                                            .transition(.scale.combined(with: .opacity))
                                    }
                                }

                            if showNearbyText {
                                Text(nearbyCount == 0 ? String(localized: "Noch keine Spieler in deiner Nähe")
                                                      : String(localized: "\(nearbyCount) Spieler in meiner Nähe"))
                                    .gameFont(.small, .semibold)
                                    .foregroundColor(.challengrDark)
                                    .lineLimit(1)
                                    // Schmales iPhone: schrumpfen statt die ganze Karten-Oberfläche breiter zu machen
                                    .minimumScaleFactor(0.7)
                                    .fixedSize(horizontal: false, vertical: true)
                                    .transition(.move(edge: .leading).combined(with: .opacity))
                            }

                            // Pfeil zum Ein-/Ausklappen: dreht sich, statt das Symbol zu wechseln
                            Image(systemName: "chevron.right")
                                .gameFont(.caption, .black)
                                .foregroundColor(.challengrDark)
                                .rotationEffect(.degrees(showNearbyText ? 180 : 0))
                                .frame(width: 22, height: 22)
                                .background(Circle().fill(Color.challengrDark.opacity(0.08)))
                        }
                        .padding(.leading, 4)
                        .padding(.trailing, 6)
                        .padding(.vertical, 4)
                        .background(Capsule().fill(Color.white.opacity(0.92)))
                        .shadow(color: .black.opacity(0.18), radius: 5, x: 0, y: 3)
                    }
                    .buttonStyle(.plain)
                    .dynamicTypeSize(...DynamicTypeSize.xLarge)
                    .layoutPriority(1)
                    .accessibilityLabel(nearbyCount == 0 ? String(localized: "Noch keine Spieler in deiner Nähe")
                                                         : String(localized: "\(nearbyCount) Spieler in meiner Nähe"))

                    Spacer()

                    // RECHTS: nur der Kompass – Einstellungen und Shop sind im Haupt-Menü
                    VStack(spacing: 8) {
                        CompassView(angle: compassAngle) {
                            // position.camera ist leer, solange die Karte dem Standort folgt –
                            // deshalb die zuletzt gemeldete Kamera nehmen.
                            guard let cam = lastMapCamera ?? position.camera else { return }
                            SoundManager.shared.play(.tap)
                            withAnimation(.easeOut(duration: 0.35)) {
                                position = .camera(MapCamera(
                                    centerCoordinate: cam.centerCoordinate,
                                    distance: cam.distance,
                                    heading: 0,
                                    pitch: MapView.mapPitch
                                ))
                            }
                        }
                    }
                }
                .padding(.top, 28)
                .padding(.horizontal, 18)

                HStack(spacing: 8) {
                    trophiesChip
                    if chaos.active {
                        Button {
                            showMapBanner(icon: "bolt.fill", text: chaos.description.map(ServerText.localized) ?? String(localized: "Chaos-Stunde!"), seconds: 5)
                        } label: {
                            ChaosChip(status: chaos, now: skyClock)
                        }
                        .buttonStyle(.plain)
                        .transition(.scale.combined(with: .opacity))
                    }
                    Spacer()
                }
                .onGeometryChange(for: CGFloat.self) { $0.frame(in: .named("mapUI")).maxY } action: { chipsBottom = $0 }
                .padding(.top, 10)
                .padding(.horizontal, 18)

                Spacer()
            }


                    // 3) UNTERER BEREICH: Menü-Münze mittig, Profil rechts
                    profileButton
                    mainMenu
                }
        .overlay(playerPopupOverlay)
        .sheet(item: $emotePickerTarget) { player in
            EmotePickerSheet(favorites: $emoteFavorites, ownPlayerId: ownPlayerId,
                             startWithStickers: emotePickerStickers) { token in
                sendMapEmote(token, to: player)
            }
        }
        .sheet(item: $crowdChooser) { crowd in
            MapCrowdSheet(entries: crowdEntries(crowd)) { id in
                // erst das Blatt zu, dann das Popup des Spielers
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.35) {
                    guard let player = annotations.first(where: { $0.playerId == id }) else { return }
                    selectedPlayer = player
                    showPlayerPopup = true
                }
            }
        }
        .onChange(of: showPlayerPopup) { _, shown in
            if shown { Task { await loadMapFriends() } }
        }
        .overlay(hotspotPopupOverlay)
        .overlay(practiceOverlay)
        .overlay(incomingChallengeOverlay)
        .overlay(outgoingChallengeOverlay)
        .overlay(resultPendingOverlay)
        .overlay(alignment: .top) { mapBannerOverlay }
        .coordinateSpace(name: "mapUI")
        .sheet(isPresented: $showChallengeView) {
            challengeSheet
        }
        .sheet(isPresented: $showShop, onDismiss: {
            afterShop?()
            afterShop = nil
        }) {
            ShopView(
                ownPlayerId: ownPlayerId,
                initialPoints: ownPoints,
                onPointsChanged: { newPoints in
                    ownPoints = newPoints
                },
                onOpenQuests: { afterShop = { showQuests = true } },
                onOpenStickers: { afterShop = { showStickerHub = true } }
            )
        }
        .onChange(of: showShop) { isShown in
            if isShown {
                reloadOwnPlayerData()
            }
        }
        .sheet(isPresented: $showProfile, onDismiss: {
            afterProfile?()
            afterProfile = nil
        }) {
            ProfileContainerView(
                ownPlayerId: ownPlayerId,
                initialTab: profileStartTab,
                data: UserProfileData(
                    name: ownPlayerName,
                    avatarImageName: AvatarPresets.persistedAvatarImageName(),
                    rankName: ownRankName,
                    dailyStreak: ownDailyStreak,
                    totalChallenges: ownTotalChallenges,
                    wonChallenges: ownWonChallenges,
                    points: ownPoints,
                    trophies: ownTrophies
                ),
                battleHistory: battleHistory,
                profileStatusText: profileStatusText,
                profileBadges: profileBadges,
                rankColor: rankColor(for: ownRankName),
                allChallenges: allChallenges,
                socket: socket,
                currentCoordinate: ownCoordinate,
                auth: auth,
                // z.B. neuer Name aus den Einstellungen
                onSettingsClosed: { reloadOwnPlayerData() },
                onPractice: { afterProfile = { openPractice() } }
            )
        }
        .onChange(of: activeFullScreen) { _, screen in
            // Liegestütze, Kompass und Sprint gehen ohne Berührung; mit der automatischen Sperre bricht die Messung ab
            UIApplication.shared.isIdleTimerDisabled = screen == .battle
            if screen == .battle { closeSheets() }
        }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
        .onChange(of: currentBattleId) { _, battleId in
            guard let battleId else { return }
            battleMode = socket.modeByBattle[battleId] ?? .friendly
            friendlyWaiting = false
            opponentFinished = false
            if battleMode.isQuiz { quizModel.start(battleId: battleId) }
        }
        .onChange(of: showProfile) { isShown in
            if isShown {
                reloadOwnPlayerData()
            }
        }




        
        .fullScreenCover(isPresented: .constant(activeFullScreen != .none)) {
            // Debug: print active battle info so we can see which challenge name arrives
            if activeFullScreen == .battle {
                if let info = activeBattleInfo {
                    // Use an EmptyView with onAppear to perform side effects inside a ViewBuilder
                    EmptyView().onAppear {
                        print("DEBUG: activeBattleInfo category=\(info.category) name=\(info.challengeName)")
                    }
                } else {
                    EmptyView().onAppear {
                        print("DEBUG: activeFullScreen==.battle but activeBattleInfo is nil")
                    }
                }
            }

            switch activeFullScreen {
            case .battle:
                if let info = activeBattleInfo,
                   let battleId = currentBattleId {

                    if battleMode.isQuiz {
                        QuizShowView(
                            model: quizModel,
                            battleId: battleId,
                            ownName: ownPlayerName,
                            opponentName: info.playerB,
                            ownCharacter: GameCharacter.current,
                            opponentCharacter: battleOpponentCharacter ?? .opponent,
                            socket: socket,
                            onSurrendered: { activeFullScreen = .none; activeOverlay = .resultPending }
                        )
                    } else {
                    let screen = BattleScreen.forChallenge(category: info.category, name: info.challengeName)
                    // Erst erklären, was zu tun ist – dann die Challenge (startet sonst sofort)
                    ChallengeIntroGate(intro: ChallengeIntro.for(screen),
                                       duel: ChallengeDuel(ownName: ownPlayerName, ownCharacter: .current,
                                                           opponentName: info.playerB,
                                                           opponentCharacter: battleOpponentCharacter ?? .opponent)) {
                    switch screen {
                    case .knowledge:
                        KnowledgeBattleView(
                            battleId: battleId,
                            socket: socket,
                            initialQuestion: lastKnowledgeQuestion,
                            // Schließen = Aufgeben → Ergebnis kommt vom Server
                            onClose: { activeFullScreen = .none; activeOverlay = .resultPending }
                        )

                    case .checkInSpot:
                        if let target = currentTargetCoordinate {
                            CheckInSpotView(
                                battleId: battleId,
                                playerId: ownPlayerId,
                                playerName: ownPlayerName,
                                socket: socket,
                                targetCoordinate: target,
                                radius: 30,
                                // Schließen = Aufgeben → Ergebnis kommt vom Server
                                onClose: {
                                    activeFullScreen = .none
                                    activeOverlay = .resultPending
                                }
                            )
                        } else {
                            // Ohne Zielpunkt kein Check-In – aber auch kein "Geschafft"-Voting wie im
                            // normalen Battle: nur Aufgeben ist möglich.
                            ZStack {
                                Color.challengrDark.ignoresSafeArea()
                                VStack(spacing: 18) {
                                    Text("CHECK-IN-SPOT")
                                        .gameFont(.screenTitle, .black)
                                        .foregroundColor(.white)
                                    Text("Der Zielpunkt konnte nicht geladen werden.")
                                        .gameFont(.body, .medium)
                                        .foregroundColor(.white.opacity(0.8))
                                    ChallengeSurrenderButton(battleId: battleId, socket: socket) {
                                        activeFullScreen = .none
                                        activeOverlay = .resultPending
                                    }
                                }
                                .padding(24)
                            }
                        }

                    case .sprint:
                        SprintChallengeView(
                            battleId: battleId,
                            socket: socket,
                            locations: locationHelper.$userLocation.eraseToAnyPublisher(),
                            onClose: { activeFullScreen = .none }
                        )

                    case .loudness:
                        LoudnessChallengeView(
                            battleId: battleId,
                            playerId: ownPlayerId,
                            socket: socket,
                            onClose: { activeFullScreen = .none }
                        )

                    case .camera:
                        CameraChallengeView(
                            battleId: battleId,
                            socket: socket,
                            onClose: { activeFullScreen = .none }
                        )

                    case .compass:
                        CompassChallengeView(battleId: battleId, playerId: ownPlayerId, socket: socket, onClose: { activeFullScreen = .none; activeOverlay = .resultPending })

                    case .shake:
                        ShakeChallengeView(
                            battleId: battleId,
                            socket: socket,
                            onClose: { activeFullScreen = .none }
                        )

                    case .pushup:
                        PushupChallengeView(
                            battleId: battleId,
                            socket: socket,
                            onClose: { activeFullScreen = .none }
                        )

                    case .country:
                        CountryCompassView(battleId: battleId, socket: socket, position: ownCoordinate,
                                           onClose: { activeFullScreen = .none; activeOverlay = .resultPending })

                    case .reaction:
                        ReactionChallengeView(battleId: battleId, socket: socket, onClose: { activeFullScreen = .none })

                    case .timing:
                        TimingChallengeView(battleId: battleId, socket: socket, onClose: { activeFullScreen = .none })

                    case .generic:
                        genericBattleView(info: info)
                    }
                    }
                    .id(battleId)   // neues Battle = Erklärung wieder von vorne
                    }

                } else {
                    EmptyView()
                }





            case .win:
                if let data = resultData {
                    BattleResultView(data: data, ownPlayerName: ownPlayerName, ownWins: true,
                                     ownPlayerId: ownPlayerId, rematch: rematchOffer) {
                        activeFullScreen = .none   // zurück zur Map
                        Task { await syncCharacterAndUnlocks() }
                    }
                } else {
                    EmptyView()
                }


            case .lose:
                if let data = resultData {
                    BattleResultView(data: data, ownPlayerName: ownPlayerName, ownWins: false,
                                     ownPlayerId: ownPlayerId, rematch: rematchOffer) {
                        activeFullScreen = .none   // schließt das Fullscreen-Cover
                        Task { await syncCharacterAndUnlocks() }
                    }
                } else {
                    EmptyView()
                }
            case .voting:
                if let info = activeBattleInfo,
                   let battleId = currentBattleId {
                    BattleVotingView(
                        playerA: info.playerA,  // nur Name
                        playerB: info.playerB   // nur Name
                    ) { side in
                        // playerA = ich, playerB = Gegner
                        let winner = side.winner(
                            ownId: ownPlayerId, ownName: info.playerA,
                            opponentId: info.opponentId, opponentName: info.playerB
                        )
                        myVote = winner.name
                        socket.sendVote(
                            battleId: battleId,
                            winnerId: winner.id,
                            winnerName: winner.name
                        )
                        activeFullScreen = .none
                        activeOverlay = .resultPending
                    }
                } else {
                    EmptyView()
                }





            case .none:
                EmptyView()
            }
        }


    }


    
    // MARK: - Map & Controls
    
    /// Karte: Cartoon-Karte (MapLibre) oder Apple-Karte – Gesten, Kamera und Pins sind für beide gleich.
    private var mapLayer: some View {
        applyShared(Group {
            if showsToonMap {
                ToonMapView(camera: position.camera ?? lastMapCamera, pins: toonPins, circles: toonCircles,
                            sky: sky) { reason in
                    // Sicherheitsnetz: lädt die Cartoon-Karte nicht, sofort die Apple-Karte
                    print("Cartoon-Karte nicht verfügbar:", reason)
                    toonMapFailed = true
                }
            } else {
                appleMap
            }
        })
    }

    /// Cartoon-Karte an? (Einstellung, und nur solange sie lädt)
    private var showsToonMap: Bool { useToonMap && !toonMapFailed }

    /// Apple-Karte (MapKit) – Rückfall und Einstellung „Apple-Karte“.
    private var appleMap: some View {
        Map(
            position: $position,
            bounds: MapCameraBounds(
                minimumDistance: minDistance,
                maximumDistance: maxDistance
            ),
            // Drehen und Zoomen, aber kein Verschieben oder Kippen (bleibt immer 3D, nie Draufsicht)
            interactionModes: [.rotate, .zoom]
        ) {
            /// 200m radius around ownplayer
            if let ownCoordinate {
                // Reichweite im Challengr-Rot statt Apple-Blau
                MapCircle(center: ownCoordinate, radius: 200)
                    .foregroundStyle(Color.challengrRed.opacity(0.12))
                    .stroke(Color.challengrRed.opacity(0.75), style: StrokeStyle(lineWidth: 2.5, dash: [10, 6]))

                Annotation("Du", coordinate: ownCoordinate, anchor: .bottom) {
                    ownPin
                }
            }

            // Hotspots (Check-in-Punkte)
            ForEach(hotspots) { hotspot in
                MapCircle(center: hotspot.coordinate, radius: hotspot.radiusMeters)
                    .foregroundStyle(Color.challengrYellow.opacity(0.18))
                    .stroke(Color.challengrYellow.opacity(0.8), lineWidth: 2)
                Annotation(hotspot.name, coordinate: hotspot.coordinate, anchor: .bottom) {
                    hotspotPin(hotspot)
                }
            }

            // Spieler – auf vollen Flecken aufgefächert bzw. als Figur mit Zahl (MapSpots)
            let spots = spotLayout
            ForEach(annotations.filter { !spots.hidden.contains($0.playerId) }) { annotation in
                Annotation(annotation.title, coordinate: spots.positions[annotation.playerId] ?? annotation.coordinate,
                           anchor: .bottom) {
                    playerPin(annotation)
                }
            }
            ForEach(spots.crowds) { crowd in
                Annotation(String(localized: "\(crowd.playerIds.count) Spieler"), coordinate: crowd.coordinate, anchor: .bottom) {
                    crowdPin(crowd)
                }
            }
        }
        // Kein eingebauter MapKit-Kompass – wir haben einen eigenen
        .mapControls { }
        .mapStyle(
            .standard(
                elevation: .realistic,
                pointsOfInterest: .excludingAll,
                showsTraffic: false
            )
        )
        // Kompass während des Drehens laufend nachführen (nicht erst am Ende der Geste)
        .onMapCameraChange(frequency: .continuous) { ctx in
            compassAngle = .degrees(ctx.camera.heading)    // 0 = Norden
            lastMapCamera = ctx.camera
        }
        .onMapCameraChange { ctx in
                if !isProgrammaticCameraUpdate {
                    currentZoomDistance = ctx.camera.distance
                    if !hasCapturedInitialZoom {
                        hasCapturedInitialZoom = true
                    }
                    if let ownCoordinate {
                        let center = ctx.camera.centerCoordinate
                        let deltaLat = abs(center.latitude - ownCoordinate.latitude)
                        let deltaLon = abs(center.longitude - ownCoordinate.longitude)
                        // Zoomen verschiebt die Mitte (zum Finger hin) – zurück zum Spieler
                        if deltaLat > 0.00025 || deltaLon > 0.00025 {
                            recenter(on: ownCoordinate, keeping: ctx.camera)
                        }
                    }
                }
            }
    }

    /// Gesten, Lebenszyklus und Ereignisse – für beide Karten gleich.
    private func applyShared<Content: View>(_ content: Content) -> some View {
        content
        .simultaneousGesture(SpatialTapGesture().onEnded { showTapMark(at: $0.location) })
        // Ein Finger: Karte "greifen" und um die Mitte drehen (Verschieben ist ohnehin aus)
        .simultaneousGesture(
            DragGesture(minimumDistance: 12)
                .onChanged { value in handleOneFingerRotation(value) }
                .onEnded { _ in endOneFingerRotation() }
        )
        // Zwei Finger gehören MapKit (Zoomen und Drehen) – solange ruht das Wischen
        .simultaneousGesture(
            MagnifyGesture()
                .onChanged { value in
                    startTwoFingerGesture()
                    if showsToonMap { toonPinch(value.magnification) }
                }
                .onEnded { _ in twoFingerGesture = false; toonGestureStart = nil }
        )
        .simultaneousGesture(
            RotateGesture()
                .onChanged { value in
                    startTwoFingerGesture()
                    if showsToonMap { toonTwist(value.rotation) }
                }
                .onEnded { _ in twoFingerGesture = false; toonGestureStart = nil }
        )
        .onGeometryChange(for: CGSize.self) { $0.size } action: { mapSize = $0 }
        .overlay {
            ForEach(mapTaps) { MapTapRipple().position($0.location) }
                .allowsHitTesting(false)
        }
        .sensoryFeedback(.selection, trigger: mapTaps.count) { old, new in new > old }
        .tint(.challengrGreen)
        .accentColor(.challengrYellow)
        .ignoresSafeArea()
        .task {
            // Himmel jede Minute an den Sonnenstand anpassen, Chaos-Stunde jede Minute prüfen
            while !Task.isCancelled {
                await refreshChaos()
                try? await Task.sleep(for: .seconds(60))
                skyClock = SkyCycle.now()
            }
        }
        .onAppear {
            setupSocket()
            Task { await syncCharacterAndUnlocks() }
            Task { await loadHotspots() }
            Task { await refreshQuestBadge() }
            Task { await refreshNemesis() }
            Task { await showAnnouncementIfNew() }
            Task {
                await StickerCollection.shared.load()
                await StickerCollection.shared.refreshGifts(playerId: ownPlayerId)
                await showStickerHintIfNew()
                await showPracticeHintIfAlone()
            }
            trophyRoadLastSeen = TrophyRoadMemory.lastSeen(playerId: ownPlayerId)
            seedInitialZoom()
            friendsInbox.start(playerId: ownPlayerId)
            NotificationManager.shared.requestAuthorizationIfNeeded()

            // Start lightweight polling for nearby players.
            if nearbyRefreshTask == nil {
                nearbyRefreshTask = Task {
                    while !Task.isCancelled {
                        if let loc = ownCoordinate {
                            await refreshNearbyPlayers(at: loc)
                        }
                        try? await Task.sleep(nanoseconds: 4_000_000_000) // 4s
                    }
                }
            }
        }
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .background:
                // Keep the socket alive a bit so late challenges still arrive.
                NotificationManager.shared.beginBackgroundWindow()
            case .active:
                NotificationManager.shared.endBackgroundWindow()
                if socket.isReplaced { socket.connect() } // wieder an diesem Handy
                Task { await friendsInbox.refreshCount() }
                Task { await refreshQuestBadge() }
                Task { await StickerCollection.shared.refreshGifts(playerId: ownPlayerId) }
            default:
                break
            }
        }
        // Tipp auf eine Push-Mitteilung (auch beim Kaltstart): passende Stelle öffnen
        .onReceive(PushRegistration.shared.$opened.compactMap { $0 }) { kind in
            PushRegistration.shared.opened = nil
            switch kind {
            case .gift:
                showStickerHub = true
            case .friendRequest, .friendAccepted:
                reloadOwnPlayerData()
                profileStartTab = 1
                showProfile = true
            case .challenge:
                break // die Anfrage kommt nach dem Verbinden von selbst
            }
        }
        .onChange(of: friendsInbox.lastBannerText) { _, newValue in
            guard let text = newValue, !text.isEmpty else { return }
            showMapBanner(icon: "person.badge.plus", text: text)
            friendsInbox.consumeBanner()
        }
        .onDisappear {
            friendsInbox.stop()
            nearbyRefreshTask?.cancel()
            nearbyRefreshTask = nil
        }
        /// React to location updates
        .onReceive(locationHelper.$userLocation, perform: handleLocation)
        // Cartoon-Karte: die Kamera setzt nur die App selbst – Kompass und letzte Kamera hier nachführen
        .onChange(of: position) { _, newPosition in
            guard showsToonMap, let camera = newPosition.camera else { return }
            compassAngle = .degrees(camera.heading)
            lastMapCamera = camera
            if !hasCapturedInitialZoom {
                currentZoomDistance = camera.distance
                hasCapturedInitialZoom = true
            }
        }
    }

    /// Immer sichtbarer Trophäen-Stand, öffnet die Trophy Road.
    private var trophiesChip: some View {
        Button {
            showTrophyRoad = true
        } label: {
            HStack(spacing: 6) {
                Image(systemName: "trophy.fill")
                    .gameFont(.small, .bold)
                    .foregroundColor(.challengrYellow)
                Text("\(ownTrophies ?? 0)")
                    .gameFont(.small, .black)
                    .foregroundColor(.challengrDark)
                // Pfeil: zeigt, dass dahinter Trophy Road und Rangliste liegen
                Image(systemName: "chevron.right")
                    .gameFont(.caption, .black)
                    .foregroundColor(.challengrDark.opacity(0.6))
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .background(Color.white.opacity(0.9))
            .clipShape(Capsule())
            .shadow(color: .black.opacity(0.18), radius: 5, x: 0, y: 3)
            // Neuer Rang erreicht, Trophy Road noch nicht angesehen
            .overlay(alignment: .topTrailing) {
                if trophyRoadHasNews {
                    Circle()
                        .fill(Color.challengrRed)
                        .frame(width: 14, height: 14)
                        .overlay(Circle().stroke(Color.white, lineWidth: 2))
                        .offset(x: 4, y: -4)
                        .transition(.scale)
                }
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel("Trophy Road und Rangliste, \(ownTrophies ?? 0) Trophäen\(trophyRoadHasNews ? String(localized: ", neuer Rang") : "")")
    }

    // MARK: - Pins (für beide Karten gleich)

    private var ownPin: some View {
        MapCharacterPin(
            character: AvatarPresets.persistedPreset().character ?? .own,
            ringColor: .challengrYellow,
            sonar: true,
            seed: ownPlayerId,
            height: chaos.giants ? 140 : 78,
            goldFrame: stickers.hasGoldFrame,
            bounty: ownHasBounty,
            level: ownCharacterLevel
        )
        // Sticker × 0.7 ≈ 84 pt wie über fremden Pins
        .overlay(alignment: .top) { EmoteBubble(event: ownMapEmote, stickerSize: 120).scaleEffect(0.7).offset(y: -30) }
    }

    private func hotspotPin(_ hotspot: HotspotDTO) -> some View {
        let inRange = HotspotState.of(hotspot, playerAt: ownCoordinate) == .inRange
        return Button {
            closePlayerPopup()
            // In Reichweite checkt ein Tipp direkt ein, sonst zeigt das Popup, was es dort gibt
            if inRange {
                Task { await checkIn(hotspot) }
            } else {
                withAnimation { selectedHotspotId = hotspot.id }
            }
        } label: {
            HotspotMarker(name: hotspot.name, checkedIn: hotspot.checkedInToday,
                          symbol: hotspot.isLandmark ? hotspot.symbol : nil, inRange: inRange)
                .opacity(inRange && isCheckingIn ? 0.6 : 1)
        }
        .buttonStyle(.plain)
    }

    private func playerPin(_ annotation: PlayerAnnotation) -> some View {
        LivelyPin(seed: annotation.playerId, bubble: pinBubbles[annotation.playerId], bobs: false) {
            Button {
                if selectedPlayer?.id == annotation.id {
                    showPlayerPopup.toggle()
                } else {
                    selectedPlayer = annotation
                    showPlayerPopup = true
                }
            } label: {
                MapCharacterPin(
                    character: annotation.character ?? .opponent,
                    ringColor: rankColor(for: annotation.rankName),
                    seed: annotation.playerId,
                    height: chaos.giants ? 140 : 78,
                    goldFrame: annotation.goldFrame,
                    bounty: annotation.bounty,
                    level: annotation.level
                )
                .overlay(alignment: .topTrailing) {
                    if nemesis?.playerId == annotation.playerId { NemesisBadge().offset(x: -4, y: 8) }
                }
            }
            .buttonStyle(.plain)
            .accessibilityLabel(annotation.title)
        }
    }

    /// Gedränge: wer aufgefächert wird und wo eine Figur mit Zahl steht (Abstand bleibt beim Zoomen gleich)
    private var spotLayout: MapSpots.Layout {
        MapSpots.layout(players: annotations.map { (id: $0.playerId, coordinate: $0.coordinate) },
                        own: ownCoordinate, cameraDistance: currentZoomDistance)
    }

    private func crowdPin(_ crowd: MapSpots.Crowd) -> some View {
        let front = annotations.first { $0.playerId == crowd.playerIds.first }
        return MapCrowdPin(front: front?.character ?? .opponent, count: crowd.playerIds.count) {
            closePlayerPopup()
            crowdChooser = crowd
            Task { await loadMapFriends() }
        }
    }

    /// Liste "Spieler hier": Freunde zuerst, dann nach Namen
    private func crowdEntries(_ crowd: MapSpots.Crowd) -> [MapCrowdSheet.Entry] {
        crowd.playerIds.compactMap { id in annotations.first { $0.playerId == id } }
            .map {
                MapCrowdSheet.Entry(id: $0.playerId, name: cleanPlayerName($0.title), rankName: $0.rankName,
                                    character: $0.character ?? .opponent, ringColor: rankColor(for: $0.rankName),
                                    isFriend: mapFriendIds.contains($0.playerId))
            }
            .sorted { ($0.isFriend ? 0 : 1, $0.name.lowercased()) < ($1.isFriend ? 0 : 1, $1.name.lowercased()) }
    }

    private var toonPins: [ToonPin] {
        var pins: [ToonPin] = hotspots.map {
            ToonPin(id: "h-" + $0.id, coordinate: $0.coordinate, label: $0.name, content: AnyView(hotspotPin($0)))
        }
        let spots = spotLayout
        pins += annotations.filter { !spots.hidden.contains($0.playerId) }.map {
            ToonPin(id: "p-" + $0.playerId, coordinate: spots.positions[$0.playerId] ?? $0.coordinate, label: $0.title,
                    priority: 1, content: AnyView(playerPin($0)))
        }
        pins += spots.crowds.map {
            ToonPin(id: "c-" + $0.id, coordinate: $0.coordinate, label: String(localized: "\($0.playerIds.count) Spieler"), priority: 1,
                    content: AnyView(crowdPin($0)))
        }
        if let ownCoordinate {
            pins.append(ToonPin(id: "me", coordinate: ownCoordinate, label: String(localized: "Du"), priority: 2, content: AnyView(ownPin)))
        }
        return pins
    }

    private var toonCircles: [ToonCircle] {
        var circles = hotspots.map { ToonCircle(id: $0.id, center: $0.coordinate, radius: $0.radiusMeters, kind: .hotspot) }
        if let ownCoordinate {
            circles.append(ToonCircle(id: "range", center: ownCoordinate, radius: 200, kind: .range))
        }
        return circles
    }

    /// Cartoon-Karte: mit zwei Fingern zoomen (wie MapKit, Spieler bleibt in der Mitte).
    private func toonPinch(_ magnification: CGFloat) {
        guard let ownCoordinate, let start = toonGestureStart ?? lastMapCamera ?? position.camera else { return }
        if toonGestureStart == nil { toonGestureStart = start }
        let distance = min(maxDistance, max(minDistance, start.distance / Double(max(magnification, 0.1))))
        currentZoomDistance = distance
        position = .camera(MapCamera(centerCoordinate: ownCoordinate, distance: distance,
                                     heading: (lastMapCamera ?? start).heading, pitch: MapView.mapPitch))
    }

    /// Cartoon-Karte: mit zwei Fingern drehen.
    private func toonTwist(_ rotation: Angle) {
        guard let ownCoordinate, let start = toonGestureStart ?? lastMapCamera ?? position.camera else { return }
        if toonGestureStart == nil { toonGestureStart = start }
        position = .camera(MapCamera(centerCoordinate: ownCoordinate, distance: (lastMapCamera ?? start).distance,
                                     heading: start.heading - rotation.degrees, pitch: MapView.mapPitch))
    }

    /// Roter Punkt am Trophäen-Chip: seit dem letzten Öffnen der Trophy Road einen Rang aufgestiegen.
    private var trophyRoadHasNews: Bool {
        guard let ownTrophies else { return false }
        return TrophyRoadMath(ranks: allRanks).hasNewRank(lastSeen: trophyRoadLastSeen, trophies: ownTrophies)
    }

    /// Floating button that centers the map on the current user location.
    private var locationButton: some View {
        LocationButton(.currentLocation) {
            position = .userLocation(
                followsHeading: false,
                fallback: .camera(
                    MapCamera(
                        centerCoordinate: startCoordinate,
                        distance: 1000,
                        heading: 0,
                        pitch: MapView.mapPitch
                    )
                )
            )
        }
        .labelStyle(.iconOnly)
        .symbolVariant(.fill)
        .tint(.blue)
        .clipShape(RoundedRectangle(cornerRadius: GameRadius.small))
        .padding()
    }

    /// Haupt-Menü: 3D-Münze unten in der Mitte, öffnet Shop, Figur, Aufgaben, Sticker (Einstellungen: im Profil).
    private var mainMenu: some View {
        MapMainMenu(isOpen: $showMainMenu, items: [
            MapMenuItem(id: "shop", title: "Shop", systemImage: "bag.fill", color: .challengrGreen) {
                showShop = true
            },
            // Figur: Kleiderbügel statt Fechter (Feedback: Symbol passte nicht zur Figurenwahl)
            MapMenuItem(id: "character", title: String(localized: "Figur"), systemImage: "hanger", color: .challengrRed) {
                menuAvatarStore.load()
                showCharacterEditor = true
            },
            // Tagesaufgaben (Coins) und Events (z. B. Beta-Event → Crash-Test-Dummy)
            MapMenuItem(id: "quests", title: String(localized: "Aufgaben"), systemImage: "checklist", color: .purple,
                        badge: questClaimable) {
                showQuests = true
            },
            // Üben gegen den Trainings-Dummy – auch ohne Spieler in der Nähe (und für den App-Store-Prüfer)
            MapMenuItem(id: "practice", title: String(localized: "Üben"), systemImage: "dumbbell.fill", color: .blue) {
                openPractice()
            },
            // Sticker: Album, Geschenke öffnen, Paket kaufen (Zahl = ungeöffnete Geschenke + Belohnungen)
            MapMenuItem(id: "stickers", title: "Sticker", systemImage: "book.closed.fill", color: .orange,
                        badge: stickers.badge, assetImage: Stickers.all[0].assetName) {
                showStickerHub = true
            }
        ])
        .sheet(isPresented: $showStickerHub, onDismiss: {
            emoteFavorites = EmoteFavorites.load()
            reloadOwnPlayerData()
            Task { await StickerCollection.shared.refreshGifts(playerId: ownPlayerId) }
        }) {
            StickerHubView(ownPlayerId: ownPlayerId, favorites: $emoteFavorites)
        }
        .sheet(isPresented: $showTrophyRoad, onDismiss: {
            trophyRoadLastSeen = TrophyRoadMemory.lastSeen(playerId: ownPlayerId)
        }) {
            TrophyRoadView(playerId: ownPlayerId)
        }
        .sheet(isPresented: $showCharacterEditor) {
            CharacterEditorSheet(store: menuAvatarStore, playerId: ownPlayerId, highlight: characterEditorHighlight)
                .onDisappear { characterEditorHighlight = nil }
        }
        .sheet(isPresented: $showQuests) {
            QuestsView(onOpenCharacter: { character in
                // nach dem Schließen der Aufgaben die Figurenwahl mit der neuen Figur öffnen
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.45) {
                    menuAvatarStore.load()
                    characterEditorHighlight = character
                    showCharacterEditor = true
                }
            }, onBoardChanged: { questClaimable = $0.claimable })
        }
        .onChange(of: showMainMenu) { _, open in
            if open { Task { await refreshQuestBadge() } }
        }
    }

    // Profil
    private var profileButton: some View {
        VStack {
            Spacer()
            HStack {
                Spacer()
                Button {
                    reloadOwnPlayerData()
                    // Offene Freundschaftsanfragen → gleich bei den Freunden aufgehen
                    profileStartTab = friendsInbox.pendingIncomingCount > 0 ? 1 : 0
                    showProfile = true
                } label: {
                    ZStack(alignment: .topTrailing) {
                        Image(AvatarPresets.persistedAvatarImageName())
                            .resizable()
                            .scaledToFill()
                            .frame(width: 64, height: 64)
                            // Hintergrund in der Farbe der Figur statt durchsichtig über der Karte
                            .background(CharacterBackdrop(character: AvatarPresets.persistedPreset().character ?? .own))
                            .clipShape(Circle())
                            .overlay(
                                // volles Sticker-Album: goldener Rahmen
                                Circle().stroke(stickers.hasGoldFrame ? AnyShapeStyle(GoldFrame.gradient) : AnyShapeStyle(Color.white),
                                                lineWidth: stickers.hasGoldFrame ? 4 : 3)
                            )
                            .shadow(color: .black.opacity(0.25), radius: 6, x: 0, y: 3)

                        if friendsInbox.pendingIncomingCount > 0 {
                            Text("\(friendsInbox.pendingIncomingCount)")
                                .gameFont(.small, .black)
                                .foregroundColor(.white)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 4)
                                .background(Capsule().fill(Color.challengrRed))
                                .offset(x: 8, y: -8)
                        }
                    }
                }
                // gleiche Mittellinie wie die Menü-Münze
                .padding(.bottom, 39)
                .padding(.trailing, 20)
            }
        }
    }



    
    
    
    
    // MARK: - Overlays

    /// Small popup above a selected player on the map.
    private var playerPopupOverlay: some View {
        Group {
            if let player = selectedPlayer, showPlayerPopup {
              ZStack {
                // Tipp irgendwo auf die Karte schließt das Popup
                Color.clear
                    .contentShape(Rectangle())
                    .ignoresSafeArea()
                    .onTapGesture { closePlayerPopup() }

                VStack(spacing: 10) {

                    MapAvatarPin(
                        imageName: (player.character ?? .opponent).avatarImageName,
                        ringColor: rankColor(for: player.rankName),
                        isOwnPlayer: false
                    )

                    VStack(spacing: 2) {
                        Text(cleanPlayerName(player.title).uppercased())
                            .gameFont(.body, .black)
                            .tracking(1)
                            .foregroundStyle(.white)

                        Text(player.rankName.uppercased())
                            .gameFont(.caption, .bold)
                            .tracking(1)
                            .foregroundStyle(rankColor(for: player.rankName))
                        if let nemesis, nemesis.playerId == player.playerId {
                            Label("ERZFEIND · \(nemesis.recordText.uppercased())", systemImage: "flame.fill")
                                .gameFont(.caption, .black)
                                .tracking(0.6)
                                .foregroundStyle(NemesisBadge.color)
                        }
                        if player.bounty {
                            Label("KOPFGELD · +\(Bounty.bonus) 🏆, WENN DU GEWINNST", systemImage: "crown.fill")
                                .gameFont(.caption, .black)
                                .tracking(0.6)
                                .lineLimit(1)
                                .minimumScaleFactor(0.8)
                                .foregroundStyle(Bounty.red)
                        }
                        if player.goldFrame {
                            Text("★ STICKER-ALBUM KOMPLETT")
                                .gameFont(.caption, .black)
                                .tracking(0.8)
                                .foregroundStyle(GoldFrame.gradient)
                        }
                    }

                    // Emote schicken statt gleich herausfordern
                    HStack(spacing: 6) {
                        ForEach(emoteFavorites, id: \.self) { token in
                            let sticker = Stickers.from(token: token)
                            let usable = sticker.map { stickers.count(of: $0.id) > 0 } ?? true
                            Button { sendMapEmote(token, to: player) } label: {
                                EmoteGlyph(token: token, emojiSize: 22, stickerSize: 44)
                                    .opacity(usable ? 1 : 0.35)
                                    .frame(width: 40, height: 40)
                                    .background(Circle().fill(Color.white.opacity(0.12)))
                                    .overlay(alignment: .topTrailing) {
                                        if let sticker { StickerCountBadge(count: stickers.count(of: sticker.id)) }
                                    }
                            }
                            .disabled(!usable)
                            .accessibilityLabel("\(Emotes.spokenName(token)) an \(cleanPlayerName(player.title)) senden")
                        }
                        // Alle Emojis + eigene Kurzwahl
                        Button {
                            emotePickerStickers = false
                            emotePickerTarget = player
                        } label: {
                            Image(systemName: "plus")
                                .gameFont(.headline, .black)
                                .foregroundStyle(Color.white)
                                .frame(width: 40, height: 40)
                                .background(Circle().fill(Color.white.opacity(0.12)))
                        }
                        .accessibilityLabel("Mehr Emojis")
                    }

                    // Sticker: immer derselbe Knopf, mit Anzahl (wie im Battle)
                    StickerSendButton(count: stickers.sendableCount) {
                        emotePickerStickers = true
                        emotePickerTarget = player
                    }

                    Rectangle()
                        .fill(Color.white.opacity(0.12))
                        .frame(height: 1)
                        .padding(.vertical, 2)

                    // Herausfordern direkt hier – kein zweites Fenster mehr
                    ChallengeModePicker(otherPlayerId: player.playerId,
                                        otherPlayerName: cleanPlayerName(player.title), ownPlayerId: ownPlayerId,
                                        isFriend: mapFriendIds.contains(player.playerId),
                                        allChallenges: allChallenges, socket: socket,
                                        interrupted: incomingChallenge != nil || activeFullScreen != .none) {
                        closePlayerPopup()
                    }
                    .id(player.playerId)
                }
                .frame(maxWidth: 300)
                .padding(16)
                .gameOverlayCard()
                // Freund hinzufügen links oben, gegenüber von Melden/Blockieren
                .overlay(alignment: .topLeading) {
                    friendButton(for: player)
                        .padding(8)
                }
                // Melden / Blockieren (Apple-Regel 1.2)
                .overlay(alignment: .topTrailing) {
                    PlayerSafetyMenu(playerId: player.playerId, playerName: cleanPlayerName(player.title), onBlocked: {
                        let blockedId = player.playerId
                        closePlayerPopup()
                        withAnimation { annotations.removeAll { $0.playerId == blockedId } }
                        showMapBanner(icon: "hand.raised.fill", text: String(localized: "Blockiert – ihr seht euch nicht mehr"))
                    }, gameStyle: true)
                    .padding(8)
                }
                .shadow(radius: 15)
                .padding(.horizontal, 16)
                .transition(.scale)
              }
            }
        }
    }

    /// Freund hinzufügen direkt auf der Karte (vorher ging das nur per QR-Code).
    @ViewBuilder
    private func friendButton(for player: PlayerAnnotation) -> some View {
        let isFriend = mapFriendIds.contains(player.playerId)
        let requested = requestedFriendIds.contains(player.playerId)
        Button {
            guard !isFriend, !requested else { return }
            sendFriendRequest(to: player)
        } label: {
            Image(systemName: isFriend ? "person.2.fill" : requested ? "checkmark" : "person.badge.plus")
                .gameFont(.body, .black)
                .foregroundStyle(Color.white)
                .frame(width: 40, height: 40)
                // rund und gleich groß wie das Melden-Menü gegenüber
                .background(Circle().fill(isFriend || requested ? Color.challengrGreen : GameStyle.panelFill))
                .overlay(Circle().stroke(GameStyle.panelStroke, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(isFriend ? "Schon befreundet" : requested ? "Anfrage gesendet"
                                     : "\(cleanPlayerName(player.title)) als Freund hinzufügen")
    }

    private func sendFriendRequest(to player: PlayerAnnotation) {
        let id = player.playerId
        let name = cleanPlayerName(player.title)
        requestedFriendIds.insert(id)
        SoundManager.shared.play(.tap)
        Task {
            do {
                try await FriendsService().sendFriendRequest(from: ownPlayerId, to: id)
                showMapBanner(icon: "person.badge.plus", text: String(localized: "Freundschaftsanfrage an \(name) gesendet"))
            } catch {
                requestedFriendIds.remove(id)
                await loadMapFriends()
                showMapBanner(icon: "exclamationmark.triangle.fill",
                              text: mapFriendIds.contains(id) ? String(localized: "Ihr seid schon Freunde") : String(localized: "Anfrage ging gerade nicht"))
            }
        }
    }

    /// Freunde für das Spieler-Popup (Knopf "Freund hinzufügen" vs. "schon befreundet").
    @MainActor
    private func loadMapFriends() async {
        guard let friends = try? await FriendsService().loadFriends(playerId: ownPlayerId) else { return }
        mapFriendIds = Set(friends.map(\.playerId))
    }

    /// Name eines Gegners: Karte → Battle-Nachricht vom Server → neutral. Nie die rohe Id (BUG-15).
    private func opponentDisplayName(_ playerId: String, battleId: Int64?) -> String {
        if let annotation = annotations.first(where: { $0.playerId == playerId }) {
            return cleanPlayerName(annotation.title)
        }
        if let battleId, let p = socket.participantsByBattle[battleId],
           let name = p.fromId == playerId ? p.fromName : p.toName {
            return name
        }
        return String(localized: "Gegner")
    }

    /// Figur eines Gegners: Battle-Nachricht → Karte → Ersatz-Figur.
    private func opponentCharacter(_ playerId: String, battleId: Int64?) -> GameCharacter {
        if let battleId, let p = socket.participantsByBattle[battleId],
           let character = p.fromId == playerId ? p.fromCharacter : p.toCharacter {
            return character
        }
        return annotations.first(where: { $0.playerId == playerId })?.character ?? .opponent
    }

    /// Zahl am Aufgaben-Knopf aktualisieren (beim Start und wenn das Menü aufgeht).
    @MainActor
    private func showAnnouncementIfNew() async {
        guard let a = try? await AppContentService().currentAnnouncement(), AnnouncementMemory.isNew(a) else { return }
        AnnouncementMemory.markSeen(a)
        try? await Task.sleep(for: .seconds(1.5))
        SoundManager.shared.play(.friendAccepted)
        showMapBanner(icon: "megaphone.fill", text: a.text, seconds: 7)
    }

    private func refreshQuestBadge() async {
        guard let board = try? await QuestService().load() else { return }
        questClaimable = board.claimable
    }

    /// Gewählte Figur am Server spiegeln und neu freigeschaltete Figuren ankündigen.
    @MainActor
    private func syncCharacterAndUnlocks() async {
        guard !ownPlayerId.isEmpty else { return }
        let service = CharacterService()
        do {
            try await service.selectCharacter(playerId: ownPlayerId, character: GameCharacter.current)
        } catch let error as CharacterServiceError where error.isLocked {
            // Lokal gespeicherte Figur ist am Server (noch) gesperrt → zurück zur Start-Figur
            UserDefaults.standard.set(GameCharacter.own.rawValue, forKey: AvatarCustomizationStore.presetKey)
            try? await service.selectCharacter(playerId: ownPlayerId, character: .own)
        } catch {
            print("Figur konnte nicht synchronisiert werden:", error)
        }

        guard let unlocks = try? await service.loadCharacters(playerId: ownPlayerId),
              let first = CharacterUnlockTracker.newlyUnlocked(unlocks).first else { return }
        SoundManager.shared.play(.win)
        showMapBanner(icon: "lock.open.fill", text: String(localized: "\(first.displayName) freigeschaltet! Tippen zum Ansehen"), seconds: 6) {
            menuAvatarStore.load()
            characterEditorHighlight = first
            showCharacterEditor = true
        }
    }

    private func closePlayerPopup() {
        withAnimation {
            showPlayerPopup = false
            selectedPlayer = nil
        }
    }

    // MARK: - Lebendige Karte

    // MARK: - Hotspots

    private var selectedHotspot: HotspotDTO? {
        hotspots.first { $0.id == selectedHotspotId }
    }

    @MainActor
    private func loadHotspots() async {
        guard !ownPlayerId.isEmpty else { return }
        lastHotspotLoad = Date()
        lastHotspotLoadAt = ownCoordinate
        guard let list = try? await HotspotService().load(playerId: ownPlayerId) else { return }
        hotspots = list
        announceHotspotIfNear()
    }

    /// Beim ersten Erscheinen der Karte ist die Spieler-Id evtl. noch leer → beim Standort-Update nachladen.
    private func loadHotspotsIfNeeded() {
        guard !ownPlayerId.isEmpty else { return }
        let firstLoadMissing = hotspots.isEmpty && (lastHotspotLoad.map { Date().timeIntervalSince($0) > 20 } ?? true)
        // Nach Mitternacht kann man wieder einchecken → Stand neu holen
        let newDay = lastHotspotLoad.map { HotspotSchedule.isStale(loadedAt: $0) } ?? false
        // Unterwegs: neue Orte in der Gegend (und vom Server nachgeladene) holen
        let moved = lastHotspotLoad.map { HotspotSchedule.shouldReload(loadedAt: $0, from: lastHotspotLoadAt, position: ownCoordinate) } ?? false
        guard firstLoadMissing || newDay || moved else { return }
        if newDay { announcedHotspotIds.removeAll() }
        Task { await loadHotspots() }
    }

    /// Kommt man in den Radius eines Hotspots, einmal kurz darauf hinweisen.
    private func announceHotspotIfNear() {
        for hotspot in hotspots where !announcedHotspotIds.contains(hotspot.id) {
            if HotspotState.of(hotspot, playerAt: ownCoordinate) == .inRange {
                announcedHotspotIds.insert(hotspot.id)
                showMapBanner(icon: "bolt.circle.fill", text: String(localized: "Du bist bei \(hotspot.name) – tipp auf den Hotspot zum Einchecken!"),
                              seconds: 6)
            }
        }
    }

    @MainActor
    private func checkIn(_ hotspot: HotspotDTO) async {
        guard let coordinate = ownCoordinate, !isCheckingIn else { return }
        isCheckingIn = true
        defer { isCheckingIn = false }
        do {
            let result = try await HotspotService().checkin(hotspotId: hotspot.id, playerId: ownPlayerId, coordinate: coordinate)
            SoundManager.shared.play(.purchase)
            withAnimation { selectedHotspotId = nil }
            ownPoints = result.totalPoints
            Task { await refreshQuestBadge() }
            showMapBanner(icon: result.firstOfDay ? "crown.fill" : "checkmark.seal.fill",
                          text: result.firstOfDay
                            ? String(localized: "Eingecheckt – du bist heute der Erste bei \(hotspot.name)!")
                            : String(localized: "Eingecheckt bei \(hotspot.name)!"))
            reloadOwnPlayerData()
        } catch {
            SoundManager.shared.play(.purchaseFailed)
            showMapBanner(icon: "exclamationmark.triangle.fill", text: error.localizedDescription)
        }
        await loadHotspots()
    }

    private var hotspotPopupOverlay: some View {
        Group {
            if let hotspot = selectedHotspot {
                let state = HotspotState.of(hotspot, playerAt: ownCoordinate)
                ZStack {
                    // Tipp auf die Karte schließt das Popup
                    Color.clear
                        .contentShape(Rectangle())
                        .ignoresSafeArea()
                        .onTapGesture { withAnimation { selectedHotspotId = nil } }

                    VStack(spacing: 10) {
                        HotspotBadge(symbol: hotspot.isLandmark ? hotspot.symbol : HotspotBadge.defaultSymbol,
                                     size: 60, done: hotspot.checkedInToday)

                        Text(hotspot.name.uppercased())
                            .gameFont(.headline, .black)
                            .multilineTextAlignment(.center)
                            .foregroundStyle(.challengrBlack)

                        Text(hotspot.kindText)
                            .gameFont(.caption, .black)
                            .tracking(1)
                            .foregroundStyle(Color.challengrRed)

                        Text(hotspot.visitsText)
                            .gameFont(.small, .semibold)
                            .multilineTextAlignment(.center)
                            .foregroundStyle(.challengrBlack.opacity(0.75))

                        switch state {
                        case .checkedIn:
                            VStack(spacing: 4) {
                                Label("Heute erledigt", systemImage: "checkmark.circle.fill")
                                    .gameFont(.small, .bold)
                                    .foregroundStyle(Color.challengrGreen)
                                TimelineView(.periodic(from: .now, by: 30)) { context in
                                    Text("Wieder einchecken in \(HotspotSchedule.remainingText(until: HotspotSchedule.nextCheckin(after: context.date), now: context.date))")
                                        .gameFont(.small, .semibold)
                                        .foregroundStyle(.challengrBlack.opacity(0.7))
                                }
                            }
                        case .inRange:
                            Button {
                                Task { await checkIn(hotspot) }
                            } label: {
                                Text(isCheckingIn ? "…" : "EINCHECKEN")
                            }
                            .buttonStyle(GameButtonStyle())
                            .disabled(isCheckingIn)
                        case .tooFar(let meters):
                            Text("Noch \(meters) m – geh näher hin")
                                .gameFont(.small, .bold)
                                .foregroundStyle(.challengrBlack.opacity(0.7))
                        case .noLocation:
                            Text("Standort wird gesucht …")
                                .gameFont(.small, .bold)
                                .foregroundStyle(.challengrBlack.opacity(0.7))
                        }

                        // Quellenangabe, die OpenStreetMap verlangt
                        if hotspot.isLandmark {
                            Text("Ort: © OpenStreetMap-Mitwirkende")
                                .gameFont(.caption, .semibold)
                                .foregroundStyle(.challengrBlack.opacity(0.45))
                        }
                    }
                    .padding(16)
                    .frame(maxWidth: 280)
                    .background(RoundedRectangle(cornerRadius: GameRadius.medium).fill(.regularMaterial))
                    .overlay(RoundedRectangle(cornerRadius: GameRadius.medium).stroke(.white.opacity(0.15), lineWidth: 1))
                    .shadow(radius: 15)
                    .environment(\.colorScheme, .light)
                    .transition(.scale)
                }
            }
        }
    }

    /// Emote an einen Spieler auf der Karte schicken (aus dem Spieler-Popup); token = Emoji oder "stk:<id>".
    private func sendMapEmote(_ token: String, to player: PlayerAnnotation) {
        let event = EmoteEvent(token: token)
        guard spendSticker(event) else { return }
        socket.sendEmote(toId: player.playerId, emoji: event.emoji, sticker: event.sticker?.id)
        SoundManager.shared.play(.tap)
        ownMapEmote = event
        closePlayerPopup()
        DispatchQueue.main.asyncAfter(deadline: .now() + event.visibleSeconds) {
            if ownMapEmote == event { ownMapEmote = nil }
        }
    }

    /// Emote im Battle an den Gegner.
    private func sendBattleEmote(_ token: String, opponentId: String) {
        guard let battleId = currentBattleId else { return }
        let event = EmoteEvent(token: token)
        guard spendSticker(event) else { return }
        socket.sendEmote(toId: opponentId, emoji: event.emoji, sticker: event.sticker?.id, battleId: battleId)
        ownBattleEmote = event
        DispatchQueue.main.asyncAfter(deadline: .now() + event.visibleSeconds) {
            if ownBattleEmote == event { ownBattleEmote = nil }
        }
    }

    /// Sticker sind gesammelt: ohne Sticker in der Sammlung nichts schicken, sonst gleich einen abziehen.
    private func spendSticker(_ event: EmoteEvent) -> Bool {
        guard let sticker = event.sticker else { return true }
        guard stickers.count(of: sticker.id) > 0 else { return false }
        stickers.used(sticker.id)
        return true
    }

    /// Emote von einem anderen Spieler: im Battle über der Gegner-Figur, sonst über seinem Pin.
    private func receiveEmote(from playerId: String, event: EmoteEvent, battleId: Int64?) {
        if let battleId {
            guard battleId == currentBattleId else { return }
            opponentBattleEmote = event
            DispatchQueue.main.asyncAfter(deadline: .now() + event.visibleSeconds) {
                if opponentBattleEmote == event { opponentBattleEmote = nil }
            }
            return
        }
        guard activeFullScreen == .none else { return }
        if annotations.contains(where: { $0.playerId == playerId }) {
            pinBubbles[playerId] = event
            DispatchQueue.main.asyncAfter(deadline: .now() + event.visibleSeconds + 0.5) {
                if pinBubbles[playerId] == event { pinBubbles[playerId] = nil }
            }
        } else {
            let what = event.sticker.map { String(localized: "den Sticker „\($0.label)“") } ?? event.emoji
            showMapBanner(icon: "face.smiling", text: String(localized: "\(opponentDisplayName(playerId, battleId: nil)) schickt dir \(what)"))
        }
    }

    /// Neue Spieler im Radius kurz ankündigen.
    private func refreshChaos() async {
        guard let status = try? await ChaosService().load() else { return }
        if status.active && !chaos.active {
            showMapBanner(icon: "bolt.fill", text: String(localized: "⚡ CHAOS-STUNDE: \(ServerText.localized(status.title ?? "")) – \(ServerText.localized(status.description ?? ""))"), seconds: 5)
        }
        withAnimation(.spring(response: 0.4, dampingFraction: 0.7)) { chaos = status }
    }

    private func refreshNemesis() async {
        let found = try? await NemesisService().load()
        nemesis = found ?? nil
    }

    private func announceArrivals(_ players: [PlayerAnnotation]) {
        let ids = players.map(\.playerId)
        let arrivals = MapVibe.newArrivals(previous: knownNearbyIds, current: ids)
        knownNearbyIds = ids
        // Erzfeind taucht auf: eigene Meldung mit Bilanz, Tipp öffnet sein Popup
        if let nemesis, arrivals.contains(nemesis.playerId),
           let player = players.first(where: { $0.playerId == nemesis.playerId }),
           activeFullScreen == .none, !showPlayerPopup {
            showMapBanner(icon: "flame.fill", text: String(localized: "Dein Erzfeind \(nemesis.name) ist in der Nähe! Bilanz \(nemesis.recordText)"), seconds: 5) {
                selectedPlayer = player
                showPlayerPopup = true
            }
            return
        }
        guard let first = arrivals.first,
              let player = players.first(where: { $0.playerId == first }),
              activeFullScreen == .none, !showPlayerPopup else { return }
        let name = cleanPlayerName(player.title)
        let text = arrivals.count == 1
            ? String(localized: "\(name) ist in deiner Nähe – fordere ihn heraus!")
            : String(localized: "\(name) und \(arrivals.count - 1) weitere sind in deiner Nähe!")
        showMapBanner(icon: "bolt.fill", text: text)
    }


    /// Fullscreen  overlay that hosts the ChallengeDialogView.
    /// Übung gegen den Bot: keine Trophäen
    private var practiceBadge: some View {
        HStack(spacing: 6) {
            Image(systemName: "dumbbell.fill")
            Text("ÜBUNG · OHNE TROPHÄEN").tracking(0.8)
        }
        .gameFont(.small, .black)
        .foregroundColor(.white)
        .padding(.horizontal, 12)
        .padding(.vertical, 6)
        .background(Capsule().fill(Color.blue))
    }

    /// Modus einer Anfrage: Liga Wissen / Liga Real-Life / Friendly.
    private func modeBadge(_ mode: BattleMode, rated: Bool = true) -> some View {
        HStack(spacing: 6) {
            Image(systemName: mode.icon)
            Text(mode.title.uppercased()).tracking(0.8)
            if mode.isRanked && rated { Image(systemName: "trophy.fill").foregroundColor(.challengrYellow) }
        }
        .gameFont(.small, .black)
        .foregroundColor(.white)
        .padding(.horizontal, 12)
        .padding(.vertical, 6)
        .background(Capsule().fill(mode.color))
        .accessibilityLabel("Modus: \(mode.title)")
    }

    /// Small circular category badge (icon + tint), used in challenge overlays.
    private func categoryBadge(for category: String) -> some View {
        // Schwarz (iPhone) wäre auf der dunklen Karte unsichtbar
        let tint = category == "iPhone" ? Color.white : categoryColor(for: category)
        return Image(systemName: categoryIcon(for: category))
            .font(.game(.body, .bold))
            .foregroundColor(GameButtonStyle.textColor(on: tint))
            .frame(width: 32, height: 32)
            .background(Circle().fill(tint))
    }

    private func categoryColor(for category: String) -> Color {
        switch category {
        case "Fitness":  return .challengrYellow
        case "Mutprobe": return .chalengrRed
        case "Wissen":   return .challengrGreen
        case "iPhone":   return .challengrBlack
        case "Customer": return .gray
        default:         return .challengrYellow
        }
    }

    private func categoryIcon(for category: String) -> String {
        switch category {
        case "Fitness":  return "sportscourt"
        case "Mutprobe": return "flame"
        case "Wissen":   return "lightbulb"
        case "iPhone":   return "iphone"
        case "Customer": return "person.2"
        default:         return "questionmark"
        }
    }

    /// Overlay that appears when another player challenges the local player.
    private var incomingChallengeOverlay: some View {
        Group {
            if let challenge = incomingChallenge {
                let battleId = challenge.battleId
                let opponentAnnotation = annotations.first(where: { $0.playerId == challenge.fromId })
                let opponentName = opponentDisplayName(challenge.fromId, battleId: battleId)
                let opponentRingColor = opponentAnnotation.map { rankColor(for: $0.rankName) } ?? .gray

                ZStack {
                    Color.black.opacity(0.55)
                        .ignoresSafeArea()

                    let card = VStack(spacing: 12) {
                        Text("CHALLENGE!")
                            .gameFont(.screenTitle, .black)
                            .tracking(1.4)
                            .foregroundColor(.challengrYellow)

                        CharacterBadge(character: opponentCharacter(challenge.fromId, battleId: battleId),
                                       ringColor: opponentRingColor, size: GameScreen.isSmall ? 88 : 116)

                        Text(opponentName.uppercased())
                            .gameFont(.title, .black)
                            .foregroundColor(.white)
                            .lineLimit(1)
                            .minimumScaleFactor(0.6)

                        HStack(spacing: 8) {
                            let mode = socket.modeByBattle[battleId] ?? .friendly
                            modeBadge(mode, rated: socket.ratedLeftByBattle[battleId] != 0)
                            if mode == .friendly { categoryBadge(for: challenge.category) }
                        }

                        if let hint = RatedLimit.requestText(left: socket.ratedLeftByBattle[battleId]) {
                            Text(hint)
                                .gameFont(.small, .bold)
                                .multilineTextAlignment(.center)
                                .foregroundColor(GameStyle.secondaryText)
                        }

                        Text(ServerText.localized(challenge.name))
                            .gameFont(.body, .bold)
                            .multilineTextAlignment(.center)
                            .foregroundColor(.white)
                            .fixedSize(horizontal: false, vertical: true)
                            .frame(maxWidth: .infinity)
                            .gamePanel(padding: 12, cornerRadius: GameRadius.medium)

                        // Untereinander: nebeneinander wird die Schrift auf kleinen iPhones zu klein
                        VStack(spacing: 10) {
                            GamePrimaryButton(title: String(localized: "Annehmen"), color: .challengrGreen) {
                                acceptIncomingChallenge()
                            }

                            GamePrimaryButton(title: String(localized: "Ablehnen"), color: .white.opacity(0.4), quiet: true) {
                                declineIncomingChallenge()
                            }
                        }
                    }
                    .padding(18)
                    .gameOverlayCard()
                    // Passt sie bei großer Schrift nicht auf den Schirm, wird sie scrollbar
                    ViewThatFits(in: .vertical) {
                        card
                        ScrollView(showsIndicators: false) { card }
                    }
                    .frame(maxWidth: 320)
                    .padding(.horizontal, 20)
                }

                .transition(.scale)
            }
        }
    }

    private func acceptIncomingChallenge() {
        guard let challenge = incomingChallenge else { return }
        socket.sendUpdateBattleStatus(battleId: challenge.battleId, status: "ACCEPTED")
        activeBattleInfo = (
            challengeName: challenge.name,
            category: challenge.category,
            playerA: ownPlayerName,
            playerB: opponentDisplayName(challenge.fromId, battleId: challenge.battleId),
            opponentId: challenge.fromId
        )
        battleOpponentCharacter = opponentCharacter(challenge.fromId, battleId: challenge.battleId)
        currentBattleId = challenge.battleId
        incomingChallenge = nil
        activeFullScreen = .battle
    }

    private func declineIncomingChallenge() {
        guard let challenge = incomingChallenge else { return }
        socket.sendUpdateBattleStatus(battleId: challenge.battleId, status: "DECLINED")
        SoundManager.shared.play(.challengeClosed)
        incomingChallenge = nil
    }

    // MARK: - Revanche

    private var isShowingResult: Bool { activeFullScreen == .win || activeFullScreen == .lose }

    private var rematchTarget: RematchTarget? {
        guard let data = resultData else { return nil }
        let challengeId = data.battleId.flatMap { socket.challengeIdByBattle[$0] }
        return RematchTarget.make(result: data, ownPlayerId: ownPlayerId, challengeId: challengeId)
    }

    /// Anfragen anderer Spieler bleiben hinter dem Ergebnis und kommen nach „Weiter“ als Fenster auf der Karte.
    private var rematchOffer: RematchOffer? {
        guard let target = rematchTarget else { return nil }
        let incoming = incomingChallenge.flatMap { challenge -> (challenge: String, hint: String?)? in
            guard challenge.fromId == target.opponentId else { return nil }
            return (challenge: ServerText.localized(challenge.name),
                    hint: RatedLimit.requestText(left: socket.ratedLeftByBattle[challenge.battleId]))
        }
        let phase = RematchPhase.resolve(incoming: incoming,
                                         hasOutgoing: outgoingBattleInfo?.opponentId == target.opponentId,
                                         sent: rematchSent, notice: rematchNotice)
        return RematchOffer(target: target, phase: phase,
                            onRequest: { requestRematch(target) },
                            onCancel: cancelOutgoingChallenge,
                            onAccept: acceptIncomingChallenge,
                            onDecline: {
                                rematchNotice = nil
                                declineIncomingChallenge()
                            })
    }

    private func requestRematch(_ target: RematchTarget) {
        guard !rematchSent, outgoingBattleInfo == nil else { return }
        rematchSent = true
        rematchNotice = nil
        SoundManager.shared.play(.challengeSent)
        socket.sendCreateBattle(fromId: ownPlayerId, toId: target.opponentId, mode: target.mode, challengeId: target.challengeId)
        // Ohne Verbindung kommt nie eine Antwort
        let resultId = resultData?.battleId
        Task { @MainActor in
            try? await Task.sleep(for: .seconds(8))
            guard rematchSent, isShowingResult, resultData?.battleId == resultId else { return }
            rematchSent = false
            rematchNotice = RematchNotice(text: String(localized: "Keine Verbindung. Versuch es nochmal."), canRetry: true)
        }
    }

    private func cancelOutgoingChallenge() {
        guard let outgoing = outgoingBattleInfo else { return }
        // Tell the backend, so the receiver's popup disappears too.
        socket.sendUpdateBattleStatus(battleId: outgoing.battleId, status: "CANCELLED")
        SoundManager.shared.play(.challengeClosed)
        outgoingBattleInfo = nil
    }

    /// Absage im Ergebnis-Bildschirm zeigen, ein Banner auf der Karte läge dahinter. false = nicht zuständig.
    private func showRematchNotice(_ text: String, canRetry: Bool, opponentId: String?) -> Bool {
        guard isShowingResult, let opponentId, opponentId == rematchTarget?.opponentId else { return false }
        rematchNotice = RematchNotice(text: text, canRetry: canRetry)
        return true
    }

    private func openPractice() {
        guard outgoingBattleInfo == nil, incomingChallenge == nil, !isInBattle else { return }
        showPractice = true
    }

    /// Menü → Üben
    private var practiceOverlay: some View {
        Group {
            if showPractice {
                PracticeDialogView(ownPlayerId: ownPlayerId, socket: socket) {
                    showPractice = false
                }
                .transition(.scale)
            }
        }
    }

    /// Overlay shown for the attacker while the request is pending.
    /// Gesendete Anfrage: kleine Leiste über der Menü-Münze statt eigenem Fenster – die Karte bleibt bedienbar.
    private var outgoingChallengeOverlay: some View {
        VStack {
            Spacer()
            if incomingChallenge == nil,
               let outgoing = outgoingBattleInfo,
               activeFullScreen == .none {

                let opponentName = opponentDisplayName(outgoing.opponentId, battleId: outgoing.battleId)
                let isBot = PracticeBot.isBot(outgoing.opponentId)
                let mode = socket.modeByBattle[outgoing.battleId] ?? .friendly

                HStack(spacing: 10) {
                    Image(opponentCharacter(outgoing.opponentId, battleId: outgoing.battleId).avatarImageName)
                        .resizable()
                        .scaledToFill()
                        .frame(width: 40, height: 40)
                        .clipShape(Circle())
                        .overlay(Circle().stroke(isBot ? Color.blue : mode.color, lineWidth: 2.5))

                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 6) {
                            ProgressView()
                                .controlSize(.mini)
                                .tint(.challengrDark)
                            Text("WARTE AUF \(opponentName.uppercased())")
                                .gameFont(.small, .black)
                                .lineLimit(1)
                                .minimumScaleFactor(0.7)
                        }
                        // Nur die Challenge (der Modus steckt schon in Farbe und Symbol), bei großer Schrift auch drei Zeilen
                        Label(isBot ? String(localized: "Übung · ohne Trophäen") : ServerText.localized(outgoing.challengeName),
                              systemImage: isBot ? "dumbbell.fill" : mode.icon)
                            .gameFont(.caption, .bold)
                            .foregroundStyle(isBot ? Color.blue : mode.color)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .foregroundColor(.challengrDark)

                    Spacer(minLength: 0)

                    Button {
                        cancelOutgoingChallenge()
                    } label: {
                        Image(systemName: "xmark")
                            .gameFont(.small, .black)
                            .foregroundStyle(Color.challengrRed)
                            .frame(width: 34, height: 34)
                            .background(Circle().fill(Color.challengrRed.opacity(0.12)))
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Anfrage abbrechen")
                }
                .padding(.vertical, 8)
                .padding(.leading, 8)
                .padding(.trailing, 10)
                .frame(maxWidth: 340)
                .background(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous).fill(Color.white))
                .overlay(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous).stroke(Color.challengrDark, lineWidth: 2))
                .shadow(color: .black.opacity(0.3), radius: 6, y: 3)
                .padding(.horizontal, 16)
                .padding(.bottom, 140)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
        }
        .frame(maxWidth: .infinity)
        .animation(.spring(response: 0.35, dampingFraction: 0.8), value: outgoingBattleInfo?.battleId)
    }

    /// Normal battle (Timer + Voting) – used for all non-special challenges.
    @ViewBuilder
    private func genericBattleView(info: (challengeName: String, category: String, playerA: String, playerB: String, opponentId: String)) -> some View {
        BattleView(
            challengeName: info.challengeName,
            category: info.category,
            playerLeft: info.playerA,
            playerRight: info.playerB,
            opponentCharacter: battleOpponentCharacter ?? .opponent,
            ownEmote: ownBattleEmote,
            opponentEmote: opponentBattleEmote,
            onSendEmote: { emoji in sendBattleEmote(emoji, opponentId: info.opponentId) },
            onClose: {
                activeFullScreen = .none
            },
            onSurrender: {
                if let battleId = currentBattleId {
                    socket.sendUpdateBattleStatus(
                        battleId: battleId,
                        status: "DONE_SURRENDER"
                    )
                }
                activeFullScreen = .none
                activeOverlay = .resultPending
            },
            onFinished: {
                // Kein Voting mehr: "Geschafft" melden; haben es beide geschafft → Unentschieden
                guard let battleId = currentBattleId, !friendlyWaiting else { return }
                socket.sendFriendlyFinished(battleId: battleId)
                friendlyWaiting = true
            },
            waitingForOpponent: friendlyWaiting,
            opponentFinished: opponentFinished
        )
    }

    private var mapBannerOverlay: some View {
        Group {
            if let banner = mapBanner {
                MapInfoBanner(icon: banner.icon, text: banner.text, tappable: banner.action != nil)
                    .onTapGesture {
                        guard let action = banner.action else { return }
                        withAnimation(.easeOut(duration: 0.2)) { mapBanner = nil }
                        action()
                    }
                    .padding(.top, chipsBottom + 10) // sonst liegt der Trophäen-Chip darunter
                    .transition(.move(edge: .top).combined(with: .opacity))
            }
        }
    }

    /// Einmal: "Du hast Sticker!" – damit man den STICKER-Knopf überhaupt findet
    private func showStickerHintIfNew() async {
        guard !stickerHintShown, StickerCollection.shared.sendableCount > 0 else { return }
        try? await Task.sleep(for: .seconds(4)) // nicht gleichzeitig mit der Ankündigung
        guard activeFullScreen == .none else { return }
        stickerHintShown = true
        showMapBanner(icon: "sparkles",
                      text: String(localized: "Du hast \(StickerCollection.shared.sendableCount) Sticker! Tipp auf einen Spieler → STICKER"), seconds: 6) {
            showStickerHub = true
        }
    }

    /// Einmal: niemand in der Nähe → aufs Üben hinweisen (neue Spieler sollen nicht vor einer leeren Karte stehen)
    private func showPracticeHintIfAlone() async {
        guard !practiceHintShown else { return }
        try? await Task.sleep(for: .seconds(12)) // nach dem Sticker-Hinweis, Spieler in der Nähe sind dann geladen
        guard annotations.isEmpty, activeFullScreen == .none, outgoingBattleInfo == nil, incomingChallenge == nil else { return }
        practiceHintShown = true
        showMapBanner(icon: "dumbbell.fill",
                      text: String(localized: "Niemand in der Nähe? Üb gegen den Trainings-Dummy"), seconds: 6) {
            showPractice = true
        }
    }

    private func showMapBanner(icon: String, text: String, seconds: Double = 3, action: (() -> Void)? = nil) {
        withAnimation(.spring(response: 0.35, dampingFraction: 0.9)) {
            mapBanner = (icon: icon, text: text, action: action)
        }
        mapBannerHideTask?.cancel()
        mapBannerHideTask = Task { @MainActor in
            try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
            guard !Task.isCancelled else { return }
            withAnimation(.easeOut(duration: 0.25)) {
                mapBanner = nil
            }
        }
    }

    private var resultPendingOverlay: some View {
        Group {
            if activeOverlay == .resultPending {
                ZStack {
                    Color.black.opacity(0.55)
                        .ignoresSafeArea()

                    ResultPendingCard(onLeave: leaveBattle)
                }
                .transition(.opacity)
            }
        }
    }

    
    // MARK: - Sheets & Screens

    /// Bottom sheet that shows the full challenge list.
    private var challengeSheet: some View {
        ChallengeView()
            .presentationDetents([.medium])
            .presentationDragIndicator(.visible)
            .presentationBackground(.clear)
    }

    // MARK: - Data loading & flow (Daten laden & Ablauf)

    /// Reloads profile-related data for the current player (Profildaten neu laden)
    private func reloadOwnPlayerData() {
        Task {
            do {
                let me = try await playerService.loadPlayerById(id: ownPlayerId)
                let name = me.name
                let rank = me.rankName

                async let pointsAsync = playerService.loadPlayerPoints(id: ownPlayerId)
                async let streakAsync = playerService.loadPlayerStreak(id: ownPlayerId)
                async let statsAsync  = playerService.loadPlayerStats(id: ownPlayerId)
                async let battlesAsync = playerService.loadPlayerBattles(id: ownPlayerId)
                async let profileAsync = playerService.loadPlayerProfile(id: ownPlayerId)

                let points = try await pointsAsync
                let streak = try await streakAsync
                let stats  = try await statsAsync
                let battles = (try? await battlesAsync) ?? []
                let profile = (try? await profileAsync) ?? PlayerProfileDTO(status: nil, badges: [])

                await MainActor.run {
                    ownPlayerName      = name
                    ownRankName        = rank
                    ownTrophies        = me.trophies
                    ownHasBounty       = me.bounty ?? false
                    ownCharacterLevel  = me.characterLevel ?? 1
                    ownPoints          = points
                    ownDailyStreak     = streak
                    ownTotalChallenges = stats.totalChallenges
                    ownWonChallenges   = stats.wonChallenges
                    battleHistory      = battles
                    profileStatusText  = profile.status
                    profileBadges      = profile.badges
                }
            } catch {
                print("Fehler beim Reload der eigenen Daten:", error)
            }
        }
    }


    /// Sets up WebSocket and preloads challenges (WebSocket starten & Challenges vorladen)
    private func setupSocket() {
        socket.connect()

        // Preload challenges for all categories once at startup.
        Task {
            await preloadChallenges()
        }

        Task {
            await loadRankColors()
        }



        reloadOwnPlayerData()



        socket.onChallengeReceived = { battleId, fromId, toId, challengeId, challengeText, challengeCategory, targetLat, targetLon in
            let route = ChallengeRouter.route(fromId: fromId, toId: toId,
                                              ownPlayerId: ownPlayerId, isInBattle: isInBattle)
            switch route {
            case .ignore:
                return
            case .declineBusy:
                // Mitten im Battle: neue Anfrage nicht übernehmen, sonst hängt das laufende Battle.
                print("Anfrage \(battleId) automatisch abgelehnt – isInBattle: fullScreen=\(activeFullScreen), overlay=\(activeOverlay), battle=\(currentBattleId.map(String.init) ?? "nil")")
                socket.sendUpdateBattleStatus(battleId: battleId, status: "DECLINED")
                // Auch auf dem eigenen Handy anzeigen, damit man sieht, warum nichts kam
                let fromName = cleanPlayerName(annotations.first(where: { $0.playerId == fromId })?.title ?? String(localized: "Spieler"))
                showMapBanner(icon: "hand.raised.fill", text: String(localized: "Anfrage von \(fromName) abgelehnt – du bist noch in einem Battle"))
                return
            case .incoming:
                latestIncomingRequestId = battleId
            case .outgoing:
                latestOutgoingRequestId = battleId
            }

            // Beide haben gleichzeitig auf „Revanche“ getippt: Die Anfrage des anderen kam zuerst an
            let crossedRematch = route == .incoming && rematchSent && isShowingResult
                && rematchTarget?.matches(fromId: fromId, mode: socket.modeByBattle[battleId] ?? .friendly, challengeId: challengeId) == true

            Task { @MainActor in
                let info = await resolveChallengeInfo(
                    id: challengeId,
                    text: challengeText,
                    category: challengeCategory
                )
                // A newer request arrived while we were resolving -> drop this one.
                let latest = route == .incoming ? latestIncomingRequestId : latestOutgoingRequestId
                guard latest == battleId else { return }
                // Battle started meanwhile (z.B. anderes Popup angenommen) -> nicht mehr anzeigen.
                if route == .incoming, isInBattle {
                    socket.sendUpdateBattleStatus(battleId: battleId, status: "DECLINED")
                    return
                }

                // Backend re-sends open requests after a reconnect – only alert once.
                let alreadyShown = incomingChallenge?.battleId == battleId
                if toId == ownPlayerId, !alreadyShown {
                    SoundManager.shared.play(.challengeIncoming)
                    NotificationManager.shared.notifyIfInBackground(
                        title: String(localized: "Neue Challenge!"),
                        body: info.name,
                        identifier: "battle-\(battleId)"
                    )
                }

                // currentBattleId wird erst gesetzt, wenn das Battle wirklich startet –
                // sonst könnte eine neue Anfrage ein laufendes Battle "kapern".
                if route == .incoming {
                    incomingChallenge = (
                        battleId: battleId,
                        fromId: fromId,
                        challengeId: challengeId,
                        name: info.name,
                        category: info.category
                    )
                } else {
                    // Wir sind der Angreifer (auch nach einem Neustart vom Server nachgeliefert)
                    outgoingBattleInfo = (
                        battleId: battleId,
                        opponentId: toId,
                        challengeName: info.name,
                        category: info.category
                    )
                    rematchSent = false
                }

                if info.category != "Wissen" {
                    lastKnowledgeQuestion = nil
                }

                // Zielkoordinate (für Check-In-Spot)
                if let lat = targetLat, let lon = targetLon {
                    currentTargetCoordinate = CLLocationCoordinate2D(latitude: lat, longitude: lon)
                } else {
                    currentTargetCoordinate = nil
                }

                if crossedRematch {
                    rematchSent = false
                    acceptIncomingChallenge()
                }
            }
        }

        // Nach einem Neustart mitten im Battle: Battle-Screen wiederherstellen (BUG-06).
        socket.onBattleRunning = { battleId, fromId, toId, challengeId, challengeText, challengeCategory, status in
            guard fromId == ownPlayerId || toId == ownPlayerId else { return }
            // Kurzer Verbindungsabbruch im Battle-Screen → alles bleibt, wie es ist
            guard !isInBattle, activeFullScreen == .none else { return }
            // Sofort setzen, damit eine gleich folgende Wissensfrage zugeordnet werden kann
            currentBattleId = battleId

            Task { @MainActor in
                let info = await resolveChallengeInfo(id: challengeId, text: challengeText, category: challengeCategory)
                guard currentBattleId == battleId, !isInBattle, activeFullScreen == .none else { return }

                let opponentId = fromId == ownPlayerId ? toId : fromId
                let extras = socket.runningExtras[battleId] ?? RunningBattleExtras()
                incomingChallenge = nil
                outgoingBattleInfo = nil
                activeBattleInfo = (
                    challengeName: info.name,
                    category: info.category,
                    playerA: ownPlayerName,
                    playerB: opponentDisplayName(opponentId, battleId: battleId),
                    opponentId: opponentId
                )
                battleOpponentCharacter = opponentCharacter(opponentId, battleId: battleId)
                // Check-In-Spot braucht den Zielpunkt, sonst landet man im normalen Battle-Screen
                if let lat = extras.targetLatitude, let lon = extras.targetLongitude {
                    currentTargetCoordinate = CLLocationCoordinate2D(latitude: lat, longitude: lon)
                }
                switch BattleRestore.screen(status: status, submitted: extras.submitted) {
                case .waitForResult: activeOverlay = .resultPending
                case .voting:        activeFullScreen = .voting
                case .battle:        activeFullScreen = .battle
                }
            }
        }

        // Realtime: when any player moves, update the nearby list quickly (but throttled).
        socket.onPlayerPositionUpdated = { _, _, _ in
            // Only refresh when we actually know our own location.
            Task { await scheduleNearbyRefreshFromWebSocket() }
        }


        
        socket.onBattleAccepted = { battleId in
            
            print("🔥 onBattleAccepted: battleId:", battleId,
                      "currentBattleId:", currentBattleId as Any,
                      "incomingChallenge:", incomingChallenge as Any,
                      "outgoingBattleInfo:", outgoingBattleInfo as Any)
            // Muss eine unserer offenen Anfragen sein
            let accepted = ChallengeRouter.acceptedRequest(battleId: battleId,
                                                           incomingId: incomingChallenge?.battleId,
                                                           outgoingId: outgoingBattleInfo?.battleId)
            guard accepted != .ignore else { return }
            currentBattleId = battleId

            // Fall A: Wir wurden herausgefordert
            if accepted == .incoming, let challenge = incomingChallenge {
                let opponentName = opponentDisplayName(challenge.fromId, battleId: battleId)
                battleOpponentCharacter = opponentCharacter(challenge.fromId, battleId: battleId)

                activeBattleInfo = (
                    challengeName: challenge.name,
                    category: challenge.category,
                    playerA: ownPlayerName,   // schon ohne Rank
                    playerB: opponentName,    // jetzt auch ohne Rank
                    opponentId: challenge.fromId
                )

                incomingChallenge = nil
                activeFullScreen = .battle
                return
            }


            // Fall B: Wir sind der Angreifer
            if accepted == .outgoing, let outgoing = outgoingBattleInfo {
                let opponentName = opponentDisplayName(outgoing.opponentId, battleId: battleId)
                battleOpponentCharacter = opponentCharacter(outgoing.opponentId, battleId: battleId)

                activeBattleInfo = (
                    challengeName: outgoing.challengeName,
                    category: outgoing.category,
                    playerA: ownPlayerName,
                    playerB: opponentName,
                    opponentId: outgoing.opponentId
                )

                SoundManager.shared.play(.challengeAccepted)
                outgoingBattleInfo = nil
                activeFullScreen = .battle
                return
            }

        }


    
        
        socket.onBattleResult = { data in
            // Only results of our own battle (Ergebnisse fremder Battles ignorieren)
            guard data.isRelevant(ownPlayerId: ownPlayerId, currentBattleId: currentBattleId) else { return }

            // NEU: Punkte/Streak nach Battle neu laden
            reloadOwnPlayerData()
            // Feedback 22.10.: geschaffte Tagesaufgabe gleich am Menü markieren, nicht erst beim nächsten Start
            Task { await refreshQuestBadge() }
            Task { await refreshNemesis() }

            resultData = data
            rematchSent = false
            rematchNotice = nil
            activeFullScreen = .none
            if let sticker = data.winnerSticker, data.didWin(ownPlayerId: ownPlayerId, ownPlayerName: ownPlayerName) {
                StickerCollection.shared.received(sticker.id)
            }

            DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) {
                activeOverlay = .none
                if data.didWin(ownPlayerId: ownPlayerId, ownPlayerName: ownPlayerName) {
                    activeFullScreen = .win
                } else {
                    activeFullScreen = .lose
                }
            }
        }

        
        socket.onBattleRejected = { reason in
            SoundManager.shared.play(.challengeClosed)
            if rematchSent {
                rematchSent = false
                if showRematchNotice(ServerText.localized(reason), canRetry: true, opponentId: rematchTarget?.opponentId) { return }
            }
            showMapBanner(icon: "exclamationmark.triangle.fill", text: ServerText.localized(reason))
        }

        socket.onReplaced = {
            showMapBanner(icon: "iphone.gen3.slash", text: String(localized: "Dein Konto ist gerade auf einem anderen Handy offen."), seconds: 6)
        }

        socket.onReadyForVoting = { battleId in
            currentBattleId = battleId
            activeFullScreen = .voting   // beide springen in Voting-Screen
        }
        
        socket.onBattlePending = { battleId in
            print("🟡 onBattlePending für Battle", battleId)
            currentBattleId = battleId
            activeOverlay = .resultPending
        }

        
        socket.onFriendRequestCreated = { _, fromId, toId in
            friendsInbox.handleRequestCreated(fromId: fromId, toId: toId)
        }

        socket.onFriendRequestUpdated = { _, fromId, toId, status in
            friendsInbox.handleRequestUpdated(fromId: fromId, toId: toId, status: status)
        }

        socket.onEmote = { fromId, event, battleId in
            receiveEmote(from: fromId, event: event, battleId: battleId)
        }

        socket.onStickerStock = { stickerId, count in
            StickerCollection.shared.setCount(count, of: stickerId)
        }

        socket.onGiftReceived = { fromId in
            Task { await StickerCollection.shared.refreshGifts(playerId: ownPlayerId) }
            guard activeFullScreen == .none else { return }
            showMapBanner(icon: "gift.fill", text: String(localized: "\(opponentDisplayName(fromId, battleId: nil)) hat dir ein Geschenk geschickt – tippen zum Öffnen"), seconds: 5) {
                showStickerHub = true
            }
        }

        socket.onBattleUpdatedStatus = { battleId, status in
            print("Battle \(battleId) status updated to \(status)")
            handleBattleClosed(battleId: battleId, status: status)
        }
        
        socket.onKnowledgeQuestion = { battleId, challenge, timeLimit in
            print("📩 Knowledge question erhalten:", battleId, challenge.text)

            guard battleId == currentBattleId else { return }

            let payload = (
                battleId: battleId,
                text: challenge.text,
                choices: challenge.choices ?? [],
                timeLimit: timeLimit
            )

            // 1) State merken
            lastKnowledgeQuestion = payload

            // 2) Notification feuern (für bereits offenen View)
            NotificationCenter.default.post(
                name: .knowledgeQuestionReceived,
                object: nil,
                userInfo: [
                    "battleId": battleId,
                    "text": payload.text,
                    "choices": payload.choices,
                    "timeLimit": payload.timeLimit as Any
                ]
            )
        }

        socket.onQuizQuestion = { question in
            guard question.battleId == currentBattleId else { return }
            quizModel.receive(question)
        }

        socket.onQuizRoundResult = { result in
            guard result.battleId == currentBattleId else { return }
            quizModel.receive(result)
        }

        socket.onQuizOpponentAnswered = { battleId, round in
            quizModel.opponentDidAnswer(battleId: battleId, round: round)
        }

        socket.onOpponentFinished = { battleId in
            guard battleId == currentBattleId else { return }
            opponentFinished = true
        }

        socket.onKnowledgeAnswerFeedback = { battleId, correct in
            guard battleId == currentBattleId else { return }
            NotificationCenter.default.post(
                name: .knowledgeAnswerFeedback,
                object: nil,
                userInfo: ["battleId": battleId, "correct": correct]
            )
        }



    }

    /// Mitten in einem angenommenen Battle (inkl. Voting und "Ergebnis wird berechnet").
    /// Bewusst nicht über activeBattleInfo: das bleibt nach dem Ergebnis gesetzt.
    private var isInBattle: Bool {
        activeFullScreen == .battle || activeFullScreen == .voting || activeOverlay == .resultPending
    }

    @MainActor
    private func loadRankColors() async {
        do {
            let ranks = try await rankService.loadRanks()
            rankColorsByName = Dictionary(uniqueKeysWithValues: ranks.map { ($0.name, $0.uiColor) })
            allRanks = ranks
        } catch {
            print("Fehler beim Laden der Rank-Farben:", error)
        }
    }

    private func rankColor(for rankName: String) -> Color {
        // Backend returns "Unranked" for players whose points fall outside every
        // configured rank range (e.g. after dropping below 0). Give that a neutral
        // color instead of silently reusing red, which already belongs to two
        // real ranks (Punchbag, Brawler) and would otherwise read as a random
        // rank rather than "no rank data".
        rankColorsByName[rankName] ?? .gray
    }

    /// Zurück zur Karte ohne Ergebnis
    private func leaveBattle() {
        activeFullScreen = .none
        activeOverlay = .none
        activeBattleInfo = nil
        currentBattleId = nil
    }

    /// Offene Fenster schließen: SwiftUI zeigt das Battle sonst erst, wenn man sie selbst zumacht.
    private func closeSheets() {
        afterShop = nil
        afterProfile = nil
        emotePickerTarget = nil
        crowdChooser = nil
        showChallengeView = false
        showShop = false
        showProfile = false
        showStickerHub = false
        showTrophyRoad = false
        showCharacterEditor = false
        showQuests = false
    }

    @MainActor
    /// A request ended before the battle started (abgelehnt / abgebrochen / abgelaufen).
    private func handleBattleClosed(battleId: Int64, status: String) {
        // Laufendes Battle ohne Fortschritt vom Backend abgebrochen (keine Punkte)
        if status == "ABANDONED" {
            guard currentBattleId == battleId else { return }
            leaveBattle()
            SoundManager.shared.play(.challengeClosed)
            showMapBanner(icon: "clock.badge.xmark", text: String(localized: "Battle abgebrochen – zu lange keine Aktion, keine Punkte"))
            return
        }

        let closedStatuses = ["DECLINED", "CANCELLED", "EXPIRED"]
        guard closedStatuses.contains(status) else { return }

        NotificationManager.shared.removeNotification(identifier: "battle-\(battleId)")

        // „Annehmen“ kam zu spät: Der Battle-Bildschirm ist schon offen, am Server gibt es das Battle nicht
        if currentBattleId == battleId, isInBattle {
            leaveBattle()
            SoundManager.shared.play(.challengeClosed)
            showMapBanner(icon: "clock.badge.xmark", text: status == "CANCELLED"
                          ? String(localized: "Challenge wurde zurückgezogen") : String(localized: "Challenge ist abgelaufen"))
            return
        }

        if let incoming = incomingChallenge, incoming.battleId == battleId {
            withAnimation { incomingChallenge = nil }
            if currentBattleId == battleId { currentBattleId = nil }
            if status == "CANCELLED" {
                SoundManager.shared.play(.challengeClosed)
                let text = String(localized: "Challenge wurde zurückgezogen")
                if !showRematchNotice(text, canRetry: true, opponentId: incoming.fromId) {
                    showMapBanner(icon: "xmark.circle.fill", text: text)
                }
            } else if status == "EXPIRED" {
                let text = String(localized: "Challenge ist abgelaufen")
                if !showRematchNotice(text, canRetry: true, opponentId: incoming.fromId) {
                    showMapBanner(icon: "clock.badge.xmark", text: text)
                }
            }
            return
        }

        if let outgoing = outgoingBattleInfo, outgoing.battleId == battleId {
            withAnimation { outgoingBattleInfo = nil }
            if currentBattleId == battleId { currentBattleId = nil }
            SoundManager.shared.play(.challengeClosed)
            switch status {
            case "DECLINED":
                let text = String(localized: "Challenge wurde abgelehnt")
                if !showRematchNotice(text, canRetry: false, opponentId: outgoing.opponentId) {
                    showMapBanner(icon: "hand.raised.fill", text: text)
                }
            case "EXPIRED":
                let text = String(localized: "Keine Antwort – Challenge abgelaufen")
                if !showRematchNotice(text, canRetry: true, opponentId: outgoing.opponentId) {
                    showMapBanner(icon: "clock.badge.xmark", text: text)
                }
            default: break
            }
        }
    }

    private func preloadChallenges() async {
        let categories = ["Fitness", "Mutprobe", "Wissen", "iPhone", "Customer"]
        var loadedChallenges: [ChallengeDTO] = []

        for category in categories {
            do {
                let challenges = try await challengesService.loadCategoryChallenges(category: category)
                loadedChallenges.append(contentsOf: challenges)
            } catch {
                print("Fehler beim Laden der Kategorie \(category):", error)
            }
        }

        allChallenges = loadedChallenges
        print("AllChallenges geladen, Anzahl:", allChallenges.count)
    }

    private func scheduleNearbyRefreshFromWebSocket() async {
        let now = Date()
        if let last = lastWsNearbyRefreshAt, now.timeIntervalSince(last) < 2.0 {
            return
        }
        lastWsNearbyRefreshAt = now

        wsNearbyRefreshTask?.cancel()
        wsNearbyRefreshTask = Task {
            // Debounce bursts of WS events
            try? await Task.sleep(nanoseconds: 350_000_000) // 0.35s
            guard !Task.isCancelled else { return }
            if let loc = ownCoordinate {
                await refreshNearbyPlayers(at: loc)
            }
        }
    }

    /// Handles updates of the user location and refreshes nearby players.
    private func handleLocation(_ userLoc: CLLocationCoordinate2D?) {
        guard let userLoc = userLoc else { return }

        /// Make the camera follow the player.
        ownCoordinate = userLoc
        loadHotspotsIfNeeded()
        announceHotspotIfNear()
        if !hasCenteredOnUser {
            hasCenteredOnUser = true
            isFollowingUser = true
        }

        guard isFollowingUser else { return }
        guard hasCapturedInitialZoom else { return }
        // Während der Spieler die Karte dreht oder zoomt, nicht dazwischenfunken
        guard dragStartCamera == nil, !twoFingerGesture else {
            Task { await refreshNearbyPlayers(at: userLoc) }
            return
        }

        // Die wirklich sichtbare Kamera nehmen: nach einer Drehung durch den Spieler ist position.camera leer –
        // dann würde die Karte bei jedem Standort-Update wieder nach Norden springen
        let currentCamera = lastMapCamera ?? position.camera
        let heading = currentCamera?.heading ?? 0
        let pitch = MapView.mapPitch  // immer schräg – MapKit meldet manchmal 0° (Draufsicht), das darf sich nicht festsetzen
        if let distance = currentCamera?.distance {
            currentZoomDistance = distance
        }

        isProgrammaticCameraUpdate = true
        position = .camera(
            MapCamera(
                centerCoordinate: userLoc,
                distance: currentZoomDistance,
                heading: heading,
                pitch: pitch
            )
        )
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
            isProgrammaticCameraUpdate = false
        }

        Task { await refreshNearbyPlayers(at: userLoc) }
    }

    @MainActor
    private func refreshNearbyPlayers(at coordinate: CLLocationCoordinate2D) async {
        do {
            let (players, total) = try await playerService.loadNearbyWithTotal(
                latitude: coordinate.latitude,
                longitude: coordinate.longitude,
                radius: 200.0
            )
            nearbyTotal = total

            // Der eigene Spieler kommt mit – der hat schon seinen eigenen Pin
            let updated = players.filter { $0.id != ownPlayerId && MapPlayerFilter.isVisible(name: $0.name) }.compactMap { p -> PlayerAnnotation? in
                guard let lat = p.latitude, let lon = p.longitude else { return nil }
                return PlayerAnnotation(
                    playerId: p.id,
                    coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon),
                    title: "\(p.name) · \(p.rankName)",
                    rankName: p.rankName,
                    character: GameCharacter.from(serverId: p.character),
                    goldFrame: p.goldFrame ?? false,
                    bounty: p.bounty ?? false,
                    level: p.characterLevel ?? 1
                )
            }
            // Spieler gleiten zur neuen Position statt zu springen
            withAnimation(.easeInOut(duration: 0.8)) { annotations = updated }
            announceArrivals(updated)

            if let me = players.first(where: { $0.id == ownPlayerId }) {
                ownPlayerName = me.name
                ownHasBounty = me.bounty ?? false
                ownCharacterLevel = me.characterLevel ?? 1
            }
        } catch {
            print("Fehler beim Laden der Nearby Players", error)
        }
    }

    /// Ein Finger: Der Finger dreht sich um die Kartenmitte, die Karte dreht sich mit (Kamera bleibt auf dem Spieler).
    private func handleOneFingerRotation(_ value: DragGesture.Value) {
        guard !twoFingerGesture, let ownCoordinate, mapSize != .zero else { return }
        let center = CGPoint(x: mapSize.width / 2, y: mapSize.height / 2)
        if dragStartCamera == nil {
            dragStartCamera = lastMapCamera ?? position.camera
            dragLastAngle = MapRotation.angle(of: value.startLocation, around: center)
            dragTurned = 0
        }
        guard let start = dragStartCamera else { return }
        let angle = MapRotation.angle(of: value.location, around: center)
        // ganz nahe der Mitte springt der Winkel – diese Bewegung zählt nicht
        if hypot(value.location.x - center.x, value.location.y - center.y) > MapRotation.deadZone,
           let last = dragLastAngle {
            dragTurned += MapRotation.shortestDelta(from: last, to: angle)
        }
        dragLastAngle = angle

        isProgrammaticCameraUpdate = true
        var transaction = Transaction()
        transaction.disablesAnimations = true
        withTransaction(transaction) {
            position = .camera(MapCamera(centerCoordinate: ownCoordinate,
                                         distance: start.distance,
                                         heading: MapRotation.heading(start: start.heading, turnedDegrees: dragTurned),
                                         pitch: MapView.mapPitch))
        }
    }

    private func endOneFingerRotation() {
        dragStartCamera = nil
        dragLastAngle = nil
        dragTurned = 0
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) { isProgrammaticCameraUpdate = false }
    }

    private func startTwoFingerGesture() {
        guard !twoFingerGesture else { return }
        twoFingerGesture = true
        // ein angefangenes Ein-Finger-Drehen beenden, sonst kämpfen beide um die Kamera
        if dragStartCamera != nil { endOneFingerRotation() }
    }

    /// Spieler wieder in die Mitte, Zoom und Drehung bleiben.
    private func recenter(on coordinate: CLLocationCoordinate2D, keeping camera: MapCamera) {
        isFollowingUser = true
        isProgrammaticCameraUpdate = true
        withAnimation(.easeOut(duration: 0.3)) {
            position = .camera(MapCamera(centerCoordinate: coordinate, distance: camera.distance,
                                         heading: camera.heading, pitch: MapView.mapPitch))
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
            isProgrammaticCameraUpdate = false
        }
    }

    private func showTapMark(at location: CGPoint) {
        let mark = MapTapMark(location: location)
        mapTaps.append(mark)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.8) {
            mapTaps.removeAll { $0.id == mark.id }
        }
    }

    private func seedInitialZoom() {
        guard !hasCapturedInitialZoom else { return }
        if let distance = position.camera?.distance {
            currentZoomDistance = distance
            hasCapturedInitialZoom = true
            return
        }

        DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) {
            guard !hasCapturedInitialZoom else { return }
            if let distance = position.camera?.distance {
                currentZoomDistance = distance
                hasCapturedInitialZoom = true
            }
        }
    }

    private func cleanPlayerName(_ title: String) -> String {
        let trimmed = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let separator = " · "
        if trimmed.contains(separator) {
            return trimmed.components(separatedBy: separator).first ?? trimmed
        }
        return trimmed
    }
}

/// Drehen mit einem Finger: Die Karte folgt dem Finger, der sich um die Kartenmitte bewegt (wie Pokémon GO).
enum MapRotation {
    /// Näher an der Mitte als so viele Punkt: Winkel zu unruhig, zählt nicht
    static let deadZone: CGFloat = 50

    /// Winkel des Punkts um die Mitte in Grad (Bildschirm-Koordinaten: im Uhrzeigersinn wachsend).
    static func angle(of point: CGPoint, around center: CGPoint) -> Double {
        atan2(Double(point.y - center.y), Double(point.x - center.x)) * 180 / .pi
    }

    /// Kleinster Unterschied zwischen zwei Winkeln (−180…180), damit es beim Übergang 180/−180 nicht springt.
    static func shortestDelta(from: Double, to: Double) -> Double {
        var d = (to - from).truncatingRemainder(dividingBy: 360)
        if d > 180 { d -= 360 }
        if d < -180 { d += 360 }
        return d
    }

    /// Finger im Uhrzeigersinn → Karte dreht im Uhrzeigersinn mit (Blickrichtung nimmt ab), 0…360.
    static func heading(start: Double, turnedDegrees: Double) -> Double {
        let h = (start - turnedDegrees).truncatingRemainder(dividingBy: 360)
        return h < 0 ? h + 360 : h
    }
}

/// Eine Stelle, auf die getippt wurde.
struct MapTapMark: Identifiable {
    let id = UUID()
    let location: CGPoint
}

/// Welle an der getippten Stelle: Punkt + zwei Ringe, die sich ausbreiten und verblassen.
private struct MapTapRipple: View {
    @State private var expanded = false

    var body: some View {
        ZStack {
            ForEach(0..<2, id: \.self) { ring in
                Circle()
                    .stroke(Color.challengrYellow, lineWidth: 3)
                    .frame(width: 70, height: 70)
                    .scaleEffect(expanded ? 1 : 0.15)
                    .opacity(expanded ? 0 : 0.9)
                    .animation(.easeOut(duration: 0.55).delay(Double(ring) * 0.12), value: expanded)
            }
            Circle()
                .fill(Color.challengrYellow)
                .frame(width: 12, height: 12)
                .shadow(color: .black.opacity(0.3), radius: 2)
                .scaleEffect(expanded ? 0.4 : 1)
                .opacity(expanded ? 0 : 1)
                .animation(.easeOut(duration: 0.6), value: expanded)
        }
        .onAppear { expanded = true }
    }
}

private struct MapInfoBanner: View {
    let icon: String
    let text: String
    var tappable = false

    var body: some View {
        HStack(spacing: 10) {
            Image(systemName: icon)
                .gameFont(.headline, .black)
                .foregroundColor(.challengrDark)

            Text(text)
                .gameFont(.body, .bold)
                .foregroundColor(.challengrDark)
                .lineLimit(2)
                .minimumScaleFactor(0.75)

            Spacer(minLength: 0)

            if tappable {
                Image(systemName: "chevron.right")
                    .gameFont(.small, .black)
                    .foregroundColor(.challengrDark.opacity(0.7))
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: GameRadius.medium, style: .continuous)
                .fill(Color.challengrYellow)
                .shadow(color: .black.opacity(0.18), radius: 8, x: 0, y: 4)
        )
        .padding(.horizontal, 16)
    }
}
