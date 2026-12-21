package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class GestureRecorderTest {
    @Test public void recordsTapAndSwipeInOrder() {
        GestureRecorder r=new GestureRecorder(); assertTrue(r.start(50,50,101,101,0));
        assertEquals("TAP 50 50",r.end(50,50,101,101,200));
        assertTrue(r.start(10,20,101,101,300));
        assertEquals("SWIPE 10 20 80 90 500",r.end(80,90,101,101,800));
        assertEquals(2,r.size()); assertNull(ActionPlan.validate(r.draft()));
    }
    @Test public void rejectMultiTouchCancellationAndLayoutChange() {
        GestureRecorder r=new GestureRecorder(); r.start(1,1,100,100,0); r.invalidate(); assertNull(r.end(10,10,100,100,200));
        r.start(1,1,100,100,0); r.cancel(); assertNull(r.end(10,10,100,100,200));
        r.start(1,1,100,100,0); assertNull(r.end(10,10,200,100,200)); assertEquals(0,r.size());
    }
    @Test public void rejectsLongPressFastSwipeAndInvalidPosition() {
        GestureRecorder r=new GestureRecorder(); assertFalse(r.start(-1,0,100,100,0));
        r.start(1,1,100,100,0); assertNull(r.end(1,1,100,100,1001));
        r.start(1,1,100,100,0); assertNull(r.end(50,50,100,100,99));
        r.start(1,1,100,100,0); assertNull(r.end(100,50,100,100,500));
        r.start(1,1,100,100,20); assertNull(r.end(50,50,100,100,10));
    }
    @Test public void maxOneHundredSteps() {
        GestureRecorder r=new GestureRecorder();
        for(int i=0;i<100;i++){assertTrue(r.start(1,1,10,10,i*200)); assertNotNull(r.end(1,1,10,10,i*200+100));}
        assertFalse(r.start(1,1,10,10,30000)); assertEquals(100,r.size()); assertNull(ActionPlan.validate(r.draft()));
    }
    @Test public void returningToStartAfterMovementIsNotATap() {
        GestureRecorder r=new GestureRecorder(); r.start(10,10,101,101,0);
        r.move(80,80,101,101,200); assertNull(r.end(10,10,101,101,500)); assertEquals(0,r.size());
    }
    @Test public void anomalousIntermediateAndFinalEventsCannotBecomeActions() {
        GestureRecorder r=new GestureRecorder(); assertTrue(r.start(1,1,101,101,0));
        r.rejectEvent(false); assertNull(r.end(90,90,101,101,500)); assertEquals(0,r.size());
        assertTrue(r.start(1,1,101,101,1000)); r.rejectEvent(true);
        assertNull(r.end(1,1,101,101,1100)); assertEquals(0,r.size());
        assertTrue(r.start(1,1,101,101,1200)); assertEquals("TAP 1 1",r.end(1,1,101,101,1300));
    }
    @Test public void acceptsStraightSamplesButRejectsCurvesAndBacktracking() {
        GestureRecorder r=new GestureRecorder(); r.start(0,0,101,101,0);
        r.move(20,20,101,101,100); r.move(50,50,101,101,200);
        assertEquals("SWIPE 0 0 100 100 500",r.end(100,100,101,101,500));
        r.start(0,0,101,101,1000); r.move(50,80,101,101,1100); assertNull(r.end(100,100,101,101,1500));
        r.start(0,0,101,101,2000); r.move(70,70,101,101,2100); r.move(30,30,101,101,2200); assertNull(r.end(100,100,101,101,2500));
        assertEquals(1,r.size());
    }
    @Test public void rejectsOutOfOrderHistoricalAndFinalTimes() {
        GestureRecorder r=new GestureRecorder(); r.start(0,0,101,101,100);
        r.move(20,20,101,101,200); r.move(30,30,101,101,199); assertNull(r.end(100,100,101,101,500));
        r.start(0,0,101,101,600); r.move(30,30,101,101,800); assertNull(r.end(100,100,101,101,799));
    }
    @Test public void excessDistinctSamplesFailClosed() {
        GestureRecorder r=new GestureRecorder(); r.start(0,0,101,101,0);
        for (int i=0;i<257;i++) r.move(i%101,i/101,101,101,i+1);
        assertNull(r.end(100,2,101,101,500)); assertEquals(0,r.size());
    }
}
