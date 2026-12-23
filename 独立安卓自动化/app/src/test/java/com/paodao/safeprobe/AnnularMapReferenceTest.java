package com.paodao.safeprobe;

import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class AnnularMapReferenceTest {
    private static int[] frame(int seed) { Random r=new Random(seed); int[] p=new int[1280*579]; for(int i=0;i<p.length;i++) p[i]=0xff000000|r.nextInt(1<<24); return p; }
    @Test public void cropReferenceMatchesFullFrameCoreAndRetainsSnapshot() {
        int[] a=frame(1),b=frame(2); AnnularMapReference ref=AnnularMapReference.create(a,1280,579);
        AnnularCorrelation.Result expected=AnnularCorrelation.compare(a,b,1280,579,166,115,16,60,2,4),actual=ref.compare(b,1280,579);
        assertEquals(expected.available,actual.available); assertEquals(expected.score,actual.score,0.00000001);
        assertEquals(expected.dx,actual.dx); assertEquals(expected.dy,actual.dy); assertEquals(expected.samples,actual.samples);
        assertEquals(expected.scored,actual.scored); assertEquals(expected.positions,actual.positions); assertEquals(expected.boundary,actual.boundary);
        java.util.Arrays.fill(a,0xff000000); assertEquals(expected.score,ref.compare(b,1280,579).score,0.00000001);
    }
    @Test public void rejectsSameFrameAndSameCropWithoutDeclaringIndependence() {
        int[] a=frame(3),b=a.clone(); AnnularMapReference ref=AnnularMapReference.create(a,1280,579);
        try { ref.compare(a,1280,579); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        b[0]=0xff123456; try { ref.compare(b,1280,579); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("局部")); }
    }
    @Test public void invalidSizeAndTransparentCropAreRejected() {
        int[] a=frame(4); try { AnnularMapReference.create(a,579,1280); fail(); } catch (IllegalArgumentException expected) { }
        try { AnnularMapReference.create(null,1280,579); fail(); } catch (IllegalArgumentException expected) { }
        AnnularMapReference ref=AnnularMapReference.create(a,1280,579);
        try { ref.compare(a,579,1280); fail(); } catch (IllegalArgumentException expected) { }
        a[115*1280+166]=0; try { AnnularMapReference.create(a,1280,579); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
    }
    @Test public void lowTextureIsUnavailableAndTransparentTargetDoesNotProduceResult() {
        int[] source=new int[1280*579]; java.util.Arrays.fill(source,0xff777777);
        AnnularMapReference ref=AnnularMapReference.create(source,1280,579); int[] target=frame(7);
        assertFalse(ref.compare(target,1280,579).available);
        target[115*1280+166]=0;
        try { ref.compare(target,1280,579); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
    }

    @Test public void reusableTargetSnapshotMatchesSeparateComparisonsAndChecksEachSource() {
        int[] a=frame(31),b=frame(32),target=frame(33);
        AnnularMapReference ra=AnnularMapReference.create(a,1280,579),rb=AnnularMapReference.create(b,1280,579);
        AnnularMapReference.TargetSample sample=AnnularMapReference.sampleTarget(target,1280,579);
        double original=ra.compare(target,1280,579).score;
        assertEquals(original,ra.compareSample(sample).score,0); assertEquals(rb.compare(target,1280,579).score,rb.compareSample(sample).score,0);
        java.util.Arrays.fill(target,0xff111111); assertEquals(original,ra.compareSample(sample).score,0);
        AnnularMapReference.TargetSample sameAsB=AnnularMapReference.sampleTarget(b,1280,579);
        try { rb.compareSample(sameAsB); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        try { rb.compareSample(null); fail(); } catch (IllegalArgumentException expected) { }
    }

}
