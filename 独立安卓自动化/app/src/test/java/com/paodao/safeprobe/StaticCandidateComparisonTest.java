package com.paodao.safeprobe;

import java.util.List;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class StaticCandidateComparisonTest {
    private static int gray(int v) { return 0xff000000 | v<<16 | v<<8 | v; }
    private static int[] frame(int w,int h,int seed) {
        Random r=new Random(seed); int[] p=new int[w*h]; for(int i=0;i<p.length;i++) p[i]=gray(r.nextInt(256)); return p;
    }
    private static LandmarkGroup group(int[] source,int w,int h) {
        LandmarkGroup group=new LandmarkGroup(); OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(source,w,h);
        for (int[] p:new int[][]{{2,2},{10,2}}) {
            int[] crop=new int[16]; for(int row=0;row<4;row++) System.arraycopy(source,(p[1]+row)*w+p[0],crop,row*4,4);
            group.add(new LandmarkPatch(crop,4,4,w,h,p[0],p[1],key));
        }
        return group;
    }
    @Test public void returnsEachCandidateWithoutRankingAndCopiesGroup() {
        int w=20,h=10; int[] a=frame(w,h,1),b=frame(w,h,2),target=frame(w,h,3);
        StaticCandidateComparison bank=new StaticCandidateComparison(); LandmarkGroup ga=group(a,w,h),gb=group(b,w,h);
        bank.add(a,w,h,ga); bank.add(b,w,h,gb); ga.clear(); gb.clear();
        List<StaticCandidateComparison.Observation> results=bank.compare(target,w,h);
        assertEquals(2,results.size()); assertEquals(1,results.get(0).index); assertEquals(2,results.get(1).index);
        assertTrue(results.get(0).colorIntersection>=0 && results.get(0).colorIntersection<=1);
        assertEquals(SceneColorReference.center(a,w,h).compare(target,w,h),results.get(0).colorIntersection,0.000001);
        assertTrue(results.get(0).landmark.available); assertTrue(results.get(1).landmark.available);
        try { results.clear(); fail(); } catch (UnsupportedOperationException expected) { }
        bank.clear(); assertEquals(0,bank.size()); assertEquals(2,results.size());
    }
    @Test public void source_and_group_provenance_must_both_match_actual_pixels() {
        int w=20,h=10; int[] a=frame(w,h,1),b=frame(w,h,2); StaticCandidateComparison bank=new StaticCandidateComparison();
        try { bank.add(a,w,h,group(b,w,h)); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("不一致")); }
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(a,w,h); int[] fake=new int[16]; java.util.Arrays.fill(fake,gray(90));
        LandmarkGroup forged=new LandmarkGroup(); forged.add(new LandmarkPatch(fake,4,4,w,h,2,2,key)); forged.add(new LandmarkPatch(fake,4,4,w,h,10,2,key));
        try { bank.add(a,w,h,forged); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("不一致")); }
        assertEquals(0,bank.size()); bank.add(a,w,h,group(a,w,h));
        try { bank.add(a,w,h,group(a,w,h)); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("重复")); }
        assertEquals(1,bank.size());
    }
    @Test public void target_identical_to_any_source_is_rejected_before_observations() {
        int w=20,h=10; int[] a=frame(w,h,1),b=frame(w,h,2),target=frame(w,h,3);
        StaticCandidateComparison bank=new StaticCandidateComparison(); bank.add(a,w,h,group(a,w,h));
        try { bank.compare(target,w,h); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("至少2")); }
        bank.add(b,w,h,group(b,w,h));
        for (int[] source:new int[][]{a,b}) try { bank.compare(source,w,h); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        try { bank.compare(target,h,w); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("尺寸")); }
        assertEquals(2,bank.size());
    }
    @Test public void candidate_and_total_work_are_bounded_without_partial_add() {
        int w=500,h=400; int[] a=frame(w,h,1); LandmarkGroup group=new LandmarkGroup(); OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(a,w,h);
        for (int x:new int[]{0,100}) { int[] crop=new int[40*40]; for(int y=0;y<40;y++) System.arraycopy(a,y*w+x,crop,y*40,40); group.add(new LandmarkPatch(crop,40,40,w,h,x,0,key)); }
        StaticCandidateComparison bank=new StaticCandidateComparison(); bank.add(a,w,h,group); assertEquals(1,bank.size());
        int[] b=frame(w,h,2); LandmarkGroup other=new LandmarkGroup(); OfflineAuditSession.SampleKey keyB=OfflineAuditSession.fingerprint(b,w,h);
        for (int x:new int[]{0,100}) { int[] crop=new int[40*40]; for(int y=0;y<40;y++) System.arraycopy(b,y*w+x,crop,y*40,40); other.add(new LandmarkPatch(crop,40,40,w,h,x,0,keyB)); }
        bank.add(b,w,h,other); assertEquals(2,bank.size());
        int[] c=frame(w,h,3); LandmarkGroup third=new LandmarkGroup(); OfflineAuditSession.SampleKey keyC=OfflineAuditSession.fingerprint(c,w,h);
        for (int x:new int[]{0,100}) { int[] crop=new int[40*40]; for(int y=0;y<40;y++) System.arraycopy(c,y*w+x,crop,y*40,40); third.add(new LandmarkPatch(crop,40,40,w,h,x,0,keyC)); }
        try { bank.add(c,w,h,third); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("计算量")); }
        assertEquals(2,bank.size());
    }
    @Test public void eachCandidateExposesUnrankedGridValuesAndImmutableResults() {
        int w=20,h=10; int[] a=frame(w,h,11),b=frame(w,h,12),target=frame(w,h,13);
        SceneColorGridReference.Comparison expectedA=SceneColorGridReference.center(a,w,h).compare(target,w,h);
        SceneColorGridReference.Comparison expectedB=SceneColorGridReference.center(b,w,h).compare(target,w,h);
        StaticCandidateComparison bank=new StaticCandidateComparison(); bank.add(a,w,h,group(a,w,h)); bank.add(b,w,h,group(b,w,h));
        List<StaticCandidateComparison.Observation> observations=bank.compare(target,w,h);
        assertEquals(expectedA.overall,observations.get(0).colorIntersection,0.000001);
        assertEquals(expectedB.overall,observations.get(1).colorIntersection,0.000001);
        for (int cell=0;cell<4;cell++) {
            assertEquals(expectedA.cell(cell),observations.get(0).colorCellIntersection(cell),0.000001);
            assertEquals(expectedB.cell(cell),observations.get(1).colorCellIntersection(cell),0.000001);
        }
        java.util.Arrays.fill(a,gray(10)); java.util.Arrays.fill(target,gray(20)); bank.clear();
        assertEquals(expectedA.cell(0),observations.get(0).colorCellIntersection(0),0.000001);
        try { observations.get(0).colorCellIntersection(4); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test public void fourCandidatesKeepOrderRejectFifthAndSurviveFailedComparison() {
        int w=20,h=10; StaticCandidateComparison bank=new StaticCandidateComparison();
        int[][] sources=new int[5][]; for (int i=0;i<5;i++) sources[i]=frame(w,h,21+i);
        for (int i=0;i<4;i++) bank.add(sources[i],w,h,group(sources[i],w,h));
        try { bank.add(sources[4],w,h,group(sources[4],w,h)); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("最多4")); }
        assertEquals(4,bank.size());
        try { bank.compare(sources[3],w,h); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        int[] target=frame(w,h,99); List<StaticCandidateComparison.Observation> observations=bank.compare(target,w,h);
        assertEquals(4,observations.size());
        for (int i=0;i<4;i++) {
            assertEquals(i+1,observations.get(i).index);
            assertEquals(SceneColorGridReference.center(sources[i],w,h).compare(target,w,h).overall,observations.get(i).colorIntersection,0);
            assertEquals(2,observations.get(i).landmark.size());
        }
        bank.clear(); assertEquals(0,bank.size()); bank.add(sources[4],w,h,group(sources[4],w,h)); assertEquals(1,bank.size());
    }
    @Test public void lowTextureOneCandidateDoesNotPretendItsLandmarksAreAvailable() {
        int w=20,h=10; int[] flat=new int[w*h]; java.util.Arrays.fill(flat,gray(80));
        int[] textured=frame(w,h,33),target=frame(w,h,34);
        StaticCandidateComparison bank=new StaticCandidateComparison(); bank.add(flat,w,h,group(flat,w,h)); bank.add(textured,w,h,group(textured,w,h));
        List<StaticCandidateComparison.Observation> results=bank.compare(target,w,h);
        assertFalse(results.get(0).landmark.available); assertTrue(Double.isNaN(results.get(0).landmark.minimum));
        assertArrayEquals(new int[]{2,2,6,6},results.get(0).sourceBoundsAt(0));
        try { results.get(0).landmark.scoreAt(0); fail(); } catch (IllegalStateException expected) { }
        assertTrue(results.get(1).landmark.available); assertEquals(2,results.size());
    }

    @Test public void sourceBoundsStayWithEachCandidateAndRemainDefensiveAfterClear() {
        int w=20,h=10; int[] a=frame(w,h,51),b=frame(w,h,52),target=frame(w,h,53);
        LandmarkGroup first=group(a,w,h),second=group(b,w,h); second.removeLast();
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(b,w,h); int[] crop=new int[16];
        for (int y=0;y<4;y++) System.arraycopy(b,(y+5)*w+12,crop,y*4,4);
        second.add(new LandmarkPatch(crop,4,4,w,h,12,5,key));
        StaticCandidateComparison bank=new StaticCandidateComparison(); bank.add(a,w,h,first); bank.add(b,w,h,second);
        first.clear(); second.clear(); assertEquals(2,bank.regionCountAt(1));
        assertArrayEquals(new int[]{10,2,14,6},bank.sourceBoundsAt(0,1));
        assertArrayEquals(new int[]{12,5,16,9},bank.sourceBoundsAt(1,1));
        int[] mutable=bank.sourceBoundsAt(1,1); mutable[0]=999;
        List<StaticCandidateComparison.Observation> results=bank.compare(target,w,h);
        assertArrayEquals(new int[]{12,5,16,9},results.get(1).sourceBoundsAt(1));
        mutable=results.get(1).sourceBoundsAt(1); mutable[1]=999; bank.clear();
        assertArrayEquals(new int[]{12,5,16,9},results.get(1).sourceBoundsAt(1));
        assertArrayEquals(new int[]{2,2,6,6},results.get(0).sourceBoundsAt(0));
        try { results.get(1).sourceBoundsAt(2); fail(); } catch (IndexOutOfBoundsException expected) { }
    }

    @Test public void notesAreOptionalUntrustedAndNeverAffectComparison() {
        int w=20,h=10; int[] a=frame(w,h,61),b=frame(w,h,62),target=frame(w,h,63);
        StaticCandidateComparison labeled=new StaticCandidateComparison(),plain=new StaticCandidateComparison();
        labeled.add(a,w,h,group(a,w,h),"  来源1（人工）  "); labeled.add(b,w,h,group(b,w,h),"");
        plain.add(a,w,h,group(a,w,h)); plain.add(b,w,h,group(b,w,h));
        assertEquals("来源1（人工）",labeled.noteAt(0)); assertEquals("",labeled.noteAt(1));
        List<StaticCandidateComparison.Observation> x=labeled.compare(target,w,h),y=plain.compare(target,w,h);
        assertEquals("来源1（人工）",x.get(0).note); assertEquals("",x.get(1).note);
        for (int i=0;i<2;i++) {
            assertEquals(y.get(i).colorIntersection,x.get(i).colorIntersection,0);
            assertEquals(y.get(i).landmark.minimum,x.get(i).landmark.minimum,0);
            for (int j=0;j<4;j++) assertEquals(y.get(i).colorCellIntersection(j),x.get(i).colorCellIntersection(j),0);
        }
        labeled.clear(); assertEquals("来源1（人工）",x.get(0).note);
    }
    @Test public void malformedNotesCannotPartiallyAddCandidates() {
        int w=20,h=10; int[] a=frame(w,h,71); StaticCandidateComparison bank=new StaticCandidateComparison();
        for (String note:new String[]{null,"bad\nline",new String(new char[41]).replace('\0','x')}) {
            try { bank.add(a,w,h,group(a,w,h),note); fail(); } catch (IllegalArgumentException expected) { }
            assertEquals(0,bank.size());
        }
        bank.add(a,w,h,group(a,w,h),"ok"); assertEquals(1,bank.size());
    }

}
