package com.paodao.safeprobe;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Explicit still-image intake only. Produces file-version snapshot, not sample labels or classification. */
public final class OfflineAnnularIntake {
    private static final int MAX_FILES=20,MAX_FILE=8*1024*1024;
    private static final long MAX_TOTAL=64L*1024*1024;
    private OfflineAnnularIntake() { }
    private static byte[] read(Path p,long remaining) throws IOException {
        if (!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)) throw new IllegalArgumentException("图片不存在、不是普通文件或为符号链接");
        try (InputStream in=Files.newInputStream(p,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS);
             ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[8192]; int n; long count=0;
            while ((n=in.read(buffer))!=-1) {
                count+=n;
                if (count>MAX_FILE || count>remaining) throw new IllegalArgumentException("单图或批次字节数超限");
                bytes.write(buffer,0,n);
            }
            return bytes.toByteArray();
        }
    }
    private static void checkImage(byte[] bytes) throws IOException {
        try (ImageInputStream stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (stream==null) throw new IllegalArgumentException("无法读取图片");
            Iterator<ImageReader> readers=ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("图片格式不可识别");
            ImageReader reader=readers.next();
            try {
                reader.setInput(stream,true,true);
                if (reader.getWidth(0)!=1280 || reader.getHeight(0)!=579)
                    throw new IllegalArgumentException("图片尺寸不是1280×579；不要强行缩放，需另行核对布局");
                BufferedImage image=reader.read(0);
                if (image==null || image.getWidth()!=1280 || image.getHeight()!=579) throw new IllegalArgumentException("图片解码失败");
                if (image.getColorModel().hasAlpha()) {
                    for (int y=0;y<579;y++) for (int x=0;x<1280;x++)
                        if ((image.getRGB(x,y)>>>24)!=255) throw new IllegalArgumentException("图片含透明像素");
                }
            } finally { reader.dispose(); }
        }
    }
    /** One directory, explicit paths only. Complete snapshot or no stdout; no image labels inferred. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length<1 || args.length>MAX_FILES) throw new IllegalArgumentException("用法：1至20张同目录图片（明确指定每张）");
            Set<String> names=new HashSet<>(),hashes=new HashSet<>(); List<String> lines=new ArrayList<>();
            Path parent=null; long total=0;
            for (int i=0;i<args.length;i++) {
                try {
                    Path path=Paths.get(args[i]).toAbsolutePath().normalize();
                    String name=path.getFileName().toString();
                    if (!name.matches("[A-Za-z0-9_-]{1,60}\\.(jpg|jpeg|png)")) throw new IllegalArgumentException("名称须为英文数字、下划线或短横线和小写图片扩展名");
                    if (parent==null) parent=path.getParent();
                    if (!parent.equals(path.getParent())) throw new IllegalArgumentException("图片必须位于同一目录");
                    if (!names.add(name)) throw new IllegalArgumentException("图片名称重复");
                    byte[] bytes=read(path,MAX_TOTAL-total); total+=bytes.length;
                    checkImage(bytes);
                    byte[] hash=MessageDigest.getInstance("SHA-256").digest(bytes);
                    StringBuilder hex=new StringBuilder(64);
                    for (byte b:hash) hex.append(String.format(Locale.ROOT,"%02x",b&255));
                    if (!hashes.add(hex.toString())) throw new IllegalArgumentException("图片文件字节摘要重复，需人工核对");
                    lines.add(name+"\t"+hex);
                } catch (IOException | IllegalArgumentException e) {
                    throw new IllegalArgumentException("图片"+(i+1)+"准备失败："+e.getMessage());
                }
            }
            out.println("# 显式图片的文件字节快照；不证明地点、对局、独立性、未见性或布局适用。");
            for (String line:lines) out.println(line);
            err.println("已检查"+lines.size()+"张显式图片的解码尺寸和透明度；版本清单只反映读取时的字节，需人工核实分组与使用历史。");
            return 0;
        } catch (IllegalArgumentException | NoSuchAlgorithmException e) {
            err.println("图片准备未完成："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
