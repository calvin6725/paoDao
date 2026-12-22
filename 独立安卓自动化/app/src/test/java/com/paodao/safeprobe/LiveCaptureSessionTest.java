package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveCaptureSessionTest {
    private List<OfflineSceneScanner.Candidate> candidates() {
        List<OfflineSceneScanner.Candidate> list=new ArrayList<>();
        list.add(new OfflineSceneScanner.Candidate("x",new int[]{0xffffffff},1,1,0,0,1,1,10000,0)); return list;
    }
    @Test public void onlyOneClaimAndCancelledSessionsCannotPublish() {
        LiveCaptureSession s=new LiveCaptureSession(); List<OfflineSceneScanner.Candidate> list=candidates();
        long token=s.create(1,1,list,10); list.clear();
        assertEquals(1,s.claim(token).candidates.size()); assertNull(s.claim(token));
        assertTrue(s.update(token,"running",11)); assertFalse(s.update(token,"old",9));
        s.stop(token,"stopped",12); assertFalse(s.valid(token)); assertFalse(s.update(token,"late",13));
        assertEquals("stopped",s.status(token).message);
        long next=s.create(1,1,candidates(),20); assertNotEquals(token,next);
        s.stop(token,"old stop",21); assertTrue(s.valid(next)); assertFalse(s.status(token).active);
    }
    @Test public void activeSessionMustBeStoppedAndConfigurationBounded() {
        LiveCaptureSession s=new LiveCaptureSession(); long token=s.create(1,1,candidates(),1);
        try { s.create(1,1,candidates(),2); fail(); } catch (IllegalStateException expected) { }
        s.stop(token,"done",3);
        try { s.create(2000,2000,candidates(),4); fail(); } catch (IllegalArgumentException expected) { }
        try { s.create(1,1,new ArrayList<>(),4); fail(); } catch (IllegalArgumentException expected) { }
    }
}
