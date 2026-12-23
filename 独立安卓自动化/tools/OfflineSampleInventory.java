package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Manual metadata inventory only. Does not open images or verify labels or independence. */
public final class OfflineSampleInventory {
    private static final int MAX_BYTES=65536, MAX_LINES=1000, MAX_IMAGES=500;
    private static final class Group {
        int images,unknown;
        final Set<String> sessions=new LinkedHashSet<>();
    }
    private OfflineSampleInventory() { }
    static String id(String value) {
        if (value.isEmpty() || value.length()>64 || !value.equals(value.trim()) || value.equals("?"))
            throw new IllegalArgumentException("编号无效");
        for (int i=0;i<value.length();i++) if (Character.isISOControl(value.charAt(i))) throw new IllegalArgumentException("编号无效");
        return value;
    }
    /** TSV columns: image-id, user-confirmed same-location group, known session id or ?. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || args.length!=1) throw new IllegalArgumentException("用法：OfflineSampleInventory 样本表.tsv");
            Path config=Paths.get(args[0]);
            if (Files.size(config)>MAX_BYTES) throw new IllegalArgumentException("样本表过大");
            List<String> lines=Files.readAllLines(config,StandardCharsets.UTF_8);
            if (lines.size()>MAX_LINES) throw new IllegalArgumentException("样本表行数过多");
            Map<String,Group> groups=new LinkedHashMap<>(); Set<String> images=new LinkedHashSet<>();
            for (String line:lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                String[] fields=line.split("\\t",-1);
                if (fields.length!=3) throw new IllegalArgumentException("样本表格式无效，请检查制表符和列数");
                String image=id(fields[0]),groupId=id(fields[1]);
                String session=fields[2].equals("?") ? null : id(fields[2]);
                if (!images.add(image)) throw new IllegalArgumentException("图片编号重复");
                if (images.size()>MAX_IMAGES) throw new IllegalArgumentException("图片超过500条");
                Group group=groups.computeIfAbsent(groupId,k -> new Group());
                group.images++;
                if (session==null) group.unknown++; else group.sessions.add(session);
            }
            if (images.isEmpty()) throw new IllegalArgumentException("样本表为空");
            out.println("仅汇总人工记录，不读取图片、不验证地点或对局，不判断分类或准确率。");
            for (Map.Entry<String,Group> entry:groups.entrySet()) {
                Group g=entry.getValue();
                out.println("分组="+entry.getKey()+"；图片="+g.images+"；记录的对局编号数="+g.sessions.size()+"；对局未知的图片="+g.unknown+"。");
            }
            out.println("相同对局编号是相关样本；未知不计为新对局。不同编号也不能证明独立或正确；不同分组不自动视为不同地点。");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("样本表未完成："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
