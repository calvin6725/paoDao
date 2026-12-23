package com.paodao.safeprobe;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class LandmarkCorrelationTest {
    private int gray(int v) { return 0xff000000 | v<<16 | v<<8 | v; }
    private LandmarkCorrelation.Image image(int w,int h,int... pixels) { return new LandmarkCorrelation.Image(w,h,pixels); }
    @Test public void normalizedComparisonSupportsBrightnessShiftWithoutMutatingFrames() {
        int[] a={gray(20),gray(30),gray(40),gray(50)},b={gray(70),gray(90),gray(110),gray(130)};
        int[] originalA=a.clone(),originalB=b.clone();
        LandmarkCorrelation.Result r=LandmarkCorrelation.compare(image(2,2,a),image(2,2,b),0,0,2,2,0);
        assertTrue(r.available); assertFalse(r.atSearchBoundary); assertEquals(1.0,r.score,0.000001); assertEquals(0,r.x); assertEquals(0,r.y);
        assertArrayEquals(originalA,a); assertArrayEquals(originalB,b);
    }
    @Test public void flatImagesAreUnavailableAndNotZeroScoreMatches() {
        int[] flat={gray(20),gray(20),gray(20),gray(20)};
        int[] varied={gray(0),gray(50),gray(100),gray(150)};
        LandmarkCorrelation.Result r=LandmarkCorrelation.compare(image(2,2,flat),image(2,2,varied),0,0,2,2,0);
        assertFalse(r.available); assertFalse(r.atSearchBoundary); assertTrue(Double.isNaN(r.score)); assertEquals(-1,r.x); assertEquals(0,r.positions);
    }
    @Test public void extremeCoordinatesAndWorkLimitsFailClosed() {
        int[] pixels=new int[200*200]; Arrays.fill(pixels,gray(20)); LandmarkCorrelation.Image a=image(200,200,pixels);
        try { LandmarkCorrelation.compare(a,a,Integer.MAX_VALUE,0,-1,2,0); fail(); } catch (IllegalArgumentException expected) { }
        try { LandmarkCorrelation.compare(a,a,0,0,200,200,21); fail(); } catch (IllegalArgumentException expected) { }
        try { LandmarkCorrelation.compare(a,a,40,40,140,140,20); fail(); } catch (IllegalArgumentException expected) { }
        try { LandmarkCorrelation.compare(a,image(1,1,gray(0)),0,0,2,2,0); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void nullAndTransparentPixelsDoNotProduceScores() {
        int[] p={gray(0),gray(50),gray(100),0}; LandmarkCorrelation.Image a=image(2,2,p);
        try { LandmarkCorrelation.compare(null,a,0,0,2,2,0); fail(); } catch (IllegalArgumentException expected) { }
        try { LandmarkCorrelation.compare(a,a,0,0,2,2,0); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void preparedPatchMatchesSinglePositionSearchForManyLocations() {
        int w=12,h=10; int[] target=new int[w*h],patch=new int[12]; java.util.Random random=new java.util.Random(641);
        for (int i=0;i<target.length;i++) target[i]=gray(random.nextInt(256));
        for (int i=0;i<patch.length;i++) patch[i]=gray(random.nextInt(256));
        LandmarkCorrelation.Image p=image(4,3,patch),t=image(w,h,target);
        LandmarkCorrelation.PreparedPatch prepared=LandmarkCorrelation.preparePatch(p);
        for(int y=0;y<=h-3;y++) for(int x=0;x<=w-4;x++) {
            LandmarkCorrelation.Result direct=LandmarkCorrelation.comparePatch(p,t,x,y,0);
            double score=LandmarkCorrelation.scorePrepared(prepared,t,x,y);
            assertEquals(direct.available,!Double.isNaN(score));
            if (direct.available) assertEquals(direct.score,score,0.00000000001);
        }
        double before=LandmarkCorrelation.scorePrepared(prepared,t,0,0); patch[0]=gray(0);
        assertEquals(before,LandmarkCorrelation.scorePrepared(prepared,t,0,0),0.00000000001);
    }
    @Test public void preparedPatchPreservesLowTextureAndInvalidTargetRules() {
        int[] flat={gray(40),gray(40),gray(40),gray(40)},varied={gray(0),gray(80),gray(160),gray(240)};
        LandmarkCorrelation.PreparedPatch a=LandmarkCorrelation.preparePatch(image(2,2,flat));
        LandmarkCorrelation.PreparedPatch b=LandmarkCorrelation.preparePatch(image(2,2,varied));
        assertTrue(Double.isNaN(LandmarkCorrelation.scorePrepared(a,image(2,2,varied),0,0)));
        assertTrue(Double.isNaN(LandmarkCorrelation.scorePrepared(b,image(2,2,flat),0,0)));
        try { LandmarkCorrelation.scorePrepared(b,image(2,2,varied),1,0); fail(); } catch (IllegalArgumentException expected) { }
        int[] transparent=varied.clone(); transparent[0]=0;
        try { LandmarkCorrelation.scorePrepared(b,image(2,2,transparent),0,0); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test public void correlationMatchesIndependentlyCalculatedKnownValue() {
        int[] source={gray(0),gray(50),gray(100),gray(150)};
        int[] target={gray(0),gray(100),gray(150),gray(200)};
        LandmarkCorrelation.PreparedPatch prepared=LandmarkCorrelation.preparePatch(image(2,2,source));
        assertEquals(0.9827076298239907,LandmarkCorrelation.scorePrepared(prepared,image(2,2,target),0,0),0.000000000001);
    }

}
