package com.paodao.safeprobe;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import static org.junit.Assert.*;

public class OfflineSceneRouteDiagnosticTest {
    private static final int B=0xff000000,W=0xffffffff,R=0xffff0000;
    private OfflineSceneScanner.Candidate c(String name,int color) {
        return new OfflineSceneScanner.Candidate(name,new int[]{color},1,1,0,0,3,1,10000,0);
    }
    private OfflineSceneScanner.Result scan(int[] image) {
        return OfflineSceneScanner.scan(image,3,1,100,100,Arrays.asList(c("东",W),c("西",R)),()->110);
    }
    private List<OfflineSpawnSelection.Entry> routes() {
        return Arrays.asList(new OfflineSpawnSelection.Entry("东","东线"),new OfflineSpawnSelection.Entry("西","西线"));
    }
    @Test public void uniqueStaticMatchSuggestsOnlyManualCandidate() {
        OfflineSceneRouteDiagnostic.Result r=OfflineSceneRouteDiagnostic.compare(scan(new int[]{B,W,B}),new HashSet<>(Arrays.asList("东","西")),routes());
        assertEquals(OfflineSceneRouteDiagnostic.State.MANUAL_CANDIDATE,r.state); assertEquals("东线",r.route);
    }
    @Test public void incompleteOrExtraTemplateLabelsDoNotSuggestRoute() {
        OfflineSceneRouteDiagnostic.Result r=OfflineSceneRouteDiagnostic.compare(scan(new int[]{B,W,B}),Collections.singleton("东"),routes());
        assertEquals(OfflineSceneRouteDiagnostic.State.INCOMPLETE_LABEL_SET,r.state); assertNull(r.route);
        r=OfflineSceneRouteDiagnostic.compare(scan(new int[]{B,W,B}),new HashSet<>(Arrays.asList("东","西","其他")),routes());
        assertEquals(OfflineSceneRouteDiagnostic.State.INCOMPLETE_LABEL_SET,r.state); assertNull(r.route);
    }
    @Test public void unknownAndConflictingImageProduceNoRoute() {
        for (int[] image:new int[][]{{B,B,B},{W,R,B}}) {
            OfflineSceneRouteDiagnostic.Result r=OfflineSceneRouteDiagnostic.compare(scan(image),new HashSet<>(Arrays.asList("东","西")),routes());
            assertEquals(OfflineSceneRouteDiagnostic.State.IMAGE_UNDECIDED,r.state); assertNull(r.route);
        }
    }
    @Test public void sameSpawnForMultipleRoutesIsAmbiguous() {
        List<OfflineSpawnSelection.Entry> list=Arrays.asList(new OfflineSpawnSelection.Entry("东","一线"),new OfflineSpawnSelection.Entry("东","二线"),new OfflineSpawnSelection.Entry("西","西线"));
        OfflineSceneRouteDiagnostic.Result r=OfflineSceneRouteDiagnostic.compare(scan(new int[]{B,W,B}),new HashSet<>(Arrays.asList("东","西")),list);
        assertEquals(OfflineSceneRouteDiagnostic.State.AMBIGUOUS_ROUTE,r.state); assertNull(r.route);
    }
    @Test public void mismatchedScanResultLabelCannotReturnCandidate() {
        OfflineSceneScanner.Result scan=OfflineSceneScanner.scan(new int[]{B,W,B},3,1,100,100,
                Arrays.asList(c("其他",W)),()->110);
        OfflineSceneRouteDiagnostic.Result r=OfflineSceneRouteDiagnostic.compare(scan,new HashSet<>(Arrays.asList("东","西")),routes());
        assertEquals(OfflineSceneRouteDiagnostic.State.INVALID,r.state); assertNull(r.route);
    }
    @Test public void invalidRouteOrMissingScanCannotReturnCandidate() {
        assertEquals(OfflineSceneRouteDiagnostic.State.INVALID,OfflineSceneRouteDiagnostic.compare(null,Collections.singleton("东"),routes()).state);
        List<OfflineSpawnSelection.Entry> invalid=Arrays.asList(new OfflineSpawnSelection.Entry("东","东线"),new OfflineSpawnSelection.Entry("西",null));
        assertEquals(OfflineSceneRouteDiagnostic.State.INVALID,OfflineSceneRouteDiagnostic.compare(scan(new int[]{B,W,B}),new HashSet<>(Arrays.asList("东","西")),invalid).state);
    }
}
