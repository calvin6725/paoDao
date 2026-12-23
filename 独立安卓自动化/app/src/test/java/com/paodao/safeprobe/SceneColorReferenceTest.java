package com.paodao.safeprobe;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneColorReferenceTest {
    private static int color(int rgb) { return 0xff000000|rgb; }
    @Test public void snapshotsOnlyStatisticsAndRejectsIdenticalSource() {
        int[] a={color(0xff0000),color(0x00ff00),color(0x0000ff),color(0xffffff),color(0),color(0)};
        int[] target=a.clone(); target[4]=color(0x333333);
        SceneColorReference ref=SceneColorReference.create(a,3,2,0,0,2,2,1);
        assertEquals(4,ref.samples); assertEquals(1,ref.compare(target,3,2),0.000001);
        try { ref.compare(a,3,2); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        a[0]=color(0); assertEquals(1,ref.compare(target,3,2),0.000001);
    }
    @Test public void differentSizesAndBadTargetsAreRejected() {
        int[] a=new int[12]; Arrays.fill(a,color(0xabcdef));
        SceneColorReference ref=SceneColorReference.create(a,4,3,0,0,4,3,1);
        try { ref.compare(a,3,4); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("尺寸")); }
        try { ref.compare(null,4,3); fail(); } catch (IllegalArgumentException expected) { }
        int[] bad=a.clone(); bad[0]=0;
        try { ref.compare(bad,4,3); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
    }
    @Test public void centerRegionAndStepAreExplicitAndBounded() {
        int w=1280,h=579; int[] pixels=new int[w*h]; Arrays.fill(pixels,color(0x8899aa));
        SceneColorReference ref=SceneColorReference.center(pixels,w,h);
        assertEquals(320,ref.left); assertEquals(96,ref.top); assertEquals(960,ref.right); assertEquals(386,ref.bottom);
        assertEquals(4,ref.step); assertEquals(11680,ref.samples);
        try { SceneColorReference.center(new int[4],2,2); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void explicitRegionMatchesUnderlyingDistribution() {
        int[] a=new int[36],b=new int[36]; Arrays.fill(a,color(0xff0000)); Arrays.fill(b,color(0xff0000));
        b[7]=color(0x0000ff); b[35]=color(0x00ff00);
        SceneColorReference ref=SceneColorReference.create(a,6,6,1,1,5,5,2);
        double expected=SceneColorDistribution.intersection(SceneColorDistribution.sample(a,6,6,1,1,5,5,2),SceneColorDistribution.sample(b,6,6,1,1,5,5,2));
        assertEquals(expected,ref.compare(b,6,6),0.000001); assertEquals(0.75,expected,0.000001);
    }
}
