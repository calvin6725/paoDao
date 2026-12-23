package com.paodao.safeprobe;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneColorDistributionTest {
    private static int argb(int rgb) { return 0xff000000 | rgb; }
    @Test public void distributionIsNormalizedAndIgnoresSpatialOrder() {
        int[] a={argb(0xff0000),argb(0x00ff00),argb(0xff0000),argb(0x0000ff)};
        int[] b={a[3],a[1],a[0],a[2]};
        SceneColorDistribution.Histogram first=SceneColorDistribution.sample(a,2,2,0,0,2,2,1);
        SceneColorDistribution.Histogram second=SceneColorDistribution.sample(b,2,2,0,0,2,2,1);
        assertEquals(4,first.samples); assertEquals(1,SceneColorDistribution.intersection(first,second),0.000001);
        int[] c={argb(0xff0000),argb(0xff0000),argb(0xffffff),argb(0xffffff)};
        assertEquals(0.5,SceneColorDistribution.intersection(first,SceneColorDistribution.sample(c,2,2,0,0,2,2,1)),0.000001);
    }
    @Test public void sampleUsesRoiAndStrideNotUnsampledPixels() {
        int[] a=new int[25]; Arrays.fill(a,argb(0)); a[1*5+1]=argb(0xff0000); a[1*5+3]=argb(0xff0000);
        a[3*5+1]=argb(0xff0000); a[3*5+3]=argb(0xff0000); a[2*5+2]=0;
        SceneColorDistribution.Histogram result=SceneColorDistribution.sample(a,5,5,1,1,5,5,2);
        assertEquals(4,result.samples);
        int[] red={argb(0xff0000)};
        assertEquals(1,SceneColorDistribution.intersection(result,SceneColorDistribution.sample(red,1,1,0,0,1,1,1)),0.000001);
        try { SceneColorDistribution.sample(a,5,5,1,1,5,5,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
    }
    @Test public void rejectsBadBoundsAndSampleBudget() {
        int[] a=new int[1000*1000]; Arrays.fill(a,argb(0));
        try { SceneColorDistribution.sample(a,1000,1000,0,0,1000,1000,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("超限")); }
        try { SceneColorDistribution.sample(a,1000,1000,0,0,1001,1000,2); fail(); } catch (IllegalArgumentException expected) { }
        try { SceneColorDistribution.sample(a,1000,1000,0,0,5,5,0); fail(); } catch (IllegalArgumentException expected) { }
        try { SceneColorDistribution.intersection(null,null); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(250000,SceneColorDistribution.sample(a,1000,1000,0,0,1000,1000,2).samples);
    }
}
