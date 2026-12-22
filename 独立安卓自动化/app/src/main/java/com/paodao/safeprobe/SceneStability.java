package com.paodao.safeprobe;

/** Consecutive single-candidate observations only; the source must supply trustworthy monotonic frame ids and times.
 * Not thread-safe. No capture, no scheduler, no device actions, and no proof that frames are independent. */
public final class SceneStability {
    public enum State { COLLECTING, STABLE, UNDECIDED, INVALID }
    public static final class Result {
        public final State state; public final String scene;
        public final long frameId,firstCapturedMs,capturedMs;
        /** Current same-candidate streak, capped at the required three; zero after uncertain input. */
        public final int streakCount;
        private Result(State state,String scene,long frameId,long firstCapturedMs,long capturedMs,int streakCount) {
            this.state=state; this.scene=scene; this.frameId=frameId; this.firstCapturedMs=firstCapturedMs; this.capturedMs=capturedMs; this.streakCount=streakCount;
        }
    }
    static final int REQUIRED=3;
    private static final long MAX_AGE_MS=1000;
    static final long MAX_GAP_MS=1500;
    private long lastId=-1,lastCaptured=-1,lastNow=-1,firstCaptured=-1;
    private int count; private String scene;
    private void clearCandidate() { scene=null; count=0; firstCaptured=-1; }
    private Result result(State state) { return new Result(state,state==State.STABLE?scene:null,lastId,firstCaptured,lastCaptured,count); }
    /** A duplicate id, clock regression, stale frame or uncertain prediction breaks the streak. */
    public Result observe(long frameId,long capturedMs,long now,SceneCandidatePreview.Result preview) {
        if (frameId<0 || capturedMs<0 || now<0 || frameId<=lastId || capturedMs<=lastCaptured || now<lastNow ||
                capturedMs>now || now-capturedMs>MAX_AGE_MS || preview==null || preview.state==null) {
            // Invalid input still advances known high-water marks; an old frame or
            // regressed clock must not become valid again after resetting the streak.
            if (frameId>lastId) lastId=frameId;
            if (now>=0 && now>lastNow) lastNow=now;
            if (capturedMs>=0 && capturedMs<=now && capturedMs>lastCaptured) lastCaptured=capturedMs;
            clearCandidate(); return result(State.INVALID);
        }
        long previous=lastCaptured; lastId=frameId; lastCaptured=capturedMs; lastNow=now;
        if (preview.state!=SceneCandidatePreview.State.CANDIDATE || preview.scene==null) {
            clearCandidate(); return result(State.UNDECIDED);
        }
        if (!preview.scene.equals(scene) || (previous>=0 && capturedMs-previous>MAX_GAP_MS)) {
            scene=preview.scene; count=1; firstCaptured=capturedMs;
        } else if (count<REQUIRED) count++;
        return result(count>=REQUIRED ? State.STABLE : State.COLLECTING);
    }
    /** Starts a new streak but retains frame/time high-water marks; use after action completion. */
    public void clearStreak() { clearCandidate(); }
    /** A previously stable result expires; requesting a snapshot never refreshes it. */
    public Result snapshot(long now) {
        if (now<0 || now<lastNow || lastCaptured<0 || now<lastCaptured || now-lastCaptured>MAX_AGE_MS) {
            if (now>=0 && now>lastNow) lastNow=now;
            clearCandidate(); return result(State.INVALID);
        }
        lastNow=now;
        return result(count>=REQUIRED ? State.STABLE : count>0 ? State.COLLECTING : State.UNDECIDED);
    }
}
