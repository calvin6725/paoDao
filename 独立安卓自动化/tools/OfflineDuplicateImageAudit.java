package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;

/** Offline exact decoded-pixel audit only. Never classifies scenes or proves image independence. */
public final class OfflineDuplicateImageAudit {
    private static final int MAX_CONFIG=65536,MAX_IMAGES=32,MAX_FILE=8*1024*1024,MAX_PIXELS=2_000_000;
    private static final long MAX_TOTAL=16_000_000L,MAX_WORK=32_000_000L;
    private static final class Image {
        final String id; final int width,height; final int[] pixels;
        Image(String id,int width,int height,int[] pixels) {
            this.id=id; this.width=width; this.height=height; this.pixels=pixels;
        }
    }
    private OfflineDuplicateImageAudit() { }
    private static Image read(String id,Path path,long remaining) throws IOException {
        if (!Files.isRegularFile(path) || Files.size(path)>MAX_FILE) throw new IllegalArgumentException("图片不存在、不是普通文件或超过8 MiB");
        try (FileImageInputStream stream=new FileImageInputStream(path.toFile())) {
            Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("图片格式不可读");
            ImageReader reader=readers.next();
            try {
                reader.setInput(stream,true,true);
                int w=reader.getWidth(0),h=reader.getHeight(0);
                if (w<1 || h<1 || w>4096 || h>4096 || (long)w*h>MAX_PIXELS || (long)w*h>remaining)
                    throw new IllegalArgumentException("图片尺寸或总像素超限");
                BufferedImage image=reader.read(0);
                if (image==null || image.getWidth()!=w || image.getHeight()!=h) throw new IllegalArgumentException("图片解码失败");
                return new Image(id,w,h,image.getRGB(0,0,w,h,null,0,w));
            } finally { reader.dispose(); }
        }
    }
    /** UTF-8 TSV: image ID, reference|validation, path relative to manifest (or absolute). */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineDuplicateImageAudit 图片清单.tsv");
            Path manifest=Paths.get(args[0]).toAbsolutePath().normalize();
            if (Files.size(manifest)>MAX_CONFIG) throw new IllegalArgumentException("清单过大");
            List<String> lines=Files.readAllLines(manifest,StandardCharsets.UTF_8);
            if (lines.size()>1000) throw new IllegalArgumentException("清单行数过多");
            List<Image> references=new ArrayList<>(),validations=new ArrayList<>(); Set<String> ids=new HashSet<>();
            long pixels=0;
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] fields=line.split("\\t",-1);
                if (fields.length!=3) throw new IllegalArgumentException("清单格式无效");
                String id=OfflineSampleInventory.id(fields[0]),role=fields[1],name=fields[2];
                if (!ids.add(id)) throw new IllegalArgumentException("图片编号重复");
                if (ids.size()>MAX_IMAGES) throw new IllegalArgumentException("最多32张图片");
                if (!role.equals("reference") && !role.equals("validation")) throw new IllegalArgumentException("图片角色无效");
                if (name.isEmpty() || name.length()>4096) throw new IllegalArgumentException("图片路径无效");
                Image img=read(id,manifest.getParent().resolve(name).normalize(),MAX_TOTAL-pixels);
                pixels+=(long)img.width*img.height;
                (role.equals("reference") ? references : validations).add(img);
            }
            if (references.isEmpty() || validations.isEmpty()) throw new IllegalArgumentException("需要参考图和验证图");
            long work=0;
            for (Image ref:references) for (Image val:validations) if (ref.width==val.width && ref.height==val.height) {
                work+=(long)ref.width*ref.height;
                if (work>MAX_WORK) throw new IllegalArgumentException("跨集合像素比较量超限");
            }
            List<String> duplicates=new ArrayList<>();
            for (Image ref:references) for (Image val:validations)
                if (ref.width==val.width && ref.height==val.height && Arrays.equals(ref.pixels,val.pixels))
                    duplicates.add(ref.id+" = "+val.id);
            out.println("仅比较参考与验证的解码后完整像素；参考="+references.size()+"；验证="+validations.size()+"。");
            if (duplicates.isEmpty()) out.println("未发现完整像素完全相同的跨集合图片。");
            else { out.println("发现跨集合完整像素重复："); for (String pair:duplicates) out.println(pair); }
            out.println("不检查同局、近似图片、改尺寸、裁剪、重压缩或图片使用历史；未发现重复不代表独立、未见或识别准确。结果不能驱动动作。");
            return duplicates.isEmpty() ? 0 : 1;
        } catch (IOException | IllegalArgumentException e) {
            err.println("图片重复检查未完成："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
