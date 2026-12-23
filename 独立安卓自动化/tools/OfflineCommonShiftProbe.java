package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.Locale;

/** Offline raw common-shift exploration for two regions, not a scene decision. */
public final class OfflineCommonShiftProbe {
    private static final long MAX_WORK=5_000_000L;
    static final class Result {
        final boolean available,boundary; final int dx,dy,sampled,scored;
        final double first,second,minimum;
        Result(boolean available,boolean boundary,int dx,int dy,int sampled,int scored,double first,double second) {
            this.available=available; this.boundary=boundary; this.dx=dx; this.dy=dy; this.sampled=sampled; this.scored=scored;
            this.first=first; this.second=second; this.minimum=available ? Math.min(first,second) : Double.NaN;
        }
    }
    private OfflineCommonShiftProbe() { }
    private static final class Rect {
        final int left,top,width,height;
        Rect(int[] r,int frameWidth,int frameHeight) {
            if (r==null || r.length!=4 || r[0]<0 || r[1]<0 || r[0]>frameWidth || r[1]>frameHeight ||
                    r[2]<0 || r[3]<0 || r[2]>frameWidth || r[3]>frameHeight || r[2]-r[0]<2 || r[3]-r[1]<2)
                throw new IllegalArgumentException("来源选区无效");
            left=r[0]; top=r[1]; width=r[2]-left; height=r[3]-top;
        }
        boolean overlaps(Rect other) {
            return left<other.left+other.width && other.left<left+width && top<other.top+other.height && other.top<top+height;
        }
        int[] crop(int[] pixels,int frameWidth) {
            int[] result=new int[width*height];
            for (int row=0;row<height;row++) System.arraycopy(pixels,(top+row)*frameWidth+left,result,row*width,width);
            return result;
        }
        boolean fits(int width,int height,int dx,int dy) {
            return left+dx>=0 && top+dy>=0 && left+dx<=width-this.width && top+dy<=height-this.height;
        }
    }
    static Result compare(OfflineLandmarkProbe.Image source,OfflineLandmarkProbe.Image target,int[] first,int[] second,int radius,int step) {
        if (source==null || target==null || source.pixels==null || target.pixels==null || source.width<1 || source.height<1 ||
                source.width>4096 || source.height>4096 || (long)source.width*source.height>2_000_000L ||
                source.pixels.length!=(long)source.width*source.height || target.width!=source.width || target.height!=source.height ||
                target.pixels.length!=(long)target.width*target.height) throw new IllegalArgumentException("图片尺寸无效或不一致");
        if (radius<0 || radius>128 || step<1 || step>32 || radius%step!=0) throw new IllegalArgumentException("范围或步长无效");
        Rect a=new Rect(first,source.width,source.height),b=new Rect(second,source.width,source.height);
        if (a.overlaps(b)) throw new IllegalArgumentException("来源选区不能重叠");
        if (OfflineAuditSession.fingerprint(source.pixels,source.width,source.height).equals(
                OfflineAuditSession.fingerprint(target.pixels,target.width,target.height))) throw new IllegalArgumentException("疑似来源图");
        int minDx=Integer.MAX_VALUE,maxDx=Integer.MIN_VALUE,minDy=Integer.MAX_VALUE,maxDy=Integer.MIN_VALUE,xCount=0,yCount=0;
        // The admissible x and y ranges are separable; keep only shifts where both patches fit.
        for (int d=-radius;d<=radius;d+=step) {
            if (a.fits(source.width,source.height,d,0) && b.fits(source.width,source.height,d,0)) { xCount++; minDx=Math.min(minDx,d); maxDx=Math.max(maxDx,d); }
            if (a.fits(source.width,source.height,0,d) && b.fits(source.width,source.height,0,d)) { yCount++; minDy=Math.min(minDy,d); maxDy=Math.max(maxDy,d); }
        }
        int sampled=xCount*yCount;
        if ((long)sampled*((long)a.width*a.height+(long)b.width*b.height)>MAX_WORK) throw new IllegalArgumentException("计算量超限，请缩小区域或增大步长");
        LandmarkCorrelation.Image pa=new LandmarkCorrelation.Image(a.width,a.height,a.crop(source.pixels,source.width));
        LandmarkCorrelation.Image pb=new LandmarkCorrelation.Image(b.width,b.height,b.crop(source.pixels,source.width));
        LandmarkCorrelation.Image dst=new LandmarkCorrelation.Image(target.width,target.height,target.pixels);
        double best=-2,bestA=Double.NaN,bestB=Double.NaN; int bestX=0,bestY=0,scored=0;
        for (int dy=minDy;dy<=maxDy;dy+=step) for (int dx=minDx;dx<=maxDx;dx+=step) {
            LandmarkCorrelation.Result ra=LandmarkCorrelation.comparePatch(pa,dst,a.left+dx,a.top+dy,0);
            LandmarkCorrelation.Result rb=LandmarkCorrelation.comparePatch(pb,dst,b.left+dx,b.top+dy,0);
            if (!ra.available || !rb.available) continue;
            scored++; double minimum=Math.min(ra.score,rb.score);
            if (minimum>best) { best=minimum; bestA=ra.score; bestB=rb.score; bestX=dx; bestY=dy; }
        }
        boolean available=scored>0;
        boolean boundary=available && radius>0 && (bestX==minDx || bestX==maxDx || bestY==minDy || bestY==maxDy);
        return new Result(available,boundary,bestX,bestY,sampled,scored,bestA,bestB);
    }
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=12) throw new IllegalArgumentException("用法：来源 对照 左1 上1 右1 下1 左2 上2 右2 下2 范围 步长");
            int[] values=new int[10];
            for (int i=0;i<values.length;i++) {
                if (!args[i+2].matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标、范围和步长须为非负整数");
                values[i]=Integer.parseInt(args[i+2]);
            }
            OfflineLandmarkProbe.Image a=OfflineLandmarkProbe.read(Paths.get(args[0])),b=OfflineLandmarkProbe.read(Paths.get(args[1]));
            Result r=compare(a,b,new int[]{values[0],values[1],values[2],values[3]},new int[]{values[4],values[5],values[6],values[7]},values[8],values[9]);
            out.println("仅离线稀疏共同平移探索：在共同采样位置比较两块，选择两块分数的最低值最大的点；不是地点判断。");
            if (r.available) out.printf(Locale.ROOT,"偏移=(%d,%d)；第一块=%.4f；第二块=%.4f；最低=%.4f；采样=%d；两块均有分=%d；%s。%n",
                    r.dx,r.dy,r.first,r.second,r.minimum,r.sampled,r.scored,r.boundary ? "位于采样范围边界" : "不在采样范围边界");
            else out.println("无共同可用分数；采样="+r.sampled+"。");
            out.println("没有穷举；相似纹理或遮挡可导致偶然高分，共同偏移不证明地点或真实位移，不可用于动作。");
            return 0;
        } catch (IOException | IllegalArgumentException e) { err.println("实验未完成："+e.getMessage()); return 2; }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
