package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class OfflineRunSessionTest {
    private SafetyDecision.Observation observation(boolean stop,boolean settlement,boolean known,SafetyDecision.Inventory inv,SafetyDecision.TimeBudget time) {
        return new SafetyDecision.Observation(stop,true,true,false,settlement,known,inv,time,true,true,true);
    }
    private SafetyDecision.Observation ok() { return observation(false,false,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT); }
    private OfflineRunSession.Event e(OfflineRunSession.EventType type,OfflineRunSession.Phase from,String id,Boolean confirmed,OfflineRunSession.Outcome outcome) {
        return new OfflineRunSession.Event(type,from,id,confirmed,outcome);
    }
    private void route(OfflineRunSession s) {
        for (int i=0;i<6;i++) s.step(e(OfflineRunSession.EventType.ADVANCE,s.phase(),null,true,null),ok());
        assertEquals(OfflineRunSession.Phase.ROUTE,s.phase());
    }
    @Test public void singleRoundRequiresResultVerification() {
        OfflineRunSession s=new OfflineRunSession(); route(s);
        s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"segment-1",null,null),ok()); assertTrue(s.segmentActive());
        s.step(e(OfflineRunSession.EventType.SEGMENT_RESULT,null,"segment-1",true,null),ok());
        s.step(e(OfflineRunSession.EventType.ROUTE_FINISHED,null,null,true,null),ok()); assertEquals(OfflineRunSession.Phase.VERIFY_RESULT,s.phase());
        s.step(e(OfflineRunSession.EventType.RESULT,null,null,true,OfflineRunSession.Outcome.EXTRACTED),ok());
        assertEquals(OfflineRunSession.Phase.DONE,s.phase()); assertEquals(OfflineRunSession.Outcome.EXTRACTED,s.outcome());
        s.step(e(OfflineRunSession.EventType.STOP,null,null,null,null),null); assertEquals(OfflineRunSession.Phase.DONE,s.phase());
    }
    @Test public void mismatchedOrRepeatedSegmentPermanentlyStops() {
        OfflineRunSession s=new OfflineRunSession(); route(s);
        s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"a",null,null),ok());
        s.step(e(OfflineRunSession.EventType.SEGMENT_RESULT,null,"b",true,null),ok());
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase()); assertFalse(s.segmentActive());
        s.step(e(OfflineRunSession.EventType.SEGMENT_RESULT,null,"a",true,null),ok()); assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase());
        s=new OfflineRunSession(); route(s); s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"a",null,null),ok());
        s.step(e(OfflineRunSession.EventType.SEGMENT_RESULT,null,"a",true,null),ok());
        s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"a",null,null),ok()); assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase());
    }
    @Test public void safetyOverridesSettlementAndProgress() {
        OfflineRunSession s=new OfflineRunSession(); route(s);
        s.step(e(OfflineRunSession.EventType.ROUTE_FINISHED,null,null,true,null),observation(false,true,true,SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE,SafetyDecision.TimeBudget.SUFFICIENT));
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase()); assertEquals("INVENTORY_UNCERTAIN",s.reason());
        s=new OfflineRunSession(); s.step(e(OfflineRunSession.EventType.STOP,null,null,null,null),null);
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase()); assertEquals("USER_STOP",s.reason());
    }
    @Test public void earlyExitIsReviewOnlyAndCannotResume() {
        OfflineRunSession s=new OfflineRunSession(); route(s);
        s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"a",null,null),observation(false,false,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.INSUFFICIENT));
        assertEquals(OfflineRunSession.Phase.EARLY_EXIT_REVIEW,s.phase()); assertFalse(s.segmentActive());
        s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"a",null,null),ok()); assertEquals(OfflineRunSession.Phase.EARLY_EXIT_REVIEW,s.phase());
    }
    @Test public void earlyExitDuringActiveSegmentStopsInsteadOfPretendingItWasCanceled() {
        OfflineRunSession s=new OfflineRunSession(); route(s); s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"a",null,null),ok());
        s.step(e(OfflineRunSession.EventType.SEGMENT_RESULT,null,"a",true,null),observation(false,false,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.INSUFFICIENT));
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase()); assertEquals("EARLY_EXIT_NOT_READY",s.reason());
    }
    @Test public void settlementInFlightOrWrongPhaseStops() {
        OfflineRunSession s=new OfflineRunSession();
        s.step(e(OfflineRunSession.EventType.ADVANCE,s.phase(),null,true,null),observation(false,true,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT));
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase());
        s=new OfflineRunSession(); route(s); s.step(e(OfflineRunSession.EventType.BEGIN_SEGMENT,null,"a",null,null),ok());
        s.step(e(OfflineRunSession.EventType.SEGMENT_RESULT,null,"a",true,null),observation(false,true,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT));
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase());
    }
    @Test public void unverifiedResultAndMissingObservationStop() {
        OfflineRunSession s=new OfflineRunSession(); route(s); s.step(e(OfflineRunSession.EventType.ROUTE_FINISHED,null,null,true,null),ok());
        s.step(e(OfflineRunSession.EventType.RESULT,null,null,false,OfflineRunSession.Outcome.EXTRACTED),ok()); assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase());
        s=new OfflineRunSession(); s.step(e(OfflineRunSession.EventType.ADVANCE,s.phase(),null,true,null),null); assertEquals(OfflineRunSession.Phase.SAFE_STOP,s.phase());
    }
}
