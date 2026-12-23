package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteVideoNotesTest {
    @Test public void keepsTimeAndManualNotesWithoutGeneratingCoordinatesOrActions() {
        RouteVideoNotes.Result r=RouteVideoNotes.prepare("00:00 出生后画面\r\n\r\n00:14 转角待确认😀\n01:02 观察到出口");
        assertEquals(3,r.events); assertTrue(r.steps.contains("00:00 — 出生后画面"));
        assertTrue(r.steps.contains("00:14 — 转角待确认😀")); assertTrue(r.steps.contains("01:02 — 观察到出口"));
        assertTrue(r.steps.contains("不是动作或已验证路线")); assertFalse(r.steps.contains("SWIPE"));
    }
    @Test public void rejectsMissingBadFormatReorderedAndDuplicateTimes() {
        for (String s:new String[]{null,"", "00:00 单条", "0:00 错格式\n00:01 下一条", "00:60 无效\n01:01 下一条",
                "60:00 无效\n00:01 下一条", "00:01 一\n00:01 二", "00:02 一\n00:01 二", "00:00\t缺空格\n00:01 二", "00:00  \n00:01 二"}) {
            try { RouteVideoNotes.prepare(s); fail("accepted "+s); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void rejectsControlsInvalidUnicodeAndOversizedInput() {
        for (String s:new String[]{"00:00 有\t控制\n00:01 二", "00:00 x\u2028y\n00:01 二", "00:00 \ud800\n00:01 二",
                "00:00 "+new String(new char[161]).replace('\0','x')+"\n00:01 二", new String(new char[3001]).replace('\0','x')}) {
            try { RouteVideoNotes.prepare(s); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void capsEventsAndAcceptsLastTimestamp() {
        StringBuilder input=new StringBuilder();
        for (int i=0;i<12;i++) input.append(String.format(java.util.Locale.ROOT,"00:%02d 标注%d\n",i,i));
        assertEquals(12,RouteVideoNotes.prepare(input.toString()).events);
        try { RouteVideoNotes.prepare(input+"00:12 超量"); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(2,RouteVideoNotes.prepare("59:58 一\n59:59 二").events);
    }
}
