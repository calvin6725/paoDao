package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineSpawnSelectionTest {
    private OfflineSpawnSelection.Entry e(String spawn,String route) { return new OfflineSpawnSelection.Entry(spawn,route); }
    @Test public void uniqueExactMatchIsOnlySyntheticCandidate() {
        OfflineSpawnSelection.Result r=OfflineSpawnSelection.select(Arrays.asList(e("东侧","东线"),e("西侧","西线")),"东侧");
        assertEquals(OfflineSpawnSelection.State.SINGLE_CANDIDATE,r.state); assertEquals("东线",r.route);
        r=OfflineSpawnSelection.select(Arrays.asList(e("东侧","东线"),e("西侧","西线")),"北侧");
        assertEquals(OfflineSpawnSelection.State.UNKNOWN,r.state); assertNull(r.route);
    }
    @Test public void duplicatesAreAlwaysAmbiguousRegardlessOfRoute() {
        for (String route:new String[]{"东线","其他路线"}) {
            OfflineSpawnSelection.Result r=OfflineSpawnSelection.select(Arrays.asList(e("东侧","东线"),e("东侧",route)),"东侧");
            assertEquals(OfflineSpawnSelection.State.AMBIGUOUS,r.state); assertNull(r.route);
        }
    }
    @Test public void invalidOtherEntryDoesNotPassThroughAnEarlierMatch() {
        OfflineSpawnSelection.Result r=OfflineSpawnSelection.select(Arrays.asList(e("东","东线"),e("西",null)),"东");
        assertEquals(OfflineSpawnSelection.State.INVALID,r.state); assertNull(r.route);
        assertEquals(OfflineSpawnSelection.State.INVALID,OfflineSpawnSelection.select(Collections.singletonList(e("东","东线"))," 东").state);
        assertEquals(OfflineSpawnSelection.State.INVALID,OfflineSpawnSelection.select(Collections.singletonList(e("东","东线")),"\ud800").state);
        assertEquals(OfflineSpawnSelection.State.INVALID,OfflineSpawnSelection.select(Collections.singletonList(e("东\n西","线")),"东").state);
    }
    @Test public void syntheticIdentifyChoiceStopsBeforeRouteIfUnknown() {
        OfflineRouteRehearsal r=new OfflineRouteRehearsal("WAIT 100","a -> b");
        SafetyDecision.Observation ok=SimulationScenario.create(SimulationScenario.Kind.NORMAL);
        for (int i=0;i<5;i++) r.advance(r.phase(),true,ok);
        assertEquals(OfflineRunSession.Phase.IDENTIFY,r.phase());
        OfflineSpawnSelection.Result choice=OfflineSpawnSelection.select(Collections.singletonList(e("东","东线")),"西");
        r.advance(OfflineRunSession.Phase.IDENTIFY,choice.state==OfflineSpawnSelection.State.SINGLE_CANDIDATE,ok);
        assertEquals(OfflineRunSession.Phase.SAFE_STOP,r.phase());
        assertNull(r.begin("a",ok)); assertEquals(0,r.completedSteps());
    }
    @Test public void emptyAndTooManyCandidatesAreInvalid() {
        assertEquals(OfflineSpawnSelection.State.INVALID,OfflineSpawnSelection.select(null,"东").state);
        assertEquals(OfflineSpawnSelection.State.INVALID,OfflineSpawnSelection.select(Collections.emptyList(),"东").state);
        List<OfflineSpawnSelection.Entry> entries=new ArrayList<>();
        for (int i=0;i<21;i++) entries.add(e("出生"+i,"线"+i));
        assertEquals(OfflineSpawnSelection.State.INVALID,OfflineSpawnSelection.select(entries,"出生0").state);
        entries.remove(20);
        assertEquals(OfflineSpawnSelection.State.SINGLE_CANDIDATE,OfflineSpawnSelection.select(entries,"出生0").state);
    }
}
