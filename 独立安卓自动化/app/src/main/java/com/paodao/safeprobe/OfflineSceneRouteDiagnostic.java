package com.paodao.safeprobe;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Diagnostic comparison of a static image result to route labels. No device control or execution grant. */
public final class OfflineSceneRouteDiagnostic {
    public enum State { MANUAL_CANDIDATE, INCOMPLETE_LABEL_SET, IMAGE_UNDECIDED, AMBIGUOUS_ROUTE, INVALID }
    public static final class Result {
        public final State state;
        public final String route;
        private Result(State state,String route) { this.state=state; this.route=route; }
    }
    private OfflineSceneRouteDiagnostic() { }
    private static Result reject(State state) { return new Result(state,null); }
    /** Caller supplies the exact template-name snapshot used for the scan and immutable route snapshot. */
    public static Result compare(OfflineSceneScanner.Result image,Set<String> templateNames,List<OfflineSpawnSelection.Entry> routes) {
        if (image==null || templateNames==null || templateNames.isEmpty() || templateNames.size()>OfflineTemplateBank.MAX_ENTRIES ||
                routes==null || routes.isEmpty() || routes.size()>20) return reject(State.INVALID);
        Set<String> routeSpawns=new HashSet<>();
        for (OfflineSpawnSelection.Entry entry:routes) {
            if (entry==null || entry.spawn==null || entry.route==null) return reject(State.INVALID);
            routeSpawns.add(entry.spawn);
        }
        // Full name coverage is necessary, but cannot prove actual templates or screenshots are representative.
        OfflineSpawnSelection.Result validation=OfflineSpawnSelection.select(routes,routes.get(0).spawn);
        if (validation.state==OfflineSpawnSelection.State.INVALID) return reject(State.INVALID);
        if (!routeSpawns.equals(templateNames)) return reject(State.INCOMPLETE_LABEL_SET);
        if (image.state!=OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE) return reject(State.IMAGE_UNDECIDED);
        if (image.scene==null || !templateNames.contains(image.scene)) return reject(State.INVALID);
        OfflineSpawnSelection.Result choice=OfflineSpawnSelection.select(routes,image.scene);
        if (choice.state==OfflineSpawnSelection.State.AMBIGUOUS) return reject(State.AMBIGUOUS_ROUTE);
        if (choice.state!=OfflineSpawnSelection.State.SINGLE_CANDIDATE) return reject(State.INVALID);
        return new Result(State.MANUAL_CANDIDATE,choice.route);
    }
}
