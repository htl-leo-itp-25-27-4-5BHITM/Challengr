package boundary;

import io.quarkus.security.Authenticated;
import security.CurrentPlayer;
import boundary.dto.FriendRequestCreateDTO;
import boundary.dto.FriendRequestDTO;
import boundary.dto.FriendDTO;
import boundary.dto.FriendGiftCreateDTO;
import boundary.dto.FriendGiftDTO;
import control.FriendRequestRepository;
import control.FriendGiftRepository;
import control.FriendshipRepository;
import control.BanEnforcementService;
import entity.FriendRequest;
import entity.FriendGift;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

@Path("/api/friends")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Authenticated // A2: alles nur im eigenen Namen
public class FriendRequestResource {

    @Inject
    CurrentPlayer me;

    @Inject
    control.BlockRepository blocks;

    @Inject
    control.PlayerRepository players;

    @Inject
    FriendRequestRepository friendRequestRepository;

    @Inject
    FriendshipRepository friendshipRepository;

    @Inject
    FriendGiftRepository friendGiftRepository;

    @Inject
    control.PushService push;

    @Inject
    BanEnforcementService banEnforcement;

    private void enforceNotBanned() {
        banEnforcement.assertNotBanned(me.id());
    }

    @POST
    @Path("/requests")
    public FriendRequestDTO createRequest(FriendRequestCreateDTO dto) {
        enforceNotBanned();
        if (dto == null) {
            throw new WebApplicationException("Missing body", 400);
        }
        me.requireSelf(dto.fromPlayerId());
        if (blocks.blockedEitherWay(dto.fromPlayerId(), dto.toPlayerId())) {
            throw new WebApplicationException("Dieser Spieler ist nicht erreichbar", 403);
        }
        // Z. B. QR-Code eines gelöschten Kontos oder ein fremder Code (WLAN), den ältere iPhone-Apps als ID schicken
        if (dto.toPlayerId() != null && players.findById(dto.toPlayerId()) == null) {
            throw new WebApplicationException("Spieler nicht gefunden", 404);
        }
        // Sonst bekäme ein bestehender Freund erneut eine Anfrage (z. B. über die Karte oder die Suche)
        if (friendshipRepository.areFriends(dto.fromPlayerId(), dto.toPlayerId())) {
            throw new WebApplicationException("Ihr seid schon Freunde", 409);
        }
        FriendRequest request;
        try {
            request = friendRequestRepository.create(dto.fromPlayerId(), dto.toPlayerId());
        } catch (IllegalArgumentException ex) {
            // z. B. Anfrage an sich selbst – gab vorher 500
            throw new WebApplicationException(ex.getMessage(), 400);
        }
        GameSocket.emitFriendRequestCreated(request.getId(), request.getFromPlayerId(), request.getToPlayerId());
        push.friendRequest(request.getToPlayerId(), request.getFromPlayerId());
        return toDTO(request);
    }

    @GET
    @Path("/requests/outgoing")
    public List<FriendRequestDTO> outgoing(@QueryParam("playerId") String playerId) {
        if (playerId == null || playerId.isBlank()) {
            throw new WebApplicationException("playerId is required", 400);
        }
        me.requireSelf(playerId);
        return friendRequestRepository.findOutgoing(playerId).stream().map(this::toDTO).toList();
    }

    @GET
    @Path("/requests/incoming")
    public List<FriendRequestDTO> incoming(@QueryParam("playerId") String playerId) {
        if (playerId == null || playerId.isBlank()) {
            throw new WebApplicationException("playerId is required", 400);
        }
        me.requireSelf(playerId);
        return friendRequestRepository.findIncoming(playerId).stream().map(this::toDTO).toList();
    }

