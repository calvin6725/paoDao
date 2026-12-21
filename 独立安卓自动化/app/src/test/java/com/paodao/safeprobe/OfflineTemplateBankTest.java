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
