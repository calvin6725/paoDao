package com.paodao.safeprobe;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Checks only explicit human-entered metadata. Does not open images or enforce use by other tools. */
public final class OfflineSplitCheck {
    private static final int MAX_BYTES=65536,MAX_LINES=1000,MAX_IMAGES=500;
    private static final class Sample {
        final String group,session;
        String role,usage;
        Sample(String group,String session) { this.group=group; this.session=session; }
    }
    private static final class GroupSummary {
        int reference,validation,excluded;
        final Set<String> referenceSessions=new LinkedHashSet<>(),validationSessions=new LinkedHashSet<>();
    }
    private OfflineSplitCheck() { }
    private static List<String> read(Path file) throws IOException {
        if (Files.size(file)>MAX_BYTES) throw new IllegalArgumentException("文件过大");
        List<String> lines=Files.readAllLines(file,StandardCharsets.UTF_8);
        if (lines.size()>MAX_LINES) throw new IllegalArgumentException("行数过多");
        return lines;
    }
    private static boolean skip(String s) { return s.trim().isEmpty() || s.startsWith("#"); }
    /** Inventory: image, group, session or ?. Split: image, reference|validation|exclude. */
    static int run(String[] args,PrintStream out,PrintStream err) {
        try {
            if (args==null || (args.length!=2 && args.length!=3)) throw new IllegalArgumentException("用法：OfflineSplitCheck 样本表.tsv 划分表.tsv [使用记录.tsv]");
            Map<String,Sample> samples=new LinkedHashMap<>();
            for (String line:read(Paths.get(args[0]))) {
                if (skip(line)) continue;
                String[] p=line.split("\\t",-1);
                if (p.length!=3) throw new IllegalArgumentException("样本表格式无效");
                String image=OfflineSampleInventory.id(p[0]); String group=OfflineSampleInventory.id(p[1]);
                String session=p[2].equals("?") ? null : OfflineSampleInventory.id(p[2]);
                if (samples.putIfAbsent(image,new Sample(group,session))!=null) throw new IllegalArgumentException("样本表图片编号重复");
                if (samples.size()>MAX_IMAGES) throw new IllegalArgumentException("图片超过500条");
            }
            if (samples.isEmpty()) throw new IllegalArgumentException("样本表为空");
            Map<String,String> sessionRoles=new HashMap<>(); int reference=0,validation=0,excluded=0;
            for (String line:read(Paths.get(args[1]))) {
                if (skip(line)) continue;
                String[] p=line.split("\\t",-1);
                if (p.length!=2) throw new IllegalArgumentException("划分表格式无效");
                Sample sample=samples.get(OfflineSampleInventory.id(p[0]));
                if (sample==null) throw new IllegalArgumentException("划分表含未登记图片");
                if (sample.role!=null) throw new IllegalArgumentException("划分表图片编号重复");
                if (!p[1].equals("reference") && !p[1].equals("validation") && !p[1].equals("exclude"))
                    throw new IllegalArgumentException("划分角色无效");
                sample.role=p[1];
                if (p[1].equals("exclude")) { excluded++; continue; }
                if (sample.session==null) throw new IllegalArgumentException("对局未知的图片只能标记 exclude");
                String previous=sessionRoles.putIfAbsent(sample.session,p[1]);
                if (previous!=null && !previous.equals(p[1])) throw new IllegalArgumentException("同一对局不能同时用于参考和验证");
                if (p[1].equals("reference")) reference++; else validation++;
            }
            for (Sample sample:samples.values()) if (sample.role==null) throw new IllegalArgumentException("样本表中存在未划分图片，请明确设为 exclude");
            if (reference==0 || validation==0) throw new IllegalArgumentException("至少需要一张参考图和一张验证图");
            // Optional self-reported provenance; even excluded frames from a validation session
            // must be recorded as not used, otherwise the whole session may have influenced design.
            if (args.length==3) {
                for (String line:read(Paths.get(args[2]))) {
                    if (skip(line)) continue;
                    String[] p=line.split("\\t",-1);
                    if (p.length!=2) throw new IllegalArgumentException("使用记录格式无效");
                    Sample sample=samples.get(OfflineSampleInventory.id(p[0]));
                    if (sample==null) throw new IllegalArgumentException("使用记录含未登记图片");
                    if (sample.usage!=null) throw new IllegalArgumentException("使用记录图片编号重复");
                    if (!p[1].equals("used") && !p[1].equals("not_used") && !p[1].equals("unknown"))
                        throw new IllegalArgumentException("使用记录状态无效");
                    sample.usage=p[1];
                }
                Set<String> validationGroups=new LinkedHashSet<>();
                for (Sample sample:samples.values()) if ("validation".equals(sample.role)) validationGroups.add(sample.group);
                for (Sample sample:samples.values()) {
                    if (sample.usage==null) throw new IllegalArgumentException("使用记录不完整");
                    // An excluded, unknown-session frame in a validation location could belong to that
                    // validation session; don't overlook a known or uncertain prior use.
                    if (sample.session==null && validationGroups.contains(sample.group) && !sample.usage.equals("not_used"))
                        throw new IllegalArgumentException("验证地点有对局未知且已使用或未知使用状态的图片，不能确认验证对局未使用");
                    if (sample.session!=null && "validation".equals(sessionRoles.get(sample.session)) &&
                            !sample.usage.equals("not_used"))
                        throw new IllegalArgumentException("验证对局有已使用或未知使用状态的图片，不能当作未用对局");
                }
            }
            Map<String,GroupSummary> groups=new LinkedHashMap<>();
            for (Sample sample:samples.values()) {
                GroupSummary group=groups.computeIfAbsent(sample.group,k -> new GroupSummary());
                switch (sample.role) {
                    case "reference": group.reference++; group.referenceSessions.add(sample.session); break;
                    case "validation": group.validation++; group.validationSessions.add(sample.session); break;
                    default: group.excluded++; break;
                }
            }
            out.println("人工记录检查通过：参考="+reference+"；验证="+validation+"；排除="+excluded+"。");
            for (Map.Entry<String,GroupSummary> entry:groups.entrySet()) {
                GroupSummary g=entry.getValue();
                String missing=g.reference==0 && g.validation==0 ? "参考和验证均缺" :
                        g.reference==0 ? "缺参考" : g.validation==0 ? "缺验证" : "参考和验证均有记录";
                out.println("分组="+entry.getKey()+"；参考="+g.reference+"（记录对局="+g.referenceSessions.size()+
                        "）；验证="+g.validation+"（记录对局="+g.validationSessions.size()+"）；排除="+g.excluded+"；"+missing+"。");
            }
            out.println(args.length==3 ? "已核对人工使用记录；not_used 只是人工声明，不证明未参与选区、算法、调参或探索。" :
                    "未提供使用记录：没有检查验证图片或同局图片是否用于探索，不代表未见。" );
            out.println("仅检查显式编号；不读取图片，不证明样本、标注或对局独立，不检查选区和阈值是否看过验证图。其他分组的未知对局也可能相关，需人工核对。");
            out.println("分组有参考和验证只表示人工记录齐全，不证明图片未见、标注正确或可以评估。不同分组不自动是负样本；本工具不约束其他实验，检查通过不证明准确率或可用于动作。");
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            err.println("划分检查未通过："+e.getMessage()); return 2;
        }
    }
    public static void main(String[] args) { System.exit(run(args,System.out,System.err)); }
}
