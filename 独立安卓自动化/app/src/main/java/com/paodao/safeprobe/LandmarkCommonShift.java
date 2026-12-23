package com.paodao.safeprobe;

import java.util.List;

/** Static-image numerical experiment only; no capture, classification, threshold or input.
 * Caller serializes group access and must not mutate target during comparison. */
public final class LandmarkCommonShift {
    private static final long MAX_WORK=5_000_000L;
    public static final class Result {
        public final boolean available,boundary;
        public final int dx,dy,sampled,scored;
        public final double minimum;
        private final double[] scores;
        private Result(boolean available,boolean boundary,int dx,int dy,int sampled,int scored,double minimum,double[] scores) {
            this.available=available; this.boundary=boundary; this.dx=dx; this.dy=dy; this.sampled=sampled; this.scored=scored;
            this.minimum=minimum; this.scores=scores.clone();
        }
        public int size() { return scores.length; }
        public double scoreAt(int index) { if (!available) throw new IllegalStateException("没有共同可用结果"); return scores[index]; }
    }
    private LandmarkCommonShift() { }
    public static Result compare(LandmarkGroup group,int[] target,int width,int height,int radius,int step) {
        if (group==null || group.size()<2) throw new IllegalArgumentException("请先加入至少2块不重叠区域");
        if (radius<0 || radius>128 || step<1 || step>32 || radius%step!=0) throw new IllegalArgumentException("范围或步长无效");
        List<LandmarkPatch> patches=group.snapshot();
        patches.get(0).validateTarget(target,width,height);
        int minDx=Integer.MAX_VALUE,maxDx=Integer.MIN_VALUE,minDy=Integer.MAX_VALUE,maxDy=Integer.MIN_VALUE,xCount=0,yCount=0;
        long pixelCount=0; for (LandmarkPatch p:patches) pixelCount+=p.pixelCount();
        for (int d=-radius;d<=radius;d+=step) {
            boolean xFits=true,yFits=true;
            for (LandmarkPatch p:patches) {
                if (p.left()+d<0 || p.right()+d>width) xFits=false;
                if (p.top()+d<0 || p.bottom()+d>height) yFits=false;
            }
            if (xFits) { xCount++; minDx=Math.min(minDx,d); maxDx=Math.max(maxDx,d); }
            if (yFits) { yCount++; minDy=Math.min(minDy,d); maxDy=Math.max(maxDy,d); }
        }
        int sampled=xCount*yCount;
        if (pixelCount*sampled>MAX_WORK) throw new IllegalArgumentException("计算量超限，请缩小选区或减少区域");
        LandmarkCorrelation.PreparedPatch[] prepared=new LandmarkCorrelation.PreparedPatch[patches.size()];
        for (int i=0;i<prepared.length;i++) prepared[i]=patches.get(i).prepare();
        LandmarkCorrelation.Image image=new LandmarkCorrelation.Image(width,height,target);
        double best=-2; double[] bestScores=new double[patches.size()],current=new double[patches.size()];
        int bestX=0,bestY=0,scored=0;
        for (int dy=minDy;dy<=maxDy;dy+=step) for (int dx=minDx;dx<=maxDx;dx+=step) {
            boolean available=true; double minimum=Double.POSITIVE_INFINITY;
            for (int i=0;i<patches.size();i++) {
                LandmarkPatch patch=patches.get(i);
                double score=LandmarkCorrelation.scorePrepared(prepared[i],image,patch.left()+dx,patch.top()+dy);
                if (Double.isNaN(score)) { available=false; break; }
                current[i]=score; minimum=Math.min(minimum,score);
            }
            if (!available) continue;
            scored++;
            if (minimum>best) { best=minimum; bestX=dx; bestY=dy; System.arraycopy(current,0,bestScores,0,current.length); }
        }
        boolean available=scored>0;
        boolean boundary=available && radius>0 && (bestX==minDx || bestX==maxDx || bestY==minDy || bestY==maxDy);
        return new Result(available,boundary,bestX,bestY,sampled,scored,available ? best : Double.NaN,bestScores);
    }
}
