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

/** Desktop-only list of numeric observations. No automatic labels, accuracy, capture, or input. */
public final class OfflineLandmarkBatch {
    private static final int MAX_BYTES=65536, MAX_REGIONS=8, MAX_IMAGES=30;
    private static final long MAX_REGION_WORK=5_000_000L,MAX_BATCH_WORK=50_000_000L;
    private static final class Region {
        final String id; final int left,top,right,bottom,radius;
        Region(String[] p) {
            id=id(p[1]); left=number(p[2]); top=number(p[3]); right=number(p[4]); bottom=number(p[5]); radius=number(p[6]);
        }
        boolean overlaps(Region other) {
            return left<other.right && other.left<right && top<other.bottom && other.top<bottom;
        }
        long work(int width,int height) {
            int w=right-left,h=bottom-top;
            if (left<0 || top<0 || right>width || bottom>height || w<2 || h<2 || radius>20)
                throw new IllegalArgumentException("选区或偏移范围无效");
            long positions=(long)(Math.min(width-w,left+radius)-Math.max(0,left-radius)+1)
                    *(Math.min(height-h,top+radius)-Math.max(0,top-radius)+1);
            long work=positions*w*h;
            if (work>MAX_REGION_WORK) throw new IllegalArgumentException("单个选区计算量超限");
            return work;
        }
    }
    private static final class Target {
        final String id; final Path path;
        Target(String id,Path path) { this.id=id(id); this.path=path; }
    }
    private OfflineLandmarkBatch() { }
    private static String id(String value) {
        if (value==null || value.isEmpty() || value.length()>32 || !value.equals(value.trim())) throw new IllegalArgumentException("编号无效");
        for (int i=0;i<value.length();i++) if (Character.isISOControl(value.charAt(i))) throw new IllegalArgumentException("编号无效");
        return value;
    }
    private static int number(String value) {
        if (!value.matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标或偏移无效");
        return Integer.parseInt(value);
    }
    private static Path path(Path base,String value) {
        if (value.isEmpty() || value.length()>4096) throw new IllegalArgumentException("图片路径无效");
        return base.resolve(value).normalize();
    }
    /** S source-path; R id left top right bottom radius; V image-id path. UTF-8 TSV. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineLandmarkBatch 配置文件.tsv");
            Path config=Paths.get(args[0]).toAbsolutePath().normalize();
            if (Files.size(config)>MAX_BYTES) throw new IllegalArgumentException("配置文件过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>50) throw new IllegalArgumentException("配置行数过多");
            Path sourcePath=null,base=config.getParent(); List<Region> regions=new ArrayList<>(); List<Target> targets=new ArrayList<>();
            Set<String> regionIds=new HashSet<>(),targetIds=new HashSet<>();
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p=line.split("\\t",-1);
                if (p.length==2 && p[0].equals("S")) {
                    if (sourcePath!=null) throw new IllegalArgumentException("只能有一张来源图");
                    sourcePath=path(base,p[1]);
                } else if (p.length==7 && p[0].equals("R")) {
                    if (regions.size()>=MAX_REGIONS) throw new IllegalArgumentException("选区最多8个");
                    Region region=new Region(p);
                    if (!regionIds.add(region.id)) throw new IllegalArgumentException("选区编号重复");
                    regions.add(region);
                } else if (p.length==3 && p[0].equals("V")) {
                    if (targets.size()>=MAX_IMAGES) throw new IllegalArgumentException("对照图最多30张");
                    Target target=new Target(p[1],path(base,p[2]));
                    if (!targetIds.add(target.id)) throw new IllegalArgumentException("图片编号重复");
                    targets.add(target);
                } else throw new IllegalArgumentException("配置格式无效，请检查制表符和列数");
            }
            if (sourcePath==null || regions.isEmpty() || targets.isEmpty()) throw new IllegalArgumentException("需要来源图、选区和对照图");
            OfflineLandmarkProbe.Image source=OfflineLandmarkProbe.read(sourcePath);
            long perImage=0; boolean disjoint=true;
            for (int i=0;i<regions.size();i++) {
                Region region=regions.get(i); perImage+=region.work(source.width,source.height);
                for (int j=0;j<i;j++) if (region.overlaps(regions.get(j))) disjoint=false;
            }
            if (perImage>MAX_BATCH_WORK/targets.size()) throw new IllegalArgumentException("批次计算量超限");
            OfflineAuditSession.SampleKey sourceKey=OfflineAuditSession.fingerprint(source.pixels,source.width,source.height);
            Set<OfflineAuditSession.SampleKey> seen=new HashSet<>();
            int overlap=0,duplicates=0,compared=0;
            int[] availableByRegion=new int[regions.size()],boundaryByRegion=new int[regions.size()];
            double[] minScore=new double[regions.size()],maxScore=new double[regions.size()];
            java.util.Arrays.fill(minScore,Double.POSITIVE_INFINITY);
            java.util.Arrays.fill(maxScore,Double.NEGATIVE_INFINITY);
            out.println("仅供离线探索：编号不是地点标签；无分类阈值、不统计正确率，不能驱动设备。");
            for (Target target:targets) {
                OfflineLandmarkProbe.Image image=OfflineLandmarkProbe.read(target.path);
                if (source.width!=image.width || source.height!=image.height) throw new IllegalArgumentException("对照图尺寸与来源不同");
                OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(image.pixels,image.width,image.height);
                if (sourceKey.equals(key)) { overlap++; out.println("图片="+target.id+"；跳过：疑似来源图。"); continue; }
                if (!seen.add(key)) { duplicates++; out.println("图片="+target.id+"；跳过：疑似重复对照图。"); continue; }
                compared++;
                OfflineLandmarkSummary summary=new OfflineLandmarkSummary();
                for (int regionIndex=0;regionIndex<regions.size();regionIndex++) {
                    Region region=regions.get(regionIndex);
                    OfflineLandmarkProbe.Result result=OfflineLandmarkProbe.compare(source,image,region.left,region.top,region.right,region.bottom,region.radius);
                    summary.add(region.left,region.top,result);
                    if (result.available) {
                        availableByRegion[regionIndex]++;
                        if (result.atSearchBoundary) boundaryByRegion[regionIndex]++;
                        minScore[regionIndex]=Math.min(minScore[regionIndex],result.score);
                        maxScore[regionIndex]=Math.max(maxScore[regionIndex],result.score);
                        out.printf(Locale.ROOT,"图片=%s；选区=%s；最高相关=%.4f；有效位置=%d；偏移=(%d,%d)；%s%n",
                                target.id,region.id,result.score,result.positions,result.x-region.left,result.y-region.top,
                                region.radius==0 ? "未搜索偏移" : result.atSearchBoundary ? "最高分位于搜索边界" : "最高分位于搜索范围内");
                    } else out.println("图片="+target.id+"；选区="+region.id+"；无可用分数（低纹理）。");
                }
                OfflineLandmarkSummary.Snapshot stats=summary.snapshot(disjoint);
                if (stats.complete) out.printf(Locale.ROOT,"图片=%s；多区域原始数据：最低相关=%.4f；横向偏移范围=%d到%d；纵向偏移范围=%d到%d；不是地点判断。%n",
                        target.id,stats.minimumScore,stats.minDx,stats.maxDx,stats.minDy,stats.maxDy);
                else out.println("图片="+target.id+"；多区域原始数据不足：至少2个不重叠来源选区且均有分数；可用="+stats.available+"/"+stats.total+"。");
            }
            out.println("跨图片的选区原始记录（仅限已处理图片，不判断独立性或地点）：");
            for (int i=0;i<regions.size();i++) {
                if (availableByRegion[i]==0) out.println("选区="+regions.get(i).id+"；有分数=0/"+compared+"；无可用分数范围。");
                else out.printf(Locale.ROOT,"选区=%s；有分数=%d/%d；相关范围=%.4f到%.4f；最高分位于搜索边界=%d次。%n",
                        regions.get(i).id,availableByRegion[i],compared,minScore[i],maxScore[i],boundaryByRegion[i]);
            }
            out.println("疑似来源图跳过="+overlap+"；疑似重复对照图跳过="+duplicates+"。");
            out.println("指纹可能碰撞或漏掉修改后的副本；须人工核对样本身份与独立性，高分不证明同地点。边界提示仅描述搜索范围，不证明真实位移。");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("实验未完成，之前输出仅为部分结果："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
