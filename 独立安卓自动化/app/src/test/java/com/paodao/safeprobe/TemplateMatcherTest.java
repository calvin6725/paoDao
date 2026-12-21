package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class TemplateMatcherTest {
    private static final int B=0xff000000, W=0xffffffff;
    private TemplateMatcher.Result find(int[] f,int fw,int fh,int[] t,int tw,int th,long capture,long now,int threshold,int margin) {
        return TemplateMatcher.find(f,fw,fh,t,tw,th,0,0,fw,fh,capture,now,1000,threshold,margin);
    }
    @Test public void uniqueExactMatchReturnsCoordinate() {
        int[] f={B,B,B,B,W,B,B,B,B};
        TemplateMatcher.Result r=find(f,3,3,new int[]{W},1,1,0,1,10000,0);
        assertEquals(TemplateMatcher.Status.MATCH,r.status); assertEquals(1,r.x); assertEquals(1,r.y); assertEquals(10000,r.score);
    }
    @Test public void repeatedAndNearbyMatchesAreAmbiguous() {
        TemplateMatcher.Result r=find(new int[]{W,W,B},3,1,new int[]{W},1,1,0,1,10000,0);
        assertEquals(TemplateMatcher.Status.AMBIGUOUS,r.status); assertEquals(-1,r.x);
    }
    @Test public void lowScoreAndStaleCannotYieldCoordinates() {
        TemplateMatcher.Result r=find(new int[]{B},1,1,new int[]{W},1,1,0,1,9000,0);
        assertEquals(TemplateMatcher.Status.NO_MATCH,r.status); assertEquals(-1,r.x);
        r=find(new int[]{W},1,1,new int[]{W},1,1,0,1001,9000,0); assertEquals(TemplateMatcher.Status.STALE,r.status);
        r=find(new int[]{W},1,1,new int[]{W},1,1,5,4,9000,0); assertEquals(TemplateMatcher.Status.STALE,r.status);
    }
    @Test public void marginRefusesNearMatches() {
        int near=0xfffefefe;
        TemplateMatcher.Result r=find(new int[]{W,near},2,1,new int[]{W},1,1,0,1,9900,100);
        assertEquals(TemplateMatcher.Status.AMBIGUOUS,r.status);
    }
    @Test public void workLimitFailsWithoutGuessing() {
        int[] f=new int[1000*1000], t=new int[10*10];
        TemplateMatcher.Result r=find(f,1000,1000,t,10,10,0,1,9000,0);
        assertEquals(TemplateMatcher.Status.TOO_EXPENSIVE,r.status); assertEquals(-1,r.x);
    }
    @Test public void rejectsMalformedOrTransparent() {
        try { find(new int[]{W},2,1,new int[]{W},1,1,0,1,9000,0); fail(); } catch(IllegalArgumentException expected) { }
        try { find(new int[]{W},1,1,new int[]{0},1,1,0,1,9000,0); fail(); } catch(IllegalArgumentException expected) { }
        try { find(new int[]{0},1,1,new int[]{W},1,1,0,1,9000,0); fail(); } catch(IllegalArgumentException expected) { }
        try { TemplateMatcher.find(new int[]{W},1,1,new int[]{W},1,1,0,0,2,1,0,1,100,9000,0); fail(); }
        catch(IllegalArgumentException expected) { }
    }
    @Test public void honorsRegionAndRejectsFutureTimestamp() {
        int[] f={W,B,W};
        TemplateMatcher.Result r=TemplateMatcher.find(f,3,1,new int[]{W},1,1,2,0,3,1,5,6,100,10000,0);
        assertEquals(2,r.x); assertEquals(TemplateMatcher.Status.MATCH,r.status);
        r=TemplateMatcher.find(f,3,1,new int[]{W},1,1,2,0,3,1,7,6,100,10000,0);
        assertEquals(TemplateMatcher.Status.STALE,r.status);
    }
}
