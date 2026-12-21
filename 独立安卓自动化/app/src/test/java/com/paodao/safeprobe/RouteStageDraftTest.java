package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteStageDraftTest {
    private String archive(String name,String action) {
        return new RouteArchive(new String[]{name,"出生点","说明","方案",action,""}).encode();
    }
    @Test public void exactSnapshotWithWarningsCanBeStoredWithoutLosingWarning() {
        String actions="WAIT 100\nWAIT 200", saved=archive("甲",actions);
        assertEquals(RouteStageReview.Status.OK,RouteStageDraft.validate(saved,saved,actions,"移动\n撤离").status);
        assertEquals(RouteStageReview.Status.EXIT_MISSING,RouteStageDraft.validate(saved,saved,actions,"移动\n搜索").status);
        assertEquals(RouteStageReview.Status.NON_EXIT_AFTER_EXIT,RouteStageDraft.validate(saved,saved,actions,"撤离\n移动").status);
    }
    @Test public void changedRouteOrActionIsNotTheSameDraft() {
        String actions="WAIT 100", a=archive("甲",actions), b=archive("乙",actions);
        try { RouteStageDraft.validate(a,b,actions,"撤离"); fail(); } catch (IllegalArgumentException expected) { }
        try { RouteStageDraft.validate(a,a,"WAIT 200","撤离"); fail(); } catch (IllegalArgumentException expected) { }
        try { RouteStageDraft.validate("broken","broken",actions,"撤离"); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void allLabelsCheckedEvenAfterOrderWarning() {
        String actions="WAIT 100\nWAIT 200\nWAIT 300", a=archive("甲",actions);
        assertEquals(RouteStageReview.Status.INVALID_STAGE,RouteStageReview.review(actions,"撤离\n移动\n未知").status);
        try { RouteStageDraft.validate(a,a,actions,"撤离\n移动\n未知"); fail(); } catch (IllegalArgumentException expected) { }
        try { RouteStageDraft.validate(a,a,actions,"撤离"); fail(); } catch (IllegalArgumentException expected) { }
    }
}
