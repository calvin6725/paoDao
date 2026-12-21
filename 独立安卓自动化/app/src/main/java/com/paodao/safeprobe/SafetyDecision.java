package com.paodao.safeprobe;

/** Port of controller_sandbox/arbiter.js: offline advice only, not a physical stop or execution grant. */
public final class SafetyDecision {
    public enum Inventory { NONE, SKIPPED_NO_CHANGE, VERIFIED_CHANGE, UNCERTAIN_AFTER_CHANGE }
    public enum TimeBudget { SUFFICIENT, INSUFFICIENT, UNKNOWN }
    public enum Next { SAFE_STOP, VERIFY_RESULT, REQUEST_EARLY_EXTRACT, CONTINUE_REVIEW }
    public enum Reason { INVALID_OBSERVATION, USER_STOP, SAFETY_OR_CONTROL_LOST, DEAD_OR_DISCONNECTED,
        INVENTORY_UNCERTAIN, ACTION_UNCERTAIN, INCOMPLETE_OBSERVATION, SETTLEMENT_VISIBLE, TIME_UNKNOWN,
        NO_VERIFIED_EXIT, TIME_INSUFFICIENT, NO_PRIORITY_INTERRUPT }
    /** Null booleans and enums mean unknown; the immutable structure does not prove observation validity. */
    public static final class Observation {
        public final Boolean userStop,safetyOk,controlOk,deadOrDisconnected,settlementVisible,actionResultKnown,touchIdle,anchorVerified,exitAvailable;
        public final Inventory inventory;
        public final TimeBudget timeBudget;
        public Observation(Boolean userStop,Boolean safetyOk,Boolean controlOk,Boolean deadOrDisconnected,
                Boolean settlementVisible,Boolean actionResultKnown,Inventory inventory,TimeBudget timeBudget,
                Boolean touchIdle,Boolean anchorVerified,Boolean exitAvailable) {
            this.userStop=userStop; this.safetyOk=safetyOk; this.controlOk=controlOk; this.deadOrDisconnected=deadOrDisconnected;
            this.settlementVisible=settlementVisible; this.actionResultKnown=actionResultKnown; this.inventory=inventory;
            this.timeBudget=timeBudget; this.touchIdle=touchIdle; this.anchorVerified=anchorVerified; this.exitAvailable=exitAvailable;
        }
    }
    public static final class Result {
        public final Next next; public final Reason reason;
        private Result(Next next,Reason reason) { this.next=next; this.reason=reason; }
    }
    private SafetyDecision() { }
    private static Result result(Next next,Reason reason) { return new Result(next,reason); }
    public static Result choose(Observation o) {
        if (o==null) return result(Next.SAFE_STOP,Reason.INVALID_OBSERVATION);
        // Priority stop signals win even when other fields are absent or contradictory.
        if (Boolean.TRUE.equals(o.userStop)) return result(Next.SAFE_STOP,Reason.USER_STOP);
        if (Boolean.FALSE.equals(o.safetyOk) || Boolean.FALSE.equals(o.controlOk)) return result(Next.SAFE_STOP,Reason.SAFETY_OR_CONTROL_LOST);
        if (Boolean.TRUE.equals(o.deadOrDisconnected)) return result(Next.SAFE_STOP,Reason.DEAD_OR_DISCONNECTED);
        if (o.inventory==Inventory.UNCERTAIN_AFTER_CHANGE) return result(Next.SAFE_STOP,Reason.INVENTORY_UNCERTAIN);
        if (Boolean.FALSE.equals(o.actionResultKnown)) return result(Next.SAFE_STOP,Reason.ACTION_UNCERTAIN);
        if (o.userStop==null || o.safetyOk==null || o.controlOk==null || o.deadOrDisconnected==null ||
                o.settlementVisible==null || o.actionResultKnown==null || o.inventory==null || o.timeBudget==null ||
                o.touchIdle==null || o.anchorVerified==null || o.exitAvailable==null)
            return result(Next.SAFE_STOP,Reason.INCOMPLETE_OBSERVATION);
        if (o.settlementVisible) return result(Next.VERIFY_RESULT,Reason.SETTLEMENT_VISIBLE);
        if (o.timeBudget==TimeBudget.UNKNOWN) return result(Next.SAFE_STOP,Reason.TIME_UNKNOWN);
        if (o.timeBudget==TimeBudget.INSUFFICIENT) {
            if (!o.touchIdle || !o.anchorVerified || !o.exitAvailable) return result(Next.SAFE_STOP,Reason.NO_VERIFIED_EXIT);
            return result(Next.REQUEST_EARLY_EXTRACT,Reason.TIME_INSUFFICIENT);
        }
        return result(Next.CONTINUE_REVIEW,Reason.NO_PRIORITY_INTERRUPT);
    }
}
