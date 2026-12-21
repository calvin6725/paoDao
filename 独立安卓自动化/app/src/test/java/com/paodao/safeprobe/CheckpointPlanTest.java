package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class CheckpointPlanTest {
    @Test public void pairsCorrespondToCompiledActions() {
        CheckpointPlan p=CheckpointPlan.parse("出生点 -> 路口\n路口 -> 门口","TAP 50 50\n\nWAIT 100");
        assertEquals(2,p.size()); assertEquals("出生点",p.before(0)); assertEquals("门口",p.after(1));
    }
    @Test public void mismatchedCountAndBadLinesFail() {
        for (String s:new String[]{"A -> B","A -> B\n", "A -> B\nC ->", "A -> B\nC -> D -> E","A -> B\nC\tX -> D"}) {
            try { CheckpointPlan.parse(s,"WAIT 100\nWAIT 200"); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void rejectChangedRouteAndInvalidActions() {
        try { CheckpointPlan.load("original","changed","A -> B","WAIT 100"); fail(); } catch (IllegalArgumentException expected) { }
        try { CheckpointPlan.load("same","same","A -> B","WAIT -1"); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals("A",CheckpointPlan.load("same","same","A -> B","WAIT 100").before(0));
    }
}
