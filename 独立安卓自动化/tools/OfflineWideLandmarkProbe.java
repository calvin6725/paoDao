package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.Locale;

/** Bounded sparse search for offline exploration only; not a recognition or action decision. */
public final class OfflineWideLandmarkProbe {
    private static final int MAX_RADIUS=128,MAX_STEP=32;
    private static final long MAX_WORK=5_000_000L;
    static final class Result {
        final boolean available,boundary; final double score; final int x,y,sampled,scored;
        Result(boolean available,boolean boundary,double score,int x,int y,int sampled,int scored) {
            this.available=available; this.boundary=boundary; this.score=score; this.x=x; this.y=y; this.sampled=sampled; this.scored=scored;
        }
    }
    private OfflineWideLandmarkProbe() { }
    static Result compare(OfflineLandmarkProbe.Image source,OfflineLandmarkProbe.Image target,int left,int top,int right,int bottom,int radius,int step) {
        if (source==null || target==null || source.pixels==null || target.pixels==null || source.width<1 || source.height<1 ||
                source.width>4096 || source.height>4096 || (long)source.width*source.height>2_000_000L ||
                source.pixels.length!=(long)source.width*source.height || target.width!=source.width || target.height!=source.height ||
                target.pixels.length!=(long)target.width*target.height)
            throw new IllegalArgumentException("图片尺寸无效或不一致");
        if (left<0 || top<0 || left>source.width || top>source.height || right<0 || bottom<0 || right>source.width || bottom>source.height || right-left<2 || bottom-top<2 ||
                radius<0 || radius>MAX_RADIUS || step<1 || step>MAX_STEP || radius%step!=0)
            throw new IllegalArgumentException("选区、范围或步长无效；范围必须能被步长整除");
        if (OfflineAuditSession.fingerprint(source.pixels,source.width,source.height).equals(
                OfflineAuditSession.fingerprint(target.pixels,target.width,target.height)))
            throw new IllegalArgumentException("疑似来源图；请换另一张截图");
        int w=right-left,h=bottom-top,minDx=Integer.MAX_VALUE,maxDx=Integer.MIN_VALUE,minDy=Integer.MAX_VALUE,maxDy=Integer.MIN_VALUE;
        int xCount=0,yCount=0;
        for (int dx=-radius;dx<=radius;dx+=step) if (left+dx>=0 && left+dx<=source.width-w) { xCount++; minDx=Math.min(minDx,dx); maxDx=Math.max(maxDx,dx); }
        for (int dy=-radius;dy<=radius;dy+=step) if (top+dy>=0 && top+dy<=source.height-h) { yCount++; minDy=Math.min(minDy,dy); maxDy=Math.max(maxDy,dy); }
        int sampled=xCount*yCount;
        if ((long)sampled*w*h>MAX_WORK) throw new IllegalArgumentException("计算量超限，请缩小选区或增大步长");
        int[] pixels=new int[w*h]; for (int y=0;y<h;y++) System.arraycopy(source.pixels,(top+y)*source.width+left,pixels,y*w,w);
        LandmarkCorrelation.Image patch=new LandmarkCorrelation.Image(w,h,pixels);
        LandmarkCorrelation.Image image=new LandmarkCorrelation.Image(target.width,target.height,target.pixels);
        double best=-2; int bestX=-1,bestY=-1,scored=0;
        for (int dy=minDy;dy<=maxDy;dy+=step) for (int dx=minDx;dx<=maxDx;dx+=step) {
            LandmarkCorrelation.Result r=LandmarkCorrelation.comparePatch(patch,image,left+dx,top+dy,0);
            if (!r.available) continue;
            scored++;
            if (r.score>best) { best=r.score; bestX=left+dx; bestY=top+dy; }
        }
        boolean available=scored>0;
        boolean boundary=available && radius>0 && (bestX-left==minDx || bestX-left==maxDx || bestY-top==minDy || bestY-top==maxDy);
        return new Result(available,boundary,available ? best : Double.NaN,bestX,bestY,sampled,scored);
    }
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=8) throw new IllegalArgumentException("用法：来源图 对照图 左 上 右 下 范围 步长");
            for (int i=2;i<8;i++) if (!args[i].matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标、范围和步长须为非负整数");
            OfflineLandmarkProbe.Image source=OfflineLandmarkProbe.read(Paths.get(args[0])),target=OfflineLandmarkProbe.read(Paths.get(args[1]));
            int left=Integer.parseInt(args[2]),top=Integer.parseInt(args[3]);
            Result r=compare(source,target,left,top,Integer.parseInt(args[4]),Integer.parseInt(args[5]),Integer.parseInt(args[6]),Integer.parseInt(args[7]));
            out.println("仅离线稀疏采样，不是穷举搜索、地点判断或动作许可；未采样位置可能更高。");
            if (r.available) out.printf(Locale.ROOT,"最高相关=%.4f；偏移=(%d,%d)；采样位置=%d；有分数=%d；%s。%n",
                    r.score,r.x-left,r.y-top,r.sampled,r.scored,r.boundary ? "最高分位于采样范围边界" : "最高分不在采样范围边界");
            else out.println("无可用分数；采样位置="+r.sampled+"。");
            out.println("高分可能来自无关相似纹理；边界不证明真实位移。图片独立性和地点须人工确认。");
            return 0;
        } catch (IOException | IllegalArgumentException e) { err.println("实验未完成："+e.getMessage()); return 2; }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
