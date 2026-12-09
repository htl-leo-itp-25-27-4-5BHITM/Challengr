package control;

import entity.Challenges;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mit welcher App ein Spieler zuletzt gefragt hat (Header {@code X-App-Platform}, {@code X-App-Version}).
 * Nur im Speicher: nach einem Neustart meldet sich jede App mit der nächsten Anfrage wieder.
 */
@ApplicationScoped
public class AppClients {

    public record Client(String platform, String version) {
        public boolean isAndroid() { return "android".equals(platform); }
    }

    /** Real-Life-Challenges, die Android (noch) nicht kann oder nicht fair misst: Mikrofone messen verschieden laut, Liegestütze und Foto fehlen. */
    static final List<String> NOT_ON_ANDROID = List.of("Schrei-Challenge", "Liegestütz", "Foto-Beweis");

    private final Map<String, Client> byPlayer = new ConcurrentHashMap<>();

    public void remember(String playerId, String platform, String version) {
        if (playerId == null || platform == null) return;
        String p = platform.trim().toLowerCase();
        if (!p.equals("ios") && !p.equals("android")) return;
        String v = version == null ? "" : version.trim();
        byPlayer.put(playerId, new Client(p, v.length() > 32 ? v.substring(0, 32) : v));
    }

    /** Unbekannt (alte App ohne Header) → null, gilt als iOS. */
    public Client of(String playerId) {
        return playerId == null ? null : byPlayer.get(playerId);
    }

    public boolean isAndroid(String playerId) {
        Client c = of(playerId);
        return c != null && c.isAndroid();
    }

    /** Darf diese Real-Life-Challenge zwischen den beiden Spielern ausgelost werden? */
    public boolean fitsBoth(Challenges c, String... playerIds) {
        String text = c.getText();
        if (text == null || NOT_ON_ANDROID.stream().noneMatch(text::startsWith)) return true;
        for (String id : playerIds) {
            if (isAndroid(id)) return false;
        }
        return true;
    }
}
