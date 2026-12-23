package com.paodao.safeprobe;

/** Static image reference retaining only color statistics and a non-security fingerprint, never pixels.
 * No capture, classification or action permission. Caller must keep source and target arrays unchanged during calls. */
public final class SceneColorGridReference {
    public static final class Comparison {
        public final double overall;
        private final double[] cells;
        private Comparison(double overall,double[] cells) { this.overall=overall; this.cells=cells.clone(); }
        /** Row-major: left top, right top, left bottom, right bottom. */
        public double cell(int index) {
            if (index<0 || index>=cells.length) throw new IllegalArgumentException("网格编号无效");
            return cells[index];
        }
    }
    /** Locally constructed target statistics; no target pixels retained. */
    static final class TargetSample {
        private final int width,height,left,top,right,bottom,step;
        private final OfflineAuditSession.SampleKey key;
        private final SceneColorDistribution.Histogram overall;
        private final SceneColorGrid.Grid grid;
        private TargetSample(SceneColorGridReference ref,OfflineAuditSession.SampleKey key,
                             SceneColorDistribution.Histogram overall,SceneColorGrid.Grid grid) {
            width=ref.width; height=ref.height; left=ref.left; top=ref.top; right=ref.right; bottom=ref.bottom; step=ref.step;
            this.key=key; this.overall=overall; this.grid=grid;
        }
    }
    public final int width,height,left,top,right,bottom,step,samples;
    private final SceneColorReference overall;
    private final SceneColorGrid.Grid grid;
    private SceneColorGridReference(SceneColorReference overall,SceneColorGrid.Grid grid) {
        this.overall=overall; this.grid=grid;
        width=overall.width; height=overall.height; left=overall.left; top=overall.top;
        right=overall.right; bottom=overall.bottom; step=overall.step; samples=overall.samples;
    }
    /** Manual static image region; left/top inclusive, right/bottom exclusive. No scene decision. */
    public static SceneColorGridReference create(int[] source,int width,int height,int left,int top,int right,int bottom,int step) {
        SceneColorReference overall=SceneColorReference.create(source,width,height,left,top,right,bottom,step);
        SceneColorGrid.Grid grid=SceneColorGrid.sample(source,width,height,left,top,right,bottom,step);
        return new SceneColorGridReference(overall,grid);
    }
    /** Same fixed, unvalidated center region as the existing static color reference. */
    public static SceneColorGridReference center(int[] source,int width,int height) {
        SceneColorReference overall=SceneColorReference.center(source,width,height);
        SceneColorGrid.Grid grid=SceneColorGrid.sample(source,width,height,overall.left,overall.top,overall.right,overall.bottom,overall.step);
        return new SceneColorGridReference(overall,grid);
    }
    /** Different fingerprint is only a heuristic; it cannot establish sample independence or identity. */
    public Comparison compare(int[] target,int targetWidth,int targetHeight) {
        return compareSample(sampleTarget(target,targetWidth,targetHeight));
    }
    /** Capture one target's immutable statistics for references with exactly the same configuration. */
    TargetSample sampleTarget(int[] target,int targetWidth,int targetHeight) {
        if (targetWidth!=width || targetHeight!=height) throw new IllegalArgumentException("对照画面尺寸与来源不一致");
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(target,targetWidth,targetHeight);
        SceneColorDistribution.Histogram histogram=SceneColorDistribution.sample(target,width,height,left,top,right,bottom,step);
        SceneColorGrid.Grid targetGrid=SceneColorGrid.sample(target,width,height,left,top,right,bottom,step);
        return new TargetSample(this,key,histogram,targetGrid);
    }
    Comparison compareSample(TargetSample target) {
        if (target==null || width!=target.width || height!=target.height || left!=target.left || top!=target.top ||
                right!=target.right || bottom!=target.bottom || step!=target.step)
            throw new IllegalArgumentException("颜色网格配置不一致");
        double score=overall.compareSample(target.key,target.overall);
        return new Comparison(score,SceneColorGrid.intersections(grid,target.grid));
    }
}
