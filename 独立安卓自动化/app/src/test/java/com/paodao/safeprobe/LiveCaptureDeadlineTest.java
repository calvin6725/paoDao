package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveCaptureDeadlineTest {
    @Test public void lateWorkCannotRefreshIdleDeadline() {
        LiveCaptureDeadline d=new LiveCaptureDeadline(100);
        assertEquals(LiveCaptureDeadline.Expiry.NONE,d.check(8099));
        assertEquals(LiveCaptureDeadline.Expiry.NO_COMPARISON,d.completed(8100));
        assertEquals(LiveCaptureDeadline.Expiry.NO_COMPARISON,d.check(8101));
    }
    @Test public void repeatedComparisonsRefreshIdleButNeverExtendSession() {
        LiveCaptureDeadline d=new LiveCaptureDeadline(100);
        for (long t=7100;t<60000;t+=7000) assertEquals(LiveCaptureDeadline.Expiry.NONE,d.completed(t));
        assertEquals(LiveCaptureDeadline.Expiry.NONE,d.check(60099));
        assertEquals(LiveCaptureDeadline.Expiry.SESSION,d.completed(60100));
    }
    @Test public void clockRegressionFailsClosedAndSessionWinsAtCoincidentDeadlines() {
        LiveCaptureDeadline d=new LiveCaptureDeadline(0);
        assertEquals(LiveCaptureDeadline.Expiry.NONE,d.check(10));
        assertEquals(LiveCaptureDeadline.Expiry.CLOCK_ERROR,d.completed(9));
        d=new LiveCaptureDeadline(0);
        for (long t=6500;t<=52000;t+=6500) assertEquals(LiveCaptureDeadline.Expiry.NONE,d.completed(t));
        assertEquals(LiveCaptureDeadline.Expiry.SESSION,d.check(60000));
        try { new LiveCaptureDeadline(-1); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void expiryAndClockRegressionCannotBeClearedByLaterCalls() {
        LiveCaptureDeadline d=new LiveCaptureDeadline(100);
        assertEquals(LiveCaptureDeadline.Expiry.NONE,d.check(200));
        assertEquals(LiveCaptureDeadline.Expiry.CLOCK_ERROR,d.check(199));
        assertEquals(LiveCaptureDeadline.Expiry.CLOCK_ERROR,d.completed(201));
        assertEquals(LiveCaptureDeadline.Expiry.CLOCK_ERROR,d.check(100000));
        d=new LiveCaptureDeadline(100);
        assertEquals(LiveCaptureDeadline.Expiry.NO_COMPARISON,d.check(8100));
        assertEquals(LiveCaptureDeadline.Expiry.NO_COMPARISON,d.completed(8101));
        assertEquals(LiveCaptureDeadline.Expiry.NO_COMPARISON,d.check(100));
        d=new LiveCaptureDeadline(0);
        for (long t=7000;t<=56000;t+=7000) assertEquals(LiveCaptureDeadline.Expiry.NONE,d.completed(t));
        assertEquals(LiveCaptureDeadline.Expiry.SESSION,d.check(60000));
        assertEquals(LiveCaptureDeadline.Expiry.SESSION,d.check(1));
    }

}
