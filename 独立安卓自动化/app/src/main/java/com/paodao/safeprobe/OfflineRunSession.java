package com.paodao.safeprobe;

import java.util.HashSet;
import java.util.Set;

/** Single-threaded, in-memory rehearsal only. No scheduling, gestures or persistent stop latch. */
public final class OfflineRunSession {
    public enum Phase { PRECHECK, SESSION_INIT, PREMATCH_CHECK, READY, WAIT_SPAWN, IDENTIFY, ROUTE, VERIFY_RESULT, DONE, SAFE_STOP, EARLY_EXIT_REVIEW }
    public enum EventType { ADVANCE, BEGIN_SEGMENT, SEGMENT_RESULT, ROUTE_FINISHED, RESULT, STOP }
    public enum Outcome { EXTRACTED, FAILED, MANUAL_STOP, UNKNOWN }
    public static final class Event {
        public final EventType type; public final Phase from; public final String id; public final Boolean confirmed; public final Outcome outcome;
        public Event(EventType type,Phase from,String id,Boolean confirmed,Outcome outcome) {
            this.type=type; this.from=from; this.id=id; this.confirmed=confirmed; this.outcome=outcome;
        }
    }
    private static final int MAX_SEGMENTS=100;
    private final Set<String> used=new HashSet<>();
    private Phase phase=Phase.PRECHECK;
    private String active,reason;
    private Outcome outcome;
    public Phase phase() { return phase; }
    public String reason() { return reason; }
    public Outcome outcome() { return outcome; }
    public boolean segmentActive() { return active!=null; }
    public int usedCount() { return used.size(); }
    private boolean terminal() { return phase==Phase.DONE || phase==Phase.SAFE_STOP || phase==Phase.EARLY_EXIT_REVIEW; }
    private void stop(String why) { active=null; phase=Phase.SAFE_STOP; reason=why; }
    /** Internal synthetic subflow failure only; does not stop device gestures. */
    void haltForRehearsal(String why) { if (!terminal()) stop(why); }
    private boolean text(String s) {
        if (s==null || s.isEmpty() || s.length()>64 || !s.equals(s.trim())) return false;
        for (int i=0;i<s.length();i++) if (Character.isISOControl(s.charAt(i))) return false;
        return true;
    }
    /** Every call is an explicit synthetic event and synthetic observation. Does not perform a real action. */
    public void step(Event e,SafetyDecision.Observation observation) {
        if (terminal()) return;
        if (e!=null && e.type==EventType.STOP) { stop("USER_STOP"); return; }
        SafetyDecision.Result safety=SafetyDecision.choose(observation);
        if (safety.next==SafetyDecision.Next.SAFE_STOP) { stop(safety.reason.name()); return; }
        if (safety.next==SafetyDecision.Next.REQUEST_EARLY_EXTRACT) {
            // An in-flight or pre-route request cannot be treated as a safe early exit.
            if (phase!=Phase.ROUTE || active!=null) { stop("EARLY_EXIT_NOT_READY"); return; }
            // No automated extraction. Require a new independently reviewed session instead of resuming this one.
            phase=Phase.EARLY_EXIT_REVIEW; reason=safety.reason.name(); return;
        }
        if (safety.next==SafetyDecision.Next.VERIFY_RESULT) {
            if ((phase!=Phase.ROUTE && phase!=Phase.VERIFY_RESULT) || active!=null) { stop("UNEXPECTED_SETTLEMENT"); return; }
            phase=Phase.VERIFY_RESULT;
        }
        if (e==null || e.type==null) { stop("INVALID_EVENT"); return; }
        switch (e.type) {
            case ADVANCE:
                if (e.from!=phase || !Boolean.TRUE.equals(e.confirmed)) { stop("INVALID_TRANSITION"); return; }
                switch (phase) {
                    case PRECHECK: phase=Phase.SESSION_INIT; return;
                    case SESSION_INIT: phase=Phase.PREMATCH_CHECK; return;
                    case PREMATCH_CHECK: phase=Phase.READY; return;
                    case READY: phase=Phase.WAIT_SPAWN; return;
                    case WAIT_SPAWN: phase=Phase.IDENTIFY; return;
                    case IDENTIFY: phase=Phase.ROUTE; return;
                    default: stop("INVALID_TRANSITION"); return;
                }
            case BEGIN_SEGMENT:
                if (phase!=Phase.ROUTE || active!=null || !text(e.id) || used.size()>=MAX_SEGMENTS || used.contains(e.id)) { stop("INVALID_SEGMENT"); return; }
                used.add(e.id); active=e.id; return;
            case SEGMENT_RESULT:
                if (phase!=Phase.ROUTE || active==null || !active.equals(e.id) || !Boolean.TRUE.equals(e.confirmed)) { stop("INVALID_SEGMENT_RESULT"); return; }
                active=null; return;
            case ROUTE_FINISHED:
                if (phase!=Phase.ROUTE || active!=null || !Boolean.TRUE.equals(e.confirmed)) { stop("INVALID_ROUTE_FINISH"); return; }
                phase=Phase.VERIFY_RESULT; return;
            case RESULT:
                if (phase!=Phase.VERIFY_RESULT || e.outcome==null || !Boolean.TRUE.equals(e.confirmed)) { stop("INVALID_RESULT"); return; }
                outcome=e.outcome; phase=Phase.DONE; return;
            default: stop("INVALID_EVENT");
        }
    }
}
