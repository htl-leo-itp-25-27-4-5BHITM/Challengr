package boundary;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class MissedResultsTest {
    private final MissedResults results = new MissedResults();
    private final Instant now = Instant.parse("2026-12-29T18:00:00Z");

    @Test
    void oldAppGetsAMissedResultExactlyOnce() {
        results.missed("a", 1, "r1", now);
        assertEquals("r1", results.take("a", false, now.plusSeconds(60)));
        assertNull(results.take("a", false, now.plusSeconds(61)));
        assertNull(results.take("b", false, now));
    }

    @Test
    void newAppGetsItUntilItConfirms() {
        results.awaitConfirmation("a", 1, "r1", now);
        assertEquals("r1", results.take("a", true, now.plusSeconds(5)));
        assertEquals("r1", results.take("a", true, now.plusSeconds(9)));
        results.confirmed("a", 2); // andere Nummer ändert nichts
        assertEquals("r1", results.take("a", true, now.plusSeconds(10)));
        results.confirmed("a", 1);
        assertNull(results.take("a", true, now.plusSeconds(11)));
    }

    @Test
    void oldAppNeverGetsAPossibleDuplicate() {
        results.awaitConfirmation("a", 1, "r1", now);
        assertNull(results.take("a", false, now.plusSeconds(5)));
    }

    @Test
    void failedSendCountsAsMissedButNeverReplacesANewerResult() {
        results.awaitConfirmation("a", 1, "r1", now);
        results.awaitConfirmation("a", 2, "r2", now);
        results.missed("a", 1, "r1", now);
        assertNull(results.take("a", false, now));
        results.missed("a", 2, "r2", now);
        assertEquals("r2", results.take("a", false, now));
    }

    @Test
    void oldOrForgottenResultsAreGoneAndResendingDoesNotExtend() {
        results.missed("a", 1, "r1", now);
        results.missed("a", 1, "r1", now.plusSeconds(600));
        assertNull(results.take("a", true, now.plus(MissedResults.KEEP).plusSeconds(1)));
        results.missed("b", 1, "r1", now);
        results.forget("b");
        assertNull(results.take("b", true, now));
    }
}
