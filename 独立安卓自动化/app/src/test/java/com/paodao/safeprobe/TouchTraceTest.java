package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class TouchTraceTest {
    @Test public void keepsOrderAndTimeAnomaliesVisible() {
        TouchTrace t=new TouchTrace(); t.add(TouchTrace.Kind.DOWN,3,1,100); t.add(TouchTrace.Kind.MOVE,-1,1,110);
        t.add(TouchTrace.Kind.UP,3,0,105); t.add(TouchTrace.Kind.CANCEL,-1,0,111);
        assertTrue(t.entries().get(0).timeValid); assertFalse(t.entries().get(2).timeValid); assertTrue(t.entries().get(3).timeValid);
        assertEquals(TouchTrace.Kind.CANCEL,t.entries().get(3).kind); assertEquals(0,t.entries().get(3).activeCount);
    }
    @Test public void boundedAndClearableWithoutExposingMutableQueue() {
        TouchTrace t=new TouchTrace(); for (int i=0;i<40;i++) t.add(TouchTrace.Kind.PAGE_PAUSE,-1,1,i);
        assertEquals(32,t.entries().size()); assertEquals(8,t.discarded()); assertEquals(8,t.entries().get(0).timeMs);
        t.entries().clear(); assertEquals(32,t.entries().size()); t.clear(); assertEquals(0,t.entries().size()); assertEquals(0,t.discarded());
    }
    @Test public void logsRequestsLocksAndDeliveredCallbacksWithoutPointerIds() {
        TouchTrace t=new TouchTrace(); t.add(TouchTrace.Kind.REQUEST_TAP,-1,0,10);
        t.add(TouchTrace.Kind.DISPATCH_ACCEPTED,-1,0,11); t.add(TouchTrace.Kind.LOCK_REQUESTED,-1,1,12);
        t.add(TouchTrace.Kind.CALLBACK_CANCELLED,-1,0,13);
        assertEquals(TouchTrace.Kind.LOCK_REQUESTED,t.entries().get(2).kind);
        try { t.add(TouchTrace.Kind.CALLBACK_COMPLETED,1,0,14); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void rejectsInvalidDataAndDoesNotPretendItIsAnUp() {
        TouchTrace t=new TouchTrace();
        try { t.add(TouchTrace.Kind.UP,-1,0,1); fail(); } catch (IllegalArgumentException expected) { }
        try { t.add(null,1,0,1); fail(); } catch (IllegalArgumentException expected) { }
        t.add(TouchTrace.Kind.CANCEL,-1,0,2); assertEquals(TouchTrace.Kind.CANCEL,t.entries().get(0).kind);
    }
    @Test public void consecutiveMovesCoalesceButKeepBoundariesAndTimeAnomalies() {
        TouchTrace t=new TouchTrace(); t.add(TouchTrace.Kind.DOWN,1,1,100);
        for(int i=0;i<100;i++) t.add(TouchTrace.Kind.MOVE,-1,1,101+i);
        t.add(TouchTrace.Kind.LOCK_REQUESTED,-1,1,201); t.add(TouchTrace.Kind.MOVE,-1,1,202);
        t.add(TouchTrace.Kind.MOVE,-1,1,199); t.add(TouchTrace.Kind.UP,1,0,203);
        assertEquals(6,t.entries().size()); assertEquals(TouchTrace.Kind.DOWN,t.entries().get(0).kind);
        assertEquals(100,t.entries().get(1).count); assertEquals(101,t.entries().get(1).firstTimeMs);
        assertEquals(200,t.entries().get(1).timeMs); assertFalse(t.entries().get(4).timeValid);
        assertEquals(TouchTrace.Kind.UP,t.entries().get(5).kind); assertEquals(0,t.discarded());
    }
    @Test public void discardedCountsOriginalEventsNotCoalescedEntries() {
        TouchTrace t=new TouchTrace(); for(int i=0;i<10;i++) t.add(TouchTrace.Kind.MOVE,-1,1,i);
        for(int i=10;i<42;i++) t.add(TouchTrace.Kind.PAGE_PAUSE,-1,0,i);
        assertEquals(32,t.entries().size()); assertEquals(10,t.discarded());
    }
}
