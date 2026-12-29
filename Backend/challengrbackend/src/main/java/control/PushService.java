package control;

import boundary.GameSocket;
import entity.Player;
import entity.PushToken;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Push-Benachrichtigungen für Spieler, die die App gerade nicht offen haben
 * (Herausforderung, Geschenk, Freundschaftsanfrage). Wer online ist, sieht es ohnehin in der App.
 * Läuft auch aus dem WebSocket heraus (dort ohne Request-Kontext); ein Fehler hier hält das Spiel nie auf.
 * Texte gehen als {@code loc-key} raus: der deutsche Satz ist der Schlüssel im String-Katalog der App
 * (von Hand eingetragen, mit Englisch), {@code %@} = Name oder Zahl aus {@code loc-args}. Ältere Apps kennen den
 * Schlüssel nicht und zeigen ihn selbst, also Deutsch. Neue Texte: {@code node scripts/katalog.mjs eintragen}.
 */
@ApplicationScoped
@ActivateRequestContext
public class PushService {

    public enum Kind { CHALLENGE, GIFT, FRIEND_REQUEST, FRIEND_ACCEPTED, BOUNTY, CHAOS }

    /** Gleiche Art vom gleichen Absender höchstens so oft – gegen Spam */
    static final Duration SAME_PUSH_GAP = Duration.ofSeconds(30);

    @Inject
    PushTokenRepository tokens;

    @Inject
    ApnsClient apns;

    @Inject
    FcmClient fcm;

    @Inject
    PlayerRepository players;

    private final Map<String, Instant> lastSent = new ConcurrentHashMap<>();

    /** Deutscher Satz als Schlüssel im Katalog der App; {@code %@} wird der Reihe nach durch {@code args} ersetzt. */
    record Text(String key, List<String> args) {
        String german() {
            StringBuilder out = new StringBuilder();
            String[] parts = key.split("%@", -1);
            for (int i = 0; i < parts.length; i++) {
                out.append(parts[i]);
                if (i < parts.length - 1) out.append(i < args.size() ? args.get(i) : "");
            }
            return out.toString();
        }
    }

    static Text text(String key, String... args) {
        return new Text(key, List.of(args));
    }

    public void challenge(String toId, String fromId, BattleMode mode) {
        String body = switch (mode) {
            case RANKED_KNOWLEDGE -> "Quiz-Show in der Liga – schnell öffnen, die Anfrage läuft nach einer Minute ab.";
            case RANKED_REALLIFE -> "Real-Life-Challenge in der Liga – schnell öffnen, die Anfrage läuft nach einer Minute ab.";
            case FRIENDLY -> "Friendly – schnell öffnen, die Anfrage läuft nach einer Minute ab.";
            case FRIENDLY_QUIZ -> "Quiz-Show (Friendly) – schnell öffnen, die Anfrage läuft nach einer Minute ab.";
        };
        notifyOffline(toId, fromId, Kind.CHALLENGE, text("⚔️ %@ fordert dich heraus!", name(fromId)), text(body));
    }

    public void gift(String toId, String fromId) {
        notifyOffline(toId, fromId, Kind.GIFT, text("🎁 Geschenk von %@", name(fromId)), text("Mach es auf – drin steckt ein Sticker."));
    }

    public void friendRequest(String toId, String fromId) {
        notifyOffline(toId, fromId, Kind.FRIEND_REQUEST, text("👋 Freundschaftsanfrage"), text("%@ möchte mit dir befreundet sein.", name(fromId)));
    }

    public void friendAccepted(String toId, String fromId) {
        notifyOffline(toId, fromId, Kind.FRIEND_ACCEPTED, text("🤝 Neuer Freund"), text("%@ hat deine Anfrage angenommen.", name(fromId)));
    }

    /** Pro Regel eigene Schlüssel – Titel und Beschreibung der Regel sind selbst Texte. */
    public void chaos(String toId, ChaosService.Rule rule) {
        notifyOffline(toId, null, Kind.CHAOS, chaosTitle(rule), chaosBody(rule));
    }

    static Text chaosTitle(ChaosService.Rule rule) {
        return text("⚡ CHAOS-STUNDE: " + rule.title);
    }

    static Text chaosBody(ChaosService.Rule rule) {
        return text(rule.description + " Nur eine Stunde – los!");
    }

