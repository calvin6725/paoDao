package com.paodao.safeprobe;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class RunStepEvidenceGateTest {
    private SceneCandidatePreview.Result prediction(String name) {
        return SceneCandidatePreview.compare(new int[]{0xffffffff},1,1,false,Collections.singletonList(
                new OfflineSceneScanner.Candidate(name,new int[]{0xffffffff},1,1,0,0,1,1,10000,0)),0,()->1);
    }
    private SceneStability.Result stable(SceneStability s,String name,long first,long at) {
        SceneCandidatePreview.Result p=prediction(name);
        s.observe(first,at,at,p); s.observe(first+1,at+1,at+1,p); return s.observe(first+2,at+2,at+2,p);
    }
    private SafetyDecision.Observation safety(SafetyDecision.Inventory inventory,boolean settled,boolean touchIdle) {
        return new SafetyDecision.Observation(false,true,true,false,settled,true,inventory,SafetyDecision.TimeBudget.SUFFICIENT,touchIdle,true,true);
    }
    private RunStepEvidenceGate.Ticket begin(RunStepEvidenceGate gate,SceneStability.Result before) {
        RunStepEvidenceGate.Ticket ticket=gate.request(before,102,safety(SafetyDecision.Inventory.NONE,false,true));
        assertNotNull(ticket); assertTrue(gate.submitted(ticket,true,103)); assertTrue(gate.callback(ticket,true,104)); return ticket;
    }
    @Test public void movementRequiresFreshPostCallbackStableAnchor() {
        SceneStability s=new SceneStability(); SceneStability.Result before=stable(s,"before",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.MOVE,"before","after",5000);
        RunStepEvidenceGate.Ticket ticket=begin(gate,before);
        s.clearStreak(); SceneStability.Result after=stable(s,"after",4,105);
        assertTrue(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,107,safety(SafetyDecision.Inventory.NONE,false,true)));
        assertEquals(RunStepEvidenceGate.State.COMPLETE,gate.state()); assertFalse(gate.callback(ticket,true,108));
    }
    @Test public void priorFramesDuplicateAndMissingReleaseFailClosed() {
        SceneStability s=new SceneStability(); SceneStability.Result before=stable(s,"same",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.MOVE,"same","same",5000);
        RunStepEvidenceGate.Ticket ticket=begin(gate,before);
        SceneStability.Result stillOld=s.observe(4,105,105,prediction("same"));
        assertFalse(gate.verify(ticket,stillOld,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,105,safety(SafetyDecision.Inventory.NONE,false,true)));
        assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state());
        s=new SceneStability(); before=stable(s,"before",1,100); gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.MOVE,"before","after",5000); ticket=begin(gate,before);
        s.clearStreak(); SceneStability.Result after=stable(s,"after",4,105);
        assertFalse(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,107,safety(SafetyDecision.Inventory.NONE,false,false)));
        assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state());
    }
    @Test public void searchFoundDoesNotImplyPickupAndUnknownStops() {
        SceneStability s=new SceneStability(); SceneStability.Result before=stable(s,"box",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.SEARCH,"box","menu",5000); RunStepEvidenceGate.Ticket ticket=begin(gate,before);
        s.clearStreak(); SceneStability.Result after=stable(s,"menu",4,105);
        assertTrue(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.SEARCH_FOUND,107,safety(SafetyDecision.Inventory.NONE,false,true)));
        assertEquals(RunStepEvidenceGate.Evidence.SEARCH_FOUND,gate.outcome());
        gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.SEARCH,"box","menu",5000); ticket=begin(gate,before);
        assertFalse(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.UNKNOWN,107,safety(SafetyDecision.Inventory.NONE,false,true)));
        assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state());
    }
    @Test public void pickupRequiresVerifiedInventoryChangeAndUncertaintyStops() {
        SceneStability s=new SceneStability(); SceneStability.Result before=stable(s,"menu",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.PICKUP,"menu","menu",5000); RunStepEvidenceGate.Ticket ticket=begin(gate,before);
        s.clearStreak(); SceneStability.Result after=stable(s,"menu",4,105);
        assertFalse(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.PICKUP_VERIFIED,107,safety(SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE,false,true)));
        assertEquals("INVENTORY_UNCERTAIN",gate.reason());
        gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.PICKUP,"menu","menu",5000); ticket=begin(gate,before);
        assertTrue(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.PICKUP_VERIFIED,107,safety(SafetyDecision.Inventory.VERIFIED_CHANGE,false,true)));
    }
    @Test public void exitProgressIsNotSettlementAndRequiresNewEvidence() {
        SceneStability s=new SceneStability(); SceneStability.Result before=stable(s,"exit",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.EXIT,"exit","exit",5000); RunStepEvidenceGate.Ticket ticket=begin(gate,before);
        s.clearStreak(); SceneStability.Result after=stable(s,"exit",4,105);
        assertFalse(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,107,safety(SafetyDecision.Inventory.NONE,false,true)));
        assertEquals(RunStepEvidenceGate.State.WAIT_EVIDENCE,gate.state());
        s.clearStreak(); SceneStability.Result newer=stable(s,"exit",7,108);
        assertTrue(gate.verify(ticket,newer,RunStepEvidenceGate.Evidence.EXIT_SETTLED,110,safety(SafetyDecision.Inventory.NONE,true,true)));
        assertEquals(RunStepEvidenceGate.State.COMPLETE,gate.state());
    }
    @Test public void timeoutRejectionAndLateCallbacksNeverRestart() {
        SceneStability s=new SceneStability(); SceneStability.Result before=stable(s,"A",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.MOVE,"A","B",10);
        RunStepEvidenceGate.Ticket ticket=gate.request(before,102,safety(SafetyDecision.Inventory.NONE,false,true)); assertNotNull(ticket);
        gate.checkTimeout(112); assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state()); assertFalse(gate.submitted(ticket,true,113));
        gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.MOVE,"A","B",10); ticket=gate.request(before,102,safety(SafetyDecision.Inventory.NONE,false,true));
        assertFalse(gate.submitted(ticket,false,103)); assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state());
    }
    @Test public void exitCannotCompleteWithoutSettlementObservation() {
        SceneStability s=new SceneStability(); SceneStability.Result before=stable(s,"exit",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.EXIT,"exit","result",5000);
        RunStepEvidenceGate.Ticket ticket=begin(gate,before);
        s.clearStreak(); SceneStability.Result result=stable(s,"result",4,105);
        assertFalse(gate.verify(ticket,result,RunStepEvidenceGate.Evidence.EXIT_SETTLED,107,safety(SafetyDecision.Inventory.NONE,false,true)));
        assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state());
    }
    @Test public void exitProgressRejectsTimestampRegressionEvenWithNewerFrameId() {
        for (long secondStart:new long[]{197,200}) {
            SceneStability.Result before=stable(new SceneStability(),"exit",1,100);
            RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.EXIT,"exit","exit",5000);
            RunStepEvidenceGate.Ticket ticket=begin(gate,before);
            SceneStability.Result progress=stable(new SceneStability(),"exit",4,200);
            assertFalse(gate.verify(ticket,progress,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,202,safety(SafetyDecision.Inventory.NONE,false,true)));
            assertEquals(RunStepEvidenceGate.State.WAIT_EVIDENCE,gate.state());
            SceneStability.Result older=stable(new SceneStability(),"exit",7,secondStart);
            assertFalse(gate.verify(ticket,older,RunStepEvidenceGate.Evidence.EXIT_SETTLED,203,safety(SafetyDecision.Inventory.NONE,true,true)));
            assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state()); assertEquals("AFTER_UNCERTAIN",gate.reason());
        }
    }
    @Test public void exitProgressAcceptsStrictlyNewerTimestampWithNewerId() {
        SceneStability.Result before=stable(new SceneStability(),"exit",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.EXIT,"exit","exit",5000);
        RunStepEvidenceGate.Ticket ticket=begin(gate,before);
        SceneStability.Result progress=stable(new SceneStability(),"exit",4,200);
        assertFalse(gate.verify(ticket,progress,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,202,safety(SafetyDecision.Inventory.NONE,false,true)));
        SceneStability.Result later=stable(new SceneStability(),"exit",7,203);
        assertTrue(gate.verify(ticket,later,RunStepEvidenceGate.Evidence.EXIT_SETTLED,205,safety(SafetyDecision.Inventory.NONE,true,true)));
    }

    @Test public void settlementStreakMustStartAfterLatestProgressFrame() {
        for (long start:new long[]{200,201,202}) {
            RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.EXIT,"exit","exit",5000);
            RunStepEvidenceGate.Ticket ticket=begin(gate,stable(new SceneStability(),"exit",1,100));
            SceneStability.Result progress=stable(new SceneStability(),"exit",4,200);
            assertFalse(gate.verify(ticket,progress,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,202,safety(SafetyDecision.Inventory.NONE,false,true)));
            SceneStability.Result overlap=stable(new SceneStability(),"exit",7,start);
            assertFalse(gate.verify(ticket,overlap,RunStepEvidenceGate.Evidence.EXIT_SETTLED,start+2,safety(SafetyDecision.Inventory.NONE,true,true)));
            assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state()); assertEquals("AFTER_UNCERTAIN",gate.reason());
        }
    }
    @Test public void latestOfRepeatedProgressFramesDefinesSettlementBoundary() {
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.EXIT,"exit","exit",5000);
        RunStepEvidenceGate.Ticket ticket=begin(gate,stable(new SceneStability(),"exit",1,100));
        SceneStability.Result first=stable(new SceneStability(),"exit",4,200),second=stable(new SceneStability(),"exit",7,201);
        assertFalse(gate.verify(ticket,first,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,202,safety(SafetyDecision.Inventory.NONE,false,true)));
        assertFalse(gate.verify(ticket,second,RunStepEvidenceGate.Evidence.EXIT_PROGRESS,203,safety(SafetyDecision.Inventory.NONE,false,true)));
        SceneStability.Result overlapping=stable(new SceneStability(),"exit",10,203);
        assertFalse(gate.verify(ticket,overlapping,RunStepEvidenceGate.Evidence.EXIT_SETTLED,205,safety(SafetyDecision.Inventory.NONE,true,true)));
        assertEquals("AFTER_UNCERTAIN",gate.reason());
    }
    @Test public void directSettlementStillWorksWithoutProgress() {
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.EXIT,"exit","result",5000);
        RunStepEvidenceGate.Ticket ticket=begin(gate,stable(new SceneStability(),"exit",1,100));
        assertTrue(gate.verify(ticket,stable(new SceneStability(),"result",4,105),RunStepEvidenceGate.Evidence.EXIT_SETTLED,107,safety(SafetyDecision.Inventory.NONE,true,true)));
    }

    @Test public void pickupRejectsPreviousVerifiedChangeBeforeRequest() {
        SceneStability.Result before=stable(new SceneStability(),"menu",1,100);
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.PICKUP,"menu","menu",5000);
        assertNull(gate.request(before,102,safety(SafetyDecision.Inventory.VERIFIED_CHANGE,false,true)));
        assertEquals(RunStepEvidenceGate.State.STOPPED,gate.state()); assertEquals("PICKUP_BASELINE_NOT_CLEAR",gate.reason());
        assertNull(gate.request(before,103,safety(SafetyDecision.Inventory.NONE,false,true)));
    }
    @Test public void pickupAcceptsOnlyExplicitNoChangeBaselineAndStillNeedsLaterVerifiedChange() {
        SceneStability.Result before=stable(new SceneStability(),"menu",1,100),after=stable(new SceneStability(),"menu",4,105);
        for (SafetyDecision.Inventory baseline:new SafetyDecision.Inventory[]{SafetyDecision.Inventory.NONE,SafetyDecision.Inventory.SKIPPED_NO_CHANGE}) {
            RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.PICKUP,"menu","menu",5000);
            RunStepEvidenceGate.Ticket ticket=gate.request(before,102,safety(baseline,false,true));
            assertNotNull(ticket); assertTrue(gate.submitted(ticket,true,103)); assertTrue(gate.callback(ticket,true,104));
            assertFalse(gate.verify(ticket,after,RunStepEvidenceGate.Evidence.PICKUP_VERIFIED,107,safety(baseline,false,true)));
            assertEquals("WRONG_OR_UNVERIFIED_EVIDENCE",gate.reason());
        }
    }
    @Test public void pickupInventoryUncertaintyRetainsSafetyPriority() {
        RunStepEvidenceGate gate=new RunStepEvidenceGate(RunStepEvidenceGate.Kind.PICKUP,"menu","menu",5000);
        assertNull(gate.request(stable(new SceneStability(),"menu",1,100),102,safety(SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE,false,true)));
        assertEquals("INVENTORY_UNCERTAIN",gate.reason());
    }

}
