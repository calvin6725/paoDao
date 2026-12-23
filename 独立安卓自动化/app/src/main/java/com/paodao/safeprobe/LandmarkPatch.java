package com.paodao.safeprobe;

/** A manually cropped reference patch and source provenance, for static image diagnostics only. */
public final class LandmarkPatch {
    private final int[] pixels; private final int width,height,frameWidth,frameHeight,left,top;
    private final OfflineAuditSession.SampleKey source;
    public LandmarkPatch(int[] pixels,int width,int height,int frameWidth,int frameHeight,int left,int top,OfflineAuditSession.SampleKey source) {
        if (pixels==null || width<2 || height<2 || width>4096 || height>4096 || (long)width*height!=pixels.length || pixels.length>200000 ||
                frameWidth<1 || frameHeight<1 || frameWidth>4096 || frameHeight>4096 || (long)frameWidth*frameHeight>2000000 ||
                width>frameWidth || height>frameHeight || left<0 || top<0 || left>frameWidth-width || top>frameHeight-height || source==null)
            throw new IllegalArgumentException("实验模板或来源无效");
        for (int p:pixels) if ((p>>>24)!=255) throw new IllegalArgumentException("实验模板含透明像素");
        this.pixels=pixels.clone(); this.width=width; this.height=height; this.frameWidth=frameWidth; this.frameHeight=frameHeight;
        this.left=left; this.top=top; this.source=source;
    }
    boolean sameSource(LandmarkPatch other) {
        return other!=null && frameWidth==other.frameWidth && frameHeight==other.frameHeight && source.equals(other.source);
    }
    /** Verify both provenance and crop bytes, rather than trusting a caller-supplied fingerprint. */
    boolean matchesSourcePixels(int[] frame,int w,int h,OfflineAuditSession.SampleKey key) {
        if (w!=frameWidth || h!=frameHeight || !source.equals(key) || frame==null || frame.length!=(long)w*h) return false;
        for (int row=0;row<height;row++) for (int col=0;col<width;col++)
            if (pixels[row*width+col]!=frame[(top+row)*w+left+col]) return false;
        return true;
    }
    boolean overlaps(LandmarkPatch other) {
        return left<other.left+other.width && other.left<left+width && top<other.top+other.height && other.top<top+height;
    }
    int pixelCount() { return pixels.length; }
    int left() { return left; }
    int top() { return top; }
    int right() { return left+width; }
    int bottom() { return top+height; }
    long checkedWork(int radius) {
        if (radius<0 || radius>20) throw new IllegalArgumentException("偏移范围无效");
        long positions=(long)(Math.min(frameWidth-width,left+radius)-Math.max(0,left-radius)+1)
                *(Math.min(frameHeight-height,top+radius)-Math.max(0,top-radius)+1);
        return positions*width*height;
    }
    void validateTarget(int[] target,int targetWidth,int targetHeight) {
        if (targetWidth!=frameWidth || targetHeight!=frameHeight) throw new IllegalArgumentException("对照画面尺寸与来源不一致");
        OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(target,targetWidth,targetHeight);
        if (source.equals(key)) throw new IllegalArgumentException("疑似模板来源画面；请换另一张截图");
    }
    LandmarkCorrelation.Result compareValidated(int[] target,int targetWidth,int targetHeight,int radius) {
        return LandmarkCorrelation.comparePatch(new LandmarkCorrelation.Image(width,height,pixels),
                new LandmarkCorrelation.Image(targetWidth,targetHeight,target),left,top,radius);
    }
    LandmarkCorrelation.PreparedPatch prepare() {
        return LandmarkCorrelation.preparePatch(new LandmarkCorrelation.Image(width,height,pixels));
    }
    /** Verify actual target pixels, not a caller-supplied fingerprint. Does not establish sample independence. */
    public LandmarkCorrelation.Result compare(int[] target,int targetWidth,int targetHeight,int radius) {
        validateTarget(target,targetWidth,targetHeight);
        return compareValidated(target,targetWidth,targetHeight,radius);
    }
}