    public void bountyOnYou(String toId) {
        notifyOffline(toId, null, Kind.BOUNTY, text("👑 Kopfgeld auf dich!"),
                text("Du bist die Nummer 1 – jetzt jagen dich alle. Wer dich besiegt, kassiert %@ Bonus-Trophäen.", String.valueOf(BountyService.BONUS)));
    }

    public void bountyLost(String toId, String hunterId) {
        notifyOffline(toId, hunterId, Kind.BOUNTY, text("💀 Kopfgeld kassiert"),
                text("%@ hat dich erwischt und trägt jetzt das Kopfgeld. Hol es dir zurück!", name(hunterId)));
    }

    /** true = verschickt (an alle Geräte des Spielers) */
    boolean notifyOffline(String toId, String fromId, Kind kind, Text title, Text body) {
        try {
            return send(toId, fromId, kind, title, body);
        } catch (Exception e) {
            System.out.println("Push fehlgeschlagen: " + e.getMessage());
            return false;
        }
    }

    private boolean send(String toId, String fromId, Kind kind, Text title, Text body) {
        if (toId == null || GameSocket.isOnline(toId)) return false;
        Instant now = Instant.now();
        String key = toId + "|" + fromId + "|" + kind;
        Instant last = lastSent.get(key);
        if (last != null && last.plus(SAME_PUSH_GAP).isAfter(now)) return false;
        var devices = tokens.forPlayer(toId);
        if (devices.isEmpty()) return false;
        lastSent.put(key, now);
        String payload = payload(kind, title, body, fromId);
        String fcmMessage = fcmMessage(kind, title, body, fromId);
        for (PushToken device : devices) {
            if (device.isAndroid()) {
                fcm.send(device, fcmMessage).thenAccept(r -> handle(device, r.tokenGone(), r.status(), r.reason()));
            } else {
                apns.send(device, payload).thenAccept(r -> handle(device, r.tokenGone(), r.status(), r.reason()));
            }
        }
        return true;
    }

    private void handle(PushToken device, boolean tokenGone, int status, String reason) {
        if (tokenGone) tokens.forget(device.getToken());
        else if (status != 200) System.out.println("Push nicht zugestellt (" + device.getPlatform() + "): " + status + " " + reason);
    }

    /** title/body auf Deutsch für Geräte, die loc-key nicht auflösen; iOS nimmt sonst den Text aus dem Katalog. */
    static String payload(Kind kind, Text title, Text body, String fromId) {
        return """
            {"aps":{"alert":{"title":"%s","body":"%s","title-loc-key":"%s","title-loc-args":%s,"loc-key":"%s","loc-args":%s},\
            "sound":"default","thread-id":"%s"},"kind":"%s","from":"%s"}
            """.formatted(json(title.german()), json(body.german()), json(title.key()), jsonArray(title.args()),
                json(body.key()), jsonArray(body.args()), kind.name().toLowerCase(), kind.name(), json(fromId)).strip();
    }

    /**
     * Android: nur Daten, keine fertige Benachrichtigung – die App baut sie selbst und übersetzt dabei wie iOS über
     * {@code title_key}/{@code body_key} (deutscher Satz, {@code %@} der Reihe nach aus {@code *_args}, JSON-Liste).
     * {@code title}/{@code body} = deutscher Rückfall. Hohe Priorität, nach 10 min verfallen (wie bei Apple).
     * {@code from_id} statt {@code from}: „from“ ist bei FCM reserviert, solche Nachrichten lehnt Google ab.
     */
    static String fcmMessage(Kind kind, Text title, Text body, String fromId) {
        return """
            {"data":{"kind":"%s","from_id":"%s","title":"%s","body":"%s","title_key":"%s","title_args":"%s","body_key":"%s","body_args":"%s"},\
            "android":{"priority":"HIGH","ttl":"600s","collapse_key":"%s"}}
            """.formatted(kind.name(), json(fromId), json(title.german()), json(body.german()), json(title.key()),
                json(jsonArray(title.args())), json(body.key()), json(jsonArray(body.args())), kind.name().toLowerCase()).strip();
    }

    private static String jsonArray(List<String> values) {
        return values.stream().map(v -> "\"" + json(v) + "\"").collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    private String name(String playerId) {
        Player p = playerId == null ? null : players.findById(playerId);
        return p == null || p.getName() == null ? "Jemand" : p.getName();
    }

    private static String json(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }
}
