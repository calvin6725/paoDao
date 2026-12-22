package com.paodao.safeprobe;

/** One-shot in-process frame handoff. No I/O, screen access, or dispatch. */
public final class CaptureInbox {
    public enum State { IDLE, PENDING, READY, ERROR }
    public static final class Frame {
        public final int width,height; public final int[] pixels;
        Frame(int width,int height,int[] pixels) { this.width=width; this.height=height; this.pixels=pixels; }
    }
    public static final class Status {
        public final State state; public final String message; public final int width,height;
        Status(State state,String message,int width,int height) { this.state=state; this.message=message; this.width=width; this.height=height; }
    }
    static final CaptureInbox INSTANCE=new CaptureInbox();
    private long generation,started,readyAt; private State state=State.IDLE; private String message="尚未采集"; private Frame frame;
    public synchronized long begin(long now) {
        if (now<0 || state==State.PENDING || generation==Long.MAX_VALUE) throw new IllegalArgumentException("采集仍在进行或时间无效");
        generation++; started=now; frame=null; state=State.PENDING; message="等待系统授权并采集"; return generation;
    }
    public synchronized boolean complete(long id,int width,int height,int[] pixels,long now) {
        if (id!=generation || state!=State.PENDING || now<started || now-started>15000 || pixels==null || width<1 || height<1 ||
                width>4096 || height>4096 || (long)width*height!=pixels.length || pixels.length>2000000) return false;
        frame=new Frame(width,height,pixels); readyAt=now; state=State.READY; message="已采集一张画面，仅内存保存60秒"; return true;
    }
    public synchronized void fail(long id,String reason) {
        if (id==generation && state==State.PENDING) { frame=null; state=State.ERROR; message=reason; }
    }
    public synchronized void clear(long id) {
        if (id==generation) { frame=null; state=State.IDLE; message="采集已取消或清除"; }
    }
    public synchronized void expire(long id) {
        if (id==generation && state==State.READY) { frame=null; state=State.IDLE; message="采集画面已过期并清除"; }
    }
    public synchronized Status status(long id,long now) {
        expireIfNeeded(id,now);
        if (id!=generation) return new Status(State.IDLE,"该采集会话已失效",0,0);
        return new Status(state,message,frame==null?0:frame.width,frame==null?0:frame.height);
    }
    public synchronized Frame take(long id,long now) {
        expireIfNeeded(id,now);
        if (id!=generation || state!=State.READY) return null;
        Frame result=frame; frame=null; state=State.IDLE; message="画面已交给本应用诊断页"; return result;
    }
    private void expireIfNeeded(long id,long now) {
        if (id==generation && state==State.READY && (now<readyAt || now-readyAt>=60000)) expire(id);
    }
}
