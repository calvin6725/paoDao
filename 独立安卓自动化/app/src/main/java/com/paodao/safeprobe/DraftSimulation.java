package com.paodao.safeprobe;

/** User-stepped rehearsal. Simulated confirmations never represent real device input. */
public final class DraftSimulation {
    private final CompiledPlan plan;
    private final StepCoordinator coordinator;
    private DraftSimulation(CompiledPlan plan) { this.plan = plan; this.coordinator = new StepCoordinator(plan); }
    public static DraftSimulation create(String draft) { return new DraftSimulation(CompiledPlan.compile(draft)); }
    public String next() {
        StepCoordinator.Request request = coordinator.requestNext();
        if (request == null) return null;
        // This is a simulated acknowledgement for display only, never a gesture result.
        return coordinator.complete(request, true) ? request.action.source : null;
    }
    public void stop() { coordinator.stop("SIMULATION_STOPPED"); }
    public int position() { return coordinator.completedCount(); }
    public int size() { return plan.size(); }
    public boolean isStopped() { return coordinator.state() == StepCoordinator.State.STOPPED; }
}
