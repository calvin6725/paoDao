package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class TouchLedgerTest {
    @Test public void countsIndependentPointers() {
        TouchLedger l=new TouchLedger(); l.down(3); l.down(8); l.move(); l.up(3);
        assertEquals(1,l.activeCount()); assertEquals(2,l.downCount());
        assertEquals(1,l.upCount()); assertEquals(1,l.moveCount()); l.up(8); assertEquals(0,l.activeCount());
    }
    @Test public void duplicateDownAndUnknownUpDoNotInventRelease() {
        TouchLedger l=new TouchLedger(); l.down(1); l.down(1); l.up(2); l.down(-1);
        assertEquals(1,l.activeCount()); assertEquals(1,l.downCount()); assertEquals(0,l.upCount()); assertEquals(3,l.unknownCount());
    }
    @Test public void onlyExplicitCancelClearsAllObservedPointers() {
        TouchLedger l=new TouchLedger(); l.down(1); l.down(2); l.cancel();
        assertEquals(0,l.activeCount()); assertEquals(1,l.cancelCount()); assertEquals(0,l.upCount());
    }
    @Test public void upWithoutDownNeverCreatesEvidence() {
        TouchLedger l=new TouchLedger(); l.up(2); assertEquals(0,l.upCount()); assertEquals(1,l.unknownCount());
    }
}
