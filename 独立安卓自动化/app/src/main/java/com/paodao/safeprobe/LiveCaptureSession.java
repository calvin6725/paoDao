package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-process handoff; contains template snapshots and text only, never captured frames. */
public final class LiveCaptureSession {
    public static final LiveCaptureSession INSTANCE=new LiveCaptureSession();
    public static final class Config {
        public final int width,height; public final List<OfflineSceneScanner.Candidate> candidates;
        private Config(int width,int height,List<OfflineSceneScanner.Candidate> candidates) {
            this.width=width; this.height=height; this.candidates=Collections.unmodifiableList(new ArrayList<>(candidates));
        }
    }
    public static final class Status {
        public final boolean active; public final String message; public final long updatedMs;
        /** Most recent historical stable result from this session, not the current scene. */
        public final String lastStableScene; public final long lastStableObservedMs;
        public final String lastComparison; public final long lastComparisonMs;
        public final LiveCaptureMetrics.Snapshot metrics;
        private Status(boolean active,String message,long updatedMs,String scene,long observedMs,
                       String comparison,long comparisonMs,LiveCaptureMetrics.Snapshot metrics) {
            this.active=active; this.message=message; this.updatedMs=updatedMs;
            this.lastStableScene=scene; this.lastStableObservedMs=observedMs;
            this.lastComparison=comparison; this.lastComparisonMs=comparisonMs; this.metrics=metrics;
        }
    }
    private long sequence,id=-1,updatedMs; private boolean active,claimed;
    private String message="没有实时采集任务。"; private Config config;
    private String lastStableScene,lastComparison; private long lastStableObservedMs=-1,lastComparisonMs=-1;
    private LiveCaptureMetrics metrics;
    public synchronized long create(int width,int height,List<OfflineSceneScanner.Candidate> candidates,long now) {
        if (active) throw new IllegalStateException("已有实时采集任务，请先停止");
        if (now<0 || width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2000000 || candidates==null || candidates.isEmpty() || candidates.size()>32 || candidates.contains(null))
            throw new IllegalArgumentException("实时识别配置无效");
        if (sequence==Long.MAX_VALUE) throw new IllegalStateException("会话编号已用尽");
        id=++sequence; config=new Config(width,height,candidates); active=true; claimed=false; updatedMs=now;
        lastStableScene=null; lastStableObservedMs=-1; lastComparison=null; lastComparisonMs=-1;
        metrics=new LiveCaptureMetrics();
        message="已准备模板；尚未授权或采集。"; return id;
    }
    /** A system consent can start at most one service for the current session. */
    public synchronized Config claim(long token) {
        if (token!=id || !active || claimed || config==null) return null;
        claimed=true; return config;
    }
    public synchronized boolean valid(long token) { return token==id && active; }
    public synchronized boolean update(long token,String text,long now) {
        if (token!=id || !active || now<updatedMs || text==null) return false;
        message=text; updatedMs=now; return true;
    }
    /** Atomically publish current text and, only for a stable observation, the historical label.
     * now is monotonic observation time, not wall-clock time or frame capture time. */
    public synchronized boolean publishRecognition(long token,String text,String stableScene,long now) {
        if (token!=id || !active || !claimed || now<updatedMs || text==null) return false;
        if (stableScene!=null) {
            if (stableScene.isEmpty() || stableScene.length()>64 || !stableScene.equals(stableScene.trim())) return false;
            for (int i=0;i<stableScene.length();i++) if (Character.isISOControl(stableScene.charAt(i))) return false;
            lastStableScene=stableScene; lastStableObservedMs=now;
        }
        message=text; updatedMs=now; lastComparison=text; lastComparisonMs=now; return true;
    }
    /** Session-scoped metadata only; ignores late callbacks and never receives image pixels. */
    public synchronized boolean frameEvent(long token,LiveCaptureMetrics.Event event) {
        if (token!=id || !active || !claimed || metrics==null || event==null) return false;
        metrics.event(event); return true;
    }
    public synchronized boolean frameResult(long token,FrameRecognition.State state,SceneCandidatePreview.State candidate) {
        if (token!=id || !active || !claimed || metrics==null || state==null) return false;
        metrics.result(state,candidate); return true;
    }
    /** Record classification and timing atomically; never receives the captured image pixels. */
    public synchronized boolean frameResult(long token,FrameRecognition.Result result,long captureMs) {
        if (token!=id || !active || !claimed || metrics==null || result==null || result.state==null) return false;
        metrics.result(result.state,result.candidate);
        metrics.timing(captureMs,result.stable);
        return true;
    }
    /** Ends the interval only after a comparison has been recorded; no pixel data is retained. */
    public synchronized boolean comparisonCompleted(long token,long durationMs) {
        if (token!=id || !active || !claimed || metrics==null) return false;
        metrics.comparisonCompleted(durationMs); return true;
    }
    /** Explicitly discard the historical text when leaving the diagnostic page. */
    public synchronized void clearHistory(long token) {
        if (token==id) { lastStableScene=null; lastStableObservedMs=-1; lastComparison=null; lastComparisonMs=-1; metrics=null; }
    }
    /** Status survives stopping for this in-memory session only, until cleared or a new session is created. */
    public synchronized void stop(long token,String why,long now) {
        if (token!=id || !active) return;
        active=false; config=null; message=why; updatedMs=Math.max(now,updatedMs);
    }
    public synchronized Status status(long token) {
        return token==id ? new Status(active,message,updatedMs,lastStableScene,lastStableObservedMs,
                                      lastComparison,lastComparisonMs,metrics==null ? null : metrics.snapshot())
                : new Status(false,"会话已失效；请返回图片诊断重新准备模板。",0,null,-1,null,-1,null);
    }
    public static String lastComparisonText(Status status,long now) {
        if (status==null || status.lastComparison==null) return "本次最近比较：无。";
        String age=now<status.lastComparisonMs ? "时间不可用" : "约"+((now-status.lastComparisonMs)/1000)+"秒前";
        return "本次最近比较（"+age+"，历史结果）："+status.lastComparison;
    }
    /** Pure presentation, used for display only. A historical match never authorizes an action. */
    public static String historyText(Status status,long now) {
        if (status==null || status.lastStableScene==null) return "本次历史稳定候选：无（不等于未曾出现目标画面）。";
        String age=now<status.lastStableObservedMs ? "时间不可用" : "约"+((now-status.lastStableObservedMs)/1000)+"秒前观察到";
        return "本次历史稳定候选："+status.lastStableScene+"（"+age+"；仅供人工核对，不代表当前画面或识别正确）";
    }
}
