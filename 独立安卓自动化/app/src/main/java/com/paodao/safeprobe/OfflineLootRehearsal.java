package com.paodao.safeprobe;

/** Fictional single-point search, all events are hand-supplied. No input, inventory or screen access. */
public final class OfflineLootRehearsal {
    public enum State { READY, SEARCHING, DECIDING, PICKUP_PENDING, DONE, STOPPED }
    public enum Event { BEGIN_SEARCH, EMPTY, FOUND, UNREACHABLE, SKIP, BEGIN_PICKUP, PICKUP_VERIFIED, SEARCH_UNCERTAIN, PICKUP_UNCERTAIN }
    public enum Outcome { EMPTY, UNREACHABLE, SKIPPED, PICKUP_ASSUMED_VERIFIED }
    private State state=State.READY;
    private Outcome outcome;
    private String reason;
    public State state() { return state; }
    public Outcome outcome() { return outcome; }
    public String reason() { return reason; }
    private void fail(String why) { outcome=null; state=State.STOPPED; reason=why; }
    /** Ends an unfinished synthetic subflow when its parent stops; completed results remain historical. */
    void stopForParent() { if (state!=State.DONE && state!=State.STOPPED) fail("PARENT_STOPPED"); }
    /** Invalid ordering fails closed; a completed or stopped instance never starts another point. */
    public void event(Event event) {
        if (state==State.STOPPED) return;
        if (event==null || state==State.DONE) { fail("LOOT_INVALID_EVENT"); return; }
        switch (state) {
            case READY:
                if (event==Event.BEGIN_SEARCH) { state=State.SEARCHING; return; }
                break;
            case SEARCHING:
                if (event==Event.EMPTY) { outcome=Outcome.EMPTY; state=State.DONE; return; }
                if (event==Event.UNREACHABLE) { outcome=Outcome.UNREACHABLE; state=State.DONE; return; }
                if (event==Event.FOUND) { state=State.DECIDING; return; }
                if (event==Event.SEARCH_UNCERTAIN) { fail("LOOT_SEARCH_UNCERTAIN"); return; }
                break;
            case DECIDING:
                if (event==Event.SKIP) { outcome=Outcome.SKIPPED; state=State.DONE; return; }
                if (event==Event.BEGIN_PICKUP) { state=State.PICKUP_PENDING; return; }
                break;
            case PICKUP_PENDING:
                if (event==Event.PICKUP_VERIFIED) { outcome=Outcome.PICKUP_ASSUMED_VERIFIED; state=State.DONE; return; }
                if (event==Event.PICKUP_UNCERTAIN) { fail("LOOT_INVENTORY_UNCERTAIN"); return; }
                break;
            default: break;
        }
        fail("LOOT_INVALID_EVENT");
    }
}
