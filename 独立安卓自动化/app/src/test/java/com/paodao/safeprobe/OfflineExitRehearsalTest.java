package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineExitRehearsalTest {
    private final SafetyDecision.Observation ok=SimulationScenario.create(SimulationScenario.Kind.NORMAL);
    private OfflineRouteRehearsal complete(boolean strict) {
        OfflineRouteRehearsal r=strict ? new OfflineRouteRehearsal("WAIT 100","a -> b","撤离") : new OfflineRouteRehearsal("WAIT 100","a -> b");
        for (int i=0;i<6;i++) r.advance(r.phase(),true,ok);
        assertNotNull(r.begin("a",ok)); assertTrue(r.finish("b",ok)); return r;
    }
    private void event(OfflineRouteRehearsal r,OfflineExitRehearsal.Event event) { r.exitEvent(event,ok); }
    @Test public void strictExitAndSettlementAreSeparate() {
        OfflineRouteRehearsal r=complete(true);
        event(r,OfflineExitRehearsal.Event.ARRIVE); event(r,OfflineExitRehearsal.Event.EXIT_AVAILABLE); event(r,OfflineExitRehearsal.Event.BEGIN_EXIT); event(r,OfflineExitRehearsal.Event.EXIT_PROGRESS_CONFIRMED);
        assertEquals(OfflineExitRehearsal.State.DONE,r.exitState()); assertNull(r.outcome());
        r.finishRoute(true,ok); assertEquals(OfflineRunSession.Phase.VERIFY_RESULT,r.phase()); assertNull(r.outcome());
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,ok); assertEquals(OfflineRunSession.Phase.DONE,r.phase());
    }
    @Test public void strictRouteCannotSkipExitOrClaimSettlement() {
        OfflineRouteRehearsal r=complete(true); r.finishRoute(true,ok); assertEquals("EXIT_INCOMPLETE",r.reason()); assertNull(r.outcome());
        r=complete(true); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,SimulationScenario.create(SimulationScenario.Kind.SETTLEMENT));
        assertEquals("EXIT_NOT_CONFIRMED",r.reason()); assertNull(r.outcome());
    }
    @Test public void startedOptionalExitCannotBeBypassedInFreeMode() {
        OfflineRouteRehearsal r=complete(false); event(r,OfflineExitRehearsal.Event.ARRIVE); r.finishRoute(true,ok); assertEquals("EXIT_INCOMPLETE",r.reason());
        r=complete(false); event(r,OfflineExitRehearsal.Event.ARRIVE);
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,SimulationScenario.create(SimulationScenario.Kind.SETTLEMENT));
        assertEquals("EXIT_NOT_CONFIRMED",r.reason()); assertNull(r.outcome());
        r=complete(false); r.finishRoute(true,ok); assertEquals(OfflineRunSession.Phase.VERIFY_RESULT,r.phase());
    }
    @Test public void unavailableUnknownAndInvalidOrderingStop() {
        OfflineRouteRehearsal r=complete(true); event(r,OfflineExitRehearsal.Event.ARRIVE); event(r,OfflineExitRehearsal.Event.EXIT_UNAVAILABLE); assertEquals("EXIT_UNAVAILABLE",r.reason());
        r=complete(true); event(r,OfflineExitRehearsal.Event.ARRIVE); event(r,OfflineExitRehearsal.Event.EXIT_UNCERTAIN); assertEquals("EXIT_UNCERTAIN",r.reason());
        r=complete(true); event(r,OfflineExitRehearsal.Event.BEGIN_EXIT); assertEquals("EXIT_INVALID_EVENT",r.reason());
        r=complete(true); event(r,OfflineExitRehearsal.Event.ARRIVE); event(r,OfflineExitRehearsal.Event.EXIT_AVAILABLE); event(r,OfflineExitRehearsal.Event.BEGIN_EXIT); event(r,OfflineExitRehearsal.Event.EXIT_PROGRESS_CONFIRMED); event(r,OfflineExitRehearsal.Event.EXIT_PROGRESS_CONFIRMED); assertEquals("EXIT_INVALID_EVENT",r.reason());
        r.finishRoute(true,ok); assertNull(r.outcome());
    }
    @Test public void earlyExitEventAndSafetySignalsFailClosed() {
        OfflineRouteRehearsal r=new OfflineRouteRehearsal("WAIT 100","a -> b","撤离");
        event(r,OfflineExitRehearsal.Event.ARRIVE); assertEquals("EXIT_BEFORE_ROUTE_COMPLETE",r.reason());
        r=complete(true); r.exitEvent(OfflineExitRehearsal.Event.ARRIVE,SimulationScenario.create(SimulationScenario.Kind.INVENTORY_UNCERTAIN)); assertEquals("INVENTORY_UNCERTAIN",r.reason());
        r=complete(true); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,SimulationScenario.create(SimulationScenario.Kind.USER_STOP)); assertEquals("USER_STOP",r.reason());
    }
    @Test public void parentSafetyStopEndsUnfinishedExitAndLateEventsDoNothing() {
        OfflineRouteRehearsal r=complete(true); event(r,OfflineExitRehearsal.Event.ARRIVE);
        event(r,OfflineExitRehearsal.Event.EXIT_AVAILABLE); event(r,OfflineExitRehearsal.Event.BEGIN_EXIT);
        r.exitEvent(OfflineExitRehearsal.Event.EXIT_PROGRESS_CONFIRMED,SimulationScenario.create(SimulationScenario.Kind.INVENTORY_UNCERTAIN));
        assertEquals("INVENTORY_UNCERTAIN",r.reason()); assertEquals(OfflineExitRehearsal.State.STOPPED,r.exitState());
        event(r,OfflineExitRehearsal.Event.EXIT_PROGRESS_CONFIRMED); assertEquals(OfflineExitRehearsal.State.STOPPED,r.exitState());
        assertNull(r.outcome());
    }
    @Test public void unfinishedExitIsStoppedWhenParentIsStoppedDirectly() {
        OfflineRouteRehearsal r=complete(true); event(r,OfflineExitRehearsal.Event.ARRIVE); r.stop();
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertEquals(OfflineExitRehearsal.State.STOPPED,r.exitState());
    }

    @Test public void freeModeSettlementCannotBypassExplicitRouteFinish() {
        for (OfflineRunSession.Outcome result:OfflineRunSession.Outcome.values()) {
            OfflineRouteRehearsal r=complete(false);
            r.verifyResult(result,true,SimulationScenario.create(SimulationScenario.Kind.SETTLEMENT));
            assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase());
            assertEquals("EXIT_NOT_CONFIRMED",r.reason()); assertNull(r.outcome());
            r.finishRoute(true,ok); r.verifyResult(result,true,ok);
            assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertNull(r.outcome());
        }
    }
    @Test public void freeModePreservesSafetyPriorityBeforeMissingFinish() {
        OfflineRouteRehearsal r=complete(false);
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,SimulationScenario.create(SimulationScenario.Kind.USER_STOP));
        assertEquals("USER_STOP",r.reason()); assertNull(r.outcome());
        r=complete(false); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,SimulationScenario.create(SimulationScenario.Kind.INVENTORY_UNCERTAIN));
        assertEquals("INVENTORY_UNCERTAIN",r.reason()); assertNull(r.outcome());
    }
    @Test public void freeModeStillAcceptsExplicitFinishBeforeSettlement() {
        OfflineRouteRehearsal r=complete(false); r.finishRoute(true,ok);
        assertEquals(OfflineRunSession.Phase.VERIFY_RESULT,r.phase());
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,SimulationScenario.create(SimulationScenario.Kind.SETTLEMENT));
        assertEquals(OfflineRunSession.Phase.DONE,r.phase()); assertEquals(OfflineRunSession.Outcome.EXTRACTED,r.outcome());
    }

}
