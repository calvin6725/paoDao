package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class BoundedRunnerTest {
    private BoundedRunner start() { return new BoundedRunner(CompiledPlan.compile("TAP 10 10\nWAIT 100"), 500); }
    @Test public void noAutomaticAdvanceAndOneAtATime() {
        BoundedRunner r=start(); BoundedRunner.Pending a=r.begin(0); assertNotNull(a);
        assertNull(r.begin(1)); assertTrue(r.complete(a,true,100));
        assertEquals(1,r.completedCount()); assertEquals(StepCoordinator.State.READY,r.state());
        BoundedRunner.Pending b=r.begin(101); assertNotNull(b); assertTrue(r.complete(b,true,102));
        assertEquals(StepCoordinator.State.DONE,r.state());
    }
    @Test public void timeoutInvalidatesLateCompletion() {
        BoundedRunner r=start(); BoundedRunner.Pending a=r.begin(0); r.checkTimeout(500);
        assertEquals("TIMEOUT",r.stopReason()); assertFalse(r.complete(a,true,501)); assertNull(r.begin(502));
    }
    @Test public void deadlineIsExclusive() {
        BoundedRunner r=start(); BoundedRunner.Pending a=r.begin(0);
        assertFalse(r.complete(a,true,500)); assertEquals("TIMEOUT",r.stopReason());
    }
    @Test public void wrongResultAndRepeatedResultIgnored() {
        BoundedRunner r=start(), other=start(); BoundedRunner.Pending a=r.begin(0), b=other.begin(0);
        assertFalse(r.complete(b,true,1)); assertTrue(r.complete(a,true,2));
        BoundedRunner.Pending next=r.begin(3); assertFalse(r.complete(a,true,4));
        assertTrue(r.complete(next,true,5));
    }
    @Test public void unverifiedAndStopNeverRetry() {
        BoundedRunner r=start(); BoundedRunner.Pending a=r.begin(0);
        assertFalse(r.complete(a,false,1)); assertEquals("UNCONFIRMED_RESULT",r.stopReason()); assertNull(r.begin(2));
        BoundedRunner r2=start(); BoundedRunner.Pending p=r2.begin(0); r2.stop("USER_STOP");
        assertFalse(r2.complete(p,true,1)); assertEquals(0,r2.completedCount());
    }
    @Test public void backwardsOrOverflowClockStops() {
        BoundedRunner r=start(); r.begin(100); r.checkTimeout(99); assertEquals("INVALID_CLOCK",r.stopReason());
        BoundedRunner r2=start(); assertNull(r2.begin(Long.MAX_VALUE)); assertEquals("INVALID_CLOCK",r2.stopReason());
    }
    @Test(expected=IllegalArgumentException.class) public void missingTimeoutRejected() {
        new BoundedRunner(CompiledPlan.compile("WAIT 100"),0);
    }
}
