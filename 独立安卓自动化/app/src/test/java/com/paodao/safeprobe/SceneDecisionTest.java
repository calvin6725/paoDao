package com.paodao.safeprobe;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class SceneDecisionTest {
    private SceneDecision.Evidence e(String name, TemplateMatcher.Status status, long time) { return new SceneDecision.Evidence(name,status,time); }
    @Test public void oneCandidateIsObservationNotExecutionApproval() {
        SceneDecision.Result r=SceneDecision.decide(new java.util.HashSet<>(Arrays.asList("lobby","spawn")),Arrays.asList(e("lobby",TemplateMatcher.Status.NO_MATCH,100),e("spawn",TemplateMatcher.Status.MATCH,100)),200,100);
        assertEquals(SceneDecision.State.OBSERVED_SINGLE_CANDIDATE,r.state); assertEquals("spawn",r.scene);
    }
    @Test public void noMatchAndConflictNeverReturnScene() {
        SceneDecision.Result r=SceneDecision.decide(Collections.singleton("spawn"),Collections.singletonList(e("spawn",TemplateMatcher.Status.NO_MATCH,100)),200,100);
        assertEquals(SceneDecision.State.UNKNOWN,r.state); assertNull(r.scene);
        r=SceneDecision.decide(new java.util.HashSet<>(Arrays.asList("a","b")),Arrays.asList(e("a",TemplateMatcher.Status.MATCH,100),e("b",TemplateMatcher.Status.MATCH,100)),200,100);
        assertEquals(SceneDecision.State.CONFLICT,r.state); assertNull(r.scene);
        r=SceneDecision.decide(new java.util.HashSet<>(Arrays.asList("a","b")),Arrays.asList(e("a",TemplateMatcher.Status.MATCH,100),e("b",TemplateMatcher.Status.AMBIGUOUS,100)),200,100);
        assertEquals(SceneDecision.State.CONFLICT,r.state); assertNull(r.scene);
    }
    @Test public void singleInvalidResultFailsAndNoSceneLeaks() {
        for (SceneDecision.Evidence item : Arrays.asList(e("a",TemplateMatcher.Status.STALE,100),
                e("a",TemplateMatcher.Status.TOO_EXPENSIVE,100), e("a",TemplateMatcher.Status.MATCH,99),
                e("a",TemplateMatcher.Status.MATCH,201), e("a",null,100))) {
            SceneDecision.Result r=SceneDecision.decide(Collections.singleton("a"),Collections.singletonList(item),200,100);
            assertEquals(SceneDecision.State.INVALID_EVIDENCE,r.state); assertNull(r.scene);
        }
        SceneDecision.Result r=SceneDecision.decide(Collections.singleton("other"),Collections.singletonList(e("a",TemplateMatcher.Status.MATCH,100)),200,100);
        assertEquals(SceneDecision.State.INVALID_EVIDENCE,r.state); assertNull(r.scene);
    }
    @Test public void invalidEvidenceNeverReturnsScene() {
        for (java.util.List<SceneDecision.Evidence> items : Arrays.asList(
                Collections.<SceneDecision.Evidence>emptyList(),
                Arrays.asList(e("a",TemplateMatcher.Status.MATCH,100),e("a",TemplateMatcher.Status.NO_MATCH,100)),
                Arrays.asList(e("a",TemplateMatcher.Status.MATCH,100),e("b",TemplateMatcher.Status.NO_MATCH,101)),
                Collections.singletonList(e("a",TemplateMatcher.Status.MATCH,99)),
                Collections.singletonList(e("a",TemplateMatcher.Status.STALE,100)),
                Collections.singletonList(e("a",TemplateMatcher.Status.TOO_EXPENSIVE,100)),
                Collections.singletonList(e("a\nb",TemplateMatcher.Status.MATCH,100)))) {
            SceneDecision.Result r=SceneDecision.decide(new java.util.HashSet<>(Arrays.asList("a","b")),items,200,100);
            assertEquals(SceneDecision.State.INVALID_EVIDENCE,r.state); assertNull(r.scene);
        }
    }
}
