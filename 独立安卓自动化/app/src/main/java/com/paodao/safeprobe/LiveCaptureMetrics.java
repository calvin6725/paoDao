package com.paodao.safeprobe;

/** In-memory aggregate counters only: no screen pixels, package names, or device input.
 * One owner must serialize accesses. acquireLatestImage may silently discard other frames. */
public final class LiveCaptureMetrics {
    public enum Event { CALLBACK, EMPTY, ACQUIRED, BAD_TIMESTAMP, THROTTLED }
    public static final class Snapshot {
        public final long acquired,badTimestamp,throttled,compared,collecting,stable,unknown,conflict,invalid;
        /** Window since most recent completed comparison, including callbacks that returned no image. */
        public final long windowCallbacks,windowEmpty,windowAcquired,windowBadTimestamp,windowThrottled;
        public final long durationSamples,maxDurationMs;
        public final int longestStreak;
        public final long gaps,minGapMs,maxGapMs,overGap,nonIncreasing;
        public final long interruptedPartial,interruptedAtTwo,unavailableResults;
        public final int lastStreak;
        private final long[] partialReasons,twoFrameReasons;
        public long partialReason(SceneStability.BreakReason reason) { return partialReasons[reason.ordinal()]; }
        public long twoFrameReason(SceneStability.BreakReason reason) { return twoFrameReasons[reason.ordinal()]; }
        private Snapshot(LiveCaptureMetrics m) {
            acquired=m.acquired; badTimestamp=m.badTimestamp; throttled=m.throttled; compared=m.compared;
            collecting=m.collecting; stable=m.stable; unknown=m.unknown; conflict=m.conflict; invalid=m.invalid;
            windowCallbacks=m.windowCallbacks; windowEmpty=m.windowEmpty; windowAcquired=m.windowAcquired;
            windowBadTimestamp=m.windowBadTimestamp; windowThrottled=m.windowThrottled;
            durationSamples=m.durationSamples; maxDurationMs=m.maxDurationMs;
            longestStreak=m.longestStreak; gaps=m.gaps; minGapMs=m.gaps==0 ? -1 : m.minGapMs;
            maxGapMs=m.gaps==0 ? -1 : m.maxGapMs; overGap=m.overGap; nonIncreasing=m.nonIncreasing;
            interruptedPartial=m.interruptedPartial; interruptedAtTwo=m.interruptedAtTwo; unavailableResults=m.unavailableResults;
            lastStreak=m.lastStreak; partialReasons=m.partialReasons.clone(); twoFrameReasons=m.twoFrameReasons.clone();
        }
    }
    private long acquired,badTimestamp,throttled,compared,collecting,stable,unknown,conflict,invalid;
    private long windowCallbacks,windowEmpty,windowAcquired,windowBadTimestamp,windowThrottled;
    private long durationSamples,maxDurationMs;
    private long lastTimestamp=-1,gaps,minGapMs=Long.MAX_VALUE,maxGapMs,overGap,nonIncreasing;
    private int longestStreak,lastStreak=-1;
    private long interruptedPartial,interruptedAtTwo,unavailableResults;
    private final long[] partialReasons=new long[SceneStability.BreakReason.values().length];
    private final long[] twoFrameReasons=new long[SceneStability.BreakReason.values().length];
    private static long plus(long n) { return n==Long.MAX_VALUE ? n : n+1; }
    public void event(Event e) {
        if (e==null) throw new IllegalArgumentException("事件无效");
        switch (e) {
            case CALLBACK: windowCallbacks=plus(windowCallbacks); break;
            case EMPTY: windowEmpty=plus(windowEmpty); break;
            case ACQUIRED: acquired=plus(acquired); windowAcquired=plus(windowAcquired); break;
            case BAD_TIMESTAMP: badTimestamp=plus(badTimestamp); windowBadTimestamp=plus(windowBadTimestamp); break;
            case THROTTLED: throttled=plus(throttled); windowThrottled=plus(windowThrottled); break;
        }
    }
    /** Caller resets the window only after a comparison is completed and recorded. */
    public void comparisonCompleted(long durationMs) {
        if (durationMs>=0) { durationSamples=plus(durationSamples); maxDurationMs=Math.max(maxDurationMs,durationMs); }
        windowCallbacks=windowEmpty=windowAcquired=windowBadTimestamp=windowThrottled=0;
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
        if (actual==null) { unavailableResults=plus(unavailableResults); lastStreak=-1; }
        else {
            lastStreak=actual.streakCount;
            if (actual.streakCount>longestStreak) longestStreak=actual.streakCount;
            if (actual.interruptedFrom>0 && actual.interruptedFrom<SceneStability.REQUIRED && !actual.breakReasons.isEmpty()) {
                interruptedPartial=plus(interruptedPartial);
                if (actual.interruptedFrom==2) interruptedAtTwo=plus(interruptedAtTwo);
                for (SceneStability.BreakReason reason:actual.breakReasons) {
                    int i=reason.ordinal(); partialReasons[i]=plus(partialReasons[i]);
                    if (actual.interruptedFrom==2) twoFrameReasons[i]=plus(twoFrameReasons[i]);
                }
            }
        }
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
    private static String causes(Snapshot s) {
        SceneStability.BreakReason[] reasons=SceneStability.BreakReason.values();
        StringBuilder result=new StringBuilder();
        for (int i=0;i<reasons.length;i++) {
            if (i>0) result.append("，");
            result.append(causeLabel(reasons[i])).append(s.partialReason(reasons[i])).append("次（2帧后")
                    .append(s.twoFrameReason(reasons[i])).append("）");
        }
        return result.toString();
    }
    private static String causeLabel(SceneStability.BreakReason reason) {
        switch (reason) {
            case GAP: return "间隔超1500毫秒";
            case NO_MATCH: return "无匹配";
            case CONFLICT: return "冲突";
            case SCENE_CHANGED: return "候选改变";
            case FRAME_INVALID: return "帧无效";
            case PREDICTION_UNAVAILABLE: return "候选不可用";
            default: throw new IllegalArgumentException("未知诊断条件");
        }
    }
    /** Counts include all screens in the session; they cannot establish which page or target was seen. */
    public static String text(Snapshot s) {
        if (s==null) return "本次帧诊断：无可用会话。";
        return "本次帧诊断：取到 "+s.acquired+"，时间戳异常/过期 "+s.badTimestamp+"，限频跳过 "+s.throttled
                +"，已比较 "+s.compared+"；未稳定 "+s.collecting+"，稳定 "+s.stable+"，无匹配 "+s.unknown
                +"，冲突 "+s.conflict+"，无效 "+s.invalid+"。\n最长连续同名候选："+s.longestStreak+"/"+SceneStability.REQUIRED+"（达到3后不再增加）。"
                +(s.gaps==0 ? "已比较帧间隔：数据不足。" : "已比较帧采集间隔：最短 "+s.minGapMs+" 毫秒、最长 "+s.maxGapMs+" 毫秒；超过1500毫秒 "+s.overGap+" 次。")
                +"时间戳不递增或缺失："+s.nonIncreasing+" 次。\n"
                +"未达3帧的候选被新比较打断："+s.interruptedPartial+"次，其中2帧后打断 "+s.interruptedAtTwo+"次。"
                +"条件："+causes(s)+"（单次可能同时有多项）。"
                +"\n末次比较完成后（若无则启动后）至停止或当前：回调 "+s.windowCallbacks+" 次，取空 "+s.windowEmpty+" 次，取到 "+s.windowAcquired
                +" 帧（其中时间戳异常/过期 "+s.windowBadTimestamp+"，限频 "+s.windowThrottled+"）。"
                +"比较处理耗时："+(s.durationSamples==0 ? "无记录" : "最长 "+s.maxDurationMs+" 毫秒（"+s.durationSamples+" 次）")
                +"；不含等待回调，不能单独确定卡在哪里。"
                +"\n末次比较候选进度："+(s.lastStreak<0 ? "无判定" : s.lastStreak+"/3")
                +"（历史，不代表当前画面或停止前发生中断）；判定结果不可用 "+s.unavailableResults+" 次。"
                +"统计包含整个会话所有页面；间隔包含不匹配画面，不能单凭它确定原因，也不证明画面正确、帧独立或识别准确。";
    }
}
