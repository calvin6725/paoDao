package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.Locale;

/** User-supplied still-image diagnostics only; no input, capture or scene decision. */
public final class OfflineAnnularProbe {
    private OfflineAnnularProbe() { }
    private static int number(String s) {
        if (!s.matches("[0-9]{1,4}")) throw new IllegalArgumentException("参数须为非负整数");
        return Integer.parseInt(s);
    }
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=8) throw new IllegalArgumentException("用法：来源图 对照图 中心X 中心Y 内半径 外半径 采样步长 搜索半径");
            OfflineLandmarkProbe.Image source=OfflineLandmarkProbe.read(Paths.get(args[0])),target=OfflineLandmarkProbe.read(Paths.get(args[1]));
            if (source.width!=target.width || source.height!=target.height) throw new IllegalArgumentException("图片尺寸不一致");
            AnnularCorrelation.Result r=AnnularCorrelation.compare(source.pixels,target.pixels,source.width,source.height,
                    number(args[2]),number(args[3]),number(args[4]),number(args[5]),number(args[6]),number(args[7]));
            if (r.available) out.printf(Locale.ROOT,"环形相关=%.4f；偏移=(%d,%d)；采样=%d；有分=%d/%d；%s。%n",r.score,r.dx,r.dy,r.samples,r.scored,r.positions,r.boundary ? "触及搜索边界" : "未触及搜索边界");
            else out.printf(Locale.ROOT,"无可用分数（低纹理）；采样=%d；有分=%d/%d。%n",r.samples,r.scored,r.positions);
            out.println("仅静态探索；掩膜无法排除所有动态界面，非重复不证明独立；分数和偏移不判断地点、准确率或授权动作。");
            return 0;
        } catch (IOException | IllegalArgumentException e) { err.println("环形对照未完成："+e.getMessage()); return 2; }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
