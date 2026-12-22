package com.paodao.safeprobe;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveCaptureMetricsTest {
    private long session(LiveCaptureSession s,long now) {
        return s.create(1,1,Collections.singletonList(new OfflineSceneScanner.Candidate("A",new int[]{-1},1,1,0,0,1,1,10000,0)),now);
    }
    @Test public void countsFreshnessThrottleAndEachComparisonCategoryWithoutPixels() {
        LiveCaptureMetrics m=new LiveCaptureMetrics();
        m.event(LiveCaptureMetrics.Event.ACQUIRED); m.event(LiveCaptureMetrics.Event.BAD_TIMESTAMP);
        m.event(LiveCaptureMetrics.Event.ACQUIRED); m.event(LiveCaptureMetrics.Event.THROTTLED);
        m.result(FrameRecognition.State.COLLECTING,SceneCandidatePreview.State.CANDIDATE);
        m.result(FrameRecognition.State.STABLE,SceneCandidatePreview.State.CANDIDATE);
        m.result(FrameRecognition.State.UNDECIDED,SceneCandidatePreview.State.UNKNOWN);
        m.result(FrameRecognition.State.UNDECIDED,SceneCandidatePreview.State.CONFLICT);
        // A stale/invalid frame is not counted as a candidate even if the matcher once found one.
        m.result(FrameRecognition.State.INVALID,SceneCandidatePreview.State.CANDIDATE);
        m.result(FrameRecognition.State.CLOCK_FAILED,null);
        LiveCaptureMetrics.Snapshot s=m.snapshot();
        assertEquals(2,s.acquired); assertEquals(1,s.badTimestamp); assertEquals(1,s.throttled);
        assertEquals(6,s.compared); assertEquals(1,s.collecting); assertEquals(1,s.stable);
        assertEquals(1,s.unknown); assertEquals(1,s.conflict); assertEquals(2,s.invalid);
        assertTrue(LiveCaptureMetrics.text(s).contains("统计包含整个会话所有页面"));
        m.event(LiveCaptureMetrics.Event.ACQUIRED); assertEquals(2,s.acquired); // immutable snapshot
    }
    @Test public void retainsLastComparisonAndCountersAfterStopWithoutAcceptingOldCallbacks() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=session(s,1);
        assertFalse(s.frameEvent(id,LiveCaptureMetrics.Event.ACQUIRED));
        s.claim(id); assertTrue(s.frameEvent(id,LiveCaptureMetrics.Event.ACQUIRED));
        assertTrue(s.frameResult(id,FrameRecognition.State.UNDECIDED,SceneCandidatePreview.State.UNKNOWN));
        assertTrue(s.publishRecognition(id,"没有匹配",null,10));
        s.stop(id,"手动停止",20); LiveCaptureSession.Status result=s.status(id);
        assertEquals("手动停止",result.message); assertEquals("没有匹配",result.lastComparison);
        assertTrue(LiveCaptureSession.lastComparisonText(result,3010).contains("约3秒前"));
        assertEquals(1,result.metrics.acquired); assertEquals(1,result.metrics.unknown);
        assertFalse(s.frameEvent(id,LiveCaptureMetrics.Event.ACQUIRED));
        assertFalse(s.frameResult(id,FrameRecognition.State.STABLE,SceneCandidatePreview.State.CANDIDATE));
        assertEquals(1,s.status(id).metrics.acquired);
        long next=session(s,30); assertEquals(0,s.status(next).metrics.acquired);
        assertNull(s.status(next).lastComparison); assertNull(s.status(id).metrics);
        s.clearHistory(id); assertNotNull(s.status(next).metrics);
        s.clearHistory(next); assertNull(s.status(next).metrics);
    }
    @Test public void missingComparisonAndClockRegressionAreClearlyReported() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=session(s,1); s.claim(id);
        assertEquals("本次最近比较：无。",LiveCaptureSession.lastComparisonText(s.status(id),3));
        assertTrue(s.publishRecognition(id,"无匹配",null,10));
        assertTrue(LiveCaptureSession.lastComparisonText(s.status(id),9).contains("时间不可用"));
    }
}
