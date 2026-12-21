package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineFaultSuiteTest {
    @Test public void threeTargetsAndNormalAreBounded() {
        OfflineFaultSuite.Report r=OfflineFaultSuite.run("TAP 50 50\nWAIT 100\nSWIPE 10 10 90 90 500", "spawn -> road\nroad -> loot\nloot -> exit");
        assertEquals(13,r.checks); assertEquals(r.checks,r.passed); assertEquals(0,r.discontinuities);
    }
    @Test public void oneAndTwoStepRoutesDeduplicateTargets() {
        OfflineFaultSuite.Report r=OfflineFaultSuite.run("WAIT 100","start -> end");
        assertEquals(5,r.checks); assertEquals(r.checks,r.passed);
        r=OfflineFaultSuite.run("WAIT 100\nWAIT 200","start -> middle\nother -> end");
        assertEquals(9,r.checks); assertEquals(r.checks,r.passed); assertEquals(1,r.discontinuities);
    }
    @Test public void mismatchAndInvalidPlanAreNotTreatedAsSuccess() {
        try { OfflineFaultSuite.run("WAIT 100\nWAIT 200","start -> end"); fail(); }
        catch (IllegalArgumentException expected) { }
        try { OfflineFaultSuite.run("WAIT 1","a -> b"); fail(); }
        catch (IllegalArgumentException expected) { }
    }
    @Test public void maximumLengthRemainsBounded() {
        StringBuilder actions=new StringBuilder(),points=new StringBuilder();
        for (int i=0;i<100;i++) {
            if (i>0) { actions.append('\n'); points.append('\n'); }
            actions.append("WAIT 100"); points.append("same -> same");
        }
        OfflineFaultSuite.Report r=OfflineFaultSuite.run(actions.toString(),points.toString());
        assertEquals(13,r.checks); assertEquals(r.checks,r.passed); assertEquals(0,r.discontinuities);
    }
}
