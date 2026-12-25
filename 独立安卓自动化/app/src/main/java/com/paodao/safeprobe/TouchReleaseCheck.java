package com.paodao.safeprobe;

/** Pure diagnostic combination of three independent views: system gesture callback,
 * this app's View event counters, and a monotonic deadline. It never cancels a gesture or proves
 * system-wide touch state; any incomplete, cancelled, stale or inconsistent evidence fails closed. */
public final class TouchReleaseCheck {
    public enum Result { COMPLETE_OBSERVED, CANCELLED, TIMEOUT, INCOMPLETE, CALLBACK_UNAVAILABLE, INVALID }
    private enum Callback { NONE, COMPLETED, CANCELLED }
    private final TouchObservation baseline;
    private final long dispatchedAt,deadline;
    private Callback callback=Callback.NONE;
    private boolean finished;
    private Result result;
    private TouchReleaseCheck(TouchObservation baseline,long dispatchedAt,long deadline) {
        this.baseline=baseline; this.dispatchedAt=dispatchedAt; this.deadline=deadline;
    }
    /** Returns null when no baseline was captured or the bounded interval is invalid. */
    public static TouchReleaseCheck begin(TouchObservation baseline,long dispatchedAt,long timeoutMs) {
        if (baseline==null || dispatchedAt<0 || timeoutMs<1 || timeoutMs>30000 || dispatchedAt>Long.MAX_VALUE-timeoutMs) return null;
        return new TouchReleaseCheck(baseline,dispatchedAt,dispatchedAt+timeoutMs);
    }
    /** Records the callback and evaluates current evidence. Returns null while waiting for the page event. */
    public Result callback(boolean systemCompleted,TouchLedger ledger,long now) {
        if (finished) return result;
        if (ledger==null || now<dispatchedAt) return finish(Result.INVALID);
        if (now>=deadline) return finish(expire(ledger));
        callback=systemCompleted ? Callback.COMPLETED : Callback.CANCELLED;
        if (!systemCompleted) return finish(Result.CANCELLED);
        return evaluate(ledger);
    }
    /** Records one of the View event counters; returns null until both evidence sources are available. */
    public Result observe(TouchLedger ledger,long now) {
        if (finished) return result;
        if (ledger==null || now<dispatchedAt) return finish(Result.INVALID);
        if (now>=deadline) return finish(expire(ledger));
        return evaluate(ledger);
    }
    /** A host watchdog finalizes an unfinished check; later callbacks cannot change its outcome. */
    public Result timeout(long now) {
        return timeout(null,now);
    }
    /** Same as timeout(now), with optional final View evidence available to the host watchdog. */
    public Result timeout(TouchLedger ledger,long now) {
        if (finished) return result;
        if (now<dispatchedAt || now<deadline) return finish(Result.INVALID);
        return finish(expire(ledger));
    }
    private Result evaluate(TouchLedger ledger) {
        TouchObservation.Result observed=baseline.compare(ledger);
        if (observed==TouchObservation.Result.CANCELLED_OR_AMBIGUOUS) return finish(Result.CANCELLED);
        if (callback==Callback.COMPLETED && observed==TouchObservation.Result.OBSERVED_PAIR) return finish(Result.COMPLETE_OBSERVED);
        return null;
    }
    /** The caller may not have retained the ledger at the deadline; state this is unknown, not success. */
    private Result expire(TouchLedger ledger) {
        if (callback==Callback.CANCELLED)
            return Result.CANCELLED;
        if (ledger==null)
            return callback==Callback.COMPLETED ? Result.INCOMPLETE : Result.TIMEOUT;
        TouchObservation.Result observed=baseline.compare(ledger);
        if (observed==TouchObservation.Result.CANCELLED_OR_AMBIGUOUS)
            return Result.CANCELLED;
        if (callback==Callback.NONE)
            return Result.CALLBACK_UNAVAILABLE;
        if (callback==Callback.COMPLETED) return Result.INCOMPLETE;
        return Result.TIMEOUT;
    }
    private Result finish(Result outcome) { result=outcome; finished=true; return result; }
    public boolean finished() { return finished; }
    public Result result() { return result; }
}
