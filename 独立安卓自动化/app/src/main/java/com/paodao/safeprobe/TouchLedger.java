package com.paodao.safeprobe;

import java.util.HashSet;
import java.util.Set;

/** In-memory observations delivered to our View, not Android system-wide touch state. */
public final class TouchLedger {
    private final Set<Integer> active = new HashSet<>();
    private int down, move, up, cancel, unknown;
    public void down(int id) {
        if (id < 0 || !active.add(id)) { unknown++; return; }
        down++;
    }
    public void move() { move++; }
    public void up(int id) {
        if (!active.remove(id)) { unknown++; return; }
        up++;
    }
    /** A delivered Android ACTION_CANCEL ends this View's entire gesture stream. */
    public void cancel() { cancel++; active.clear(); }
    public int activeCount() { return active.size(); }
    public int downCount() { return down; }
    public int moveCount() { return move; }
    public int upCount() { return up; }
    public int cancelCount() { return cancel; }
    public int unknownCount() { return unknown; }
}
