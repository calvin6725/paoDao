package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;

/** Bounded in-memory candidates for manual diagnostics, never executes actions. */
public final class OfflineTemplateBank {
    public static final int MAX_ENTRIES=8, MAX_TOTAL_PIXELS=800000, MAX_ENTRY_PIXELS=200000;
    private static final class Entry {
        final String name; final int[] pixels; final int width,height;
        final OfflineAuditSession.SampleKey source;
        Entry(String name,int[] pixels,int width,int height,OfflineAuditSession.SampleKey source) {
            this.name=name; this.pixels=pixels; this.width=width; this.height=height; this.source=source;
        }
    }
    private final List<Entry> entries=new ArrayList<>();
    private int total;
    public void add(String name,int[] pixels,int width,int height) { add(name,pixels,width,height,null); }
    /** Source fingerprint is optional and only helps detect some in-sample tests. */
    public void add(String name,int[] pixels,int width,int height,OfflineAuditSession.SampleKey source) {
        if (name == null || name.isEmpty() || name.length()>40 || !name.equals(name.trim())) throw new IllegalArgumentException("场景名称须为1至40字符且首尾无空白");
        for (int i=0;i<name.length();i++) if (Character.isISOControl(name.charAt(i))) throw new IllegalArgumentException("场景名称不能包含控制字符");
        if (pixels == null || width < 1 || height < 1 || (long)width*height != pixels.length || pixels.length > MAX_ENTRY_PIXELS)
            throw new IllegalArgumentException("单个模板最多20万像素");
        if (entries.size() >= MAX_ENTRIES || total > MAX_TOTAL_PIXELS-pixels.length) throw new IllegalArgumentException("最多8个模板且总共不超过80万像素");
        for (int pixel:pixels) if ((pixel >>> 24) != 255) throw new IllegalArgumentException("模板不能含透明像素");
        for (Entry e:entries) if (e.name.equals(name) && e.width==width && e.height==height && Arrays.equals(e.pixels,pixels))
            throw new IllegalArgumentException("该场景已有完全相同的模板");
        entries.add(new Entry(name,pixels.clone(),width,height,source)); total+=pixels.length;
    }
    public void clear() { entries.clear(); total=0; }
    public int size() { return entries.size(); }
    public boolean usesSource(OfflineAuditSession.SampleKey sample) {
        if (sample==null) return false;
        for (Entry e:entries) if (sample.equals(e.source)) return true;
        return false;
    }
    public List<String> names() { LinkedHashSet<String> names=new LinkedHashSet<>(); for (Entry e:entries) names.add(e.name); return new ArrayList<>(names); }
    /** Number of templates per scene in insertion order, for display only. */
    public List<String> descriptions() {
        Map<String,Integer> counts=new LinkedHashMap<>();
        for (Entry e:entries) counts.put(e.name,counts.containsKey(e.name) ? counts.get(e.name)+1 : 1);
        List<String> result=new ArrayList<>();
        for (Map.Entry<String,Integer> count:counts.entrySet()) result.add(count.getKey()+"（"+count.getValue()+"张）");
        return result;
    }
    /** Build validated independent templates; caller controls selection of one common static frame. */
    public List<OfflineSceneScanner.Candidate> candidates(String left,String top,String right,String bottom,String threshold,int width,int height) {
        if (entries.isEmpty()) throw new IllegalArgumentException("请先添加场景模板");
        List<OfflineSceneScanner.Candidate> result=new ArrayList<>();
        int variant=0;
        for (Entry e:entries) {
            DiagnosticMatchConfig config=DiagnosticMatchConfig.parse(left,top,right,bottom,threshold,width,height,e.width,e.height);
            result.add(new OfflineSceneScanner.Candidate("variant-"+(++variant),e.name,e.pixels,e.width,e.height,config.left,config.top,config.right,config.bottom,
                    config.threshold,DiagnosticMatchConfig.MARGIN));
        }
        return result;
    }
}
