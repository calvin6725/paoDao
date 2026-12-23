package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Independent sparse patch searches for human exploration only; no scene selection or input. */
public final class OfflineWideGridBatch {
    private static final int MAX_CONFIG=65536,MAX_REGIONS=8,MAX_TARGETS=8;
    private static final long MAX_SINGLE=5_000_000L,MAX_BATCH=50_000_000L,MAX_PIXELS=16_000_000L;
    private static final class Region {
        final String id; final int l,t,r,b;
        Region(String id,int l,int t,int r,int b) { this.id=id; this.l=l; this.t=t; this.r=r; this.b=b; }
    }
    private static final class Target {
        final String id; final Path path; OfflineLandmarkProbe.Image image;
        Target(String id,Path path) { this.id=id; this.path=path; }
    }
    private OfflineWideGridBatch() { }
    private static int number(String s) {
        if (!s.matches("[0-9]{1,4}")) throw new IllegalArgumentException("数字无效");
        return Integer.parseInt(s);
    }
    private static Path path(Path base,String value) {
        if (value.isEmpty() || value.length()>4096) throw new IllegalArgumentException("图片路径无效");
        return base.resolve(value).normalize();
    }
    /** UTF-8 TSV: S path; P radius step; R id left top right bottom; V id path. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        boolean began=false;
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineWideGridBatch 配置.tsv");
            Path config=Paths.get(args[0]).toAbsolutePath().normalize(),base=config.getParent(),sourcePath=null;
            if (Files.size(config)>MAX_CONFIG) throw new IllegalArgumentException("配置过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>1000) throw new IllegalArgumentException("配置行数过多");
            List<Region> regions=new ArrayList<>(); List<Target> targets=new ArrayList<>();
            Set<String> regionIds=new HashSet<>(),targetIds=new HashSet<>(); int radius=-1,step=-1;
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p=line.split("\\t",-1);
                if (p.length==2 && p[0].equals("S")) {
                    if (sourcePath!=null) throw new IllegalArgumentException("来源只能设置一次"); sourcePath=path(base,p[1]);
                } else if (p.length==3 && p[0].equals("P")) {
                    if (radius>=0) throw new IllegalArgumentException("搜索参数只能设置一次"); radius=number(p[1]); step=number(p[2]);
                } else if (p.length==6 && p[0].equals("R")) {
                    String id=OfflineSampleInventory.id(p[1]); if (!regionIds.add(id)) throw new IllegalArgumentException("选区编号重复");
                    if (regions.size()>=MAX_REGIONS) throw new IllegalArgumentException("选区最多8块");
                    regions.add(new Region(id,number(p[2]),number(p[3]),number(p[4]),number(p[5])));
                } else if (p.length==3 && p[0].equals("V")) {
                    String id=OfflineSampleInventory.id(p[1]); if (!targetIds.add(id)) throw new IllegalArgumentException("对照编号重复");
                    if (targets.size()>=MAX_TARGETS) throw new IllegalArgumentException("对照最多8张");
                    targets.add(new Target(id,path(base,p[2])));
                } else throw new IllegalArgumentException("配置格式无效");
            }
            if (sourcePath==null || regions.isEmpty() || targets.isEmpty() || radius<0 || radius>128 || step<1 || step>32 || radius%step!=0)
                throw new IllegalArgumentException("缺少来源、选区、对照或有效搜索参数");
            OfflineLandmarkProbe.Image source=OfflineLandmarkProbe.read(sourcePath);
            long positions=(long)(2*radius/step+1)*(2*radius/step+1),perImage=0;
            for (Region r:regions) {
                if (r.l<0 || r.t<0 || r.r>source.width || r.b>source.height || r.r-r.l<2 || r.b-r.t<2)
                    throw new IllegalArgumentException("选区越界或过小");
                long work=positions*(r.r-r.l)*(r.b-r.t);
                if (work>MAX_SINGLE) throw new IllegalArgumentException("单选区计算量超限");
                perImage+=work;
            }
            if (perImage>MAX_BATCH/targets.size()) throw new IllegalArgumentException("批次计算量超限");
            long pixels=(long)source.width*source.height;
            for (Target target:targets) {
                target.image=OfflineLandmarkProbe.read(target.path);
                if (target.image.width!=source.width || target.image.height!=source.height) throw new IllegalArgumentException("图片尺寸不一致");
                pixels+=(long)source.width*source.height; if (pixels>MAX_PIXELS) throw new IllegalArgumentException("图片总像素超限");
                if (Arrays.equals(source.pixels,target.image.pixels)) throw new IllegalArgumentException("对照与来源完整像素重复");
            }
            out.println("独立选区稀疏搜索原始数值；不同选区的最高偏移不一定相同，不选地点或驱动设备。"); began=true;
            for (Target target:targets) for (Region region:regions) {
                OfflineWideLandmarkProbe.Result r=OfflineWideLandmarkProbe.compare(source,target.image,region.l,region.t,region.r,region.b,radius,step);
                if (r.available) out.printf(Locale.ROOT,"图片=%s；选区=%s；相关=%.4f；偏移=(%d,%d)；有效=%d/%d；%s。%n",
                        target.id,region.id,r.score,r.x-region.l,r.y-region.t,r.scored,r.sampled,r.boundary ? "触及搜索边界" : "未触及搜索边界");
                else out.println("图片="+target.id+"；选区="+region.id+"；无可用分数（低纹理）。");
            }
            out.println("未采样位置可能更高；最高分、偏移和未触边均不证明地点、真实位移、样本独立或准确率。");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println((began?"实验中断，已有输出只是部分结果：":"实验未开始：")+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
