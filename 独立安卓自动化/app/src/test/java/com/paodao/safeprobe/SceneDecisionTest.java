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
    @Test public void invalidEvidenceTakesPriorityOverConflictRegardlessOfOrder() {
        java.util.Set<String> expected=new java.util.HashSet<>(Arrays.asList("a","b","c"));
        for (TemplateMatcher.Status conflict : Arrays.asList(TemplateMatcher.Status.AMBIGUOUS,TemplateMatcher.Status.MATCH)) {
            SceneDecision.Evidence a=e("a",conflict,100),b=e("b",TemplateMatcher.Status.MATCH,100);
            for (SceneDecision.Evidence invalid : Arrays.asList(e("c",TemplateMatcher.Status.STALE,100),
                    e("c",TemplateMatcher.Status.TOO_EXPENSIVE,100),e("c",TemplateMatcher.Status.MATCH,101),
                    e("b",TemplateMatcher.Status.NO_MATCH,100),e("c",null,100))) {
                for (java.util.List<SceneDecision.Evidence> list:Arrays.asList(Arrays.asList(a,b,invalid),Arrays.asList(invalid,b,a),Arrays.asList(b,invalid,a))) {
                    SceneDecision.Result result=SceneDecision.decide(expected,list,200,100);
                    assertEquals(SceneDecision.State.INVALID_EVIDENCE,result.state); assertNull(result.scene);
                }
            }
        }
    }
    @Test public void validConflictStillWinsOverSingleCandidateInAnyOrder() {
        java.util.Set<String> expected=new java.util.HashSet<>(Arrays.asList("a","b"));
        SceneDecision.Evidence a=e("a",TemplateMatcher.Status.AMBIGUOUS,100), b=e("b",TemplateMatcher.Status.MATCH,100);
        for (java.util.List<SceneDecision.Evidence> list:Arrays.asList(Arrays.asList(a,b),Arrays.asList(b,a))) {
            SceneDecision.Result result=SceneDecision.decide(expected,list,200,100);
            assertEquals(SceneDecision.State.CONFLICT,result.state); assertNull(result.scene);
        }
    }

}
