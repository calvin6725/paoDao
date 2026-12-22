package com.paodao.safeprobe;

import java.util.Set;
import java.util.HashMap;
import java.util.Map;

/** User-labeled static-file diagnostic counts; never proves real-world accuracy or permits execution. */
public final class RecognitionAudit {
    public enum Verdict { CORRECT_SCENE, CORRECT_NONE, FALSE_POSITIVE, WRONG_SCENE, MISSED_SCENE, INCONCLUSIVE }
    public static final int MAX_RECORDS=100;
    private final int[] counts=new int[Verdict.values().length];
    private int total;
    // Key is the user's expected label; null means an explicitly labeled negative sample.
    private final Map<String,int[]> perExpected=new HashMap<>();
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
        int[] group=perExpected.get(expected);
        if (group==null) { group=new int[Verdict.values().length]; perExpected.put(expected,group); }
        group[verdict.ordinal()]++; counts[verdict.ordinal()]++; total++; return verdict;
    }
    public int count(Verdict verdict) { return counts[verdict.ordinal()]; }
    /** Breakdowns group by the human label, not by the predicted scene. */
    public int countExpected(String expected,Verdict verdict) {
        if (verdict==null) throw new IllegalArgumentException("统计类别缺失");
        int[] group=perExpected.get(expected); return group==null ? 0 : group[verdict.ordinal()];
    }
    public int totalExpected(String expected) {
        int[] group=perExpected.get(expected); int sum=0;
        if (group!=null) for (int count:group) sum+=count;
        return sum;
    }
    public int total() { return total; }
    public void clear() { java.util.Arrays.fill(counts,0); perExpected.clear(); total=0; }
}
