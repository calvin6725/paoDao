package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class FrameRecognitionTest {
    static final int WHITE=0xffffffff, BLACK=0xff000000, RED=0xffff0000;
    static final class Clock implements OfflineSceneScanner.Clock { long now; public long nowMs() { return now; } }
    private OfflineSceneScanner.Candidate template(String name,int pixel) {
        return new OfflineSceneScanner.Candidate(name,new int[]{pixel},1,1,0,0,1,1,10000,0);
    }
    private FrameRecognition pipeline(Clock c) { return new FrameRecognition(1,1,Arrays.asList(template("white",WHITE),template("black",BLACK)),c); }
    private FrameRecognition.Result frame(FrameRecognition p,Clock c,long id,long time,int color) {
        c.now=time; return p.accept(id,time,new int[]{color},1,1,false);
    }
    @Test public void realPixelComparisonRequiresThreeMatchingFreshFrames() {
        Clock c=new Clock(); FrameRecognition p=pipeline(c);
        assertEquals(FrameRecognition.State.COLLECTING,frame(p,c,1,100,WHITE).state);
        assertEquals(FrameRecognition.State.COLLECTING,frame(p,c,2,110,WHITE).state);
        FrameRecognition.Result r=frame(p,c,3,120,WHITE);
        assertEquals(SceneCandidatePreview.State.CANDIDATE,r.candidate);
        assertEquals(FrameRecognition.State.STABLE,r.state); assertEquals("white",r.stable.scene);
        assertEquals(100,r.stable.firstCapturedMs);
        c.now=1121; assertEquals(FrameRecognition.State.INVALID,p.snapshot().state);
    }
    @Test public void unknownChangedSceneOverlapAndSizeMismatchBreakStreak() {
        Clock c=new Clock(); FrameRecognition p=pipeline(c);
        frame(p,c,1,10,WHITE); frame(p,c,2,20,WHITE);
        assertEquals(FrameRecognition.State.UNDECIDED,frame(p,c,3,30,RED).state);
        frame(p,c,4,40,WHITE); assertEquals(FrameRecognition.State.COLLECTING,frame(p,c,5,50,BLACK).state);
        c.now=60; FrameRecognition.Result overlap=p.accept(6,60,new int[]{BLACK},1,1,true);
        assertEquals(SceneCandidatePreview.State.SOURCE_OVERLAP,overlap.candidate); assertEquals(FrameRecognition.State.UNDECIDED,overlap.state);
        frame(p,c,7,70,WHITE); c.now=80; assertEquals(FrameRecognition.State.INVALID,p.accept(8,80,new int[]{WHITE},2,1,false).state);
        assertEquals(FrameRecognition.State.COLLECTING,frame(p,c,9,90,WHITE).state);
    }
    @Test public void conflictingTemplatesAndStaleOrDuplicateFramesNeverStabilize() {
        Clock c=new Clock(); FrameRecognition p=new FrameRecognition(1,1,Arrays.asList(template("a",WHITE),template("b",WHITE)),c);
        FrameRecognition.Result conflict=frame(p,c,1,10,WHITE);
        assertEquals(SceneCandidatePreview.State.CONFLICT,conflict.candidate); assertEquals(FrameRecognition.State.UNDECIDED,conflict.state);
        p=pipeline(c); frame(p,c,1,100,WHITE); frame(p,c,2,110,WHITE);
        assertEquals(FrameRecognition.State.INVALID,frame(p,c,2,120,WHITE).state);
        c.now=2000; assertEquals(FrameRecognition.State.INVALID,p.accept(3,130,new int[]{WHITE},1,1,false).state);
    }
    @Test public void clearingAfterActionRequiresThreeNewFrames() {
        Clock c=new Clock(); FrameRecognition p=pipeline(c);
        frame(p,c,1,10,WHITE); frame(p,c,2,20,WHITE); frame(p,c,3,30,WHITE); p.clearStreak();
        assertEquals(FrameRecognition.State.COLLECTING,frame(p,c,4,40,WHITE).state);
        assertEquals(FrameRecognition.State.COLLECTING,frame(p,c,5,50,WHITE).state);
        assertEquals(FrameRecognition.State.STABLE,frame(p,c,6,60,WHITE).state);
    }
    @Test public void clockRegressionIsTerminalEvenIfTheClockRecovers() {
        Clock c=new Clock(); FrameRecognition p=pipeline(c); frame(p,c,1,100,WHITE);
        c.now=99; assertEquals(FrameRecognition.State.CLOCK_FAILED,p.snapshot().state);
        c.now=101; assertEquals(FrameRecognition.State.CLOCK_FAILED,p.accept(2,101,new int[]{WHITE},1,1,false).state);
    }
    @Test public void configurationIsSnapshotAndCallerMustNotMixFrameDimensions() {
        Clock c=new Clock(); List<OfflineSceneScanner.Candidate> list=new ArrayList<>(); list.add(template("white",WHITE));
        FrameRecognition p=new FrameRecognition(1,1,list,c); list.clear();
        assertEquals(FrameRecognition.State.COLLECTING,frame(p,c,1,10,WHITE).state);
        try { new FrameRecognition(2000,2000,list,c); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void pixelResultsCanDriveDescriptionsButNotDispatchActions() {
        int blue=0xff0000ff, green=0xff00ff00;
        Clock clock=new Clock();
        FrameRecognition recognition=new FrameRecognition(1,1,Arrays.asList(template("spawn",WHITE),template("box",BLACK),template("menu",RED),template("settlement",blue),template("exit",green)),clock);
        RunPlan plan=new RunPlan("spawn",Arrays.asList(
                new RunPlan.Step(RunStepEvidenceGate.Kind.MOVE,"SWIPE 10 10 50 50 500","spawn","box",10000),
                new RunPlan.Step(RunStepEvidenceGate.Kind.SEARCH,"TAP 50 50","box","menu",10000),
                new RunPlan.Step(RunStepEvidenceGate.Kind.PICKUP,"TAP 50 50","menu","menu",10000),
                new RunPlan.Step(RunStepEvidenceGate.Kind.EXIT,"TAP 50 50","exit","settlement",10000)));
        RunCoordinator c=new RunCoordinator(plan);
        SafetyDecision.Observation normal=new SafetyDecision.Observation(false,true,true,false,false,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT,true,true,true);
        SafetyDecision.Observation inventory=new SafetyDecision.Observation(false,true,true,false,false,true,SafetyDecision.Inventory.VERIFIED_CHANGE,SafetyDecision.TimeBudget.SUFFICIENT,true,true,true);
        SafetyDecision.Observation settled=new SafetyDecision.Observation(false,true,true,false,true,true,SafetyDecision.Inventory.NONE,SafetyDecision.TimeBudget.SUFFICIENT,true,true,true);
        frame(recognition,clock,1,100,WHITE); frame(recognition,clock,2,101,WHITE);
        SceneStability.Result spawn=frame(recognition,clock,3,102,WHITE).stable;
        assertTrue(c.identify(spawn,102,normal));
        RunCoordinator.Request move=c.request(spawn,103,normal); assertNotNull(move);
        assertTrue(c.submitted(move,true,104)); assertTrue(c.callback(move,true,105)); recognition.clearStreak();
        frame(recognition,clock,4,106,BLACK); frame(recognition,clock,5,107,BLACK);
        SceneStability.Result box=frame(recognition,clock,6,108,BLACK).stable;
        assertTrue(c.verify(move,box,RunStepEvidenceGate.Evidence.MOVE_ANCHOR,108,normal));
        RunCoordinator.Request search=c.request(box,109,normal); assertNotNull(search);
        assertTrue(c.submitted(search,true,110)); assertTrue(c.callback(search,true,111)); recognition.clearStreak();
        frame(recognition,clock,7,112,RED); frame(recognition,clock,8,113,RED);
        SceneStability.Result menu=frame(recognition,clock,9,114,RED).stable;
        assertTrue(c.verify(search,menu,RunStepEvidenceGate.Evidence.SEARCH_FOUND,114,normal));
        RunCoordinator.Request pickup=c.request(menu,115,normal); assertNotNull(pickup);
        assertTrue(c.submitted(pickup,true,116)); assertTrue(c.callback(pickup,true,117)); recognition.clearStreak();
        frame(recognition,clock,10,118,RED); frame(recognition,clock,11,119,RED);
        SceneStability.Result afterPickup=frame(recognition,clock,12,120,RED).stable;
        assertTrue(c.verify(pickup,afterPickup,RunStepEvidenceGate.Evidence.PICKUP_VERIFIED,120,inventory));
        frame(recognition,clock,13,121,green); frame(recognition,clock,14,122,green);
        SceneStability.Result exit=frame(recognition,clock,15,123,green).stable;
        RunCoordinator.Request extraction=c.request(exit,124,normal); assertNotNull(extraction);
        assertTrue(c.submitted(extraction,true,125)); assertTrue(c.callback(extraction,true,126)); recognition.clearStreak();
        frame(recognition,clock,16,127,blue); frame(recognition,clock,17,128,blue);
        SceneStability.Result result=frame(recognition,clock,18,129,blue).stable;
        assertTrue(c.verify(extraction,result,RunStepEvidenceGate.Evidence.EXIT_SETTLED,129,settled));
        assertEquals(RunCoordinator.State.DONE,c.state());
        // Accepted/callback/business observations above were injected, not produced by a device.
    }
    @Test public void clockFailureInsideScannerIsTerminal() {
        final int[] calls={0}; OfflineSceneScanner.Clock c=()->{ calls[0]++; return calls[0]==3 ? 9 : 10; };
        FrameRecognition p=new FrameRecognition(1,1,Arrays.asList(template("a",WHITE)),c);
        assertEquals(FrameRecognition.State.CLOCK_FAILED,p.accept(1,10,new int[]{WHITE},1,1,false).state);
        assertEquals(FrameRecognition.State.CLOCK_FAILED,p.snapshot().state);
    }
    @Test public void expiredUnknownCandidateIsDescribedAsInvalidNotNoMatch() {
        final int[] calls={0};
        OfflineSceneScanner.Clock delayed=()->calls[0]++<4 ? 100 : 1201;
        FrameRecognition p=new FrameRecognition(1,1,java.util.Collections.singletonList(template("white",WHITE)),delayed);
        FrameRecognition.Result r=p.accept(1,100,new int[]{RED},1,1,false);
        assertEquals(SceneCandidatePreview.State.UNKNOWN,r.candidate);
        assertEquals(FrameRecognition.State.INVALID,r.state);
        String text=LiveCaptureSession.comparisonDescription(r.state,r.candidate,null);
        assertTrue(text.contains("无效")); assertFalse(text.contains("没有匹配"));
    }
}
