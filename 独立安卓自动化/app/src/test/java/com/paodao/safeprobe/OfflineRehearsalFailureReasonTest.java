package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineRehearsalFailureReasonTest {
    private SafetyDecision.Observation obs(SimulationScenario.Kind kind) { return SimulationScenario.create(kind); }
    private OfflineRouteRehearsal ready() {
        OfflineRouteRehearsal r=new OfflineRouteRehearsal("WAIT 100","start -> end");
        for (int i=0;i<6;i++) r.advance(r.phase(),true,obs(SimulationScenario.Kind.NORMAL));
        assertEquals(OfflineRunSession.Phase.ROUTE,r.phase()); return r;
    }
    private void assertStopped(OfflineRouteRehearsal r,String reason) {
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertEquals(reason,r.reason());
        assertNull(r.outcome()); assertEquals(0,r.completedSteps());
        r.finishRoute(true,obs(SimulationScenario.Kind.NORMAL)); assertEquals(reason,r.reason());
    }
    @Test public void invalidOperationsReportTheirOwnReasonNotUserStop() {
        SafetyDecision.Observation ok=obs(SimulationScenario.Kind.NORMAL);
        OfflineRouteRehearsal r=ready(); r.finish("end",ok); assertStopped(r,"NO_ACTIVE_STEP");
        r=ready(); r.finishRoute(true,ok); assertStopped(r,"ROUTE_NOT_READY");
        r=ready(); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,ok); assertStopped(r,"RESULT_NOT_READY");
        r=ready(); assertNotNull(r.begin("start",ok)); assertNull(r.begin("start",ok)); assertStopped(r,"BEGIN_NOT_READY");
        r=ready(); assertNull(r.begin("wrong",ok)); assertStopped(r,"BEFORE_STATE_UNCERTAIN");
    }
    @Test public void safetyReasonsWinEvenWhenTheOperationIsInvalid() {
        for (SimulationScenario.Kind kind:new SimulationScenario.Kind[]{SimulationScenario.Kind.USER_STOP,SimulationScenario.Kind.INVENTORY_UNCERTAIN,SimulationScenario.Kind.CONTROL_LOST,SimulationScenario.Kind.ACTION_UNCERTAIN}) {
            String reason=SafetyDecision.choose(obs(kind)).reason.name();
            OfflineRouteRehearsal r=ready(); r.finish("end",obs(kind)); assertStopped(r,reason);
            r=ready(); r.finishRoute(true,obs(kind)); assertStopped(r,reason);
            r=ready(); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,obs(kind)); assertStopped(r,reason);
            r=ready(); r.begin("start",obs(SimulationScenario.Kind.NORMAL)); r.begin("start",obs(kind)); assertStopped(r,reason);
        }
    }
    @Test public void missingObservationAndExplicitUserStopStayDistinct() {
        OfflineRouteRehearsal r=ready(); r.finish("end",null); assertStopped(r,"INVALID_OBSERVATION");
        r=ready(); r.stop(); assertStopped(r,"USER_STOP");
    }
    @Test public void activeLootIsStoppedAndNotGivenSyntheticOutcome() {
        OfflineRouteRehearsal r=ready(); SafetyDecision.Observation ok=obs(SimulationScenario.Kind.NORMAL);
        r.begin("start",ok); r.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,ok);
        r.finishRoute(true,ok); assertStopped(r,"ROUTE_NOT_READY");
        assertEquals(OfflineLootRehearsal.State.STOPPED,r.lootState()); assertNull(r.lootOutcome());
    }
    @Test public void invalidBeginStopsUnfinishedExitWithoutClaimingAResult() {
        OfflineRouteRehearsal r=ready(); SafetyDecision.Observation ok=obs(SimulationScenario.Kind.NORMAL);
        r.begin("start",ok); assertTrue(r.finish("end",ok));
        r.exitEvent(OfflineExitRehearsal.Event.ARRIVE,ok); assertEquals(OfflineExitRehearsal.State.CHECKING,r.exitState());
        assertNull(r.begin("start",ok)); assertEquals("BEGIN_NOT_READY",r.reason());
        assertEquals(OfflineExitRehearsal.State.STOPPED,r.exitState()); assertNull(r.outcome()); assertEquals(1,r.completedSteps());
    }

}
