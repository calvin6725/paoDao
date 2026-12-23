package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Desktop-only, bounded numeric exploration. Never classifies a scene or controls a device. */
public final class OfflineLandmarkProbe {
    private static final long MAX_PIXELS=2_000_000L;
    private static final int MAX_BYTES=8*1024*1024;
    static final class Image {
        final int width,height; final int[] pixels;
        Image(int width,int height,int[] pixels) { this.width=width; this.height=height; this.pixels=pixels; }
    }
    static final class Result {
        final boolean available,atSearchBoundary; final double score; final int x,y,positions;
        Result(boolean available,double score,int x,int y,int positions) {
            this(available,score,x,y,positions,false);
        }
        Result(boolean available,double score,int x,int y,int positions,boolean atSearchBoundary) {
            this.available=available; this.score=score; this.x=x; this.y=y; this.positions=positions; this.atSearchBoundary=atSearchBoundary;
        }
    }
    private OfflineLandmarkProbe() { }
    /** Desktop adapter delegates to the same pure pixel algorithm available in Android. */
    static Result compare(Image source,Image target,int left,int top,int right,int bottom,int radius) {
        LandmarkCorrelation.Image a=source==null ? null : new LandmarkCorrelation.Image(source.width,source.height,source.pixels);
        LandmarkCorrelation.Image b=target==null ? null : new LandmarkCorrelation.Image(target.width,target.height,target.pixels);
        LandmarkCorrelation.Result result=LandmarkCorrelation.compare(a,b,left,top,right,bottom,radius);
        return new Result(result.available,result.score,result.x,result.y,result.positions,result.atSearchBoundary);
    }
    static Image read(Path path) throws IOException {
        if (Files.size(path)>MAX_BYTES) throw new IllegalArgumentException("图片超过8 MiB");
        try (ImageInputStream stream=ImageIO.createImageInputStream(path.toFile())) {
            if (stream==null) throw new IllegalArgumentException("图片无法读取");
            Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("图片格式无效");
            ImageReader reader=readers.next();
            try {
                reader.setInput(stream,true,true); int w=reader.getWidth(0),h=reader.getHeight(0);
                if (w<1 || h<1 || w>4096 || h>4096 || (long)w*h>MAX_PIXELS) throw new IllegalArgumentException("图片尺寸无效");
                BufferedImage decoded=reader.read(0);
                if (decoded==null || decoded.getWidth()!=w || decoded.getHeight()!=h) throw new IllegalArgumentException("图片解码失败");
                int[] pixels=decoded.getRGB(0,0,w,h,null,0,w);
                for (int pixel:pixels) if ((pixel>>>24)!=255) throw new IllegalArgumentException("图片含透明像素");
                return new Image(w,h,pixels);
            } finally { reader.dispose(); }
        }
    }
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=7) throw new IllegalArgumentException("用法：来源图 对照图 左 上 右 下 最大像素偏移");
            for (int i=2;i<7;i++) if (!args[i].matches("[0-9]{1,4}")) throw new IllegalArgumentException("选区和偏移须为非负整数");
            Image source=read(Paths.get(args[0])),target=read(Paths.get(args[1]));
            Result r=compare(source,target,Integer.parseInt(args[2]),Integer.parseInt(args[3]),Integer.parseInt(args[4]),Integer.parseInt(args[5]),Integer.parseInt(args[6]));
            out.println("仅离线探索分数，不判断地点或驱动设备；选区及邻近偏移之外未比较。");
            if (!r.available) out.println("无可用分数：模板或目标候选纹理不足。");
            else out.printf(Locale.ROOT,"最高相关分数=%.4f；位置=(%d,%d)；有效位置=%d%n",r.score,r.x,r.y,r.positions);
            out.println("亮度归一化不保证适应视角、遮挡或局部光照；高分不证明同一地点，样本须人工确认。");
            return 0;
        } catch (IOException | IllegalArgumentException e) { err.println("实验未完成："+e.getMessage()); return 2; }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
