package com.paodao.safeprobe;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineAuditSessionTest {
    private final OfflineAuditSession.Config a=new OfflineAuditSession.Config("","","","","100",2,1);
    private final OfflineAuditSession.Config b=new OfflineAuditSession.Config("0","0","2","1","100",2,1);
    private OfflineAuditSession.SampleKey key(int x,int y) { return OfflineAuditSession.fingerprint(new int[]{x,y},2,1); }
    private OfflineAuditSession.Record record(OfflineAuditSession s,OfflineAuditSession.Config config,OfflineAuditSession.SampleKey key) {
        return s.record(Collections.singleton("A"),"A",OfflineSceneScanner.State.OBSERVED_SINGLE_CANDIDATE,"A",config,key);
    }
    @Test public void duplicatePixelsAreNotCountedTwiceEvenWithNewArray() {
        OfflineAuditSession s=new OfflineAuditSession();
        assertEquals(OfflineAuditSession.Record.RECORDED,record(s,a,key(1,2)));
        assertEquals(OfflineAuditSession.Record.DUPLICATE,record(s,a,key(1,2))); assertEquals(1,s.total());
        assertEquals(OfflineAuditSession.Record.RECORDED,record(s,a,key(2,1))); assertEquals(2,s.total());
    }
    @Test public void settingsChangeClearsOldCountsAndSampleKeys() {
        OfflineAuditSession s=new OfflineAuditSession(); record(s,a,key(1,2));
        assertEquals(OfflineAuditSession.Record.RESET_AND_RECORDED,record(s,b,key(1,2))); assertEquals(1,s.total());
        assertEquals(1,s.count(RecognitionAudit.Verdict.CORRECT_SCENE));
    }
    @Test public void invalidRecordDoesNotClearPriorStatistics() {
        OfflineAuditSession s=new OfflineAuditSession(); record(s,a,key(1,2));
        try { s.record(Collections.singleton("A"),"B",OfflineSceneScanner.State.UNKNOWN,null,b,key(1,2)); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(1,s.total()); assertEquals(OfflineAuditSession.Record.DUPLICATE,record(s,a,key(1,2)));
    }
    @Test public void fingerprintValidatesDimensionsAndNeverKeepsArray() {
        int[] input={1,2}; OfflineAuditSession.SampleKey first=OfflineAuditSession.fingerprint(input,2,1); input[0]=9;
        assertEquals(first,key(1,2)); assertNotEquals(first,OfflineAuditSession.fingerprint(input,2,1));
        try { OfflineAuditSession.fingerprint(new int[]{1},2,1); fail(); } catch (IllegalArgumentException expected) { }
        try { new OfflineAuditSession.Config("","","","","100",2,0); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void resetDiscardsCountsAndPriorKeys() {
        OfflineAuditSession s=new OfflineAuditSession(); record(s,a,key(1,2)); s.clear(); assertEquals(0,s.total());
        assertEquals(OfflineAuditSession.Record.RECORDED,record(s,a,key(1,2)));
    }
    @Test public void breakdownDoesNotCountDuplicatesAndResetsWithSettings() {
        OfflineAuditSession s=new OfflineAuditSession(); record(s,a,key(1,2)); record(s,a,key(1,2));
        assertEquals(1,s.totalExpected("A")); assertEquals(1,s.countExpected("A",RecognitionAudit.Verdict.CORRECT_SCENE));
        s.record(Collections.singleton("A"),null,OfflineSceneScanner.State.UNKNOWN,null,a,key(3,4));
        assertEquals(1,s.totalExpected(null)); record(s,b,key(1,2));
        assertEquals(0,s.totalExpected(null)); assertEquals(1,s.totalExpected("A"));
        s.clear(); assertEquals(0,s.totalExpected("A"));
    }
}
