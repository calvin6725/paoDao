package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class DraftSimulationTest {
    @Test public void stepsAreManualAndOrdered() {
        DraftSimulation s = DraftSimulation.create("TAP 5 6\n\nWAIT 100\nSWIPE 1 2 3 4 500");
        assertEquals(3, s.size()); assertEquals(0, s.position());
        assertEquals("TAP 5 6", s.next()); assertEquals("WAIT 100", s.next());
        assertEquals("SWIPE 1 2 3 4 500", s.next()); assertNull(s.next());
    }
    @Test public void stopIsLatched() {
        DraftSimulation s = DraftSimulation.create("TAP 5 6\nWAIT 100");
        s.stop(); assertTrue(s.isStopped()); assertNull(s.next()); assertEquals(0, s.position());
        s.stop(); assertNull(s.next());
    }
    @Test(expected = IllegalArgumentException.class) public void invalidDraftRejected() {
        DraftSimulation.create("TAP 200 5");
    }
    @Test public void newSimulationStartsFromBeginning() {
        DraftSimulation s = DraftSimulation.create("WAIT 100"); s.next(); s.stop();
        assertEquals("WAIT 100", DraftSimulation.create("WAIT 100").next());
    }
}
