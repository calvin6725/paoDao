package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class ProbeGateSnapshotTest {
    @Test public void differentiatesInstanceAndGateStates() {
        assertEquals(ProbeGateSnapshot.NO_INSTANCE,ProbeGateSnapshot.observe(null));
        DispatchGate gate=new DispatchGate();
        assertEquals(ProbeGateSnapshot.READY,ProbeGateSnapshot.observe(gate));
        Object token=gate.begin(10,3000);
        assertEquals(ProbeGateSnapshot.BUSY,ProbeGateSnapshot.observe(gate));
        assertTrue(gate.finish(token,11)); assertEquals(ProbeGateSnapshot.READY,ProbeGateSnapshot.observe(gate));
        gate.lock(); assertEquals(ProbeGateSnapshot.LOCKED,ProbeGateSnapshot.observe(gate));
        assertNull(gate.begin(12,3000));
    }
    @Test public void lockedSnapshotDoesNotClaimTouchIsReleased() {
        DispatchGate gate=new DispatchGate(); Object token=gate.begin(10,3000); gate.lock();
        assertEquals(ProbeGateSnapshot.LOCKED,ProbeGateSnapshot.observe(gate));
        assertFalse(gate.finish(token,20));
        // This gate records only dispatch bookkeeping; it has no system touch information.
    }
}
