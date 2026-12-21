package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class RouteBindingTest {
    private ActionLibrary library() { ActionLibrary l=new ActionLibrary(); l.put("P", "TAP 50 50"); return l; }
    @Test public void matchingSnapshotOnlyMeansLocalDraftConsistency() {
        assertEquals(RouteBinding.Status.MATCHES_DRAFT,RouteBinding.check("R","S","D","P","TAP 50 50",library()));
    }
    @Test public void incompleteOrMissingBindingFails() {
        assertEquals(RouteBinding.Status.ROUTE_INCOMPLETE,RouteBinding.check("R","", "D","P","TAP 50 50",library()));
        assertEquals(RouteBinding.Status.NO_BINDING,RouteBinding.check("R","S","D",null,null,library()));
        assertEquals(RouteBinding.Status.INVALID_SNAPSHOT,RouteBinding.check("R","S","D","P","TAP 500 50",library()));
    }
    @Test public void deletedOrChangedPlanFails() {
        ActionLibrary l=library();
        assertEquals(RouteBinding.Status.PLAN_MISSING,RouteBinding.check("R","S","D","Q","TAP 50 50",l));
        l.put("P","WAIT 100");
        assertEquals(RouteBinding.Status.PLAN_CHANGED,RouteBinding.check("R","S","D","P","TAP 50 50",l));
        l.remove("P"); assertEquals(RouteBinding.Status.PLAN_MISSING,RouteBinding.check("R","S","D","P","TAP 50 50",l));
    }
    @Test public void corruptNameAndAbsentLibraryFailsClosed() {
        assertEquals(RouteBinding.Status.NO_BINDING,RouteBinding.check("R","S","D","bad\nname","WAIT 100",library()));
        assertEquals(RouteBinding.Status.NO_BINDING,RouteBinding.check("R","S","D","P","TAP 50 50",null));
    }
}
