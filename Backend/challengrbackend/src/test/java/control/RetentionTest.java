package control;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RetentionTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    @Test
    void countsOnlyPlayersWhoseDayIsOver() {
        Map<String, LocalDate> joined = Map.of(
                "alt", TODAY.minusDays(29),       // alle drei Tage vorbei
                "woche", TODAY.minusDays(8),
                "gestern", TODAY.minusDays(1));   // Tag 1 ist heute und läuft noch
        Map<LocalDate, Set<String>> active = Map.of(
                TODAY.minusDays(29), Set.of("alt"),
                TODAY.minusDays(28), Set.of("alt"),
                TODAY.minusDays(8), Set.of("woche"),
                TODAY.minusDays(1), Set.of("woche", "gestern"),
                TODAY, Set.of("alt", "gestern", "ohne-anlegedatum"));

        assertEquals(List.of(
                new Retention.Row(1, 2, 1, 2),    // alt am Tag 1, woche erst später
                new Retention.Row(7, 2, 1, 2),    // woche genau am Tag 7, alt später
                new Retention.Row(28, 1, 0, 1)),  // alt erst am Tag 29
                Retention.rows(joined, active, TODAY));
    }

    @Test
    void nobodyYetMeansZeros() {
        assertEquals(new Retention.Row(1, 0, 0, 0), Retention.rows(Map.of(), Map.of(), TODAY).get(0));
    }
}
