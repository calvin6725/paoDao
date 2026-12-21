package com.paodao.safeprobe;

import java.util.HashSet;
import java.util.Set;

/** In-memory observations delivered to our View, not Android system-wide touch state. */
public final class TouchLedger {
    private final Set<Integer> active = new HashSet<>();
    private int down, move, up, cancel, unknown;
    private Set<Integer> ids(int[] pointers) {
        if (pointers==null || pointers.length==0 || pointers.length>32) return null;
        Set<Integer> result=new HashSet<>();
        for (int p:pointers) if (p<0 || !result.add(p)) return null;
        return result;
    }
    /** DOWN must add exactly one pointer to the previously observed set. */
    public void down(int id,int[] pointers,boolean primary) {
        Set<Integer> reported=ids(pointers); Set<Integer> expected=new HashSet<>(active);
        if (id<0 || reported==null || primary!=active.isEmpty() || !expected.add(id) || !expected.equals(reported)) { unknown++; return; }
        active.add(id); down++;
    }
    /** Android UP events still include the pointer being lifted. */
    public void up(int id,int[] pointers,boolean primary) {
        Set<Integer> reported=ids(pointers);
        if (id<0 || reported==null || !active.contains(id) || primary!=(active.size()==1) || !active.equals(reported)) { unknown++; return; }
        active.remove(id); up++;
    }
    public void move(int[] pointers) {
        Set<Integer> reported=ids(pointers);
        if (active.isEmpty() || reported==null || !active.equals(reported)) { unknown++; return; }
        move++;
    }
    public void invalid() { unknown++; }
    /** A delivered Android ACTION_CANCEL ends this View's entire gesture stream. */
    public void cancel() { cancel++; active.clear(); }
    public int activeCount() { return active.size(); }
    public int downCount() { return down; }
    public int moveCount() { return move; }
    public int upCount() { return up; }
    public int cancelCount() { return cancel; }
    public int unknownCount() { return unknown; }
}
