package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class DispatchGateTest {
    @Test public void onlyOnePendingOperation() {
        DispatchGate gate = new DispatchGate(); Object first = gate.begin();
        assertNotNull(first); assertTrue(gate.busy()); assertNull(gate.begin());
        assertTrue(gate.finish(first)); assertFalse(gate.busy()); assertNotNull(gate.begin());
    }
    @Test public void lateOrDuplicateCompletionCannotFinishNewOperation() {
        DispatchGate gate = new DispatchGate(); Object first = gate.begin();
        assertTrue(gate.finish(first)); Object second = gate.begin();
        assertFalse(gate.finish(first)); assertTrue(gate.busy()); assertTrue(gate.finish(second));
        assertFalse(gate.finish(second));
    }
    @Test public void lockBlocksLateResultAndFutureOperations() {
        DispatchGate gate = new DispatchGate(); Object token = gate.begin(); gate.lock();
        assertTrue(gate.locked()); assertFalse(gate.finish(token)); assertNull(gate.begin());
    }
    @Test public void nullCannotFinish() {
        DispatchGate gate = new DispatchGate(); assertFalse(gate.finish(null));
        Object token = gate.begin(); assertFalse(gate.finish(null)); assertTrue(gate.finish(token));
    }
}
