package com.paodao.safeprobe;

/** Main-thread-only single-flight guard. It does not cancel Android gestures. */
public final class DispatchGate {
    private Object active;
    private boolean locked;

    public Object begin() {
        if (locked || active != null) return null;
        active = new Object();
        return active;
    }
    public boolean finish(Object token) {
        if (locked || token == null || active != token) return false;
        active = null;
        return true;
    }
    public void lock() { locked = true; active = null; }
    public boolean busy() { return active != null; }
    public boolean locked() { return locked; }
}
