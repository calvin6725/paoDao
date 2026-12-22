package com.paodao.safeprobe;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class SceneStabilityTest {
    private SceneCandidatePreview.Result prediction(String scene) {
        return SceneCandidatePreview.compare(new int[]{0xffffffff},1,1,false,Collections.singletonList(
                new OfflineSceneScanner.Candidate(scene,new int[]{0xffffffff},1,1,0,0,1,1,10000,0)),0,()->1);
    }
    private SceneCandidatePreview.Result unknown() {
        return SceneCandidatePreview.compare(new int[]{0xff000000},1,1,false,Collections.singletonList(
                new OfflineSceneScanner.Candidate("A",new int[]{0xffffffff},1,1,0,0,1,1,10000,0)),0,()->1);
    }
    @Test public void requiresThreeOrderedFreshFramesForTheSameCandidate() {
        SceneStability s=new SceneStability(); SceneCandidatePreview.Result a=prediction("A");
        assertEquals(SceneStability.State.COLLECTING,s.observe(1,100,100,a).state);
        assertEquals(SceneStability.State.COLLECTING,s.observe(2,200,200,a).state);
        SceneStability.Result stable=s.observe(3,300,300,a);
        assertEquals(SceneStability.State.STABLE,stable.state); assertEquals("A",stable.scene); assertEquals(100,stable.firstCapturedMs);
        assertEquals(SceneStability.State.STABLE,s.snapshot(1300).state);
        assertEquals(SceneStability.State.INVALID,s.snapshot(1301).state);
    }
    @Test public void duplicateUnknownChangeAndGapBreakStreak() {
        SceneStability s=new SceneStability(); SceneCandidatePreview.Result a=prediction("A"),b=prediction("B");
        s.observe(1,10,10,a); s.observe(2,20,20,a);
        assertEquals(SceneStability.State.INVALID,s.observe(2,21,21,a).state);
        assertEquals(SceneStability.State.COLLECTING,s.observe(3,30,30,a).state);
        assertEquals(SceneStability.State.UNDECIDED,s.observe(4,40,40,unknown()).state);
        s.observe(5,50,50,a); assertEquals(SceneStability.State.COLLECTING,s.observe(6,60,60,b).state);
        assertEquals(SceneStability.State.COLLECTING,s.observe(7,1600,1600,b).state);
        assertEquals(SceneStability.State.INVALID,s.observe(8,1601,3000,b).state);
    }
    @Test public void clearingStreakPreservesHighWaterMarks() {
        SceneStability s=new SceneStability(); SceneCandidatePreview.Result a=prediction("A");
        s.observe(1,10,10,a); s.observe(2,20,20,a); s.observe(3,30,30,a); s.clearStreak();
        assertEquals(SceneStability.State.INVALID,s.observe(3,31,31,a).state);
        assertEquals(SceneStability.State.COLLECTING,s.observe(4,40,40,a).state);
    }
    @Test public void invalidOrExpiredObservationsCannotRewindClockOrFrameIds() {
        SceneStability s=new SceneStability(); SceneCandidatePreview.Result a=prediction("A");
        s.observe(1,100,100,a); s.observe(2,200,200,a); s.observe(3,300,300,a);
        assertEquals(SceneStability.State.INVALID,s.snapshot(1301).state);
        assertEquals(SceneStability.State.INVALID,s.observe(4,400,400,a).state);
        assertEquals(SceneStability.State.INVALID,s.observe(4,1302,1302,a).state);
        assertEquals(SceneStability.State.COLLECTING,s.observe(5,1303,1303,a).state);
    }
    @Test public void exposedStreakMatchesTheActualStabilityRulesAndIsCapped() {
        SceneStability s=new SceneStability(); SceneCandidatePreview.Result a=prediction("A"),b=prediction("B");
        assertEquals(1,s.observe(1,100,100,a).streakCount);
        assertEquals(2,s.observe(2,200,200,a).streakCount);
        assertEquals(1,s.observe(3,1701,1701,a).streakCount); // gap exceeds 1500ms
        assertEquals(2,s.observe(4,1800,1800,a).streakCount);
        assertEquals(1,s.observe(5,1900,1900,b).streakCount); // another scene
        assertEquals(0,s.observe(6,2000,2000,unknown()).streakCount);
        assertEquals(1,s.observe(7,2100,2100,a).streakCount);
        assertEquals(2,s.observe(8,2200,2200,a).streakCount);
        assertEquals(3,s.observe(9,2300,2300,a).streakCount);
        assertEquals(3,s.observe(10,2400,2400,a).streakCount);
        assertEquals(0,s.observe(10,2401,2401,a).streakCount); // duplicate
    }
    @Test public void recordsActualInterruptedStreakConditionsIncludingCoexistingCauses() {
        SceneStability s=new SceneStability(); SceneCandidatePreview.Result a=prediction("A"),b=prediction("B");
        assertTrue(s.observe(1,100,100,unknown()).breakReasons.isEmpty()); // no existing streak
        s.observe(2,200,200,a); s.observe(3,300,300,a);
        SceneStability.Result noMatch=s.observe(4,400,400,unknown());
        assertEquals(2,noMatch.interruptedFrom); assertEquals(0,noMatch.streakCount);
        assertEquals(Collections.singleton(SceneStability.BreakReason.NO_MATCH),noMatch.breakReasons);
        try { noMatch.breakReasons.clear(); fail(); } catch (UnsupportedOperationException expected) { }
        s.observe(5,500,500,a);
        SceneStability.Result sameAfterGap=s.observe(6,2001,2001,a);
        assertEquals(1,sameAfterGap.interruptedFrom); assertEquals(Collections.singleton(SceneStability.BreakReason.GAP),sameAfterGap.breakReasons);
        s.observe(7,2100,2100,a); // two A
        SceneStability.Result changedAfterGap=s.observe(8,3601,3601,b);
        assertEquals(2,changedAfterGap.interruptedFrom); assertEquals(1,changedAfterGap.streakCount);
        assertTrue(changedAfterGap.breakReasons.contains(SceneStability.BreakReason.GAP));
        assertTrue(changedAfterGap.breakReasons.contains(SceneStability.BreakReason.SCENE_CHANGED));
        SceneStability.Result noMatchAfterGap=s.observe(9,5102,5102,unknown());
        assertTrue(noMatchAfterGap.breakReasons.contains(SceneStability.BreakReason.GAP));
        assertTrue(noMatchAfterGap.breakReasons.contains(SceneStability.BreakReason.NO_MATCH));
        s.observe(10,5200,5200,a);
        SceneStability.Result invalid=s.observe(10,5201,5201,a);
        assertEquals(1,invalid.interruptedFrom); assertEquals(Collections.singleton(SceneStability.BreakReason.FRAME_INVALID),invalid.breakReasons);
    }
    @Test public void conflictOverlapAndSnapshotExpiryAreDistinctFromNoMatch() {
        SceneStability s=new SceneStability(); SceneCandidatePreview.Result a=prediction("A");
        SceneCandidatePreview.Result conflict=SceneCandidatePreview.compare(new int[]{0xffffffff},1,1,false,java.util.Arrays.asList(
                new OfflineSceneScanner.Candidate("A",new int[]{0xffffffff},1,1,0,0,1,1,10000,0),
                new OfflineSceneScanner.Candidate("B",new int[]{0xffffffff},1,1,0,0,1,1,10000,0)),0,()->1);
        SceneCandidatePreview.Result overlap=SceneCandidatePreview.compare(new int[]{0xffffffff},1,1,true,Collections.emptyList(),0,()->1);
        s.observe(1,100,100,a); SceneStability.Result r=s.observe(2,200,200,conflict);
        assertEquals(Collections.singleton(SceneStability.BreakReason.CONFLICT),r.breakReasons);
        s.observe(3,300,300,a); r=s.observe(4,400,400,overlap);
        assertEquals(Collections.singleton(SceneStability.BreakReason.PREDICTION_UNAVAILABLE),r.breakReasons);
        s.observe(5,500,500,a); r=s.snapshot(1501);
        assertEquals(Collections.singleton(SceneStability.BreakReason.FRAME_INVALID),r.breakReasons);
    }
}
