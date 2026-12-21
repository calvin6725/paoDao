package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteNotesDraftTest {
    @Test public void retainsProvidedInformationAndMarksEachUnknown() {
        RouteNotesDraft.Result r=RouteNotesDraft.prepare(" 北七 ","A点","箱子后撤离","","出口1");
        assertEquals(1,r.missing); assertTrue(r.steps.contains("地图：北七"));
        assertTrue(r.steps.contains("出生点：A点")); assertTrue(r.steps.contains("途经或搜索点：箱子后撤离"));
        assertTrue(r.steps.contains("重要岔路或注意事项：（待补充）")); assertTrue(r.steps.contains("撤离点：出口1"));
    }
    @Test public void allMissingStaysExplicitAndNeverCreatesActions() {
        RouteNotesDraft.Result r=RouteNotesDraft.prepare(""," ","","","");
        assertEquals(5,r.missing); assertEquals(5,r.steps.split("待补充",-1).length-1);
        assertFalse(r.steps.contains("TAP")); assertFalse(r.steps.contains("SWIPE"));
    }
    @Test public void rejectsBadInputsAndAcceptsUnicode() {
        assertTrue(RouteNotesDraft.prepare("地图😀","点","搜索","岔路","出口").steps.contains("😀"));
        String longText=new String(new char[161]).replace('\0','x');
        for (String bad:new String[]{null,longText,"x\ny","x\n","x\u2028y","\ud800"}) {
            try { RouteNotesDraft.prepare(bad,"","","",""); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
}
