package boundary;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MissedResultsTest {
    private final MissedResults results = new MissedResults();
    private final Instant now = Instant.parse("2026-12-29T18:00:00Z");

    @Test
    void offlineGetsItOnceOnReconnect() {
        results.sent("a", "r1", null, now);
        assertEquals("r1", results.take("a", null, now.plusSeconds(60)));
        assertNull(results.take("a", null, now.plusSeconds(61)));
        assertNull(results.take("b", null, now));
    }

    @Test
    void deliveredResultIsNotRepeated() {
        results.sent("a", "r1", "s1", now);
        assertNull(results.take("a", null, now.plusSeconds(5)));
        assertNull(results.take("a", "s0", now.plusSeconds(5)));
    }

    @Test
    void sentOverALostConnectionCountsAsMissed() {
        results.sent("a", "r1", "s1", now);
        assertEquals("r1", results.take("a", "s1", now.plusSeconds(20)));
    }

    @Test
    void failedSendCountsAsMissedButOnlyForThatResult() {
        results.sent("a", "r1", "s1", now);
        results.sent("a", "r2", "s1", now);
        results.failed("a", "r1");
        assertNull(results.take("a", null, now));
        results.failed("a", "r2");
        assertEquals("r2", results.take("a", null, now));
    }

    @Test
    void oldOrForgottenResultsAreGone() {
        results.sent("a", "r1", null, now);
        assertNull(results.take("a", null, now.plus(MissedResults.KEEP).plusSeconds(1)));
        results.sent("a", "r1", null, now);
        results.forget("a");
        assertNull(results.take("a", null, now));
    }
}
