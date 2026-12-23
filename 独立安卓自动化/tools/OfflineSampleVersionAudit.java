package com.paodao.safeprobe;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.DirectoryStream;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Offline file-byte version check only; not a photo identity, labeling, or independence check. */
public final class OfflineSampleVersionAudit {
    private static final int MAX_MANIFEST=32768, MAX_FILES=32, MAX_FILE=8*1024*1024, MAX_DIRECTORY_ENTRIES=512;
    private static final long MAX_TOTAL=64L*1024*1024;
    private static final class Entry {
        final String name,expected;
        Entry(String name,String expected) { this.name=name; this.expected=expected; }
    }
    private OfflineSampleVersionAudit() { }
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=2) throw new IllegalArgumentException("用法：OfflineSampleVersionAudit 清单.tsv 图片目录");
            Path manifest=Paths.get(args[0]),dir=Paths.get(args[1]).toAbsolutePath().normalize();
            if (Files.size(manifest)>MAX_MANIFEST || !Files.isDirectory(dir)) throw new IllegalArgumentException("清单过大或图片目录无效");
            List<String> lines=Files.readAllLines(manifest,StandardCharsets.UTF_8);
            List<Entry> entries=new ArrayList<>(); Set<String> names=new HashSet<>();
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] p=line.split("\\t",-1);
                if (p.length!=2 || !p[0].matches("[A-Za-z0-9_-]{1,60}\\.(jpg|jpeg|png)") || !p[1].matches("[0-9a-f]{64}"))
                    throw new IllegalArgumentException("清单格式、图片名称或摘要无效");
                if (!names.add(p[0])) throw new IllegalArgumentException("图片名称重复");
                entries.add(new Entry(p[0],p[1]));
                if (entries.size()>MAX_FILES) throw new IllegalArgumentException("图片超过32张");
            }
            if (entries.isEmpty()) throw new IllegalArgumentException("清单为空");
            List<String> output=new ArrayList<>(); long total=0; boolean changed=false;
            List<String> extra=new ArrayList<>(); int listed=0;
            try (DirectoryStream<Path> stream=Files.newDirectoryStream(dir)) {
                for (Path path:stream) {
                    if (++listed>MAX_DIRECTORY_ENTRIES) throw new IllegalArgumentException("目录条目超过512，请缩小检查范围");
                    String name=path.getFileName().toString(); String lower=name.toLowerCase(Locale.ROOT);
                    if ((lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")) && !names.contains(name)) extra.add(name);
                }
            }
            java.util.Collections.sort(extra);
            for (Entry entry:entries) {
                Path file=dir.resolve(entry.name);
                if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) { output.add(entry.name+"：缺失或不是普通文件"); changed=true; continue; }
                long length=Files.size(file);
                if (length>MAX_FILE || length>MAX_TOTAL-total) throw new IllegalArgumentException("图片或批次字节数超限");
                MessageDigest digest=MessageDigest.getInstance("SHA-256"); long count=0;
                try (InputStream input=Files.newInputStream(file)) {
                    byte[] buf=new byte[8192]; int n;
                    while ((n=input.read(buf))!=-1) {
                        count+=n; if (count>MAX_FILE || count>MAX_TOTAL-total) throw new IllegalArgumentException("图片或批次字节数超限");
                        digest.update(buf,0,n);
                    }
                }
                total+=count;
                if (count!=length) throw new IOException("文件读取期间大小发生变化");
                StringBuilder actual=new StringBuilder(64); for (byte b:digest.digest()) actual.append(String.format(Locale.ROOT,"%02x",b&255));
                if (!entry.expected.contentEquals(actual)) { output.add(entry.name+"：内容与清单不同"); changed=true; }
                else output.add(entry.name+"：文件字节与清单一致");
            }
            if (!extra.isEmpty()) { output.add("清单外图片条目数="+extra.size()+"（名称未列出；请人工核对目录）"); changed=true; }
            out.println("仅核对文件字节版本，不判断截图地点、对局、独立性或使用历史：");
            for (String line:output) out.println(line);
            out.println("不同文件可来自同局或同一截图的重编码；相同文件不证明标注正确。不得用于地点判断或设备动作。");
            return changed ? 1 : 0;
        } catch (IOException | IllegalArgumentException | NoSuchAlgorithmException e) {
            err.println("版本检查未完成："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
