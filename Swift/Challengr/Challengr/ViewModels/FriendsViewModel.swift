import Foundation
import CoreLocation
import Combine

@MainActor
final class FriendsViewModel: ObservableObject {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    @Published var friends: [PlayerDTO] = []
    /// Erst danach heißt eine leere Liste wirklich „keine Freunde“ bzw. „niemand in der Nähe“
    @Published private(set) var hasLoaded = false
    @Published var nearbyPlayers: [PlayerDTO] = []
    @Published var incomingGifts: [FriendGiftDTO] = []
    /// Kurze Erfolgsmeldung (z. B. Geschenk verschickt)
    @Published var infoText: String? = nil
    @Published var pendingOutgoingToPlayerIds: Set<String> = []
    @Published var isLoadingNearby = false
    @Published var errorText: String? = nil

    @Published var incomingRequest: FriendRequestDTO? = nil
    @Published var incomingSignal: Int = 0
    private var lastSeenIncomingRequestKey: String? = nil

    private let playerService = PlayerLocationService()
    private let friendsService = FriendsService()

    // Keep the last used inputs so we can refresh after actions (accept/remove/send)
    private var lastOwnPlayerId: String? = nil
    private var lastCoordinate: CLLocationCoordinate2D? = nil
    private var lastRadiusMeters: Double? = nil

