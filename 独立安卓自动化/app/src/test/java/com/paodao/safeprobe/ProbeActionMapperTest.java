package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProbeActionMapperTest {
    @Test public void mapsTapAndSwipeOnlyToSpecifiedBounds() {
        CompiledPlan p=CompiledPlan.compile("TAP 50 50\nSWIPE 20 50 80 50 500");
        ProbeActionMapper.Gesture tap=ProbeActionMapper.map(p.action(0),10,20,101,101);
        assertFalse(tap.swipe); assertEquals(60,tap.x1); assertEquals(70,tap.y1);
        ProbeActionMapper.Gesture swipe=ProbeActionMapper.map(p.action(1),10,20,101,101);
        assertTrue(swipe.swipe); assertEquals(30,swipe.x1); assertEquals(90,swipe.x2);
    }
    @Test public void boundaryCoordinatesStayWithinInsets() {
        CompiledPlan p=CompiledPlan.compile("SWIPE 10 10 90 90 500");
        ProbeActionMapper.Gesture g=ProbeActionMapper.map(p.action(0),0,0,40,40);
        assertEquals(4,g.x1); assertEquals(4,g.y1); assertEquals(35,g.x2); assertEquals(35,g.y2);
    }
    @Test public void refusesUnsupportedStepAndUnsafeBounds() {
        String[] drafts={"TAP 0 50", "SWIPE 20 50 95 50 500", "SWIPE 20 50 80 50 1000", "WAIT 100"};
        for (String draft : drafts) {
            try { ProbeActionMapper.map(CompiledPlan.compile(draft).action(0),0,0,100,100); fail(draft); }
            catch (IllegalArgumentException expected) { }
        }
        try { ProbeActionMapper.map(CompiledPlan.compile("TAP 50 50").action(0),0,0,39,100); fail(); }
        catch (IllegalArgumentException expected) { }
    }
}
