package com.paodao.safeprobe;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneCandidatePreviewTest {
    private static final int W=0xffffffff,B=0xff000000,R=0xffff0000;
    private OfflineSceneScanner.Candidate candidate(String name,int pixel) {
        return new OfflineSceneScanner.Candidate(name,new int[]{pixel},1,1,0,0,3,1,10000,0);
    }
    @Test public void showsOnlyUniqueCandidateWithoutManualLabel() {
        SceneCandidatePreview.Result result=SceneCandidatePreview.compare(new int[]{B,W,B},3,1,false,
                Arrays.asList(candidate("A",W),candidate("B",R)),100,()->101);
        assertEquals(SceneCandidatePreview.State.CANDIDATE,result.state); assertEquals("A",result.scene);
        result=SceneCandidatePreview.compare(new int[]{B,B,B},3,1,false,Collections.singletonList(candidate("A",W)),100,()->101);
        assertEquals(SceneCandidatePreview.State.UNKNOWN,result.state); assertNull(result.scene);
    }
    @Test public void conflictsAndInvalidInputsNeverProduceCandidate() {
        SceneCandidatePreview.Result r=SceneCandidatePreview.compare(new int[]{W,B,W},3,1,false,Collections.singletonList(candidate("A",W)),100,()->101);
        assertEquals(SceneCandidatePreview.State.CONFLICT,r.state); assertNull(r.scene);
        r=SceneCandidatePreview.compare(new int[]{W},3,1,false,Collections.singletonList(candidate("A",W)),100,()->101);
        assertEquals(SceneCandidatePreview.State.INVALID,r.state); assertNull(r.scene);
        r=SceneCandidatePreview.compare(new int[]{B,W,B},3,1,false,Collections.singletonList(candidate("A",W)),100,()->6000);
        assertEquals(SceneCandidatePreview.State.INVALID,r.state); assertNull(r.scene);
    }
    @Test public void sourceOverlapProducesNoCandidateEvenWhenItMatches() {
        SceneCandidatePreview.Result r=SceneCandidatePreview.compare(new int[]{B,W,B},3,1,true,Collections.singletonList(candidate("A",W)),100,()->101);
        assertEquals(SceneCandidatePreview.State.SOURCE_OVERLAP,r.state); assertNull(r.scene);
    }
}
