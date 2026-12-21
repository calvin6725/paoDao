package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteContinuityReviewTest {
    @Test public void locatesEveryGapUsingCompiledIndexAndOriginalLine() {
        RouteContinuityReview.Report r=RouteContinuityReview.review("WAIT 100\n\nWAIT 100\nWAIT 100", "A -> B\nC -> D\nE -> F");
        assertEquals(3,r.actionCount); assertEquals(2,r.gaps.size());
        RouteContinuityReview.Gap g=r.gaps.get(0);
        assertEquals(1,g.previousAction); assertEquals(2,g.nextAction);
        assertEquals(1,g.previousSourceLine); assertEquals(3,g.nextSourceLine);
        assertEquals("B",g.previousAfter); assertEquals("C",g.nextBefore);
        assertEquals(2,r.gaps.get(1).previousAction); assertEquals(3,r.gaps.get(1).nextAction);
        try { r.gaps.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void matchingLabelsAndSingleActionHaveNoGaps() {
        assertTrue(RouteContinuityReview.review("WAIT 100", "A -> B").gaps.isEmpty());
        assertTrue(RouteContinuityReview.review("WAIT 100\nWAIT 100", "A -> B \n B -> C").gaps.isEmpty());
    }
    @Test public void rejectsInvalidInputsInsteadOfPartialReport() {
        try { RouteContinuityReview.review("WAIT 100\nWAIT 100", "A -> B"); fail(); } catch (IllegalArgumentException expected) { }
        try { RouteContinuityReview.review("WAIT 1", "A -> B"); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void supportsLargestPlanWithoutTruncatingGaps() {
        StringBuilder actions=new StringBuilder(), checks=new StringBuilder();
        for (int i=0;i<100;i++) { if (i>0) { actions.append('\n'); checks.append('\n'); } actions.append("WAIT 100"); checks.append("A -> B"); }
        RouteContinuityReview.Report r=RouteContinuityReview.review(actions.toString(),checks.toString());
        assertEquals(99,r.gaps.size()); assertEquals(100,r.gaps.get(98).nextAction);
    }
}
