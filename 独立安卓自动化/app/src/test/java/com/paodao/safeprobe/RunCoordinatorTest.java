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
}
