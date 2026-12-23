package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;

/** Offline raw observations using the same fixed-preset candidate engine as the Android still-image page. */
public final class OfflineAnnularBatch {
    private static final int MAX_TARGETS=16;
    private OfflineAnnularBatch() { }
    private static String safeReason(Exception error) {
        String reason=error.getMessage();
        if (reason==null || reason.isEmpty()) return error.getClass().getSimpleName();
        reason=reason.replaceAll("[\\p{Cntrl}]", " ");
        return reason.length()>240 ? reason.substring(0,240)+"…" : reason;
    }
    /** Args: 2–4 reference paths, --, 1–16 target paths. Rows use only argument-order indices. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null) throw new IllegalArgumentException("缺少参数");
            int separator=-1;
            for (int i=0;i<args.length;i++) if ("--".equals(args[i])) {
                if (separator!=-1) throw new IllegalArgumentException("分隔符只能出现一次"); separator=i;
            }
            if (separator<2 || separator>4 || args.length-separator-1<1 || args.length-separator-1>MAX_TARGETS)
                throw new IllegalArgumentException("用法：2至4张参考图 -- 1至16张对照图");
            AnnularCandidateComparison candidates=new AnnularCandidateComparison();
            for (int i=0;i<separator;i++) {
                try {
                    OfflineLandmarkProbe.Image image=OfflineLandmarkProbe.read(Paths.get(args[i]));
                    candidates.add(image.pixels,image.width,image.height,"");
                } catch (IOException | IllegalArgumentException e) {
                    throw new IllegalArgumentException("参考图"+(i+1)+"无法载入或加入："+safeReason(e));
                }
            }
            out.println("# 探索性原始数据；固定1280x579、中心166,115、内外半径16,60、步长2、搜索±4。");
            out.println("# 编号依命令行输入顺序；不排序、不判地点；疑似重复目标会拒绝，不能证明其他样本独立。");
            out.println("# 每个对照图整批成功才输出该图全部候选；error 行表示该图未取得任何候选结果。退出码2表示至少一项失败。");
            out.println("target\tcandidate\tstatus\tscore\tdx\tdy\tsamples\tscored\tpositions\tboundary");
            boolean failed=false;
            Set<OfflineAuditSession.SampleKey> seenTargets=new HashSet<>();
            for (int i=separator+1;i<args.length;i++) {
                int targetIndex=i-separator;
                try {
                    OfflineLandmarkProbe.Image image=OfflineLandmarkProbe.read(Paths.get(args[i]));
                    OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(image.pixels,image.width,image.height);
                    if (!seenTargets.add(key)) throw new IllegalArgumentException("疑似重复对照画面（非安全指纹），请检查目标清单");
                    List<AnnularCandidateComparison.Observation> observations=candidates.compare(image.pixels,image.width,image.height);
                    for (AnnularCandidateComparison.Observation observation:observations) {
                        AnnularCorrelation.Result r=observation.result;
                        if (r.available) out.printf(Locale.ROOT,"%d\t%d\tok\t%.8f\t%d\t%d\t%d\t%d\t%d\t%s%n",targetIndex,observation.index,r.score,r.dx,r.dy,r.samples,r.scored,r.positions,r.boundary);
                        else out.printf(Locale.ROOT,"%d\t%d\tunavailable\t-\t-\t-\t%d\t%d\t%d\t-%n",targetIndex,observation.index,r.samples,r.scored,r.positions);
                    }
                } catch (IOException | IllegalArgumentException e) {
                    failed=true;
                    out.printf(Locale.ROOT,"%d\t-\terror\t-\t-\t-\t-\t-\t-\t-%n",targetIndex);
                    // Paths and exception text are intentionally omitted from the data table.
                    err.println("对照图"+targetIndex+"未完成："+safeReason(e));
                }
            }
            return failed ? 2 : 0;
        } catch (IllegalArgumentException e) {
            err.println("批量对照未开始："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
