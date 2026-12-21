package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class SimulationScenarioTest {
    @Test public void syntheticScenariosMapToExpectedPriority() {
        assertEquals(SafetyDecision.Next.CONTINUE_REVIEW,SafetyDecision.choose(SimulationScenario.create(SimulationScenario.Kind.NORMAL)).next);
        assertEquals(SafetyDecision.Reason.USER_STOP,SafetyDecision.choose(SimulationScenario.create(SimulationScenario.Kind.USER_STOP)).reason);
        assertEquals(SafetyDecision.Reason.INVENTORY_UNCERTAIN,SafetyDecision.choose(SimulationScenario.create(SimulationScenario.Kind.INVENTORY_UNCERTAIN)).reason);
        assertEquals(SafetyDecision.Reason.ACTION_UNCERTAIN,SafetyDecision.choose(SimulationScenario.create(SimulationScenario.Kind.ACTION_UNCERTAIN)).reason);
        assertEquals(SafetyDecision.Next.REQUEST_EARLY_EXTRACT,SafetyDecision.choose(SimulationScenario.create(SimulationScenario.Kind.TIME_INSUFFICIENT)).next);
        assertEquals(SafetyDecision.Next.VERIFY_RESULT,SafetyDecision.choose(SimulationScenario.create(SimulationScenario.Kind.SETTLEMENT)).next);
        assertEquals(SafetyDecision.Next.SAFE_STOP,SafetyDecision.choose(SimulationScenario.create(null)).next);
    }
}
