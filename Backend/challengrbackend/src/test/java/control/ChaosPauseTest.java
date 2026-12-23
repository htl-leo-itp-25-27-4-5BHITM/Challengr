package control;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** Pausierte Chaos-Stunde: auch mitten im Zeitfenster des Tages gilt keine Regel. */
class ChaosPauseTest {

    private final Instant inside = ChaosService.windowFor(LocalDate.of(2026, 12, 23)).start().plusSeconds(60);

    @AfterEach
    void reset() {
        ChaosService.enabled = false;
    }

    @Test
    void nothingRunsWhilePaused() {
        assertTrue(ChaosService.at(inside).isEmpty());
    }

    @Test
    void runsAgainWhenSwitchedOn() {
        ChaosService.enabled = true;
        assertTrue(ChaosService.at(inside).isPresent());
        assertTrue(ChaosService.at(inside.minusSeconds(120)).isEmpty(), "vor dem Start");
    }
}
