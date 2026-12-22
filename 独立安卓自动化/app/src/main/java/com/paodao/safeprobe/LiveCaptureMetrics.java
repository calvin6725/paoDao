package com.paodao.safeprobe;

/** In-memory aggregate counters only: no screen pixels, package names, or device input.
 * One owner must serialize accesses. acquireLatestImage may silently discard other frames. */
public final class LiveCaptureMetrics {
    public enum Event { ACQUIRED, BAD_TIMESTAMP, THROTTLED }
    public static final class Snapshot {
        public final long acquired,badTimestamp,throttled,compared,collecting,stable,unknown,conflict,invalid;
        public final int longestStreak;
        public final long gaps,minGapMs,maxGapMs,overGap,nonIncreasing;
        private Snapshot(LiveCaptureMetrics m) {
            acquired=m.acquired; badTimestamp=m.badTimestamp; throttled=m.throttled; compared=m.compared;
            collecting=m.collecting; stable=m.stable; unknown=m.unknown; conflict=m.conflict; invalid=m.invalid;
            longestStreak=m.longestStreak; gaps=m.gaps; minGapMs=m.gaps==0 ? -1 : m.minGapMs;
            maxGapMs=m.gaps==0 ? -1 : m.maxGapMs; overGap=m.overGap; nonIncreasing=m.nonIncreasing;
        }
    }
    private long acquired,badTimestamp,throttled,compared,collecting,stable,unknown,conflict,invalid;
    private long lastTimestamp=-1,gaps,minGapMs=Long.MAX_VALUE,maxGapMs,overGap,nonIncreasing;
    private int longestStreak;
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
    /** Real tracker result, not a second implementation of the matching/stability rules.
     * captureMs is the source frame's monotonic timestamp, not the UI or wall-clock time. */
    public void timing(long captureMs,SceneStability.Result actual) {
        if (actual!=null && actual.streakCount>longestStreak) longestStreak=actual.streakCount;
        if (captureMs<0 || (lastTimestamp>=0 && captureMs<=lastTimestamp)) {
            nonIncreasing=plus(nonIncreasing); lastTimestamp=-1; return;
        }
        if (lastTimestamp>=0) {
            long gap=captureMs-lastTimestamp;
            gaps=plus(gaps); minGapMs=Math.min(minGapMs,gap); maxGapMs=Math.max(maxGapMs,gap);
            if (gap>SceneStability.MAX_GAP_MS) overGap=plus(overGap);
        }
        lastTimestamp=captureMs;
    }
    public Snapshot snapshot() { return new Snapshot(this); }
    /** Counts include all screens in the session; they cannot establish which page or target was seen. */
    public static String text(Snapshot s) {
        if (s==null) return "本次帧诊断：无可用会话。";
        return "本次帧诊断：取到 "+s.acquired+"，时间戳异常/过期 "+s.badTimestamp+"，限频跳过 "+s.throttled
                +"，已比较 "+s.compared+"；未稳定 "+s.collecting+"，稳定 "+s.stable+"，无匹配 "+s.unknown
                +"，冲突 "+s.conflict+"，无效 "+s.invalid+"。\n最长连续同名候选："+s.longestStreak+"/"+SceneStability.REQUIRED+"（达到3后不再增加）。"
                +(s.gaps==0 ? "已比较帧间隔：数据不足。" : "已比较帧采集间隔：最短 "+s.minGapMs+" 毫秒、最长 "+s.maxGapMs+" 毫秒；超过1500毫秒 "+s.overGap+" 次。")
                +"时间戳不递增或缺失："+s.nonIncreasing+" 次。统计包含整个会话所有页面；间隔包含不匹配画面，不能单凭它确定原因，也不证明画面正确、帧独立或识别准确。";
    }
}
