package com.paodao.safeprobe;

import java.nio.ByteBuffer;
import org.junit.Test;
import static org.junit.Assert.*;

public class CapturePrimitivesTest {
    @Test public void fitsLargeScreenWithoutExceedingBounds() {
        CaptureDimensions d=CaptureDimensions.fit(2400,1080); assertTrue((long)d.width*d.height<=2000000); assertTrue(d.width<=4096);
        d=CaptureDimensions.fit(1280,579); assertEquals(1280,d.width); assertEquals(579,d.height);
        try { CaptureDimensions.fit(0,100); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void copiesRgbaWithPaddingAndBufferPosition() {
        byte[] bytes={99,10,20,30,1,40,50,60,2,77,77,70,80,90,3,100,110,120,4,77,77};
        ByteBuffer b=ByteBuffer.wrap(bytes); b.position(1);
        assertArrayEquals(new int[]{0xff0a141e,0xff28323c,0xff46505a,0xff646e78},CapturePixels.decode(b,2,2,4,10));
        assertEquals(1,b.position());
        b.limit(18); try { CapturePixels.decode(b,2,2,4,10); fail(); } catch (IllegalArgumentException expected) { }
        try { CapturePixels.decode(ByteBuffer.allocate(20),2,2,4,7); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void mailboxIsOneShotBoundedAndIgnoresStaleSessions() {
        CaptureInbox box=new CaptureInbox(); long first=box.begin(100);
        try { box.begin(101); fail(); } catch (IllegalArgumentException expected) { }
        box.clear(first); long next=box.begin(200);
        assertFalse(box.complete(first,1,1,new int[]{1},201)); assertTrue(box.complete(next,1,1,new int[]{2},202));
        assertNull(box.take(first,203)); assertEquals(2,box.take(next,203).pixels[0]); assertNull(box.take(next,204));
        long third=box.begin(300); assertTrue(box.complete(third,1,1,new int[]{3},301));
        assertNull(box.take(third,60301)); assertEquals(CaptureInbox.State.IDLE,box.status(third,60301).state);
    }
    @Test public void failuresAndExpiredCaptureCannotPublish() {
        CaptureInbox box=new CaptureInbox(); long id=box.begin(100);
        assertFalse(box.complete(id,1,1,new int[]{1},15101)); box.fail(id,"失败");
        assertEquals(CaptureInbox.State.ERROR,box.status(id,15102).state); assertNull(box.take(id,15102));
        assertFalse(box.complete(id,1,1,new int[]{1},15103));
    }
    @Test public void oldExpiryCannotClearNewSession() {
        CaptureInbox box=new CaptureInbox(); long old=box.begin(10);
        assertTrue(box.complete(old,1,1,new int[]{1},11)); assertNotNull(box.take(old,12));
        long next=box.begin(20); assertTrue(box.complete(next,1,1,new int[]{2},21));
        box.expire(old); assertEquals(CaptureInbox.State.READY,box.status(next,22).state);
        assertEquals(2,box.take(next,23).pixels[0]);
    }
    @Test public void separatelyCapturedFramesCanBeUsedForManualStaticPatchComparison() {
        int a=0xff202020,b=0xff505050,c=0xff808080,d=0xffe0e0e0;
        int[] source={a,b,0xff000000,c,d,0xff000000};
        CaptureInbox box=new CaptureInbox(); long first=box.begin(100);
        assertTrue(box.complete(first,3,2,source,110)); CaptureInbox.Frame frame=box.take(first,111); assertNotNull(frame);
        int[] pixels={frame.pixels[0],frame.pixels[1],frame.pixels[3],frame.pixels[4]};
        LandmarkPatch patch=new LandmarkPatch(pixels,2,2,frame.width,frame.height,0,0,OfflineAuditSession.fingerprint(frame.pixels,frame.width,frame.height));
        long second=box.begin(120); int[] target=source.clone(); target[2]=0xffffffff;
        assertTrue(box.complete(second,3,2,target,130)); CaptureInbox.Frame comparison=box.take(second,131); assertNotNull(comparison);
        LandmarkCorrelation.Result r=patch.compare(comparison.pixels,comparison.width,comparison.height,0);
        assertTrue(r.available); assertEquals(1.0,r.score,0.000001);
        // Identical patch in another frame is not proof of independent scene identity or permission to act.
        assertNull(box.take(second,132));
    }
}
