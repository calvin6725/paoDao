package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Label coverage of local route snapshots only. Not image accuracy or real spawn coverage. */
public final class OfflineRouteCoverage {
    public static final class Report {
        public final List<String> missing,extra,ambiguous,tooLong;
        public final int uniqueSpawns,templateCount,remainingSlots;
        public final boolean exceedsTemplateCapacity,missingExceedsRemainingSlots;
        private Report(Set<String> missing,Set<String> extra,Set<String> ambiguous,Set<String> tooLong,int size,int templateCount) {
            this.missing=copy(missing); this.extra=copy(extra); this.ambiguous=copy(ambiguous); this.tooLong=copy(tooLong);
            uniqueSpawns=size; this.templateCount=templateCount; remainingSlots=OfflineTemplateBank.MAX_ENTRIES-templateCount;
            exceedsTemplateCapacity=size>OfflineTemplateBank.MAX_ENTRIES; missingExceedsRemainingSlots=missing.size()>remainingSlots;
        }
        private static List<String> copy(Set<String> s) { return Collections.unmodifiableList(new ArrayList<>(s)); }
    }
    private OfflineRouteCoverage() { }
    /** Uses provided snapshots only; names or image content may be wrong. */
    public static Report check(List<OfflineSpawnSelection.Entry> routes,List<String> templates,int templateCount) {
        if (routes==null || routes.isEmpty() || routes.size()>20 || templates==null || templates.size()>OfflineTemplateBank.MAX_ENTRIES ||
                templateCount<templates.size() || templateCount>OfflineTemplateBank.MAX_ENTRIES || (templates.isEmpty() && templateCount!=0))
            throw new IllegalArgumentException("候选数据无效");
        if (routes.get(0)==null || OfflineSpawnSelection.select(routes,routes.get(0).spawn).state==OfflineSpawnSelection.State.INVALID)
            throw new IllegalArgumentException("路线候选无效");
        Set<String> spawns=new LinkedHashSet<>(), duplicate=new LinkedHashSet<>(), tooLong=new LinkedHashSet<>();
        for (OfflineSpawnSelection.Entry route:routes) {
            if (!spawns.add(route.spawn)) duplicate.add(route.spawn);
            if (route.spawn.length()>40) tooLong.add(route.spawn);
        }
        Set<String> names=new LinkedHashSet<>();
        for (String name:templates) {
            if (name==null || name.isEmpty() || name.length()>40 || !name.equals(name.trim()) || !names.add(name))
                throw new IllegalArgumentException("模板名称无效或重复");
            for (int i=0;i<name.length();i++) if (Character.isISOControl(name.charAt(i))) throw new IllegalArgumentException("模板名称无效");
        }
        Set<String> missing=new LinkedHashSet<>(spawns); missing.removeAll(names);
        Set<String> extra=new LinkedHashSet<>(names); extra.removeAll(spawns);
        return new Report(missing,extra,duplicate,tooLong,spawns.size(),templateCount);
    }
}
