package com.paodao.safeprobe;

/** Bounded correlation over caller-supplied opaque pixels. No capture, classification or input.
 * Image holds the caller's array by reference; callers must not mutate it during compare.
 * The algorithm retains no static copies after returning; discard Image to release its reference.
 * Diagnostic scores do not prove scene identity, evidence independence or permit actions. */
public final class LandmarkCorrelation {
    private static final long MAX_PIXELS=2_000_000L, MAX_WORK=5_000_000L;
    private static final double MIN_VARIANCE=25.0;
    public static final class Image {
        final int width,height; final int[] pixels;
        public Image(int width,int height,int[] pixels) { this.width=width; this.height=height; this.pixels=pixels; }
    }
    public static final class Result {
        public final boolean available,atSearchBoundary; public final double score; public final int x,y,positions;
        private Result(boolean available,double score,int x,int y,int positions,boolean atSearchBoundary) {
            this.available=available; this.score=score; this.x=x; this.y=y; this.positions=positions; this.atSearchBoundary=atSearchBoundary;
        }
    }
    /** Immutable precomputed luminance; scoped to a single bounded comparison. */
    static final class PreparedPatch {
        private final int width,height,n; private final int[] values; private final double sum,variance;
        PreparedPatch(int width,int height,int[] values,double sum,double variance) {
            this.width=width; this.height=height; this.n=width*height; this.values=values; this.sum=sum; this.variance=variance;
        }
    }
    private LandmarkCorrelation() { }
    private static int luminance(int pixel) {
        if ((pixel>>>24)!=255) throw new IllegalArgumentException("图片含透明像素");
        return (77*((pixel>>>16)&255)+150*((pixel>>>8)&255)+29*(pixel&255))>>>8;
    }
    private static void validImage(Image image) {
        if (image==null || image.pixels==null || image.width<1 || image.height<1 || image.width>4096 || image.height>4096 ||
                (long)image.width*image.height>MAX_PIXELS || image.pixels.length!=(long)image.width*image.height)
            throw new IllegalArgumentException("图片尺寸无效");
    }
    /** Two full frames of the same dimensions. Scores are diagnostic, not scene identity. */
    public static Result compare(Image source,Image target,int left,int top,int right,int bottom,int radius) {
        validImage(source); validImage(target);
        if (source.width!=target.width || source.height!=target.height) throw new IllegalArgumentException("图片尺寸不同");
        if (left<0 || top<0 || right>source.width || bottom>source.height || right<=left || bottom<=top)
            throw new IllegalArgumentException("选区或偏移范围无效");
        return compareRegion(source,left,top,right-left,bottom-top,target,left,top,radius);
    }
    /** A previously cropped patch and its reference position. Caller verifies original frame dimensions/provenance. */
    public static Result comparePatch(Image patch,Image target,int referenceX,int referenceY,int radius) {
        validImage(patch); validImage(target);
        return compareRegion(patch,0,0,patch.width,patch.height,target,referenceX,referenceY,radius);
    }
    private static Result compareRegion(Image source,int sourceX,int sourceY,int w,int h,Image target,int left,int top,int radius) {
        if (w<2 || h<2 || radius<0 || radius>20 || left<0 || top<0 || w>target.width || h>target.height ||
                left>target.width-w || top>target.height-h) throw new IllegalArgumentException("选区或偏移范围无效");
        int minX=Math.max(0,left-radius),maxX=Math.min(target.width-w,left+radius);
        int minY=Math.max(0,top-radius),maxY=Math.min(target.height-h,top+radius);
        int positions=(maxX-minX+1)*(maxY-minY+1), n=w*h;
        if ((long)positions*n>MAX_WORK) throw new IllegalArgumentException("计算量超限，请缩小选区或偏移");
        PreparedPatch prepared=prepareRegion(source,sourceX,sourceY,w,h);
        if (prepared.variance/prepared.n<MIN_VARIANCE) return new Result(false,Double.NaN,-1,-1,0,false);
        double best=-2; int bestX=-1,bestY=-1,valid=0;
        for (int y=minY;y<=maxY;y++) for (int x=minX;x<=maxX;x++) {
            double score=scoreUnchecked(prepared,target,x,y);
            if (Double.isNaN(score)) continue;
            valid++;
            if (score>best) { best=score; bestX=x; bestY=y; }
        }
        return valid==0 ? new Result(false,Double.NaN,-1,-1,0,false) : new Result(true,best,bestX,bestY,valid,
                radius>0 && (bestX==minX || bestX==maxX || bestY==minY || bestY==maxY));
    }
    private static PreparedPatch prepareRegion(Image source,int sourceX,int sourceY,int w,int h) {
        int n=w*h; int[] template=new int[n]; double sum=0,sum2=0; int k=0;
        for (int y=sourceY;y<sourceY+h;y++) for (int x=sourceX;x<sourceX+w;x++) {
            int value=luminance(source.pixels[y*source.width+x]); template[k++]=value; sum+=value; sum2+=(double)value*value;
        }
        return new PreparedPatch(w,h,template,sum,sum2-sum*sum/n);
    }
    static PreparedPatch preparePatch(Image patch) {
        validImage(patch);
        if (patch.width<2 || patch.height<2) throw new IllegalArgumentException("选区无效");
        return prepareRegion(patch,0,0,patch.width,patch.height);
    }
    /** Returns NaN for low texture. Target pixels must remain unchanged during the comparison. */
    static double scorePrepared(PreparedPatch patch,Image target,int x,int y) {
        validImage(target);
        if (patch==null || x<0 || y<0 || patch.width>target.width || patch.height>target.height ||
                x>target.width-patch.width || y>target.height-patch.height) throw new IllegalArgumentException("选区无效");
        return scoreUnchecked(patch,target,x,y);
    }
    private static double scoreUnchecked(PreparedPatch patch,Image target,int x,int y) {
        if (patch.variance/patch.n<MIN_VARIANCE) return Double.NaN;
        double targetSum=0,targetSum2=0,cross=0; int k=0;
        for (int row=0;row<patch.height;row++) for (int col=0;col<patch.width;col++) {
            int value=luminance(target.pixels[(y+row)*target.width+x+col]);
            targetSum+=value; targetSum2+=(double)value*value; cross+=(double)patch.values[k++]*value;
        }
        double targetVariance=targetSum2-targetSum*targetSum/patch.n;
        if (targetVariance/patch.n<MIN_VARIANCE) return Double.NaN;
        double score=(cross-patch.sum*targetSum/patch.n)/Math.sqrt(patch.variance*targetVariance);
        return Math.max(-1,Math.min(1,score));
    }

}
