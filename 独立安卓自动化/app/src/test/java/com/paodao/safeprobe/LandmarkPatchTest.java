package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class LandmarkPatchTest {
    private int gray(int value) { return 0xff000000 | value<<16 | value<<8 | value; }
    @Test public void originalPixelsAreRejectedAndSeparateFrameReturnsOnlyNumericData() {
        int[] source={gray(20),gray(30),gray(40),gray(50),gray(0),gray(0)};
        int[] crop={source[0],source[1],source[3],source[4]};
        LandmarkPatch patch=new LandmarkPatch(crop,2,2,3,2,0,0,OfflineAuditSession.fingerprint(source,3,2));
        try { patch.compare(source,3,2,0); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("来源")); }
        int[] target=source.clone(); target[2]=gray(80);
        LandmarkCorrelation.Result r=patch.compare(target,3,2,0);
        assertTrue(r.available); assertEquals(1,r.score,0.000001);
        crop[0]=gray(255); assertEquals(1,patch.compare(target,3,2,0).score,0.000001); // snapshot
        try { patch.compare(target,2,3,0); fail(); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("尺寸")); }
    }
    @Test public void flatPatchReturnsUnavailableAndInvalidOriginsFail() {
        int[] source={gray(20),gray(20),gray(20),gray(20),gray(0),gray(0)};
        int[] crop={gray(20),gray(20),gray(20),gray(20)};
        LandmarkPatch p=new LandmarkPatch(crop,2,2,3,2,0,0,OfflineAuditSession.fingerprint(source,3,2));
        int[] target=source.clone(); target[2]=gray(30);
        assertFalse(p.compare(target,3,2,0).available);
        try { new LandmarkPatch(crop,2,2,3,2,Integer.MAX_VALUE,0,OfflineAuditSession.fingerprint(source,3,2)); fail(); }
        catch (IllegalArgumentException expected) { }
        try { new LandmarkPatch(crop,2,2,3,2,0,0,null); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void croppedAndFullFrameMethodsProduceTheSameResults() {
        int[] source={gray(1),gray(50),gray(100),gray(70),gray(10),gray(150),gray(200),gray(50),gray(30),gray(70),gray(90),gray(100)};
        int[] target={gray(5),gray(60),gray(110),gray(80),gray(20),gray(160),gray(210),gray(60),gray(40),gray(80),gray(100),gray(110)};
        int[] crop={source[1],source[2],source[5],source[6]};
        LandmarkPatch p=new LandmarkPatch(crop,2,2,4,3,1,0,OfflineAuditSession.fingerprint(source,4,3));
        LandmarkCorrelation.Result direct=LandmarkCorrelation.compare(new LandmarkCorrelation.Image(4,3,source),new LandmarkCorrelation.Image(4,3,target),1,0,3,2,1);
        LandmarkCorrelation.Result viaPatch=p.compare(target,4,3,1);
        assertEquals(direct.available,viaPatch.available); assertEquals(direct.score,viaPatch.score,0.000001);
        assertEquals(direct.x,viaPatch.x); assertEquals(direct.y,viaPatch.y); assertEquals(direct.positions,viaPatch.positions);
    }
}
