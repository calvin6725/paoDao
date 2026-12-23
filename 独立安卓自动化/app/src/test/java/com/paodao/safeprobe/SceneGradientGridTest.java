package com.paodao.safeprobe;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneGradientGridTest {
    private static int gray(int v) { return 0xff000000|(v<<16)|(v<<8)|v; }
    private int[] ramp(boolean vertical,boolean inverted,int shift) {
        int[] result=new int[64];
        for (int y=0;y<8;y++) for (int x=0;x<8;x++) { int v=(vertical?y:x)*10+shift; result[y*8+x]=gray(inverted?255-v:v); }
        return result;
    }
    @Test public void directionIsUnsignedAndStableUnderUniformBrightnessShiftWithoutClipping() {
        SceneGradientGrid.Grid a=SceneGradientGrid.sample(ramp(false,false,20),8,8,0,0,8,8,1);
        for (int[] pixels:new int[][]{ramp(false,false,40),ramp(false,true,20)}) {
            SceneGradientGrid.Cell[] cells=SceneGradientGrid.intersections(a,SceneGradientGrid.sample(pixels,8,8,0,0,8,8,1));
            for (SceneGradientGrid.Cell c:cells) { assertTrue(c.available); assertEquals(1,c.intersection,0.000001); }
        }
    }
    @Test public void horizontalAndVerticalGradientsUseDifferentBins() {
        SceneGradientGrid.Cell[] cells=SceneGradientGrid.intersections(SceneGradientGrid.sample(ramp(false,false,0),8,8,0,0,8,8,1),
                SceneGradientGrid.sample(ramp(true,false,0),8,8,0,0,8,8,1));
        for (SceneGradientGrid.Cell c:cells) { assertTrue(c.available); assertEquals(0,c.intersection,0.000001); }
    }
    @Test public void flatCellProducesUnavailableNotZeroSimilarity() {
        int[] flat=new int[64]; Arrays.fill(flat,gray(50));
        SceneGradientGrid.Cell[] cells=SceneGradientGrid.intersections(SceneGradientGrid.sample(flat,8,8,0,0,8,8,1),
                SceneGradientGrid.sample(ramp(false,false,0),8,8,0,0,8,8,1));
        for (SceneGradientGrid.Cell c:cells) { assertFalse(c.available); assertTrue(Double.isNaN(c.intersection)); }
    }
    @Test public void validatesConfigurationAndSampledTransparency() {
        int[] a=ramp(false,false,0); SceneGradientGrid.Grid valid=SceneGradientGrid.sample(a,8,8,0,0,8,8,1);
        try { SceneGradientGrid.intersections(valid,SceneGradientGrid.sample(a,8,8,0,0,8,8,2)); fail(); } catch (IllegalArgumentException expected) { }
        try { SceneGradientGrid.sample(a,8,8,0,0,5,8,1); fail(); } catch (IllegalArgumentException expected) { }
        try { SceneGradientGrid.intersections(valid,null); fail(); } catch (IllegalArgumentException expected) { }
        a[1*8+2]=0; try { SceneGradientGrid.sample(a,8,8,0,0,8,8,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
    }
    @Test public void enforcesWholeGridSampleBudget() {
        int[] a=new int[1000*1000]; Arrays.fill(a,gray(0));
        try { SceneGradientGrid.sample(a,1000,1000,0,0,1000,1000,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("超限")); }
        assertNotNull(SceneGradientGrid.sample(a,1000,1000,0,0,1000,1000,2));
    }
    @Test public void diagonalBinBoundaryIsStableUnderContrastReversal() {
        int[] first=new int[64],inverse=new int[64];
        for (int y=0;y<8;y++) for (int x=0;x<8;x++) { int v=20+x*5+y*5; first[y*8+x]=gray(v); inverse[y*8+x]=gray(255-v); }
        SceneGradientGrid.Cell[] cells=SceneGradientGrid.intersections(SceneGradientGrid.sample(first,8,8,0,0,8,8,1),
                SceneGradientGrid.sample(inverse,8,8,0,0,8,8,1));
        for (SceneGradientGrid.Cell c:cells) { assertTrue(c.available); assertEquals(1,c.intersection,0.000001); }
    }

    @Test public void reportsRawSupportWithoutDeclaringWeakTextureReliable() {
        int[] flat=new int[64]; Arrays.fill(flat,gray(50));
        SceneGradientGrid.Grid first=SceneGradientGrid.sample(flat,8,8,0,0,8,8,1);
        SceneGradientGrid.Grid second=SceneGradientGrid.sample(ramp(false,false,0),8,8,0,0,8,8,1);
        SceneGradientGrid.Cell[] cells=SceneGradientGrid.intersections(first,second);
        for (SceneGradientGrid.Cell c:cells) {
            assertFalse(c.available); assertTrue(Double.isNaN(c.intersection));
            assertEquals(4,c.firstSamples); assertEquals(4,c.secondSamples); assertEquals(0,c.firstNonzero); assertEquals(4,c.secondNonzero);
            assertEquals(0,c.firstMeanMagnitude,0); assertEquals(20,c.secondMeanMagnitude,0.000001);
        }
        cells=SceneGradientGrid.intersections(second,first);
        assertEquals(4,cells[0].firstNonzero); assertEquals(0,cells[0].secondNonzero);
        assertEquals(20,cells[0].firstMeanMagnitude,0.000001); assertEquals(0,cells[0].secondMeanMagnitude,0);
    }
    @Test public void sampledSingleStepReportsSmallMagnitudeWithoutApplyingACutoff() {
        int[] a=new int[64],b=new int[64];
        for (int y=0;y<8;y++) for (int x=0;x<8;x++) { a[y*8+x]=gray(x); b[y*8+x]=gray(x+3); }
        SceneGradientGrid.Cell[] cells=SceneGradientGrid.intersections(SceneGradientGrid.sample(a,8,8,0,0,8,8,1),SceneGradientGrid.sample(b,8,8,0,0,8,8,1));
        for (SceneGradientGrid.Cell c:cells) { assertTrue(c.available); assertEquals(2,c.firstMeanMagnitude,0.000001); assertEquals(4,c.firstNonzero); }
    }

}
