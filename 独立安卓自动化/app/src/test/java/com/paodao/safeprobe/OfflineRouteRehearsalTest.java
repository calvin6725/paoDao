package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class OfflineRouteRehearsalTest {
    private SafetyDecision.Observation obs(boolean known,SafetyDecision.Inventory inv,SafetyDecision.TimeBudget time) {
        return new SafetyDecision.Observation(false,true,true,false,false,known,inv,time,true,true,true);
    }
    private SafetyDecision.Observation ok() { return obs(true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT); }
    private OfflineRouteRehearsal route() { return new OfflineRouteRehearsal("TAP 50 50\nWAIT 100","spawn -> road\nroad -> exit"); }
    private void ready(OfflineRouteRehearsal r) {
        for (int i=0;i<6;i++) r.advance(r.phase(),true,ok()); assertEquals(OfflineRunSession.Phase.ROUTE,r.phase());
    }
    @Test public void fullRunIsExplicitAndSeparateResultVerification() {
        OfflineRouteRehearsal r=route(); ready(r);
        assertEquals("TAP 50 50",r.begin("spawn",ok())); assertEquals(0,r.completedSteps()); assertTrue(r.finish("road",ok()));
        assertEquals("WAIT 100",r.begin("road",ok())); assertTrue(r.finish("exit",ok()));
        r.finishRoute(true,ok()); assertEquals(OfflineRunSession.Phase.VERIFY_RESULT,r.phase()); assertNull(r.outcome());
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,ok()); assertEquals(OfflineRunSession.Phase.DONE,r.phase());
    }
    @Test public void wrongBeforeOrAfterStopsAndCannotResume() {
        OfflineRouteRehearsal r=route(); ready(r); assertNull(r.begin("wrong",ok()));
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertNull(r.begin("spawn",ok()));
        r=route(); ready(r); assertNotNull(r.begin("spawn",ok())); assertFalse(r.finish("unknown",ok()));
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertFalse(r.finish("road",ok()));
    }
    @Test public void uncertainInventoryOrActionStopsEvenIfLabelsMatch() {
        OfflineRouteRehearsal r=route(); ready(r); assertNotNull(r.begin("spawn",ok()));
        assertFalse(r.finish("road",obs(true,SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE,SafetyDecision.TimeBudget.SUFFICIENT)));
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertEquals("INVENTORY_UNCERTAIN",r.reason()); assertEquals(0,r.completedSteps());
        r=route(); ready(r); assertNull(r.begin("spawn",obs(false,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT)));
        assertEquals("ACTION_UNCERTAIN",r.reason());
    }
    @Test public void prematureCompletionAndLateCallbacksFailClosed() {
        OfflineRouteRehearsal r=route(); ready(r); r.finishRoute(true,ok()); assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase());
        r=route(); ready(r); r.begin("spawn",ok()); r.stop(); assertFalse(r.finish("road",ok())); assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase());
    }
    @Test public void settlementCannotBypassRequiredSteps() {
        OfflineRouteRehearsal r=route(); ready(r);
        SafetyDecision.Observation settlement=new SafetyDecision.Observation(false,true,true,false,true,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT,true,true,true);
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,settlement);
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertNull(r.outcome());
    }
    @Test public void earlyExitStopsFurtherRehearsalAndDoesNotExtract() {
        OfflineRouteRehearsal r=route(); ready(r);
        assertNull(r.begin("spawn",obs(true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.INSUFFICIENT)));
        assertEquals(OfflineRunSession.Phase.EARLY_EXIT_REVIEW,r.phase()); assertNull(r.outcome());
        assertNull(r.begin("spawn",ok()));
    }
    @Test public void constructionRejectsMissingCheckpoints() {
        try { new OfflineRouteRehearsal("WAIT 100\nWAIT 200","a -> b"); fail(); } catch (IllegalArgumentException expected) { }
    }
}
