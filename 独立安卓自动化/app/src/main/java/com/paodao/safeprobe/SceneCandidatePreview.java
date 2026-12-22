package com.paodao.safeprobe;

import java.util.List;

/** One-frame candidate preview. No label, route selection, capture, or device action. */
public final class SceneCandidatePreview {
    public enum State { CANDIDATE, UNKNOWN, CONFLICT, INVALID, SOURCE_OVERLAP }
    public static final class Result {
        public final State state; public final String scene;
        private Result(State state,String scene) { this.state=state; this.scene=scene; }
    }
    private SceneCandidatePreview() { }
    public static Result compare(int[] frame,int width,int height,boolean knownSource,
                                 List<OfflineSceneScanner.Candidate> candidates,long startedAt,OfflineSceneScanner.Clock clock) {
        if (knownSource) return new Result(State.SOURCE_OVERLAP,null);
        OfflineSceneScanner.Result result=OfflineSceneScanner.scan(frame,width,height,startedAt,5000,candidates,clock);
        switch (result.state) {
            case OBSERVED_SINGLE_CANDIDATE: return new Result(State.CANDIDATE,result.scene);
            case UNKNOWN: return new Result(State.UNKNOWN,null);
            case CONFLICT: return new Result(State.CONFLICT,null);
            default: return new Result(State.INVALID,null);
        }
    }
}
