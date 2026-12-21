package com.paodao.safeprobe;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class RouteStepTableTest {
    @Test public void joinsEachCompiledActionToItsOwnLabelsNotSourceLine() {
        List<RouteStepTable.Row> rows=RouteStepTable.build("WAIT 100\n\nTAP 50 60\nWAIT 200", "起点 -> 门口\n门口 -> 箱子\n箱子 -> 出口");
        assertEquals(3,rows.size());
        RouteStepTable.Row row=rows.get(1);
        assertEquals(2,row.step); assertEquals(3,row.sourceLine); assertEquals("TAP 50 60",row.action);
        assertEquals("门口",row.before); assertEquals("箱子",row.after);
        assertEquals("出口",rows.get(2).after);
        try { rows.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void invalidDataProducesNoPartialTable() {
        try { RouteStepTable.build("WAIT 100\nWAIT 200","A -> B"); fail(); } catch (IllegalArgumentException expected) { }
        try { RouteStepTable.build("WAIT 1","A -> B"); fail(); } catch (IllegalArgumentException expected) { }
        try { RouteStepTable.build(null,null); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void maximumPlanRetainsAllRows() {
        StringBuilder actions=new StringBuilder(), checks=new StringBuilder();
        for (int i=0;i<100;i++) { if (i>0) { actions.append('\n'); checks.append('\n'); } actions.append("WAIT 100"); checks.append("A -> B"); }
        List<RouteStepTable.Row> rows=RouteStepTable.build(actions.toString(),checks.toString());
        assertEquals(100,rows.size()); assertEquals(100,rows.get(99).sourceLine); assertEquals(100,rows.get(99).step);
    }
}
