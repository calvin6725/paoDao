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

/** Independent manually specified 2–4-region common-shift experiments; never a scene or action decision. */
public final class OfflineCommonGridBatch {
    private static final int MAX_CONFIG=65536,MAX_GROUPS=4,MAX_TARGETS=8;
    private static final long MAX_SINGLE=5_000_000L,MAX_BATCH=50_000_000L,MAX_PIXELS=16_000_000L;
    private static final class Group {
        final String id; final List<int[]> regions; LandmarkGroup prepared;
        Group(String id,List<int[]> regions) { this.id=id; this.regions=regions; }
    }
    private static final class Target {
        final String id; final Path path; OfflineLandmarkProbe.Image image;
        Target(String id,Path path) { this.id=id; this.path=path; }
    }
    private OfflineCommonGridBatch() { }
    private static int number(String s) {
        if (!s.matches("[0-9]{1,4}")) throw new IllegalArgumentException("数字无效");
        return Integer.parseInt(s);
    }
    private static Path path(Path base,String value) {
        if (value.isEmpty() || value.length()>4096) throw new IllegalArgumentException("图片路径无效");
        return base.resolve(value).normalize();
    }
    private static long area(int[] r,int width,int height) {
        if (r[0]<0 || r[1]<0 || r[2]>width || r[3]>height || r[2]-r[0]<2 || r[3]-r[1]<2)
            throw new IllegalArgumentException("选区无效");
        return (long)(r[2]-r[0])*(r[3]-r[1]);
    }
    /** UTF-8 TSV: S path; P radius step; G id followed by 2–4 rectangles; V id path. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        boolean began=false;
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineCommonGridBatch 配置.tsv");
            Path config=Paths.get(args[0]).toAbsolutePath().normalize(),base=config.getParent(),sourcePath=null;
            if (Files.size(config)>MAX_CONFIG) throw new IllegalArgumentException("配置过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>1000) throw new IllegalArgumentException("配置行数过多");
            List<Group> groups=new ArrayList<>(); List<Target> targets=new ArrayList<>();
            Set<String> groupIds=new HashSet<>(),targetIds=new HashSet<>(); int radius=-1,step=-1;
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p=line.split("\\t",-1);
                if (p.length==2 && p[0].equals("S")) {
                    if (sourcePath!=null) throw new IllegalArgumentException("来源只能设置一次"); sourcePath=path(base,p[1]);
                } else if (p.length==3 && p[0].equals("P")) {
                    if (radius>=0) throw new IllegalArgumentException("搜索参数只能设置一次"); radius=number(p[1]); step=number(p[2]);
                } else if ((p.length==10 || p.length==14 || p.length==18) && p[0].equals("G")) {
                    String id=OfflineSampleInventory.id(p[1]); if (!groupIds.add(id)) throw new IllegalArgumentException("组编号重复");
                    if (groups.size()>=MAX_GROUPS) throw new IllegalArgumentException("最多4组选区");
                    List<int[]> regions=new ArrayList<>();
                    for (int i=2;i<p.length;i+=4) regions.add(new int[]{number(p[i]),number(p[i+1]),number(p[i+2]),number(p[i+3])});
                    groups.add(new Group(id,regions));
                } else if (p.length==3 && p[0].equals("V")) {
                    String id=OfflineSampleInventory.id(p[1]); if (!targetIds.add(id)) throw new IllegalArgumentException("对照编号重复");
                    if (targets.size()>=MAX_TARGETS) throw new IllegalArgumentException("对照最多8张");
                    targets.add(new Target(id,path(base,p[2])));
                } else throw new IllegalArgumentException("配置格式无效");
            }
            if (sourcePath==null || groups.isEmpty() || targets.isEmpty() || radius<0 || radius>128 || step<1 || step>32 || radius%step!=0)
                throw new IllegalArgumentException("缺少来源、选区组、对照或有效搜索参数");
            OfflineLandmarkProbe.Image source=OfflineLandmarkProbe.read(sourcePath);
            long positions=(long)(2*radius/step+1)*(2*radius/step+1),perImage=0;
            OfflineAuditSession.SampleKey sourceKey=OfflineAuditSession.fingerprint(source.pixels,source.width,source.height);
            for (Group group:groups) {
                long pixelsInGroup=0;
                for (int i=0;i<group.regions.size();i++) {
                    int[] r=group.regions.get(i); pixelsInGroup+=area(r,source.width,source.height);
                    for (int j=0;j<i;j++) {
                        int[] old=group.regions.get(j);
                        if (r[0]<old[2] && old[0]<r[2] && r[1]<old[3] && old[1]<r[3])
                            throw new IllegalArgumentException("同组来源选区不能重叠");
                    }
                }
                if (pixelsInGroup>200_000) throw new IllegalArgumentException("单组模板总像素超限");
                if (positions*pixelsInGroup>MAX_SINGLE) throw new IllegalArgumentException("单组计算量超限");
                perImage+=positions*pixelsInGroup;
                group.prepared=new LandmarkGroup();
                for (int[] r:group.regions) {
                    int w=r[2]-r[0],h=r[3]-r[1]; int[] crop=new int[w*h];
                    for (int y=0;y<h;y++) System.arraycopy(source.pixels,(r[1]+y)*source.width+r[0],crop,y*w,w);
                    group.prepared.add(new LandmarkPatch(crop,w,h,source.width,source.height,r[0],r[1],sourceKey));
                }
            }
            if (perImage>MAX_BATCH/targets.size()) throw new IllegalArgumentException("批次计算量超限");
            long pixels=(long)source.width*source.height;
            for (Target target:targets) {
                target.image=OfflineLandmarkProbe.read(target.path);
                if (target.image.width!=source.width || target.image.height!=source.height) throw new IllegalArgumentException("图片尺寸不一致");
                pixels+=(long)source.width*source.height; if (pixels>MAX_PIXELS) throw new IllegalArgumentException("图片总像素超限");
                if (Arrays.equals(source.pixels,target.image.pixels)) throw new IllegalArgumentException("对照与来源完整像素重复");
            }
            out.println("每组2–4块独立做共同平移稀疏探索；不选胜者、不判断地点、不驱动设备。"); began=true;
            String[] names={"第一块","第二块","第三块","第四块"};
            for (Target target:targets) for (Group group:groups) {
                LandmarkCommonShift.Result r=LandmarkCommonShift.compare(group.prepared,target.image.pixels,target.image.width,target.image.height,radius,step);
                if (r.available) {
                    out.printf(Locale.ROOT,"图片=%s；组=%s；",target.id,group.id);
                    for (int i=0;i<r.size();i++) out.printf(Locale.ROOT,"%s=%.4f；",names[i],r.scoreAt(i));
                    out.printf(Locale.ROOT,"最低=%.4f；偏移=(%d,%d)；有效=%d/%d；%s。%n",
                            r.minimum,r.dx,r.dy,r.scored,r.sampled,r.boundary ? "触及搜索边界" : "未触及搜索边界");
                } else out.println("图片="+target.id+"；组="+group.id+"；无共同可用分数（低纹理）。");
            }
            out.println("未采样位置可能更高；共同偏移与高分不证明地点、真实位移、样本独立或准确率。"); return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println((began?"实验中断，已有输出只是部分结果：":"实验未开始：")+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
