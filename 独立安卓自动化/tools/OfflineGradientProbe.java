package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;

/** Desktop static-image experiment only. Not a scene detector or action source. */
public final class OfflineGradientProbe {
    private OfflineGradientProbe() { }
    private static int number(String s) {
        if (!s.matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标或步长无效");
        return Integer.parseInt(s);
    }
    private static String format(SceneGradientGrid.Cell cell) {
        return cell.available ? String.format(Locale.ROOT,"%.4f",cell.intersection) : "不可用（无梯度）";
    }
    /** source target left top right bottom step. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=7) throw new IllegalArgumentException("用法：OfflineGradientProbe 来源图 对照图 左 上 右 下 步长");
            OfflineLandmarkProbe.Image a=OfflineLandmarkProbe.read(Paths.get(args[0])),b=OfflineLandmarkProbe.read(Paths.get(args[1]));
            if (a.width!=b.width || a.height!=b.height) throw new IllegalArgumentException("图片尺寸不一致");
            if (Arrays.equals(a.pixels,b.pixels)) throw new IllegalArgumentException("来源与对照完整像素相同");
            int l=number(args[2]),t=number(args[3]),r=number(args[4]),bottom=number(args[5]),step=number(args[6]);
            SceneGradientGrid.Cell[] cells=SceneGradientGrid.intersections(SceneGradientGrid.sample(a.pixels,a.width,a.height,l,t,r,bottom,step),
                    SceneGradientGrid.sample(b.pixels,b.width,b.height,l,t,r,bottom,step));
            out.println("梯度方向交集：左上="+format(cells[0])+"；右上="+format(cells[1])+"；左下="+format(cells[2])+"；右下="+format(cells[3])+"。");
            String[] names={"左上","右上","左下","右下"};
            for (int i=0;i<cells.length;i++) {
                SceneGradientGrid.Cell c=cells[i];
                out.printf(Locale.ROOT,"%s 梯度支持（来源/对照）：非零 %d/%d、%d/%d；平均幅度 %.4f/%.4f。%n",
                        names[i],c.firstNonzero,c.firstSamples,c.secondNonzero,c.secondSamples,c.firstMeanMagnitude,c.secondMeanMagnitude);
            }
            out.println("仅离线探索；无梯度不可视为零分，非零或幅度不证明纹理可靠。非重复不证明独立。分数不判断地点、准确率或授权动作。"); return 0;
        } catch (IOException | IllegalArgumentException e) { err.println("梯度网格比较未完成："+e.getMessage()); return 2; }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
