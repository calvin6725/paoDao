package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class ActionLibraryTest {
    @Test public void roundTripUnicodeAndLineBreaks() {
        ActionLibrary lib=new ActionLibrary(); lib.put("大坝一号", "TAP 50 50\nWAIT 100"); lib.put("第二条", "SWIPE 10 10 90 90 500");
        ActionLibrary loaded=ActionLibrary.decode(lib.encode()); assertEquals(2,loaded.names().size());
        assertEquals("TAP 50 50\nWAIT 100",loaded.get("大坝一号")); assertTrue(loaded.remove("第二条"));
        assertEquals(1,loaded.names().size());
    }
    @Test public void rejectsInvalidAndPreservesExisting() {
        ActionLibrary lib=new ActionLibrary(); lib.put("A","WAIT 100");
        try { lib.put("A","TAP 999 0"); fail(); } catch(IllegalArgumentException expected) { }
        assertEquals("WAIT 100",lib.get("A"));
        try { lib.put("bad\nname","WAIT 100"); fail(); } catch(IllegalArgumentException expected) { }
    }
    @Test public void refusesCorruptDuplicateOrFutureVersion() {
        String[] corrupt={"PLAN2", "PLAN1\n%%%:AA==", "PLAN1\nQQ==:V0FJVCAxMDA=\nQQ==:V0FJVCAxMDA=", "PLAN1\nQQ==:/w=="};
        for(String value:corrupt) try { ActionLibrary.decode(value); fail(value); } catch(IllegalArgumentException expected) { }
    }
    @Test public void refusesMoreThanTwentyButAllowsEditingExisting() {
        ActionLibrary lib=new ActionLibrary(); for(int i=0;i<20;i++)lib.put("route"+i,"WAIT 100");
        try { lib.put("extra","WAIT 100"); fail(); } catch(IllegalArgumentException expected) { }
        lib.put("route0","WAIT 200"); assertEquals("WAIT 200",lib.get("route0"));
    }
    @Test public void mergeIsAtomicAndDoesNotOverwrite() {
        ActionLibrary original=new ActionLibrary(); original.put("A","WAIT 100");
        ActionLibrary imported=new ActionLibrary(); imported.put("B","TAP 10 10");
        ActionLibrary merged=original.merged(imported);
        assertEquals(2,merged.names().size()); assertEquals(1,original.names().size());
        imported.put("A","WAIT 200");
        try { original.merged(imported); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals("WAIT 100",original.get("A")); assertEquals(1,original.names().size());
    }
    @Test public void mergeOverCapacityNeverMutatesOriginal() {
        ActionLibrary original=new ActionLibrary(); for(int i=0;i<20;i++) original.put("r"+i,"WAIT 100");
        ActionLibrary other=new ActionLibrary(); other.put("extra","WAIT 100");
        try { original.merged(other); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(20,original.names().size());
    }
}
