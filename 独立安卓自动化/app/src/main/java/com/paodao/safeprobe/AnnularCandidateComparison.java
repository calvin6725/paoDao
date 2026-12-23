package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Disposable still-image raw candidate observations only, not a classifier or action permission.
 * Caller serializes access and keeps input arrays unchanged during calls. */
public final class AnnularCandidateComparison {
    private static final int MAX_CANDIDATES=4;
    private static final class Candidate {
        final String note; final AnnularMapReference reference; final OfflineAuditSession.SampleKey key;
        Candidate(String note,AnnularMapReference reference,OfflineAuditSession.SampleKey key) { this.note=note; this.reference=reference; this.key=key; }
    }
    public static final class Observation {
        public final int index; public final String note; public final AnnularCorrelation.Result result;
        private Observation(int index,String note,AnnularCorrelation.Result result) { this.index=index; this.note=note; this.result=result; }
    }
    private final List<Candidate> candidates=new ArrayList<>();
    public int size() { return candidates.size(); }
    public String noteAt(int index) { return candidates.get(index).note; }
    public void clear() { candidates.clear(); }
    /** Manual note is untrusted, optional, and never used for matching or scene selection. */
    public void add(int[] source,int width,int height,String note) {
        if (candidates.size()>=MAX_CANDIDATES) throw new IllegalArgumentException("最多4个小地图候选");
        if (note==null || note.length()>40) throw new IllegalArgumentException("人工备注最多40字符");
        for (int i=0;i<note.length();i++) if (Character.isISOControl(note.charAt(i))) throw new IllegalArgumentException("人工备注不能包含控制字符");
        AnnularMapReference reference=AnnularMapReference.create(source,width,height);
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(source,width,height);
        for (Candidate c:candidates) {
            if (c.key.equals(key)) throw new IllegalArgumentException("疑似重复候选来源画面");
            if (c.reference.hasSameCrop(reference)) throw new IllegalArgumentException("候选小地图局部完全相同，不能重复添加");
        }
        candidates.add(new Candidate(note.trim(),reference,key));
    }
    /** A failure from any candidate rejects the entire batch, never returns a partial list. */
    public List<Observation> compare(int[] target,int width,int height) {
        if (candidates.size()<2) throw new IllegalArgumentException("请先加入至少2个小地图候选");
        AnnularMapReference.TargetSample targetSample=AnnularMapReference.sampleTarget(target,width,height);
        for (Candidate c:candidates) if (targetSample.matches(c.key)) throw new IllegalArgumentException("疑似某候选来源画面，请换另一张截图");
        List<Observation> output=new ArrayList<>();
        for (int i=0;i<candidates.size();i++) {
            Candidate c=candidates.get(i);
            output.add(new Observation(i+1,c.note,c.reference.compareSample(targetSample)));
        }
        return Collections.unmodifiableList(output);
    }
}
