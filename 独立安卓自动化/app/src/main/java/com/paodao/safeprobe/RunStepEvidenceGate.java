package com.paodao.safeprobe;

/** Single-step verification protocol, not an executor or emergency stop.
 * Inputs must come from independently validated adapters; it cannot authenticate evidence or release touches.
 * Not thread-safe. Timeout must be polled by the caller; no timers or device APIs are used. */
public final class RunStepEvidenceGate {
    public enum Kind { MOVE, SEARCH, PICKUP, EXIT }
    public enum State { READY, WAIT_SUBMISSION, WAIT_CALLBACK, WAIT_EVIDENCE, COMPLETE, STOPPED }
    public enum Evidence { MOVE_ANCHOR, SEARCH_EMPTY, SEARCH_FOUND, PICKUP_VERIFIED, EXIT_PROGRESS, EXIT_SETTLED, UNKNOWN }
    public static final class Ticket { private Ticket() { } }
    private final Kind kind; private final String expectedBefore,expectedAfter; private final long timeoutMs;
    private State state=State.READY; private Ticket active; private long beforeFrame=-1,lastFrame=-1,lastCaptured=-1,lastTime=-1,deadline=-1,callbackTime=-1;
    private String reason; private Evidence outcome;
    public RunStepEvidenceGate(Kind kind,String expectedBefore,String expectedAfter,long timeoutMs) {
        if (kind==null || !valid(expectedBefore) || !valid(expectedAfter) || timeoutMs<1 || timeoutMs>30000)
            throw new IllegalArgumentException("步骤或检查点无效");
        this.kind=kind; this.expectedBefore=expectedBefore; this.expectedAfter=expectedAfter; this.timeoutMs=timeoutMs;
    }
    private static boolean valid(String s) {
        if (s==null || s.isEmpty() || s.length()>64 || !s.equals(s.trim())) return false;
        for (int i=0;i<s.length();i++) if (Character.isISOControl(s.charAt(i))) return false;
        return true;
    }
    public State state() { return state; }
    public String reason() { return reason; }
    public Evidence outcome() { return outcome; }
    private void halt(String why) { if (state!=State.COMPLETE && state!=State.STOPPED) { state=State.STOPPED; active=null; reason=why; } }
    public void stop() { halt("USER_STOP"); }
    private boolean checkTime(long now) {
        if (now<0 || now<lastTime || (deadline>=0 && now>=deadline)) { halt("TIME_INVALID_OR_EXPIRED"); return false; }
        lastTime=now; return true;
    }
    private boolean safe(SafetyDecision.Observation observation,boolean allowSettlement) {
        SafetyDecision.Result result=SafetyDecision.choose(observation);
        if (result.next==SafetyDecision.Next.CONTINUE_REVIEW || (allowSettlement && result.next==SafetyDecision.Next.VERIFY_RESULT)) return true;
        halt(result.reason.name()); return false;
    }
    private static boolean fresh(SceneStability.Result frame,long now) {
        return frame!=null && frame.state==SceneStability.State.STABLE && frame.scene!=null &&
                frame.frameId>=0 && frame.firstCapturedMs>=0 && frame.capturedMs>=frame.firstCapturedMs &&
                now>=frame.capturedMs && now-frame.capturedMs<=1000;
    }
    /** Returns a unique ticket for one candidate step; it does not dispatch anything. */
    public Ticket request(SceneStability.Result before,long now,SafetyDecision.Observation observation) {
        if (state!=State.READY) return null;
        if (!checkTime(now) || !safe(observation,false)) return null;
        // A pickup must begin with a cleared no-change baseline; otherwise a previously reported
        // VERIFIED_CHANGE could be mistaken for evidence of this pickup. This is not provenance proof.
        if (kind==Kind.PICKUP && observation.inventory!=SafetyDecision.Inventory.NONE &&
                observation.inventory!=SafetyDecision.Inventory.SKIPPED_NO_CHANGE) {
            halt("PICKUP_BASELINE_NOT_CLEAR"); return null;
        }
        if (!Boolean.TRUE.equals(observation.touchIdle) || !Boolean.TRUE.equals(observation.anchorVerified) ||
                (kind==Kind.EXIT && !Boolean.TRUE.equals(observation.exitAvailable)) ||
                !fresh(before,now) || !expectedBefore.equals(before.scene) || now>Long.MAX_VALUE-timeoutMs) {
            halt("BEFORE_UNCERTAIN"); return null;
        }
        beforeFrame=before.frameId; lastFrame=before.frameId; lastCaptured=before.capturedMs; deadline=now+timeoutMs;
        active=new Ticket(); state=State.WAIT_SUBMISSION; return active;
    }
    /** Records only whether an external adapter accepted the request; no real adapter is wired here. */
    public boolean submitted(Ticket ticket,boolean accepted,long now) {
        if (ticket==null || ticket!=active || state!=State.WAIT_SUBMISSION) return false;
        if (!checkTime(now)) return false;
        if (!accepted) { halt("SUBMISSION_REJECTED"); return false; }
        state=State.WAIT_CALLBACK; return true;
    }
    /** Completion callback is not evidence of a game state or a physically released touch. */
    public boolean callback(Ticket ticket,boolean completed,long now) {
        if (ticket==null || ticket!=active || state!=State.WAIT_CALLBACK) return false;
        if (!checkTime(now)) return false;
        if (!completed) { halt("CALLBACK_CANCELLED"); return false; }
        callbackTime=now; state=State.WAIT_EVIDENCE; return true;
    }
    /** A later fresh stable sequence and independently supplied evidence are required; no action is performed.
     * The source must start a new stability streak after callback; settlement must also start after the
     * latest accepted exit-progress frame. Supplied labels and frame provenance are not authenticated. */
    public boolean verify(Ticket ticket,SceneStability.Result after,Evidence evidence,long now,SafetyDecision.Observation observation) {
        if (ticket==null || ticket!=active || state!=State.WAIT_EVIDENCE) return false;
        if (!checkTime(now) || !safe(observation,kind==Kind.EXIT && evidence==Evidence.EXIT_SETTLED)) return false;
        String expectedScene=(kind==Kind.EXIT && evidence==Evidence.EXIT_PROGRESS) ? expectedBefore : expectedAfter;
        if (!Boolean.TRUE.equals(observation.touchIdle) || !Boolean.TRUE.equals(observation.anchorVerified) ||
                !fresh(after,now) || after.frameId<=lastFrame || after.frameId<=beforeFrame || after.capturedMs<=lastCaptured || after.firstCapturedMs<=callbackTime ||
                (kind==Kind.EXIT && evidence==Evidence.EXIT_SETTLED && after.firstCapturedMs<=lastCaptured) ||
                !expectedScene.equals(after.scene) || evidence==null || evidence==Evidence.UNKNOWN) {
            halt("AFTER_UNCERTAIN"); return false;
        }
        lastFrame=after.frameId; lastCaptured=after.capturedMs;
        if (kind==Kind.EXIT && evidence==Evidence.EXIT_PROGRESS) return false; // countdown is not settlement
        boolean matches=(kind==Kind.MOVE && evidence==Evidence.MOVE_ANCHOR) ||
                (kind==Kind.SEARCH && (evidence==Evidence.SEARCH_EMPTY || evidence==Evidence.SEARCH_FOUND)) ||
                (kind==Kind.PICKUP && evidence==Evidence.PICKUP_VERIFIED && observation.inventory==SafetyDecision.Inventory.VERIFIED_CHANGE) ||
                (kind==Kind.EXIT && evidence==Evidence.EXIT_SETTLED && Boolean.TRUE.equals(observation.settlementVisible));
        if (!matches) { halt("WRONG_OR_UNVERIFIED_EVIDENCE"); return false; }
        outcome=evidence; active=null; state=State.COMPLETE; return true;
    }
    /** Caller must invoke this even without incoming events; this is not a physical stop. */
    public void checkTimeout(long now) { if (state!=State.COMPLETE && state!=State.STOPPED && state!=State.READY) checkTime(now); }
}
