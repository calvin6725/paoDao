package com.paodao.safeprobe;

/** Offline comparison only: never grants permission to run game actions. */
public final class RoutePreflight {
    public enum Status { DRAFT_MISMATCH, PROFILE_MISSING_OR_INVALID, PROFILE_CHANGED, MANUAL_REVIEW_REQUIRED }
    private RoutePreflight() { }
    public static Status check(RouteBinding.Status binding, String boundProfile, String currentProfile) {
        if (binding != RouteBinding.Status.MATCHES_DRAFT) return Status.DRAFT_MISMATCH;
        if (!DeviceProfile.valid(boundProfile) || !DeviceProfile.valid(currentProfile)) return Status.PROFILE_MISSING_OR_INVALID;
        if (!boundProfile.equals(currentProfile)) return Status.PROFILE_CHANGED;
        return Status.MANUAL_REVIEW_REQUIRED;
    }
}
