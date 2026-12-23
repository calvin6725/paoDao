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

/** Bounded, unordered pairwise color observations only. No scene labels, ranking, capture or actions. */
public final class OfflineColorGridMatrix {
    private static final int MAX_CONFIG=65536,MAX_IMAGES=16;
    private static final long MAX_PIXELS=16_000_000L,MAX_IDENTITY_WORK=48_000_000L;
    private static final class Item {
        final String id; final Path path; OfflineLandmarkProbe.Image image;
        SceneColorDistribution.Histogram whole; SceneColorGrid.Grid grid;
        Item(String id,Path path) { this.id=id; this.path=path; }
    }
    private OfflineColorGridMatrix() { }
    private static int number(String s) {
        if (!s.matches("[0-9]{1,4}")) throw new IllegalArgumentException("坐标或步长无效");
        return Integer.parseInt(s);
    }
    /** UTF-8 TSV: one R left top right bottom step; 2–16 I image-id path entries. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineColorGridMatrix 配置.tsv");
            Path config=Paths.get(args[0]).toAbsolutePath().normalize(),base=config.getParent();
            if (Files.size(config)>MAX_CONFIG) throw new IllegalArgumentException("配置文件过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>1000) throw new IllegalArgumentException("配置行数过多");
            List<Item> images=new ArrayList<>(); Set<String> ids=new HashSet<>(); int[] region=null;
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] fields=line.split("\\t",-1);
                if (fields.length==6 && fields[0].equals("R")) {
                    if (region!=null) throw new IllegalArgumentException("只能设置一个区域");
                    region=new int[]{number(fields[1]),number(fields[2]),number(fields[3]),number(fields[4]),number(fields[5])};
                } else if (fields.length==3 && fields[0].equals("I")) {
                    String id=OfflineSampleInventory.id(fields[1]);
                    if (!ids.add(id)) throw new IllegalArgumentException("图片编号重复");
                    if (images.size()>=MAX_IMAGES) throw new IllegalArgumentException("图片最多16张");
                    if (fields[2].isEmpty() || fields[2].length()>4096) throw new IllegalArgumentException("图片路径无效");
                    images.add(new Item(id,base.resolve(fields[2]).normalize()));
                } else throw new IllegalArgumentException("配置格式无效");
            }
            if (region==null || images.size()<2) throw new IllegalArgumentException("需要一个区域和至少两张图片");
            long total=0; int width=-1,height=-1;
            for (Item item:images) {
                item.image=OfflineLandmarkProbe.read(item.path);
                if (width<0) { width=item.image.width; height=item.image.height; }
                if (item.image.width!=width || item.image.height!=height) throw new IllegalArgumentException("图片尺寸不一致");
                total+=(long)width*height; if (total>MAX_PIXELS) throw new IllegalArgumentException("图片总像素超限");
            }
            long pairCount=(long)images.size()*(images.size()-1)/2;
            if (pairCount*width*height>MAX_IDENTITY_WORK) throw new IllegalArgumentException("完整像素去重比较量超限");
            for (Item item:images) {
                item.whole=SceneColorDistribution.sample(item.image.pixels,width,height,region[0],region[1],region[2],region[3],region[4]);
                item.grid=SceneColorGrid.sample(item.image.pixels,width,height,region[0],region[1],region[2],region[3],region[4]);
            }
            out.println("离线逐对原始数值；每对只列一次，不选胜者、不排序、不分类或执行动作。");
            int processed=0,duplicates=0;
            for (int i=0;i<images.size();i++) for (int j=i+1;j<images.size();j++) {
                Item a=images.get(i),b=images.get(j);
                if (Arrays.equals(a.image.pixels,b.image.pixels)) { duplicates++; out.println(a.id+" / "+b.id+"：完整像素重复，跳过。"); continue; }
                double whole=SceneColorDistribution.intersection(a.whole,b.whole); double[] c=SceneColorGrid.intersections(a.grid,b.grid);
                out.printf(Locale.ROOT,"%s / %s：整体=%.4f；左上=%.4f；右上=%.4f；左下=%.4f；右下=%.4f。%n",
                        a.id,b.id,whole,c[0],c[1],c[2],c[3]); processed++;
            }
            out.println("比较="+processed+"对；完整像素重复="+duplicates+"对。未检查同局或使用历史，不能证明独立、未见、地点或准确率。");
            return 0;
        } catch (IOException | IllegalArgumentException e) { err.println("颜色矩阵未完成："+e.getMessage()); return 2; }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
