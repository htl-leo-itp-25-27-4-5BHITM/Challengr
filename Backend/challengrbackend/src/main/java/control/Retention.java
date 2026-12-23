package control;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Wie viele Spieler nach 1, 7 und 28 Tagen wiederkommen. */
public final class Retention {

    static final List<Integer> DAYS = List.of(1, 7, 28);

    /**
     * @param day     Tage seit dem Anlegen des Kontos
     * @param players Spieler, bei denen dieser Tag schon ganz vorbei ist (nur sie zählen)
     * @param onDay   davon genau an diesem Tag aktiv
     * @param later   davon an diesem Tag oder irgendwann danach aktiv
     */
    public record Row(int day, long players, long onDay, long later) {}

    private Retention() {}

    static List<Row> rows(Map<String, LocalDate> joined, Map<LocalDate, Set<String>> activeByDay, LocalDate today) {
        Map<String, LocalDate> lastActive = new HashMap<>();
        activeByDay.forEach((d, ids) -> ids.forEach(id -> lastActive.merge(id, d, (a, b) -> a.isAfter(b) ? a : b)));

        return DAYS.stream().map(n -> {
            long players = 0, onDay = 0, later = 0;
            for (var e : joined.entrySet()) {
                LocalDate target = e.getValue().plusDays(n);
                if (!target.isBefore(today)) continue; // heute läuft noch
                players++;
                if (activeByDay.getOrDefault(target, Set.of()).contains(e.getKey())) onDay++;
                LocalDate last = lastActive.get(e.getKey());
                if (last != null && !last.isBefore(target)) later++;
            }
            return new Row(n, players, onDay, later);
        }).toList();
    }
}
