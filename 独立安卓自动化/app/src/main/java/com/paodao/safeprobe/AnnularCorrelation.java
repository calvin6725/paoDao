package com.paodao.safeprobe;

import java.util.Arrays;

/** Bounded static annular luma correlation; no capture, scene decision, thresholds or input.
 * Caller must keep both arrays unchanged during comparison. Does not establish sample provenance. */
public final class AnnularCorrelation {
    private static final long MAX_PIXELS=2_000_000L,MAX_WORK=5_000_000L;
    private static final double MIN_VARIANCE=25.0;
    public static final class Result {
        public final boolean available,boundary;
        public final double score;
        public final int dx,dy,samples,positions,scored;
        private Result(boolean available,boolean boundary,double score,int dx,int dy,int samples,int positions,int scored) {
            this.available=available; this.boundary=boundary; this.score=score; this.dx=dx; this.dy=dy;
            this.samples=samples; this.positions=positions; this.scored=scored;
        }
    }
    private AnnularCorrelation() { }
    private static int luma(int p) {
        if ((p>>>24)!=255) throw new IllegalArgumentException("图片含透明像素");
        return (77*((p>>>16)&255)+150*((p>>>8)&255)+29*(p&255))>>>8;
    }
    /** Mask is innerRadius <= distance <= outerRadius on a fixed grid; search offsets are whole pixels.
     * The entire mask and search window must fit both frames. The maximum is exploratory only. */
    public static Result compare(int[] source,int[] target,int width,int height,int cx,int cy,
                                 int innerRadius,int outerRadius,int sampleStep,int searchRadius) {
        if (source==null || target==null || width<1 || height<1 || width>4096 || height>4096 ||
                (long)width*height>MAX_PIXELS || source.length!=(long)width*height || target.length!=(long)width*height ||
                innerRadius<0 || outerRadius<2 || outerRadius>96 || innerRadius>=outerRadius ||
                sampleStep<1 || sampleStep>8 || searchRadius<0 || searchRadius>8 ||
                cx<outerRadius+searchRadius || cy<outerRadius+searchRadius ||
                cx>=width-outerRadius-searchRadius || cy>=height-outerRadius-searchRadius)
            throw new IllegalArgumentException("图片、掩膜或搜索范围无效");
        if (Arrays.equals(source,target)) throw new IllegalArgumentException("来源和对照完整像素相同");
        int maxSide=2*outerRadius+1,capacity=maxSide*maxSide;
        int[] xs=new int[capacity],ys=new int[capacity],values=new int[capacity];
        int n=0,inner2=innerRadius*innerRadius,outer2=outerRadius*outerRadius;
        double sum=0,sum2=0;
        for (int y=-outerRadius;y<=outerRadius;y+=sampleStep) for (int x=-outerRadius;x<=outerRadius;x+=sampleStep) {
            int distance=x*x+y*y; if (distance<inner2 || distance>outer2) continue;
            int value=luma(source[(cy+y)*width+cx+x]); xs[n]=x; ys[n]=y; values[n++]=value; sum+=value; sum2+=(double)value*value;
        }
        int positions=(2*searchRadius+1)*(2*searchRadius+1);
        if (n<8 || (long)n*positions>MAX_WORK) throw new IllegalArgumentException("有效采样不足或计算量超限");
        double variance=sum2-sum*sum/n;
        if (variance/n<MIN_VARIANCE) return new Result(false,false,Double.NaN,0,0,n,positions,0);
        double best=-2; int bestX=0,bestY=0,scored=0;
        for (int dy=-searchRadius;dy<=searchRadius;dy++) for (int dx=-searchRadius;dx<=searchRadius;dx++) {
            double t=0,t2=0,cross=0;
            for (int i=0;i<n;i++) { int v=luma(target[(cy+ys[i]+dy)*width+cx+xs[i]+dx]); t+=v; t2+=(double)v*v; cross+=(double)values[i]*v; }
            double tv=t2-t*t/n; if (tv/n<MIN_VARIANCE) continue;
            double value=Math.max(-1,Math.min(1,(cross-sum*t/n)/Math.sqrt(variance*tv))); scored++;
            if (value>best) { best=value; bestX=dx; bestY=dy; }
        }
        boolean available=scored>0;
        return new Result(available,available && searchRadius>0 && (Math.abs(bestX)==searchRadius || Math.abs(bestY)==searchRadius),
                available ? best : Double.NaN,bestX,bestY,n,positions,scored);
    }
}
