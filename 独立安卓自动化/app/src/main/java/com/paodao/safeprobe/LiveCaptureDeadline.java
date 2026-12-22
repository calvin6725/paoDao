package com.paodao.safeprobe;

/** Pure worker-thread deadline policy; elapsed time must be monotonic. No capture or scheduling. */
final class LiveCaptureDeadline {
    static final long SESSION_MS=60000, IDLE_MS=8000;
    enum Expiry { NONE, CLOCK_ERROR, SESSION, NO_COMPARISON }
    private final long start;
    private long lastComparison,lastNow;
    LiveCaptureDeadline(long now) {
        if (now<0) throw new IllegalArgumentException("negative clock");
        start=lastComparison=lastNow=now;
    }
    /** Session deadline takes precedence; reaching either deadline is already expired. */
    Expiry check(long now) {
        if (now<lastNow) return Expiry.CLOCK_ERROR;
        lastNow=now;
        if (now-start>=SESSION_MS) return Expiry.SESSION;
        if (now-lastComparison>=IDLE_MS) return Expiry.NO_COMPARISON;
        return Expiry.NONE;
    }
    /** A late comparison must not restart an already expired watchdog. */
    Expiry completed(long now) {
        Expiry expiry=check(now);
        if (expiry==Expiry.NONE) lastComparison=now;
        return expiry;
    }
}
