package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteStageReviewTest {
    @Test public void acceptsInterleavedMovementSearchAndFinalExitSteps() {
        RouteStageReview.Result r=RouteStageReview.review("WAIT 100\nTAP 50 50\nWAIT 100\nWAIT 100\nWAIT 100", "移动\n搜索\n移动\n撤离\n撤离");
        assertEquals(RouteStageReview.Status.OK,r.status); assertEquals(5,r.actionCount);
        assertEquals(2,r.moveCount); assertEquals(1,r.searchCount); assertEquals(2,r.exitCount); assertEquals(0,r.otherCount);
    }
    @Test public void blankActionLinesDoNotShiftActionIndexes() {
        RouteStageReview.Result r=RouteStageReview.review("WAIT 100\n\nWAIT 200","其他\n撤离");
        assertEquals(RouteStageReview.Status.OK,r.status); assertEquals(2,r.actionCount); assertEquals(1,r.otherCount);
        r=RouteStageReview.review("WAIT 100\n\nWAIT 200","撤离\n搜索");
        assertEquals(RouteStageReview.Status.NON_EXIT_AFTER_EXIT,r.status); assertEquals(2,r.actionIndex);
    }
    @Test public void validatesExplicitExitAndLabels() {
        assertEquals(RouteStageReview.Status.EXIT_MISSING,RouteStageReview.review("WAIT 100","搜索").status);
        assertEquals(RouteStageReview.Status.COUNT_MISMATCH,RouteStageReview.review("WAIT 100\nWAIT 200","移动").status);
        RouteStageReview.Result r=RouteStageReview.review("WAIT 100\nWAIT 200","移动\n捡取");
        assertEquals(RouteStageReview.Status.INVALID_STAGE,r.status); assertEquals(2,r.actionIndex);
        assertEquals(RouteStageReview.Status.INVALID_STAGE,RouteStageReview.review("WAIT 100"," ").status);
    }
    @Test public void rejectsOversizedMissingAndInvalidActions() {
        assertEquals(RouteStageReview.Status.INVALID_ACTIONS,RouteStageReview.review("WAIT 1","撤离").status);
        assertEquals(RouteStageReview.Status.INVALID_TEXT,RouteStageReview.review("WAIT 100",null).status);
        StringBuilder s=new StringBuilder(); for (int i=0;i<1001;i++) s.append('x');
        assertEquals(RouteStageReview.Status.INVALID_TEXT,RouteStageReview.review("WAIT 100",s.toString()).status);
    }
    @Test public void maximumAndMinimumPlansAreBounded() {
        assertEquals(RouteStageReview.Status.OK,RouteStageReview.review("WAIT 100","撤离").status);
        StringBuilder actions=new StringBuilder(), stages=new StringBuilder();
        for (int i=0;i<100;i++) { if (i>0) { actions.append('\n'); stages.append('\n'); } actions.append("WAIT 100"); stages.append(i==99 ? "撤离" : "移动"); }
        RouteStageReview.Result r=RouteStageReview.review(actions.toString(),stages.toString());
        assertEquals(RouteStageReview.Status.OK,r.status); assertEquals(99,r.moveCount); assertEquals(1,r.exitCount);
    }
}
