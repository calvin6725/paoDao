package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Synchronous pixel-to-stable-candidate pipeline. No capture, scheduler, game input or business evidence.
 * Caller owns immutable frames for the duration of accept(), strictly increasing source ids, and capture times
 * in the same monotonic clock domain. A stable result is NOT proof of scene identity or independent frames.
 * Single-threaded; never reuse one instance across capture sessions or template/configuration changes. */
public final class FrameRecognition {
    public enum State { COLLECTING, STABLE, UNDECIDED, INVALID, CLOCK_FAILED }
    public static final class Result {
        public final State state;
        public final SceneCandidatePreview.State candidate;
        public final SceneStability.Result stable;
        private Result(State state,SceneCandidatePreview.State candidate,SceneStability.Result stable) {
            this.state=state; this.candidate=candidate; this.stable=stable;
        }
    }
    private final int width,height;
    private final List<OfflineSceneScanner.Candidate> candidates;
    private final OfflineSceneScanner.Clock clock;
    private final SceneStability stability=new SceneStability();
    private long lastClock=-1;
    private boolean clockFailed;
    public FrameRecognition(int width,int height,List<OfflineSceneScanner.Candidate> candidates,OfflineSceneScanner.Clock clock) {
        if (width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2_000_000 ||
                candidates==null || candidates.isEmpty() || candidates.size()>32 || clock==null)
            throw new IllegalArgumentException("无效的帧尺寸、模板或时钟");
        ArrayList<OfflineSceneScanner.Candidate> copy=new ArrayList<>(candidates);
        if (copy.contains(null)) throw new IllegalArgumentException("空模板");
        this.width=width; this.height=height; this.candidates=Collections.unmodifiableList(copy); this.clock=clock;
    }
    private long time() {
        try {
            long now=clock.nowMs();
            if (now<0 || now<lastClock) throw new IllegalStateException("clock regression");
            lastClock=now; return now;
        } catch (RuntimeException ex) {
            clockFailed=true; throw ex;
        }
    }
    private Result failedClock() {
        clockFailed=true; stability.clearStreak();
        return new Result(State.CLOCK_FAILED,null,null);
    }
    /** knownSource marks frames known to overlap template sources; it cannot detect unknown duplication. */
    public Result accept(long frameId,long capturedMs,int[] pixels,int width,int height,boolean knownSource) {
        if (clockFailed) return failedClock();
        try {
            long start=time();
            SceneCandidatePreview.Result preview;
            if (width!=this.width || height!=this.height) {
                // Feed an invalid prediction to break the streak and retain frame/time high-water marks.
                SceneStability.Result s=stability.observe(frameId,capturedMs,start,null);
                return new Result(State.INVALID,null,s);
            }
            preview=SceneCandidatePreview.compare(pixels,width,height,knownSource,candidates,capturedMs,this::time);
            if (clockFailed) return failedClock();
            long end=time();
            SceneStability.Result s=stability.observe(frameId,capturedMs,end,preview);
            State state;
            switch (s.state) {
                case STABLE: state=State.STABLE; break;
                case COLLECTING: state=State.COLLECTING; break;
                case UNDECIDED: state=State.UNDECIDED; break;
                default: state=State.INVALID;
            }
            return new Result(state,preview.state,s);
        } catch (RuntimeException ex) { return failedClock(); }
    }
    /** Discard pre-action observations while keeping frame and time high-water marks. */
    public void clearStreak() { stability.clearStreak(); }
    /** Expiry check uses the same monotonic clock; it cannot refresh an old frame. */
    public Result snapshot() {
        if (clockFailed) return failedClock();
        try {
            SceneStability.Result s=stability.snapshot(time());
            State state;
            switch (s.state) {
                case STABLE: state=State.STABLE; break;
                case COLLECTING: state=State.COLLECTING; break;
                case UNDECIDED: state=State.UNDECIDED; break;
                default: state=State.INVALID;
            }
            return new Result(state,null,s);
        } catch (RuntimeException ex) { return failedClock(); }
    }
}
