package com.paodao.safeprobe;

/** In-memory aggregate counters only: no screen pixels, package names, or device input.
 * One owner must serialize accesses. acquireLatestImage may silently discard other frames. */
public final class LiveCaptureMetrics {
    public enum Event { ACQUIRED, BAD_TIMESTAMP, THROTTLED }
    public static final class Snapshot {
        public final long acquired,badTimestamp,throttled,compared,collecting,stable,unknown,conflict,invalid;
        private Snapshot(LiveCaptureMetrics m) {
            acquired=m.acquired; badTimestamp=m.badTimestamp; throttled=m.throttled; compared=m.compared;
            collecting=m.collecting; stable=m.stable; unknown=m.unknown; conflict=m.conflict; invalid=m.invalid;
        }
    }
    private long acquired,badTimestamp,throttled,compared,collecting,stable,unknown,conflict,invalid;
    private static long plus(long n) { return n==Long.MAX_VALUE ? n : n+1; }
    public void event(Event e) {
        if (e==null) throw new IllegalArgumentException("事件无效");
        switch (e) {
            case ACQUIRED: acquired=plus(acquired); break;
            case BAD_TIMESTAMP: badTimestamp=plus(badTimestamp); break;
            case THROTTLED: throttled=plus(throttled); break;
        }
    }
    /** Classifies the final output rather than interpreting a candidate from an invalid or stale frame. */
    public void result(FrameRecognition.State state,SceneCandidatePreview.State candidate) {
        if (state==null) throw new IllegalArgumentException("状态无效");
        compared=plus(compared);
        switch (state) {
            case STABLE: stable=plus(stable); break;
            case COLLECTING: collecting=plus(collecting); break;
            case UNDECIDED:
                if (candidate==SceneCandidatePreview.State.UNKNOWN) unknown=plus(unknown);
                else if (candidate==SceneCandidatePreview.State.CONFLICT) conflict=plus(conflict);
                else invalid=plus(invalid);
                break;
            default: invalid=plus(invalid); break;
        }
    }
    public Snapshot snapshot() { return new Snapshot(this); }
    /** Counts include all screens in the session; they cannot establish which page or target was seen. */
    public static String text(Snapshot s) {
        if (s==null) return "本次帧诊断：无可用会话。";
        return "本次帧诊断：取到 "+s.acquired+"，时间戳异常/过期 "+s.badTimestamp+"，限频跳过 "+s.throttled
                +"，已比较 "+s.compared+"；未稳定 "+s.collecting+"，稳定 "+s.stable+"，无匹配 "+s.unknown
                +"，冲突 "+s.conflict+"，无效 "+s.invalid+"。统计包含整个会话所有页面；不证明画面正确、帧独立或识别准确。";
    }
}
