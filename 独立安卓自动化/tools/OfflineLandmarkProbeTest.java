package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineLandmarkProbeTest {
    private static int gray(int v) { return 0xff000000 | v<<16 | v<<8 | v; }
    private static OfflineLandmarkProbe.Image image(int w,int h,int... pixels) { return new OfflineLandmarkProbe.Image(w,h,pixels); }
    @Test public void brightnessAndContrastChangesKeepPerfectPatternScore() {
        OfflineLandmarkProbe.Image a=image(2,2,gray(20),gray(30),gray(40),gray(50));
        OfflineLandmarkProbe.Image b=image(2,2,gray(70),gray(90),gray(110),gray(130));
        OfflineLandmarkProbe.Result r=OfflineLandmarkProbe.compare(a,b,0,0,2,2,0);
        assertTrue(r.available); assertEquals(1.0,r.score,0.00001); assertEquals(1,r.positions);
    }
    @Test public void localShiftIsBoundedAndFlatTargetsAreIgnored() {
        int z=gray(0),a=gray(30),b=gray(80),c=gray(150),d=gray(220);
        OfflineLandmarkProbe.Image source=image(4,2,a,b,z,z,c,d,z,z);
        OfflineLandmarkProbe.Image target=image(4,2,z,a,b,z,z,c,d,z);
        OfflineLandmarkProbe.Result r=OfflineLandmarkProbe.compare(source,target,0,0,2,2,1);
        assertTrue(r.available); assertEquals(1,r.x); assertEquals(0,r.y); assertEquals(1,r.score,0.00001);
        OfflineLandmarkProbe.Image flat=image(4,2,z,z,z,z,z,z,z,z);
        assertFalse(OfflineLandmarkProbe.compare(source,flat,0,0,2,2,1).available);
        assertFalse(OfflineLandmarkProbe.compare(flat,source,0,0,2,2,1).available);
    }
    @Test public void badBoundsDimensionsTransparencyAndWorkAreRejected() {
        int[] pixels=new int[200*200]; java.util.Arrays.fill(pixels,gray(20));
        OfflineLandmarkProbe.Image a=image(200,200,pixels);
        try { OfflineLandmarkProbe.compare(a,a,40,40,140,140,20); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineLandmarkProbe.compare(a,a,-1,0,10,10,1); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineLandmarkProbe.compare(a,image(2,2,0,0,0,0),0,0,2,2,0); fail(); } catch (IllegalArgumentException expected) { }
        OfflineLandmarkProbe.Image translucent=image(2,2,0,gray(40),gray(60),gray(80));
        try { OfflineLandmarkProbe.compare(translucent,translucent,0,0,2,2,0); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void inverseAndConstantPatternsAreNotPositiveEvidence() {
        OfflineLandmarkProbe.Image a=image(2,2,gray(20),gray(40),gray(60),gray(80));
        OfflineLandmarkProbe.Image inverse=image(2,2,gray(80),gray(60),gray(40),gray(20));
        assertEquals(-1.0,OfflineLandmarkProbe.compare(a,inverse,0,0,2,2,0).score,0.00001);
    }
    @Test public void cliHandlesLocalImageInputsAndRejectsDimensionMismatch() throws Exception {
        java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("landmark-test-");
        java.nio.file.Path source=dir.resolve("来源.png"), target=dir.resolve("对照.png"),bad=dir.resolve("错误.png");
        try {
            java.awt.image.BufferedImage image=new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_RGB);
            image.setRGB(0,0,gray(20)); image.setRGB(1,0,gray(40)); image.setRGB(0,1,gray(60)); image.setRGB(1,1,gray(80));
            javax.imageio.ImageIO.write(image,"png",source.toFile()); javax.imageio.ImageIO.write(image,"png",target.toFile());
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(3,2,java.awt.image.BufferedImage.TYPE_INT_RGB),"png",bad.toFile());
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream(),err=new java.io.ByteArrayOutputStream();
            assertEquals(0,OfflineLandmarkProbe.run(new String[]{source.toString(),target.toString(),"0","0","2","2","0"},new java.io.PrintStream(out),new java.io.PrintStream(err)));
            assertTrue(out.toString("UTF-8").contains("最高相关分数=1.0000"));
            assertTrue(out.toString("UTF-8").contains("高分不证明同一地点"));
            assertEquals(2,OfflineLandmarkProbe.run(new String[]{source.toString(),bad.toString(),"0","0","2","2","0"},new java.io.PrintStream(out),new java.io.PrintStream(err)));
        } finally {
            java.nio.file.Files.deleteIfExists(source); java.nio.file.Files.deleteIfExists(target); java.nio.file.Files.deleteIfExists(bad); java.nio.file.Files.deleteIfExists(dir);
        }
    }
}
