package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class DiagnosticMatchConfigTest {
    @Test public void blankRoiMeansWholeImage() {
        DiagnosticMatchConfig c=DiagnosticMatchConfig.parse("","","","","100",200,100,10,10);
        assertEquals(0,c.left); assertEquals(0,c.top); assertEquals(200,c.right); assertEquals(100,c.bottom); assertEquals(10000,c.threshold);
    }
    @Test public void explicitRoiAndThresholdAreUsedInMatch() {
        DiagnosticMatchConfig c=DiagnosticMatchConfig.parse("2","0","3","1","99",3,1,1,1);
        TemplateMatcher.Result r=TemplateMatcher.find(new int[]{0xffffffff,0xff000000,0xffffffff},3,1,new int[]{0xffffffff},1,1,
                c.left,c.top,c.right,c.bottom,10,10,1000,c.threshold,DiagnosticMatchConfig.MARGIN);
        assertEquals(TemplateMatcher.Status.MATCH,r.status); assertEquals(2,r.x);
    }
    @Test public void invalidRoiAndThresholdAreRejected() {
        for (String[] v : new String[][] {{"","0","3","1","100"},{"-1","0","3","1","100"},
                {"0","0","4","1","100"},{"0","0","0","1","100"},{"0","0","3","1","89"},
                {"0","0","3","1","101"},{"0","0","3","1","99.5"}}) {
            try { DiagnosticMatchConfig.parse(v[0],v[1],v[2],v[3],v[4],3,1,1,1); fail(); } catch (IllegalArgumentException expected) { }
        }
        try { DiagnosticMatchConfig.parse("0","0","1","1","100",3,1,2,1); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void nearSecondMatchIsNotAccepted() {
        DiagnosticMatchConfig c=DiagnosticMatchConfig.parse("","","","","99",2,1,1,1);
        TemplateMatcher.Result r=TemplateMatcher.find(new int[]{0xffffffff,0xfffefefe},2,1,new int[]{0xffffffff},1,1,
                c.left,c.top,c.right,c.bottom,1,1,1000,c.threshold,DiagnosticMatchConfig.MARGIN);
        assertEquals(TemplateMatcher.Status.AMBIGUOUS,r.status); assertEquals(-1,r.x);
    }
}
