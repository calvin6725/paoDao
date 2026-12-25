package com.paodao.safeprobe;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Bounded, in-memory log of events observed by our own View; not a system touch-state monitor. */
public final class TouchTrace {
    public enum Kind { DOWN, POINTER_DOWN, MOVE, POINTER_UP, UP, CANCEL, INVALID_EVENT, PAGE_PAUSE,
        REQUEST_TAP, REQUEST_SWIPE, REQUEST_HOLD, REQUEST_DRAFT, DISPATCH_ACCEPTED, DISPATCH_REJECTED,
        LOCK_REQUESTED, TIMEOUT_LOCKED, CALLBACK_COMPLETED, CALLBACK_CANCELLED, CALLBACK_IGNORED_COMPLETED, CALLBACK_IGNORED_CANCELLED,
        LOCK_APPLIED_TO_INSTANCE, LOCK_NO_INSTANCE, EVIDENCE_COMPLETE,
        GATE_NO_INSTANCE, GATE_LOCKED, GATE_BUSY, GATE_READY }
    public static final class Entry {
        public final Kind kind;
        public final int pointerId, activeCount, count;
        public final long firstTimeMs, timeMs;
        public final boolean timeValid;
        private Entry(Kind kind,int pointerId,int activeCount,long firstTimeMs,long timeMs,boolean timeValid,int count) {
            this.kind=kind; this.pointerId=pointerId; this.activeCount=activeCount;
            this.firstTimeMs=firstTimeMs; this.timeMs=timeMs; this.timeValid=timeValid; this.count=count;
        }
    }
    public static final int MAX_ENTRIES=32;
    private final ArrayDeque<Entry> entries=new ArrayDeque<>();
    private long lastTime=-1;
    private int discarded;
    public void add(Kind kind,int id,int activeCount,long timeMs) {
        if (kind==null || activeCount<0) throw new IllegalArgumentException("Invalid observation");
        boolean pointer=kind==Kind.DOWN || kind==Kind.POINTER_DOWN || kind==Kind.POINTER_UP || kind==Kind.UP;
        if ((pointer && id<0) || (!pointer && id!=-1)) throw new IllegalArgumentException("Invalid pointer ID");
        boolean valid=timeMs>=0 && timeMs>=lastTime;
        if (valid) lastTime=timeMs;
        Entry last=entries.peekLast();
        // Only consecutive, ordered MOVE events with the same active count may be summarized.
        if (kind==Kind.MOVE && valid && last!=null && last.kind==Kind.MOVE && last.timeValid &&
                last.activeCount==activeCount && last.count<Integer.MAX_VALUE) {
            entries.removeLast();
            entries.addLast(new Entry(kind,id,activeCount,last.firstTimeMs,timeMs,true,last.count+1));
            return;
        }
        if (entries.size()==MAX_ENTRIES) {
            Entry removed=entries.removeFirst();
            discarded=discarded>Integer.MAX_VALUE-removed.count ? Integer.MAX_VALUE : discarded+removed.count;
        }
        entries.addLast(new Entry(kind,id,activeCount,timeMs,timeMs,valid,1));
    }
    public List<Entry> entries() { return new ArrayList<>(entries); }
    public int discarded() { return discarded; }
    public void clear() { entries.clear(); lastTime=-1; discarded=0; }
}
