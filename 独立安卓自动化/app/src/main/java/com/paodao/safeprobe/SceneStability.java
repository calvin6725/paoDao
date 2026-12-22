package com.paodao.safeprobe;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/** Consecutive single-candidate observations only; the source must supply trustworthy monotonic frame ids and times.
 * Not thread-safe. No capture, no scheduler, no device actions, and no proof that frames are independent. */
public final class SceneStability {
    public enum State { COLLECTING, STABLE, UNDECIDED, INVALID }
    /** Diagnostics report observed rule conditions, not the underlying physical cause. Several may coincide. */
    public enum BreakReason { GAP, NO_MATCH, CONFLICT, SCENE_CHANGED, FRAME_INVALID, PREDICTION_UNAVAILABLE }
    public static final class Result {
        public final State state; public final String scene;
        public final long frameId,firstCapturedMs,capturedMs;
        /** Current same-candidate streak, capped at the required three; zero after uncertain input. */
        public final int streakCount;
        /** Previous streak only when this observation interrupted one; capped at three. */
        public final int interruptedFrom;
        /** Immutable observed conditions. Empty when no existing streak was interrupted. */
        public final Set<BreakReason> breakReasons;
        private Result(State state,String scene,long frameId,long firstCapturedMs,long capturedMs,int streakCount,
                       int interruptedFrom,EnumSet<BreakReason> reasons) {
            this.state=state; this.scene=scene; this.frameId=frameId; this.firstCapturedMs=firstCapturedMs; this.capturedMs=capturedMs;
            this.streakCount=streakCount; this.interruptedFrom=interruptedFrom;
            this.breakReasons=reasons.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(EnumSet.copyOf(reasons));
        }
    }
    static final int REQUIRED=3;
    private static final long MAX_AGE_MS=1000;
    static final long MAX_GAP_MS=1500;
    private long lastId=-1,lastCaptured=-1,lastNow=-1,firstCaptured=-1;
    private int count; private String scene;
    private void clearCandidate() { scene=null; count=0; firstCaptured=-1; }
    private Result result(State state,int before,EnumSet<BreakReason> reasons) {
        return new Result(state,state==State.STABLE?scene:null,lastId,firstCaptured,lastCaptured,count,reasons.isEmpty()?0:before,reasons);
    }
    private Result result(State state) { return result(state,0,EnumSet.noneOf(BreakReason.class)); }
    /** A duplicate id, clock regression, stale frame or uncertain prediction breaks the streak. */
    public Result observe(long frameId,long capturedMs,long now,SceneCandidatePreview.Result preview) {
        int before=count;
        EnumSet<BreakReason> reasons=EnumSet.noneOf(BreakReason.class);
        if (frameId<0 || capturedMs<0 || now<0 || frameId<=lastId || capturedMs<=lastCaptured || now<lastNow ||
                capturedMs>now || now-capturedMs>MAX_AGE_MS || preview==null || preview.state==null) {
            if (before>0) reasons.add(BreakReason.FRAME_INVALID);
            // Invalid input still advances known high-water marks; an old frame or
            // regressed clock must not become valid again after resetting the streak.
            if (frameId>lastId) lastId=frameId;
            if (now>=0 && now>lastNow) lastNow=now;
            if (capturedMs>=0 && capturedMs<=now && capturedMs>lastCaptured) lastCaptured=capturedMs;
            clearCandidate(); return result(State.INVALID,before,reasons);
        }
        long previous=lastCaptured; lastId=frameId; lastCaptured=capturedMs; lastNow=now;
        if (before>0 && previous>=0 && capturedMs-previous>MAX_GAP_MS) reasons.add(BreakReason.GAP);
        if (preview.state!=SceneCandidatePreview.State.CANDIDATE || preview.scene==null) {
            if (before>0) {
                if (preview.state==SceneCandidatePreview.State.UNKNOWN) reasons.add(BreakReason.NO_MATCH);
                else if (preview.state==SceneCandidatePreview.State.CONFLICT) reasons.add(BreakReason.CONFLICT);
                else reasons.add(BreakReason.PREDICTION_UNAVAILABLE);
            }
            clearCandidate(); return result(State.UNDECIDED,before,reasons);
        }
        if (before>0 && !preview.scene.equals(scene)) reasons.add(BreakReason.SCENE_CHANGED);
        if (!preview.scene.equals(scene) || (previous>=0 && capturedMs-previous>MAX_GAP_MS)) {
            scene=preview.scene; count=1; firstCaptured=capturedMs;
        } else if (count<REQUIRED) count++;
        return result(count>=REQUIRED ? State.STABLE : State.COLLECTING,before,reasons);
    }
    /** Starts a new streak but retains frame/time high-water marks; use after action completion. */
    public void clearStreak() { clearCandidate(); }
    /** A previously stable result expires; requesting a snapshot never refreshes it. */
    public Result snapshot(long now) {
        if (now<0 || now<lastNow || lastCaptured<0 || now<lastCaptured || now-lastCaptured>MAX_AGE_MS) {
            int before=count; EnumSet<BreakReason> reasons=EnumSet.noneOf(BreakReason.class);
            if (before>0) reasons.add(BreakReason.FRAME_INVALID);
            if (now>=0 && now>lastNow) lastNow=now;
            clearCandidate(); return result(State.INVALID,before,reasons);
        }
        lastNow=now;
        return result(count>=REQUIRED ? State.STABLE : count>0 ? State.COLLECTING : State.UNDECIDED);
    }
}
