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
        assertTrue(s.serviceCleanupFinished(id));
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
    @Test public void timingUsesActualTrackerStreakAndDoesNotEquateGapsWithTargetPage() {
        final long[] now={100};
        OfflineSceneScanner.Candidate template=new OfflineSceneScanner.Candidate("A",new int[]{-1},1,1,0,0,1,1,10000,0);
        FrameRecognition recognition=new FrameRecognition(1,1,Collections.singletonList(template),()->now[0]);
        LiveCaptureSession session=new LiveCaptureSession(); long id=session(session,1); session.claim(id);
        long[] times={100,200,1701,1800,1900,2000,2100};
        int[] pixels={-1,-1,-1,0xff000000,-1,-1,-1};
        for (int i=0;i<times.length;i++) {
            now[0]=times[i];
            FrameRecognition.Result result=recognition.accept(i+1,times[i],new int[]{pixels[i]},1,1,false);
            assertTrue(session.frameResult(id,result,times[i]));
        }
        LiveCaptureMetrics.Snapshot snapshot=session.status(id).metrics;
        assertEquals(3,snapshot.longestStreak); assertEquals(6,snapshot.gaps);
        assertEquals(99,snapshot.minGapMs); assertEquals(1501,snapshot.maxGapMs); assertEquals(1,snapshot.overGap);
        assertEquals(1,snapshot.unknown); assertEquals(1,snapshot.stable);
        assertTrue(LiveCaptureMetrics.text(snapshot).contains("间隔包含不匹配画面"));
        session.stop(id,"stopped",2200);
        now[0]=2201; FrameRecognition.Result late=recognition.accept(8,2201,new int[]{-1},1,1,false);
        assertFalse(session.frameResult(id,late,2201)); assertEquals(3,session.status(id).metrics.longestStreak);
        assertTrue(session.serviceCleanupFinished(id));
        long next=session(session,2300); assertEquals(0,session.status(next).metrics.longestStreak);
        assertEquals(-1,session.status(next).metrics.minGapMs);
    }
    @Test public void nonIncreasingCaptureTimesAreFlaggedAndDoNotCreateMisleadingGaps() {
        LiveCaptureMetrics metrics=new LiveCaptureMetrics();
        metrics.timing(100,null); metrics.timing(100,null); metrics.timing(80,null); metrics.timing(90,null);
        metrics.timing(-1,null); metrics.timing(200,null);
        LiveCaptureMetrics.Snapshot s=metrics.snapshot();
        assertEquals(2,s.nonIncreasing); assertEquals(1,s.gaps); assertEquals(10,s.minGapMs); assertEquals(10,s.maxGapMs);
        assertTrue(LiveCaptureMetrics.text(s).contains("时间戳不递增或缺失：2"));
    }
    @Test public void exactly1500MillisecondsDoesNotCountAsOverTheStabilityLimit() {
        LiveCaptureMetrics metrics=new LiveCaptureMetrics();
        metrics.timing(1,null); metrics.timing(1501,null); metrics.timing(3002,null);
        LiveCaptureMetrics.Snapshot s=metrics.snapshot();
        assertEquals(2,s.gaps); assertEquals(1500,s.minGapMs); assertEquals(1501,s.maxGapMs); assertEquals(1,s.overGap);
    }
    @Test public void interruptedPartialCausesComeFromTrackerAndSimultaneousCausesCountOncePerEvent() {
        final long[] now={100};
        OfflineSceneScanner.Candidate white=new OfflineSceneScanner.Candidate("A",new int[]{-1},1,1,0,0,1,1,10000,0);
        OfflineSceneScanner.Candidate red=new OfflineSceneScanner.Candidate("B",new int[]{0xffff0000},1,1,0,0,1,1,10000,0);
        FrameRecognition recognition=new FrameRecognition(1,1,java.util.Arrays.asList(white,red),()->now[0]);
        LiveCaptureSession s=new LiveCaptureSession(); long id=session(s,1); s.claim(id);
        long[] times={100,200,300,400,1901,2001,2101,2201,2301,2401,4002};
        int[] pixels={-1,-1,0xff000000,-1,-1,0xffff0000,0xffff0000,0xff000000,-1,-1,0xff000000};
        for (int i=0;i<times.length;i++) {
            now[0]=times[i]; FrameRecognition.Result r=recognition.accept(i+1,times[i],new int[]{pixels[i]},1,1,false);
            assertTrue(s.frameResult(id,r,times[i]));
        }
        LiveCaptureMetrics.Snapshot m=s.status(id).metrics;
        assertEquals(5,m.interruptedPartial); assertEquals(3,m.interruptedAtTwo);
        assertEquals(3,m.partialReason(SceneStability.BreakReason.NO_MATCH));
        assertEquals(3,m.twoFrameReason(SceneStability.BreakReason.NO_MATCH));
        assertEquals(2,m.partialReason(SceneStability.BreakReason.GAP));
        assertEquals(1,m.twoFrameReason(SceneStability.BreakReason.GAP));
        assertEquals(1,m.partialReason(SceneStability.BreakReason.SCENE_CHANGED));
        assertEquals(0,m.partialReason(SceneStability.BreakReason.CONFLICT));
        assertEquals(0,m.lastStreak); assertTrue(LiveCaptureMetrics.text(m).contains("单次可能同时有多项"));
        s.stop(id,"stopped",4100); assertEquals(5,s.status(id).metrics.interruptedPartial);
        now[0]=4200; FrameRecognition.Result late=recognition.accept(12,4200,new int[]{-1},1,1,false);
        assertFalse(s.frameResult(id,late,4200)); assertEquals(5,s.status(id).metrics.interruptedPartial);
        assertTrue(s.serviceCleanupFinished(id));
        long next=session(s,4300); assertEquals(0,s.status(next).metrics.interruptedPartial);
    }
    @Test public void lastPartialStreakDoesNotInventAnInterruptionWhenNoMoreFramesArrive() {
        final long[] now={100};
        OfflineSceneScanner.Candidate white=new OfflineSceneScanner.Candidate("A",new int[]{-1},1,1,0,0,1,1,10000,0);
        FrameRecognition recognition=new FrameRecognition(1,1,Collections.singletonList(white),()->now[0]);
        LiveCaptureSession s=new LiveCaptureSession(); long id=session(s,1); s.claim(id);
        for (int i=1;i<=2;i++) { now[0]=i*100; assertTrue(s.frameResult(id,recognition.accept(i,now[0],new int[]{-1},1,1,false),now[0])); }
        s.stop(id,"finished",300); LiveCaptureMetrics.Snapshot m=s.status(id).metrics;
        assertEquals(2,m.lastStreak); assertEquals(0,m.interruptedPartial);
        assertTrue(LiveCaptureMetrics.text(m).contains("末次比较候选进度：2/3"));
        assertTrue(LiveCaptureMetrics.text(m).contains("不代表当前画面或停止前发生中断"));
    }
    @Test public void alreadyStableSequenceInterruptionIsNotMiscountedAsPartial() {
        final long[] now={100};
        OfflineSceneScanner.Candidate white=new OfflineSceneScanner.Candidate("A",new int[]{-1},1,1,0,0,1,1,10000,0);
        FrameRecognition recognition=new FrameRecognition(1,1,Collections.singletonList(white),()->now[0]);
        LiveCaptureSession s=new LiveCaptureSession(); long id=session(s,1); s.claim(id);
        for (int i=1;i<=3;i++) { now[0]=i*100; s.frameResult(id,recognition.accept(i,now[0],new int[]{-1},1,1,false),now[0]); }
        now[0]=400; s.frameResult(id,recognition.accept(4,400,new int[]{0xff000000},1,1,false),400);
        assertEquals(0,s.status(id).metrics.interruptedPartial); assertEquals(0,s.status(id).metrics.lastStreak);
    }
    @Test public void idleWindowDistinguishesNoCallbacksEmptyAndRejectedImages() {
        LiveCaptureMetrics m=new LiveCaptureMetrics();
        assertEquals(0,m.snapshot().windowCallbacks); assertEquals(0,m.snapshot().windowAcquired);
        m.event(LiveCaptureMetrics.Event.CALLBACK); m.event(LiveCaptureMetrics.Event.EMPTY);
        m.event(LiveCaptureMetrics.Event.CALLBACK); m.event(LiveCaptureMetrics.Event.ACQUIRED); m.event(LiveCaptureMetrics.Event.BAD_TIMESTAMP);
        m.event(LiveCaptureMetrics.Event.CALLBACK); m.event(LiveCaptureMetrics.Event.ACQUIRED); m.event(LiveCaptureMetrics.Event.THROTTLED);
        LiveCaptureMetrics.Snapshot previous=m.snapshot();
        assertEquals(3,previous.windowCallbacks); assertEquals(1,previous.windowEmpty);
        assertEquals(2,previous.windowAcquired); assertEquals(1,previous.windowBadTimestamp); assertEquals(1,previous.windowThrottled);
        m.comparisonCompleted(145); LiveCaptureMetrics.Snapshot after=m.snapshot();
        assertEquals(0,after.windowCallbacks); assertEquals(0,after.windowAcquired);
        assertEquals(2,after.acquired); assertEquals(1,after.badTimestamp); assertEquals(1,after.throttled);
        assertEquals(1,after.durationSamples); assertEquals(145,after.maxDurationMs);
        assertEquals(3,previous.windowCallbacks); // snapshot immutable
        m.comparisonCompleted(60); m.comparisonCompleted(-1);
        assertEquals(2,m.snapshot().durationSamples); assertEquals(145,m.snapshot().maxDurationMs);
        assertTrue(LiveCaptureMetrics.text(m.snapshot()).contains("最长 145 毫秒（2 次）"));
    }
    @Test public void idleWindowStopsChangingAfterStopAndNewSessionHasNoOldValues() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=session(s,1); s.claim(id);
        assertTrue(s.frameEvent(id,LiveCaptureMetrics.Event.CALLBACK));
        assertTrue(s.frameEvent(id,LiveCaptureMetrics.Event.ACQUIRED));
        assertTrue(s.comparisonCompleted(id,200));
        assertTrue(s.frameEvent(id,LiveCaptureMetrics.Event.CALLBACK));
        assertTrue(s.frameEvent(id,LiveCaptureMetrics.Event.EMPTY));
        s.stop(id,"timeout",20);
        assertFalse(s.frameEvent(id,LiveCaptureMetrics.Event.CALLBACK));
        assertFalse(s.comparisonCompleted(id,9999));
        LiveCaptureMetrics.Snapshot old=s.status(id).metrics;
        assertEquals(1,old.windowCallbacks); assertEquals(1,old.windowEmpty);
        assertEquals(0,old.windowAcquired); assertEquals(200,old.maxDurationMs);
        assertTrue(s.serviceCleanupFinished(id));
        long next=session(s,30); s.claim(next);
        assertEquals(0,s.status(next).metrics.windowCallbacks);
        assertEquals(0,s.status(next).metrics.durationSamples);
        assertFalse(s.comparisonCompleted(id,1));
    }
    @Test public void completedComparisonPublishesTextAndMetricsTogetherOrNotAtAll() {
        final long[] now={10}; LiveCaptureSession s=new LiveCaptureSession(); long id=session(s,1);
        FrameRecognition recognition=new FrameRecognition(1,1,Collections.singletonList(
                new OfflineSceneScanner.Candidate("A",new int[]{-1},1,1,0,0,1,1,10000,0)),()->now[0]);
        FrameRecognition.Result result=recognition.accept(1,10,new int[]{-1},1,1,false);
        assertFalse(s.publishCompleted(id,result,10,2,10)); s.claim(id);
        assertTrue(s.frameEvent(id,LiveCaptureMetrics.Event.CALLBACK));
        assertFalse(s.publishCompleted(id,result,10,-1,10));
        assertEquals(0,s.status(id).metrics.compared); assertNull(s.status(id).lastComparison);
        assertEquals(1,s.status(id).metrics.windowCallbacks);
        assertTrue(s.publishCompleted(id,result,10,2,10)); LiveCaptureSession.Status snap=s.status(id);
        assertEquals(1,snap.metrics.compared); assertEquals(1,snap.metrics.collecting);
        assertEquals(0,snap.metrics.windowCallbacks); assertEquals(2,snap.metrics.maxDurationMs);
        assertNotNull(snap.lastComparison); assertEquals(10,snap.lastComparisonMs);
        assertFalse(s.publishCompleted(id,result,10,2,9));
        s.stop(id,"stopped",11); assertFalse(s.publishCompleted(id,result,10,2,12));
        assertEquals(1,s.status(id).metrics.compared); assertEquals(snap.lastComparison,s.status(id).lastComparison);
    }

}
