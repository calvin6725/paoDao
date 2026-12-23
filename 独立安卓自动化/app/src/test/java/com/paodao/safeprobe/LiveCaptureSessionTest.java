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
        assertTrue(s.serviceCleanupFinished(token));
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
    @Test public void stoppedWarningCannotAlterActiveOrNewerSession() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=s.create(1,1,candidates(),10);
        assertFalse(s.annotateStopped(id,"warning",11));
        s.stop(id,"requested",12); assertFalse(s.annotateStopped(id,"old",11));
        assertTrue(s.annotateStopped(id,"delivery failed",13)); assertEquals("delivery failed",s.status(id).message);
        long next=s.create(1,1,candidates(),14); assertFalse(s.annotateStopped(id,"late",15));
        assertTrue(s.status(next).active); assertNotEquals("late",s.status(next).message);
    }

    @Test public void claimedSessionBlocksNewSessionUntilCleanupCompletes() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=s.create(1,1,candidates(),1);
        assertNotNull(s.claim(id)); assertFalse(s.serviceCleanupFinished(id));
        s.stop(id,"requested",2); assertFalse(s.serviceCleanupFinished(id+1));
        try { s.create(1,1,candidates(),3); fail(); } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("尚在结束"));
        }
        assertTrue(s.serviceCleanupFinished(id)); assertFalse(s.serviceCleanupFinished(id));
        long next=s.create(1,1,candidates(),4); assertNotNull(s.claim(next));
        assertFalse(s.serviceCleanupFinished(id)); s.stop(next,"stopped",5);
        try { s.create(1,1,candidates(),6); fail(); } catch (IllegalStateException expected) { }
        assertTrue(s.serviceCleanupFinished(next)); assertTrue(s.create(1,1,candidates(),7)>next);
    }
    @Test public void unclaimedCancelledSessionDoesNotWaitForServiceCleanup() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=s.create(1,1,candidates(),1);
        s.stop(id,"cancelled",2); assertFalse(s.serviceCleanupFinished(id));
        assertTrue(s.create(1,1,candidates(),3)>id);
    }

    @Test public void overlappingOldServiceRejectsOnlyTheCurrentUnclaimedNewRequest() {
        LiveCaptureSession s=new LiveCaptureSession(); long old=s.create(1,1,candidates(),1);
        s.stop(old,"cancelled",2); long next=s.create(1,1,candidates(),3);
        assertFalse(s.rejectOverlappingStart(old,old,4)); assertTrue(s.valid(next));
        assertFalse(s.rejectOverlappingStart(next,next,4)); assertTrue(s.valid(next));
        assertTrue(s.rejectOverlappingStart(old,next,5)); assertFalse(s.valid(next));
        assertTrue(s.status(next).message.contains("本次未开始"));
        assertFalse(s.rejectOverlappingStart(old,next,6));
        long third=s.create(1,1,candidates(),7); assertNotNull(s.claim(third));
        assertFalse(s.rejectOverlappingStart(old,third,8)); assertTrue(s.valid(third));
    }

    @Test public void distinctSequenceOriginsIsolateRecreatedSessionTokens() {
        LiveCaptureSession oldProcess=new LiveCaptureSession(100);
        long old=oldProcess.create(1,1,candidates(),1);
        LiveCaptureSession newProcess=new LiveCaptureSession(200);
        long current=newProcess.create(1,1,candidates(),2);
        assertNotEquals(old,current); newProcess.stop(old,"stale",3);
        assertTrue(newProcess.valid(current)); assertNull(newProcess.claim(old));
        assertNotNull(newProcess.claim(current));
        assertFalse(newProcess.rejectOverlappingStart(current,old,4)); assertTrue(newProcess.valid(current));
    }
    @Test public void sequenceOriginChecksAndExhaustionFailClosed() {
        try { new LiveCaptureSession(-1); fail(); } catch (IllegalArgumentException expected) { }
        try { new LiveCaptureSession(Long.MAX_VALUE); fail(); } catch (IllegalArgumentException expected) { }
        LiveCaptureSession s=new LiveCaptureSession(Long.MAX_VALUE-1);
        long token=s.create(1,1,candidates(),1); assertEquals(Long.MAX_VALUE,token);
        s.stop(token,"done",2);
        try { s.create(1,1,candidates(),3); fail(); } catch (IllegalStateException expected) { }
    }

}
