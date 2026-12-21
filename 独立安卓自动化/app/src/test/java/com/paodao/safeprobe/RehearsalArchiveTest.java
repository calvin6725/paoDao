package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;

public class RehearsalArchiveTest {
    private String route() { return new RouteArchive(new String[]{"东线","出生","路线","方案","WAIT 100\nWAIT 200",""}).encode(); }
    @Test public void roundTripPreservesSnapshotAndAnnotations() {
        RehearsalArchive a=new RehearsalArchive(route(),"出生 -> 路口\n路口 -> 出口","移动\n撤离");
        RehearsalArchive b=RehearsalArchive.decode(a.encode()); assertEquals(a.route,b.route); assertEquals(a.checkpoints,b.checkpoints); assertEquals(a.stages,b.stages);
    }
    @Test public void eitherAnnotationCanBeAbsent() {
        assertEquals("",RehearsalArchive.decode(new RehearsalArchive(route(),"出生 -> 路口\n路口 -> 出口","").encode()).stages);
        assertEquals("",RehearsalArchive.decode(new RehearsalArchive(route(),"","移动\n撤离").encode()).checkpoints);
        try { new RehearsalArchive(route(),"",""); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void semanticWarningsArePreservedButInvalidDataIsRejected() {
        assertEquals("搜索\n移动",RehearsalArchive.decode(new RehearsalArchive(route(),"","搜索\n移动").encode()).stages);
        for (String data:new String[]{"撤离", "撤离\n未知"}) try { new RehearsalArchive(route(),"",data); fail(); } catch (IllegalArgumentException expected) { }
        try { new RehearsalArchive(route(),"\ud800 -> a\nb -> c",""); fail(); } catch (IllegalArgumentException expected) { }
        try { new RehearsalArchive("broken","a -> b",""); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void brokenNoncanonicalOrOversizedDataIsRejected() {
        RehearsalArchive a=new RehearsalArchive(route(),"出生 -> 路口\n路口 -> 出口","");
        for (String text:new String[]{a.encode()+"\n", "REHEARSAL1\n/4==\n\n", a.encode()+"=", "OTHER"}) {
            try { RehearsalArchive.decode(text); fail(); } catch (IllegalArgumentException expected) { }
        }
        StringBuilder huge=new StringBuilder(); for (int i=0;i<=RehearsalArchive.MAX_BYTES;i++) huge.append('x');
        try { RehearsalArchive.decode(huge.toString()); fail(); } catch (IllegalArgumentException expected) { }
    }
}
