package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class TouchObservationTest {
    @Test public void pairRequiresDownAndUpWithNoOtherEvents() {
        TouchLedger l=new TouchLedger(); TouchObservation o=TouchObservation.capture(l);
        assertEquals(TouchObservation.Result.INCOMPLETE,o.compare(l));
        l.down(1,new int[]{1},true); assertEquals(TouchObservation.Result.INCOMPLETE,o.compare(l));
        l.up(1,new int[]{1},true); assertEquals(TouchObservation.Result.OBSERVED_PAIR,o.compare(l));
    }
    @Test public void cancellationAndUnmatchedUpAreAmbiguous() {
        TouchLedger a=new TouchLedger(); TouchObservation oa=TouchObservation.capture(a); a.down(1,new int[]{1},true); a.cancel();
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,oa.compare(a));
        TouchLedger b=new TouchLedger(); TouchObservation ob=TouchObservation.capture(b); b.up(5,new int[]{5},true);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,ob.compare(b));
    }
    @Test public void activeBaselineAndMultiplePairsAreAmbiguous() {
        TouchLedger a=new TouchLedger(); a.down(1,new int[]{1},true); TouchObservation oa=TouchObservation.capture(a); a.up(1,new int[]{1},true);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,oa.compare(a));
        TouchLedger b=new TouchLedger(); TouchObservation ob=TouchObservation.capture(b);
        b.down(1,new int[]{1},true); b.up(1,new int[]{1},true); b.down(2,new int[]{2},true); b.up(2,new int[]{2},true);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,ob.compare(b));
    }
    @Test public void strayMoveOrMismatchedPointerSetMakesPairAmbiguous() {
        TouchLedger l=new TouchLedger(); TouchObservation before=TouchObservation.capture(l);
        l.move(new int[]{7}); l.down(1,new int[]{1},true); l.up(1,new int[]{1},true);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,before.compare(l));
        TouchLedger m=new TouchLedger(); TouchObservation bm=TouchObservation.capture(m);
        m.down(1,new int[]{1},true); m.move(new int[]{2}); m.up(1,new int[]{1},true);
        assertEquals(TouchObservation.Result.CANCELLED_OR_AMBIGUOUS,bm.compare(m));
    }
}
