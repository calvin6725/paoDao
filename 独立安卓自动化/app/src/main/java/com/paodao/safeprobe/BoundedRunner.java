package com.paodao.safeprobe;

/** Main-thread-only action lifecycle, no Android APIs or scheduling.
 * Caller owns the clock, dispatch and observation; true results require independent verification.
 * Stop/timeout prevents later progression but cannot cancel a physical gesture.
 */
public final class BoundedRunner {
    public static final class Pending {
        public final CompiledPlan.Action action;
        public final int index;
        private final StepCoordinator.Request request;
        private final long deadline;
        private Pending(StepCoordinator.Request request, long deadline) {
            this.request = request; this.action = request.action; this.index = request.index; this.deadline = deadline;
        }
    }
    private final StepCoordinator coordinator;
    private final long timeoutMs;
    private long lastTime = -1;
    private Pending pending;

    public BoundedRunner(CompiledPlan plan, long timeoutMs) {
        if (timeoutMs < 1 || timeoutMs > 30000) throw new IllegalArgumentException("Invalid timeout");
        coordinator = new StepCoordinator(plan); this.timeoutMs = timeoutMs;
    }
    private boolean acceptTime(long now) {
        if (now < 0 || now < lastTime) { stop("INVALID_CLOCK"); return false; }
        lastTime = now; return true;
    }
    /** Returns at most one new request, and only in response to an explicit call. */
    public Pending begin(long now) {
        if (!acceptTime(now)) return null;
        if (pending != null && now >= pending.deadline) { stop("TIMEOUT"); return null; }
        if (now > Long.MAX_VALUE - timeoutMs) { stop("INVALID_CLOCK"); return null; }
        StepCoordinator.Request request = coordinator.requestNext();
        if (request == null) return null;
        pending = new Pending(request, now + timeoutMs);
        return pending;
    }
    /** Caller must supply observed verification; a platform callback alone is not enough. */
    public boolean complete(Pending result, boolean verified, long now) {
        if (!acceptTime(now)) return false;
        if (pending != null && now >= pending.deadline) { stop("TIMEOUT"); return false; }
        if (result == null || result != pending) return false;
        pending = null;
        return coordinator.complete(result.request, verified);
    }
    /** Must be called by host while waiting; there is no background timer here. */
    public void checkTimeout(long now) {
        if (!acceptTime(now)) return;
        if (pending != null && now >= pending.deadline) stop("TIMEOUT");
    }
    public void stop(String reason) { pending = null; coordinator.stop(reason); }
    public StepCoordinator.State state() { return coordinator.state(); }
    public int completedCount() { return coordinator.completedCount(); }
    public String stopReason() { return coordinator.stopReason(); }
}
