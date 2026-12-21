package com.paodao.safeprobe;
import org.junit.Test;
import static org.junit.Assert.*;
public class BoundRouteRehearsalTest {
    private final String profile=DeviceProfile.create("2400","1080","v1","layout","50");
    private ActionLibrary library() { ActionLibrary a=new ActionLibrary(); a.put("route-plan","WAIT 100"); a.put("other","TAP 50 50"); return a; }
    private CheckpointSimulation load(ActionLibrary lib,String snapshot,String savedProfile,String currentProfile) {
        return BoundRouteRehearsal.load("R","S","D","route-plan",snapshot,lib,savedProfile,currentProfile);
    }
    @Test public void rehearsesBoundSnapshotRatherThanOtherPlan() {
        CheckpointSimulation s=load(library(),"WAIT 100",profile,profile);
        assertEquals("WAIT 100",s.begin("spawn","spawn","road")); assertTrue(s.finish("road"));
        assertEquals(StepCoordinator.State.DONE,s.state());
    }
    @Test public void modifiedOrDeletedPlanRejects() {
        ActionLibrary lib=library(); lib.put("route-plan","WAIT 200");
        try { load(lib,"WAIT 100",profile,profile); fail(); } catch (IllegalArgumentException expected) { }
        lib.remove("route-plan");
        try { load(lib,"WAIT 100",profile,profile); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void incompleteOrChangedProfileRejects() {
        try { load(library(),"WAIT 100","",profile); fail(); } catch (IllegalArgumentException expected) { }
        String changed=DeviceProfile.create("2400","1080","v2","layout","50");
        try { load(library(),"WAIT 100",profile,changed); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void missingRouteAndInvalidSnapshotReject() {
        try { BoundRouteRehearsal.load("","S","D","route-plan","WAIT 100",library(),profile,profile); fail(); } catch (IllegalArgumentException expected) { }
        try { load(library(),"WAIT -1",profile,profile); fail(); } catch (IllegalArgumentException expected) { }
    }
}
