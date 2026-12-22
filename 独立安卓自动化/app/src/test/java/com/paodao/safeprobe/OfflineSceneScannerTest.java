package com.paodao.safeprobe;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class OfflineSceneScannerTest {
    private static final int B=0xff000000, W=0xffffffff, R=0xffff0000;
    private OfflineSceneScanner.Candidate candidate(String n,int p) {
        return new OfflineSceneScanner.Candidate(n,new int[]{p},1,1,0,0,3,1,10000,0);
    }
    private OfflineSceneScanner.Result scan(int[] frame, OfflineSceneScanner.Clock clock, OfflineSceneScanner.Candidate... candidates) {
        return OfflineSceneScanner.scan(frame,3,1,100,100,Arrays.asList(candidates),clock);
    }
    @Test public void detectsSingleCandidateAndUnknown() {
        OfflineSceneScanner.Result r=scan(new int[]{B,W,B},()->110,candidate("white",W),candidate("red",R));
        assertEquals(OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("white",r.scene);
        r=scan(new int[]{B,B,B},()->110,candidate("white",W),candidate("red",R));
        assertEquals(OfflineSceneScanner.State.UNKNOWN,r.state); assertNull(r.scene);
    }
    @Test public void ambiguousOrMultipleMatchesHaveNoScene() {
        OfflineSceneScanner.Result r=scan(new int[]{W,W,B},()->110,candidate("white",W));
        assertEquals(OfflineSceneScanner.State.CONFLICT,r.state); assertNull(r.scene);
        r=scan(new int[]{W,R,B},()->110,candidate("white",W),candidate("red",R));
        assertEquals(OfflineSceneScanner.State.CONFLICT,r.state); assertNull(r.scene);
    }
    @Test public void variantsCombineOnlyWithinTheSameScene() {
        OfflineSceneScanner.Candidate a=new OfflineSceneScanner.Candidate("variant-a","east",new int[]{W},1,1,0,0,3,1,10000,0);
        OfflineSceneScanner.Candidate b=new OfflineSceneScanner.Candidate("variant-b","east",new int[]{R},1,1,0,0,3,1,10000,0);
        OfflineSceneScanner.Candidate c=new OfflineSceneScanner.Candidate("variant-c","west",new int[]{R},1,1,0,0,3,1,10000,0);
        OfflineSceneScanner.Result r=scan(new int[]{W,R,B},()->110,a,b);
        assertEquals(OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("east",r.scene);
        r=scan(new int[]{W,R,B},()->110,a,b,c); assertEquals(OfflineSceneScanner.State.CONFLICT,r.state);
        r=scan(new int[]{W,W,R},()->110,a,b); assertEquals(OfflineSceneScanner.State.CONFLICT,r.state);
        r=scan(new int[]{B,B,B},()->110,a,b); assertEquals(OfflineSceneScanner.State.UNKNOWN,r.state);
    }
    @Test public void variantIdsAndSceneNamesAreValidated() {
        OfflineSceneScanner.Candidate a=new OfflineSceneScanner.Candidate("same","east",new int[]{W},1,1,0,0,3,1,10000,0);
        OfflineSceneScanner.Candidate b=new OfflineSceneScanner.Candidate("same","west",new int[]{R},1,1,0,0,3,1,10000,0);
        assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,scan(new int[]{W,R,B},()->110,a,b).state);
        OfflineSceneScanner.Candidate bad=new OfflineSceneScanner.Candidate("valid"," bad",new int[]{W},1,1,0,0,3,1,10000,0);
        assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,scan(new int[]{W,R,B},()->110,bad).state);
    }
    @Test public void expiryAndClockRegressionDuringScanFailClosed() {
        final long[] ticks={110,111,201}; final int[] i={0};
        OfflineSceneScanner.Result r=scan(new int[]{B,W,B},()->ticks[i[0]++],candidate("white",W));
        assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,r.state); assertNull(r.scene);
        final long[] backwards={110,109}; i[0]=0;
        r=scan(new int[]{B,W,B},()->backwards[i[0]++],candidate("white",W));
        assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,r.state);
    }
    @Test public void rejectsInvalidInputsAndDuplicateNames() {
        OfflineSceneScanner.Result r=scan(new int[]{B,W,B},()->110,candidate("a",W),candidate("a",R));
        assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,r.state);
        r=scan(new int[]{B,0,B},()->110,candidate("a",W)); assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,r.state);
        r=OfflineSceneScanner.scan(new int[]{B},1,1,100,100,Collections.emptyList(),()->110);
        assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,r.state);
    }
    @Test public void templatesAreCopiedAndWorkIsBounded() {
        int[] pixels={W}; OfflineSceneScanner.Candidate c=new OfflineSceneScanner.Candidate("white",pixels,1,1,0,0,3,1,10000,0);
        pixels[0]=R; assertEquals("white",scan(new int[]{B,W,B},()->110,c).scene);
        int[] large=new int[1000*1000], template=new int[10*10];
        OfflineSceneScanner.Candidate expensive=new OfflineSceneScanner.Candidate("large",template,10,10,0,0,1000,1000,10000,0);
        assertEquals(OfflineSceneScanner.State.INVALID_OR_EXPIRED,OfflineSceneScanner.scan(large,1000,1000,100,100,Collections.singletonList(expensive),()->110).state);
    }
    @Test public void preflightCountsSameBudgetAsActualScannerAcrossAllTemplates() {
        OfflineSceneScanner.Candidate one=new OfflineSceneScanner.Candidate("one",new int[100],10,10,0,0,20,20,9000,100);
        assertEquals(12100,OfflineSceneScanner.checkedWork(20,20,Collections.singletonList(one)));
        OfflineSceneScanner.Candidate other=new OfflineSceneScanner.Candidate("other",new int[100],10,10,0,0,20,20,9000,100);
        assertEquals(24200,OfflineSceneScanner.checkedWork(20,20,Arrays.asList(one,other)));
        OfflineSceneScanner.Candidate huge=new OfflineSceneScanner.Candidate("large",new int[100],10,10,0,0,1000,1000,9000,100);
        try { OfflineSceneScanner.checkedWork(1000,1000,Collections.singletonList(huge)); fail(); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("计算量超限")); }
        try { OfflineSceneScanner.checkedWork(20,20,Arrays.asList(one,one)); fail(); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("无效")); }
    }
}
