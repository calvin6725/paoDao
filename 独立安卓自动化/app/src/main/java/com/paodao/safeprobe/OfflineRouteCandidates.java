package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Builds a snapshot for text-only route selection; no live recognition or dispatch. */
public final class OfflineRouteCandidates {
    private OfflineRouteCandidates() { }
    public static List<OfflineSpawnSelection.Entry> snapshot(String currentArchive,String encodedLibrary) {
        RouteArchive current=RouteArchive.decode(currentArchive);
        if (!current.encode().equals(currentArchive)) throw new IllegalArgumentException("当前路线快照无效");
        RouteLibrary library=RouteLibrary.decode(encodedLibrary);
        String sameName=library.get(current.get(0));
        if (sameName!=null && !sameName.equals(currentArchive))
            throw new IllegalArgumentException("同名路线快照不同，请人工核对");
        List<OfflineSpawnSelection.Entry> result=new ArrayList<>();
        for (String name:library.names()) {
            RouteArchive entry=RouteArchive.decode(library.get(name));
            result.add(new OfflineSpawnSelection.Entry(entry.get(1),entry.get(0)));
        }
        if (sameName==null) result.add(new OfflineSpawnSelection.Entry(current.get(1),current.get(0)));
        return Collections.unmodifiableList(result);
    }
}
