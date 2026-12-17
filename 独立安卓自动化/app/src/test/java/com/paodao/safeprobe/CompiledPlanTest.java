package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class CompiledPlanTest {
    @Test public void compilesTypedStepsWithSourceLines() {
        CompiledPlan p = CompiledPlan.compile("\n tap 50 100\nWAIT 100\nSWIPE 0 1 99 100 3000");
        assertEquals(3, p.size()); assertEquals(CompiledPlan.Kind.TAP, p.action(0).kind);
        assertEquals(2, p.action(0).sourceLine); assertEquals(50, p.action(0).argument(0));
        assertEquals(CompiledPlan.Kind.WAIT, p.action(1).kind); assertEquals(100, p.action(1).argument(0));
        assertEquals(5, p.action(2).argumentCount()); assertEquals(3000, p.action(2).argument(4));
    }
    @Test(expected = IllegalArgumentException.class) public void badPlanRejected() { CompiledPlan.compile("TAP 101 0"); }
    @Test public void percentageUsesInclusivePixelBounds() {
        assertEquals(10, CompiledPlan.coordinate(0, 10, 101));
        assertEquals(60, CompiledPlan.coordinate(50, 10, 101));
        assertEquals(110, CompiledPlan.coordinate(100, 10, 101));
        assertEquals(20, CompiledPlan.coordinate(100, 20, 1));
    }
    @Test public void invalidGeometryRejected() {
        for (int[] c : new int[][]{{-1,0,5},{101,0,5},{0,-1,5},{0,0,0},{0,Integer.MAX_VALUE,2}}) {
            try { CompiledPlan.coordinate(c[0],c[1],c[2]); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
}
