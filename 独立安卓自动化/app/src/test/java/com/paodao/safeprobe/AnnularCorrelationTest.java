package com.paodao.safeprobe;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class AnnularCorrelationTest {
    private static int gray(int x) { return 0xff000000|(x<<16)|(x<<8)|x; }
    private static int[] frame(int w,int h,int seed) { Random r=new Random(seed); int[] p=new int[w*h]; for(int i=0;i<p.length;i++) p[i]=gray(r.nextInt(256)); return p; }
    @Test public void ignoresChangesInMaskedCenterAndOutsideRing() {
        int w=100,h=100; int[] a=frame(w,h,1),b=a.clone();
        for (int y=0;y<h;y++) for (int x=0;x<w;x++) { int dx=x-50,dy=y-50,d=dx*dx+dy*dy; if (d<100 || d>400) b[y*w+x]=gray(10); }
        AnnularCorrelation.Result r=AnnularCorrelation.compare(a,b,w,h,50,50,10,20,1,0);
        assertTrue(r.available); assertEquals(1,r.score,0.000001); assertEquals(1,r.positions); assertFalse(r.boundary); assertTrue(r.samples>8);
    }
    @Test public void findsShiftOfAnnulusAndReportsSearchBoundary() {
        int w=100,h=100; int[] a=frame(w,h,4),b=frame(w,h,5);
        for (int y=-20;y<=20;y++) for (int x=-20;x<=20;x++) if (x*x+y*y>=100 && x*x+y*y<=400)
            b[(50+y-2)*w+50+x+3]=a[(50+y)*w+50+x];
        AnnularCorrelation.Result r=AnnularCorrelation.compare(a,b,w,h,50,50,10,20,1,3);
        assertTrue(r.available); assertEquals(1,r.score,0.000001); assertEquals(3,r.dx); assertEquals(-2,r.dy); assertTrue(r.boundary);
    }
    @Test public void returnsUnavailableForEitherLowTextureAndRejectsDuplicate() {
        int w=100,h=100; int[] a=frame(w,h,7),b=new int[w*h]; Arrays.fill(b,gray(40));
        assertFalse(AnnularCorrelation.compare(a,b,w,h,50,50,10,20,2,2).available);
        assertTrue(Double.isNaN(AnnularCorrelation.compare(b,a,w,h,50,50,10,20,2,2).score));
        try { AnnularCorrelation.compare(a,a.clone(),w,h,50,50,10,20,2,2); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("相同")); }
    }
    @Test public void rejectsBadBoundsWorkAndSampledTransparency() {
        int w=400,h=400; int[] a=frame(w,h,8),b=frame(w,h,9);
        try { AnnularCorrelation.compare(a,b,w,h,100,100,10,96,1,8); fail(); } catch (IllegalArgumentException expected) { }
        try { AnnularCorrelation.compare(a,b,w,h,200,200,0,96,1,8); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("超限")); }
        try { AnnularCorrelation.compare(a,b,w,h,200,200,20,20,1,1); fail(); } catch (IllegalArgumentException expected) { }
        a[200*w+210]=0; try { AnnularCorrelation.compare(a,b,w,h,200,200,10,20,1,0); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("透明")); }
    }
}
