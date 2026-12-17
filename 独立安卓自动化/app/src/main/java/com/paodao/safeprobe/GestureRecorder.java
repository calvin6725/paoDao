package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.List;

/** Records one pointer on an app-owned surface only; no Android event injection. */
public final class GestureRecorder {
    private final List<String> lines = new ArrayList<>();
    private boolean tracking, invalid;
    private int startX, startY, width, height, maxMovement;
    private long startTime;
    public boolean start(int x, int y, int w, int h, long time) {
        if (tracking || lines.size() >= 100 || time < 0 || !inside(x,y,w,h)) return false;
        tracking=true; invalid=false; startX=x; startY=y; width=w; height=h; startTime=time; maxMovement=0;
        return true;
    }
    public void move(int x, int y, int w, int h) {
        if (!tracking) return;
        if (width != w || height != h || !inside(x,y,w,h)) { invalid=true; return; }
        int dx=Math.abs(percent(x,width)-percent(startX,width));
        int dy=Math.abs(percent(y,height)-percent(startY,height));
        maxMovement=Math.max(maxMovement, Math.max(dx,dy));
    }
    public void invalidate() { if (tracking) invalid=true; }
    public void cancel() { tracking=false; invalid=false; }
    public String end(int x, int y, int w, int h, long time) {
        if (!tracking) return null;
        tracking=false;
        if (invalid || width != w || height != h || time < startTime || !inside(x,y,w,h)) return null;
        long duration=time-startTime;
        if (duration > 3000) return null;
        int x1=percent(startX,width), y1=percent(startY,height), x2=percent(x,width), y2=percent(y,height);
        boolean tap=Math.abs(x1-x2)<=2 && Math.abs(y1-y2)<=2;
        String action;
        if (tap) {
            if (maxMovement > 2 || duration > 1000) return null; // No long-press recording in this version.
            action="TAP " + x1 + " " + y1;
        } else {
            if (duration < 100) return null;
            action="SWIPE " + x1 + " " + y1 + " " + x2 + " " + y2 + " " + duration;
        }
        lines.add(action);
        return action;
    }
    public int size() { return lines.size(); }
    public String draft() { return String.join("\n", lines); }
    private static boolean inside(int x,int y,int w,int h) { return w>=2 && h>=2 && x>=0 && y>=0 && x<w && y<h; }
    private static int percent(int point,int length) { return (int)(((long)point*100 + (length-1)/2)/(length-1)); }
}
