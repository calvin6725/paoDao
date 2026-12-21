package com.paodao.safeprobe;

/** Loads only the exact saved route binding into a text-only rehearsal. No execution authority. */
public final class BoundRouteRehearsal {
    private BoundRouteRehearsal() { }
    public static CheckpointSimulation load(String route, String spawn, String description, String planName,
            String actionSnapshot, ActionLibrary library, String boundProfile, String currentProfile) {
        RouteBinding.Status binding=RouteBinding.check(route,spawn,description,planName,actionSnapshot,library);
        if (binding != RouteBinding.Status.MATCHES_DRAFT) throw new IllegalArgumentException("路线绑定缺失、无效或已变化，请重新核对");
        RoutePreflight.Status profile=RoutePreflight.check(binding,boundProfile,currentProfile);
        if (profile != RoutePreflight.Status.MANUAL_REVIEW_REQUIRED) throw new IllegalArgumentException("设备配置缺失、无效或已变化，请重新核对");
        return new CheckpointSimulation(actionSnapshot);
    }
}
