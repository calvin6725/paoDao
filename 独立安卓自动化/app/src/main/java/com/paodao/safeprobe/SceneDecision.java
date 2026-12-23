package com.paodao.safeprobe;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Aggregates independent offline recognition results. No screen access or action capability. */
public final class SceneDecision {
    public enum State { OBSERVED_SINGLE_CANDIDATE, UNKNOWN, CONFLICT, INVALID_EVIDENCE }
    public static final class Evidence {
        public final String scene;
        public final TemplateMatcher.Status status;
        public final long capturedAt;
        public Evidence(String scene, TemplateMatcher.Status status, long capturedAt) {
            this.scene=scene; this.status=status; this.capturedAt=capturedAt;
        }
    }
    public static final class Result {
        public final State state;
        public final String scene;
        private Result(State state, String scene) { this.state=state; this.scene=scene; }
    }
    private static Result reject(State state) { return new Result(state, null); }
    private SceneDecision() { }
    /** Caller must use one immutable frame and clock for every candidate; timestamps alone cannot prove frame identity. */
    public static Result decide(Set<String> expected, List<Evidence> evidence, long now, long maxAgeMs) {
        if (expected == null || expected.isEmpty() || expected.size() > 32 || evidence == null ||
                evidence.size() != expected.size() || now < 0 || maxAgeMs < 1 || maxAgeMs > 5000)
            return reject(State.INVALID_EVIDENCE);
        Set<String> names=new HashSet<>(); String match=null; boolean conflict=false; long frame=-1;
        for (Evidence e : evidence) {
            if (e == null || e.scene == null || e.scene.trim().isEmpty() || !e.scene.equals(e.scene.trim()) ||
                    e.scene.length() > 64 || e.status == null || e.capturedAt < 0 || e.capturedAt > now ||
                    now-e.capturedAt > maxAgeMs || !expected.contains(e.scene) || !names.add(e.scene)) return reject(State.INVALID_EVIDENCE);
            for (int i=0;i<e.scene.length();i++) if (Character.isISOControl(e.scene.charAt(i))) return reject(State.INVALID_EVIDENCE);
            if (frame == -1) frame=e.capturedAt;
            else if (frame != e.capturedAt) return reject(State.INVALID_EVIDENCE);
            if (e.status == TemplateMatcher.Status.STALE || e.status == TemplateMatcher.Status.TOO_EXPENSIVE)
                return reject(State.INVALID_EVIDENCE);
            if (e.status == TemplateMatcher.Status.AMBIGUOUS) conflict=true;
            if (e.status == TemplateMatcher.Status.MATCH) {
                if (match != null) conflict=true;
                else match=e.scene;
            }
        }
        if (conflict) return reject(State.CONFLICT);
        return match == null ? reject(State.UNKNOWN) : new Result(State.OBSERVED_SINGLE_CANDIDATE,match);
    }
}
