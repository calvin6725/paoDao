package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class RouteArchiveTest {
    private final String profile=DeviceProfile.create("2400","1080","v1","layout","50");
    @Test public void roundTripsUnicodeAndBoundSnapshots() {
        String[] a={"路线一","出生点","向前\n向右","动作一","TAP 50 50\nWAIT 100",profile};
        RouteArchive r=RouteArchive.decode(new RouteArchive(a).encode());
        for (int i=0;i<a.length;i++) assertEquals(a[i],r.get(i));
        a[0]="changed"; assertEquals("路线一",r.get(0));
    }
    @Test public void supportsUnboundAndLegacyNoProfile() {
        RouteArchive.decode(new RouteArchive(new String[]{"R","S","D","","",""}).encode());
        RouteArchive.decode(new RouteArchive(new String[]{"R","S","D","P","WAIT 100",""}).encode());
    }
    @Test public void rejectsMalformedPartialAndInvalidProfiles() {
        for (String[] a : new String[][] {{"","S","D","","",""},{"R","S","D","P","",""},
                {"R","S","D","","","PROFILE"},{"R","S","D","P","WAIT 100","bad"},
                {"R\nX","S","D","","",""},{"R","S","D","P","WAIT -1",""}}) {
            try { new RouteArchive(a); fail(); } catch (IllegalArgumentException expected) { }
        }
        for (String s:new String[]{"ROUTE2\n\n\n\n\n\n", "ROUTE1\n/w==\n\n\n\n\n", "ROUTE1\nUg\nUw==\nRA==\n\n\n"}) {
            try { RouteArchive.decode(s); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
}
