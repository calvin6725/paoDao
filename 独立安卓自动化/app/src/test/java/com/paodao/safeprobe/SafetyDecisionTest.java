package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;

/** Cases trace controller_sandbox/arbiter.test.cjs: all inputs are simulated. */
public class SafetyDecisionTest {
    private SafetyDecision.Observation o(Boolean stop,Boolean safe,Boolean control,Boolean dead,Boolean settle,Boolean known,
            SafetyDecision.Inventory inv,SafetyDecision.TimeBudget time,Boolean idle,Boolean anchor,Boolean exit) {
        return new SafetyDecision.Observation(stop,safe,control,dead,settle,known,inv,time,idle,anchor,exit);
    }
    private void check(SafetyDecision.Observation o,SafetyDecision.Next n,SafetyDecision.Reason r) {
        SafetyDecision.Result v=SafetyDecision.choose(o); assertEquals(n,v.next); assertEquals(r,v.reason);
    }
    private final SafetyDecision.Inventory none=SafetyDecision.Inventory.NONE;
    private final SafetyDecision.TimeBudget enough=SafetyDecision.TimeBudget.SUFFICIENT;
    @Test public void explicitStopsWinOverMissingOrSettlement() {
        check(null,SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.INVALID_OBSERVATION);
        check(o(true,null,null,null,true,null,null,null,null,null,null),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.USER_STOP);
        check(o(false,false,true,true,true,false,SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE,enough,true,true,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.SAFETY_OR_CONTROL_LOST);
        check(o(false,true,true,true,true,false,none,enough,true,true,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.DEAD_OR_DISCONNECTED);
        check(o(false,true,true,false,true,true,SafetyDecision.Inventory.UNCERTAIN_AFTER_CHANGE,enough,true,true,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.INVENTORY_UNCERTAIN);
        check(o(false,true,true,false,true,false,none,enough,true,true,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.ACTION_UNCERTAIN);
    }
    @Test public void missingInputsAndUnknownTimeFailClosed() {
        check(o(false,true,true,false,false,true,null,enough,true,true,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.INCOMPLETE_OBSERVATION);
        check(o(false,true,true,false,false,true,none,SafetyDecision.TimeBudget.UNKNOWN,true,true,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.TIME_UNKNOWN);
        check(o(false,true,true,false,false,true,none,enough,true,null,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.INCOMPLETE_OBSERVATION);
    }
    @Test public void settlementOnlyRequestsVerificationEvenIfTimeUnknown() {
        check(o(false,true,true,false,true,true,none,SafetyDecision.TimeBudget.UNKNOWN,true,true,true),SafetyDecision.Next.VERIFY_RESULT,SafetyDecision.Reason.SETTLEMENT_VISIBLE);
    }
    @Test public void insufficientTimeNeverDirectlyExecutesExtraction() {
        SafetyDecision.TimeBudget shortTime=SafetyDecision.TimeBudget.INSUFFICIENT;
        check(o(false,true,true,false,false,true,none,shortTime,true,true,true),SafetyDecision.Next.REQUEST_EARLY_EXTRACT,SafetyDecision.Reason.TIME_INSUFFICIENT);
        check(o(false,true,true,false,false,true,none,shortTime,false,true,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.NO_VERIFIED_EXIT);
        check(o(false,true,true,false,false,true,none,shortTime,true,false,true),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.NO_VERIFIED_EXIT);
        check(o(false,true,true,false,false,true,none,shortTime,true,true,false),SafetyDecision.Next.SAFE_STOP,SafetyDecision.Reason.NO_VERIFIED_EXIT);
    }
    @Test public void ordinaryOutcomeMeansReviewNotPermission() {
        for (SafetyDecision.Inventory inventory : new SafetyDecision.Inventory[]{none,SafetyDecision.Inventory.SKIPPED_NO_CHANGE,SafetyDecision.Inventory.VERIFIED_CHANGE})
            check(o(false,true,true,false,false,true,inventory,enough,true,true,true),SafetyDecision.Next.CONTINUE_REVIEW,SafetyDecision.Reason.NO_PRIORITY_INTERRUPT);
    }
}
