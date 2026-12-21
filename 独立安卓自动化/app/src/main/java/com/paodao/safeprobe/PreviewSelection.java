package com.paodao.safeprobe;

/** Converts touches on an in-app image preview to an image-pixel rectangle, never device gestures. */
public final class PreviewSelection {
    public static final class Rect {
        public final int left,top,right,bottom;
        private Rect(int left,int top,int right,int bottom) { this.left=left; this.top=top; this.right=right; this.bottom=bottom; }
    }
    private final int iw,ih,vw,vh;
    private final PreviewFit fit;
    private int sx,sy,ex,ey;
    private boolean active;
    public PreviewSelection(int iw,int ih,int vw,int vh) {
        this.iw=iw; this.ih=ih; this.vw=vw; this.vh=vh; fit=PreviewFit.calculate(iw,ih,vw,vh);
    }
    private boolean finite(float x,float y) { return Float.isFinite(x) && Float.isFinite(y); }
    private int pixel(float value,float offset,int length) {
        return Math.max(0,Math.min(length-1,(int)Math.floor((value-offset)/fit.scale)));
    }
    public boolean start(float x,float y) {
        active=false;
        if (!finite(x,y) || x < fit.x || y < fit.y || x >= fit.x+iw*fit.scale || y >= fit.y+ih*fit.scale || x >= vw || y >= vh) return false;
        sx=ex=pixel(x,fit.x,iw); sy=ey=pixel(y,fit.y,ih); active=true; return true;
    }
    public boolean move(float x,float y) {
        if (!active || !finite(x,y)) { active=false; return false; }
        ex=pixel(x,fit.x,iw); ey=pixel(y,fit.y,ih); return true;
    }
    public Rect current() {
        return active ? new Rect(Math.min(sx,ex),Math.min(sy,ey),Math.max(sx,ex)+1,Math.max(sy,ey)+1) : null;
    }
    public Rect end(float x,float y) { if (!move(x,y)) return null; Rect r=current(); active=false; return r; }
    public void cancel() { active=false; }
}
