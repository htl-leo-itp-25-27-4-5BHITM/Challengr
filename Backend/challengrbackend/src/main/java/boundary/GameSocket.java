package boundary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import entity.Battle;
import entity.Challenges;
import entity.Player;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.websocket.CloseReason;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * WebSocket-Endpoint für Battles.
 * Verbinde z.B. mit: ws://localhost:8080/ws/game?playerId=1
 */
@ServerEndpoint("/ws/game")
@ApplicationScoped
public class GameSocket {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Pro Nachricht nur DEBUG: System.out ist synchronisiert und schrieb bei jeder Nachricht – bremst bei vielen Spielern. */
    private static final org.jboss.logging.Logger LOG = org.jboss.logging.Logger.getLogger(GameSocket.class);

    // Merkt sich, welche Session zu welchem Player gehört
    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();
    // Mapping Session-ID -> Player-ID, damit wir beim Status-Update wissen, wer gesendet hat
    private static final Map<String, String> SESSION_TO_PLAYER = new ConcurrentHashMap<>();

    // Messwerte der iPhone-Challenges (Sprint, Lautstärke, Kompass, Kamera, Schütteln, Liegestütze)
    private static final MetricResults METRIC_RESULTS = new MetricResults();

    private static final MissedResults MISSED_RESULTS = new MissedResults();

    /** So lange wird auf das Ergebnis des zweiten Spielers gewartet, dann wird trotzdem ausgewertet. */
    static final Duration DEFAULT_RESULT_WAIT = Duration.ofSeconds(45);
    /** Nur in Tests verkürzt. */
    static volatile Duration resultWait = DEFAULT_RESULT_WAIT;

    private static final ScheduledExecutorService RESULT_TIMEOUTS =
            Executors.newSingleThreadScheduledExecutor(appThreads("battle-result-timeouts"));

    /**
     * Eigener Pool für die Nachrichtenverarbeitung. Früher lief das über den Java-Standard-Pool
     * (CompletableFuture.runAsync ohne Executor) – dessen Threads haben den falschen Classloader
     * für Quarkus, was zu Fehlern und hängenden DB-Verbindungen führen kann.
     */
    private static final ExecutorService MESSAGE_WORKERS =
            Executors.newFixedThreadPool(8, appThreads("game-socket-worker"));

    private static ThreadFactory appThreads(String name) {
        ClassLoader appLoader = GameSocket.class.getClassLoader();
        AtomicInteger counter = new AtomicInteger();
        return r -> {
            Thread t = new Thread(r, name + "-" + counter.incrementAndGet());
            t.setDaemon(true);
            t.setContextClassLoader(appLoader);
            return t;
        };
    }

    /** Gewinner-Wert für "niemand hat gewonnen" (Unentschieden). */
    private static final String NOBODY = "";

    @Inject
    control.GlitchSecret glitchSecret;

    @Inject
    BattleService battleService;

    @Inject
    control.PlayerRepository playerRepository;

    @Inject
    control.BlockRepository blockRepository;

    @Inject
    control.StickerRepository stickerRepository;

    @Inject
    control.PushService pushService;

    @Inject
    control.BattleMetricStore battleMetrics;

    @Inject
    control.QuizStatsService quizStats;

    // ---------------------------------------------------------
    // Lifecycle
    // ---------------------------------------------------------

    /** Schließgrund, wenn sich derselbe Spieler auf einem anderen Gerät verbindet */
    static final int REPLACED = 4001;

