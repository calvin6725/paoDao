package com.paodao.safeprobe;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.Test;
import static org.junit.Assert.*;

public class RouteLibraryTest {
    private String route(String name,String spawn) { return new RouteArchive(new String[]{name,spawn,"说明","方案","WAIT 100",""}).encode(); }
    @Test public void roundTripPreservesNamesAndSnapshots() {
        RouteLibrary l=new RouteLibrary(); l.put(route("东线","出生A"),false); l.put(route("西线","出生A"),false);
        RouteLibrary copy=RouteLibrary.decode(l.encode()); assertEquals(2,copy.names().size());
        assertEquals(route("东线","出生A"),copy.get("东线")); assertEquals(route("西线","出生A"),copy.get("西线"));
    }
    @Test public void duplicatesNeedExplicitReplacement() {
        RouteLibrary l=new RouteLibrary(); String first=route("东线","出生A"), second=route("东线","出生B"); l.put(first,false);
        try { l.put(second,false); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(first,l.get("东线")); l.put(second,true); assertEquals(second,l.get("东线"));
    }
    @Test public void rejectsDuplicatesNoncanonicalAndCorruption() {
        String item=Base64.getEncoder().encodeToString(route("甲","出生").getBytes(StandardCharsets.US_ASCII));
        for (String text:new String[]{"ROUTELIB1\n"+item+"\n"+item,"ROUTELIB1\n", "ROUTELIB1\n/4==", "OTHER", "ROUTELIB1\n"+item+"="}) {
            try { RouteLibrary.decode(text); fail(text); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void capacityLimitRetainsOriginal() {
        RouteLibrary l=new RouteLibrary(); for (int i=0;i<10;i++) l.put(route("路线"+i,"出生"),false);
        try { l.put(route("多余","出生"),false); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(10,l.names().size()); l.put(route("路线0","另一出生"),true); assertEquals(10,l.names().size());
        assertTrue(l.remove("路线0")); assertFalse(l.remove("不存在")); assertEquals(9,l.names().size());
    }
}
