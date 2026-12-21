package com.paodao.safeprobe;

import java.util.List;

/** Text-only synthetic spawn-to-route comparison; never identifies a screen or dispatches a route. */
public final class OfflineSpawnSelection {
    public enum State { SINGLE_CANDIDATE, UNKNOWN, AMBIGUOUS, INVALID }
    public static final class Entry {
        public final String spawn,route;
        public Entry(String spawn,String route) { this.spawn=spawn; this.route=route; }
    }
    public static final class Result {
        public final State state;
        public final String route;
        private Result(State state,String route) { this.state=state; this.route=route; }
    }
    private OfflineSpawnSelection() { }
    private static boolean valid(String text,int max) {
        if (text==null || text.isEmpty() || text.length()>max || !text.equals(text.trim())) return false;
        for (int i=0;i<text.length();i++) {
            char c=text.charAt(i);
            if (Character.isISOControl(c)) return false;
            if (Character.isHighSurrogate(c)) {
                if (i+1>=text.length() || !Character.isLowSurrogate(text.charAt(++i))) return false;
            } else if (Character.isLowSurrogate(c)) return false;
        }
        return true;
    }
    /** All entries and observed text are fictional inputs. Duplicates are ambiguous even for the same route. */
    public static Result select(List<Entry> entries,String assumedSpawn) {
        if (entries==null || entries.isEmpty() || entries.size()>20 || !valid(assumedSpawn,160))
            return new Result(State.INVALID,null);
        String route=null; int matches=0;
        for (Entry entry:entries) {
            if (entry==null || !valid(entry.spawn,160) || !valid(entry.route,80)) return new Result(State.INVALID,null);
            if (entry.spawn.equals(assumedSpawn)) { route=entry.route; matches++; }
        }
        if (matches==0) return new Result(State.UNKNOWN,null);
        if (matches>1) return new Result(State.AMBIGUOUS,null);
        return new Result(State.SINGLE_CANDIDATE,route);
    }
}
