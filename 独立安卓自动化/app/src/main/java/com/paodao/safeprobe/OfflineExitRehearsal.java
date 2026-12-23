package com.paodao.safeprobe;

/** Synthetic exit sequence. No screen reading, waiting, gesture, or real extraction verification. */
public final class OfflineExitRehearsal {
    public enum State { READY, CHECKING, AVAILABLE, IN_PROGRESS, DONE, STOPPED }
    public enum Event { ARRIVE, EXIT_AVAILABLE, EXIT_UNAVAILABLE, BEGIN_EXIT, EXIT_PROGRESS_CONFIRMED, EXIT_UNCERTAIN }
    private State state=State.READY;
    private String reason;
    public State state() { return state; }
    public String reason() { return reason; }
    private void fail(String why) { state=State.STOPPED; reason=why; }
    /** Ends an unfinished synthetic subflow when its parent stops; completed results remain historical. */
    void stopForParent() { if (state!=State.DONE && state!=State.STOPPED) fail("PARENT_STOPPED"); }
    /** All evidence is manually assumed. Successful simulation is not settlement. */
    public void event(Event event) {
        if (state==State.STOPPED) return;
        if (event==null || state==State.DONE) { fail("EXIT_INVALID_EVENT"); return; }
        switch (state) {
            case READY:
                if (event==Event.ARRIVE) { state=State.CHECKING; return; }
                break;
            case CHECKING:
                if (event==Event.EXIT_AVAILABLE) { state=State.AVAILABLE; return; }
                if (event==Event.EXIT_UNAVAILABLE) { fail("EXIT_UNAVAILABLE"); return; }
                if (event==Event.EXIT_UNCERTAIN) { fail("EXIT_UNCERTAIN"); return; }
                break;
            case AVAILABLE:
                if (event==Event.BEGIN_EXIT) { state=State.IN_PROGRESS; return; }
                if (event==Event.EXIT_UNCERTAIN) { fail("EXIT_UNCERTAIN"); return; }
                break;
            case IN_PROGRESS:
                if (event==Event.EXIT_PROGRESS_CONFIRMED) { state=State.DONE; return; }
                if (event==Event.EXIT_UNCERTAIN) { fail("EXIT_UNCERTAIN"); return; }
                break;
            default: break;
        }
        fail("EXIT_INVALID_EVENT");
    }
}
