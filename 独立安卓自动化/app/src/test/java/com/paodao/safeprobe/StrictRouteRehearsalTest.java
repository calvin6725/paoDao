package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class StrictRouteRehearsalTest {
    private final SafetyDecision.Observation ok=SimulationScenario.create(SimulationScenario.Kind.NORMAL);
    private OfflineRouteRehearsal route() {
        OfflineRouteRehearsal r=new OfflineRouteRehearsal("WAIT 100\nTAP 50 50\nWAIT 200","a -> b\nb -> c\nc -> d","移动\n搜索\n撤离");
        for (int i=0;i<6;i++) r.advance(r.phase(),true,ok);
        assertEquals(RouteStagePlan.Stage.MOVE,r.currentStage()); assertNotNull(r.begin("a",ok)); assertTrue(r.finish("b",ok));
        assertEquals(RouteStagePlan.Stage.SEARCH,r.currentStage()); assertNotNull(r.begin("b",ok)); return r;
    }
    @Test public void searchCannotFinishWithoutLootOutcome() {
        OfflineRouteRehearsal r=route(); assertFalse(r.finish("c",ok));
        assertEquals("LOOT_REQUIRED",r.reason()); assertEquals(1,r.completedSteps());
        r.finishRoute(true,ok); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,ok); assertNull(r.outcome());
    }
    @Test public void completeSearchCanProceedThroughSimulatedResult() {
        OfflineRouteRehearsal r=route();
        r.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,ok); r.lootEvent(OfflineLootRehearsal.Event.EMPTY,ok);
        assertTrue(r.finish("c",ok)); assertEquals(RouteStagePlan.Stage.EXIT,r.currentStage());
        assertNotNull(r.begin("c",ok)); assertTrue(r.finish("d",ok)); assertNull(r.currentStage());
        r.exitEvent(OfflineExitRehearsal.Event.ARRIVE,ok); r.exitEvent(OfflineExitRehearsal.Event.EXIT_AVAILABLE,ok);
        r.exitEvent(OfflineExitRehearsal.Event.BEGIN_EXIT,ok); r.exitEvent(OfflineExitRehearsal.Event.EXIT_PROGRESS_CONFIRMED,ok);
        r.finishRoute(true,ok); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,ok);
        assertEquals(OfflineRunSession.Phase.DONE,r.phase());
    }
    @Test public void incompleteOrWrongStageLootStops() {
        OfflineRouteRehearsal r=route(); r.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,ok);
        assertFalse(r.finish("c",ok)); assertEquals("LOOT_INCOMPLETE",r.reason());
        r=new OfflineRouteRehearsal("WAIT 100","a -> b","撤离"); for (int i=0;i<6;i++) r.advance(r.phase(),true,ok);
        assertNotNull(r.begin("a",ok)); r.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,ok);
        assertEquals("LOOT_WRONG_STAGE",r.reason());
    }
    @Test public void stopSignalsTakePriorityOverMissingLoot() {
        OfflineRouteRehearsal r=route(); assertFalse(r.finish("c",SimulationScenario.create(SimulationScenario.Kind.USER_STOP)));
        assertEquals("USER_STOP",r.reason());
        r=route(); assertFalse(r.finish("c",SimulationScenario.create(SimulationScenario.Kind.INVENTORY_UNCERTAIN)));
        assertEquals("INVENTORY_UNCERTAIN",r.reason());
    }
    @Test public void strictPlanNeedsCompleteValidStages() {
        for (String stages:new String[]{"搜索", "搜索\n移动", "搜索\n无效", "搜索\n撤离\n撤离"}) {
            try { new OfflineRouteRehearsal("WAIT 100\nWAIT 200","a -> b\nb -> c",stages); fail(); }
            catch (IllegalArgumentException expected) { }
        }
        RouteStagePlan p=RouteStagePlan.compile("WAIT 100\n\nWAIT 200","搜索\n撤离");
        assertEquals(2,p.size()); assertEquals(RouteStagePlan.Stage.SEARCH,p.at(0)); assertEquals(RouteStagePlan.Stage.EXIT,p.at(1));
    }
    @Test public void freeModeRemainsSeparateAndNeverCalledStrict() {
        OfflineRouteRehearsal r=new OfflineRouteRehearsal("WAIT 100","a -> b"); assertFalse(r.strictStages());
        for (int i=0;i<6;i++) r.advance(r.phase(),true,ok);
        assertNotNull(r.begin("a",ok)); assertTrue(r.finish("b",ok));
    }
}
