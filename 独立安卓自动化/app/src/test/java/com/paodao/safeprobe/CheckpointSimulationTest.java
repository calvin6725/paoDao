package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class CheckpointSimulationTest {
    @Test public void matchingLabelsAdvanceOnlyAfterSeparateFinish() {
        CheckpointSimulation s=new CheckpointSimulation("TAP 50 50\nWAIT 100");
        assertNotNull(s.begin("spawn","spawn","road")); assertEquals(0,s.position());
        assertNull(s.begin("spawn","spawn","road")); assertTrue(s.finish("road")); assertEquals(1,s.position());
        assertNotNull(s.begin("road","road","exit")); assertTrue(s.finish("exit"));
        assertEquals(StepCoordinator.State.DONE,s.state()); assertNull(s.begin("a","a","b"));
    }
    @Test public void unknownBeforeStopsWithoutRequestOrRetry() {
        CheckpointSimulation s=new CheckpointSimulation("WAIT 100");
        assertNull(s.begin("spawn","unknown","road")); assertEquals(StepCoordinator.State.STOPPED,s.state());
        assertNull(s.begin("spawn","spawn","road")); assertEquals(0,s.position());
    }
    @Test public void uncertainAfterStopsAndNeverAdvances() {
        CheckpointSimulation s=new CheckpointSimulation("WAIT 100");
        assertNotNull(s.begin("spawn","spawn","road")); assertFalse(s.finish(""));
        assertEquals(StepCoordinator.State.STOPPED,s.state()); assertEquals(0,s.position());
        assertFalse(s.finish("road")); assertNull(s.begin("spawn","spawn","road"));
    }
    @Test public void stopDuringStepIgnoresLateOutcome() {
        CheckpointSimulation s=new CheckpointSimulation("WAIT 100");
        assertNotNull(s.begin("a","a","b")); s.stop(); assertFalse(s.finish("b")); assertEquals(0,s.position());
        assertEquals(StepCoordinator.State.STOPPED,s.state());
    }
    @Test public void invalidLabelsNeverProceed() {
        CheckpointSimulation s=new CheckpointSimulation("WAIT 100");
        assertNull(s.begin("a","a","b\nc")); assertEquals(StepCoordinator.State.STOPPED,s.state());
    }
}
