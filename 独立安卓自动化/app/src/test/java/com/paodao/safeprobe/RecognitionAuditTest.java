package com.paodao.safeprobe;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecognitionAuditTest {
    private final Set<String> scenes=new HashSet<>(Arrays.asList("A","B"));
    @Test public void distinguishesUserLabeledOutcomes() {
        RecognitionAudit a=new RecognitionAudit();
        assertEquals(RecognitionAudit.Verdict.CORRECT_SCENE,a.record(scenes,"A",OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"A"));
        assertEquals(RecognitionAudit.Verdict.WRONG_SCENE,a.record(scenes,"A",OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"B"));
        assertEquals(RecognitionAudit.Verdict.FALSE_POSITIVE,a.record(scenes,null,OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"B"));
        assertEquals(RecognitionAudit.Verdict.MISSED_SCENE,a.record(scenes,"A",OfflineSceneScanner.State.UNKNOWN,null));
        assertEquals(RecognitionAudit.Verdict.CORRECT_NONE,a.record(scenes,null,OfflineSceneScanner.State.UNKNOWN,null));
        assertEquals(RecognitionAudit.Verdict.INCONCLUSIVE,a.record(scenes,"A",OfflineSceneScanner.State.CONFLICT,null));
        assertEquals(RecognitionAudit.Verdict.INCONCLUSIVE,a.record(scenes,null,OfflineSceneScanner.State.INVALID_OR_EXPIRED,null));
        assertEquals(7,a.total()); assertEquals(2,a.count(RecognitionAudit.Verdict.INCONCLUSIVE));
    }
    @Test public void invalidInputsDoNotChangeCounts() {
        RecognitionAudit a=new RecognitionAudit();
        try { a.record(scenes,"C",OfflineSceneScanner.State.UNKNOWN,null); fail(); } catch(IllegalArgumentException expected) { }
        try { a.record(scenes,"A",OfflineSceneScanner.State.UNKNOWN,"A"); fail(); } catch(IllegalArgumentException expected) { }
        try { a.record(scenes,"A",OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"C"); fail(); } catch(IllegalArgumentException expected) { }
        assertEquals(0,a.total());
    }
    @Test public void cappedAndResettable() {
        RecognitionAudit a=new RecognitionAudit();
        for(int i=0;i<100;i++) a.record(scenes,null,OfflineSceneScanner.State.UNKNOWN,null);
        try { a.record(scenes,null,OfflineSceneScanner.State.UNKNOWN,null); fail(); } catch(IllegalArgumentException expected) { }
        assertEquals(100,a.count(RecognitionAudit.Verdict.CORRECT_NONE)); a.clear(); assertEquals(0,a.total());
    }
    @Test public void groupsByHumanLabelIncludingNegativeAndResets() {
        RecognitionAudit a=new RecognitionAudit();
        a.record(scenes,"A",OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"B");
        a.record(scenes,"A",OfflineSceneScanner.State.UNKNOWN,null);
        a.record(scenes,"B",OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"B");
        a.record(scenes,"B",OfflineSceneScanner.State.CONFLICT,null);
        a.record(scenes,null,OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"B");
        a.record(scenes,null,OfflineSceneScanner.State.UNKNOWN,null);
        assertEquals(2,a.totalExpected("A")); assertEquals(2,a.totalExpected("B")); assertEquals(2,a.totalExpected(null));
        assertEquals(1,a.countExpected("A",RecognitionAudit.Verdict.WRONG_SCENE));
        assertEquals(1,a.countExpected("A",RecognitionAudit.Verdict.MISSED_SCENE));
        assertEquals(1,a.countExpected("B",RecognitionAudit.Verdict.CORRECT_SCENE));
        assertEquals(1,a.countExpected("B",RecognitionAudit.Verdict.INCONCLUSIVE));
        assertEquals(1,a.countExpected(null,RecognitionAudit.Verdict.FALSE_POSITIVE));
        assertEquals(1,a.countExpected(null,RecognitionAudit.Verdict.CORRECT_NONE));
        assertEquals(0,a.totalExpected("C"));
        a.clear(); assertEquals(0,a.totalExpected("A")); assertEquals(0,a.totalExpected(null));
    }
}
