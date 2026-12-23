package control;

import entity.Player;

import java.time.Duration;
import java.time.Instant;

/**
 * A5: Standorte anderer Spieler schützen (viele Nutzer sind minderjährig).
 * - "nearby" nur um die eigene, serverseitig gespeicherte Position, Radius hart begrenzt
 * - nur kürzlich aktive Spieler, und nur wen ihre Stufe (alle / nur Freunde / niemand) zulässt
 * - fremde Koordinaten nur gerundet (Raster ca. 100 m), auch beim Filtern und Sortieren
 */
public final class LocationPrivacy {

    /** Größter erlaubter Umkreis für "nearby" (größere Anfragen werden abgeschnitten). */
    public static final double MAX_NEARBY_RADIUS_METERS = 300;
    /** Wer länger nicht aktiv war, gilt als offline. */
    public static final Duration ACTIVE_WINDOW = Duration.ofMinutes(5);
    /** Raster für fremde Koordinaten: 0.001° ≈ 111 m (Breite) bzw. ≈ 75 m (Länge in Österreich). */
    public static final double GRID_DEGREES = 0.001;
    /** So weit kann die gerundete Position höchstens von der echten entfernt sein (halbe Diagonale eines Rasterfelds am Äquator). */
    public static final double GRID_MARGIN_METERS = 80;

    private LocationPrivacy() {}

    public static double clampRadius(double requested) {
        if (Double.isNaN(requested) || requested <= 0) return MAX_NEARBY_RADIUS_METERS;
        return Math.min(requested, MAX_NEARBY_RADIUS_METERS);
    }

    /** Auf das Raster runden – fremde Spieler sieht man nie metergenau. */
    public static double coarse(double degrees) {
        return Math.round(degrees / GRID_DEGREES) * GRID_DEGREES;
    }

    /**
     * Entfernung zu einem fremden Spieler, gerechnet mit seiner gerundeten Position. Nur so filtern und sortieren:
     * mit der genauen Position ließe sie sich aus "sichtbar / nicht sichtbar" auf den Meter zurückrechnen.
     */
    public static double coarseDistanceMeters(double lat, double lon, Player other) {
        return distanceMeters(lat, lon, coarse(other.getLatitude()), coarse(other.getLongitude()));
    }

    public static boolean hasPosition(Player p) {
        return p.getLatitude() != 0 && p.getLongitude() != 0;
    }

    public static boolean isActive(Player p, Instant now) {
        return p.getLastSeenAt() != null && p.getLastSeenAt().isAfter(now.minus(ACTIVE_WINDOW));
    }

    /** Darf {@code other} einem Freund bzw. Fremden auf der Karte angezeigt werden? */
    public static boolean visibleTo(boolean friend, Player other, Instant now) {
        return other != null && other.isVisibleTo(friend) && hasPosition(other) && isActive(other, now)
                && (other.getBanUntil() == null || !other.getBanUntil().isAfter(now));
    }

    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        final int r = 6371000;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
