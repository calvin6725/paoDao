package com.paodao.safeprobe;

import android.content.Context;
import android.content.SharedPreferences;

/** Read and validate saved binding for offline rehearsal only. */
public final class SavedRouteContext {
    public final String archive,actions;
    public final CheckpointSimulation simulation;
    private SavedRouteContext(String archive,String actions,CheckpointSimulation simulation) { this.archive=archive; this.actions=actions; this.simulation=simulation; }
    public static SavedRouteContext read(Context context) {
        SharedPreferences route=context.getSharedPreferences("route_draft_v1",Context.MODE_PRIVATE);
        SharedPreferences actions=context.getSharedPreferences("action_draft_v1",Context.MODE_PRIVATE);
        String[] v={route.getString("name",""),route.getString("spawn",""),route.getString("steps",""),
                route.getString("action_name",""),route.getString("action_snapshot",""),route.getString("profile_snapshot","")};
        ActionLibrary library;
        if (actions.contains("library")) library=ActionLibrary.decode(actions.getString("library",""));
        else { library=new ActionLibrary(); String old=actions.getString("actions",""); if (!old.isEmpty()) library.put("旧版草稿",old); }
        CheckpointSimulation sim=BoundRouteRehearsal.load(v[0],v[1],v[2],v[3],v[4],library,v[5],
                context.getSharedPreferences("device_profile_v1",Context.MODE_PRIVATE).getString("profile",""));
        return new SavedRouteContext(new RouteArchive(v).encode(),v[4],sim);
    }
}
