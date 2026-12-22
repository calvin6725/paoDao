package com.paodao.safeprobe;

import java.nio.ByteBuffer;

/** Copy RGBA_8888 plane pixels into opaque ARGB, respecting byte-buffer offset and row padding. */
public final class CapturePixels {
    private CapturePixels() { }
    public static int[] decode(ByteBuffer input,int width,int height,int pixelStride,int rowStride) {
        if (input==null || width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2000000 ||
                pixelStride<4 || rowStride<1 || (long)(width-1)*pixelStride+4>rowStride)
            throw new IllegalArgumentException("屏幕采集数据无效");
        ByteBuffer b=input.duplicate(); long start=b.position();
        long end=start+(long)(height-1)*rowStride+(long)(width-1)*pixelStride+4;
        if (end>b.limit()) throw new IllegalArgumentException("屏幕采集数据不完整");
        int[] pixels=new int[width*height];
        for (int y=0;y<height;y++) for (int x=0;x<width;x++) {
            int offset=(int)(start+(long)y*rowStride+(long)x*pixelStride);
            pixels[y*width+x]=0xff000000 | ((b.get(offset)&255)<<16) | ((b.get(offset+1)&255)<<8) | (b.get(offset+2)&255);
        }
        return pixels;
    }
}
