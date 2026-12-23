package com.paodao.safeprobe;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class LandmarkCommonShiftTest {
    private static int gray(int v) { return 0xff000000 | v<<16 | v<<8 | v; }
    private static LandmarkGroup group(int[] source,int w,int h,int[][] coords) {
        LandmarkGroup group=new LandmarkGroup(); OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(source,w,h);
        for (int[] c:coords) {
            int pw=c[2]-c[0],ph=c[3]-c[1]; int[] crop=new int[pw*ph];
            for (int row=0;row<ph;row++) System.arraycopy(source,(c[1]+row)*w+c[0],crop,row*pw,pw);
            group.add(new LandmarkPatch(crop,pw,ph,w,h,c[0],c[1],key));
        }
        return group;
    }
    private static void copy(int[] source,int[] target,int w,int x,int y,int dx,int dy) {
        for (int row=0;row<4;row++) for (int col=0;col<4;col++) target[(y+dy+row)*w+x+dx+col]=source[(y+row)*w+x+col];
    }
    @Test public void commonShiftReportsAllScoresForSameLocationAndSnapshot() {
        int w=50,h=30; int[] source=new int[w*h],target=new int[w*h]; Random rng=new Random(674);
        for (int i=0;i<source.length;i++) { source[i]=gray(rng.nextInt(256)); target[i]=gray(rng.nextInt(256)); }
        copy(source,target,w,10,10,4,-2); copy(source,target,w,30,10,4,-2);
        LandmarkGroup group=group(source,w,h,new int[][]{{10,10,14,14},{30,10,34,14}});
        LandmarkCommonShift.Result r=LandmarkCommonShift.compare(group,target,w,h,4,2);
        assertTrue(r.available); assertEquals(4,r.dx); assertEquals(-2,r.dy); assertEquals(1,r.scoreAt(0),0.000001);
        assertEquals(1,r.scoreAt(1),0.000001); assertEquals(1,r.minimum,0.000001); assertTrue(r.boundary);
        assertEquals(25,r.sampled); assertEquals(25,r.scored); group.clear(); assertEquals(1,r.scoreAt(0),0.000001);
    }
    @Test public void missingRegionRejectsSummaryAndScoreAccess() {
        int w=20,h=10; int[] source=new int[w*h],target=new int[w*h]; Random rng=new Random(76);
        for (int i=0;i<source.length;i++) { source[i]=gray(rng.nextInt(256)); target[i]=gray(rng.nextInt(256)); }
        for (int y=2;y<6;y++) for (int x=2;x<6;x++) source[y*w+x]=gray(40);
        LandmarkCommonShift.Result r=LandmarkCommonShift.compare(group(source,w,h,new int[][]{{2,2,6,6},{12,2,16,6}}),target,w,h,2,1);
        assertFalse(r.available); assertTrue(Double.isNaN(r.minimum)); assertEquals(0,r.scored);
        try { r.scoreAt(0); fail(); } catch (IllegalStateException expected) { }
    }
    @Test public void rejectsDuplicateSourceSizeAndExcessWork() {
        int w=500,h=400; int[] a=new int[w*h],b=new int[w*h]; Arrays.fill(a,gray(20)); Arrays.fill(b,gray(80));
        LandmarkGroup group=group(a,w,h,new int[][]{{100,100,140,140},{200,100,240,140}});
        try { LandmarkCommonShift.compare(group,a,w,h,4,1); fail(); } catch (IllegalArgumentException expected) { }
        try { LandmarkCommonShift.compare(group,b,h,w,4,1); fail(); } catch (IllegalArgumentException expected) { }
        try { LandmarkCommonShift.compare(group,b,w,h,128,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("计算量")); }
        try { LandmarkCommonShift.compare(group,b,w,h,5,2); fail(); } catch (IllegalArgumentException expected) { }
        group.removeLast(); try { LandmarkCommonShift.compare(group,b,w,h,4,1); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void clippedBoundsZeroRadiusAndMultipleRegions() {
        int w=30,h=10; int[] a=new int[w*h]; Random rng=new Random(42);
        for (int i=0;i<a.length;i++) a[i]=gray(rng.nextInt(256)); int[] b=a.clone(); b[b.length-1]=gray(25);
        LandmarkGroup group=group(a,w,h,new int[][]{{0,0,4,4},{10,0,14,4},{20,0,24,4}});
        LandmarkCommonShift.Result r=LandmarkCommonShift.compare(group,b,w,h,4,2);
        assertTrue(r.available); assertEquals(9,r.sampled); assertEquals(3,r.size()); assertEquals(0,r.dx); assertEquals(0,r.dy); assertTrue(r.boundary);
        r=LandmarkCommonShift.compare(group,b,w,h,0,1); assertEquals(1,r.sampled); assertFalse(r.boundary);
    }
}
