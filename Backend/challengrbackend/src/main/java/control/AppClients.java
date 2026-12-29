package control;

import entity.Challenges;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Mit welcher App ein Spieler zuletzt gefragt hat (Header {@code X-App-Platform}, {@code X-App-Version}, {@code X-App-Features}).
 * Nur im Speicher: nach einem Neustart meldet sich jede App mit der nächsten Anfrage wieder.
 */
@ApplicationScoped
public class AppClients {

    /** @param features was diese App kann, z. B. "reaction" (leer bei Builds ohne den Header) */
    public record Client(String platform, String version, Set<String> features) {
        public boolean isAndroid() { return "android".equals(platform); }
    }

    /** Real-Life-Challenges, die Android (noch) nicht kann oder nicht fair misst: Mikrofone messen verschieden laut, Liegestütze und Foto fehlen. */
    static final List<String> NOT_ON_ANDROID = List.of("Schrei-Challenge", "Liegestütz", "Foto-Beweis");

    /** Grenzen für den Header, damit niemand den Speicher füllt */
    private static final int MAX_FEATURES = 64;
    private static final int MAX_FEATURES_LENGTH = 1024;
    private static final Pattern FEATURE = Pattern.compile("[a-z0-9-]{1,32}");

    private final Map<String, Client> byPlayer = new ConcurrentHashMap<>();

    public void remember(String playerId, String platform, String version, String features) {
        if (playerId == null || platform == null) return;
        String p = platform.trim().toLowerCase();
        if (!p.equals("ios") && !p.equals("android")) return;
        String v = version == null ? "" : version.trim();
        byPlayer.put(playerId, new Client(p, v.length() > 32 ? v.substring(0, 32) : v, parseFeatures(features)));
    }

    /** "quiz, reaction" → {quiz, reaction}; Unlesbares fällt weg. */
    static Set<String> parseFeatures(String header) {
        if (header == null || header.length() > MAX_FEATURES_LENGTH) return Set.of();
        return Pattern.compile(",").splitAsStream(header)
                .map(f -> f.trim().toLowerCase(Locale.ROOT))
                .filter(f -> FEATURE.matcher(f).matches())
                .limit(MAX_FEATURES)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Können alle diese Apps das? Unbekannt = nein. Für neue Modi und Challenges gedacht; die Namen stehen in
     * {@code AppFeatures} der Apps und dürfen nie umbenannt werden. Der Übungsgegner hat keine App, ihn nicht mitgeben.
     */
    public boolean allSupport(String feature, String... playerIds) {
        for (String id : playerIds) {
            Client c = of(id);
            if (c == null || !c.features().contains(feature)) return false;
        }
        return true;
    }

    /**
     * Sagt eine dieser Apps ausdrücklich, dass sie das nicht kann (z. B. "compass" bei einem Handy ohne Kompass-Sensor)?
     * Anders als bei {@link #allSupport} gilt eine App ohne Liste als „kann es“: Alte Builds schicken keine.
     */
    public boolean someoneLacks(String feature, String... playerIds) {
        for (String id : playerIds) {
            Client c = of(id);
            if (c != null && !c.features().isEmpty() && !c.features().contains(feature)) return true;
        }
        return false;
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
