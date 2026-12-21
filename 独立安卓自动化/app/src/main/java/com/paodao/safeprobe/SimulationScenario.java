package com.paodao.safeprobe;

/** Fixed synthetic test scenarios, never observations of a real device or game. */
public final class SimulationScenario {
    public enum Kind { NORMAL, USER_STOP, CONTROL_LOST, DISCONNECTED, INVENTORY_UNCERTAIN, ACTION_UNCERTAIN, TIME_UNKNOWN, TIME_INSUFFICIENT, SETTLEMENT }
    private SimulationScenario() { }
    public static SafetyDecision.Observation create(Kind kind) {
        if (kind == null) return null;
        return new SafetyDecision.Observation(kind==Kind.USER_STOP,true,kind!=Kind.CONTROL_LOST,kind==Kind.DISCONNECTED,
                kind==Kind.SETTLEMENT,kind!=Kind.ACTION_UNCERTAIN,
                kind==Kind.INVENTORY_UNCERTAIN ? SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE : SafetyDecision.Inventory.NONE,
                kind==Kind.TIME_UNKNOWN ? SafetyDecision.TimeBudget.UNKNOWN : kind==Kind.TIME_INSUFFICIENT ? SafetyDecision.TimeBudget.INSUFFICIENT : SafetyDecision.TimeBudget.SUFFICIENT,
                true,true,true);
    }
}
