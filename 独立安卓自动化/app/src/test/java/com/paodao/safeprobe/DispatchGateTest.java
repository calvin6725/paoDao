package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class DispatchGateTest {
    @Test public void onlyOnePendingOperation() {
        DispatchGate gate=new DispatchGate(); Object first=gate.begin(10,3000);
        assertNotNull(first); assertTrue(gate.busy()); assertNull(gate.begin(11,3000));
        assertTrue(gate.finish(first,12)); assertFalse(gate.busy()); assertNotNull(gate.begin(13,3000));
    }
    @Test public void staleCompletionOrTimeoutCannotAffectNewOperation() {
        DispatchGate gate=new DispatchGate(); Object first=gate.begin(10,3000);
        assertTrue(gate.finish(first,11)); Object second=gate.begin(12,3000);
        assertFalse(gate.finish(first,13)); assertFalse(gate.timeout(first)); assertTrue(gate.busy());
        assertTrue(gate.finish(second,14)); assertFalse(gate.finish(second,15));
    }
    @Test public void lockBlocksLateResultAndFutureOperations() {
        DispatchGate gate=new DispatchGate(); Object token=gate.begin(10,3000); gate.lock();
        assertTrue(gate.locked()); assertFalse(gate.finish(token,11)); assertNull(gate.begin(12,3000));
    }
    @Test public void nullCannotFinishOrTimeout() {
        DispatchGate gate=new DispatchGate(); assertFalse(gate.finish(null,10)); assertFalse(gate.timeout(null));
        Object token=gate.begin(10,3000); assertFalse(gate.finish(null,11)); assertTrue(gate.finish(token,12));
    }
    @Test public void timeoutLocksPermanentlyAndRejectsLateCallback() {
        DispatchGate gate=new DispatchGate(); Object token=gate.begin(10,3000);
        assertTrue(gate.timeout(token)); assertTrue(gate.locked()); assertFalse(gate.finish(token,11)); assertNull(gate.begin(12,3000));
    }
    @Test public void callbackAtOrAfterDeadlineAndBadClockFailClosed() {
        DispatchGate gate=new DispatchGate(); Object token=gate.begin(10,3000);
        assertFalse(gate.finish(token,3010)); assertTrue(gate.locked());
        gate=new DispatchGate(); token=gate.begin(10,3000); assertFalse(gate.finish(token,9)); assertTrue(gate.locked());
        gate=new DispatchGate(); token=gate.begin(10,3000); assertTrue(gate.finish(token,3009));
        assertNull(gate.begin(3008,3000)); assertTrue(gate.locked());
    }
    @Test public void invalidDeadlineNeverOpensGate() {
        DispatchGate gate=new DispatchGate(); assertNull(gate.begin(Long.MAX_VALUE,3000)); assertTrue(gate.locked());
        gate=new DispatchGate(); assertNull(gate.begin(0,0)); assertTrue(gate.locked());
    }
    @Test public void lockedActiveTokenCanReportFinalCallbackWithoutReopeningDispatch() {
        DispatchGate gate=new DispatchGate(); Object token=gate.begin(10,3000); gate.lock();
        assertTrue(gate.locked()); assertNull(gate.begin(12,3000));
        assertTrue(gate.finishAfterLock(token,100)); assertTrue(gate.locked());
        assertNull(gate.begin(101,3000)); assertFalse(gate.finishAfterLock(token,102));
        DispatchGate expired=new DispatchGate(); Object stale=expired.begin(10,3000); expired.lock();
        assertFalse(expired.finishAfterLock(stale,3010)); assertTrue(expired.locked());
    }
}
