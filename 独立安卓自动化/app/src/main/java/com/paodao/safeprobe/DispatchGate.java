package com.paodao.safeprobe;

/** Main-thread-only, single-flight guard with monotonic deadline; never cancels Android gestures. */
public final class DispatchGate {
    private Object active;
    private boolean locked;
    private long start,deadline,lastTime=-1;
    public Object begin(long now,long timeoutMs) {
        if (locked || active != null) return null;
        if (now<0 || now<lastTime || timeoutMs<1 || timeoutMs>30000 || now>Long.MAX_VALUE-timeoutMs) { lock(); return null; }
        lastTime=now; start=now; deadline=now+timeoutMs;
        active=new Object(); return active;
    }
    /** Only the current token can finish; expired or nonmonotonic clocks lock the gate. */
    public boolean finish(Object token,long now) {
        if (locked || token==null || active!=token) return false;
        if (now<start || now>=deadline) { lock(); return false; }
        lastTime=now; active=null; return true;
    }
    /** A lock blocks new dispatch, but the already-active token may still report its final
     * completion/cancellation. This closes observation only and never clears the lock. */
    public boolean finishAfterLock(Object token,long now) {
        if (!locked || token==null || active!=token) return false;
        if (now<start || now>=deadline) return false;
        lastTime=now; active=null; return true;
    }
    /** Timer can only lock the same still-active token; an early timeout also fails closed. */
    public boolean timeout(Object token) {
        if (locked || token==null || active!=token) return false;
        lock(); return true;
    }
    /** Block new dispatch while retaining the current token so its final callback can still be
     * observed; start() rejects while locked and timeout() still expires the token. */
    public void lock() { locked=true; }
    public boolean busy() { return active!=null; }
    public boolean locked() { return locked; }
}
