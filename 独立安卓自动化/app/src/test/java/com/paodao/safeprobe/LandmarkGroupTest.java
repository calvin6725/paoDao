package com.paodao.safeprobe;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class LandmarkGroupTest {
    private static int color(int gray) { return 0xff000000|gray<<16|gray<<8|gray; }
    private static LandmarkPatch patch(int[] source,int w,int h,int x,int y,int pw,int ph) {
        int[] cropped=new int[pw*ph];
        for (int row=0;row<ph;row++) System.arraycopy(source,(y+row)*w+x,cropped,row*pw,pw);
        return new LandmarkPatch(cropped,pw,ph,w,h,x,y,OfflineAuditSession.fingerprint(source,w,h));
    }
    @Test public void completeGroupReportsOnlyNumbersAndDefendsAgainstSourceReuse() {
        int[] source={color(5),color(60),color(20),color(140),color(0),color(100),color(200),color(40),color(220),color(0)};
        LandmarkGroup group=new LandmarkGroup(); group.add(patch(source,5,2,0,0,2,2)); group.add(patch(source,5,2,2,0,2,2));
        try { group.compare(source,5,2,0); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        int[] target=source.clone(); target[4]=color(70);
        LandmarkGroup.Result r=group.compare(target,5,2,0);
        assertTrue(r.complete); assertEquals(2,r.total); assertEquals(2,r.scored); assertEquals(1,r.minimumScore,0.000001);
        assertEquals(1,r.scoreAt(0),0.000001); assertEquals(1,r.scoreAt(1),0.000001);
        assertEquals(0,r.minDx); assertEquals(0,r.maxDx); assertEquals(0,r.minDy); assertEquals(0,r.maxDy);
    }
    @Test public void missingScoreNeverProducesCompleteSummary() {
        int[] source={color(5),color(60),color(20),color(140),color(0),color(100),color(200),color(40),color(220),color(0)};
        LandmarkGroup group=new LandmarkGroup(); group.add(patch(source,5,2,0,0,2,2)); group.add(patch(source,5,2,2,0,2,2));
        int[] target=source.clone(); target[2]=target[3]=target[7]=target[8]=color(0);
        LandmarkGroup.Result r=group.compare(target,5,2,0);
        assertFalse(r.complete); assertEquals(1,r.scored); assertTrue(Double.isNaN(r.minimumScore)); assertTrue(Double.isNaN(r.scoreAt(1)));
        assertTrue(r.availableAt(0)); assertFalse(r.availableAt(1)); assertEquals(0,r.dxAt(0));
        try { r.dxAt(1); fail(); } catch (IllegalStateException expected) { }
        try { r.dyAt(1); fail(); } catch (IllegalStateException expected) { }
        try { r.atSearchBoundaryAt(1); fail(); } catch (IllegalStateException expected) { }
    }
    @Test public void rejectsOverlapMixedSourcesBadSizesAndKeepsExistingPatches() {
        int[] source={color(5),color(60),color(20),color(140),color(0),color(100),color(200),color(40),color(220),color(0)};
        LandmarkGroup group=new LandmarkGroup(); LandmarkPatch first=patch(source,5,2,0,0,2,2); group.add(first);
        try { group.add(patch(source,5,2,1,0,2,2)); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("重叠")); }
        int[] other=source.clone(); other[4]=color(50);
        try { group.add(patch(other,5,2,2,0,2,2)); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("同一张")); }
        assertEquals(1,group.size());
        try { group.compare(other,5,2,0); fail(); } catch (IllegalArgumentException expected) { }
        group.add(patch(source,5,2,2,0,2,2));
        try { group.compare(other,2,5,0); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("尺寸")); }
        group.clear(); assertEquals(0,group.size());
    }
    @Test public void largeCombinedSearchIsRejectedBeforeComparison() {
        int w=500,h=400; int[] source=new int[w*h]; Arrays.fill(source,color(80));
        LandmarkGroup group=new LandmarkGroup();
        group.add(patch(source,w,h,10,10,170,150)); group.add(patch(source,w,h,220,10,170,150));
        group.add(patch(source,w,h,10,200,170,150)); group.add(patch(source,w,h,220,200,170,150));
        int[] target=source.clone(); target[0]=color(90);
        try { group.compare(target,w,h,4); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("计算量超限")); }
        try { group.add(patch(source,w,h,0,0,2,2)); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("最多4")); }
        assertEquals(4,group.size());
    }
    @Test public void reportsIndividualBoundsAndShiftsInInsertionOrder() {
        int w=20,h=12; int[] source=new int[w*h],target=new int[w*h];
        java.util.Random random=new java.util.Random(2026);
        for (int i=0;i<source.length;i++) { source[i]=color(random.nextInt(256)); target[i]=color(random.nextInt(256)); }
        int[][] regions={{2,2},{12,6}},shifts={{1,-1},{-1,1}};
        LandmarkGroup group=new LandmarkGroup();
        for (int i=0;i<regions.length;i++) {
            int x=regions[i][0],y=regions[i][1]; group.add(patch(source,w,h,x,y,3,3));
            for (int row=0;row<3;row++) for (int col=0;col<3;col++)
                target[(y+shifts[i][1]+row)*w+x+shifts[i][0]+col]=source[(y+row)*w+x+col];
        }
        assertArrayEquals(new int[]{2,2,5,5},group.boundsAt(0));
        assertArrayEquals(new int[]{12,6,15,9},group.boundsAt(1));
        int[] copy=group.boundsAt(0); copy[0]=99; assertEquals(2,group.boundsAt(0)[0]);
        LandmarkGroup.Result r=group.compare(target,w,h,2);
        assertTrue(r.complete); assertEquals(1,r.scoreAt(0),0.000001); assertEquals(1,r.scoreAt(1),0.000001);
        assertEquals(1,r.dxAt(0)); assertEquals(-1,r.dyAt(0));
        assertEquals(-1,r.dxAt(1)); assertEquals(1,r.dyAt(1));
        assertEquals(-1,r.minDx); assertEquals(1,r.maxDx); assertEquals(-1,r.minDy); assertEquals(1,r.maxDy);
        assertFalse(r.atSearchBoundaryAt(0)); assertFalse(r.atSearchBoundaryAt(1));
        LandmarkGroup.Result boundary=group.compare(target,w,h,1);
        assertTrue(boundary.atSearchBoundaryAt(0)); assertTrue(boundary.atSearchBoundaryAt(1));
        group.clear(); assertTrue(boundary.atSearchBoundaryAt(0)); assertEquals(1,r.dxAt(0)); assertEquals(-1,r.dxAt(1));
    }

    @Test public void undoLastPreservesEarlierRegionsAndFreesCapacity() {
        int w=500,h=400; int[] source=new int[w*h]; Arrays.fill(source,color(80));
        LandmarkGroup group=new LandmarkGroup();
        assertFalse(group.removeLast());
        group.add(patch(source,w,h,0,0,250,400));
        group.add(patch(source,w,h,250,0,250,400));
        assertTrue(group.removeLast());
        assertEquals(1,group.size()); assertArrayEquals(new int[]{0,0,250,400},group.boundsAt(0));
        // Freed pixels are reusable, and removed coordinates no longer cause overlap.
        group.add(patch(source,w,h,250,0,250,400)); assertEquals(2,group.size());
        assertTrue(group.removeLast()); assertTrue(group.removeLast()); assertFalse(group.removeLast());
        int[] other=source.clone(); other[0]=color(90);
        group.add(patch(other,w,h,0,0,2,2)); assertEquals(1,group.size());
    }
    @Test public void comparisonRequiresTwoRegionsAfterUndo() {
        int[] source={color(5),color(60),color(20),color(140),color(0),color(100),color(200),color(40),color(220),color(0)};
        LandmarkGroup group=new LandmarkGroup(); group.add(patch(source,5,2,0,0,2,2)); group.add(patch(source,5,2,2,0,2,2));
        int[] target=source.clone(); target[4]=color(70);
        LandmarkGroup.Result old=group.compare(target,5,2,0); assertTrue(old.complete);
        assertTrue(group.removeLast());
        try { group.compare(target,5,2,0); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("至少2")); }
        assertTrue(old.complete); // already produced data is a snapshot, not a new group comparison
    }

}
