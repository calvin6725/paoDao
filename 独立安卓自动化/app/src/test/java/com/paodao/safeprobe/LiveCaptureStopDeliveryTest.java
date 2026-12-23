package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveCaptureStopDeliveryTest {
    @Test public void failureCanBeRetriedAndSuccessOnlyMeansDispatchReturned() {
        int[] attempts={0};
        Runnable dispatch=() -> { if (++attempts[0]==1) throw new IllegalStateException("blocked"); };
        assertFalse(LiveCaptureStopDelivery.attempt(dispatch)); assertEquals(1,attempts[0]);
        assertTrue(LiveCaptureStopDelivery.attempt(dispatch)); assertEquals(2,attempts[0]);
    }
    @Test public void nullOrSystemFailureDoesNotClaimSuccess() {
        assertFalse(LiveCaptureStopDelivery.attempt(null));
        assertFalse(LiveCaptureStopDelivery.attempt(() -> { throw new SecurityException("denied"); }));
    }
}
