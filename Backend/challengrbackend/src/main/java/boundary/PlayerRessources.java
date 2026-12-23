package boundary;

import boundary.dto.NearbyRequest;
import boundary.dto.PlayerDTO;
import boundary.dto.PlayerPointsHistoryDTO;
import boundary.dto.PlayerLoudnessBestDTO;
import boundary.dto.PlayerProfileDTO;
import control.CharacterCatalog;
import control.PlayerRepository;
import entity.Battle;
import entity.MapVisibility;
import entity.Player;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import control.LocationPrivacy;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import security.CurrentPlayer;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Map;

@Path("/api/players")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
@Authenticated // A2: nur mit Login; schreibende Aktionen nur aufs eigene Konto (CurrentPlayer)
public class PlayerRessources {

    private static final ObjectMapper mapper = new ObjectMapper();

    @Inject
    control.CharacterLevel characterLevel;

    @Inject
    control.ActivityTracker activity;

    @Inject
    PlayerRepository playerRepository;

    @Inject
    BattleService battleService;

    @Inject
    control.HotspotRepository hotspotRepository;

    @Inject
    EntityManager em;

    @Inject
    CurrentPlayer me;

    @Inject
    control.AccountDeletionService accountDeletion;

    @Inject
    control.BlockRepository blockRepository;

    @Inject
    control.QuestService questService;

    @Inject
    control.FriendshipRepository friendships;

    /** Alle Spieler inkl. Standort – nur für Admins (Dashboard). */
    @GET
    @RolesAllowed(CurrentPlayer.ADMIN_ROLE)
    public List<Player> findAllPlayers() {
        return playerRepository.getAllPlayers();
    }

    /** Eigenes Konto anlegen: die ID ist immer die aus dem Login (Keycloak "sub"). */
    @POST
    @Transactional
    public PlayerDTO createPlayer(Player body) {
        String id = me.id();
        if (body != null && body.getId() != null && !body.getId().isBlank() && !body.getId().equals(id)) {
            throw new ForbiddenException("Nur das eigene Konto kann angelegt werden");
        }
        // Nur Name und Position übernehmen – Punkte, Trophäen, Sperren usw. setzt nie der Client
        Player clean = new Player();
        clean.setId(id);
        String name = body == null ? null : body.getName();
        // B2: anstößige Namen (kommen aus der Keycloak-Registrierung) werden ersetzt
        clean.setName(control.NameFilter.isOffensive(name) ? control.NameFilter.replacementFor(id) : name);
        if (body != null) {
            clean.setLatitude(body.getLatitude());
            clean.setLongitude(body.getLongitude());
        }
        clean.setLastSeenAt(java.time.Instant.now());
        Player saved = playerRepository.createPlayer(clean);
        activity.seen(saved.getId());
        return toOwnDTO(saved);
    }

    @PUT
    public void updatePlayerPos(Player player) {
        if (player == null || player.getId() == null) throw new WebApplicationException("player id fehlt", 400);
        me.requireSelf(player.getId());
        playerRepository.updatePlayerPos(player);
    }

