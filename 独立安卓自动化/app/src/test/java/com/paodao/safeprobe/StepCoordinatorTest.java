package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class StepCoordinatorTest {
    private StepCoordinator start() { return new StepCoordinator(CompiledPlan.compile("TAP 1 2\nWAIT 100")); }
    @Test public void sequentialVerifiedCompletionOnly() {
        StepCoordinator c = start(); StepCoordinator.Request a = c.requestNext();
        assertEquals(CompiledPlan.Kind.TAP, a.action.kind); assertNull(c.requestNext());
        assertTrue(c.complete(a, true)); assertEquals(1, c.completedCount());
        StepCoordinator.Request b = c.requestNext(); assertEquals(CompiledPlan.Kind.WAIT, b.action.kind);
        assertTrue(c.complete(b, true)); assertEquals(StepCoordinator.State.DONE, c.state());
        assertNull(c.requestNext());
    }
    @Test public void lateOrWrongResultCannotAdvance() {
        StepCoordinator c = start(); StepCoordinator.Request old = c.requestNext(); assertTrue(c.complete(old, true));
        StepCoordinator.Request current = c.requestNext(); assertFalse(c.complete(old, true));
        assertEquals(StepCoordinator.State.IN_FLIGHT, c.state()); assertEquals(1, c.completedCount());
        assertTrue(c.complete(current, true)); assertFalse(c.complete(current, true));
    }
    @Test public void stopInvalidatesInFlightResult() {
        StepCoordinator c = start(); StepCoordinator.Request a = c.requestNext(); c.stop("USER_STOP");
        assertFalse(c.complete(a, true)); assertNull(c.requestNext());
        assertEquals(0, c.completedCount()); assertEquals("USER_STOP", c.stopReason());
    }
    @Test public void unverifiedResultStopsWithoutRetry() {
        StepCoordinator c = start(); StepCoordinator.Request a = c.requestNext();
        assertFalse(c.complete(a, false)); assertEquals(StepCoordinator.State.STOPPED, c.state());
        assertNull(c.requestNext()); assertEquals("UNCONFIRMED_RESULT", c.stopReason());
    }
    @Test public void requestsFromAnotherCoordinatorAreRejected() {
        StepCoordinator a = start(), b = start(); StepCoordinator.Request fromA = a.requestNext(); b.requestNext();
        assertFalse(b.complete(fromA, true)); assertEquals(StepCoordinator.State.IN_FLIGHT, b.state());
    }
    @Test(expected=IllegalArgumentException.class) public void nullPlanRejected() { new StepCoordinator(null); }
}
