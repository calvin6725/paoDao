package com.paodao.safeprobe;

/** Pure worker-thread deadline policy; elapsed time must be monotonic. No capture or scheduling. */
final class LiveCaptureDeadline {
    static final long SESSION_MS=60000, IDLE_MS=8000;
    enum Expiry { NONE, CLOCK_ERROR, SESSION, NO_COMPARISON }
    private final long start;
    private long lastComparison,lastNow;
    private Expiry expired=Expiry.NONE;
    LiveCaptureDeadline(long now) { this(now,now); }
    /** Session starts at service claim; idle tracking starts when setup is ready. */
    LiveCaptureDeadline(long sessionStart,long readyAt) {
        if (sessionStart<0 || readyAt<sessionStart) throw new IllegalArgumentException("invalid clock");
        start=sessionStart; lastComparison=lastNow=readyAt;
    }
    /** Session deadline takes precedence; any expiry is terminal for this policy instance. */
    Expiry check(long now) {
        if (expired!=Expiry.NONE) return expired;
        if (now<lastNow) return expired=Expiry.CLOCK_ERROR;
        lastNow=now;
        if (now-start>=SESSION_MS) return expired=Expiry.SESSION;
        if (now-lastComparison>=IDLE_MS) return expired=Expiry.NO_COMPARISON;
        return Expiry.NONE;
    }
    /** A late comparison must not restart an already expired watchdog. */
    Expiry completed(long now) {
        Expiry expiry=check(now);
        if (expiry==Expiry.NONE) lastComparison=now;
        return expiry;
    }
}