    @OnOpen
    public void onOpen(Session session) {
        // Wer verbunden ist, kommt NUR aus dem Login (Keycloak-Token beim Upgrade geprüft).
        // Ein ?playerId= in der URL wird ignoriert – sonst könnte man fremde Sessions übernehmen.
        String playerId = playerIdOf(session);
        if (playerId == null) {
            try {
                LOG.info("WebSocket rejected: no login (session " + session.getId() + ")");
                session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "login required"));
            } catch (IOException ignored) {}
            return;
        }
        Session previousSession = SESSIONS.put(playerId, session);
        if (previousSession != null && !previousSession.getId().equals(session.getId())) {
            SESSION_TO_PLAYER.remove(previousSession.getId());
            try {
                if (previousSession.isOpen()) {
                    // Eigener Code: Die App verbindet sich dann nicht neu, sonst werfen sich zwei Handys abwechselnd raus
                    previousSession.close(new CloseReason(CloseReason.CloseCodes.getCloseCode(REPLACED), "replaced"));
                }
            } catch (IOException ignored) {
            }
            LOG.info("Replaced existing WebSocket session for player " + playerId
                    + " (old=" + previousSession.getId() + ", new=" + session.getId() + ")");
        }
        SESSION_TO_PLAYER.put(session.getId(), playerId);
        CompletableFuture.runAsync(() -> touchLastSeen(playerId, java.time.Instant.now()), MESSAGE_WORKERS);
        LOG.debug("WebSocket open for player " + playerId + " (session=" + session.getId() + ")");

        CompletableFuture.runAsync(() -> {
            // Gesperrte fliegen gleich wieder raus – ihr Login-Token gilt nach dem Bann noch ein paar Minuten
            if (playerRepository.isBanned(playerId)) {
                disconnect(playerId, "banned");
                return;
            }
            // Erst das Ergebnis, dann neue Anfragen: Alles, was ankam, während der Spieler offline war
            String missed = MISSED_RESULTS.take(playerId, confirmsResults(session), java.time.Instant.now());
            if (missed != null) sendToPlayer(playerId, missed);
            deliverPendingRequests(playerId);
        }, MESSAGE_WORKERS);
    }

    /** Spieler-ID aus dem Login der Verbindung; null = nicht angemeldet. */
    static String playerIdOf(Session session) {
        var principal = session.getUserPrincipal();
        String name = principal == null ? null : principal.getName();
        return name == null || name.isBlank() ? null : name;
    }

    /** Englische App? Die App hängt {@code ?lang=en} an die WebSocket-URL (ältere Apps nicht → deutsch). */
    static boolean englishApp(String playerId) {
        Session s = playerId == null ? null : SESSIONS.get(playerId);
        List<String> lang = s == null ? null : s.getRequestParameterMap().get("lang");
        return lang != null && lang.contains("en");
    }

    private static final java.util.regex.Pattern TYPE_FIELD = java.util.regex.Pattern.compile("\"type\"\\s*:\\s*\"([^\"]{1,40})\"");

    /** B4: Logs nur mit dem Nachrichtentyp – keine Inhalte (Zielkoordinaten, Antworten, Namen). */
    static String typeOf(String json) {
        if (json == null) return "?";
        var m = TYPE_FIELD.matcher(json);
        return m.find() ? m.group(1) : "(ohne type)";
    }

    /** Verbindung eines Spielers schließen (Konto gelöscht, gesperrt). */
    public static void disconnect(String playerId, String reason) {
        if (playerId != null) MISSED_RESULTS.forget(playerId);
        Session s = playerId == null ? null : SESSIONS.remove(playerId);
        if (s == null) return;
        SESSION_TO_PLAYER.remove(s.getId());
        try {
            if (s.isOpen()) s.close(new CloseReason(CloseReason.CloseCodes.NORMAL_CLOSURE, reason));
        } catch (IOException ignored) {
        }
    }

    /** Wie viele Spieler gerade verbunden sind (Dashboard → System). */
    public static int onlineCount() {
        return (int) SESSIONS.values().stream().filter(Session::isOpen).count();
    }

    /** Hat der Spieler gerade eine offene Verbindung? (zählt für "nearby" als aktiv) */
    public static boolean isOnline(String playerId) {
        Session s = playerId == null ? null : SESSIONS.get(playerId);
        return s != null && s.isOpen();
    }

    private void touchLastSeen(String playerId, java.time.Instant at) {
        try {
            playerRepository.setLastSeen(playerId, at);
        } catch (Exception e) {
            LOG.warn("lastSeen konnte nicht gesetzt werden: " + e.getMessage());
        }
    }

    @OnClose
    public void onClose(Session session) {
        // Session aus Maps entfernen (nur, wenn sie nicht schon durch eine neue ersetzt wurde)
        String closedPlayer = SESSION_TO_PLAYER.remove(session.getId());
        if (closedPlayer != null) SESSIONS.remove(closedPlayer, session);
        // App zu bzw. abgemeldet → offline, die letzte Position bleibt nicht auf der Karte stehen (A5)
        if (closedPlayer != null && !SESSIONS.containsKey(closedPlayer)) {
            // knapp außerhalb des Aktiv-Fensters: offline, aber "zuletzt aktiv" bleibt für die Speicherdauer (B4)
            java.time.Instant offline = java.time.Instant.now().minus(control.LocationPrivacy.ACTIVE_WINDOW).minusSeconds(1);
            CompletableFuture.runAsync(() -> touchLastSeen(closedPlayer, offline), MESSAGE_WORKERS);
        }
        LOG.debug("WebSocket closed: " + session.getId());
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        String playerId = SESSION_TO_PLAYER.get(session.getId());
        LOG.debug("WebSocket message from player " + playerId + ": " + typeOf(message));
        CompletableFuture.runAsync(() -> handleMessage(message, session, playerId), MESSAGE_WORKERS);
    }

    // ---------------------------------------------------------
    // Message Handling
    // ---------------------------------------------------------

    private void handleMessage(String message, Session session, String playerId) {
        try {
            JsonNode msg = MAPPER.readTree(message);
            String type = msg == null ? "" : msg.path("type").asText("");

            switch (type) {
                case "create-battle"        -> handleCreateBattle(msg, playerId);
                case "update-battle-status" -> handleUpdateBattleStatus(msg, playerId);
                case "battle-vote"          -> LOG.debug("battle-vote ignoriert: es wird nicht mehr abgestimmt"); // sehr alte Apps
                case "battle-answer"        -> handleBattleAnswer(msg, playerId);
                case "sprint-result"        -> handleMetricResult(msg, playerId, MetricResults.Kind.SPRINT, "distance");
                case "loudness-result"      -> handleMetricResult(msg, playerId, MetricResults.Kind.LOUDNESS, "loudness");
                case "compass-result"       -> handleMetricResult(msg, playerId, MetricResults.Kind.COMPASS, "distance");
                case "camera-result"        -> handleMetricResult(msg, playerId, MetricResults.Kind.CAMERA, "score");
                case "shake-result"         -> handleMetricResult(msg, playerId, MetricResults.Kind.SHAKE, "shakes");
                case "pushup-result"        -> handleMetricResult(msg, playerId, MetricResults.Kind.PUSHUP, "reps");
                case "country-result"       -> handleMetricResult(msg, playerId, MetricResults.Kind.COUNTRY, "deviation");
                case "reaction-result"      -> handleMetricResult(msg, playerId, MetricResults.Kind.REACTION, "ms");
                case "timing-result"        -> handleMetricResult(msg, playerId, MetricResults.Kind.TIMING, "ms");
                case "send-emote"           -> handleEmote(msg, playerId);
                case "quiz-answer"          -> handleQuizAnswer(msg, playerId);
                case "result-received"      -> { if (playerId != null) MISSED_RESULTS.confirmed(playerId, requireLong(msg, "battleId")); }
                case "friendly-finished"    -> handleFriendlyFinished(msg, playerId);
                default -> sendError(session, "Unknown type");
            }
        } catch (Exception e) {
            LOG.warnf(e, "Nachricht %s fehlgeschlagen", typeOf(message));
            sendError(session, e.getMessage());
        }
    }


    // -------------------- Emotes ----------------------------

    /** Erlaubte Emotes – nur diese werden weitergeleitet (kein Freitext, keine Beleidigungen). */
    // gleiche Liste wie in der App (Emotes.all) – nur harmlose Emojis, kein freier Text
    /** Feste Auswahl (nicht alle Emojis – manche sind beleidigend, viele Spieler minderjährig); gleich wie Emotes.all in der App. */
    static final List<String> EMOTES = List.of("🔥", "😤", "💪", "👀", "🏆", "😂", "👋", "🥊", "😎", "🤝", "👏", "🙌", "😅", "🤔", "😱", "🥳", "🎉", "⚡", "🧠", "🏃", "👑", "🤯", "😴", "🙏",
            "😁", "😆", "🤩", "😏", "🙄", "😬", "🥲", "😭", "😡", "🤫", "🫡", "🤠", "👍", "👎", "🤙", "💯", "🎯", "🚀", "💥", "⚽", "🏀", "🎮", "🐐", "🍕");

    /** Mindestabstand zwischen zwei Emotes eines Spielers (gegen Spam). */
    static final Duration EMOTE_COOLDOWN = Duration.ofMillis(1500);

    private static final Map<String, Long> LAST_EMOTE_AT = new ConcurrentHashMap<>();

    /**
     * Emote an einen Spieler schicken: {"type":"send-emote","toId":"…","emoji":"🔥","sticker":"aura"?,"battleId":12?}
     * Mit battleId nur an den Gegner im laufenden Battle, sonst an den angetippten Spieler auf der Karte.
     * Bei einem Sticker setzt der Server das Ersatz-Emoji selbst – alte Apps zeigen dann einfach das Emoji.
     * Sticker sind gesammelt (StickerRepository): jeder Versand verbraucht einen, der Absender bekommt den neuen Stand.
     */
    private void handleEmote(JsonNode msg, String senderId) {
        String toId  = msg.path("toId").asText(null);
        String emoji = msg.path("emoji").asText(null);
        String sticker = msg.hasNonNull("sticker") ? msg.get("sticker").asText() : null;
        if (sticker != null) {
            emoji = control.StickerCatalog.FALLBACK.get(sticker); // unbekannter Sticker → null → ignoriert
        }
        Long battleId = msg.hasNonNull("battleId") ? msg.get("battleId").asLong() : null;
        if (senderId == null || toId == null || toId.equals(senderId) || emoji == null || !EMOTES.contains(emoji)) {
            LOG.debug("send-emote ignoriert (ungültig)");
            return;
        }
        if (blockRepository.blockedEitherWay(senderId, toId)) {
            return; // B2: blockiert → nichts zustellen
        }
        if (battleId != null) {
            Battle battle = battleService.findById(battleId);
            if (battle == null || !isParticipant(battle, senderId) || !isParticipant(battle, toId)) {
                LOG.debug("send-emote ignoriert: kein gemeinsames Battle " + battleId);
                return;
            }
        }
        long now = System.currentTimeMillis();
        Long last = LAST_EMOTE_AT.get(senderId);
        if (last != null && now - last < EMOTE_COOLDOWN.toMillis()) {
            return; // zu schnell hintereinander
        }
        if (control.PracticeBot.is(toId) && battleId != null) {
            String reply = control.PracticeBot.REPLIES.get(BOT_RANDOM.nextInt(control.PracticeBot.REPLIES.size()));
            Long bid = battleId;
            schedule(() -> sendToPlayer(senderId, """
                {"type": "emote", "fromId": "%s", "emoji": "%s", "sticker": null, "battleId": %d}
                """.formatted(control.PracticeBot.ID, reply, bid)), Duration.ofMillis(1200));
            LAST_EMOTE_AT.put(senderId, now);
            return; // Sticker an den Bot werden nicht verbraucht
        }

        if (sticker != null) {
            if (!isOnline(toId)) return; // sonst wäre der Sticker weg, ohne dass ihn jemand sieht
            int left = stickerRepository.consume(senderId, sticker);
            if (left < 0) {
                LOG.debug("send-emote ignoriert: Sticker nicht in der Sammlung");
                return;
            }
            sendToPlayer(senderId, """
            {"type": "sticker-stock", "sticker": "%s", "count": %d}
            """.formatted(escapeJson(sticker), left));
        }
        LAST_EMOTE_AT.put(senderId, now);

        sendToPlayer(toId, """
        {
          "type": "emote",
          "fromId": "%s",
          "emoji": "%s",
          "sticker": %s,
          "battleId": %s
        }
        """.formatted(escapeJson(senderId), escapeJson(emoji), sticker == null ? "null" : "\"" + escapeJson(sticker) + "\"",
                battleId == null ? "null" : battleId.toString()));
    }

    /** Nur für Tests: Cooldown zurücksetzen. */
    static void resetEmoteCooldowns() {
        LAST_EMOTE_AT.clear();
    }

    // -------------------- create-battle ----------------------

    private void handleCreateBattle(JsonNode msg, String senderId) {
        // Absender ist immer der angemeldete Spieler der Session; "fromId" darf höchstens dasselbe sagen
        String claimedFrom = playerIdField(msg, "fromId");
        String fromId    = senderId != null ? senderId : claimedFrom;
        String toId      = playerIdField(msg, "toId");
        Long challengeId = msg.hasNonNull("challengeId") ? msg.get("challengeId").asLong() : null;
        control.BattleMode mode = control.BattleMode.from(msg.path("mode").asText(null));

        LOG.debugf("create-battle received: from=%s, to=%s, mode=%s, challenge=%s",
                fromId, toId, mode, challengeId);

        // Nur im eigenen Namen herausfordern
        if (senderId == null || (claimedFrom != null && !senderId.equals(claimedFrom))) {
            sendBattleRejected(senderId, toId, "Ungültiger Absender");
            return;
        }

        Battle battle;
        try {
            battle = battleService.createRequestedBattle(fromId, toId, challengeId, mode);
        } catch (BattleRejectedException e) {
            LOG.debug("create-battle abgelehnt: " + e.getMessage());
            sendBattleRejected(senderId != null ? senderId : fromId, toId, e.getMessage());
            return;
        }

        LOG.debugf("battle created: id=%d, status=%s, from=%s, to=%s",
                battle.getId(), battle.getStatus(),
                battle.getFromPlayer().getId(), battle.getToPlayer().getId());

        String payload = buildBattleRequestedPayload(battle, battleService.ratedLeft(battle));

        // an Herausgeforderten und Initiator schicken
        sendToPlayer(toId, payload);
        sendToPlayer(fromId, payload);

        // Bestätigung an den Initiator senden
        String confirmPayload = """
            {
              "type": "battle-created",
              "battleId": %d,
              "fromPlayerId": "%s",
              "toPlayerId": "%s",
              "challengeId": %d,
              "status": "%s"
            }
            """.formatted(
                battle.getId(),
                escapeJson(battle.getFromPlayer().getId()),
                escapeJson(battle.getToPlayer().getId()),
                battle.getChallenge().getId(),
                escapeJson(battle.getStatus())
        );
        sendToPlayer(fromId, confirmPayload);

        if (control.PracticeBot.is(toId)) {
            Long battleId = battle.getId();
            schedule(() -> botAccept(battleId), botAcceptDelay);
            return;
        }

        // App zu? Dann per Push (die Anfrage wird beim Öffnen nachgeliefert)
        pushService.challenge(toId, fromId, mode);
    }

    // -------------------- Übungsgegner ----------------------

    /** Kurz "Warte auf Annahme" zeigen, dann nimmt der Bot an. */
    static volatile Duration botAcceptDelay = Duration.ofMillis(1500);
    /** So lange "rechnet" der Bot, nachdem der Spieler seinen Messwert geschickt hat. */
    static volatile Duration botMetricDelay = Duration.ofMillis(1200);
    private static final java.util.Random BOT_RANDOM = new java.util.Random();

    private void botAccept(Long battleId) {
        Battle battle = battleService.transitionFromRequested(battleId, "ACCEPTED", control.PracticeBot.ID);
        if (battle == null) return; // inzwischen abgebrochen
        broadcastStatus(battle);
        afterAccepted(battle);
    }

    private void botQuizAnswer(Long battleId, int round) {
        QuizState q = QUIZZES.get(battleId);
        if (q == null) return;
        Integer correct;
        synchronized (q) {
            if (q.finished || q.roundClosed || q.round != round) return;
            correct = q.questions.get(round).getCorrectIndex();
        }
        var move = control.PracticeBot.quizMove(correct == null ? -1 : correct, quizRoundTime.toMillis(), BOT_RANDOM);
        schedule(() -> applyQuizAnswer(battleId, round, control.PracticeBot.ID, move.answerIndex()),
                Duration.ofMillis(move.delayMs()));
    }

    private void botMetric(Long battleId, MetricResults.Kind kind, double playerValue, String fromId, String toId) {
        double value = control.PracticeBot.metricValue(playerValue, kind.integer, BOT_RANDOM);
        if (METRIC_RESULTS.record(battleId, kind, control.PracticeBot.ID, value, fromId, toId)) {
            evaluateMetricBattle(battleId);
        }
    }

    private void sendBattleRejected(String playerId, String toId, String reason) {
        if (playerId == null) return;
        sendToPlayer(playerId, """
            {
              "type": "battle-rejected",
              "toPlayerId": "%s",
              "reason": "%s"
            }
            """.formatted(escapeJson(toId), escapeJson(reason)));
    }

    /** JSON für "battle-requested" (auch für erneute Zustellung nach Reconnect). */
    static String buildBattleRequestedPayload(Battle battle, Integer ratedLeft) {
        return buildBattlePayload("battle-requested", battle, null, ratedLeft);
    }

    /**
     * Gleicher Aufbau wie battle-requested; type z.B. "battle-running" nach einem Neustart.
     *
     * @param submitted nur bei "battle-running": hat dieser Spieler sein Ergebnis schon abgegeben?
     *                  Dann zeigt die App "Ergebnis wird berechnet" statt die Challenge neu zu starten.
     * @param ratedLeft {@link BattleService#ratedLeft(Battle)}; null (Friendly, Übung) = die Felder fehlen
     */
    static String buildBattlePayload(String type, Battle battle, Boolean submitted, Integer ratedLeft) {
        String categoryName = battle.getChallenge().getChallengeCategory() != null
                ? battle.getChallenge().getChallengeCategory().getName() : "";
        control.BattleMode mode = control.BattleMode.from(battle.getType());
        // Liga Wissen: die erste Frage nicht schon in der Anfrage verraten
        String challengeText = mode.isQuiz()
                ? "Quiz-Show: " + quizRounds() + " Fragen" : battle.getChallenge().getText();
        return """
    {
      "type": "%s",
      "battleId": %d,
      "fromPlayerId": "%s",
      "toPlayerId": "%s",
      "challengeId": %d,
      "challengeText": "%s",
      "challengeCategory": "%s",
      "status": "%s",
      "expiresInSeconds": %d,
      "targetLatitude": %s,
      "targetLongitude": %s,
      "fromName": "%s",
      "toName": "%s",
      "fromCharacter": %s,
      "toCharacter": %s,
      "mode": "%s"%s
    }
    """.formatted(
                type,
                battle.getId(),
                escapeJsonStatic(battle.getFromPlayer().getId()),
                escapeJsonStatic(battle.getToPlayer().getId()),
                battle.getChallenge().getId(),
                escapeJsonStatic(challengeText),
                escapeJsonStatic(categoryName),
                escapeJsonStatic(battle.getStatus()),
                secondsUntilExpiry(battle),
                battle.getTargetLatitude() != null ? battle.getTargetLatitude().toString() : "null",
                battle.getTargetLongitude() != null ? battle.getTargetLongitude().toString() : "null",
                escapeJsonStatic(battle.getFromPlayer().getName()),
                escapeJsonStatic(battle.getToPlayer().getName()),
                jsonStringOrNullStatic(battle.getFromPlayer().getCharacter()),
                jsonStringOrNullStatic(battle.getToPlayer().getCharacter()),
                mode.name(),
                (submitted == null ? "" : ",\n      \"submitted\": " + submitted) + buildRatedJson(ratedLeft)
        );
    }

    /** Liga: zählt dieses Battle (Tageslimit pro Paar), und wie viele gewertete sind mit ihm noch frei? */
    private static String buildRatedJson(Integer ratedLeft) {
        return ratedLeft == null ? "" : ",\n      \"rated\": " + (ratedLeft > 0) + ",\n      \"ratedLeft\": " + ratedLeft;
    }

    static String jsonStringOrNullStatic(String value) {
        return value == null ? "null" : "\"" + escapeJsonStatic(value) + "\"";
    }

    /** Hat der Spieler in diesem laufenden Battle schon sein Ergebnis abgegeben? */
    private boolean hasSubmitted(Battle battle, String playerId) {
        Long id = battle.getId();
        if (QUIZZES.containsKey(id)) return false; // Quiz läuft weiter, Frage wird neu geschickt
        Set<String> finished = FRIENDLY_FINISHED.get(id);
        if (finished != null && finished.contains(playerId)) return true;
        if (isKnowledgeBattle(battle)) return hasAnswered(id, playerId);
        return METRIC_RESULTS.value(id, playerId) != null;
    }

    static long secondsUntilExpiry(Battle battle) {
        if (battle.getCreatedAt() == null) return BattleService.REQUEST_TIMEOUT.toSeconds();
        long age = Duration.between(battle.getCreatedAt(), LocalDateTime.now()).toSeconds();
        return Math.max(0, BattleService.REQUEST_TIMEOUT.toSeconds() - age);
    }

    /**
     * Offene Anfragen nach (Re-)Connect erneut zustellen – sonst gehen sie verloren.
     * Auch eigene, noch offene Anfragen: so zeigt die App nach einem Neustart wieder
     * "Anfrage gesendet" und wechselt bei Annahme ins Battle.
     */
    private void deliverPendingRequests(String playerId) {
        try {
            LocalDateTime now = LocalDateTime.now();
            for (Battle b : battleService.findPendingRequestsFrom(playerId, now)) {
                sendToPlayer(playerId, buildBattleRequestedPayload(b, battleService.ratedLeft(b)));
            }
            for (Battle b : battleService.findPendingRequestsFor(playerId, now)) {
                sendToPlayer(playerId, buildBattleRequestedPayload(b, battleService.ratedLeft(b)));
            }
            // Laufendes Battle (z.B. App wurde mitten im Battle beendet) wieder anzeigen –
            // sonst wäre der Spieler bis zum Timeout für neue Challenges gesperrt.
            for (Battle b : battleService.findRunningBattlesFor(playerId)) {
                sendToPlayer(playerId, buildBattlePayload("battle-running", b, hasSubmitted(b, playerId), battleService.ratedLeft(b)));
                if (QUIZZES.containsKey(b.getId())) {
                    String q = currentQuizQuestionPayload(b.getId(), playerId);
                    if (q != null) sendToPlayer(playerId, q);
                } else if (isKnowledgeBattle(b) && !control.BattleMode.from(b.getType()).isQuiz() && !hasAnswered(b.getId(), playerId)) {
                    sendToPlayer(playerId, buildKnowledgeQuestionPayload(b, englishApp(playerId)));
                }
            }
        } catch (Exception e) {
            LOG.warn("deliverPendingRequests fehlgeschlagen für " + playerId + ": " + e.getMessage());
        }
    }

    // ---------------- update-battle-status -------------------

    private void handleUpdateBattleStatus(JsonNode msg, String senderId) {
        Long battleId = requireLong(msg, "battleId");
        String status = requireText(msg, "status");

        Battle battle;
        if ("ACCEPTED".equals(status) || "DECLINED".equals(status) || "CANCELLED".equals(status)) {
            // Nur aus REQUESTED erlaubt – verhindert Annehmen von abgebrochenen/abgelaufenen Anfragen
            battle = battleService.transitionFromRequested(battleId, status, senderId);
            if (battle == null) {
                Battle current = battleService.findById(battleId);
                String currentStatus = current != null ? current.getStatus() : "UNKNOWN";
                LOG.debugf("Status %s für Battle %d abgelehnt (aktuell %s)", status, battleId, currentStatus);
                if (senderId != null) {
                    sendToPlayer(senderId, """
                    {
                      "type": "battle-updated",
                      "battleId": %d,
                      "status": "%s"
                    }
                    """.formatted(battleId, escapeJson(currentStatus)));
                }
                return;
            }
        } else {
            Battle current = battleService.findById(battleId);
            if (current == null) {
                LOG.debug("update-battle-status: battle " + battleId + " nicht gefunden");
                return;
            }
            if (!isParticipant(current, senderId)) {
                LOG.debugf("update-battle-status ignoriert: %s gehört nicht zu Battle %d", senderId, battleId);
                return;
            }
            // Alles andere (DONE, ABANDONED, READY_FOR_VOTING …) setzt nur der Server
            boolean allowed = "DONE_SURRENDER".equals(status)
                    || ("CHECKIN_DONE".equals(status) && !control.BattleMode.from(current.getType()).isQuiz()
                        && MetricResults.isCheckInSpot(current.getChallenge()));
            if (!allowed) {
                LOG.debugf("update-battle-status %s ignoriert: passt nicht zu Battle %d", status, battleId);
                return;
            }
            battle = battleService.updateRunningStatus(battleId, status);
            if (battle == null) {
                LOG.debugf("update-battle-status %s ignoriert: Battle %d läuft nicht (%s)",
                        status, battleId, current.getStatus());
                // Das Battle endete, während die App weg war: Sie wartet sonst ewig auf ein Ergebnis
                sendToPlayer(senderId, """
                {
                  "type": "battle-updated",
                  "battleId": %d,
                  "status": "%s"
                }
                """.formatted(battleId, escapeJson(current.getStatus())));
                return;
            }
        }

        broadcastStatus(battle);

        // Sonderfall: Surrender → direkt Sieger/Verlierer bestimmen
        if ("DONE_SURRENDER".equals(status)) {
            handleSurrender(battle, senderId);
        }

        if ("ACCEPTED".equals(status)) {
            try {
                battleService.withdrawOtherRequests(battle).forEach(this::broadcastStatus);
            } catch (Exception e) {
                LOG.warnf(e, "Andere Anfragen zu Battle %d nicht zurückgezogen", battleId); // das Battle selbst läuft trotzdem
            }
            afterAccepted(battle);
        }

        if ("CHECKIN_DONE".equals(status)) {
            handleCheckinDone(battle, senderId);
        }
    }

    private void broadcastStatus(Battle battle) {
        String payload = """
        {
          "type": "battle-updated",
          "battleId": %d,
          "status": "%s"
        }
        """.formatted(battle.getId(), escapeJson(battle.getStatus()));

        sendToPlayer(battle.getFromPlayer().getId(), payload);
        sendToPlayer(battle.getToPlayer().getId(), payload);
    }

    private void afterAccepted(Battle battle) {
        if (control.BattleMode.from(battle.getType()).isQuiz()) {
            startQuiz(battle);
        } else if (isKnowledgeBattle(battle)) {
            sendKnowledgeQuestion(battle);
        }
    }

    /**
     * Wird aufgerufen, wenn einer der beiden Spieler DONE_SURRENDER sendet.
     * senderId ist der Spieler, der aufgegeben hat → der andere gewinnt.
     */
    private void handleSurrender(Battle battle, String senderId) {
        if (!isParticipant(battle, senderId)) {
            LOG.debugf("Sender %s gehört nicht zu Battle %d", senderId, battle.getId());
            return;
        }

        String winnerId = otherPlayerId(battle, senderId);

        sendPendingToBoth(battle);

        // Ergebnis berechnen, speichern und an die beiden Spieler schicken
        computeAndBroadcastResult(battle, List.of(winnerId, winnerId));
    }

    // -------------------- Ergebnis + Strafe ------------------

    /** Alte Apps zeigen das dem Verlierer; neue lesen "rated". */
    static final String OVER_LIMIT_TEXT = "Ohne Wertung: Ihr habt heute schon "
            + BattleService.RATED_PER_PAIR_AND_DAY + " gewertete Liga-Battles gespielt.";

    /**
     * Wertet ein Battle aus und schickt battle-result an die beiden Spieler.
     *
     * @param winnerIdVotes Spieler-IDs der Gewinner:
     *                      eine = feststehender Gewinner,
     *                      zwei verschiedene = Konflikt (Gleichstand bei Liegestützen),
     *                      NOBODY = Unentschieden.
     */
    private void computeAndBroadcastResult(Battle battle, List<String> winnerIdVotes) {
        Long battleId = battle.getId();

        // Nur die erste Auswertung zählt (verhindert doppelte Punkte)
        if (!battleService.markDone(battleId)) {
            LOG.debug("Battle " + battleId + " ist schon ausgewertet – ignoriere weitere Auswertung.");
            return;
        }

        String fromId = battle.getFromPlayer().getId();
        String toId   = battle.getToPlayer().getId();

        String winnerId = null;
        boolean isConflict = false;

        if (winnerIdVotes != null && winnerIdVotes.size() >= 2) {
            String v1 = winnerIdVotes.get(0);
            String v2 = winnerIdVotes.get(1);
            if (Objects.equals(v1, v2)) {
                winnerId = v1;
            } else {
                isConflict = true;
            }
        } else if (winnerIdVotes != null && winnerIdVotes.size() == 1) {
            winnerId = winnerIdVotes.get(0);
        }

        if (winnerId != null && !winnerId.equals(fromId) && !winnerId.equals(toId)) {
            winnerId = null; // NOBODY / unbekannt → Unentschieden
        }

        Integer ratedLeft = battleService.ratedLeft(battle);
        boolean overLimit = ratedLeft != null && ratedLeft == 0;

        String loserId = null;
        String winnerName = "Niemand";
        String loserName  = "Niemand";
        int winnerDelta = 0;
        int loserDelta  = 0;
        String winnerSticker = null;
        String trashTalk;

        if (!isConflict && winnerId != null) {
            loserId = otherPlayerId(battle, winnerId);
            winnerName = playerName(battle, winnerId);
            loserName  = playerName(battle, loserId);
            try {
                battleService.finalizeResult(battleId, winnerId);
                Battle updated = battleService.findById(battleId);
                winnerDelta = Optional.ofNullable(updated.getWinnerPointsDelta()).orElse(0);
                loserDelta  = Optional.ofNullable(updated.getLoserPointsDelta()).orElse(0);
                // Liga-Sieg: mit etwas Glück ein Sticker
                if (ratedLeft != null && !overLimit) {
                    winnerSticker = stickerRepository.maybeWinDrop(winnerId, battleId,
                            io.quarkus.arc.Arc.container().instance(control.ChaosService.class).get()
                                    .active(control.ChaosService.Rule.STICKER_RAIN));
                }
            } catch (Exception e) {
                LOG.error("Fehler beim finalisieren von Battle " + battleId, e);
            }

            trashTalk = control.PracticeBot.isPractice(battle) ? "Gut trainiert!" : overLimit ? OVER_LIMIT_TEXT : "GG!";
            resetConflictCountersForBattle(battle);

        } else if (isConflict) {
            // Konflikt → Strafe anwenden, Deltas als Konflikt-Penalty anzeigen
            int[] penalties = applyConflictPenalty(battle);
            int shownPenalty = Math.max(penalties[0], penalties[1]);  // z.B. 0, 10, 20 ...

            winnerDelta = shownPenalty > 0 ? -shownPenalty : 0;
            loserDelta  = shownPenalty > 0 ? -shownPenalty : 0;

            trashTalk = "Keine Einigung – Konflikt-Penalty.";
        } else {
            trashTalk = "Unentschieden!";
        }

        String metricsJson = buildMetricsJson(battle, winnerId, loserId);
        String outcome = isConflict ? "CONFLICT" : winnerId != null ? "WIN" : "DRAW";
        metricsJson = metricsJson + buildQuizJson(battleId) + buildBountyJson(battleId, winnerId) + buildSecretJson(battle) + buildRatedJson(ratedLeft);

        String payload = """
        {
            "type": "battle-result",
            "battleId": %d,
            "outcome": "%s",
            "mode": "%s",
            "winnerId": %s,
            "winnerName": "%s",
            "winnerAvatar": "opponentAvatar",
            "winnerPointsDelta": %d,
            "loserId": %s,
            "loserName": "%s",
            "loserAvatar": "ownAvatar",
            "loserPointsDelta": %d,
            "winnerSticker": %s,
            "trashTalk": "%s",
            "fromId": "%s",
            "fromName": "%s",
            "fromCharacter": %s,
            "toId": "%s",
            "toName": "%s",
            "toCharacter": %s%s
        }
        """.formatted(
                battleId,
                outcome,
                control.BattleMode.from(battle.getType()).name(),
                jsonStringOrNull(winnerId),
                escapeJson(winnerName),
                winnerDelta,
                jsonStringOrNull(loserId),
                escapeJson(loserName),
                loserDelta,
                jsonStringOrNull(winnerSticker),
                escapeJson(trashTalk),
                escapeJson(fromId),
                escapeJson(battle.getFromPlayer().getName()),
                jsonStringOrNullStatic(battle.getFromPlayer().getCharacter()),
                escapeJson(toId),
                escapeJson(battle.getToPlayer().getName()),
                jsonStringOrNullStatic(battle.getToPlayer().getCharacter()),
                metricsJson
        );

        // Nur an die beiden Spieler dieses Battles – nicht an alle Verbundenen
        sendResult(fromId, battleId, payload);
        sendResult(toId, battleId, payload);

        clearBattleState(battleId);
        LOG.debug("Sent battle-result for battle " + battleId);
    }

    /** Kommt das Ergebnis nicht an, liefert es {@link #onOpen} nach. */
    private static void sendResult(String playerId, long battleId, String payload) {
        if (control.PracticeBot.is(playerId)) return;
        java.time.Instant now = java.time.Instant.now();
        Session s = SESSIONS.get(playerId);
        if (s == null || !s.isOpen()) {
            MISSED_RESULTS.missed(playerId, battleId, payload, now);
            return;
        }
        if (confirmsResults(s)) MISSED_RESULTS.awaitConfirmation(playerId, battleId, payload, now);
        s.getAsyncRemote().sendText(payload, sent -> {
            if (!sent.isOK()) MISSED_RESULTS.missed(playerId, battleId, payload, now);
        });
    }

    /** Neue Apps hängen {@code ack=1} an die WebSocket-URL und bestätigen Ergebnisse mit {@code result-received}. */
    private static boolean confirmsResults(Session session) {
        return session.getRequestParameterMap().getOrDefault("ack", List.of()).contains("1");
    }

    private void clearBattleState(Long battleId) {
        clearBattleStateStatic(battleId);
    }

    private String buildMetricsJson(Battle battle, String winnerId, String loserId) {
        if (winnerId == null || loserId == null) {
            return "";
        }

        Long battleId = battle.getId();
        MetricResults.Kind kind = METRIC_RESULTS.kind(battleId);
        if (kind == null) {
            return "";
        }

        Double winnerValue = METRIC_RESULTS.value(battleId, winnerId);
        Double loserValue  = METRIC_RESULTS.value(battleId, loserId);
        if (winnerValue == null || loserValue == null) {
            return ""; // ein Spieler hat nichts geschickt → keine Vergleichswerte anzeigen
        }

        String entry = kind.integer
                ? "\"%s\": {\"winner\": %d, \"loser\": %d}".formatted(
                        kind.key, Math.round(winnerValue), Math.round(loserValue))
                : "\"%s\": {\"winner\": %s, \"loser\": %s}".formatted(
                        kind.key,
                        String.format(Locale.US, "%.2f", winnerValue),
                        String.format(Locale.US, "%.2f", loserValue));

        return """
,
      "metrics": {
      %s
      }
""".formatted(entry);
    }

    /** Konflikt zählen (frisch aus der DB, damit nichts Veraltetes zurückgeschrieben wird). */
    private int applyConflictToPlayer(Player player) {
        return battleService.applyConflict(player.getId());
    }

    private int[] applyConflictPenalty(Battle battle) {
        Player fromPlayer = battle.getFromPlayer();
        Player toPlayer   = battle.getToPlayer();

        int pFrom = applyConflictToPlayer(fromPlayer);
        int pTo   = applyConflictToPlayer(toPlayer);

        return new int[] { pFrom, pTo };
    }


    private void resetConflictCountersForBattle(Battle battle) {
        // Frisch laden statt das vor der Auswertung geladene Battle zu speichern –
        // sonst würden gerade vergebene Trophäen/Punkte wieder überschrieben.
        battleService.resetConflicts(battle.getFromPlayer().getId(), battle.getToPlayer().getId());
    }

    // ---------------------------------------------------------
    // Hilfsfunktionen
    // ---------------------------------------------------------

    /** Angenommen und noch nicht beendet. */
    private static boolean isRunning(Battle battle) {
        return !BattleService.isFinal(battle.getStatus()) && !"REQUESTED".equals(battle.getStatus());
    }

    /** Für den Timeout-Job: Zwischenstände eines abgebrochenen Battles verwerfen. */
    static void clearBattleStateStatic(Long battleId) {
        METRIC_RESULTS.clear(battleId);
        BATTLE_ANSWERS.remove(battleId);
        QUIZZES.remove(battleId);
        FRIENDLY_FINISHED.remove(battleId);
    }

    private static boolean isParticipant(Battle battle, String playerId) {
        return playerId != null
                && (playerId.equals(battle.getFromPlayer().getId()) || playerId.equals(battle.getToPlayer().getId()));
    }

    private static String otherPlayerId(Battle battle, String playerId) {
        String fromId = battle.getFromPlayer().getId();
        return fromId.equals(playerId) ? battle.getToPlayer().getId() : fromId;
    }

    private static String playerName(Battle battle, String playerId) {
        return battle.getFromPlayer().getId().equals(playerId)
                ? battle.getFromPlayer().getName()
                : battle.getToPlayer().getName();
    }

    private void sendPendingToBoth(Battle battle) {
        String pendingPayload = """
        {
          "type": "battle-pending",
          "battleId": %d
        }
        """.formatted(battle.getId());

        sendToPlayer(battle.getFromPlayer().getId(), pendingPayload);
        sendToPlayer(battle.getToPlayer().getId(), pendingPayload);
    }

    private void sendToPlayer(String playerId, String jsonPayload) {
        // Instance wrapper for existing call sites.
        sendToPlayerStatic(playerId, jsonPayload);
    }

    /**
     * Allows other components (e.g. REST resources) to push messages to players.
     */
    public static void sendToPlayerStatic(String playerId, String jsonPayload) {
        if (playerId == null) return;
        Session s = SESSIONS.get(playerId);
        if (s != null && s.isOpen()) {
            LOG.debug("Sending WS " + typeOf(jsonPayload) + " to player " + playerId);
            s.getAsyncRemote().sendText(jsonPayload);
        } else {
            LOG.debug("No active WebSocket session for player " + playerId + ". Not delivered: " + typeOf(jsonPayload));
        }
    }

    // ---------------------------------------------------------
    // Real-time events (friends + positions)
    // ---------------------------------------------------------

    public static void emitFriendRequestCreated(Long requestId, String fromPlayerId, String toPlayerId) {
        String payload = """
            {
              \"type\": \"friend-request-created\",
              \"requestId\": %d,
              \"fromPlayerId\": \"%s\",
              \"toPlayerId\": \"%s\"
            }
            """.formatted(requestId, escapeJsonStatic(fromPlayerId), escapeJsonStatic(toPlayerId));
        sendToPlayerStatic(fromPlayerId, payload);
        sendToPlayerStatic(toPlayerId, payload);
    }

    /** Freund hat ein Geschenk geschickt (Banner auf der Karte). */
    public static void emitGiftReceived(String fromPlayerId, String toPlayerId) {
        sendToPlayerStatic(toPlayerId, """
            {"type": "gift-received", "fromPlayerId": "%s"}
            """.formatted(escapeJsonStatic(fromPlayerId)));
    }

    public static void emitFriendRequestUpdated(Long requestId, String fromPlayerId, String toPlayerId, String status) {
        String payload = """
            {
              \"type\": \"friend-request-updated\",
              \"requestId\": %d,
              \"fromPlayerId\": \"%s\",
              \"toPlayerId\": \"%s\",
              \"status\": \"%s\"
            }
            """.formatted(
                requestId,
                escapeJsonStatic(fromPlayerId),
                escapeJsonStatic(toPlayerId),
                escapeJsonStatic(status)
        );
        sendToPlayerStatic(fromPlayerId, payload);
        sendToPlayerStatic(toPlayerId, payload);
    }

    public static void emitBattleUpdated(Battle battle) {
        String payload = "{\"type\": \"battle-updated\", \"battleId\": %d, \"status\": \"%s\"}"
                .formatted(battle.getId(), escapeJsonStatic(battle.getStatus()));
        sendToPlayerStatic(battle.getFromPlayer().getId(), payload);
        sendToPlayerStatic(battle.getToPlayer().getId(), payload);
    }

    public static void emitFriendRemoved(String playerId, String friendId) {
        String payload = """
            {
              \"type\": \"friend-removed\",
              \"playerId\": \"%s\",
              \"friendId\": \"%s\"
            }
            """.formatted(escapeJsonStatic(playerId), escapeJsonStatic(friendId));
        sendToPlayerStatic(playerId, payload);
        sendToPlayerStatic(friendId, payload);
    }

    /**
     * "Spieler hat sich bewegt" – nur an Spieler in der Nähe und ohne Koordinaten.
     * Die Apps laden danach selbst die Spieler in ihrem Radius (Datenschutz: niemand
     * bekommt die genaue Position von Spielern, die weit weg sind).
     */
    /** Höchstens ein Positions-Event pro Spieler in diesem Abstand. */
    static final Duration POSITION_EVENT_INTERVAL = Duration.ofSeconds(5);
    private static final Map<String, Long> LAST_POSITION_EVENT_AT = new ConcurrentHashMap<>();

    /** Darf für diesen Spieler jetzt ein Positions-Event raus? (merkt sich den Zeitpunkt) */
    public static boolean mayAnnouncePosition(String playerId) {
        long now = System.currentTimeMillis();
        Long last = LAST_POSITION_EVENT_AT.get(playerId);
        if (last != null && now - last < POSITION_EVENT_INTERVAL.toMillis()) return false;
        LAST_POSITION_EVENT_AT.put(playerId, now);
        return true;
    }

    /** Nur für Tests: Drosselung zurücksetzen. */
    static void resetPositionThrottle() {
        LAST_POSITION_EVENT_AT.clear();
    }

    public static void emitPlayerPositionUpdated(String playerId, Collection<String> recipientIds) {
        String payload = buildPlayerPositionPayload(playerId);
        for (String recipient : recipientIds) {
            if (recipient == null || recipient.equals(playerId)) continue;
            Session s = SESSIONS.get(recipient);
            if (s != null && s.isOpen()) {
                s.getAsyncRemote().sendText(payload);
            }
        }
    }

    static String buildPlayerPositionPayload(String playerId) {
        return """
            {
              \"type\": \"player-position-updated\",
              \"playerId\": \"%s\"
            }
            """.formatted(escapeJsonStatic(playerId));
    }

    static String escapeJsonStatic(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"'  -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.toString();
    }

    private static String jsonStringOrNull(String s) {
        return s == null ? "null" : "\"" + escapeJsonStatic(s) + "\"";
    }

    private void sendError(Session session, String msg) {
        if (session != null && session.isOpen()) {
            LOG.debug("Sending WS error to session " + session.getId() + ": " + msg);
            session.getAsyncRemote().sendText("""
                { "type": "error", "message": "%s" }
                """.formatted(escapeJson(msg == null ? "Unknown error" : msg)));
        }
    }

    private String escapeJson(String s) {
        return escapeJsonStatic(s);
    }

    // ---- Felder aus eingehenden Nachrichten lesen (Jackson) ----

    static Long requireLong(JsonNode msg, String key) {
        JsonNode node = msg.get(key);
        if (node == null || node.isNull()) throw new IllegalArgumentException("Missing field: " + key);
        if (node.isNumber()) return node.asLong();
        try {
            return Long.valueOf(node.asText().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid number for " + key + ": " + node);
        }
    }

    static double requireDouble(JsonNode msg, String key) {
        JsonNode node = msg.get(key);
        if (node == null || node.isNull()) throw new IllegalArgumentException("Missing field: " + key);
        if (node.isNumber()) return node.asDouble();
        try {
            return Double.parseDouble(node.asText().trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid number for " + key + ": " + node);
        }
    }

    static String requireText(JsonNode msg, String key) {
        JsonNode node = msg.get(key);
        if (node == null || node.isNull()) throw new IllegalArgumentException("Missing field: " + key);
        return node.asText();
    }

    /** Spieler-IDs kommen als String (Keycloak) oder bei alten Clients als Zahl. */
    static String playerIdField(JsonNode msg, String key) {
        JsonNode node = msg.get(key);
        if (node == null || node.isNull()) return null;
        return node.asText();
    }

    // ---------------------------------------------------------
    // Wissen
    // ---------------------------------------------------------

    private static final Map<Long, Map<String, Integer>> BATTLE_ANSWERS = new ConcurrentHashMap<>();

    /** So lange haben beide Zeit zum Antworten (die App zeigt den Countdown an). */
    static final Duration DEFAULT_KNOWLEDGE_TIME_LIMIT = Duration.ofSeconds(30);
    /** Nur in Tests verkürzt. */
    static volatile Duration knowledgeTimeLimit = DEFAULT_KNOWLEDGE_TIME_LIMIT;
    /** Puffer für Netzwerk-Verzögerung, bevor das Zeitlimit greift. */
    static final Duration KNOWLEDGE_GRACE = Duration.ofSeconds(3);

    /**
     * Jeder Spieler hat genau eine Antwort (kein Durchprobieren).
     * - Die erste richtige Antwort gewinnt.
     * - Beide falsch → Unentschieden.
     * - Zeitlimit abgelaufen ohne richtige Antwort → Unentschieden.
     */
    private void handleBattleAnswer(JsonNode msg, String playerId) {
        Long battleId   = requireLong(msg, "battleId");
        int answerIndex = requireLong(msg, "answerIndex").intValue();

        if (playerId == null) {
            LOG.debug("battle-answer ohne playerId, ignoriere");
            return;
        }

        Battle battle = battleService.findById(battleId);
        if (battle == null) {
            LOG.debug("battle-answer: battle " + battleId + " nicht gefunden");
            return;
        }
        if (!isParticipant(battle, playerId)) {
            LOG.debug("battle-answer: " + playerId + " gehört nicht zu Battle " + battleId);
            return;
        }

        // Nur für Wissen-Battles (Friendly, Einzelfrage) – die Liga nutzt die Quiz-Show
        if (!isKnowledgeBattle(battle) || control.BattleMode.from(battle.getType()).isQuiz()) {
            LOG.debug("battle-answer ignoriert, kein Wissen-Battle");
            return;
        }

        Integer correctIndex = battle.getChallenge().getCorrectIndex();
        if (correctIndex == null) {
            LOG.debug("battle-answer: correctIndex null, breche ab");
            return;
        }

        // Wenn Battle schon DONE, keine Antworten mehr akzeptieren
        if (!isRunning(battle)) {
            LOG.debug("battle-answer: Battle " + battleId + " läuft nicht (" + battle.getStatus() + "), ignoriere");
            return;
        }

        boolean isCorrect = (answerIndex == correctIndex);

        // Nur die erste Antwort pro Spieler zählt
        Map<String, Integer> answers = BATTLE_ANSWERS.computeIfAbsent(battleId, id -> new ConcurrentHashMap<>());
        if (answers.putIfAbsent(playerId, answerIndex) != null) {
            LOG.debug("battle-answer: " + playerId + " hat in Battle " + battleId + " schon geantwortet, ignoriere");
            return;
        }

        LOG.debugf("battle-answer: battle %d, player %s -> %d (korrekt=%s)",
                battleId, playerId, answerIndex, isCorrect);

        if (isCorrect) {
            // Der erste, der korrekt ist, gewinnt sofort
            sendPendingToBoth(battle);
            computeAndBroadcastResult(battle, List.of(playerId));
            return;
        }

        // Falsch: dem Spieler Bescheid geben, der Gegner kann noch gewinnen
        sendToPlayer(playerId, """
            {
              "type": "battle-answer-feedback",
              "battleId": %d,
              "correct": false
            }
            """.formatted(battleId));

        if (bothAnsweredWrong(battle, answers, correctIndex)) {
            LOG.debug("battle-answer: beide falsch → Unentschieden in Battle " + battleId);
            sendPendingToBoth(battle);
            computeAndBroadcastResult(battle, List.of(NOBODY));
        }
    }

    static boolean bothAnsweredWrong(Battle battle, Map<String, Integer> answers, int correctIndex) {
        Integer from = answers.get(battle.getFromPlayer().getId());
        Integer to   = answers.get(battle.getToPlayer().getId());
        return from != null && to != null && from != correctIndex && to != correctIndex;
    }

    /** Zeitlimit abgelaufen, ohne dass jemand richtig lag → Unentschieden. */
    private void finishKnowledgeBattleAfterTimeLimit(Long battleId) {
        Battle battle = battleService.findById(battleId);
        if (battle == null || !isRunning(battle)) {
            return; // schon ausgewertet oder abgebrochen
        }
        LOG.debug("Wissens-Battle " + battleId + ": Zeitlimit abgelaufen → Unentschieden");
        sendPendingToBoth(battle);
        computeAndBroadcastResult(battle, List.of(NOBODY));
    }

    private boolean isKnowledgeBattle(Battle battle) {
        if (battle == null || battle.getChallenge() == null || battle.getChallenge().getChallengeCategory() == null) {
            return false;
        }
        String name = battle.getChallenge().getChallengeCategory().getName();
        return "Wissen".equalsIgnoreCase(name);
    }

    private static boolean hasAnswered(Long battleId, String playerId) {
        Map<String, Integer> answers = BATTLE_ANSWERS.get(battleId);
        return answers != null && answers.containsKey(playerId);
    }

    private void sendKnowledgeQuestion(Battle battle) {
        String from = battle.getFromPlayer().getId(), to = battle.getToPlayer().getId();
        sendToPlayer(from, buildKnowledgeQuestionPayload(battle, englishApp(from)));
        sendToPlayer(to, buildKnowledgeQuestionPayload(battle, englishApp(to)));

        Long battleId = battle.getId();
        schedule(() -> finishKnowledgeBattleAfterTimeLimit(battleId), knowledgeTimeLimit.plus(KNOWLEDGE_GRACE));
    }

    private String buildKnowledgeQuestionPayload(Battle battle, boolean english) {
        var challenge = battle.getChallenge();
        var en = english ? control.QuizTranslations.english(challenge) : null;
        List<String> choices = en != null ? en.choices()
                : Arrays.asList(challenge.getOptionA(), challenge.getOptionB(), challenge.getOptionC(), challenge.getOptionD());

        String json = """
    {
      "type": "battle-question",
      "battleId": %d,
      "timeLimitSeconds": %d,
      "challenge": {
        "id": %d,
        "text": "%s",
        "category": "%s",
        "choices": ["%s","%s","%s","%s"]
      }
    }
    """.formatted(
                battle.getId(),
                knowledgeTimeLimit.toSeconds(),
                challenge.getId(),
                escapeJson(en != null ? en.text() : challenge.getText()),
                escapeJson(challenge.getChallengeCategory().getName()),
                escapeJson(choices.get(0)),
                escapeJson(choices.get(1)),
                escapeJson(choices.get(2)),
                escapeJson(choices.get(3))
        );
        // correctIndex wird bewusst NICHT mitgeschickt – das Backend prüft die Antwort selbst.
        return json;
    }


    // ---------------------------------------------------------
    // Quiz-Show (Liga Wissen): 4 Fragen, richtig + Tempo
    // ---------------------------------------------------------

    static final int QUIZ_ROUNDS = 4;
    /** Chaos-Stunde „Mega-Quiz“ */
    static final int MEGA_QUIZ_ROUNDS = 6;

    private static int quizRounds() {
        var chaos = io.quarkus.arc.Arc.container().instance(control.ChaosService.class).get();
        return chaos != null && chaos.active(control.ChaosService.Rule.MEGA_QUIZ) ? MEGA_QUIZ_ROUNDS : QUIZ_ROUNDS;
    }
    static final Duration DEFAULT_QUIZ_ROUND_TIME = Duration.ofSeconds(15);
    static final Duration DEFAULT_QUIZ_REVEAL = Duration.ofMillis(3500);
    static final Duration DEFAULT_QUIZ_INTRO = Duration.ofSeconds(3);
    /** Nur in Tests verkürzt. */
    static volatile Duration quizRoundTime = DEFAULT_QUIZ_ROUND_TIME;
    static volatile Duration quizRevealPause = DEFAULT_QUIZ_REVEAL;
    static volatile Duration quizIntro = DEFAULT_QUIZ_INTRO;
    /** Puffer für Netzwerk-Verzögerung, bevor eine Runde ohne Antwort schließt. */
    static final Duration QUIZ_GRACE = Duration.ofSeconds(2);

    private static final ObjectMapper QUIZ_JSON = new ObjectMapper();

    static final class QuizState {
        final Long battleId;
        final String fromId;
        final String toId;
        final List<Challenges> questions;
        int round = -1;
        long roundStartedAt;
        boolean roundClosed = true;
        boolean finished;
        final Map<String, Integer> answers = new HashMap<>();
        final Map<String, Integer> roundPoints = new HashMap<>();
        final Map<String, Integer> scores = new HashMap<>();

        QuizState(Long battleId, String fromId, String toId, List<Challenges> questions) {
            this.battleId = battleId;
            this.fromId = fromId;
            this.toId = toId;
            this.questions = questions;
            scores.put(fromId, 0);
            scores.put(toId, 0);
        }

        boolean isPlayer(String id) {
            return fromId.equals(id) || toId.equals(id);
        }
    }

    private static final Map<Long, QuizState> QUIZZES = new ConcurrentHashMap<>();

    /** Richtig = 100 Punkte + bis zu 50 Tempo-Bonus (je schneller, desto mehr). Falsch/keine Antwort = 0. */
    static int quizPoints(boolean correct, long elapsedMs, long limitMs) {
        if (!correct) return 0;
        double remaining = Math.max(0, Math.min(1, 1 - (double) elapsedMs / Math.max(1, limitMs)));
        return 100 + (int) Math.round(50 * remaining);
    }

    private void startQuiz(Battle battle) {
        List<Challenges> questions = battleService.quizQuestions(battle.getId(), quizRounds());
        if (questions.isEmpty()) {
            computeAndBroadcastResult(battle, List.of(NOBODY));
            return;
        }
        Long battleId = battle.getId();
        QUIZZES.put(battleId, new QuizState(battleId, battle.getFromPlayer().getId(), battle.getToPlayer().getId(), questions));
        LOG.debug("Quiz-Show startet: Battle " + battleId + " mit " + questions.size() + " Fragen");
        schedule(() -> startQuizRound(battleId, 0), quizIntro);
    }

    /**
     * Später ausführen. Der Scheduler hat nur einen Thread – er stößt die Aufgabe nur an, ausgeführt wird sie im
     * Worker-Pool (Auswertungen schreiben in die Datenbank; sonst warten alle Quiz-Shows aufeinander).
     */
    private void schedule(Runnable task, Duration delay) {
        RESULT_TIMEOUTS.schedule(() -> MESSAGE_WORKERS.execute(() -> {
            try { task.run(); } catch (Exception e) { LOG.warn("Geplante Aufgabe fehlgeschlagen", e); }
        }), delay.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void startQuizRound(Long battleId, int round) {
        QuizState q = QUIZZES.get(battleId);
        if (q == null) return;
        String fromPayload, toPayload;
        synchronized (q) {
            if (q.finished || round >= q.questions.size()) return;
            q.round = round;
            q.answers.clear();
            q.roundPoints.clear();
            q.roundClosed = false;
            q.roundStartedAt = System.currentTimeMillis();
            fromPayload = quizQuestion(q, quizRoundTime.toMillis(), englishApp(q.fromId)).toString();
            toPayload = quizQuestion(q, quizRoundTime.toMillis(), englishApp(q.toId)).toString();
        }
        sendToPlayer(q.fromId, fromPayload);
        sendToPlayer(q.toId, toPayload);
        if (control.PracticeBot.is(q.fromId) || control.PracticeBot.is(q.toId)) {
            botQuizAnswer(battleId, round);
        }
        schedule(() -> closeQuizRound(battleId, round), quizRoundTime.plus(QUIZ_GRACE));
    }

    /** Aktuelle Frage mit Restzeit und eigener Antwort, z.B. nach einem Neustart der App. */
    private String currentQuizQuestionPayload(Long battleId, String playerId) {
        QuizState q = QUIZZES.get(battleId);
        if (q == null) return null;
        synchronized (q) {
            if (q.finished || q.roundClosed || q.round < 0) return null;
            long remaining = quizRoundTime.toMillis() - (System.currentTimeMillis() - q.roundStartedAt);
            ObjectNode root = quizQuestion(q, Math.max(0, remaining), englishApp(playerId));
            Integer own = q.answers.get(playerId);
            if (own != null) root.put("ownAnswer", own);
            // Nur ob der Gegner geantwortet hat, nie was
            root.put("opponentAnswered", q.answers.keySet().stream().anyMatch(p -> !p.equals(playerId)));
            return root.toString();
        }
    }

    /** Antworten in Datenbank-Reihenfolge (auch auf Englisch), damit answerIndex und correctIndex passen. */
    private ObjectNode quizQuestion(QuizState q, long remainingMs, boolean english) {
        Challenges c = q.questions.get(q.round);
        var en = english ? control.QuizTranslations.english(c) : null;
        ObjectNode root = QUIZ_JSON.createObjectNode();
        root.put("type", "quiz-question");
        root.put("battleId", q.battleId);
        root.put("round", q.round + 1);
        root.put("rounds", q.questions.size());
        root.put("timeLimitSeconds", quizRoundTime.toSeconds());
        root.put("remainingMs", remainingMs);
        ObjectNode question = root.putObject("question");
        question.put("id", c.getId());
        question.put("text", en != null ? en.text() : c.getText());
        var choices = question.putArray("choices");
        if (en != null) en.choices().forEach(choices::add);
        else choices.add(c.getOptionA()).add(c.getOptionB()).add(c.getOptionC()).add(c.getOptionD());
        // correctIndex wird erst in der Auflösung verraten
        ObjectNode scores = root.putObject("scores");
        q.scores.forEach(scores::put);
        return root;
    }

    private void handleQuizAnswer(JsonNode msg, String playerId) {
        Long battleId = requireLong(msg, "battleId");
        int round = msg.path("round").asInt(-1) - 1;
        int answerIndex = msg.path("answerIndex").asInt(-1);
        if (control.PracticeBot.is(playerId) || !applyQuizAnswer(battleId, round, playerId, answerIndex)) {
            LOG.debug("quiz-answer ignoriert: " + msg);
        }
    }

    /** @return false, wenn der Spieler nicht zu dieser Quiz-Show gehört */
    private boolean applyQuizAnswer(Long battleId, int round, String playerId, int answerIndex) {
        QuizState q = QUIZZES.get(battleId);
        if (q == null || playerId == null || !q.isPlayer(playerId)) {
            return false;
        }
        boolean bothAnswered;
        synchronized (q) {
            if (q.finished || q.roundClosed || round != q.round) return true;
            if (q.answers.putIfAbsent(playerId, answerIndex) != null) return true; // nur die erste Antwort zählt
            Challenges c = q.questions.get(q.round);
            long elapsed = System.currentTimeMillis() - q.roundStartedAt;
            boolean correct = c.getCorrectIndex() != null && c.getCorrectIndex() == answerIndex;
            q.roundPoints.put(playerId, quizPoints(correct, elapsed, quizRoundTime.toMillis()));
            bothAnswered = q.answers.size() >= 2;
        }
        // Der Gegner sieht, dass ich geantwortet habe – aber nicht was
        String other = q.fromId.equals(playerId) ? q.toId : q.fromId;
        sendToPlayer(other, "{\"type\":\"quiz-opponent-answered\",\"battleId\":" + battleId + ",\"round\":" + (round + 1) + "}");
        if (bothAnswered) {
            closeQuizRound(battleId, round);
        }
        return true;
    }

    private void closeQuizRound(Long battleId, int round) {
        QuizState q = QUIZZES.get(battleId);
        if (q == null) return;
        String payload;
        boolean last;
        synchronized (q) {
            if (q.finished || q.roundClosed || q.round != round) return;
            q.roundClosed = true;
            for (String p : List.of(q.fromId, q.toId)) {
                q.scores.merge(p, q.roundPoints.getOrDefault(p, 0), Integer::sum);
            }
            last = round >= q.questions.size() - 1;
            Challenges c = q.questions.get(round);
            ObjectNode root = QUIZ_JSON.createObjectNode();
            root.put("type", "quiz-round-result");
            root.put("battleId", battleId);
            root.put("round", round + 1);
            root.put("rounds", q.questions.size());
            root.put("correctIndex", c.getCorrectIndex() == null ? -1 : c.getCorrectIndex());
            root.put("last", last);
            ObjectNode answers = root.putObject("answers");
            for (String p : List.of(q.fromId, q.toId)) {
                ObjectNode a = answers.putObject(p);
                a.put("answerIndex", q.answers.getOrDefault(p, -1));
                a.put("points", q.roundPoints.getOrDefault(p, 0));
            }
            ObjectNode scores = root.putObject("scores");
            q.scores.forEach(scores::put);
            payload = root.toString();
            // Antworten des Bots sind gewürfelt – würden die "fast alle falsch"-Statistik verfälschen
            if (!control.PracticeBot.is(q.fromId) && !control.PracticeBot.is(q.toId)) {
                recordQuizStat(c, q.answers.get(q.fromId), q.answers.get(q.toId));
            }
        }
        sendToPlayer(q.fromId, payload);
        sendToPlayer(q.toId, payload);
        if (last) {
            schedule(() -> finishQuiz(battleId), quizRevealPause);
        } else {
            schedule(() -> startQuizRound(battleId, round + 1), quizRevealPause);
        }
    }

    /** Statistik fürs Dashboard: welche Fragen fast alle falsch beantworten (oft ein Fehler in der Frage). */
    private void recordQuizStat(Challenges c, Integer a, Integer b) {
        if (quizStats == null || c.getCorrectIndex() == null) return;
        int correct = 0, wrong = 0, none = 0;
        for (Integer answer : new Integer[]{a, b}) {
            if (answer == null || answer < 0) none++;
            else if (answer.equals(c.getCorrectIndex())) correct++;
            else wrong++;
        }
        long id = c.getId();
        int fc = correct, fw = wrong, fn = none;
        MESSAGE_WORKERS.execute(() -> quizStats.record(id, fc, fw, fn));
    }

    private void finishQuiz(Long battleId) {
        QuizState q = QUIZZES.get(battleId);
        if (q == null) return;
        int from, to;
        synchronized (q) {
            if (q.finished) return;
            q.finished = true;
            from = q.scores.getOrDefault(q.fromId, 0);
            to = q.scores.getOrDefault(q.toId, 0);
        }
        Battle battle = battleService.findById(battleId);
        if (battle == null || !isRunning(battle)) {
            QUIZZES.remove(battleId);
            return;
        }
        String winner = from > to ? q.fromId : to > from ? q.toId : NOBODY;
        LOG.debugf("Quiz-Show %d beendet: %d : %d", battleId, (Integer) from, (Integer) to);
        computeAndBroadcastResult(battle, List.of(winner));
    }

    /** Geheimnis gelüftet? Übungs-Quiz-Show gegen den Dummy zu Ende gespielt → GlitchSecret zählt mit. */
    private String buildSecretJson(Battle battle) {
        if (!control.PracticeBot.isPractice(battle) || !control.BattleMode.from(battle.getType()).isQuiz()) return "";
        QuizState q = QUIZZES.get(battle.getId());
        if (q == null) return "";
        String human;
        int score;
        synchronized (q) {
            if (!q.finished) return "";   // aufgegeben zählt nicht
            human = control.PracticeBot.is(q.fromId) ? q.toId : q.fromId;
            score = q.scores.getOrDefault(human, 0);
        }
        return glitchSecret.recordPracticeQuiz(human, score)
                ? ",\n      \"secretUnlocked\": \"%s\"".formatted(control.GlitchSecret.ID) : "";
    }

    /** Kassiertes Kopfgeld fürs Ergebnis ("bountyBonus"), sonst leer. */
    private String buildBountyJson(Long battleId, String winnerId) {
        if (winnerId == null) return "";
        Battle b = battleService.findById(battleId);
        Integer bonus = b == null ? null : b.getBountyBonus();
        String json = bonus == null || bonus <= 0 ? "" : ",\n      \"bountyBonus\": %d".formatted(bonus);
        // Figur des Siegers eine Stufe höher
        Integer level = b == null ? null : b.getWinnerLevelUp();
        return level == null ? json : json + ",\n      \"winnerLevelUp\": %d".formatted(level);
    }

    /** Endstand der Quiz-Show fürs Ergebnis ("quiz": {fromScore, toScore}), sonst leer. */
    private String buildQuizJson(Long battleId) {
        QuizState q = QUIZZES.get(battleId);
        if (q == null) return "";
        synchronized (q) {
            return ",\n      \"quiz\": {\"fromScore\": %d, \"toScore\": %d}".formatted(
                    q.scores.getOrDefault(q.fromId, 0), q.scores.getOrDefault(q.toId, 0));
        }
    }

    // ---------------------------------------------------------
    // Friendly ohne Messung: beide tippen "Geschafft" → Unentschieden, Aufgeben → der andere gewinnt
    // ---------------------------------------------------------

    private static final Map<Long, Set<String>> FRIENDLY_FINISHED = new ConcurrentHashMap<>();

    private void handleFriendlyFinished(JsonNode msg, String playerId) {
        Long battleId = requireLong(msg, "battleId");
        Battle battle = battleService.findById(battleId);
        if (battle == null || playerId == null || !isParticipant(battle, playerId) || !isRunning(battle)
                || control.BattleMode.from(battle.getType()) != control.BattleMode.FRIENDLY) {
            LOG.debug("friendly-finished ignoriert: " + msg);
            return;
        }
        Set<String> finished = FRIENDLY_FINISHED.computeIfAbsent(battleId, id -> ConcurrentHashMap.newKeySet());
        if (!finished.add(playerId)) return;
        sendToPlayer(otherPlayerId(battle, playerId),
                "{\"type\":\"opponent-finished\",\"battleId\":" + battleId + "}");
        if (finished.size() >= 2) {
            sendPendingToBoth(battle);
            computeAndBroadcastResult(battle, List.of(NOBODY));
        }
    }

    // ---------------------------------------------------------
    // Check-In-Spot
    // ---------------------------------------------------------

    private void handleCheckinDone(Battle battle, String senderId) {
        if (!isParticipant(battle, senderId)) {
            LOG.debugf("CHECKIN_DONE: sender %s gehört nicht zu Battle %d",
                    senderId, battle.getId());
            return;
        }

        // Wer zuerst eincheckt, gewinnt
        sendPendingToBoth(battle);
        computeAndBroadcastResult(battle, List.of(senderId));
    }

    // ---------------------------------------------------------
    // Messwert-Challenges (Sprint, Lautstärke, Kompass, Kamera, Schütteln, Liegestütze)
    // ---------------------------------------------------------

    /**
     * Speichert den Messwert eines Spielers. Sobald beide Werte da sind, wird ausgewertet.
     * Fehlt der zweite Wert nach resultWait, wird trotzdem ausgewertet
     * (fehlender Wert = schlechtester Wert), damit niemand ewig wartet.
     */
    private void handleMetricResult(JsonNode msg, String playerId, MetricResults.Kind kind, String valueField) {
        Long battleId = requireLong(msg, "battleId");
        double value  = requireDouble(msg, valueField);

        LOG.debug("➡️ " + kind.key + "-result: battleId=" + battleId + ", value=" + value + ", player=" + playerId);

        Battle battle = battleService.findById(battleId);
        if (battle == null) {
            LOG.debug(kind.key + "-result: battle " + battleId + " nicht gefunden");
            return;
        }
        if (!isParticipant(battle, playerId)) {
            LOG.debug(kind.key + "-result: " + playerId + " gehört nicht zu Battle " + battleId);
            return;
        }
        if (!isRunning(battle)) {
            LOG.debug(kind.key + "-result: Battle " + battleId + " läuft nicht (" + battle.getStatus() + ")");
            return;
        }
        // Nur der Messwert der gespielten Challenge zählt – sonst könnte ein falscher Wert die Siegregel umdrehen
        if (control.BattleMode.from(battle.getType()).isQuiz() || MetricResults.Kind.forChallenge(battle.getChallenge()) != kind) {
            LOG.debug(kind.key + "-result ignoriert: passt nicht zur Challenge von Battle " + battleId);
            return;
        }

        String fromId = battle.getFromPlayer().getId();
        String toId   = battle.getToPlayer().getId();

        if (control.PracticeBot.is(playerId)) return;
        // Vor dem Auswerten, Übungs-Battles nicht
        if (!control.PracticeBot.isPractice(battle)) {
            battleMetrics.save(battleId, playerId, kind.key, MetricResults.clamp(kind, value));
        }
        boolean bothThere = METRIC_RESULTS.record(battleId, kind, playerId, value, fromId, toId);
        if (bothThere) {
            evaluateMetricBattle(battleId);
            return;
        }
        if (control.PracticeBot.isPractice(battle)) {
            Double own = METRIC_RESULTS.value(battleId, playerId); // schon begrenzt
            schedule(() -> botMetric(battleId, kind, own, fromId, toId), botMetricDelay);
        }

        LOG.debug(kind.key + "-result von " + playerId + " gespeichert, warte auf Gegner...");
        sendToPlayer(playerId, "{\"type\":\"battle-pending\",\"battleId\":" + battleId + "}");

        schedule(() -> evaluateMetricBattle(battleId), resultWait);
    }

    private void evaluateMetricBattle(Long battleId) {
        Battle battle = battleService.findById(battleId);
        if (battle == null || !isRunning(battle) || METRIC_RESULTS.kind(battleId) == null) {
            return; // schon ausgewertet (z.B. beide Werte kamen vor dem Timeout)
        }

        String fromId = battle.getFromPlayer().getId();
        String toId   = battle.getToPlayer().getId();

        MetricResults.Outcome outcome = METRIC_RESULTS.decide(battleId, fromId, toId);
        LOG.debug("✅ " + METRIC_RESULTS.kind(battleId).key + " ausgewertet für Battle " + battleId
                + ": from=" + METRIC_RESULTS.value(battleId, fromId)
                + ", to=" + METRIC_RESULTS.value(battleId, toId) + " -> " + outcome);

        sendPendingToBoth(battle);

        List<String> votes = switch (outcome) {
            case FROM_WINS -> List.of(fromId);
            case TO_WINS   -> List.of(toId);
            // Übung: kein Konflikt-Abzug wegen eines Bots
            case CONFLICT  -> control.PracticeBot.isPractice(battle) ? List.of(NOBODY) : List.of(fromId, toId);
            case DRAW      -> List.of(NOBODY);
        };
        computeAndBroadcastResult(battle, votes);
    }
}
