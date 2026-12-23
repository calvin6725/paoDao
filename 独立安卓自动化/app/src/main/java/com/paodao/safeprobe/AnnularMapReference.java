package com.paodao.safeprobe;

import java.util.Arrays;

/** Disposable, still-image-only preset for exploratory 1280x579 minimap correlation.
 * Retains only a bounded crop and a non-security fingerprint; no classification, capture or device input.
 * Caller must keep the input frame unchanged during each call. */
public final class AnnularMapReference {
    private static final int WIDTH=1280,HEIGHT=579,CX=166,CY=115,INNER=16,OUTER=60,STEP=2,SEARCH=4;
    private static final int HALF=OUTER+SEARCH,SIDE=2*HALF+1;
    /** Internal immutable target snapshot; contains only one bounded crop and a fingerprint. */
    static final class TargetSample {
        private final int[] crop; private final OfflineAuditSession.SampleKey key;
        private TargetSample(int[] crop,OfflineAuditSession.SampleKey key) { this.crop=crop; this.key=key; }
        boolean matches(OfflineAuditSession.SampleKey source) { return key.equals(source); }
    }
    private final int[] crop;
    private final OfflineAuditSession.SampleKey sourceKey;
    private AnnularMapReference(int[] crop,OfflineAuditSession.SampleKey sourceKey) { this.crop=crop; this.sourceKey=sourceKey; }
    private static void validate(int[] pixels,int width,int height) {
        if (width!=WIDTH || height!=HEIGHT || pixels==null || pixels.length!=(long)WIDTH*HEIGHT)
            throw new IllegalArgumentException("环形预设仅支持1280×579图片，且尺寸必须与参考一致");
    }
    private static int[] crop(int[] pixels) {
        int[] result=new int[SIDE*SIDE];
        for (int y=0;y<SIDE;y++) System.arraycopy(pixels,(CY-HALF+y)*WIDTH+CX-HALF,result,y*SIDE,SIDE);
        for (int pixel:result) if ((pixel>>>24)!=255) throw new IllegalArgumentException("参考区域含透明像素");
        return result;
    }
    /** Stores only a 129x129 crop; cannot authenticate its location, identity or independence. */
    public static AnnularMapReference create(int[] source,int width,int height) {
        validate(source,width,height);
        return new AnnularMapReference(crop(source),OfflineAuditSession.fingerprint(source,width,height));
    }
    /** Exact crop equality is a conservative duplicate check, not evidence of distinct locations. */
    boolean hasSameCrop(AnnularMapReference other) {
        return other!=null && Arrays.equals(crop,other.crop);
    }
    /** Returns only raw numbers for a distinct still image. No label or choice is produced. */
    public AnnularCorrelation.Result compare(int[] target,int width,int height) {
        return compareSample(sampleTarget(target,width,height));
    }
    /** One immutable snapshot may be reused across candidates with this exact fixed preset. */
    static TargetSample sampleTarget(int[] target,int width,int height) {
        validate(target,width,height);
        return new TargetSample(crop(target),OfflineAuditSession.fingerprint(target,width,height));
    }
    AnnularCorrelation.Result compareSample(TargetSample target) {
        if (target==null) throw new IllegalArgumentException("对照画面缺失");
        if (target.matches(sourceKey)) throw new IllegalArgumentException("疑似参考来源画面，请换另一张截图");
        if (Arrays.equals(crop,target.crop)) throw new IllegalArgumentException("参考局部像素重复，不能作为对照");
        return AnnularCorrelation.compare(crop,target.crop,SIDE,SIDE,HALF,HALF,INNER,OUTER,STEP,SEARCH);
    }
}
