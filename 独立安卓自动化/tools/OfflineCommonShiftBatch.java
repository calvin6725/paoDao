package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Desktop only; descriptive common-shift values, not predictions or permission to act. */
public final class OfflineCommonShiftBatch {
    private static final long MAX_IMAGE_WORK=5_000_000L,MAX_BATCH_WORK=50_000_000L;
    private static final int MAX_BYTES=65536,MAX_LINES=50,MAX_IMAGES=30;
    private static final class Target { final String id; final Path path; Target(String id,Path path) { this.id=id; this.path=path; } }
    private OfflineCommonShiftBatch() { }
    private static int number(String s) {
        if (!s.matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标、范围或步长无效");
        return Integer.parseInt(s);
    }
    private static String id(String s) {
        if (s.isEmpty() || s.length()>32 || !s.equals(s.trim())) throw new IllegalArgumentException("图片编号无效");
        for (int i=0;i<s.length();i++) if (Character.isISOControl(s.charAt(i))) throw new IllegalArgumentException("图片编号无效");
        return s;
    }
    private static Path path(Path base,String s) {
        if (s.isEmpty() || s.length()>4096) throw new IllegalArgumentException("图片路径无效");
        return base.resolve(s).normalize();
    }
    private static void checkRect(int[] r,int width,int height) {
        if (r[0]>=r[2] || r[1]>=r[3] || r[2]>width || r[3]>height || r[2]-r[0]<2 || r[3]-r[1]<2)
            throw new IllegalArgumentException("来源选区无效");
    }
    /** UTF-8 TSV: S path; R left top right bottom (twice); P radius step; V id path. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineCommonShiftBatch 配置.tsv");
            Path config=Paths.get(args[0]).toAbsolutePath().normalize(),base=config.getParent();
            if (Files.size(config)>MAX_BYTES) throw new IllegalArgumentException("配置过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>MAX_LINES) throw new IllegalArgumentException("配置行数过多");
            Path sourcePath=null; List<int[]> rects=new ArrayList<>(); List<Target> targets=new ArrayList<>(); Set<String> ids=new HashSet<>();
            int radius=-1,step=-1;
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p=line.split("\\t",-1);
                if (p.length==2 && p[0].equals("S")) {
                    if (sourcePath!=null) throw new IllegalArgumentException("只能有一张来源图");
                    sourcePath=path(base,p[1]);
                } else if (p.length==5 && p[0].equals("R")) {
                    if (rects.size()>=2) throw new IllegalArgumentException("需要且仅需两个选区");
                    rects.add(new int[]{number(p[1]),number(p[2]),number(p[3]),number(p[4])});
                } else if (p.length==3 && p[0].equals("P")) {
                    if (radius!=-1) throw new IllegalArgumentException("只能配置一次范围和步长");
                    radius=number(p[1]); step=number(p[2]);
                } else if (p.length==3 && p[0].equals("V")) {
                    if (targets.size()>=MAX_IMAGES) throw new IllegalArgumentException("对照图最多30张");
                    String imageId=id(p[1]);
                    if (!ids.add(imageId)) throw new IllegalArgumentException("图片编号重复");
                    targets.add(new Target(imageId,path(base,p[2])));
                } else throw new IllegalArgumentException("配置格式无效，请检查制表符和列数");
            }
            if (sourcePath==null || rects.size()!=2 || targets.isEmpty() || radius<0 || radius>128 || step<1 || step>32 || radius%step!=0)
                throw new IllegalArgumentException("需要来源图、两个选区、有效范围步长和至少一张对照图");
            OfflineLandmarkProbe.Image source=OfflineLandmarkProbe.read(sourcePath); int[] a=rects.get(0),b=rects.get(1);
            checkRect(a,source.width,source.height); checkRect(b,source.width,source.height);
            if (a[0]<b[2] && b[0]<a[2] && a[1]<b[3] && b[1]<a[3]) throw new IllegalArgumentException("来源选区不能重叠");
            // Upper bound ignores clipping at the image edges; reject conservatively before any result output.
            long count=(long)(2*radius/step+1)*(2*radius/step+1);
            long area=(long)(a[2]-a[0])*(a[3]-a[1])+(long)(b[2]-b[0])*(b[3]-b[1]);
            if (count*area>MAX_IMAGE_WORK || count*area>MAX_BATCH_WORK/targets.size())
                throw new IllegalArgumentException("批次工作量上限超出，请缩小选区、减少图片或增大步长");
            OfflineAuditSession.SampleKey sourceKey=OfflineAuditSession.fingerprint(source.pixels,source.width,source.height);
            Set<OfflineAuditSession.SampleKey> seen=new HashSet<>(); int sourceSkipped=0,duplicateSkipped=0,processed=0;
            out.println("离线稀疏共同平移原始数据：图片编号不是地点标签，不做分类或准确率统计。");
            for (Target target:targets) {
                OfflineLandmarkProbe.Image image=OfflineLandmarkProbe.read(target.path);
                if (image.width!=source.width || image.height!=source.height) throw new IllegalArgumentException("对照图尺寸与来源不同");
                OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(image.pixels,image.width,image.height);
                if (sourceKey.equals(key)) { sourceSkipped++; out.println("图片="+target.id+"；跳过：疑似来源图。"); continue; }
                if (!seen.add(key)) { duplicateSkipped++; out.println("图片="+target.id+"；跳过：疑似重复对照图。"); continue; }
                OfflineCommonShiftProbe.Result r=OfflineCommonShiftProbe.compare(source,image,a,b,radius,step); processed++;
                if (!r.available) out.println("图片="+target.id+"；无共同可用分数；采样="+r.sampled+"。");
                else out.printf(Locale.ROOT,"图片=%s；第一块=%.4f；第二块=%.4f；最低=%.4f；共同偏移=(%d,%d)；采样=%d；两块均有分=%d；%s。%n",
                        target.id,r.first,r.second,r.minimum,r.dx,r.dy,r.sampled,r.scored,r.boundary ? "位于采样范围边界" : "不在采样范围边界");
            }
            out.println("已处理="+processed+"；疑似来源跳过="+sourceSkipped+"；疑似重复跳过="+duplicateSkipped+"。");
            out.println("未穷举；分数不判断地点或独立性，不代表准确率，不可用于动作。指纹可能碰撞或漏掉修改后的副本。");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("实验未完成，之前输出只是部分结果："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
