package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class RunCoordinatorTest {
    private SafetyDecision.Observation safe(SafetyDecision.Inventory inventory,boolean settled) {
        return new SafetyDecision.Observation(false,true,true,false,settled,true,inventory,SafetyDecision.TimeBudget.SUFFICIENT,true,true,true);
    }
    private SceneStability.Result stable(String name,long id,long ms) {
        SceneCandidatePreview.Result p=SceneCandidatePreview.compare(new int[]{0xffffffff},1,1,false,Collections.singletonList(
                new OfflineSceneScanner.Candidate(name,new int[]{0xffffffff},1,1,0,0,1,1,10000,0)),0,()->1);
        SceneStability tracker=new SceneStability(); tracker.observe(id,ms,ms,p); tracker.observe(id+1,ms+1,ms+1,p); return tracker.observe(id+2,ms+2,ms+2,p);
    }
    private RunPlan.Step step(RunStepEvidenceGate.Kind kind,String before,String after) {
        return new RunPlan.Step(kind,kind==RunStepEvidenceGate.Kind.MOVE?"SWIPE 10 10 50 50 500":"TAP 50 50",before,after,10000);
    }
    private RunPlan plan() {
        return new RunPlan("spawn",Arrays.asList(step(RunStepEvidenceGate.Kind.MOVE,"spawn","box"),
                step(RunStepEvidenceGate.Kind.SEARCH,"box","menu"),step(RunStepEvidenceGate.Kind.PICKUP,"menu","menu"),
                step(RunStepEvidenceGate.Kind.EXIT,"exit","settlement")));
    }
    private RunCoordinator.Request begin(RunCoordinator c,SceneStability.Result before,long now) {
        RunCoordinator.Request r=c.request(before,now,safe(SafetyDecision.Inventory.NONE,false));
        assertNotNull(r); assertTrue(c.submitted(r,true,now+1)); assertTrue(c.callback(r,true,now+2)); return r;
    }
    @Test public void endToEndDraftRequiresRecognitionMovementSearchPickupAndSettlementEvidence() {
        RunCoordinator c=new RunCoordinator(plan()); SceneStability.Result spawn=stable("spawn",1,100);
        assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request move=begin(c,spawn,103); assertEquals(RunStepEvidenceGate.Kind.MOVE,move.kind);
        SceneStability.Result box=stable("box",4,106);
        assertTrue(c.verify(move,box,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,108,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request search=begin(c,box,109); SceneStability.Result menu=stable("menu",7,112);
        assertTrue(c.verify(search,menu,RunStepEvidenceGate.Evidence.SEARCH_FOUND,114,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request pickup=begin(c,menu,115); SceneStability.Result inventory=stable("menu",10,118);
        assertTrue(c.verify(pickup,inventory,RunStepEvidenceGate.Evidence.PICKUP_VERIFIED,120,safe(SafetyDecision.Inventory.VERIFIED_CHANGE,false)));
        SceneStability.Result exit=stable("exit",13,121); RunCoordinator.Request extract=begin(c,exit,123);
        SceneStability.Result progress=stable("exit",16,126);
        assertFalse(c.verify(extract,progress,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,128,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals(RunCoordinator.State.IN_FLIGHT,c.state());
        SceneStability.Result settlement=stable("settlement",19,129);
        assertTrue(c.verify(extract,settlement,RunStepEvidenceGate.Evidence.EXIT_SETTLED,131,safe(SafetyDecision.Inventory.NONE,true)));
        assertEquals(RunCoordinator.State.DONE,c.state()); assertNull(c.request(settlement,132,safe(SafetyDecision.Inventory.NONE,false)));
    }
    @Test public void emptySearchSkipsOnlyTheOptionalPickup() {
        RunCoordinator c=new RunCoordinator(plan()); SceneStability.Result spawn=stable("spawn",1,100);
        c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)); RunCoordinator.Request move=begin(c,spawn,103);
        SceneStability.Result box=stable("box",4,106); c.verify(move,box,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,108,safe(SafetyDecision.Inventory.NONE,false));
        RunCoordinator.Request search=begin(c,box,109); SceneStability.Result menu=stable("menu",7,112);
        assertTrue(c.verify(search,menu,RunStepEvidenceGate.Evidence.SEARCH_EMPTY,114,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals(3,c.position()); assertEquals(RunCoordinator.State.READY,c.state());
    }
    @Test public void rejectsUnmatchedSpawnAndFrameRegressions() {
        RunCoordinator c=new RunCoordinator(plan()); assertFalse(c.identify(stable("other",1,100),102,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals(RunCoordinator.State.STOPPED,c.state());
        c=new RunCoordinator(plan()); c.identify(stable("spawn",10,100),102,safe(SafetyDecision.Inventory.NONE,false));
        assertNull(c.request(stable("spawn",1,103),105,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals("FRAME_OR_TIME_REGRESSION",c.reason());
    }
    @Test public void unconfirmedPickupAndOldTicketsCannotAdvance() {
        RunCoordinator c=new RunCoordinator(plan()); SceneStability.Result spawn=stable("spawn",1,100); c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false));
        RunCoordinator.Request move=begin(c,spawn,103); assertNull(c.request(spawn,104,safe(SafetyDecision.Inventory.NONE,false)));
        SceneStability.Result box=stable("box",4,106); c.verify(move,box,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,108,safe(SafetyDecision.Inventory.NONE,false));
        assertFalse(c.callback(move,true,109)); RunCoordinator.Request search=begin(c,box,109); SceneStability.Result menu=stable("menu",7,112);
        c.verify(search,menu,RunStepEvidenceGate.Evidence.SEARCH_FOUND,114,safe(SafetyDecision.Inventory.NONE,false));
        RunCoordinator.Request pickup=begin(c,menu,115); SceneStability.Result result=stable("menu",10,118);
        assertFalse(c.verify(pickup,result,RunStepEvidenceGate.Evidence.PICKUP_VERIFIED,120,safe(SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE,false)));
        assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("INVENTORY_UNCERTAIN",c.reason());
    }
    @Test public void planRequiresExitAndPickupMustFollowSearch() {
        try { new RunPlan("spawn",Arrays.asList(step(RunStepEvidenceGate.Kind.MOVE,"a","b"))); fail(); } catch (IllegalArgumentException expected) { }
        try { new RunPlan("spawn",Arrays.asList(step(RunStepEvidenceGate.Kind.PICKUP,"a","b"),step(RunStepEvidenceGate.Kind.EXIT,"b","c"))); fail(); } catch (IllegalArgumentException expected) { }
        List<RunPlan.Step> list=new ArrayList<>(); list.add(step(RunStepEvidenceGate.Kind.EXIT,"a","b")); RunPlan p=new RunPlan("spawn",list); list.clear(); assertEquals(1,p.size());
    }
    @Test public void foundLootWithoutAPickupPolicyStopsInsteadOfGuessing() {
        RunPlan p=new RunPlan("spawn",Arrays.asList(step(RunStepEvidenceGate.Kind.SEARCH,"spawn","menu"),step(RunStepEvidenceGate.Kind.EXIT,"exit","settlement")));
        RunCoordinator c=new RunCoordinator(p); SceneStability.Result spawn=stable("spawn",1,100);
        assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request search=begin(c,spawn,103); SceneStability.Result menu=stable("menu",4,106);
        assertFalse(c.verify(search,menu,RunStepEvidenceGate.Evidence.SEARCH_FOUND,108,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("FOUND_WITHOUT_PICKUP_POLICY",c.reason());
    }
    @Test public void frameIdAndCaptureTimeCannotBeRepairedIndependently() {
        SceneStability.Result spawn=stable("spawn",1,100); // last id 3 at 102
        for (SceneStability.Result inconsistent:Arrays.asList(stable("spawn",1,101),stable("spawn",2,100))) {
            RunCoordinator c=new RunCoordinator(plan()); assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
            assertNull(c.request(inconsistent,104,safe(SafetyDecision.Inventory.NONE,false)));
            assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("FRAME_OR_TIME_REGRESSION",c.reason());
        }
    }
    @Test public void exactPriorFrameOrStrictlyNewerPairMayStartAReviewStep() {
        for (SceneStability.Result frame:Arrays.asList(stable("spawn",1,100),stable("spawn",2,101))) {
            RunCoordinator c=new RunCoordinator(plan()); assertTrue(c.identify(stable("spawn",1,100),102,safe(SafetyDecision.Inventory.NONE,false)));
            assertNotNull(c.request(frame,104,safe(SafetyDecision.Inventory.NONE,false)));
            assertEquals(RunCoordinator.State.IN_FLIGHT,c.state());
        }
    }

    @Test public void sameFrameAndTimeCannotBeRelabeledForNextStep() {
        RunPlan p=new RunPlan("spawn",Arrays.asList(step(RunStepEvidenceGate.Kind.MOVE,"spawn","box"),
                step(RunStepEvidenceGate.Kind.SEARCH,"menu","menu"),step(RunStepEvidenceGate.Kind.EXIT,"exit","settlement")));
        RunCoordinator c=new RunCoordinator(p); SceneStability.Result spawn=stable("spawn",1,100);
        assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request move=begin(c,spawn,103); SceneStability.Result box=stable("box",4,106);
        assertTrue(c.verify(move,box,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,108,safe(SafetyDecision.Inventory.NONE,false)));
        SceneStability.Result relabeled=stable("menu",4,106);
        assertNull(c.request(relabeled,109,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("FRAME_OR_TIME_REGRESSION",c.reason());
    }

    @Test public void safetyUpdatesCanStopAnInFlightStepBeforeItsCallback() {
        RunCoordinator c=new RunCoordinator(plan()); SceneStability.Result spawn=stable("spawn",1,100);
        assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request request=c.request(spawn,103,safe(SafetyDecision.Inventory.NONE,false));
        assertNotNull(request); assertTrue(c.submitted(request,true,104));
        SafetyDecision.Observation lost=new SafetyDecision.Observation(false,true,false,false,false,true,
                SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT,true,true,true);
        c.observeSafety(105,lost);
        assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("SAFETY_OR_CONTROL_LOST",c.reason());
        assertFalse(c.callback(request,true,106)); assertFalse(c.verify(request,stable("box",4,107),
                RunStepEvidenceGate.Evidence.MOVE_ANCHOR,109,safe(SafetyDecision.Inventory.NONE,false)));
    }
    @Test public void safetyUpdatesCheckDeadlineAndMonotonicTime() {
        SceneStability.Result spawn=stable("spawn",1,100);
        RunCoordinator c=new RunCoordinator(plan()); c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false));
        c.observeSafety(103,safe(SafetyDecision.Inventory.NONE,false));
        assertNull(c.request(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals("FRAME_OR_TIME_REGRESSION",c.reason());
        c=new RunCoordinator(plan()); c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false));
        assertNotNull(c.request(spawn,103,safe(SafetyDecision.Inventory.NONE,false)));
        c.observeSafety(10103,safe(SafetyDecision.Inventory.NONE,false));
        assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("TIME_INVALID_OR_EXPIRED",c.reason());
    }
    @Test public void safetyUpdatesFailClosedOnUnknownAndPreserveFirstStopReason() {
        SceneStability.Result spawn=stable("spawn",1,100);
        RunCoordinator c=new RunCoordinator(plan()); c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false));
        c.observeSafety(103,null); assertEquals("INVALID_OBSERVATION",c.reason());
        c.observeSafety(104,safe(SafetyDecision.Inventory.NONE,false)); c.stop();
        assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("INVALID_OBSERVATION",c.reason());
    }

    @Test public void readyBaselineLossIsTerminalEvenIfLaterObservationRecovers() {
        SceneStability.Result spawn=stable("spawn",1,100);
        for (boolean[] states:new boolean[][]{{false,true},{true,false},{false,false}}) {
            RunCoordinator c=new RunCoordinator(plan()); assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
            SafetyDecision.Observation lost=new SafetyDecision.Observation(false,true,true,false,false,true,
                    SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT,states[0],states[1],true);
            c.observeSafety(103,lost); assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("READY_BASELINE_LOST",c.reason());
            c.observeSafety(104,safe(SafetyDecision.Inventory.NONE,false)); assertNull(c.request(spawn,105,safe(SafetyDecision.Inventory.NONE,false)));
            assertEquals("READY_BASELINE_LOST",c.reason());
        }
    }
    @Test public void inFlightMovingIsNotMistakenForReadyBaselineLoss() {
        SceneStability.Result spawn=stable("spawn",1,100); RunCoordinator c=new RunCoordinator(plan());
        assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request request=c.request(spawn,103,safe(SafetyDecision.Inventory.NONE,false));
        assertTrue(c.submitted(request,true,104));
        SafetyDecision.Observation moving=new SafetyDecision.Observation(false,true,true,false,false,true,
                SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT,false,false,true);
        c.observeSafety(105,moving); assertEquals(RunCoordinator.State.IN_FLIGHT,c.state());
        assertTrue(c.callback(request,true,106));
        assertTrue(c.verify(request,stable("box",4,107),RunStepEvidenceGate.Evidence.MOVE_ANCHOR,109,safe(SafetyDecision.Inventory.NONE,false)));
        assertEquals(RunCoordinator.State.READY,c.state());
        c.observeSafety(110,moving); assertEquals("READY_BASELINE_LOST",c.reason());
    }
    @Test public void readyBaselineLossKeepsHigherPriorityStopReasons() {
        RunCoordinator c=new RunCoordinator(plan()); assertTrue(c.identify(stable("spawn",1,100),102,safe(SafetyDecision.Inventory.NONE,false)));
        c.observeSafety(103,new SafetyDecision.Observation(true,true,true,false,false,true,
                SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT,false,false,true));
        assertEquals("USER_STOP",c.reason());
    }

    @Test public void overlappingSettlementStreakStopsCoordinatorAfterProgress() {
        RunPlan plan=new RunPlan("spawn",Arrays.asList(step(RunStepEvidenceGate.Kind.EXIT,"spawn","spawn")));
        SceneStability.Result initial=stable("spawn",1,100); RunCoordinator coordinator=new RunCoordinator(plan);
        assertTrue(coordinator.identify(initial,102,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request exit=begin(coordinator,initial,103);
        SceneStability.Result progress=stable("spawn",4,106);
        assertFalse(coordinator.verify(exit,progress,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,108,safe(SafetyDecision.Inventory.NONE,false)));
        SceneStability.Result overlap=stable("spawn",7,108);
        assertFalse(coordinator.verify(exit,overlap,RunStepEvidenceGate.Evidence.EXIT_SETTLED,110,safe(SafetyDecision.Inventory.NONE,true)));
        assertEquals(RunCoordinator.State.STOPPED,coordinator.state()); assertEquals("AFTER_UNCERTAIN",coordinator.reason());
        assertFalse(coordinator.verify(exit,stable("spawn",10,111),RunStepEvidenceGate.Evidence.EXIT_SETTLED,113,safe(SafetyDecision.Inventory.NONE,true)));
    }

    @Test public void oldInventoryChangeCannotStartTheNextSimulatedPickup() {
        RunCoordinator c=new RunCoordinator(plan()); SceneStability.Result spawn=stable("spawn",1,100);
        assertTrue(c.identify(spawn,102,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request move=begin(c,spawn,103); SceneStability.Result box=stable("box",4,106);
        assertTrue(c.verify(move,box,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,108,safe(SafetyDecision.Inventory.NONE,false)));
        RunCoordinator.Request search=begin(c,box,109); SceneStability.Result menu=stable("menu",7,112);
        assertTrue(c.verify(search,menu,RunStepEvidenceGate.Evidence.SEARCH_FOUND,114,safe(SafetyDecision.Inventory.NONE,false)));
        assertNull(c.request(menu,115,safe(SafetyDecision.Inventory.VERIFIED_CHANGE,false)));
        assertEquals(RunCoordinator.State.STOPPED,c.state()); assertEquals("PICKUP_BASELINE_NOT_CLEAR",c.reason());
        assertNull(c.request(menu,116,safe(SafetyDecision.Inventory.NONE,false)));
    }

}
