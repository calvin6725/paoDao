package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;

/** Offline numbers for manual comparison only; no location label, thresholds, capture or input. */
public final class OfflineColorGridProbe {
    private OfflineColorGridProbe() { }
    private static int number(String value) {
        if (!value.matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标或步长无效");
        return Integer.parseInt(value);
    }
    /** source target left top right bottom step. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=7) throw new IllegalArgumentException("用法：OfflineColorGridProbe 来源图 对照图 左 上 右 下 步长");
            OfflineLandmarkProbe.Image a=OfflineLandmarkProbe.read(Paths.get(args[0])), b=OfflineLandmarkProbe.read(Paths.get(args[1]));
            if (a.width!=b.width || a.height!=b.height) throw new IllegalArgumentException("图片尺寸不一致");
            if (Arrays.equals(a.pixels,b.pixels)) throw new IllegalArgumentException("来源和对照完整像素相同，不能作为独立对照");
            int l=number(args[2]),t=number(args[3]),r=number(args[4]),bottom=number(args[5]),step=number(args[6]);
            SceneColorGrid.Grid first=SceneColorGrid.sample(a.pixels,a.width,a.height,l,t,r,bottom,step);
            SceneColorGrid.Grid second=SceneColorGrid.sample(b.pixels,b.width,b.height,l,t,r,bottom,step);
            double[] cells=SceneColorGrid.intersections(first,second);
            double whole=SceneColorDistribution.intersection(SceneColorDistribution.sample(a.pixels,a.width,a.height,l,t,r,bottom,step),
                    SceneColorDistribution.sample(b.pixels,b.width,b.height,l,t,r,bottom,step));
            out.printf(Locale.ROOT,"整体=%.4f；左上=%.4f；右上=%.4f；左下=%.4f；右下=%.4f。%n",whole,cells[0],cells[1],cells[2],cells[3]);
            out.println("离线探索数值，不合并或排序；相同尺寸及非重复不能证明独立、地点或准确率，不得用于动作。");
            return 0;
        } catch (IOException | IllegalArgumentException e) { err.println("颜色网格比较未完成："+e.getMessage()); return 2; }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
