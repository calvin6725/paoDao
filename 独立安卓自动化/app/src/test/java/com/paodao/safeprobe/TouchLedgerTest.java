package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class TouchLedgerTest {
    @Test public void countsIndependentPointers() {
        TouchLedger l=new TouchLedger(); l.down(3,new int[]{3},true); l.down(8,new int[]{3,8},false);
        l.move(new int[]{8,3}); l.up(3,new int[]{3,8},false);
        assertEquals(1,l.activeCount()); assertEquals(2,l.downCount());
        assertEquals(1,l.upCount()); assertEquals(1,l.moveCount()); l.up(8,new int[]{8},true); assertEquals(0,l.activeCount());
    }
    @Test public void duplicateDownAndUnknownUpDoNotInventRelease() {
        TouchLedger l=new TouchLedger(); l.down(1,new int[]{1},true); l.down(1,new int[]{1},true);
        l.up(2,new int[]{2},true); l.down(-1,new int[]{1,-1},false);
        assertEquals(1,l.activeCount()); assertEquals(1,l.downCount()); assertEquals(0,l.upCount()); assertEquals(3,l.unknownCount());
    }
    @Test public void onlyExplicitCancelClearsAllObservedPointers() {
        TouchLedger l=new TouchLedger(); l.down(1,new int[]{1},true); l.down(2,new int[]{1,2},false); l.cancel();
        assertEquals(0,l.activeCount()); assertEquals(1,l.cancelCount()); assertEquals(0,l.upCount());
    }
    @Test public void upWithoutDownNeverCreatesEvidence() {
        TouchLedger l=new TouchLedger(); l.up(2,new int[]{2},true); assertEquals(0,l.upCount()); assertEquals(1,l.unknownCount());
    }
    @Test public void wrongPointerSetOrPrimaryFlagCannotInventPair() {
        TouchLedger l=new TouchLedger(); l.move(new int[]{1}); l.down(1,new int[]{1},false);
        l.down(1,new int[]{1},true); l.move(new int[]{2}); l.up(1,new int[]{1,2},true); l.up(1,new int[]{1},false);
        assertEquals(1,l.activeCount()); assertEquals(0,l.upCount()); assertEquals(0,l.moveCount()); assertEquals(5,l.unknownCount());
        l.up(1,new int[]{1},true); assertEquals(0,l.activeCount()); assertEquals(1,l.upCount());
    }
    @Test public void missingOrDuplicateIdsAndWrongMultiPointerTransitionsAreAnomalies() {
        TouchLedger l=new TouchLedger(); l.down(1,new int[]{1},true);
        l.down(2,new int[]{1,1},false); l.down(2,new int[]{2},false); l.move(null); l.up(1,new int[]{1},false);
        assertEquals(4,l.unknownCount()); assertEquals(1,l.activeCount()); assertEquals(0,l.upCount());
    }
}
