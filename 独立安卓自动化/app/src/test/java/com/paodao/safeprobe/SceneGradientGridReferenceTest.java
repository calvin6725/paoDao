package com.paodao.safeprobe;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneGradientGridReferenceTest {
    private static int gray(int value) { return 0xff000000|(value<<16)|(value<<8)|value; }
    private static int[] ramp(int width,int height,boolean vertical) {
        int[] pixels=new int[width*height];
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) pixels[y*width+x]=gray((vertical?y:x)*4+20);
        return pixels;
    }
    @Test public void customRegionMatchesRawGridAndKeepsEachCellIndependent() {
        int width=40,height=32;
        int[] source=ramp(width,height,false),target=ramp(width,height,true);
        SceneGradientGridReference reference=SceneGradientGridReference.create(source,width,height,4,3,36,29,2);
        assertEquals(4,reference.left); assertEquals(3,reference.top); assertEquals(36,reference.right); assertEquals(29,reference.bottom);
        assertEquals(2,reference.step);
        SceneGradientGrid.Cell[] expected=SceneGradientGrid.intersections(
                SceneGradientGrid.sample(source,width,height,4,3,36,29,2),SceneGradientGrid.sample(target,width,height,4,3,36,29,2));
        SceneGradientGridReference.Comparison actual=reference.compare(target,width,height);
        for (int i=0;i<4;i++) {
            assertEquals(expected[i].available,actual.cell(i).available);
            if (expected[i].available) assertEquals(expected[i].intersection,actual.cell(i).intersection,0);
            else assertTrue(Double.isNaN(actual.cell(i).intersection));
            assertEquals(expected[i].firstSamples,actual.cell(i).firstSamples);
            assertEquals(expected[i].secondSamples,actual.cell(i).secondSamples);
            assertEquals(expected[i].firstNonzero,actual.cell(i).firstNonzero);
            assertEquals(expected[i].secondNonzero,actual.cell(i).secondNonzero);
            assertEquals(expected[i].firstMeanMagnitude,actual.cell(i).firstMeanMagnitude,0);
            assertEquals(expected[i].secondMeanMagnitude,actual.cell(i).secondMeanMagnitude,0);
        }
        try { actual.cell(4); fail(); } catch (IllegalArgumentException expectedFailure) { }
    }
    @Test public void centerUsesExistingExperimentBoundsWithoutRetainingPixels() {
        int width=40,height=30; int[] source=ramp(width,height,false),target=ramp(width,height,false);
        target[0]=gray(255);
        SceneGradientGridReference reference=SceneGradientGridReference.center(source,width,height);
        assertEquals(10,reference.left); assertEquals(5,reference.top); assertEquals(30,reference.right); assertEquals(20,reference.bottom);
        assertEquals(4,reference.step);
        Arrays.fill(source,gray(0));
        SceneGradientGridReference.Comparison result=reference.compare(target,width,height);
        for (int i=0;i<4;i++) { assertTrue(result.cell(i).available); assertEquals(1,result.cell(i).intersection,0.000001); }
    }
    @Test public void flatReferenceProducesUnavailableNotZero() {
        int width=40,height=30; int[] flat=new int[width*height]; Arrays.fill(flat,gray(80));
        int[] target=ramp(width,height,false);
        SceneGradientGridReference reference=SceneGradientGridReference.center(flat,width,height);
        SceneGradientGridReference.Comparison result=reference.compare(target,width,height);
        for (int i=0;i<4;i++) {
            assertFalse(result.cell(i).available); assertTrue(Double.isNaN(result.cell(i).intersection));
            assertEquals(0,result.cell(i).firstNonzero); assertTrue(result.cell(i).secondNonzero>0);
        }
    }
    @Test public void refusesSameSourceAndMismatchedOrInvalidImages() {
        int width=40,height=30; int[] source=ramp(width,height,false);
        SceneGradientGridReference reference=SceneGradientGridReference.center(source,width,height);
        try { reference.compare(source.clone(),width,height); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        try { reference.compare(ramp(height,width,false),height,width); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("尺寸")); }
        int[] transparent=ramp(width,height,false); transparent[6*width+12]=0;
        try { reference.compare(transparent,width,height); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
        try { reference.compare(null,width,height); fail(); } catch (IllegalArgumentException expected) { }
        try { SceneGradientGridReference.center(source,8,8); fail(); } catch (IllegalArgumentException expected) { }
    }
}
