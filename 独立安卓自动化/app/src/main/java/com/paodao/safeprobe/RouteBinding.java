package com.paodao.safeprobe;

/** Local draft consistency only. Never authorizes gestures or proves spawn/route validity. */
public final class RouteBinding {
    public enum Status { ROUTE_INCOMPLETE, NO_BINDING, INVALID_SNAPSHOT, PLAN_MISSING, PLAN_CHANGED, MATCHES_DRAFT }
    private RouteBinding() { }
    public static Status check(String route, String spawn, String description,
                               String planName, String snapshot, ActionLibrary library) {
        if (empty(route) || empty(spawn) || empty(description)) return Status.ROUTE_INCOMPLETE;
        if (empty(planName) || empty(snapshot) || library == null) return Status.NO_BINDING;
        if (ActionPlan.validate(snapshot) != null) return Status.INVALID_SNAPSHOT;
        String current;
        try { current = library.get(planName); } catch (IllegalArgumentException e) { return Status.NO_BINDING; }
        if (current == null) return Status.PLAN_MISSING;
        if (!snapshot.equals(current)) return Status.PLAN_CHANGED;
        return Status.MATCHES_DRAFT;
    }
    private static boolean empty(String s) { return s == null || s.trim().isEmpty(); }
}
