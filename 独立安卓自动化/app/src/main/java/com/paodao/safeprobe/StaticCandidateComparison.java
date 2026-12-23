package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-memory, still-image-only multi-candidate raw observations. No scene decision or action.
 * Caller serializes access and keeps supplied pixels unchanged while methods execute. */
public final class StaticCandidateComparison {
    private static final int MAX_CANDIDATES=4,RADIUS=128,STEP=8;
    private static final long MAX_CANDIDATE_WORK=5_000_000L,MAX_TOTAL_WORK=10_000_000L;
    private static final class Candidate {
        final LandmarkGroup group; final SceneColorGridReference color;
        final OfflineAuditSession.SampleKey key; final String note;
        Candidate(LandmarkGroup group,SceneColorGridReference color,OfflineAuditSession.SampleKey key,String note) {
            this.group=group; this.color=color; this.key=key; this.note=note;
        }
    }
    public static final class Observation {
        public final int index;
        /** User-entered note only; not a scene label or a recognition result. */
        public final String note;
        public final double colorIntersection;
        public final LandmarkCommonShift.Result landmark;
        private final SceneColorGridReference.Comparison color;
        private final int[][] bounds;
        private Observation(int index,String note,SceneColorGridReference.Comparison color,LandmarkCommonShift.Result landmark,LandmarkGroup group) {
            this.index=index; this.note=note; this.color=color; this.colorIntersection=color.overall; this.landmark=landmark;
            bounds=new int[group.size()][];
            for (int i=0;i<bounds.length;i++) bounds[i]=group.boundsAt(i);
        }
        /** Source coordinates [left,top,right,bottom), independent of current group and target offset. */
        public int[] sourceBoundsAt(int index) { return bounds[index].clone(); }
        /** Left top, right top, left bottom, right bottom; raw data only, never a scene decision. */
        public double colorCellIntersection(int index) { return color.cell(index); }
    }
    private final List<Candidate> candidates=new ArrayList<>();
    private long totalWork;
    public int size() { return candidates.size(); }
    /** Candidate and region indexes are zero based. Returned bounds are a copy. */
    public String noteAt(int candidate) { return candidates.get(candidate).note; }
    public int regionCountAt(int candidate) { return candidates.get(candidate).group.size(); }
    public int[] sourceBoundsAt(int candidate,int region) { return candidates.get(candidate).group.boundsAt(region); }
    public void clear() { candidates.clear(); totalWork=0; }
    /** Copies immutable cropped patches and color statistics, not the source frame. */
    public void add(int[] source,int width,int height,LandmarkGroup group) { add(source,width,height,group,""); }
    /** Optional manual note; no validation of its truth or meaning, never used in comparison. */
    public void add(int[] source,int width,int height,LandmarkGroup group,String note) {
        if (note==null || note.length()>40) throw new IllegalArgumentException("人工备注最多40字符");
        for (int i=0;i<note.length();i++) if (Character.isISOControl(note.charAt(i)))
            throw new IllegalArgumentException("人工备注不能包含控制字符");
        note=note.trim();
        if (candidates.size()>=MAX_CANDIDATES) throw new IllegalArgumentException("最多4个静态实验候选");
        if (group==null || group.size()<2) throw new IllegalArgumentException("请先从当前画面加入至少2块不重叠区域");
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(source,width,height);
        for (Candidate c:candidates) {
            if (c.color.width!=width || c.color.height!=height) throw new IllegalArgumentException("所有候选画面尺寸须一致");
            if (c.key.equals(key)) throw new IllegalArgumentException("疑似重复候选来源画面");
        }
        LandmarkGroup copy=new LandmarkGroup(); long pixels=0;
        for (LandmarkPatch patch:group.snapshot()) {
            if (!patch.matchesSourcePixels(source,width,height,key)) throw new IllegalArgumentException("区域与当前来源画面不一致，请重新裁剪");
            copy.add(patch); pixels+=patch.pixelCount();
        }
        // Conservative preflight, even if image edges would clip some sampled positions.
        long side=2L*RADIUS/STEP+1,work=side*side*pixels;
        if (work>MAX_CANDIDATE_WORK || work>MAX_TOTAL_WORK-totalWork)
            throw new IllegalArgumentException("候选计算量超限，请缩小区域或减少候选");
        SceneColorGridReference color=SceneColorGridReference.center(source,width,height);
        candidates.add(new Candidate(copy,color,key,note)); totalWork+=work;
    }
    /** All candidates are observed; never ranks, combines scores, picks a label or asserts independence. */
    public List<Observation> compare(int[] target,int width,int height) {
        if (candidates.size()<2) throw new IllegalArgumentException("请先加入至少2个候选");
        OfflineAuditSession.SampleKey targetKey=OfflineAuditSession.fingerprint(target,width,height);
        for (Candidate c:candidates) {
            if (width!=c.color.width || height!=c.color.height) throw new IllegalArgumentException("对照画面尺寸与候选不一致");
            if (c.key.equals(targetKey)) throw new IllegalArgumentException("疑似某候选来源画面，请换另一张截图");
        }
        // All references use the same center configuration. Sample target colors once per batch.
        SceneColorGridReference.TargetSample targetColors=candidates.get(0).color.sampleTarget(target,width,height);
        List<Observation> observations=new ArrayList<>();
        for (int i=0;i<candidates.size();i++) {
            Candidate c=candidates.get(i);
            SceneColorGridReference.Comparison color=c.color.compareSample(targetColors);
            LandmarkCommonShift.Result landmarks=LandmarkCommonShift.compare(c.group,target,width,height,RADIUS,STEP);
            observations.add(new Observation(i+1,c.note,color,landmarks,c.group));
        }
        return Collections.unmodifiableList(observations);
    }
}
