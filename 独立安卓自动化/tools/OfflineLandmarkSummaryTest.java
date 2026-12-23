package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineLandmarkSummaryTest {
    private OfflineLandmarkProbe.Result point(double score,int x,int y) {
        return new OfflineLandmarkProbe.Result(true,score,x,y,1);
    }
    @Test public void reportsRawRangesButDoesNotApplyAClassificationThreshold() {
        OfflineLandmarkSummary s=new OfflineLandmarkSummary();
        s.add(100,200,point(0.95,102,199)); s.add(300,400,point(-0.2,305,402));
        OfflineLandmarkSummary.Snapshot r=s.snapshot(true);
        assertTrue(r.complete); assertEquals(2,r.total); assertEquals(2,r.available); assertEquals(-0.2,r.minimumScore,0.00001);
        assertEquals(2,r.minDx); assertEquals(5,r.maxDx); assertEquals(-1,r.minDy); assertEquals(2,r.maxDy);
    }
    @Test public void missingOrOverlappingOrSingleAnchorNeverCreatesACompleteSummary() {
        OfflineLandmarkSummary s=new OfflineLandmarkSummary(); s.add(10,10,point(0.9,10,10));
        assertFalse(s.snapshot(true).complete); s.add(20,20,new OfflineLandmarkProbe.Result(false,Double.NaN,-1,-1,0));
        OfflineLandmarkSummary.Snapshot missing=s.snapshot(true);
        assertFalse(missing.complete); assertTrue(Double.isNaN(missing.minimumScore)); assertEquals(1,missing.available);
        s=new OfflineLandmarkSummary(); s.add(0,0,point(1,0,0)); s.add(1,1,point(1,1,1));
        assertFalse(s.snapshot(false).complete); assertTrue(s.snapshot(true).complete);
    }
    @Test public void rejectsInvalidInputsBeforeMutatingCount() {
        OfflineLandmarkSummary s=new OfflineLandmarkSummary();
        try { s.add(0,0,point(Double.NaN,1,1)); fail(); } catch (IllegalArgumentException expected) { }
        try { s.add(0,0,point(2,1,1)); fail(); } catch (IllegalArgumentException expected) { }
        try { s.add(0,0,null); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(0,s.snapshot(true).total);
    }
}