    @POST
    @Path("/requests/{id}/accept")
    public FriendRequestDTO accept(@PathParam("id") Long id) {
        enforceNotBanned();
        requirePendingForRecipient(id);
        FriendRequest updated = friendRequestRepository.updateStatus(id, FriendRequest.Status.ACCEPTED);
        if (updated == null) {
            throw new WebApplicationException("Request not found", 404);
        }

        // Persist the actual friendship relation.
        friendshipRepository.createIfMissing(updated.getFromPlayerId(), updated.getToPlayerId());

        // Beide haben einander gefragt: Die Gegenanfrage ist damit auch erledigt
        FriendRequest reverse = friendRequestRepository.closePending(updated.getToPlayerId(), updated.getFromPlayerId(), FriendRequest.Status.ACCEPTED);

        GameSocket.emitFriendRequestUpdated(updated.getId(), updated.getFromPlayerId(), updated.getToPlayerId(), updated.getStatus().name());
        if (reverse != null) {
            GameSocket.emitFriendRequestUpdated(reverse.getId(), reverse.getFromPlayerId(), reverse.getToPlayerId(), reverse.getStatus().name());
        }
        push.friendAccepted(updated.getFromPlayerId(), updated.getToPlayerId());

        return toDTO(updated);
    }

    @POST
    @Path("/requests/{id}/decline")
    public FriendRequestDTO decline(@PathParam("id") Long id) {
        enforceNotBanned();
        requirePendingForRecipient(id);
        FriendRequest updated = friendRequestRepository.updateStatus(id, FriendRequest.Status.DECLINED);
        if (updated == null) {
            throw new WebApplicationException("Request not found", 404);
        }
        GameSocket.emitFriendRequestUpdated(updated.getId(), updated.getFromPlayerId(), updated.getToPlayerId(), updated.getStatus().name());
        return toDTO(updated);
    }

    @GET
    @Path("/list")
    public List<FriendDTO> listFriends(@QueryParam("playerId") String playerId) {
        enforceNotBanned();
        if (playerId == null || playerId.isBlank()) {
            throw new WebApplicationException("playerId is required", 400);
        }
        me.requireSelf(playerId);
        return friendshipRepository.listFriendIds(playerId).stream().map(FriendDTO::new).toList();
    }

    @POST
    @Path("/gifts")
    public FriendGiftDTO createGift(FriendGiftCreateDTO dto) {
        enforceNotBanned();
        if (dto == null) {
            throw new WebApplicationException("Missing body", 400);
        }
        me.requireSelf(dto.fromPlayerId());
        if (!friendshipRepository.areFriends(dto.fromPlayerId(), dto.toPlayerId())) {
            throw new WebApplicationException("Gift can only be sent to friends", 400);
        }
        String stickerId = dto.stickerId();
        FriendGift gift;
        if (stickerId != null) {
            // Eigenen Sticker verschenken: kostet einen aus der Sammlung, darum ohne Tages-Grenze
            if (!control.StickerCatalog.FALLBACK.containsKey(stickerId)) {
                throw new WebApplicationException("Unbekannter Sticker", 400);
            }
            try {
                gift = friendGiftRepository.create(dto.fromPlayerId(), dto.toPlayerId(), stickerId);
            } catch (IllegalStateException ex) {
                throw new WebApplicationException(ex.getMessage(), 409);
            }
        } else {
            // Eins pro Freund und Tag (Wiener Zeit) – sonst könnten sich zwei Freunde endlos Sticker zuschieben
            java.time.Instant today = java.time.LocalDate.now(control.HotspotCatalog.ZONE).atStartOfDay(control.HotspotCatalog.ZONE).toInstant();
            gift = friendGiftRepository.createOnceSince(dto.fromPlayerId(), dto.toPlayerId(), today);
            if (gift == null) {
                throw new WebApplicationException("Heute schon ein Geschenk an diesen Freund geschickt", 429);
            }
        }
        GameSocket.emitGiftReceived(gift.getFromPlayerId(), gift.getToPlayerId());
        push.gift(gift.getToPlayerId(), gift.getFromPlayerId());
        return toDTO(gift);
    }

