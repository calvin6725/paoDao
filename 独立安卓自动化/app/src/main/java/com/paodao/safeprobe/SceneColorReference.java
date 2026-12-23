package com.paodao.safeprobe;

/** In-memory static-image color reference. Does not recognize scenes, capture, or operate devices. */
public final class SceneColorReference {
    public final int width,height,left,top,right,bottom,step,samples;
    private final SceneColorDistribution.Histogram histogram;
    private final OfflineAuditSession.SampleKey source;
    private SceneColorReference(int width,int height,int left,int top,int right,int bottom,int step,
                                SceneColorDistribution.Histogram histogram,OfflineAuditSession.SampleKey source) {
        this.width=width; this.height=height; this.left=left; this.top=top; this.right=right; this.bottom=bottom;
        this.step=step; this.histogram=histogram; this.source=source; this.samples=histogram.samples;
    }
    /** Captures only statistics and a non-security fingerprint, not the source pixels. */
    public static SceneColorReference create(int[] source,int width,int height,int left,int top,int right,int bottom,int step) {
        SceneColorDistribution.Histogram histogram=SceneColorDistribution.sample(source,width,height,left,top,right,bottom,step);
        return new SceneColorReference(width,height,left,top,right,bottom,step,histogram,OfflineAuditSession.fingerprint(source,width,height));
    }
    /** Fixed center region for the manual UI, not an optimized or validated recognition feature. */
    public static SceneColorReference center(int[] source,int width,int height) {
        if (width<4 || height<6) throw new IllegalArgumentException("画面太小，无法选择中心区域");
        return create(source,width,height,width/4,height/6,width-width/4,height-height/3,4);
    }
    /** Caller must keep target pixels unchanged during comparison; identity/independence is not established. */
    public double compare(int[] target,int targetWidth,int targetHeight) {
        if (targetWidth!=width || targetHeight!=height) throw new IllegalArgumentException("对照画面尺寸与来源不一致");
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(target,targetWidth,targetHeight);
        if (source.equals(key)) throw new IllegalArgumentException("疑似颜色参考来源画面；请换另一张截图");
        SceneColorDistribution.Histogram other=SceneColorDistribution.sample(target,width,height,left,top,right,bottom,step);
        return SceneColorDistribution.intersection(histogram,other);
    }
    // Package-private: only trusted locally sampled statistics, with source identity checked again per reference.
    double compareSample(OfflineAuditSession.SampleKey key,SceneColorDistribution.Histogram other) {
        if (key==null || other==null) throw new IllegalArgumentException("颜色统计缺失");
        if (source.equals(key)) throw new IllegalArgumentException("疑似颜色参考来源画面；请换另一张截图");
        return SceneColorDistribution.intersection(histogram,other);
    }
}
