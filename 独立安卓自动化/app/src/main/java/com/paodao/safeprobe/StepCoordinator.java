package com.paodao.safeprobe;

/** In-memory sequencing only; never sends input, waits or proves device state.
 * Not thread-safe: caller must serialize access on one thread.
 */
public final class StepCoordinator {
    public enum State { READY, IN_FLIGHT, DONE, STOPPED }
    public static final class Request {
        public final CompiledPlan.Action action;
        public final int index;
        private Request(CompiledPlan.Action action, int index) { this.action = action; this.index = index; }
    }
    private final CompiledPlan plan;
    private State state = State.READY;
    private int index;
    private Request active;
    private String reason;

    public StepCoordinator(CompiledPlan plan) {
        if (plan == null || plan.size() == 0) throw new IllegalArgumentException("Empty plan");
        this.plan = plan;
    }
    /** Request is an identity token, valid once and only for this coordinator. */
    public Request requestNext() {
        if (state != State.READY) return null;
        active = new Request(plan.action(index), index);
        state = State.IN_FLIGHT;
        return active;
    }
    /** An unconfirmed or missing result stops the session; it is never retried. */
    public boolean complete(Request request, boolean verified) {
        if (state != State.IN_FLIGHT || request == null || request != active) return false;
        active = null;
        if (!verified) { stop("UNCONFIRMED_RESULT"); return false; }
        index++;
        state = index == plan.size() ? State.DONE : State.READY;
        return true;
    }
    public void stop(String why) {
        if (state == State.DONE || state == State.STOPPED) return;
        active = null; state = State.STOPPED;
        reason = why == null || why.trim().isEmpty() ? "STOPPED" : why;
    }
    public State state() { return state; }
    public int completedCount() { return index; }
    public String stopReason() { return reason; }
}
