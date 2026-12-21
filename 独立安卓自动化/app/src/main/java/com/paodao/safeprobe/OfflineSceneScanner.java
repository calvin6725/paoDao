package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.HashSet;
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
        private final String name;
        private final int[] pixels;
        private final int width, height, left, top, right, bottom, threshold, margin;
        public Candidate(String name, int[] pixels, int width, int height, int left, int top, int right, int bottom, int threshold, int margin) {
            if (pixels == null || width < 1 || height < 1 || (long) width * height != pixels.length || pixels.length > 200000)
                throw new IllegalArgumentException("Invalid template");
            this.name=name; this.pixels=pixels.clone(); this.width=width; this.height=height;
            this.left=left; this.top=top; this.right=right; this.bottom=bottom; this.threshold=threshold; this.margin=margin;
        }
    }
    private static final long MAX_TOTAL_WORK=5_000_000L;
    private OfflineSceneScanner() { }
    private static Result invalid() { return new Result(State.INVALID_OR_EXPIRED,null); }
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
            Set<String> names=new HashSet<>(); long work=0;
            for (Candidate c : specs) {
                if (c == null || c.name == null || c.name.isEmpty() || !c.name.equals(c.name.trim()) || c.name.length() > 64 ||
                        !names.add(c.name) || c.left < 0 || c.top < 0 || c.right > width || c.bottom > height ||
                        c.left >= c.right || c.top >= c.bottom || c.width > c.right-c.left || c.height > c.bottom-c.top ||
                        c.threshold < 0 || c.threshold > 10000 || c.margin < 0 || c.margin > 10000) return invalid();
                for (int i=0;i<c.name.length();i++) if (Character.isISOControl(c.name.charAt(i))) return invalid();
                long positions=(long)(c.right-c.left-c.width+1)*(c.bottom-c.top-c.height+1);
                long pixels=(long)c.width*c.height;
                if (positions > (MAX_TOTAL_WORK-work)/pixels) return invalid();
                work += positions*pixels;
            }
            int[] image=frame.clone();
            List<SceneDecision.Evidence> evidence=new ArrayList<>();
            long previous=start;
            for (Candidate c : specs) {
                long now=clock.nowMs();
                if (now < previous || now-capturedAt > maxAgeMs) return invalid();
                previous=now;
                TemplateMatcher.Result match=TemplateMatcher.find(image,width,height,c.pixels,c.width,c.height,
                        c.left,c.top,c.right,c.bottom,capturedAt,now,maxAgeMs,c.threshold,c.margin);
                evidence.add(new SceneDecision.Evidence(c.name,match.status,capturedAt));
            }
            long end=clock.nowMs();
            if (end < previous || end-capturedAt > maxAgeMs) return invalid();
            SceneDecision.Result decision=SceneDecision.decide(names,evidence,end,maxAgeMs);
            switch (decision.state) {
                case OBSERVED_SINGLE_CANDIDATE: return new Result(State.OBSERVED_SINGLE_CANDIDATE,decision.scene);
                case UNKNOWN: return new Result(State.UNKNOWN,null);
                case CONFLICT: return new Result(State.CONFLICT,null);
                default: return invalid();
            }
        } catch (RuntimeException ex) { return invalid(); }
    }
}
