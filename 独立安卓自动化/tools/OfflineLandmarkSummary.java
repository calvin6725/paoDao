package com.paodao.safeprobe;

/** Descriptive statistics only, not a scene decision, likelihood, or action permission. */
final class OfflineLandmarkSummary {
    static final class Snapshot {
        final int total,available,minDx,maxDx,minDy,maxDy;
        final boolean complete;
        final double minimumScore;
        Snapshot(int total,int available,boolean complete,double minimumScore,int minDx,int maxDx,int minDy,int maxDy) {
            this.total=total; this.available=available; this.complete=complete; this.minimumScore=minimumScore;
            this.minDx=minDx; this.maxDx=maxDx; this.minDy=minDy; this.maxDy=maxDy;
        }
    }
    private int total,available,minDx=Integer.MAX_VALUE,maxDx=Integer.MIN_VALUE,minDy=Integer.MAX_VALUE,maxDy=Integer.MIN_VALUE;
    private double minimumScore=Double.POSITIVE_INFINITY;
    void add(int sourceX,int sourceY,OfflineLandmarkProbe.Result result) {
        if (sourceX<0 || sourceY<0 || sourceX>4096 || sourceY>4096 || result==null || total>=8)
            throw new IllegalArgumentException("选区统计无效");
        if (result.available && (result.x<0 || result.x>4096 || result.y<0 || result.y>4096 || result.positions<1 ||
                !Double.isFinite(result.score) || result.score < -1 || result.score > 1)) throw new IllegalArgumentException("选区结果无效");
        total++;
        if (!result.available) return;
        int dx=result.x-sourceX,dy=result.y-sourceY;
        available++; minimumScore=Math.min(minimumScore,result.score);
        minDx=Math.min(minDx,dx); maxDx=Math.max(maxDx,dx); minDy=Math.min(minDy,dy); maxDy=Math.max(maxDy,dy);
    }
    Snapshot snapshot(boolean disjointSourceRegions) {
        boolean complete=disjointSourceRegions && total>=2 && available==total;
        return complete ? new Snapshot(total,available,true,minimumScore,minDx,maxDx,minDy,maxDy)
                : new Snapshot(total,available,false,Double.NaN,0,0,0,0);
    }
}
