package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class ActionDiagramTest {
    @Test public void tapAndSwipeAreNormalizedWithoutChangingCoordinates() {
        CompiledPlan p=CompiledPlan.compile("TAP 0 100\nSWIPE 20 80 90 10 500\nWAIT 1000");
        ActionDiagram tap=ActionDiagram.from(p.action(0)); assertEquals(0,tap.x1); assertEquals(100,tap.y1); assertEquals(tap.x1,tap.x2);
        ActionDiagram swipe=ActionDiagram.from(p.action(1)); assertEquals(20,swipe.x1); assertEquals(80,swipe.y1); assertEquals(90,swipe.x2); assertEquals(10,swipe.y2); assertEquals(500,swipe.durationMs);
        ActionDiagram wait=ActionDiagram.from(p.action(2)); assertEquals(-1,wait.x1); assertEquals(1000,wait.durationMs);
    }
    @Test public void invalidInputRejected() {
        try { ActionDiagram.from(null); fail(); } catch (IllegalArgumentException expected) { }
    }
}
