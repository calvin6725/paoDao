package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Desktop-only local experiment. Not packaged in the app, never controls devices or reads a live screen. */
public final class OfflineSpawnCheck {
    private static final int MAX_CONFIG_BYTES=65536, MAX_IMAGE_BYTES=8*1024*1024;
    private static final class Image {
        final int width,height; final int[] pixels; final OfflineAuditSession.SampleKey fingerprint;
        Image(int width,int height,int[] pixels) {
            this.width=width; this.height=height; this.pixels=pixels;
            fingerprint=OfflineAuditSession.fingerprint(pixels,width,height);
        }
    }
    private static final class Item {
        final String label; final Path path;
        OfflineAuditSession.SampleKey fingerprint;
        Item(String label,Path path) { this.label=label; this.path=path; }
    }
    private OfflineSpawnCheck() { }
    private static Image read(Path file) throws IOException {
        if (Files.size(file)>MAX_IMAGE_BYTES) throw new IllegalArgumentException("图片文件超过8 MiB");
        try (ImageInputStream stream=ImageIO.createImageInputStream(file.toFile())) {
            if (stream==null) throw new IllegalArgumentException("图片无法读取");
            Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("图片格式无效");
            ImageReader reader=readers.next();
            try {
                reader.setInput(stream,true,true);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                if (w<1 || h<1 || w>4096 || h>4096 || (long)w*h>2000000) throw new IllegalArgumentException("图片尺寸无效或超过200万像素");
                BufferedImage decoded=reader.read(0);
                if (decoded==null || decoded.getWidth()!=w || decoded.getHeight()!=h) throw new IllegalArgumentException("图片解码失败");
                int[] pixels=decoded.getRGB(0,0,w,h,null,0,w);
                for (int pixel:pixels) if ((pixel>>>24)!=255) throw new IllegalArgumentException("图片含透明像素");
                return new Image(w,h,pixels);
            } finally { reader.dispose(); }
        }
    }
    private static Path resolve(Path base,String name) {
        if (name.isEmpty() || name.length()>4096) throw new IllegalArgumentException("图片路径无效");
        return base.resolve(name).normalize();
    }
    /** T label file crop-L T R B [search-L T R B]; V label-or-<none> file. Tab-delimited UTF-8. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args.length!=2 || !args[1].matches("9[0-9]|100")) throw new IllegalArgumentException("用法：OfflineSpawnCheck 配置文件 相似度百分比(90-100)");
            Path config=Paths.get(args[0]).toAbsolutePath().normalize();
            if (Files.size(config)>MAX_CONFIG_BYTES) throw new IllegalArgumentException("配置文件过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>120) throw new IllegalArgumentException("配置行数超过120");
            Path base=config.getParent(); OfflineTemplateBank bank=new OfflineTemplateBank(); List<Item> validation=new ArrayList<>();
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p=line.split("\\t",-1);
                if ((p.length==7 || p.length==11) && p[0].equals("T")) {
                    if (p[1].equals("<none>") || p[1].equals("<unlabeled>")) throw new IllegalArgumentException("保留标签不能用作模板名称");
                    Image image=read(resolve(base,p[2]));
                    ImageCrop.Result crop=ImageCrop.crop(image.pixels,image.width,image.height,p[3],p[4],p[5],p[6]);
                    // Seven columns preserve fixed-position behavior. An explicit search rectangle
                    // permits a small position shift but retains the bounded-work and ambiguity checks.
                    int start=p.length==11 ? 7 : 3;
                    OfflineTemplateBank.Window window=OfflineTemplateBank.Window.create(p[start],p[start+1],p[start+2],p[start+3],image.width,image.height,crop.width,crop.height);
                    bank.add(p[1],crop.pixels,crop.width,crop.height,image.fingerprint,window);
                } else if (p.length==3 && p[0].equals("V")) {
                    if (validation.size()>=100) throw new IllegalArgumentException("验证图片最多100张");
                    validation.add(new Item(p[1],resolve(base,p[2])));
                } else throw new IllegalArgumentException("配置格式无效，请检查制表符和列数");
            }
            if (bank.size()==0 || validation.isEmpty()) throw new IllegalArgumentException("至少需要一张模板来源图和一张验证图");
            Set<String> names=new HashSet<>(bank.names());
            for (Item item:validation) if (!item.label.equals("<none>") && !item.label.equals("<unlabeled>") && !names.contains(item.label))
                throw new IllegalArgumentException("验证标签不在候选中；负样本请标为<none>");
            // First inspect labels for identical decoded pixels, independently of file order.
            // Retain fingerprints only, not the images. Conflicting known labels make ALL
            // copies unusable for conclusions; <unlabeled> itself asserts no identity.
            Map<OfflineAuditSession.SampleKey,String> knownLabels=new HashMap<>();
            Set<OfflineAuditSession.SampleKey> conflicts=new HashSet<>();
            for (Item item:validation) {
                item.fingerprint=read(item.path).fingerprint;
                if (!item.label.equals("<unlabeled>")) {
                    String previous=knownLabels.putIfAbsent(item.fingerprint,item.label);
                    if (previous!=null && !previous.equals(item.label)) conflicts.add(item.fingerprint);
                }
            }
            OfflineAuditSession audit=new OfflineAuditSession();
            int overlap=0,duplicate=0,unlabeled=0,conflicting=0,ordinal=0; Set<OfflineAuditSession.SampleKey> seen=new HashSet<>();
            out.println("离线指定区域实验：各搜索区域外未比较；结果仅供人工核对，不控制设备。");
            for (Item item:validation) {
                ordinal++;
                Image image=read(item.path);
                if (!image.fingerprint.equals(item.fingerprint)) throw new IllegalArgumentException("验证图片在实验期间发生变化");
                if (bank.usesSource(image.fingerprint)) { overlap++; out.println("跳过：疑似模板来源图"); continue; }
                if (conflicts.contains(image.fingerprint)) {
                    conflicting++; out.println("第"+ordinal+"张跳过：疑似相同像素有互相矛盾的人工标签，需人工核对。"); continue;
                }
                if (!seen.add(image.fingerprint)) { duplicate++; out.println("跳过：疑似重复验证图"); continue; }
                List<OfflineSceneScanner.Candidate> candidates=bank.candidates("","","","",args[1],image.width,image.height);
                long now=System.nanoTime()/1000000L;
                OfflineSceneScanner.Result result=OfflineSceneScanner.scan(image.pixels,image.width,image.height,now,5000,candidates,()->System.nanoTime()/1000000L);
                if (item.label.equals("<unlabeled>")) {
                    unlabeled++;
                    out.println("第"+ordinal+"张未标注；结果="+result.state+(result.scene==null ? "" : "；候选="+result.scene)+"；不计入正确/错误统计。");
                    continue;
                }
                OfflineAuditSession.Config settings=new OfflineAuditSession.Config("","","","",args[1],image.width,image.height);
                String expected=item.label.equals("<none>") ? null : item.label;
                audit.record(names,expected,result.state,result.scene,settings,image.fingerprint);
                out.println("人工标注="+item.label+"；结果="+result.state+(result.scene==null ? "" : "；候选="+result.scene));
            }
            out.println("计数：已记录="+audit.total()+"，来源重叠跳过="+overlap+"，重复跳过="+duplicate
                    +"，未标注仅观察="+unlabeled+"，标签冲突跳过="+conflicting
                    +"，正确场景="+audit.count(RecognitionAudit.Verdict.CORRECT_SCENE)
                    +"，正确排除="+audit.count(RecognitionAudit.Verdict.CORRECT_NONE)
                    +"，误报="+audit.count(RecognitionAudit.Verdict.FALSE_POSITIVE)
                    +"，错场景="+audit.count(RecognitionAudit.Verdict.WRONG_SCENE)
                    +"，漏报="+audit.count(RecognitionAudit.Verdict.MISSED_SCENE)
                    +"，未判定="+audit.count(RecognitionAudit.Verdict.INCONCLUSIVE));
            out.println("需要人工确认样本独立与标签正确；指纹可能碰撞或漏掉修改后的副本。不能代表实际识别率。");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("实验未完成："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