    func loadAll(ownPlayerId: String, coordinate: CLLocationCoordinate2D?, radiusMeters: Double) async {
        isLoadingNearby = true
        errorText = nil
        defer { isLoadingNearby = false }

        lastOwnPlayerId = ownPlayerId
        lastCoordinate = coordinate
        lastRadiusMeters = radiusMeters

        do {
            // Friends
            let friendIds = try await friendsService.loadFriends(playerId: ownPlayerId).map { $0.playerId }
            var friendDTOs: [PlayerDTO] = []
            for id in friendIds {
                if let dto = try? await playerService.loadPlayerById(id: id) {
                    friendDTOs.append(dto)
                }
            }
            let friendIdSet = Set(friendDTOs.map { $0.id })

            // "In der Nähe" nur mit Standort – der Rest der Seite geht auch ohne (BUG-13)
            var players: [PlayerDTO] = []
            if let coordinate {
                players = try await playerService.loadNearbyPlayers(
                    currentPlayerId: ownPlayerId,
                    latitude: coordinate.latitude,
                    longitude: coordinate.longitude,
                    radius: radiusMeters
                )
            }
            // Fremde Profile kommen ohne Standort (Datenschutz); ist ein Freund in der Nähe,
            // liefert "nearby" seine gerundete Position – daraus entsteht "In deiner Nähe".
            let nearbyById = Dictionary(players.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
            friends = friendDTOs.map { nearbyById[$0.id] ?? $0 }
            // Exclude already-friended players (and ourselves) from the nearby suggestions.
            nearbyPlayers = players.filter { !friendIdSet.contains($0.id) && $0.id != ownPlayerId }
            hasLoaded = true

            let outgoing = try await friendsService.loadOutgoingPendingRequests(playerId: ownPlayerId)
            pendingOutgoingToPlayerIds = Set(outgoing.map { $0.toPlayerId })

            incomingGifts = try await friendsService.loadIncomingGifts(playerId: ownPlayerId)
            StickerCollection.shared.setPendingGifts(incomingGifts.count)

            await pollIncomingOnce(playerId: ownPlayerId)
        } catch {
            errorText = String(localized: "Fehler beim Laden: \(error.localizedDescription)")
        }
    }

    func pollIncomingOnce(playerId: String) async {
        do {
            let incoming = try await friendsService.loadIncomingPendingRequests(playerId: playerId)
            if let newest = incoming.first {
                let key = "\(newest.id)-\(newest.createdAt)"
                if lastSeenIncomingRequestKey != key || incomingRequest == nil {
                    lastSeenIncomingRequestKey = key
                    incomingRequest = newest
                    incomingSignal += 1
                }
            }
        } catch {
            print("Incoming friend requests poll failed:", error)
        }
    }

    /// `false` = nicht angekommen. Danach `refreshIfPossible()`, sobald das Popup zu ist: Es bringt die nächste offene Anfrage.
    func answerIncoming(requestId: Int64, accept: Bool) async -> Bool {
        do {
            if accept {
                try await friendsService.acceptRequest(requestId: requestId)
                SoundManager.shared.play(.friendAccepted)
            } else {
                try await friendsService.declineRequest(requestId: requestId)
            }
            return true
        } catch {
            print("Answer friend request failed:", error)
            return false
        }
    }

    /// Popup ist zu: Die nächste Abfrage meldet die neueste offene Anfrage wieder.
    func forgetIncoming() { incomingRequest = nil }

    func removeFriend(ownPlayerId: String, friendId: String) async {
        errorText = nil
        do {
            try await friendsService.removeFriend(playerId: ownPlayerId, friendId: friendId)
            friends.removeAll(where: { $0.id == friendId })
            // Refresh so nearby list updates immediately.
            await refreshIfPossible()
        } catch {
            errorText = String(localized: "Konnte Freund nicht entfernen: \(error.localizedDescription)")
        }
    }

    func sendRequest(ownPlayerId: String, to playerId: String) async {
        errorText = nil
        guard !pendingOutgoingToPlayerIds.contains(playerId) else { return }

        do {
            try await friendsService.sendFriendRequest(from: ownPlayerId, to: playerId)
            pendingOutgoingToPlayerIds.insert(playerId)
            // Refresh outgoing state (in case backend already had a request)
            await refreshIfPossible()
        } catch {
            errorText = String(localized: "Konnte Anfrage nicht senden: \(error.localizedDescription)")
        }
    }

    func sendGift(ownPlayerId: String, to playerId: String, name: String) async {
        errorText = nil
        infoText = nil
        do {
            try await friendsService.sendGift(from: ownPlayerId, to: playerId)
            SoundManager.shared.play(.giftSent)
            infoText = String(localized: "Geschenk an \(name) geschickt – drin ist ein zufälliger Sticker.")
            await refreshIfPossible()
        } catch GiftError.alreadySentToday {
            errorText = GiftError.alreadySentToday.errorDescription
        } catch {
            errorText = String(localized: "Konnte Geschenk nicht senden: \(error.localizedDescription)")
        }
    }

    /// Eigenen Sticker gezielt an einen Freund verschenken (kostet einen aus der Sammlung)
    func sendSticker(_ sticker: Sticker, ownPlayerId: String, to playerId: String, name: String) async -> Bool {
        errorText = nil
        infoText = nil
        do {
            try await friendsService.sendGift(from: ownPlayerId, to: playerId, stickerId: sticker.id)
            StickerCollection.shared.used(sticker.id)
            SoundManager.shared.play(.giftSent)
            infoText = String(localized: "„\(sticker.label)“ an \(name) verschenkt.")
            return true
        } catch {
            errorText = (error as? GiftError)?.errorDescription ?? String(localized: "Konnte Sticker nicht verschenken: \(error.localizedDescription)")
            return false
        }
    }

    struct OpenedGift {
        let sticker: Sticker?
        /// Vom Absender ausgesucht statt Zufall
        let chosen: Bool
    }

    /// Geschenk öffnen: der Sticker darin kommt in die Sammlung; nil = ging nicht
    func claimGift(giftId: Int64, ownPlayerId: String) async -> OpenedGift? {
        errorText = nil
        do {
            let gift = try await friendsService.claimGift(giftId: giftId, playerId: ownPlayerId)
            SoundManager.shared.play(.giftClaimed)
            let sticker = Stickers.byId(gift?.stickerId)
            if let sticker { StickerCollection.shared.received(sticker.id) }
            await refreshIfPossible()
            return OpenedGift(sticker: sticker, chosen: gift?.fromCollection ?? false)
        } catch {
            errorText = String(localized: "Konnte Geschenk nicht öffnen: \(error.localizedDescription)")
            return nil
        }
    }

    func refreshIfPossible() async {
        guard let pid = lastOwnPlayerId,
              let radius = lastRadiusMeters else { return }

        await loadAll(ownPlayerId: pid, coordinate: lastCoordinate, radiusMeters: radius)
    }
}
