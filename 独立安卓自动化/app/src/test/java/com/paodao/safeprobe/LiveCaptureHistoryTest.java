package com.paodao.safeprobe;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveCaptureHistoryTest {
    private long create(LiveCaptureSession s,long now) {
        return s.create(1,1,Collections.singletonList(new OfflineSceneScanner.Candidate("A",new int[]{-1},1,1,0,0,1,1,10000,0)),now);
    }
    @Test public void stableHistorySurvivesUnknownAndStopButIsNeverCurrent() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=create(s,10); assertNotNull(s.claim(id));
        assertTrue(s.publishRecognition(id,"稳定","安全测试",100));
        assertTrue(s.publishRecognition(id,"无匹配",null,200));
        assertEquals("无匹配",s.status(id).message); assertEquals("安全测试",s.status(id).lastStableScene);
        s.stop(id,"已停止",300); LiveCaptureSession.Status status=s.status(id);
        assertFalse(status.active); assertEquals("已停止",status.message); assertEquals(100,status.lastStableObservedMs);
        assertTrue(LiveCaptureSession.historyText(status,3100).contains("约3秒前"));
        assertTrue(LiveCaptureSession.historyText(status,3100).contains("不代表当前画面"));
    }
    @Test public void laterStableUpdatesHistoryButInvalidOrOldResultsCannot() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=create(s,10);
        assertFalse(s.publishRecognition(id,"not claimed","A",11)); s.claim(id);
        assertTrue(s.publishRecognition(id,"A","A",100)); assertFalse(s.publishRecognition(id,"old","B",99));
        assertFalse(s.publishRecognition(id,"invalid","A\nB",101)); assertEquals("A",s.status(id).lastStableScene);
        assertTrue(s.publishRecognition(id,"B","B",110)); assertEquals("B",s.status(id).lastStableScene);
        assertTrue(LiveCaptureSession.historyText(s.status(id),109).contains("时间不可用"));
        s.stop(id,"stopped",120); assertFalse(s.publishRecognition(id,"late","C",121)); assertEquals("B",s.status(id).lastStableScene);
    }
    @Test public void newSessionAndLeavingPageClearPrivateHistory() {
        LiveCaptureSession s=new LiveCaptureSession(); long old=create(s,1); s.claim(old); s.publishRecognition(old,"A","A",2); s.stop(old,"done",3);
        assertTrue(s.serviceCleanupFinished(old));
        long next=create(s,4); assertNull(s.status(next).lastStableScene); assertNull(s.status(old).lastStableScene);
        s.claim(next); s.publishRecognition(next,"B","B",5); s.clearHistory(old); assertEquals("B",s.status(next).lastStableScene);
        s.clearHistory(next); assertNull(s.status(next).lastStableScene);
        assertTrue(LiveCaptureSession.historyText(s.status(next),6).contains("无"));
    }
    @Test public void pixelRecognitionPublishesOnlyAStableCandidateAndRetainsItAfterUnknown() {
        final long[] now={10};
        OfflineSceneScanner.Candidate candidate=new OfflineSceneScanner.Candidate("安全测试",new int[]{-1},1,1,0,0,1,1,10000,0);
        FrameRecognition recognition=new FrameRecognition(1,1,Collections.singletonList(candidate),()->now[0]);
        LiveCaptureSession s=new LiveCaptureSession(); long id=s.create(1,1,Collections.singletonList(candidate),1); s.claim(id);
        for (int i=1;i<=3;i++) {
            now[0]=10+i;
            FrameRecognition.Result r=recognition.accept(i,now[0],new int[]{-1},1,1,false);
            String stable=r.state==FrameRecognition.State.STABLE && r.stable!=null ? r.stable.scene : null;
            assertTrue(s.publishRecognition(id,r.state.name(),stable,now[0]));
            if (i<3) assertNull(s.status(id).lastStableScene);
        }
        assertEquals("安全测试",s.status(id).lastStableScene);
        now[0]=14; FrameRecognition.Result unknown=recognition.accept(4,14,new int[]{0xff000000},1,1,false);
        assertEquals(FrameRecognition.State.UNDECIDED,unknown.state);
        assertTrue(s.publishRecognition(id,unknown.state.name(),null,14));
        s.stop(id,"done",15); assertEquals("安全测试",s.status(id).lastStableScene);
    }
    @Test public void currentStatusSeparatesWaitingFromLastComparisonAndPreservesStopReason() {
        LiveCaptureSession s=new LiveCaptureSession(); long id=create(s,10);
        assertTrue(LiveCaptureSession.captureStatusText(s.status(id),5000).contains("尚无已完成比较"));
        assertFalse(LiveCaptureSession.captureStatusText(s.status(id),5000).contains("超过1秒没有完成"));
        s.claim(id); s.publishRecognition(id,"该帧没有匹配",null,100);
        assertTrue(LiveCaptureSession.captureStatusText(s.status(id),1100).contains("最近一次比较已完成"));
        String waiting=LiveCaptureSession.captureStatusText(s.status(id),1101);
        assertTrue(waiting.contains("超过1秒没有完成新比较"));
        assertTrue(waiting.contains("原因未确定")); assertFalse(waiting.contains("该帧没有匹配"));
        assertTrue(LiveCaptureSession.lastComparisonText(s.status(id),1101).contains("该帧没有匹配"));
        assertTrue(LiveCaptureSession.captureStatusText(s.status(id),99).contains("时间不可用"));
        s.stop(id,"已请求停止。请确认共享指示消失。",1200);
        assertEquals("已请求停止。请确认共享指示消失。",LiveCaptureSession.captureStatusText(s.status(id),9000));
        assertTrue(LiveCaptureSession.lastComparisonText(s.status(id),9000).contains("该帧没有匹配"));
        assertTrue(s.serviceCleanupFinished(id));
        long next=create(s,9001); assertTrue(LiveCaptureSession.captureStatusText(s.status(next),9002).contains("尚无已完成比较"));
    }
    @Test public void invalidFrameWithUnknownPredictionIsNeverPresentedAsNoMatch() {
        assertTrue(LiveCaptureSession.comparisonDescription(FrameRecognition.State.UNDECIDED,SceneCandidatePreview.State.UNKNOWN,null).contains("没有匹配"));
        assertTrue(LiveCaptureSession.comparisonDescription(FrameRecognition.State.INVALID,SceneCandidatePreview.State.UNKNOWN,null).contains("无效"));
        assertTrue(LiveCaptureSession.comparisonDescription(FrameRecognition.State.INVALID,SceneCandidatePreview.State.CONFLICT,null).contains("无效"));
        assertTrue(LiveCaptureSession.comparisonDescription(FrameRecognition.State.UNDECIDED,SceneCandidatePreview.State.CONFLICT,null).contains("冲突"));
        assertTrue(LiveCaptureSession.comparisonDescription(FrameRecognition.State.STABLE,SceneCandidatePreview.State.CANDIDATE,"A").contains("A"));
        assertTrue(LiveCaptureSession.comparisonDescription(FrameRecognition.State.STABLE,SceneCandidatePreview.State.CANDIDATE,null).contains("无效"));
    }
}
