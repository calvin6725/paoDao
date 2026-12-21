package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.List;

/** Records one pointer on an app-owned surface only; no Android event injection. */
public final class GestureRecorder {
    private static final int MAX_SAMPLES=256;
    private final List<String> lines = new ArrayList<>();
    private final List<int[]> samples = new ArrayList<>();
    private boolean tracking, invalid;
    private int startX, startY, width, height, maxMovement;
    private long startTime, lastTime;
    public boolean start(int x, int y, int w, int h, long time) {
        if (tracking || lines.size() >= 100 || time < 0 || !inside(x,y,w,h)) return false;
        tracking=true; invalid=false; startX=x; startY=y; width=w; height=h; startTime=time; lastTime=time; maxMovement=0; samples.clear();
        return true;
    }
    /** Call for historical and current samples, in event-time order. */
    public void move(int x, int y, int w, int h, long time) {
        if (!tracking) return;
        if (width != w || height != h || time < lastTime || !inside(x,y,w,h)) { invalid=true; return; }
        lastTime=time;
        int px=percent(x,width), py=percent(y,height);
        int dx=Math.abs(px-percent(startX,width)), dy=Math.abs(py-percent(startY,height));
        maxMovement=Math.max(maxMovement, Math.max(dx,dy));
        if (!samples.isEmpty()) {
            int[] previous=samples.get(samples.size()-1);
            if (previous[0]==px && previous[1]==py) return;
        }
        if (samples.size()>=MAX_SAMPLES) { invalid=true; return; }
        samples.add(new int[]{px,py});
    }
    public void invalidate() { if (tracking) invalid=true; }
    /** Reject an invalid event; an invalid final event also ends this attempted recording. */
    public void rejectEvent(boolean finalEvent) { invalidate(); if (finalEvent) cancel(); }
    public void cancel() { tracking=false; invalid=false; samples.clear(); }
    public String end(int x, int y, int w, int h, long time) {
        if (!tracking) return null;
        tracking=false;
        if (invalid || width != w || height != h || time < lastTime || !inside(x,y,w,h)) { samples.clear(); return null; }
        long duration=time-startTime;
        if (duration > 3000) { samples.clear(); return null; }
        int x1=percent(startX,width), y1=percent(startY,height), x2=percent(x,width), y2=percent(y,height);
        boolean tap=Math.abs(x1-x2)<=2 && Math.abs(y1-y2)<=2;
        String action;
        if (tap) {
            if (maxMovement > 2 || duration > 1000) { samples.clear(); return null; }
            action="TAP " + x1 + " " + y1;
        } else {
            if (duration < 100 || !approximatelyStraight(x1,y1,x2,y2)) { samples.clear(); return null; }
            action="SWIPE " + x1 + " " + y1 + " " + x2 + " " + y2 + " " + duration;
        }
        samples.clear(); lines.add(action);
        return action;
    }
    /** Reject movement over three percentage points from the straight segment or substantial backtracking. */
    private boolean approximatelyStraight(int x1,int y1,int x2,int y2) {
        long dx=x2-x1, dy=y2-y1, lengthSquared=dx*dx+dy*dy, lastProjection=0;
        if (lengthSquared==0) return false;
        for (int[] p:samples) {
            long x=p[0]-x1, y=p[1]-y1, projection=x*dx+y*dy;
            long cross=x*dy-y*dx;
            if (cross*cross>9*lengthSquared) return false;
            if (projection<0 && x*x+y*y>9) return false;
            long ex=p[0]-x2, ey=p[1]-y2;
            if (projection>lengthSquared && ex*ex+ey*ey>9) return false;
            if (projection<lastProjection && (lastProjection-projection)*(lastProjection-projection)>4*lengthSquared) return false;
            lastProjection=Math.max(lastProjection,projection);
        }
        return true;
    }
    public int size() { return lines.size(); }
    public String draft() { return String.join("\n", lines); }
    private static boolean inside(int x,int y,int w,int h) { return w>=2 && h>=2 && x>=0 && y>=0 && x<w && y<h; }
    private static int percent(int point,int length) { return (int)(((long)point*100 + (length-1)/2)/(length-1)); }
}
