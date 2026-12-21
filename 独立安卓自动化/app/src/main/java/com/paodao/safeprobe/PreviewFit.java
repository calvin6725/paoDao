package com.paodao.safeprobe;

/** Aspect-preserving image placement for a diagnostic preview; not a screen coordinate mapping. */
public final class PreviewFit {
    public final float scale, x, y;
    private PreviewFit(float scale,float x,float y) { this.scale=scale; this.x=x; this.y=y; }
    public static PreviewFit calculate(int imageWidth,int imageHeight,int viewWidth,int viewHeight) {
        if (imageWidth < 1 || imageHeight < 1 || viewWidth < 1 || viewHeight < 1) throw new IllegalArgumentException("Invalid dimensions");
        float scale=Math.min((float)viewWidth/imageWidth,(float)viewHeight/imageHeight);
        return new PreviewFit(scale,(viewWidth-imageWidth*scale)/2f,(viewHeight-imageHeight*scale)/2f);
    }
}
