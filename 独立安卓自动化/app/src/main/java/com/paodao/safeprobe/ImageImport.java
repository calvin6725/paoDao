package com.paodao.safeprobe;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Bounded image byte input and privacy-safe failure descriptions; no URI, file system or network access. */
public final class ImageImport {
    public enum Reason { NO_STREAM, EMPTY, TOO_LARGE, STALLED, INTERRUPTED, FORMAT, DIMENSIONS, DECODE, TRANSPARENT }
    public static final class Failure extends IOException {
        private static final long serialVersionUID=1L;
        public final Reason reason;
        public Failure(Reason reason) { super("image import failed"); if (reason==null) throw new IllegalArgumentException("reason"); this.reason=reason; }
    }
    private ImageImport() { }
    /** Does not close input; ownership and lifecycle remain with the caller. */
    public static byte[] readBounded(InputStream input,int limit) throws IOException {
        if (input==null) throw new Failure(Reason.NO_STREAM);
        if (limit<1 || limit>8*1024*1024) throw new IllegalArgumentException("invalid image limit");
        ByteArrayOutputStream output=new ByteArrayOutputStream(); byte[] block=new byte[8192]; int emptyReads=0;
        while (true) {
            if (Thread.currentThread().isInterrupted()) throw new Failure(Reason.INTERRUPTED);
            int n=input.read(block);
            if (Thread.currentThread().isInterrupted()) throw new Failure(Reason.INTERRUPTED);
            if (n==-1) break;
            if (n==0) { if (++emptyReads>=3) throw new Failure(Reason.STALLED); continue; }
            if (n<0 || n>block.length) throw new IOException("invalid stream");
            emptyReads=0;
            if (n>limit-output.size()) throw new Failure(Reason.TOO_LARGE);
            output.write(block,0,n);
        }
        if (output.size()==0) throw new Failure(Reason.EMPTY);
        return output.toByteArray();
    }
    /** Never returns provider text, path, URI, filename, or exception message. */
    public static String message(Throwable error) {
        if (error instanceof SecurityException) return "系统未允许读取所选图片，请重新选择并检查文件访问权限。";
        if (error instanceof Failure) {
            switch (((Failure)error).reason) {
                case NO_STREAM: return "系统文件提供方没有返回图片数据，请尝试选择设备本地图片。";
                case EMPTY: return "所选文件没有图片数据，请检查文件是否完整。";
                case TOO_LARGE: return "图片文件超过8 MiB，请选择更小的原图或副本。";
                case STALLED: return "文件提供方连续返回空数据，读取未完成；请尝试选择设备本地图片。";
                case INTERRUPTED: return "图片读取被中断，请重新选择。";
                case FORMAT: return "无法识别图片格式或文件不完整，请检查图片是否能正常打开。";
                case DIMENSIONS: return "图片像素尺寸无效或超过限制（最长边4096、总计200万像素）。";
                case DECODE: return "系统未能解码完整图片，请尝试另一张本地图片。";
                case TRANSPARENT: return "图片包含透明像素，请选择不透明图片。";
                default: return "图片读取失败。";
            }
        }
        if (error instanceof IOException) return "文件提供方读取失败，请检查本地文件是否完整并重试。";
        return "系统图片读取或解码异常，请尝试另一张本地图片。";
    }
}
