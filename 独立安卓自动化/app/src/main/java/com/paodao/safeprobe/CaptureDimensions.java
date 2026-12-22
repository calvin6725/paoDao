package com.paodao.safeprobe;

/** Bounded capture dimensions. Scaling changes coordinates and is not device calibration. */
public final class CaptureDimensions {
    public final int width,height;
    private CaptureDimensions(int width,int height) { this.width=width; this.height=height; }
    public static CaptureDimensions fit(int width,int height) {
        if (width<1 || height<1 || width>16384 || height>16384) throw new IllegalArgumentException("采集尺寸无效");
        double scale=Math.min(1.0,Math.min(4096.0/width,Math.min(4096.0/height,Math.sqrt(2000000.0/((long)width*height)))));
        int w=Math.max(1,(int)Math.floor(width*scale)),h=Math.max(1,(int)Math.floor(height*scale));
        if ((long)w*h>2000000 || w>4096 || h>4096) throw new IllegalArgumentException("采集尺寸超限");
        return new CaptureDimensions(w,h);
    }
}
