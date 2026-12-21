package com.paodao.safeprobe;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class OfflineRouteCandidatesTest {
    private String route(String name,String spawn) { return new RouteArchive(new String[]{name,spawn,"路线","方案","WAIT 100",""}).encode(); }
    @Test public void currentRouteIsNotCountedTwiceWhenIdenticalSnapshotExists() {
        String current=route("东线","东侧"); RouteLibrary l=new RouteLibrary(); l.put(current,false); l.put(route("西线","西侧"),false);
        List<OfflineSpawnSelection.Entry> list=OfflineRouteCandidates.snapshot(current,l.encode());
        assertEquals(2,list.size()); OfflineSpawnSelection.Result r=OfflineSpawnSelection.select(list,"东侧");
        assertEquals(OfflineSpawnSelection.State.SINGLE_CANDIDATE,r.state); assertEquals("东线",r.route);
        try { list.clear(); fail(); } catch (UnsupportedOperationException expected) { }
    }
    @Test public void sharedSpawnIsAmbiguousAndUnknownDoesNotChooseRandomly() {
        String current=route("东线","出生A"); RouteLibrary l=new RouteLibrary(); l.put(route("另一线","出生A"),false);
        List<OfflineSpawnSelection.Entry> list=OfflineRouteCandidates.snapshot(current,l.encode());
        OfflineSpawnSelection.Result r=OfflineSpawnSelection.select(list,"出生A"); assertEquals(OfflineSpawnSelection.State.AMBIGUOUS,r.state); assertNull(r.route);
        r=OfflineSpawnSelection.select(list,"未知"); assertEquals(OfflineSpawnSelection.State.UNKNOWN,r.state); assertNull(r.route);
    }
    @Test public void uniquelyMatchingAnotherRouteIsOnlyANamedCandidate() {
        String current=route("东线","东侧"); RouteLibrary l=new RouteLibrary(); l.put(route("西线","西侧"),false);
        OfflineSpawnSelection.Result r=OfflineSpawnSelection.select(OfflineRouteCandidates.snapshot(current,l.encode()),"西侧");
        assertEquals(OfflineSpawnSelection.State.SINGLE_CANDIDATE,r.state); assertEquals("西线",r.route);
    }
    @Test public void sameNameButChangedSnapshotFailsClosed() {
        String current=route("东线","东侧"); RouteLibrary l=new RouteLibrary(); l.put(route("东线","西侧"),false);
        try { OfflineRouteCandidates.snapshot(current,l.encode()); fail(); } catch (IllegalArgumentException expected) { }
        try { OfflineRouteCandidates.snapshot(current,"损坏"); fail(); } catch (IllegalArgumentException expected) { }
    }
    @Test public void snapshotDoesNotChangeWhenLibraryLaterChanges() {
        String current=route("东线","东侧"); RouteLibrary l=new RouteLibrary();
        List<OfflineSpawnSelection.Entry> before=OfflineRouteCandidates.snapshot(current,l.encode());
        l.put(route("西线","东侧"),false);
        assertEquals(OfflineSpawnSelection.State.SINGLE_CANDIDATE,OfflineSpawnSelection.select(before,"东侧").state);
        assertEquals(OfflineSpawnSelection.State.AMBIGUOUS,OfflineSpawnSelection.select(OfflineRouteCandidates.snapshot(current,l.encode()),"东侧").state);
    }
}
