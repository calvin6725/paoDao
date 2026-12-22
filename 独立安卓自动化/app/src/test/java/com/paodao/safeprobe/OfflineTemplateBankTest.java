package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class OfflineTemplateBankTest {
    static final int B=0xff000000, W=0xffffffff, R=0xffff0000;
    @Test public void multipleTemplatesUseOneFrameAndDoNotAliasSource() {
        OfflineTemplateBank bank=new OfflineTemplateBank(); int[] template={W};
        bank.add("white",template,1,1); template[0]=R; bank.add("red",new int[]{R},1,1);
        OfflineSceneScanner.Result r=OfflineSceneScanner.scan(new int[]{B,W,B},3,1,100,100,
                bank.candidates("","","","","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("white",r.scene);
        r=OfflineSceneScanner.scan(new int[]{W,R,B},3,1,100,100,bank.candidates("","","","","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.CONFLICT,r.state); assertNull(r.scene);
    }
    @Test public void rejectsIdenticalSameSceneInvalidAndOversized() {
        OfflineTemplateBank bank=new OfflineTemplateBank(); bank.add("white",new int[]{W},1,1);
        try { bank.add("white",new int[]{W},1,1); fail(); } catch (IllegalArgumentException expected) { }
        try { bank.add("x",new int[]{0},1,1); fail(); } catch (IllegalArgumentException expected) { }
        try { bank.add(" x",new int[]{W},1,1); fail(); } catch (IllegalArgumentException expected) { }
        try { bank.add("x",new int[200001],200001,1); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(1,bank.size()); bank.clear(); assertEquals(0,bank.size());
    }
    @Test public void sameSceneMayHaveDistinctTemplatesAndOneLabel() {
        OfflineTemplateBank bank=new OfflineTemplateBank(); bank.add("出生点",new int[]{W},1,1); bank.add("出生点",new int[]{R},1,1);
        assertEquals(2,bank.size()); assertEquals(1,bank.names().size()); assertEquals("出生点（2张）",bank.descriptions().get(0));
        OfflineSceneScanner.Result r=OfflineSceneScanner.scan(new int[]{W,R,B},3,1,100,100,bank.candidates("","","","","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("出生点",r.scene);
        bank.add("其他出生点",new int[]{W},1,1);
        r=OfflineSceneScanner.scan(new int[]{W,R,B},3,1,100,100,bank.candidates("","","","","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.CONFLICT,r.state);
    }
    @Test public void sourceFingerprintsAreOptionalAndClearedWithTemplates() {
        OfflineTemplateBank bank=new OfflineTemplateBank();
        OfflineAuditSession.SampleKey first=OfflineAuditSession.fingerprint(new int[]{B,W},2,1);
        OfflineAuditSession.SampleKey same=OfflineAuditSession.fingerprint(new int[]{B,W},2,1);
        OfflineAuditSession.SampleKey other=OfflineAuditSession.fingerprint(new int[]{W,B},2,1);
        bank.add("出生点",new int[]{W},1,1,first);
        assertTrue(bank.usesSource(same)); assertFalse(bank.usesSource(other)); assertFalse(bank.usesSource(null));
        bank.clear(); assertFalse(bank.usesSource(first));
        bank.add("导入的模板",new int[]{W},1,1); assertFalse(bank.usesSource(first));
    }
    @Test public void removeOneTemplateRetainsOthersAndFreesCapacity() {
        OfflineTemplateBank bank=new OfflineTemplateBank();
        OfflineAuditSession.SampleKey source=OfflineAuditSession.fingerprint(new int[]{W,R},2,1);
        bank.add("A",new int[]{W},1,1,source); bank.add("A",new int[]{R},1,1); bank.add("B",new int[]{B},1,1);
        long revision=bank.revision(); assertEquals(3,bank.templateDescriptions().size());
        bank.remove(1,revision); assertEquals(2,bank.size()); assertFalse(bank.usesSource(source));
        assertEquals("A（1张）",bank.descriptions().get(0)); assertEquals("B（1张）",bank.descriptions().get(1));
        try { bank.remove(1,revision); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(2,bank.size()); bank.add("A",new int[]{W},1,1); assertEquals(3,bank.size());
    }
    @Test public void invalidDeletionPreservesCandidates() {
        OfflineTemplateBank bank=new OfflineTemplateBank(); bank.add("A",new int[]{W},1,1);
        for (int position:new int[]{-1,0,2}) {
            try { bank.remove(position,bank.revision()); fail(); } catch (IllegalArgumentException expected) { }
            assertEquals(1,bank.size());
        }
        long revision=bank.revision(); bank.clear(); bank.add("B",new int[]{B},1,1);
        try { bank.remove(1,revision); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals("B",bank.names().get(0));
    }
    @Test public void eachCandidateCanUseItsOwnFixedSearchRegion() {
        OfflineTemplateBank bank=new OfflineTemplateBank();
        OfflineTemplateBank.Window left=OfflineTemplateBank.Window.create("0","0","1","1",3,1,1,1);
        OfflineTemplateBank.Window right=OfflineTemplateBank.Window.create("2","0","3","1",3,1,1,1);
        bank.add("left",new int[]{W},1,1,null,left); bank.add("right",new int[]{R},1,1,null,right);
        OfflineSceneScanner.Result r=OfflineSceneScanner.scan(new int[]{W,B,B},3,1,100,100,
                bank.candidates("","","","","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("left",r.scene);
        r=OfflineSceneScanner.scan(new int[]{B,B,R},3,1,100,100,bank.candidates("","","","","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("right",r.scene);
        r=OfflineSceneScanner.scan(new int[]{W,B,R},3,1,100,100,bank.candidates("","","","","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.CONFLICT,r.state);
        assertTrue(bank.templateDescriptions().get(0).contains("独立区域"));
        try { bank.candidates("","","","","100",4,1); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void mixedWindowsAndCommonAreaDoNotAliasAndInvalidWindowsFail() {
        OfflineTemplateBank bank=new OfflineTemplateBank();
        OfflineTemplateBank.Window fixed=OfflineTemplateBank.Window.create("0","0","1","1",3,1,1,1);
        bank.add("fixed",new int[]{W},1,1,null,fixed); bank.add("common",new int[]{R},1,1);
        OfflineSceneScanner.Result r=OfflineSceneScanner.scan(new int[]{W,B,R},3,1,100,100,
                bank.candidates("0","0","1","1","100",3,1),()->101);
        assertEquals(OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("fixed",r.scene);
        assertTrue(bank.templateDescriptions().get(1).contains("共用区域"));
        try { OfflineTemplateBank.Window.create("","","","",3,1,1,1); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineTemplateBank.Window.create("1","0","1","1",3,1,1,1); fail(); } catch (IllegalArgumentException expected) { }
        try { bank.add("large",new int[]{W,W},2,1,null,fixed); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(2,bank.size());
    }
    @Test public void everyTemplateMustFitTheRegion() {
        OfflineTemplateBank bank=new OfflineTemplateBank(); bank.add("wide",new int[]{W,W},2,1);
        try { bank.candidates("0","0","1","1","100",3,1); fail(); } catch (IllegalArgumentException expected) { }
        bank.clear(); try { bank.candidates("","","","","100",3,1); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void namesAndCountAreBounded() {
        OfflineTemplateBank bank=new OfflineTemplateBank(); for(int i=0;i<8;i++) bank.add("s"+i,new int[]{W},1,1);
        assertEquals(8,bank.names().size()); bank.names().clear(); assertEquals(8,bank.size());
        try { bank.add("s8",new int[]{W},1,1); fail(); } catch (IllegalArgumentException expected) { }
    }
}
