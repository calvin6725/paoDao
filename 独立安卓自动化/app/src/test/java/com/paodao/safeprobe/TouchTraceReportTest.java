package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class TouchTraceReportTest {
    @Test public void snapshotCapturesCountsBoundariesAndWarnings() {
        TouchTrace t=new TouchTrace(); TouchLedger l=new TouchLedger();
        l.down(3,new int[]{3},true); t.add(TouchTrace.Kind.DOWN,3,l.activeCount(),100);
        l.move(new int[]{3}); t.add(TouchTrace.Kind.MOVE,-1,l.activeCount(),101);
        l.move(new int[]{3}); t.add(TouchTrace.Kind.MOVE,-1,l.activeCount(),102);
        String snapshot=TouchTraceReport.create(t,l,103);
        assertTrue(snapshot.contains("Not proof of input source")); assertTrue(snapshot.contains("active=1 down=1 move=2 up=0"));
        assertTrue(snapshot.contains("MOVE first_ms=101 last_ms=102 count=2")); assertTrue(snapshot.contains("pointer_id=3"));
        assertTrue(snapshot.contains("Events after snapshot are not included"));
        t.add(TouchTrace.Kind.PAGE_PAUSE,-1,1,104); l.cancel();
        assertFalse(snapshot.contains("PAGE_PAUSE")); assertTrue(snapshot.contains("active=1 down=1"));
    }
    @Test public void reportsAnomaliesAndLoss() {
        TouchTrace t=new TouchTrace(); TouchLedger l=new TouchLedger(); l.move(new int[]{1});
        for(int i=0;i<40;i++) t.add(TouchTrace.Kind.PAGE_PAUSE,-1,0,i);
        String snapshot=TouchTraceReport.create(t,l,40);
        assertTrue(snapshot.contains("Original events discarded: 8")); assertTrue(snapshot.contains("anomalies=1"));
    }
    @Test public void nullOrNegativeTimeRejected() {
        try { TouchTraceReport.create(null,new TouchLedger(),0); fail(); } catch (IllegalArgumentException expected) { }
        try { TouchTraceReport.create(new TouchTrace(),new TouchLedger(),-1); fail(); } catch (IllegalArgumentException expected) { }
    }
}
