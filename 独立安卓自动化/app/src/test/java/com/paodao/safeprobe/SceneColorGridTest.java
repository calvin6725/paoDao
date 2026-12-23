package com.paodao.safeprobe;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneColorGridTest {
    private static final int RED=0xffff0000,BLUE=0xff0000ff;
    @Test public void detectsQuadrantRearrangementWhileGlobalHistogramDoesNot() {
        int[] a={RED,RED,BLUE,BLUE},b={BLUE,RED,BLUE,RED};
        assertEquals(1,SceneColorDistribution.intersection(SceneColorDistribution.sample(a,2,2,0,0,2,2,1),
                SceneColorDistribution.sample(b,2,2,0,0,2,2,1)),0.00001);
        double[] v=SceneColorGrid.intersections(SceneColorGrid.sample(a,2,2,0,0,2,2,1),SceneColorGrid.sample(b,2,2,0,0,2,2,1));
        assertArrayEquals(new double[]{0,1,1,0},v,0.00001);
        v[0]=1; assertEquals(0,SceneColorGrid.intersections(SceneColorGrid.sample(a,2,2,0,0,2,2,1),SceneColorGrid.sample(b,2,2,0,0,2,2,1))[0],0.00001);
    }
    @Test public void oddCellsRestartSamplingAtTheirOwnOrigin() {
        int[] a=new int[25]; Arrays.fill(a,RED); a[0]=BLUE;
        int[] b=a.clone(); b[2*5+2]=BLUE;
        double[] v=SceneColorGrid.intersections(SceneColorGrid.sample(a,5,5,0,0,5,5,2),SceneColorGrid.sample(b,5,5,0,0,5,5,2));
        assertArrayEquals(new double[]{1,1,1,0.75},v,0.00001);
    }
    @Test public void rejectsDifferentConfigurationAndBadOrTransparentInput() {
        int[] a=new int[16]; Arrays.fill(a,RED);
        SceneColorGrid.Grid valid=SceneColorGrid.sample(a,4,4,0,0,4,4,1);
        try { SceneColorGrid.intersections(valid,SceneColorGrid.sample(a,4,4,0,0,4,4,2)); fail(); } catch (IllegalArgumentException expected) { }
        try { SceneColorGrid.sample(a,4,4,0,0,1,4,1); fail(); } catch (IllegalArgumentException expected) { }
        try { SceneColorGrid.intersections(valid,null); fail(); } catch (IllegalArgumentException expected) { }
        a[3]=0;
        try { SceneColorGrid.sample(a,4,4,0,0,4,4,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
    }
    @Test public void wholeGridSharesSingleSampleBudget() {
        int[] a=new int[1000*1000]; Arrays.fill(a,RED);
        try { SceneColorGrid.sample(a,1000,1000,0,0,1000,1000,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("超限")); }
        assertNotNull(SceneColorGrid.sample(a,1000,1000,0,0,1000,1000,2));
    }
}
