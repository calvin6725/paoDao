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
        r.move(80,80,101,101); assertNull(r.end(10,10,101,101,500)); assertEquals(0,r.size());
    }
}
