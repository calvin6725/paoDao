package com.paodao.safeprobe;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineWideLandmarkProbeTest {
    private static int gray(int v) { return 0xff000000 | v<<16 | v<<8 | v; }
    private static OfflineLandmarkProbe.Image image(int w,int h,int[] p) { return new OfflineLandmarkProbe.Image(w,h,p); }
    @Test public void sparseSearchFindsLargeSampledShiftAndReportsBoundary() {
        int w=60,h=40; int[] a=new int[w*h],b=new int[w*h]; Random rng=new Random(42);
        for (int i=0;i<a.length;i++) { a[i]=gray(rng.nextInt(256)); b[i]=gray(rng.nextInt(256)); }
        int left=25,top=15,pw=5,ph=5,dx=-16,dy=8;
        for (int y=0;y<ph;y++) for (int x=0;x<pw;x++) b[(top+dy+y)*w+left+dx+x]=a[(top+y)*w+left+x];
        OfflineWideLandmarkProbe.Result r=OfflineWideLandmarkProbe.compare(image(w,h,a),image(w,h,b),left,top,left+pw,top+ph,16,4);
        assertTrue(r.available); assertEquals(1,r.score,0.000001); assertEquals(left+dx,r.x); assertEquals(top+dy,r.y);
        assertTrue(r.boundary); assertEquals(72,r.sampled); assertTrue(r.scored<=r.sampled);
    }
    @Test public void sparseGridDoesNotClaimItSearchedBetweenSamples() {
        int w=40,h=30; int[] a=new int[w*h],b=new int[w*h]; Random rng=new Random(76);
        for (int i=0;i<a.length;i++) { a[i]=gray(rng.nextInt(256)); b[i]=gray(rng.nextInt(256)); }
        for (int y=0;y<5;y++) for (int x=0;x<5;x++) b[(10+y)*w+10+3+x]=a[(10+y)*w+10+x];
        OfflineWideLandmarkProbe.Result r=OfflineWideLandmarkProbe.compare(image(w,h,a),image(w,h,b),10,10,15,15,8,4);
        assertTrue(r.available); assertEquals(0,(r.x-10)%4); assertEquals(0,(r.y-10)%4); assertTrue(r.score<0.999999);
    }
    @Test public void flatTextureIsUnavailableAndIdenticalSourceRejected() {
        int[] a=new int[100],b=new int[100]; Arrays.fill(a,gray(30)); Arrays.fill(b,gray(80));
        OfflineWideLandmarkProbe.Result r=OfflineWideLandmarkProbe.compare(image(10,10,a),image(10,10,b),2,2,5,5,2,1);
        assertFalse(r.available); assertTrue(Double.isNaN(r.score)); assertEquals(0,r.scored); assertFalse(r.boundary);
        try { OfflineWideLandmarkProbe.compare(image(10,10,a),image(10,10,a),2,2,5,5,2,1); fail(); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
    }
    @Test public void invalidAndExcessiveWorkAreRejected() {
        int w=500,h=500; int[] a=new int[w*h],b=new int[w*h]; Arrays.fill(a,gray(30)); Arrays.fill(b,gray(31));
        OfflineLandmarkProbe.Image s=image(w,h,a),t=image(w,h,b);
        try { OfflineWideLandmarkProbe.compare(s,t,100,100,150,150,128,1); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("计算量超限")); }
        try { OfflineWideLandmarkProbe.compare(s,t,100,100,150,150,20,3); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineWideLandmarkProbe.compare(s,t,100,100,150,150,129,1); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineWideLandmarkProbe.compare(s,t,100,100,150,150,20,0); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineWideLandmarkProbe.compare(s,t,1,1,Integer.MIN_VALUE,10,0,1); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineWideLandmarkProbe.compare(s,image(1,1,b),100,100,150,150,20,1); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void clippedEdgeAndZeroRadiusAreHandled() {
        int w=10,h=10; int[] a=new int[w*h],b=new int[w*h]; Random random=new Random(4);
        for (int i=0;i<a.length;i++) { a[i]=gray(random.nextInt(256)); b[i]=a[i]; } b[99]=gray(1);
        OfflineWideLandmarkProbe.Result r=OfflineWideLandmarkProbe.compare(image(w,h,a),image(w,h,b),0,0,3,3,4,2);
        assertTrue(r.available); assertEquals(0,r.x); assertEquals(0,r.y); assertEquals(9,r.sampled); assertTrue(r.boundary);
        r=OfflineWideLandmarkProbe.compare(image(w,h,a),image(w,h,b),0,0,3,3,0,1);
        assertTrue(r.available); assertEquals(1,r.sampled); assertFalse(r.boundary);
    }
    @Test public void cliExplainsSparseSearchAndDoesNotClassify() throws Exception {
        java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("wide-test-");
        java.nio.file.Path a=dir.resolve("a.png"),b=dir.resolve("b.png");
        try {
            java.awt.image.BufferedImage im=new java.awt.image.BufferedImage(4,4,java.awt.image.BufferedImage.TYPE_INT_RGB);
            im.setRGB(0,0,0xffffff); im.setRGB(1,0,0x888888); im.setRGB(0,1,0x444444);
            javax.imageio.ImageIO.write(im,"png",a.toFile()); im.setRGB(3,3,0x111111); javax.imageio.ImageIO.write(im,"png",b.toFile());
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream(),err=new java.io.ByteArrayOutputStream();
            assertEquals(0,OfflineWideLandmarkProbe.run(new String[]{a.toString(),b.toString(),"0","0","2","2","2","1"},new java.io.PrintStream(out,true,"UTF-8"),new java.io.PrintStream(err,true,"UTF-8")));
            String text=out.toString("UTF-8"); assertTrue(text.contains("不是穷举搜索")); assertTrue(text.contains("未采样位置可能更高"));
            assertTrue(text.contains("高分可能来自无关相似纹理")); assertFalse(text.contains("准确率="));
        } finally { java.nio.file.Files.deleteIfExists(a); java.nio.file.Files.deleteIfExists(b); java.nio.file.Files.deleteIfExists(dir); }
    }

}
