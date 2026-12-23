package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineLootRehearsalTest {
    private final SafetyDecision.Observation ok=SimulationScenario.create(SimulationScenario.Kind.NORMAL);
    private OfflineRouteRehearsal ready() {
        OfflineRouteRehearsal r=new OfflineRouteRehearsal("TAP 50 50\nWAIT 100","a -> b\nb -> c");
        for (int i=0;i<6;i++) r.advance(r.phase(),true,ok);
        assertNotNull(r.begin("a",ok)); return r;
    }
    private void event(OfflineRouteRehearsal r,OfflineLootRehearsal.Event e) { r.lootEvent(e,ok); }
    @Test public void emptyUnreachableAndSkipAreDistinct() {
        for (OfflineLootRehearsal.Event e:new OfflineLootRehearsal.Event[]{OfflineLootRehearsal.Event.EMPTY,OfflineLootRehearsal.Event.UNREACHABLE}) {
            OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,e);
            assertEquals(e==OfflineLootRehearsal.Event.EMPTY ? OfflineLootRehearsal.Outcome.EMPTY : OfflineLootRehearsal.Outcome.UNREACHABLE,r.lootOutcome());
            assertTrue(r.finish("b",ok)); assertEquals(1,r.completedSteps());
        }
        OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,OfflineLootRehearsal.Event.FOUND); event(r,OfflineLootRehearsal.Event.SKIP);
        assertEquals(OfflineLootRehearsal.Outcome.SKIPPED,r.lootOutcome()); assertTrue(r.finish("b",ok));
    }
    @Test public void pickupRequiresExplicitAssumedVerification() {
        OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,OfflineLootRehearsal.Event.FOUND); event(r,OfflineLootRehearsal.Event.BEGIN_PICKUP);
        event(r,OfflineLootRehearsal.Event.PICKUP_VERIFIED);
        assertEquals(OfflineLootRehearsal.Outcome.PICKUP_ASSUMED_VERIFIED,r.lootOutcome()); assertTrue(r.finish("b",ok));
    }
    @Test public void uncertainPickupCannotFinishOrExtract() {
        OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,OfflineLootRehearsal.Event.FOUND); event(r,OfflineLootRehearsal.Event.BEGIN_PICKUP); event(r,OfflineLootRehearsal.Event.PICKUP_UNCERTAIN);
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase()); assertEquals("LOOT_INVENTORY_UNCERTAIN",r.reason());
        assertFalse(r.finish("b",ok)); r.finishRoute(true,ok); r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,ok);
        assertEquals(0,r.completedSteps()); assertNull(r.outcome()); assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase());
    }
    @Test public void incompleteSearchOrPickupStops() {
        OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); assertFalse(r.finish("b",ok)); assertEquals("LOOT_INCOMPLETE",r.reason());
        r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,OfflineLootRehearsal.Event.FOUND); event(r,OfflineLootRehearsal.Event.BEGIN_PICKUP);
        assertFalse(r.finish("b",ok)); assertEquals("LOOT_INCOMPLETE",r.reason());
    }
    @Test public void invalidDuplicateUnknownAndMissingStepStop() {
        OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.EMPTY); assertEquals("LOOT_INVALID_EVENT",r.reason());
        r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,OfflineLootRehearsal.Event.SEARCH_UNCERTAIN); assertEquals("LOOT_SEARCH_UNCERTAIN",r.reason());
        r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,OfflineLootRehearsal.Event.EMPTY); event(r,OfflineLootRehearsal.Event.EMPTY); assertEquals("LOOT_INVALID_EVENT",r.reason());
        r=new OfflineRouteRehearsal("WAIT 100","a -> b"); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); assertEquals("LOOT_WITHOUT_ACTIVE_STEP",r.reason());
    }
    @Test public void safetySignalsWinEvenInLootFlow() {
        OfflineRouteRehearsal pre=new OfflineRouteRehearsal("WAIT 100","a -> b");
        pre.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,SimulationScenario.create(SimulationScenario.Kind.USER_STOP));
        assertEquals("USER_STOP",pre.reason());
        OfflineRouteRehearsal r=ready(); r.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,SimulationScenario.create(SimulationScenario.Kind.INVENTORY_UNCERTAIN));
        assertEquals("INVENTORY_UNCERTAIN",r.reason()); assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase());
        r=ready(); r.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,SimulationScenario.create(SimulationScenario.Kind.TIME_INSUFFICIENT)); assertEquals("EARLY_EXIT_NOT_READY",r.reason());
        r=ready(); r.lootEvent(OfflineLootRehearsal.Event.BEGIN_SEARCH,SimulationScenario.create(SimulationScenario.Kind.SETTLEMENT)); assertEquals("UNEXPECTED_SETTLEMENT",r.reason());
    }
    @Test public void parentStopEndsUnfinishedLootWithoutCreatingAnOutcome() {
        OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH);
        event(r,OfflineLootRehearsal.Event.FOUND); event(r,OfflineLootRehearsal.Event.BEGIN_PICKUP);
        r.stop(); assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase());
        assertEquals(OfflineLootRehearsal.State.STOPPED,r.lootState()); assertNull(r.lootOutcome());
        event(r,OfflineLootRehearsal.Event.PICKUP_VERIFIED); assertEquals(OfflineLootRehearsal.State.STOPPED,r.lootState());
        assertNull(r.lootOutcome()); assertEquals(0,r.completedSteps());
    }
    @Test public void parentStopPreservesCompletedSyntheticLootAsHistory() {
        OfflineRouteRehearsal r=ready(); event(r,OfflineLootRehearsal.Event.BEGIN_SEARCH); event(r,OfflineLootRehearsal.Event.EMPTY);
        r.stop(); assertEquals(OfflineLootRehearsal.State.DONE,r.lootState());
        assertEquals(OfflineLootRehearsal.Outcome.EMPTY,r.lootOutcome()); assertEquals(0,r.completedSteps());
    }

}
