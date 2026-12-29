package control;

import entity.Battle;
import entity.Player;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;

@ApplicationScoped
public class PlayerRepository {

    @Inject
    EntityManager em;

    public List<Player> getAllPlayers() {
        var query = em.createQuery("SELECT p FROM Player p", Player.class);

        return query.getResultList();
    }

    @Transactional
    public Player createPlayer(Player player) {
        if (player == null) {
            throw new IllegalArgumentException("player must not be null");
        }

        String normalizedName = normalize(player.getName());
        String normalizedId = normalize(player.getId());

        if (normalizedId == null) {
            if (normalizedName != null && normalizedName.equalsIgnoreCase("WebappSpieler")) {
                normalizedId = "3";
            } else if (normalizedName != null) {
                // Dev/simulator convenience: if no keycloak id is sent, fall back to a stable id derived
                // from the name. This keeps old workflows (name-only create) working.
                normalizedId = "name:" + normalizedName.toLowerCase();
            } else {
                throw new IllegalArgumentException("player id (keycloak id) must not be null");
            }
        }

        player.setName(normalizedName);
        player.setId(normalizedId);

        Player existingById = findById(normalizedId);
        if (existingById != null) {
            // Name nur setzen, wenn noch keiner da ist – sonst würde jeder Login einen selbst
            // gewählten Namen wieder mit dem Keycloak-Benutzernamen überschreiben
            if (normalizedName != null && normalize(existingById.getName()) == null) {
                existingById.setName(normalizedName);
                save(existingById);
            }
            return existingById;
        }

        if (player.getCreatedAt() == null) player.setCreatedAt(java.time.Instant.now());
        em.persist(player);
        return player;
    }

