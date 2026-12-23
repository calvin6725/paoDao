package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.List;

/** In-memory still-image numerical exploration, not scene recognition or permission to act.
 * Caller serializes access, and must not mutate target pixels during comparison. */
public final class LandmarkGroup {
    private static final int MAX_REGIONS=4, MAX_PIXELS=200000;
    private static final long MAX_REGION_WORK=5_000_000L,MAX_TOTAL_WORK=8_000_000L;
    private final List<LandmarkPatch> patches=new ArrayList<>();
    private int pixels;
    public static final class Result {
        public final boolean complete; public final int total,scored,minDx,maxDx,minDy,maxDy;
        public final double minimumScore;
        private final double[] scores;
        private final int[] dx,dy;
        private final boolean[] boundary;
        private Result(boolean complete,int total,int scored,double minimumScore,int minDx,int maxDx,int minDy,int maxDy,double[] scores,int[] dx,int[] dy,boolean[] boundary) {
            this.complete=complete; this.total=total; this.scored=scored; this.minimumScore=minimumScore;
            this.minDx=minDx; this.maxDx=maxDx; this.minDy=minDy; this.maxDy=maxDy; this.scores=scores.clone(); this.dx=dx.clone(); this.dy=dy.clone(); this.boundary=boundary.clone();
        }
        public double scoreAt(int index) { return scores[index]; }
        public boolean availableAt(int index) { return !Double.isNaN(scores[index]); }
        public boolean atSearchBoundaryAt(int index) { if (!availableAt(index)) throw new IllegalStateException("该区域无可用位置"); return boundary[index]; }
        public int dxAt(int index) { if (!availableAt(index)) throw new IllegalStateException("该区域无可用偏移"); return dx[index]; }
        public int dyAt(int index) { if (!availableAt(index)) throw new IllegalStateException("该区域无可用偏移"); return dy[index]; }
    }
    public int size() { return patches.size(); }
    List<LandmarkPatch> snapshot() { return new ArrayList<>(patches); }
    /** Source rectangle, right and bottom exclusive, in insertion order. */
    public int[] boundsAt(int index) {
        LandmarkPatch patch=patches.get(index);
        return new int[]{patch.left(),patch.top(),patch.right(),patch.bottom()};
    }
    /** Remove the most recently added region, returning false when the group is empty. */
    public boolean removeLast() {
        if (patches.isEmpty()) return false;
        LandmarkPatch removed=patches.remove(patches.size()-1);
        pixels-=removed.pixelCount();
        return true;
    }
    public void clear() { patches.clear(); pixels=0; }
    public void add(LandmarkPatch patch) {
        if (patch==null) throw new IllegalArgumentException("请先从来源画面裁剪实验模板");
        if (patches.size()>=MAX_REGIONS) throw new IllegalArgumentException("多区域实验最多4块");
        if (patch.pixelCount()>MAX_PIXELS-pixels) throw new IllegalArgumentException("多区域模板总像素超限");
        for (LandmarkPatch old:patches) {
            if (!old.sameSource(patch)) throw new IllegalArgumentException("请使用同一张来源图裁剪所有区域");
            if (old.overlaps(patch)) throw new IllegalArgumentException("来源选区不能重叠");
        }
        patches.add(patch); pixels+=patch.pixelCount();
    }
    /** An invalid or missing region never becomes a complete aggregate; no scene label is produced. */
    public Result compare(int[] target,int targetWidth,int targetHeight,int radius) {
        if (patches.size()<2) throw new IllegalArgumentException("请先加入至少2块不重叠区域");
        List<LandmarkPatch> selected=new ArrayList<>(patches); long work=0;
        for (LandmarkPatch p:selected) {
            long each=p.checkedWork(radius);
            if (each>MAX_REGION_WORK || each>MAX_TOTAL_WORK-work) throw new IllegalArgumentException("多区域计算量超限，请减小模板");
            work+=each;
        }
        selected.get(0).validateTarget(target,targetWidth,targetHeight);
        int scored=0,minDx=Integer.MAX_VALUE,maxDx=Integer.MIN_VALUE,minDy=Integer.MAX_VALUE,maxDy=Integer.MIN_VALUE;
        double min=Double.POSITIVE_INFINITY; double[] scores=new double[selected.size()];
        int[] dxValues=new int[selected.size()],dyValues=new int[selected.size()];
        boolean[] boundaries=new boolean[selected.size()];
        for (int i=0;i<selected.size();i++) {
            LandmarkPatch patch=selected.get(i);
            LandmarkCorrelation.Result r=patch.compareValidated(target,targetWidth,targetHeight,radius);
            scores[i]=r.available ? r.score : Double.NaN; boundaries[i]=r.atSearchBoundary;
            if (!r.available) continue;
            scored++; min=Math.min(min,r.score);
            int dx=r.x-patch.left(),dy=r.y-patch.top(); dxValues[i]=dx; dyValues[i]=dy;
            minDx=Math.min(minDx,dx); maxDx=Math.max(maxDx,dx); minDy=Math.min(minDy,dy); maxDy=Math.max(maxDy,dy);
        }
        boolean complete=scored==selected.size();
        return complete ? new Result(true,selected.size(),scored,min,minDx,maxDx,minDy,maxDy,scores,dxValues,dyValues,boundaries)
                : new Result(false,selected.size(),scored,Double.NaN,0,0,0,0,scores,dxValues,dyValues,boundaries);
    }
}
