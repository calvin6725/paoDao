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

/** Side-by-side numerical comparisons only; never returns a scene label or controls a device. */
public final class OfflineMultiCandidateProbe {
    private static final int MAX_BYTES=65536,MAX_LINES=50,MAX_CANDIDATES=4,MAX_TARGETS=30;
    private static final long MAX_CANDIDATE_WORK=5_000_000L,MAX_BATCH_WORK=50_000_000L;
    private static final class Candidate {
        final String id; final Path path; final int[] first,second;
        OfflineLandmarkProbe.Image image; OfflineAuditSession.SampleKey key; SceneColorDistribution.Histogram histogram;
        Candidate(String id,Path path,int[] first,int[] second) { this.id=id; this.path=path; this.first=first; this.second=second; }
    }
    private static final class Target { final String id; final Path path; Target(String id,Path path) { this.id=id; this.path=path; } }
    private OfflineMultiCandidateProbe() { }
    private static String id(String s) {
        if (s.isEmpty() || s.length()>32 || !s.equals(s.trim())) throw new IllegalArgumentException("编号无效");
        for (int i=0;i<s.length();i++) if (Character.isISOControl(s.charAt(i))) throw new IllegalArgumentException("编号无效");
        return s;
    }
    private static int number(String s) {
        if (!s.matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标、范围或步长无效");
        return Integer.parseInt(s);
    }
    private static Path path(Path base,String s) {
        if (s.isEmpty() || s.length()>4096) throw new IllegalArgumentException("图片路径无效");
        return base.resolve(s).normalize();
    }
    private static long area(int[] r,int width,int height) {
        if (r[0]>=r[2] || r[1]>=r[3] || r[2]>width || r[3]>height || r[2]-r[0]<2 || r[3]-r[1]<2)
            throw new IllegalArgumentException("候选选区无效");
        return (long)(r[2]-r[0])*(r[3]-r[1]);
    }
    /** UTF-8 TSV: C id path l1 t1 r1 b1 l2 t2 r2 b2; P radius step; optional H l t r b step; V id path. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineMultiCandidateProbe 配置.tsv");
            Path config=Paths.get(args[0]).toAbsolutePath().normalize(),base=config.getParent();
            if (Files.size(config)>MAX_BYTES) throw new IllegalArgumentException("配置过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>MAX_LINES) throw new IllegalArgumentException("配置行数过多");
            List<Candidate> candidates=new ArrayList<>(); List<Target> targets=new ArrayList<>();
            Set<String> candidateIds=new HashSet<>(),targetIds=new HashSet<>(); int radius=-1,step=-1; int[] histogram=null;
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p=line.split("\\t",-1);
                if (p.length==11 && p[0].equals("C")) {
                    if (candidates.size()>=MAX_CANDIDATES) throw new IllegalArgumentException("候选最多4个");
                    String name=id(p[1]); if (!candidateIds.add(name)) throw new IllegalArgumentException("候选编号重复");
                    candidates.add(new Candidate(name,path(base,p[2]),new int[]{number(p[3]),number(p[4]),number(p[5]),number(p[6])},
                            new int[]{number(p[7]),number(p[8]),number(p[9]),number(p[10])}));
                } else if (p.length==3 && p[0].equals("P")) {
                    if (radius!=-1) throw new IllegalArgumentException("只能配置一次范围和步长");
                    radius=number(p[1]); step=number(p[2]);
                } else if (p.length==6 && p[0].equals("H")) {
                    if (histogram!=null) throw new IllegalArgumentException("只能配置一个颜色统计区域");
                    histogram=new int[]{number(p[1]),number(p[2]),number(p[3]),number(p[4]),number(p[5])};
                } else if (p.length==3 && p[0].equals("V")) {
                    if (targets.size()>=MAX_TARGETS) throw new IllegalArgumentException("对照图最多30张");
                    String name=id(p[1]); if (!targetIds.add(name)) throw new IllegalArgumentException("图片编号重复");
                    targets.add(new Target(name,path(base,p[2])));
                } else throw new IllegalArgumentException("配置格式无效，请检查制表符和列数");
            }
            if (candidates.size()<2 || targets.isEmpty() || radius<0 || radius>128 || step<1 || step>32 || radius%step!=0)
                throw new IllegalArgumentException("需要至少两个候选、目标图和有效范围步长");
            long positions=(long)(2*radius/step+1)*(2*radius/step+1),perTarget=0;
            Set<OfflineAuditSession.SampleKey> sourceKeys=new HashSet<>(); int width=-1,height=-1;
            for (Candidate c:candidates) {
                c.image=OfflineLandmarkProbe.read(c.path);
                if (width<0) { width=c.image.width; height=c.image.height; }
                if (c.image.width!=width || c.image.height!=height) throw new IllegalArgumentException("候选来源尺寸不一致");
                long pixels=area(c.first,width,height)+area(c.second,width,height);
                if (c.first[0]<c.second[2] && c.second[0]<c.first[2] && c.first[1]<c.second[3] && c.second[1]<c.first[3])
                    throw new IllegalArgumentException("候选来源选区重叠");
                long work=positions*pixels;
                if (work>MAX_CANDIDATE_WORK || work>MAX_BATCH_WORK-perTarget) throw new IllegalArgumentException("候选工作量超限");
                perTarget+=work;
                c.key=OfflineAuditSession.fingerprint(c.image.pixels,width,height);
                if (!sourceKeys.add(c.key)) throw new IllegalArgumentException("候选疑似使用相同来源图，请人工核对");
                if (histogram!=null) c.histogram=SceneColorDistribution.sample(c.image.pixels,width,height,histogram[0],histogram[1],histogram[2],histogram[3],histogram[4]);
            }
            // Conservative bound includes all targets and ignores clipping at edges.
            if (perTarget>MAX_BATCH_WORK/targets.size()) throw new IllegalArgumentException("批次工作量超限");
            Set<OfflineAuditSession.SampleKey> seen=new HashSet<>(); int sources=0,duplicates=0,processed=0;
            out.println("离线多候选原始数据：候选编号不代表地点真值；不选胜者、不设阈值、不驱动动作。");
            for (Target t:targets) {
                OfflineLandmarkProbe.Image target=OfflineLandmarkProbe.read(t.path);
                if (target.width!=width || target.height!=height) throw new IllegalArgumentException("对照图尺寸与候选来源不同");
                OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(target.pixels,width,height);
                if (sourceKeys.contains(key)) { sources++; out.println("图片="+t.id+"；跳过：疑似某候选来源图。"); continue; }
                if (!seen.add(key)) { duplicates++; out.println("图片="+t.id+"；跳过：疑似重复对照图。"); continue; }
                SceneColorDistribution.Histogram targetHistogram=histogram==null ? null :
                        SceneColorDistribution.sample(target.pixels,width,height,histogram[0],histogram[1],histogram[2],histogram[3],histogram[4]);
                for (Candidate c:candidates) {
                    OfflineCommonShiftProbe.Result r=OfflineCommonShiftProbe.compare(c.image,target,c.first,c.second,radius,step);
                    if (!r.available) out.println("图片="+t.id+"；候选="+c.id+"；无共同可用分数；采样="+r.sampled+"。");
                    else out.printf(Locale.ROOT,"图片=%s；候选=%s；第一块=%.4f；第二块=%.4f；最低=%.4f；共同偏移=(%d,%d)；采样=%d；两块均有分=%d；%s。%n",
                            t.id,c.id,r.first,r.second,r.minimum,r.dx,r.dy,r.sampled,r.scored,r.boundary ? "位于采样边界" : "不在采样边界");
                    if (targetHistogram!=null) out.printf(Locale.ROOT,"图片=%s；候选=%s；颜色分布交集=%.4f；采样=%d；不代表地点。%n",
                            t.id,c.id,SceneColorDistribution.intersection(c.histogram,targetHistogram),targetHistogram.samples);
                }
                processed++;
            }
            out.println("已处理="+processed+"；疑似来源跳过="+sources+"；疑似重复跳过="+duplicates+"。");
            out.println("仅稀疏采样；分数可能碰巧相近。颜色统计忽略空间布局且受光照和界面影响。指纹可能碰撞或漏掉修改后的副本，不能证明样本独立或地点身份。");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("实验未完成，之前输出只是部分结果："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
