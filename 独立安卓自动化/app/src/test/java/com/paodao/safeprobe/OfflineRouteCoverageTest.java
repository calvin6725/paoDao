package com.paodao.safeprobe;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class OfflineRouteCoverageTest {
    private OfflineSpawnSelection.Entry e(String spawn,String route) { return new OfflineSpawnSelection.Entry(spawn,route); }
    @Test public void reportsMissingExtraAndDuplicateSpawnsSeparately() {
        List<OfflineSpawnSelection.Entry> routes=Arrays.asList(e("东","东线"),e("西","西线"),e("东","另一线"));
        OfflineRouteCoverage.Report r=OfflineRouteCoverage.check(routes,Arrays.asList("东","多余"),2);
        assertEquals(Collections.singletonList("西"),r.missing); assertEquals(Collections.singletonList("多余"),r.extra);
        assertEquals(Collections.singletonList("东"),r.ambiguous); assertEquals(2,r.uniqueSpawns); assertFalse(r.exceedsTemplateCapacity);
        try { r.missing.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void emptyTemplatesAreAllowedAndShowAllMissing() {
        OfflineRouteCoverage.Report r=OfflineRouteCoverage.check(Arrays.asList(e("东","东线"),e("西","西线")),Collections.emptyList(),0);
        assertEquals(Arrays.asList("东","西"),r.missing); assertTrue(r.extra.isEmpty());
    }
    @Test public void reportsLimitsWithoutTruncatingOrClaimingCoverage() {
        List<OfflineSpawnSelection.Entry> routes=new ArrayList<>();
        for (int i=0;i<9;i++) routes.add(e("出生"+i,"路线"+i));
        StringBuilder longName=new StringBuilder(); for (int i=0;i<41;i++) longName.append('东');
        routes.add(e(longName.toString(),"长名路线"));
        OfflineRouteCoverage.Report r=OfflineRouteCoverage.check(routes,Collections.emptyList(),0);
        assertTrue(r.exceedsTemplateCapacity); assertEquals(10,r.uniqueSpawns); assertEquals(Collections.singletonList(longName.toString()),r.tooLong);
        assertEquals(10,r.missing.size());
    }
    @Test public void variantsConsumeSharedSlotsEvenWhenSceneNamesAreFew() {
        List<OfflineSpawnSelection.Entry> routes=Arrays.asList(e("东","东线"),e("西","西线"));
        OfflineRouteCoverage.Report r=OfflineRouteCoverage.check(routes,Collections.singletonList("东"),8);
        assertEquals(0,r.remainingSlots); assertTrue(r.missingExceedsRemainingSlots); assertEquals(Collections.singletonList("西"),r.missing);
        try { OfflineRouteCoverage.check(routes,Collections.singletonList("东"),0); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void rejectsInvalidOrDuplicateTemplateNamesAndRoutes() {
        for (List<String> names:Arrays.asList(Arrays.asList("东","东"),Collections.singletonList(" 东"),Collections.singletonList("\n"))) {
            try { OfflineRouteCoverage.check(Collections.singletonList(e("东","东线")),names,names.size()); fail(); } catch (IllegalArgumentException expected) { }
        }
        try { OfflineRouteCoverage.check(Collections.singletonList(e("东",null)),Collections.emptyList(),0); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineRouteCoverage.check(Collections.emptyList(),Collections.emptyList(),0); fail(); } catch (IllegalArgumentException expected) { }
    }
}
