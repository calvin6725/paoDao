package com.paodao.safeprobe;

/** Manual static-image gradient reference retaining only aggregate statistics, never pixels.
 * No scene classification, threshold, capture or action permission. The caller must keep input arrays unchanged. */
public final class SceneGradientGridReference {
    /** Four independent row-major observations; unavailable cells are not zero scores. */
    public static final class Comparison {
        private final SceneGradientGrid.Cell[] cells;
        private Comparison(SceneGradientGrid.Cell[] cells) { this.cells=cells.clone(); }
        public SceneGradientGrid.Cell cell(int index) {
            if (index<0 || index>=4) throw new IllegalArgumentException("网格编号无效");
            return cells[index];
        }
    }
    public final int width,height,left,top,right,bottom,step;
    private final SceneGradientGrid.Grid grid;
    private final OfflineAuditSession.SampleKey source;
    private SceneGradientGridReference(SceneGradientGrid.Grid grid,OfflineAuditSession.SampleKey source,
                                       int width,int height,int left,int top,int right,int bottom,int step) {
        this.grid=grid; this.source=source;
        this.width=width; this.height=height; this.left=left; this.top=top; this.right=right; this.bottom=bottom; this.step=step;
    }
    /** Captures only gradient statistics and a non-security source fingerprint. */
    public static SceneGradientGridReference create(int[] source,int width,int height,int left,int top,int right,int bottom,int step) {
        SceneGradientGrid.Grid grid=SceneGradientGrid.sample(source,width,height,left,top,right,bottom,step);
        return new SceneGradientGridReference(grid,OfflineAuditSession.fingerprint(source,width,height),width,height,left,top,right,bottom,step);
    }
    /** Fixed, unvalidated static-diagnostic region matching the existing center color experiment. */
    public static SceneGradientGridReference center(int[] source,int width,int height) {
        return create(source,width,height,width/4,height/6,width-width/4,height-height/3,4);
    }
    /** Caller must keep target pixels unchanged during comparison; independence is not established. */
    public Comparison compare(int[] target,int targetWidth,int targetHeight) {
        if (targetWidth!=width || targetHeight!=height) throw new IllegalArgumentException("对照画面尺寸与来源不一致");
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(target,targetWidth,targetHeight);
        if (source.equals(key)) throw new IllegalArgumentException("疑似梯度参考来源画面；请换另一张截图");
        SceneGradientGrid.Grid observed=SceneGradientGrid.sample(target,width,height,left,top,right,bottom,step);
        return new Comparison(SceneGradientGrid.intersections(grid,observed));
    }
}
