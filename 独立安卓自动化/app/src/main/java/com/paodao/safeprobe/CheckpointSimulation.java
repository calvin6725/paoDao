package com.paodao.safeprobe;

/** Manual, in-memory rehearsal only. Inputs are fictional labels, not observations or authorization. */
public final class CheckpointSimulation {
    private final CompiledPlan plan;
    private final StepCoordinator coordinator;
    private StepCoordinator.Request pending;
    private String expectedAfter;
    public CheckpointSimulation(String draft) {
        plan=CompiledPlan.compile(draft); coordinator=new StepCoordinator(plan);
    }
    private static boolean valid(String s) {
        if (s == null || s.isEmpty() || s.length() > 64 || !s.equals(s.trim())) return false;
        for (int i=0;i<s.length();i++) if (Character.isISOControl(s.charAt(i))) return false;
        return true;
    }
    /** Simulated input only. Unknown or unexpected before-state permanently stops this instance. */
    public String begin(String expectedBefore,String observedBefore,String expectedAfter) {
        if (coordinator.state() != StepCoordinator.State.READY) return null;
        if (!valid(expectedBefore) || !valid(observedBefore) || !valid(expectedAfter) || !expectedBefore.equals(observedBefore)) {
            coordinator.stop("BEFORE_STATE_UNCERTAIN"); return null;
        }
        pending=coordinator.requestNext();
        if (pending == null) return null;
        this.expectedAfter=expectedAfter;
        return pending.action.source;
    }
    /** Merely rehearses a successful observation; never proves an action took place. */
    public boolean finish(String observedAfter) {
        if (pending == null || coordinator.state() != StepCoordinator.State.IN_FLIGHT) return false;
        StepCoordinator.Request request=pending; pending=null;
        boolean matched=valid(observedAfter) && observedAfter.equals(expectedAfter);
        expectedAfter=null;
        return coordinator.complete(request,matched);
    }
    public void stop() { pending=null; expectedAfter=null; coordinator.stop("SIMULATION_STOPPED"); }
    public StepCoordinator.State state() { return coordinator.state(); }
    public int position() { return coordinator.completedCount(); }
    public int size() { return plan.size(); }
    public String stopReason() { return coordinator.stopReason(); }
}
