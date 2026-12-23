package com.paodao.safeprobe;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineCommonShiftProbeTest {
    private static int gray(int v) { return 0xff000000 | v<<16 | v<<8 | v; }
    private static OfflineLandmarkProbe.Image image(int w,int h,int[] p) { return new OfflineLandmarkProbe.Image(w,h,p); }
    private static void copy(int[] a,int[] b,int w,int x,int y,int dx,int dy) {
        for (int row=0;row<4;row++) for (int col=0;col<4;col++) b[(y+dy+row)*w+x+dx+col]=a[(y+row)*w+x+col];
    }
    @Test public void sharedTranslationScoresBothRegionsAtTheSameSampledPosition() {
        int w=50,h=30; int[] source=new int[w*h],target=new int[w*h]; Random rng=new Random(674);
        for (int i=0;i<source.length;i++) { source[i]=gray(rng.nextInt(256)); target[i]=gray(rng.nextInt(256)); }
        copy(source,target,w,10,10,4,-2); copy(source,target,w,30,10,4,-2);
        OfflineCommonShiftProbe.Result r=OfflineCommonShiftProbe.compare(image(w,h,source),image(w,h,target),new int[]{10,10,14,14},new int[]{30,10,34,14},4,2);
        assertTrue(r.available); assertEquals(4,r.dx); assertEquals(-2,r.dy); assertEquals(1,r.first,0.000001); assertEquals(1,r.second,0.000001);
        assertEquals(1,r.minimum,0.000001); assertTrue(r.boundary); assertEquals(25,r.sampled); assertEquals(25,r.scored);
    }
    @Test public void independentMatchesDoNotBecomePerfectCommonMatch() {
        int w=50,h=30; int[] source=new int[w*h],target=new int[w*h]; Random rng=new Random(349);
        for (int i=0;i<source.length;i++) { source[i]=gray(rng.nextInt(256)); target[i]=gray(rng.nextInt(256)); }
        copy(source,target,w,10,10,4,0); copy(source,target,w,30,10,-4,0);
        OfflineCommonShiftProbe.Result r=OfflineCommonShiftProbe.compare(image(w,h,source),image(w,h,target),new int[]{10,10,14,14},new int[]{30,10,34,14},4,2);
        assertTrue(r.available); assertTrue(r.minimum<0.999999); assertEquals(Math.min(r.first,r.second),r.minimum,0.000001);
    }
    @Test public void oneLowTextureRegionNeverBecomesACommonResult() {
        int w=20,h=10; int[] source=new int[w*h],target=new int[w*h]; Random rng=new Random(76);
        for (int i=0;i<source.length;i++) { source[i]=gray(rng.nextInt(256)); target[i]=gray(rng.nextInt(256)); }
        for (int y=2;y<6;y++) for (int x=2;x<6;x++) source[y*w+x]=gray(40);
        OfflineCommonShiftProbe.Result r=OfflineCommonShiftProbe.compare(image(w,h,source),image(w,h,target),new int[]{2,2,6,6},new int[]{12,2,16,6},2,1);
        assertFalse(r.available); assertTrue(Double.isNaN(r.minimum)); assertEquals(0,r.scored); assertFalse(r.boundary);
    }
    @Test public void rejectsOverlapDuplicateSourceAndLargeWork() {
        int w=500,h=500; int[] source=new int[w*h],target=new int[w*h]; Arrays.fill(source,gray(20)); Arrays.fill(target,gray(80));
        OfflineLandmarkProbe.Image a=image(w,h,source),b=image(w,h,target);
        try { OfflineCommonShiftProbe.compare(a,b,new int[]{20,20,60,60},new int[]{50,50,80,80},4,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("重叠")); }
        try { OfflineCommonShiftProbe.compare(a,a,new int[]{20,20,60,60},new int[]{80,20,120,60},4,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        try { OfflineCommonShiftProbe.compare(a,b,new int[]{100,100,140,140},new int[]{200,100,240,140},128,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("计算量")); }
        try { OfflineCommonShiftProbe.compare(a,b,new int[]{1,1,Integer.MIN_VALUE,20},new int[]{80,20,120,60},4,1); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineCommonShiftProbe.compare(a,b,new int[]{20,20,60,60},new int[]{80,20,120,60},5,2); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void clipsSharedSampleSpaceAndZeroRadiusHasNoBoundary() {
        int w=20,h=10; int[] source=new int[w*h],target; Random rng=new Random(31);
        for (int i=0;i<source.length;i++) source[i]=gray(rng.nextInt(256)); target=source.clone(); target[199]=gray(24);
        OfflineCommonShiftProbe.Result r=OfflineCommonShiftProbe.compare(image(w,h,source),image(w,h,target),new int[]{0,0,4,4},new int[]{10,0,14,4},4,2);
        assertEquals(9,r.sampled); assertTrue(r.available); assertEquals(0,r.dx); assertEquals(0,r.dy); assertTrue(r.boundary);
        r=OfflineCommonShiftProbe.compare(image(w,h,source),image(w,h,target),new int[]{0,0,4,4},new int[]{10,0,14,4},0,1);
        assertEquals(1,r.sampled); assertTrue(r.available); assertFalse(r.boundary);
    }
    @Test public void androidAndDesktopCommonShiftAgreeOnIdenticalSyntheticPixels() {
        int w=50,h=30; int[] source=new int[w*h],target=new int[w*h]; Random rng=new Random(21);
        for (int i=0;i<source.length;i++) { source[i]=gray(rng.nextInt(256)); target[i]=gray(rng.nextInt(256)); }
        copy(source,target,w,10,10,4,-2); copy(source,target,w,30,10,4,-2);
        int[][] rects={{10,10,14,14},{30,10,34,14}}; LandmarkGroup group=new LandmarkGroup();
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(source,w,h);
        for (int[] r:rects) {
            int[] crop=new int[16]; for (int row=0;row<4;row++) System.arraycopy(source,(r[1]+row)*w+r[0],crop,row*4,4);
            group.add(new LandmarkPatch(crop,4,4,w,h,r[0],r[1],key));
        }
        OfflineCommonShiftProbe.Result desktop=OfflineCommonShiftProbe.compare(image(w,h,source),image(w,h,target),rects[0],rects[1],4,2);
        LandmarkCommonShift.Result android=LandmarkCommonShift.compare(group,target,w,h,4,2);
        assertEquals(desktop.available,android.available); assertEquals(desktop.boundary,android.boundary);
        assertEquals(desktop.dx,android.dx); assertEquals(desktop.dy,android.dy); assertEquals(desktop.sampled,android.sampled); assertEquals(desktop.scored,android.scored);
        assertEquals(desktop.minimum,android.minimum,0.000001); assertEquals(desktop.first,android.scoreAt(0),0.000001); assertEquals(desktop.second,android.scoreAt(1),0.000001);
    }

}
