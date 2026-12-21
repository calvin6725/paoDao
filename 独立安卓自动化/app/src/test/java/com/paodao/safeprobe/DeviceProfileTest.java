package com.paodao.safeprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class DeviceProfileTest {
    private String profile() { return DeviceProfile.create("2400","1080","1.0","layout A","50"); }
    @Test public void validProfileIsCanonical() {
        assertTrue(DeviceProfile.valid(profile())); assertFalse(DeviceProfile.valid("PROFILE1|02400|1080|1.0|layout A|50"));
    }
    @Test public void rejectsMissingOrPortraitAndMalformedFields() {
        for (String[] p : new String[][]{{"1080","2400","v","l","s"},{"0","1080","v","l","s"},{"2400","1080","","l","s"},{"2400","1080","v|x","l","s"},{"2400","1080","v","l\nx","s"}}) {
            try { DeviceProfile.create(p[0],p[1],p[2],p[3],p[4]); fail(); } catch (IllegalArgumentException expected) { }
        }
        assertFalse(DeviceProfile.valid(null)); assertFalse(DeviceProfile.valid("PROFILE2|2400|1080|v|l|s"));
    }
    @Test public void preflightNeverReturnsExecutionApproval() {
        assertEquals(RoutePreflight.Status.MANUAL_REVIEW_REQUIRED, RoutePreflight.check(RouteBinding.Status.MATCHES_DRAFT,profile(),profile()));
        assertEquals(RoutePreflight.Status.PROFILE_MISSING_OR_INVALID, RoutePreflight.check(RouteBinding.Status.MATCHES_DRAFT,"",profile()));
        assertEquals(RoutePreflight.Status.PROFILE_CHANGED, RoutePreflight.check(RouteBinding.Status.MATCHES_DRAFT,profile(),DeviceProfile.create("2400","1080","2.0","layout A","50")));
        assertEquals(RoutePreflight.Status.DRAFT_MISMATCH, RoutePreflight.check(RouteBinding.Status.PLAN_CHANGED,profile(),profile()));
    }
}
