package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class TouchReleaseCheckTest {
    @Test public void onlyCompletedCallbackWithObservedPairIsComplete() {
        TouchLedger ledger=new TouchLedger(); TouchObservation base=TouchObservation.capture(ledger);
        TouchReleaseCheck check=TouchReleaseCheck.begin(base,100,3000);
        ledger.down(1,new int[]{1},true); ledger.up(1,new int[]{1},true);
        assertEquals(TouchReleaseCheck.Result.COMPLETE_OBSERVED,check.callback(true,ledger,500));
        assertTrue(check.finished());
    }
    @Test public void callbackBeforeFinalPageEventWaitsUntilUpArrives() {
        TouchLedger ledger=new TouchLedger(); TouchReleaseCheck check=TouchReleaseCheck.begin(TouchObservation.capture(ledger),100,3000);
        assertNull(check.callback(true,ledger,500));
        ledger.down(1,new int[]{1},true); ledger.up(1,new int[]{1},true);
        assertEquals(TouchReleaseCheck.Result.COMPLETE_OBSERVED,check.observe(ledger,501));
        assertTrue(check.finished());
    }
    @Test public void callbackWaitsForPageUpAndFailsIncompleteAtDeadline() {
        TouchLedger ledger=new TouchLedger(); TouchReleaseCheck check=TouchReleaseCheck.begin(TouchObservation.capture(ledger),100,3000);
        assertNull(check.callback(true,ledger,500));
        assertEquals(TouchReleaseCheck.Result.INCOMPLETE,check.timeout(3100));
    }
    @Test public void cancelledOrAmbiguousViewEvidenceFailsEvenWhenSystemCompleted() {
        TouchLedger ledger=new TouchLedger(); TouchReleaseCheck check=TouchReleaseCheck.begin(TouchObservation.capture(ledger),100,3000);
        ledger.down(1,new int[]{1},true); ledger.cancel();
        assertEquals(TouchReleaseCheck.Result.CANCELLED,check.callback(true,ledger,500));
    }
    @Test public void pagePairBeforeCallbackWaitsForCallbackAndBadClockFails() {
        TouchLedger ledger=new TouchLedger(); TouchReleaseCheck check=TouchReleaseCheck.begin(TouchObservation.capture(ledger),100,3000);
        ledger.down(1,new int[]{1},true); ledger.up(1,new int[]{1},true);
        assertNull(check.observe(ledger,200));
        assertEquals(TouchReleaseCheck.Result.COMPLETE_OBSERVED,check.callback(true,ledger,201));
        TouchReleaseCheck backwards=TouchReleaseCheck.begin(TouchObservation.capture(ledger),100,3000);
        assertEquals(TouchReleaseCheck.Result.INVALID,backwards.callback(true,ledger,99));
    }
    @Test public void timeoutWatchdogLocksAndInvalidConstructionIsRejected() {
        TouchLedger ledger=new TouchLedger(); TouchReleaseCheck check=TouchReleaseCheck.begin(TouchObservation.capture(ledger),100,3000);
        assertEquals(TouchReleaseCheck.Result.TIMEOUT,check.timeout(3100));
        assertTrue(check.finished()); assertEquals(TouchReleaseCheck.Result.TIMEOUT,check.timeout(4000));
        assertNull(TouchReleaseCheck.begin(null,0,3000));
        assertNull(TouchReleaseCheck.begin(TouchObservation.capture(ledger),0,0));
        assertNull(TouchReleaseCheck.begin(TouchObservation.capture(ledger),Long.MAX_VALUE,1));
    }
    @Test public void missingCompletionCallbackOrLateCancellationIsNeverSuccess() {
        TouchLedger ledger=new TouchLedger(); TouchReleaseCheck check=TouchReleaseCheck.begin(TouchObservation.capture(ledger),100,3000);
        ledger.down(1,new int[]{1},true); ledger.up(1,new int[]{1},true);
        assertNull(check.observe(ledger,200));
        assertEquals(TouchReleaseCheck.Result.CALLBACK_UNAVAILABLE,check.timeout(ledger,3100));
        TouchLedger late=new TouchLedger(); TouchReleaseCheck timed=TouchReleaseCheck.begin(TouchObservation.capture(late),100,3000);
        assertEquals(TouchReleaseCheck.Result.TIMEOUT,timed.timeout(3100));
        assertEquals(TouchReleaseCheck.Result.TIMEOUT,timed.callback(false,late,3101));
        assertEquals(TouchReleaseCheck.Result.TIMEOUT,timed.timeout(3200));
    }
}
