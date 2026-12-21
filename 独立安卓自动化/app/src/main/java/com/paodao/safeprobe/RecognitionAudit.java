package com.paodao.safeprobe;

import java.util.Set;

/** User-labeled static-file diagnostic counts; never proves real-world accuracy or permits execution. */
public final class RecognitionAudit {
    public enum Verdict { CORRECT_SCENE, CORRECT_NONE, FALSE_POSITIVE, WRONG_SCENE, MISSED_SCENE, INCONCLUSIVE }
    public static final int MAX_RECORDS=100;
    private final int[] counts=new int[Verdict.values().length];
    private int total;
    /** expected == null means user labels frame as belonging to none of the configured scenes. */
    public Verdict record(Set<String> candidates,String expected,OfflineSceneScanner.State state,String observed) {
        if (total >= MAX_RECORDS) throw new IllegalArgumentException("最多记录100次，请先清空统计");
        if (candidates == null || candidates.isEmpty() || state == null || (expected != null && !candidates.contains(expected)))
            throw new IllegalArgumentException("人工标注或候选无效");
        if (state == OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE) {
            if (observed == null || !candidates.contains(observed)) throw new IllegalArgumentException("识别结果无效");
        } else if (observed != null) throw new IllegalArgumentException("非唯一结果不能包含场景");
        Verdict verdict;
        if (state == OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE)
            verdict=expected == null ? Verdict.FALSE_POSITIVE : expected.equals(observed) ? Verdict.CORRECT_SCENE : Verdict.WRONG_SCENE;
        else if (state == OfflineSceneScanner.State.UNKNOWN)
            verdict=expected == null ? Verdict.CORRECT_NONE : Verdict.MISSED_SCENE;
        else verdict=Verdict.INCONCLUSIVE;
        counts[verdict.ordinal()]++; total++; return verdict;
    }
    public int count(Verdict verdict) { return counts[verdict.ordinal()]; }
    public int total() { return total; }
    public void clear() { java.util.Arrays.fill(counts,0); total=0; }
}