    @PUT
    @Path("/{id}")
    @Transactional
    public PlayerDTO updatePlayer(@PathParam("id") String id, PlayerDTO dto) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }

        // Der Name wird hier bewusst ignoriert: die App schickt bei jedem Standort-Update den
        // Keycloak-Benutzernamen mit. Umbenennen geht nur über PUT /{id}/name.

        double oldLat = player.getLatitude();
        double oldLon = player.getLongitude();

        if (dto.latitude() != null && dto.longitude() != null) {
            player.setLatitude(dto.latitude());
            player.setLongitude(dto.longitude());
        }
        player.setLastSeenAt(java.time.Instant.now());
        activity.seen(player.getId());
        // Punkte kommen aus Battles → hier NICHT setzen

        // Realtime: nur Spieler in der Nähe (alte + neue Position) informieren, damit sie den
        // Spieler kommen und gehen sehen – unsichtbare Spieler verraten nichts.
        // Bei vielen Spielern auf einem Fleck: Positions-Events pro Spieler gedrosselt
        // (die Karten der anderen holen sich ohnehin alle paar Sekunden den Stand)
        if (player.effectiveVisibility() != MapVisibility.NOBODY && GameSocket.mayAnnouncePosition(player.getId())) {
            GameSocket.emitPlayerPositionUpdated(player.getId(),
                    allowedRecipients(player.getId(), player.effectiveVisibility(),
                            positionEventRecipients(player.getId(), oldLat, oldLon, player.getLatitude(), player.getLongitude())));
        }

        return toOwnDTO(player);
    }

    /** Eigenen Spielernamen ändern. Body: {"name": "Neuer Name"} */
    @PUT
    @Path("/{id}/name")
    @Transactional
    public PlayerDTO rename(@PathParam("id") String id, Map<String, String> body) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }
        String name = body == null || body.get("name") == null ? "" : body.get("name").trim().replaceAll("\\s+", " ");
        String problem = control.NameFilter.problemWith(name);
        if (problem != null) {
            throw new WebApplicationException(jakarta.ws.rs.core.Response.status(400).entity(problem).type("text/plain;charset=UTF-8").build());
        }
        if (playerRepository.nameTaken(name, id)) {
            throw new WebApplicationException(jakarta.ws.rs.core.Response.status(409)
                    .entity("Den Namen gibt es schon – such dir einen anderen aus").type("text/plain;charset=UTF-8").build());
        }
        player.setName(name);
        return toOwnDTO(player);
    }

    /** B1: eigenes Konto endgültig löschen (Keycloak-Konto + Spieldaten). */
    @DELETE
    @Path("/me")
    public jakarta.ws.rs.core.Response deleteOwnAccount() {
        String id = me.id();
        accountDeletion.deleteAccount(id);
        GameSocket.disconnect(id, "account deleted");
        return jakarta.ws.rs.core.Response.noContent().build();
    }

    /**
     * Wer mich auf der Karte sieht. Body: {"visibility": "EVERYONE" | "FRIENDS" | "NOBODY"},
     * alte Apps schicken {"invisible": true | false}.
     */
    @PUT
    @Path("/{id}/visibility")
    @Transactional
    public PlayerDTO setVisibility(@PathParam("id") String id, Map<String, Object> body) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }
        MapVisibility before = player.effectiveVisibility();
        if (body != null && body.containsKey("visibility")) {
            MapVisibility choice = body.get("visibility") instanceof String text ? MapVisibility.parse(text) : null;
            if (choice == null) throw new WebApplicationException("Unbekannte Sichtbarkeit", 400);
            player.chooseVisibility(choice);
        } else {
            player.setInvisible(body != null && Boolean.TRUE.equals(body.get("invisible")));
        }
        MapVisibility after = player.effectiveVisibility();
        if (before != after && LocationPrivacy.hasPosition(player)) {
            // Wer den Spieler vorher sah oder jetzt sieht, aktualisiert seine Karte – sonst erfährt niemand etwas
            MapVisibility widest = before.compareTo(after) < 0 ? before : after;
            GameSocket.emitPlayerPositionUpdated(player.getId(), allowedRecipients(player.getId(), widest, positionEventRecipients(player.getId(),
                    player.getLatitude(), player.getLongitude(), player.getLatitude(), player.getLongitude())));
        }
        return toOwnDTO(player);
    }

    /** Spieler per Namen finden (Freunde hinzufügen ohne QR-Code): ab 2 Zeichen, höchstens 15, ohne Standort. */
    @GET
    @Path("/search")
    public List<PlayerDTO> search(@QueryParam("q") String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        if (q.length() < 2) return List.of();
        java.util.Set<String> blocked = blockRepository.blockedWith(me.id());
        java.time.Instant now = java.time.Instant.now();
        String like = "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return em.createQuery("""
                        SELECT p FROM Player p WHERE LOWER(p.name) LIKE :q ESCAPE '\\'
                        AND p.id <> :me AND p.id <> :deleted AND p.id <> :bot
                        ORDER BY CASE WHEN LOWER(p.name) LIKE :prefix ESCAPE '\\' THEN 0 ELSE 1 END, p.trophies DESC
                        """, Player.class)
                .setParameter("q", like)
                .setParameter("prefix", like.substring(1))
                .setParameter("me", me.id())
                .setParameter("deleted", control.AccountDeletionService.DELETED_PLAYER_ID)
                .setParameter("bot", control.PracticeBot.ID)
                .setMaxResults(40)
                .getResultStream()
                .filter(p -> !blocked.contains(p.getId()))
                .filter(p -> p.getBanUntil() == null || !p.getBanUntil().isAfter(now))
                .limit(15)
                .map(this::toPublicDTO)
                .toList();
    }

    @GET
    @Path("/{id}")
    public PlayerDTO getPlayer(@PathParam("id") String id) {
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }
        // Fremde Profile ohne Standort (A5)
        return me.isSelf(id) || me.isAdmin() ? toOwnDTO(player) : toPublicDTO(player);
    }

    @GET
    @Path("/{id}/profile")
    @Transactional
    public PlayerProfileDTO getProfile(@PathParam("id") String id) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }

        PlayerProfileDTO computed = computeProfile(player);
        List<String> existingBadges = parseBadges(player.getBadgesJson());
        String existingStatus = player.getProfileStatus();

        boolean badgesChanged = !areBadgeListsEqual(existingBadges, computed.badges());
        boolean statusChanged = existingStatus == null || !existingStatus.equals(computed.status());

        if (badgesChanged) {
            player.setBadgesJson(writeBadges(computed.badges()));
        }
        if (statusChanged) {
            player.setProfileStatus(computed.status());
        }

        if (badgesChanged || statusChanged) {
            playerRepository.save(player);
        }

        return new PlayerProfileDTO(
                player.getProfileStatus(),
                parseBadges(player.getBadgesJson())
        );
    }

    @PUT
    @Path("/{id}/profile")
    @Transactional
    public PlayerProfileDTO updateProfile(@PathParam("id") String id, PlayerProfileDTO dto) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }

        player.setProfileStatus(dto.status());
        player.setBadgesJson(writeBadges(dto.badges()));
        playerRepository.save(player);

        return new PlayerProfileDTO(
                player.getProfileStatus(),
                parseBadges(player.getBadgesJson())
        );
    }

    @GET
    @Path("/{id}/loudness-best")
    public PlayerLoudnessBestDTO getBestLoudness(@PathParam("id") String id) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }

        return new PlayerLoudnessBestDTO(player.getBestLoudness());
    }

    @PUT
    @Path("/{id}/loudness-best")
    @Transactional
    public PlayerLoudnessBestDTO updateBestLoudness(
        @PathParam("id") String id,
            PlayerLoudnessBestDTO dto
    ) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }

        Double currentBest = player.getBestLoudness();
        Double incoming = dto != null ? dto.bestLoudness() : null;

        if (incoming != null) {
            if (currentBest == null || incoming > currentBest) {
                player.setBestLoudness(incoming);
                playerRepository.save(player);
            }
        }

        return new PlayerLoudnessBestDTO(player.getBestLoudness());
    }

    /**
     * Spieler in der Nähe (A5): Mittelpunkt ist die serverseitig gespeicherte eigene Position,
     * der Radius ist auf 300 m begrenzt, nur aktive und sichtbare Spieler, Koordinaten gerundet
     * (auch beim Filtern und Sortieren, sonst ließe sich die genaue Position ausrechnen).
     * Die Query-Parameter latitude/longitude/playerId werden aus Kompatibilitätsgründen angenommen,
     * aber nicht mehr als Mittelpunkt bzw. Identität verwendet.
     */
    @GET
    @Path("/nearby")
    public jakarta.ws.rs.core.Response getNearbyPlayers(
        @QueryParam("playerId") String playerId,
            @QueryParam("latitude") double latitude,
            @QueryParam("longitude") double longitude,
            @QueryParam("radius") double radius
    ) {
        Player self = playerRepository.findById(me.id());
        if (self == null || !LocationPrivacy.hasPosition(self)) {
            return jakarta.ws.rs.core.Response.ok(List.of()).header(NEARBY_TOTAL_HEADER, 0).build();
        }
        double limit = LocationPrivacy.clampRadius(radius);
        java.time.Instant now = java.time.Instant.now();
        java.util.Set<String> blocked = blockRepository.blockedWith(self.getId()); // B2: in beide Richtungen

        java.util.Set<String> friendIds = new java.util.HashSet<>(friendships.listFriendIds(self.getId()));

        // Nur der Kartenausschnitt kommt aus der Datenbank, nicht alle Spieler (etwas größer, weil gerundet gefiltert wird)
        List<Player> candidates = playerRepository.findInBoundingBox(self.getLatitude(), self.getLongitude(),
                limit + LocationPrivacy.GRID_MARGIN_METERS);

        List<Player> visible = candidates.stream()
                .filter(p -> !p.getId().equals(self.getId()))
                .filter(p -> !blocked.contains(p.getId()))
                .filter(p -> isVisibleNow(p, friendIds.contains(p.getId()), now))
                .filter(p -> LocationPrivacy.coarseDistanceMeters(self.getLatitude(), self.getLongitude(), p) <= limit)
                .toList();

        // Viele Spieler auf einem Fleck (z. B. Schulhof): nur die nächsten auf die Karte,
        // die Gesamtzahl steht im Header für die Anzeige "187 Spieler in meiner Nähe"
        List<PlayerDTO> nearest = visible.stream()
                .sorted(java.util.Comparator.comparingDouble(
                        p -> LocationPrivacy.coarseDistanceMeters(self.getLatitude(), self.getLongitude(), p)))
                .limit(MAX_NEARBY_RESULTS)
                .map(this::toNearbyDTO)
                .toList();
        return jakarta.ws.rs.core.Response.ok(nearest).header(NEARBY_TOTAL_HEADER, visible.size()).build();
    }

    /** Höchstens so viele Spieler schickt "nearby" mit (die nächsten). */
    static final int MAX_NEARBY_RESULTS = 30;
    static final String NEARBY_TOTAL_HEADER = "X-Nearby-Total";

    /** Sieht ein Freund bzw. ein Fremder den Spieler gerade auf der Karte? Gilt auch fürs Herausfordern durch Fremde. */
    static boolean isVisibleNow(Player p, boolean friend, java.time.Instant now) {
        return LocationPrivacy.visibleTo(friend, p, now) || isOnlineAndVisible(p, friend, now);
    }

    /** Mit offenem WebSocket gilt ein Spieler als aktiv, auch wenn er sich gerade nicht bewegt. */
    private static boolean isOnlineAndVisible(Player p, boolean friend, java.time.Instant now) {
        return GameSocket.isOnline(p.getId()) && p.isVisibleTo(friend) && LocationPrivacy.hasPosition(p)
                && (p.getBanUntil() == null || !p.getBanUntil().isAfter(now));
    }

    public static class PlayerPointsDTO {
        public String playerId;
        public int points;

        public PlayerPointsDTO() {}

        public PlayerPointsDTO(String playerId, int points) {
            this.playerId = playerId;
            this.points = points;
        }
    }

    public static class PlayerStatsDTO {
        public int totalChallenges;
        public int wonChallenges;

        public PlayerStatsDTO() {}

        public PlayerStatsDTO(int totalChallenges, int wonChallenges) {
            this.totalChallenges = totalChallenges;
            this.wonChallenges = wonChallenges;
        }
    }

    public static class BattleHistoryDTO {
        public Long id;
        public String createdAt;
        public String challengeText;
        public String category;
        public String opponentName;
        public String winnerName;
        public String status;
        public int pointsDelta;
        public boolean won;
        /** FRIENDLY, FRIENDLY_QUIZ, RANKED_KNOWLEDGE oder RANKED_REALLIFE */
        public String mode;

        public BattleHistoryDTO() {}

        public BattleHistoryDTO(Long id,
                                String createdAt,
                                String challengeText,
                                String category,
                                String opponentName,
                                String winnerName,
                                String status,
                                int pointsDelta,
                                boolean won) {
            this.id = id;
            this.createdAt = createdAt;
            this.challengeText = challengeText;
            this.category = category;
            this.opponentName = opponentName;
            this.winnerName = winnerName;
            this.status = status;
            this.pointsDelta = pointsDelta;
            this.won = won;
        }
    }

    /** Eigenes Konto: genaue Position und Sichtbarkeit. */
    private PlayerDTO toOwnDTO(Player p) {
        return new PlayerDTO(p.getId(), p.getName(), p.getLatitude(), p.getLongitude(), p.getPoints(),
                battleService.rankNameForPoints(p.getTrophies()), p.getCharacter(), p.getTrophies(), p.isInvisible(),
                Math.max(p.getHighestTrophies(), p.getTrophies()), p.hasGoldFrame(), p.hasBounty(), p.getCharacterLevel(), p.getMapVisibility());
    }

    /** Fremdes Profil: ohne Standort. */
    private PlayerDTO toPublicDTO(Player p) {
        return new PlayerDTO(p.getId(), p.getName(), null, null, p.getPoints(),
                battleService.rankNameForPoints(p.getTrophies()), p.getCharacter(), p.getTrophies(), null,
                Math.max(p.getHighestTrophies(), p.getTrophies()), p.hasGoldFrame(), p.hasBounty(), p.getCharacterLevel(), null);
    }

    /** Spieler in der Nähe: nur gerundete Position. */
    private PlayerDTO toNearbyDTO(Player p) {
        return new PlayerDTO(p.getId(), p.getName(), LocationPrivacy.coarse(p.getLatitude()), LocationPrivacy.coarse(p.getLongitude()),
                p.getPoints(), battleService.rankNameForPoints(p.getTrophies()), p.getCharacter(), p.getTrophies(), null,
                Math.max(p.getHighestTrophies(), p.getTrophies()), p.hasGoldFrame(), p.hasBounty(), p.getCharacterLevel(), null);
    }

    /** Fortschritt für die Freischalt-Regeln: Siege, Wissens-Siege, Hotspot-Check-ins, Punkte. */
    private CharacterCatalog.Progress progressOf(Player player) {
        // Nur Liga-Siege zählen – sonst könnte man Figuren im Friendly "farmen"
        int wins = (int) playerRepository.countWins(player.getId(),
                List.of(control.BattleMode.RANKED_KNOWLEDGE.name(), control.BattleMode.RANKED_REALLIFE.name()));
        int knowledgeWins = (int) playerRepository.countWins(player.getId(), List.of(control.BattleMode.RANKED_KNOWLEDGE.name()));
        int checkins = (int) hotspotRepository.countForPlayer(player.getId());
        var flags = new java.util.HashSet<>(questService.claimedRewardCharacters(player.getId()));
        if (player.isGlitchUnlocked()) flags.add(control.GlitchSecret.ID);
        return new CharacterCatalog.Progress(wins, knowledgeWins, checkins, player.getHighestTrophies(),
                flags, player.getBountiesClaimed());
    }

    /** Frei nach den Regeln – oder schon gewählt (z.B. vor einer Regeländerung freigeschaltet), die bleibt dem Spieler. */
    private static boolean isUnlockedFor(Player player, CharacterCatalog.Entry entry, CharacterCatalog.Progress progress) {
        return CharacterCatalog.isUnlocked(entry, progress) || entry.id().equals(player.getCharacter());
    }

    /** Eine Figur mit Freischalt-Stand für diesen Spieler. */
    /** level/levelWins/nextLevelWins: Figuren-Stufe aus Liga-Siegen mit dieser Figur (nextLevelWins -1 = höchste Stufe) */
    public record CharacterUnlockDTO(String id, String name, String requirement, int required, int progress,
                                     boolean unlocked, boolean selected, int level, int levelWins, int nextLevelWins) {}

    @GET
    @Path("/{id}/characters")
    public List<CharacterUnlockDTO> getCharacters(@PathParam("id") String id) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new NotFoundException();
        }
        var progress = progressOf(player);
        var wins = characterLevel.winsByCharacter(player.getId());
        return CharacterCatalog.ALL.stream()
                .map(e -> {
                    int w = wins.getOrDefault(e.id(), 0), level = control.CharacterLevel.level(w);
                    return new CharacterUnlockDTO(e.id(), e.name(), e.requirement().name(), e.required(),
                            Math.min(progress.of(e), Math.max(e.required(), 0)),
                            isUnlockedFor(player, e, progress), e.id().equals(player.getCharacter()),
                            level, w, control.CharacterLevel.nextLevelWins(level));
                })
                .toList();
    }

    /** Figur wählen – nur bekannte und freigeschaltete Figuren. Body: {"character": "hayato"} */
    @PUT
    @Path("/{id}/character")
    @Transactional
    public PlayerDTO selectCharacter(@PathParam("id") String id, Map<String, String> body) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new WebApplicationException("Player not found", 404);
        }
        String character = body == null ? null : body.get("character");
        var entry = CharacterCatalog.find(character)
                .orElseThrow(() -> new WebApplicationException("Unbekannte Figur: " + character, 400));
        if (!isUnlockedFor(player, entry, progressOf(player))) {
            throw new WebApplicationException(entry.name() + " ist noch gesperrt", 403);
        }
        player.setCharacter(entry.id());
        characterLevel.refreshCurrent(player);
        return toOwnDTO(player);
    }

    @GET
    @Path("/{id}/stats")
    public PlayerStatsDTO getStats(@PathParam("id") String id) {
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new NotFoundException();
        }

        int total = (int) playerRepository.countDoneBattles(id);
        int won   = (int) playerRepository.countWins(id, null);

        return new PlayerStatsDTO(total, won);
    }


    @GET
    @Path("/{id}/points")
    public PlayerPointsDTO getPlayerPoints(@PathParam("id") String id) {
        me.requireSelf(id);
        Player p = playerRepository.findById(id);
        if (p == null) {
            throw new NotFoundException();
        }
        return new PlayerPointsDTO(p.getId(), p.getPoints()); // getPoints() = Feld in deiner Player-Entity
    }

    @GET
    @Path("/{id}/battles")
    public List<BattleHistoryDTO> getBattleHistory(@PathParam("id") String id) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new NotFoundException();
        }

        var battles = playerRepository.findDoneBattlesForPlayer(player);
        battles.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));

        List<BattleHistoryDTO> history = new java.util.ArrayList<>();

        for (Battle b : battles) {
            boolean isFrom = b.getFromPlayer().getId().equals(player.getId());
            Player opponent = isFrom ? b.getToPlayer() : b.getFromPlayer();
            boolean won = b.getWinner() != null && b.getWinner().getId().equals(player.getId());

            int delta;
            if (won) {
                delta = b.getWinnerPointsDelta() != null ? b.getWinnerPointsDelta() : 0;
            } else {
                delta = b.getLoserPointsDelta() != null ? b.getLoserPointsDelta() : 0;
            }

            String category = b.getCategory() != null ? b.getCategory().getName() : "";
            String challengeText = control.BattleMode.from(b.getType()).isQuiz()
                    ? "Quiz-Show" : b.getChallenge() != null ? b.getChallenge().getText() : "";
            String winnerName = b.getWinner() != null ? b.getWinner().getName() : null;

            history.add(new BattleHistoryDTO(
                    b.getId(),
                    b.getCreatedAt().toString(),
                    challengeText,
                    category,
                    opponent != null ? opponent.getName() : "",
                    winnerName,
                    b.getStatus(),
                    delta,
                    won
            ));
            history.get(history.size() - 1).mode = control.BattleMode.from(b.getType()).name();
        }

        return history;
    }

    @GET
    @Path("/{id}/log")
    public int getBattleCount(@PathParam("id") String id) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new NotFoundException();
        }

        return (int) playerRepository.countDoneBattles(id);
    }

    @GET
    @Path("/{id}/streak")
    public int getStreak(@PathParam("id") String id) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new NotFoundException();
        }

        var battles = playerRepository.findDoneBattlesForPlayer(player);

        // Alle unterschiedlichen Tage sammeln
        var battleDays = battles.stream()
                .map(b -> b.getCreatedAt().toLocalDate())
                .collect(java.util.stream.Collectors.toSet());

        if (battleDays.isEmpty()) {
            return 0;
        }

        int streak = 0;
        java.time.LocalDate current = java.time.LocalDate.now();
        // Heute noch nicht gespielt: Die Serie hält bis Tagesende, gezählt wird ab gestern
        if (!battleDays.contains(current)) {
            current = current.minusDays(1);
        }

        while (battleDays.contains(current)) {
            streak++;
            current = current.minusDays(1);
        }

        return streak;
    }


    @GET
    @Path("/{id}/points-history")
    public List<PlayerPointsHistoryDTO> getPointsHistory(@PathParam("id") String id) {
        me.requireSelf(id);
        Player player = playerRepository.findById(id);
        if (player == null) {
            throw new NotFoundException();
        }

        var battles = playerRepository.findDoneBattlesForPlayer(player);

        // nach datum sortieren (alt → neu)
        battles.sort((a, b) -> a.getCreatedAt().compareTo(b.getCreatedAt()));

        List<PlayerPointsHistoryDTO> history = new java.util.ArrayList<>();

        int currentPoints = player.getPoints(); // 🔥 aktueller stand!

        // rückwärts durchgehen
        for (int i = battles.size() - 1; i >= 0; i--) {
            Battle b = battles.get(i);

            // aktuellen stand speichern
            history.add(0, new PlayerPointsHistoryDTO(
                    b.getCreatedAt().toLocalDate().toString(),
                    currentPoints
            ));

            int delta;

            if (b.getWinner() != null && b.getWinner().getId().equals(player.getId())) {
                delta = b.getWinnerPointsDelta() != null ? b.getWinnerPointsDelta() : 0;
            } else {
                delta = b.getLoserPointsDelta() != null ? b.getLoserPointsDelta() : 0;
            }

            currentPoints -= delta; // 🔥 rückwärts rechnen!
        }

        return history;
    }

    private List<String> parseBadges(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private String writeBadges(List<String> badges) {
        if (badges == null || badges.isEmpty()) {
            return null;
        }
        try {
            return mapper.writeValueAsString(badges);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean areBadgeListsEqual(List<String> left, List<String> right) {
        if (left == null) {
            return right == null || right.isEmpty();
        }
        if (right == null) {
            return left.isEmpty();
        }
        return left.equals(right);
    }

    private PlayerProfileDTO computeProfile(Player player) {
        var battles = playerRepository.findDoneBattlesForPlayer(player);
        int totalBattles = battles.size();
        int wins = (int) battles.stream()
                .filter(b -> b.getWinner() != null && b.getWinner().getId().equals(player.getId()))
                .count();

        int winStreak = calculateWinStreak(player, battles);

        List<String> badges = new java.util.ArrayList<>();
        if (wins >= 1) {
            badges.add("first_win");
        }
        if (wins >= 3) {
            badges.add("wins_3");
        }
        if (totalBattles >= 5) {
            badges.add("battles_5");
        }
        if (winStreak >= 3) {
            badges.add("win_streak_3");
        }

        String statusText = computeStatusText(battles);
        return new PlayerProfileDTO(statusText, badges);
    }

    private int calculateWinStreak(Player player, List<Battle> battles) {
        return battles.stream()
                .filter(b -> b.getWinner() != null)
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(b -> b.getWinner().getId().equals(player.getId()))
                .takeWhile(won -> won)
                .mapToInt(won -> 1)
                .sum();
    }

    private String computeStatusText(List<Battle> battles) {
        if (battles.isEmpty()) {
            return "Noch keine Aktivität";
        }

        Battle latest = battles.stream()
                .max((a, b) -> a.getCreatedAt().compareTo(b.getCreatedAt()))
                .orElse(null);
        if (latest == null) {
            return "Noch keine Aktivität";
        }

        java.time.LocalDate lastDate = latest.getCreatedAt().toLocalDate();
        java.time.LocalDate today = java.time.LocalDate.now();
        if (lastDate.isEqual(today)) {
            return "Online";
        }

        return "Zuletzt aktiv: " + lastDate;
    }

    /** Meldungen über einen Spieler gehen nur an die, die ihn auch sehen dürfen. */
    private java.util.Set<String> allowedRecipients(String playerId, MapVisibility visibility, java.util.Set<String> nearby) {
        if (visibility == MapVisibility.NOBODY) return java.util.Set.of();
        if (visibility == MapVisibility.FRIENDS) nearby.retainAll(friendships.listFriendIds(playerId));
        return nearby;
    }

    /** Radius für Positions-Events – etwas größer als der Karten-Radius der App (200 m). */
    static final double POSITION_EVENT_RADIUS_METERS = 300.0;

    /** Gerechnet wird mit der gerundeten Position: wer die Meldung bekommt, erfährt nicht mehr als über die Karte. */
    java.util.Set<String> positionEventRecipients(String playerId,
                                                  double oldLat, double oldLon,
                                                  double newLat, double newLon) {
        java.util.Set<String> ids = new java.util.HashSet<>();
        if (newLat != 0 && newLon != 0) {
            playerRepository.findNearbyPlayers(playerId, LocationPrivacy.coarse(newLat), LocationPrivacy.coarse(newLon), POSITION_EVENT_RADIUS_METERS)
                    .forEach(p -> ids.add(p.getId()));
        }
        if (oldLat != 0 && oldLon != 0) {
            playerRepository.findNearbyPlayers(playerId, LocationPrivacy.coarse(oldLat), LocationPrivacy.coarse(oldLon), POSITION_EVENT_RADIUS_METERS)
                    .forEach(p -> ids.add(p.getId()));
        }
        return ids;
    }
}
