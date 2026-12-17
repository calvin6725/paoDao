package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class TouchObservationTest {
    @Test public void pairRequiresDownAndUpWithNoOtherEvents() {
        TouchLedger l=new TouchLedger(); TouchObservation o=TouchObservation.capture(l);
        assertEquals(TouchObservation.Result.INCOMPLETE,o.compare(l));
        l.down(1); assertEquals(TouchObservation.Result.INCOMPLETE,o.compare(l));
        l.up(1); assertEquals(TouchObservation.Result.OBSERVED_PAIR,o.compare(l));
    }
    @Test public void cancellationAndUnmatchedUpAreAmbiguous() {
        TouchLedger a=new TouchLedger(); TouchObservation oa=TouchObservation.capture(a); a.down(1); a.cancel();
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,oa.compare(a));
        TouchLedger b=new TouchLedger(); TouchObservation ob=TouchObservation.capture(b); b.up(5);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,ob.compare(b));
    }
    @Test public void activeBaselineAndMultiplePairsAreAmbiguous() {
        TouchLedger a=new TouchLedger(); a.down(1); TouchObservation oa=TouchObservation.capture(a); a.up(1);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,oa.compare(a));
        TouchLedger b=new TouchLedger(); TouchObservation ob=TouchObservation.capture(b);
        b.down(1); b.up(1); b.down(2); b.up(2);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,ob.compare(b));
    }
}
