package boundary;

import entity.Challenges;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Messwerte der iPhone-Challenges (Sprint, Lautstärke, Kompass, Kamera, Schütteln, Liegestütze).
 * Hält pro Battle die Werte beider Spieler und entscheidet, wer gewonnen hat.
 */
public class MetricResults {

    public enum Kind {
        SPRINT("sprint", true, 0.0, Tie.DRAW, false),
        LOUDNESS("loudness", true, -60.0, Tie.DRAW, false),
        COMPASS("compass", false, Double.MAX_VALUE, Tie.DRAW, false),
        CAMERA("camera", true, 0.0, Tie.DRAW, false),
        SHAKE("shake", true, 0.0, Tie.DRAW, true),
        PUSHUP("pushup", true, 0.0, Tie.CONFLICT, true),
        /** Länder-Kompass: Abweichung zur Richtung des Landes in Grad (0–180), weniger gewinnt */
        COUNTRY("country", false, Double.MAX_VALUE, Tie.DRAW, false),
        /** Reaktionstest: Mittel aus 3 Runden in ms, weniger gewinnt (zu früh getippt = Strafzeit) */
        REACTION("reaction", false, Double.MAX_VALUE, Tie.DRAW, true),
        /** Zeitgefühl: Abweichung zur Zielzeit in ms, weniger gewinnt */
        TIMING("timing", false, Double.MAX_VALUE, Tie.DRAW, true);

        /** Name im "metrics"-Block von battle-result. */
        public final String key;
        /** true = höherer Wert gewinnt, false = niedrigerer (Kompass: Abweichung). */
        public final boolean higherWins;
        /** Wert für einen Spieler, der nichts geschickt hat (nach Timeout). */
        public final double missingValue;
        public final Tie onTie;
        /** Ganzzahlig anzeigen (Anzahl Schüttler / Liegestütze). */
        public final boolean integer;

        Kind(String key, boolean higherWins, double missingValue, Tie onTie, boolean integer) {
            this.key = key;
            this.higherWins = higherWins;
            this.missingValue = missingValue;
            this.onTie = onTie;
            this.integer = integer;
        }

        /**
         * Welcher Messwert zu dieser Challenge gehört; null = wird nicht gemessen.
         * Erkennung am Text wie in der App (BattleScreen.forChallenge) – beide Stellen zusammen ändern.
         */
        static Kind forChallenge(Challenges challenge) {
            if (!isIphone(challenge) || isCheckInSpot(challenge)) return null;
            String text = challenge.getText();
            String lower = text.toLowerCase(java.util.Locale.ROOT);
            if (text.contains("Sprint-Challenge")) return SPRINT;
            if (text.contains("Schrei-Challenge")) return LOUDNESS;
            // vor "kompass" prüfen – der Länder-Kompass enthält das Wort auch
            if (text.startsWith("Länder-Kompass")) return COUNTRY;
            if (text.startsWith("Reaktions-Test")) return REACTION;
            if (text.startsWith("Zeitgefühl")) return TIMING;
            if (lower.contains("kamera") || lower.contains("camera") || lower.contains("foto")) return CAMERA;
            if (lower.contains("compass") || lower.contains("kompass")) return COMPASS;
            if (lower.contains("shake") || lower.contains("schüttel")) return SHAKE;
            if (lower.contains("liegest") || lower.contains("pushup")) return PUSHUP;
            return null;
        }
    }

    /** Einzige Challenge, bei der "eingecheckt" das Battle entscheidet. */
    static boolean isCheckInSpot(Challenges challenge) {
        return isIphone(challenge) && challenge.getText().contains("Check-In-Spot");
    }

    private static boolean isIphone(Challenges challenge) {
        return challenge != null && challenge.getText() != null && challenge.getChallengeCategory() != null
                && control.BattleMode.REALLIFE_CATEGORY.equals(challenge.getChallengeCategory().getName());
    }

    /** Unmögliche Werte begrenzen (Schutz gegen manipulierte Nachrichten). */
    static double clamp(Kind kind, double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return kind.missingValue;
        return switch (kind) {
            case COUNTRY, COMPASS -> Math.max(0, Math.min(180, v));
            case REACTION -> Math.max(100, Math.min(5000, v));   // unter 100 ms schafft niemand
            case TIMING -> Math.max(0, Math.min(60_000, v));
            case SPRINT -> Math.max(0, Math.min(150, v));        // 15 s, Weltrekord-Tempo
            case LOUDNESS -> Math.max(-60, Math.min(0, v));      // dB, 0 = Mikrofon am Anschlag
            case CAMERA -> Math.max(0, Math.min(1, v));
            case SHAKE -> Math.max(0, Math.min(8000, v));        // 10 s, 100 Werte pro Sekunde, im Schnitt 8 g
            case PUSHUP -> Math.max(0, Math.min(60, v));         // 30 s, zwei pro Sekunde
        };
    }

    public enum Tie { DRAW, CONFLICT }

    public enum Outcome { FROM_WINS, TO_WINS, DRAW, CONFLICT }

    private record Entry(Kind kind, Map<String, Double> values) {}

    private final Map<Long, Entry> entries = new ConcurrentHashMap<>();

    /**
     * Speichert den Wert eines Spielers (ein späterer Wert desselben Spielers überschreibt nicht).
     *
     * @return true, wenn jetzt beide Spieler einen Wert haben
     */
    public synchronized boolean record(Long battleId, Kind kind, String playerId, double value,
                                       String fromId, String toId) {
        Entry entry = entries.computeIfAbsent(battleId, id -> new Entry(kind, new LinkedHashMap<>()));
        entry.values().putIfAbsent(playerId, clamp(kind, value));
        return entry.values().containsKey(fromId) && entry.values().containsKey(toId);
    }

    public synchronized Kind kind(Long battleId) {
        Entry entry = entries.get(battleId);
        return entry == null ? null : entry.kind();
    }

    public synchronized Double value(Long battleId, String playerId) {
        Entry entry = entries.get(battleId);
        return entry == null ? null : entry.values().get(playerId);
    }

    public synchronized void clear(Long battleId) {
        entries.remove(battleId);
    }

    /** Entscheidet anhand der gespeicherten Werte (fehlende Werte zählen als missingValue). */
    public synchronized Outcome decide(Long battleId, String fromId, String toId) {
        Entry entry = entries.get(battleId);
        if (entry == null) return Outcome.DRAW;
        Kind kind = entry.kind();
        double from = entry.values().getOrDefault(fromId, kind.missingValue);
        double to   = entry.values().getOrDefault(toId, kind.missingValue);
        return decide(kind, from, to);
    }

    static Outcome decide(Kind kind, double from, double to) {
        if (Double.compare(from, to) == 0) {
            return kind.onTie == Tie.CONFLICT ? Outcome.CONFLICT : Outcome.DRAW;
        }
        boolean fromBetter = kind.higherWins ? from > to : from < to;
        return fromBetter ? Outcome.FROM_WINS : Outcome.TO_WINS;
    }
}
