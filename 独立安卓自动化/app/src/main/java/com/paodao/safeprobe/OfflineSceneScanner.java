package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;

/** Offline, bounded end-to-end recognition. No capture, input or permission to execute. */
public final class OfflineSceneScanner {
    public interface Clock { long nowMs(); }
    public enum State { OBSERVED_SINGLE_CANDIDATE, UNKNOWN, CONFLICT, INVALID_OR_EXPIRED }
    public static final class Result {
        public final State state;
        public final String scene;
        private Result(State state, String scene) { this.state=state; this.scene=scene; }
    }
    public static final class Candidate {
        private final String name,scene;
        private final int[] pixels;
        private final int width, height, left, top, right, bottom, threshold, margin;
        public Candidate(String name, int[] pixels, int width, int height, int left, int top, int right, int bottom, int threshold, int margin) {
            this(name,name,pixels,width,height,left,top,right,bottom,threshold,margin);
        }
        /** Variant id must be unique; several variant ids may share a scene label. */
        public Candidate(String name,String scene,int[] pixels,int width,int height,int left,int top,int right,int bottom,int threshold,int margin) {
            if (pixels == null || width < 1 || height < 1 || (long) width * height != pixels.length || pixels.length > 200000)
                throw new IllegalArgumentException("Invalid template");
            this.name=name; this.scene=scene; this.pixels=pixels.clone(); this.width=width; this.height=height;
            this.left=left; this.top=top; this.right=right; this.bottom=bottom; this.threshold=threshold; this.margin=margin;
        }
    }
    private static final long MAX_TOTAL_WORK=5_000_000L;
    private OfflineSceneScanner() { }
    private static Result invalid() { return new Result(State.INVALID_OR_EXPIRED,null); }
    private static boolean validName(String name) {
        if (name==null || name.isEmpty() || name.length()>64 || !name.equals(name.trim())) return false;
        for (int i=0;i<name.length();i++) if (Character.isISOControl(name.charAt(i))) return false;
        return true;
    }
    /** Validate the complete configuration and return its worst-case comparison work.
     * This is a preflight only; it does not validate frame pixels, provenance, freshness or accuracy. */
    public static long checkedWork(int width,int height,List<Candidate> candidates) {
        if (width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2_000_000 ||
                candidates==null || candidates.isEmpty() || candidates.size()>32) throw new IllegalArgumentException("画面或候选配置无效");
        Set<String> names=new HashSet<>(); long work=0;
        for (Candidate c:candidates) {
            if (c==null || !validName(c.name) || !validName(c.scene) || !names.add(c.name) || c.left<0 || c.top<0 || c.right>width || c.bottom>height ||
                    c.left>=c.right || c.top>=c.bottom || c.width>c.right-c.left || c.height>c.bottom-c.top ||
                    c.threshold<0 || c.threshold>10000 || c.margin<0 || c.margin>10000) throw new IllegalArgumentException("候选模板或搜索区域无效");
            long positions=(long)(c.right-c.left-c.width+1)*(c.bottom-c.top-c.height+1);
            long pixels=(long)c.width*c.height;
            if (positions>(MAX_TOTAL_WORK-work)/pixels) throw new IllegalArgumentException("候选搜索计算量超限，请缩小搜索区域或模板");
            work+=positions*pixels;
        }
        return work;
    }
    /** Caller supplies immutable inputs during snapshot and a single monotonic capture clock. */
    public static Result scan(int[] frame, int width, int height, long capturedAt, long maxAgeMs,
                              List<Candidate> candidates, Clock clock) {
        if (frame == null || width < 1 || height < 1 || width > 4096 || height > 4096 ||
                (long) width*height != frame.length || frame.length > 2_000_000 || capturedAt < 0 ||
                maxAgeMs < 1 || maxAgeMs > 5000 || candidates == null || candidates.isEmpty() ||
                candidates.size() > 32 || clock == null) return invalid();
        try {
            long start=clock.nowMs();
            if (start < capturedAt || start-capturedAt > maxAgeMs) return invalid();
            List<Candidate> specs=new ArrayList<>(candidates);
            checkedWork(width,height,specs);
            int[] image=frame.clone();
            Map<String,TemplateMatcher.Status> grouped=new LinkedHashMap<>();
            long previous=start;
            for (Candidate c : specs) {
                long now=clock.nowMs();
                if (now < previous || now-capturedAt > maxAgeMs) return invalid();
                previous=now;
                TemplateMatcher.Result match=TemplateMatcher.find(image,width,height,c.pixels,c.width,c.height,
                        c.left,c.top,c.right,c.bottom,capturedAt,now,maxAgeMs,c.threshold,c.margin);
                if (match.status==TemplateMatcher.Status.STALE || match.status==TemplateMatcher.Status.TOO_EXPENSIVE) return invalid();
                TemplateMatcher.Status previousStatus=grouped.get(c.scene);
                if (match.status==TemplateMatcher.Status.AMBIGUOUS || previousStatus==TemplateMatcher.Status.AMBIGUOUS)
                    grouped.put(c.scene,TemplateMatcher.Status.AMBIGUOUS);
                else if (match.status==TemplateMatcher.Status.MATCH || previousStatus==TemplateMatcher.Status.MATCH)
                    grouped.put(c.scene,TemplateMatcher.Status.MATCH);
                else grouped.put(c.scene,TemplateMatcher.Status.NO_MATCH);
            }
            long end=clock.nowMs();
            if (end < previous || end-capturedAt > maxAgeMs) return invalid();
            List<SceneDecision.Evidence> evidence=new ArrayList<>();
            for (Map.Entry<String,TemplateMatcher.Status> group:grouped.entrySet())
                evidence.add(new SceneDecision.Evidence(group.getKey(),group.getValue(),capturedAt));
            SceneDecision.Result decision=SceneDecision.decide(grouped.keySet(),evidence,end,maxAgeMs);
            switch (decision.state) {
                case OBSERVED_SINGLE_CANDIDATE: return new Result(State.OBSERVED_SINGLE_CANDIDATE,decision.scene);
                case UNKNOWN: return new Result(State.UNKNOWN,null);
                case CONFLICT: return new Result(State.CONFLICT,null);
                default: return invalid();
            }
        } catch (RuntimeException ex) { return invalid(); }
    }
}
