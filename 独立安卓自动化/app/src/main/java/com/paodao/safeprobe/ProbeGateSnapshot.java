package com.paodao.safeprobe;

/** A momentary in-process diagnostic, not system input or service health evidence. */
public enum ProbeGateSnapshot {
    NO_INSTANCE, LOCKED, BUSY, READY;
    /** Call on the service's main thread. A null gate means no current service instance. */
    public static ProbeGateSnapshot observe(DispatchGate gate) {
        if (gate==null) return NO_INSTANCE;
        if (gate.locked()) return LOCKED;
        if (gate.busy()) return BUSY;
        return READY;
    }
}
