package com.paodao.safeprobe;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneColorGridReferenceTest {
    @Test public void centerKeepsGlobalAndSpatialStatisticsWithoutRetainingPixels() {
        int w=8,h=12; int[] source=new int[w*h]; Arrays.fill(source,0xffff0000);
        int[] target=source.clone(); target[2*w+4]=0xff0000ff;
        SceneColorGridReference ref=SceneColorGridReference.center(source,w,h);
        assertEquals(2,ref.left); assertEquals(2,ref.top); assertEquals(6,ref.right); assertEquals(8,ref.bottom); assertEquals(4,ref.step);
        SceneColorGridReference.Comparison result=ref.compare(target,w,h);
        assertEquals(1,result.overall,0.000001); assertEquals(1,result.cell(0),0.000001);
        assertEquals(0,result.cell(1),0.000001); assertEquals(1,result.cell(2),0.000001); assertEquals(1,result.cell(3),0.000001);
        Arrays.fill(source,0xff00ff00); assertEquals(0,ref.compare(target,w,h).cell(1),0.000001);
        try { result.cell(4); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void refusesSameSourceDimensionsAndInvalidInputs() {
        int[] source=new int[96]; Arrays.fill(source,0xffffffff);
        SceneColorGridReference ref=SceneColorGridReference.center(source,8,12);
        try { ref.compare(source.clone(),8,12); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        try { ref.compare(source,12,8); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("尺寸")); }
        try { ref.compare(null,8,12); fail(); } catch (IllegalArgumentException expected) { }
        int[] bad=source.clone(); bad[2*8+4]=0;
        try { ref.compare(bad,8,12); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
        try { SceneColorGridReference.center(new int[4],2,2); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void reusableTargetMatchesSeparateComparisonsAndRejectsEachSource() {
        int w=32,h=24; int[] a=new int[w*h],b=new int[w*h],t=new int[w*h]; java.util.Random r=new java.util.Random(31);
        for (int i=0;i<a.length;i++) { a[i]=0xff000000|r.nextInt(1<<24); b[i]=0xff000000|r.nextInt(1<<24); t[i]=0xff000000|r.nextInt(1<<24); }
        SceneColorGridReference ra=SceneColorGridReference.center(a,w,h),rb=SceneColorGridReference.center(b,w,h);
        SceneColorGridReference.TargetSample sample=ra.sampleTarget(t,w,h);
        for (SceneColorGridReference ref:new SceneColorGridReference[]{ra,rb}) {
            SceneColorGridReference.Comparison expected=ref.compare(t,w,h),actual=ref.compareSample(sample);
            assertEquals(expected.overall,actual.overall,0); for (int i=0;i<4;i++) assertEquals(expected.cell(i),actual.cell(i),0);
        }
        SceneColorGridReference.TargetSample sameAsB=ra.sampleTarget(b,w,h);
        try { rb.compareSample(sameAsB); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        try { SceneColorGridReference.center(java.util.stream.IntStream.range(0,8*12).map(i -> 0xff000000).toArray(),8,12).compareSample(sample); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("配置")); }
        double before=ra.compareSample(sample).overall; Arrays.fill(t,0xff000000); assertEquals(before,ra.compareSample(sample).overall,0);
        try { ra.compareSample(null); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test public void customRegionMatchesStandaloneGridAndRetainsItsCoordinates() {
        int w=32,h=24; java.util.Random rng=new java.util.Random(150); int[] source=new int[w*h],target=new int[w*h];
        for (int i=0;i<source.length;i++) { source[i]=0xff000000|rng.nextInt(1<<24); target[i]=0xff000000|rng.nextInt(1<<24); }
        SceneColorGridReference ref=SceneColorGridReference.create(source,w,h,4,3,28,19,4);
        assertEquals(4,ref.left); assertEquals(3,ref.top); assertEquals(28,ref.right); assertEquals(19,ref.bottom); assertEquals(4,ref.step);
        SceneColorGridReference.Comparison result=ref.compare(target,w,h);
        double overall=SceneColorDistribution.intersection(SceneColorDistribution.sample(source,w,h,4,3,28,19,4),SceneColorDistribution.sample(target,w,h,4,3,28,19,4));
        double[] cells=SceneColorGrid.intersections(SceneColorGrid.sample(source,w,h,4,3,28,19,4),SceneColorGrid.sample(target,w,h,4,3,28,19,4));
        assertEquals(overall,result.overall,0); for (int i=0;i<4;i++) assertEquals(cells[i],result.cell(i),0);
        try { ref.compare(source,w,h); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        try { ref.compare(target,h,w); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("尺寸")); }
    }
    @Test public void rejectsInvalidOrOversizedCustomRegionsAndMismatchedSamples() {
        int[] source=new int[100]; Arrays.fill(source,0xff00ff00); int[] target=source.clone(); target[0]=0xff0000ff;
        for (int[] box:new int[][]{{-1,0,8,8},{1,1,2,8},{0,0,11,8},{1,1,1,8}}) {
            try { SceneColorGridReference.create(source,10,10,box[0],box[1],box[2],box[3],1); fail(); } catch (IllegalArgumentException expected) { }
        }
        SceneColorGridReference a=SceneColorGridReference.create(source,10,10,0,0,8,8,2);
        SceneColorGridReference b=SceneColorGridReference.create(source,10,10,1,0,9,8,2);
        try { b.compareSample(a.sampleTarget(target,10,10)); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("配置")); }
        int[] large=new int[1000*1000]; Arrays.fill(large,0xff000000);
        try { SceneColorGridReference.create(large,1000,1000,0,0,1000,1000,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("超限")); }
    }

}