    @GET
    @Path("/gifts/incoming")
    public List<FriendGiftDTO> incomingGifts(@QueryParam("playerId") String playerId) {
        enforceNotBanned();
        if (playerId == null || playerId.isBlank()) {
            throw new WebApplicationException("playerId is required", 400);
        }
        me.requireSelf(playerId);
        return friendGiftRepository.findIncomingPending(playerId).stream().map(this::toDTO).toList();
    }

    @POST
    @Path("/gifts/{id}/claim")
    public FriendGiftDTO claimGift(@PathParam("id") Long id, @QueryParam("playerId") String playerId) {
        enforceNotBanned();
        if (playerId == null || playerId.isBlank()) {
            throw new WebApplicationException("playerId is required", 400);
        }
        me.requireSelf(playerId);
        try {
            FriendGift updated = friendGiftRepository.claim(id, playerId);
            if (updated == null) {
                throw new WebApplicationException("Gift not found", 404);
            }
            return toDTO(updated);
        } catch (IllegalArgumentException ex) {
            throw new WebApplicationException(ex.getMessage(), 400);
        }
    }

    @DELETE
    @Path("/remove")
    public void removeFriend(@QueryParam("playerId") String playerId,
                             @QueryParam("friendId") String friendId) {
        enforceNotBanned();
        if (playerId == null || playerId.isBlank() || friendId == null || friendId.isBlank()) {
            throw new WebApplicationException("playerId and friendId are required", 400);
        }
        me.requireSelf(playerId);
        boolean removed = friendshipRepository.remove(playerId, friendId);
        if (!removed) {
            throw new WebApplicationException("Friendship not found", 404);
        }
        // Eine liegen gebliebene Anfrage würde die beiden sonst ohne neue Zustimmung wieder befreunden
        friendRequestRepository.closePending(playerId, friendId, FriendRequest.Status.DECLINED);
        friendRequestRepository.closePending(friendId, playerId, FriendRequest.Status.DECLINED);

        GameSocket.emitFriendRemoved(playerId, friendId);
    }

    @GET
    @Path("/requests/incoming/count")
    public long incomingCount(@QueryParam("playerId") String playerId) {
        enforceNotBanned();
        if (playerId == null || playerId.isBlank()) {
            throw new WebApplicationException("playerId is required", 400);
        }
        me.requireSelf(playerId);
        return friendRequestRepository.findIncoming(playerId).size();
    }

    /** Annehmen/Ablehnen darf nur der Empfänger, und nur solange die Anfrage offen ist. */
    private void requirePendingForRecipient(Long requestId) {
        FriendRequest request = friendRequestRepository.findById(requestId);
        if (request == null) {
            throw new WebApplicationException("Request not found", 404);
        }
        me.requireSelf(request.getToPlayerId());
        // Sonst könnte man nach dem Entfernen die alte Anfrage erneut annehmen und wäre ohne Zustimmung wieder befreundet
        if (request.getStatus() != FriendRequest.Status.PENDING) {
            throw new WebApplicationException("Anfrage ist schon erledigt", 409);
        }
    }

    private FriendRequestDTO toDTO(FriendRequest r) {
        return new FriendRequestDTO(
                r.getId(),
                r.getFromPlayerId(),
                r.getToPlayerId(),
                r.getStatus(),
                r.getCreatedAt()
        );
    }

    private FriendGiftDTO toDTO(FriendGift g) {
        return new FriendGiftDTO(
                g.getId(),
                g.getFromPlayerId(),
                g.getToPlayerId(),
                g.getStatus(),
                g.getCreatedAt(),
                g.getClaimedAt(),
                // Inhalt bleibt bis zum Öffnen eine Überraschung
                g.getStatus() == FriendGift.Status.CLAIMED ? g.getStickerId() : null,
                g.isFromCollection()
        );
    }
}
