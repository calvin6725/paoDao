package com.paodao.safeprobe;

/** Validation for a single saved stage draft tied to an exact route snapshot; never executes. */
public final class RouteStageDraft {
    private RouteStageDraft() { }
    /** Validate route identity and all stage labels; advisory route-shape warnings remain saveable. */
    public static RouteStageReview.Result validate(String boundArchive,String currentArchive,String actions,String text) {
        if (boundArchive==null || boundArchive.isEmpty() || !boundArchive.equals(currentArchive))
            throw new IllegalArgumentException("路线快照不一致");
        RouteArchive route=RouteArchive.decode(boundArchive);
        if (actions==null || !actions.equals(route.get(4))) throw new IllegalArgumentException("动作快照不一致");
        RouteStageReview.Result result=RouteStageReview.review(actions,text);
        if (result.status!=RouteStageReview.Status.OK && result.status!=RouteStageReview.Status.EXIT_MISSING &&
                result.status!=RouteStageReview.Status.NON_EXIT_AFTER_EXIT)
            throw new IllegalArgumentException("阶段数量或标签无效");
        return result;
    }
}
