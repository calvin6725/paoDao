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

}