    /** Gibt es den Namen (Groß/Klein egal) schon bei einem anderen Spieler? */
    public boolean nameTaken(String name, String exceptPlayerId) {
        return em.createQuery("SELECT COUNT(p) FROM Player p WHERE LOWER(p.name) = :name AND p.id <> :id", Long.class)
                .setParameter("name", name.toLowerCase())
                .setParameter("id", exceptPlayerId)
                .getSingleResult() > 0;
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Player findByNameIgnoreCase(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }

        return em.createQuery(
                        "SELECT p FROM Player p WHERE LOWER(p.name) = :name",
                        Player.class
                )
                .setParameter("name", name.toLowerCase())
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    @Inject
    ActivityTracker activity;

    /** A5: zuletzt aktiv setzen (null = offline). */
    @Transactional
    public void setLastSeen(String playerId, java.time.Instant at) {
        Player p = em.find(Player.class, playerId);
        if (p != null) p.setLastSeenAt(at);
        if (p != null && at != null) activity.seen(playerId);
    }

    /**
     * Spieler sperren und frisch laden – vor jeder Buchung (Coins, Trophäen), die auf dem alten Wert aufbaut.
     * Ein einfaches find mit Sperre reicht nicht: War der Spieler in der Transaktion schon geladen, bliebe der alte Stand.
     * Bei mehreren Spielern immer nach ID sortiert aufrufen, sonst können sich zwei Buchungen gegenseitig blockieren.
     */
    @Transactional
    public Player lockFresh(String id) {
        Player p = em.find(Player.class, id);
        if (p == null) return null;
        em.flush(); // eigene, noch nicht geschriebene Änderungen nicht verlieren
        em.refresh(p, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
        return p;
    }

    @Transactional
    public Player save(Player player) {
        if (player.getId() == null) {
            throw new IllegalArgumentException("player id must be set");
        }
        return em.merge(player);
    }

    @Transactional
    public void updatePlayerPos(Player player) {
        if (player == null || player.getId() == null) {
            throw new IllegalArgumentException("player id must be set");
        }

        Player existing = em.find(Player.class, player.getId());
        if (existing == null) {
            throw new IllegalArgumentException("Player not found");
        }

        existing.setLatitude(player.getLatitude());
        existing.setLongitude(player.getLongitude());

        em.merge(existing);
    }

    /** Fertige Battles eines Spielers – ohne Übungs-Battles gegen den Bot (zählen nirgends). */
    public List<Battle> findDoneBattlesForPlayer(Player player) {
        return em.createQuery("""
            SELECT b FROM Battle b
            WHERE b.status = 'DONE'
            AND (b.fromPlayer = :player OR b.toPlayer = :player)
            AND b.fromPlayer.id <> :bot AND b.toPlayer.id <> :bot
        """, Battle.class)
                .setParameter("player", player)
                .setParameter("bot", PracticeBot.ID)
                .getResultList();
    }

    /** Wie findDoneBattlesForPlayer, aber nur die Anzahl – zählt in der Datenbank, statt alle Battles zu laden. */
    public long countDoneBattles(String playerId) {
        return em.createQuery("""
            SELECT COUNT(b) FROM Battle b
            WHERE b.status = 'DONE'
            AND (b.fromPlayer.id = :player OR b.toPlayer.id = :player)
            AND b.fromPlayer.id <> :bot AND b.toPlayer.id <> :bot
        """, Long.class)
                .setParameter("player", playerId)
                .setParameter("bot", PracticeBot.ID)
                .getSingleResult();
    }

    /** Gewonnene fertige Battles (ohne Übung); modes = nur diese Spielarten (BattleMode-Namen), null = alle. */
    public long countWins(String playerId, java.util.Collection<String> modes) {
        String jpql = """
            SELECT COUNT(b) FROM Battle b
            WHERE b.status = 'DONE' AND b.winner.id = :player
            AND b.fromPlayer.id <> :bot AND b.toPlayer.id <> :bot
        """ + (modes == null ? "" : " AND UPPER(b.type) IN :modes");
        var query = em.createQuery(jpql, Long.class)
                .setParameter("player", playerId)
                .setParameter("bot", PracticeBot.ID);
        if (modes != null) query.setParameter("modes", modes);
        return query.getSingleResult();
    }

    public Player findById(String id) {
        return em.find(Player.class, id);
    }

    public List<Player> topPlayers(int limit) {
        return em.createQuery("SELECT p FROM Player p ORDER BY p.points DESC", Player.class)
                .setMaxResults(limit)
                .getResultList();
    }

    public List<Player> findBannedExpired(Instant now) {
        if (now == null) {
            now = Instant.now();
        }

        return em.createQuery(
                        "SELECT p FROM Player p WHERE p.banUntil IS NOT NULL AND p.banUntil <= :now",
                        Player.class
                )
                .setParameter("now", now)
                .getResultList();
    }

    /** Ist der Spieler gerade gesperrt? Liest nur das Feld, lädt keinen Player. */
    @Transactional
    public boolean isBanned(String playerId) {
        return em.createQuery(
                        "SELECT COUNT(p) FROM Player p WHERE p.id = :id AND p.banUntil > :now",
                        Long.class
                )
                .setParameter("id", playerId)
                .setParameter("now", Instant.now())
                .getSingleResult() > 0;
    }

    public long countPlayers() {
        return em.createQuery("SELECT COUNT(p) FROM Player p", Long.class)
                .getSingleResult();
    }

    /** Players currently banned (banUntil in the future). */
    public long countActiveBans(Instant now) {
        if (now == null) {
            now = Instant.now();
        }

        return em.createQuery(
                        "SELECT COUNT(p) FROM Player p WHERE p.banUntil IS NOT NULL AND p.banUntil > :now",
                        Long.class
                )
                .setParameter("now", now)
                .getSingleResult();
    }

    /**
     * Kandidaten in einem Kartenausschnitt (Rechteck um den Punkt) – die Datenbank filtert vor,
     * statt alle Spieler zu laden. Die genaue Entfernung prüft der Aufrufer.
     */
    public List<Player> findInBoundingBox(double latitude, double longitude, double radiusMeters) {
        double dLat = radiusMeters / 111_320.0;
        double dLon = radiusMeters / (111_320.0 * Math.max(0.01, Math.cos(Math.toRadians(latitude))));
        return em.createQuery("""
                        SELECT p FROM Player p
                        WHERE p.latitude BETWEEN :latMin AND :latMax
                          AND p.longitude BETWEEN :lonMin AND :lonMax
                        """, Player.class)
                .setParameter("latMin", latitude - dLat).setParameter("latMax", latitude + dLat)
                .setParameter("lonMin", longitude - dLon).setParameter("lonMax", longitude + dLon)
                .getResultList();
    }

    public List<Player> findNearbyPlayers(String currentPlayerId, double latitude, double longitude, double radius) {
        return findInBoundingBox(latitude, longitude, radius).stream()
                .filter(p -> {
                    if (p.getId() == null || p.getId().equals(currentPlayerId)) return false;
                    if (p.getLatitude() == 0 || p.getLongitude() == 0) return false;
                    double dist = distance(latitude, longitude, p.getLatitude(), p.getLongitude());
                    return dist <= radius;
                })
                .toList();
    }

    private double distance(double lat1, double lon1, double lat2, double lon2) {
        final int R = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

}
