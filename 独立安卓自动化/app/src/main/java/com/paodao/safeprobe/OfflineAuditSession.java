package com.paodao.safeprobe;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** In-memory, user-labeled static-image statistics. Not proof of accuracy or input provenance. */
public final class OfflineAuditSession {
    public enum Record { RECORDED, DUPLICATE, RESET_AND_RECORDED }
    public static final class Config {
        private final String[] fields;
        private final int width,height;
        public Config(String left,String top,String right,String bottom,String threshold,int width,int height) {
            fields=new String[]{left,top,right,bottom,threshold}; this.width=width; this.height=height;
            if (width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2000000) throw new IllegalArgumentException("画面尺寸无效");
            for (String field:fields) if (field==null || field.length()>5) throw new IllegalArgumentException("比较参数无效");
        }
        @Override public boolean equals(Object other) {
            if (!(other instanceof Config)) return false; Config c=(Config)other;
            return width==c.width && height==c.height && Arrays.equals(fields,c.fields);
        }
        @Override public int hashCode() { return 31*(31*Arrays.hashCode(fields)+width)+height; }
    }
    /** Two compact non-security fingerprints; collisions and modified copies cannot be ruled out. */
    public static final class SampleKey {
        private final long a,b;
        private final int width,height;
        private SampleKey(long a,long b,int width,int height) { this.a=a; this.b=b; this.width=width; this.height=height; }
        @Override public boolean equals(Object other) {
            if (!(other instanceof SampleKey)) return false; SampleKey k=(SampleKey)other;
            return a==k.a && b==k.b && width==k.width && height==k.height;
        }
        @Override public int hashCode() { return 31*(31*(31*Long.hashCode(a)+Long.hashCode(b))+width)+height; }
    }
    /** Caller must not modify pixels during this computation; keeps no screenshot copy. */
    public static SampleKey fingerprint(int[] pixels,int width,int height) {
        if (pixels==null || width<1 || height<1 || width>4096 || height>4096 || (long)width*height!=pixels.length || pixels.length>2000000)
            throw new IllegalArgumentException("画面无效");
        long a=0xcbf29ce484222325L,b=0x9e3779b97f4a7c15L;
        for (int pixel:pixels) { a=(a^(pixel & 0xffffffffL))*0x100000001b3L; b=Long.rotateLeft(b ^ (pixel & 0xffffffffL),13)*0xc2b2ae3d27d4eb4fL; }
        return new SampleKey(a,b,width,height);
    }
    private final RecognitionAudit audit=new RecognitionAudit();
    private final Set<SampleKey> samples=new HashSet<>();
    private Config config;
    public int total() { return audit.total(); }
    public int count(RecognitionAudit.Verdict verdict) { return audit.count(verdict); }
    public int countExpected(String expected,RecognitionAudit.Verdict verdict) { return audit.countExpected(expected,verdict); }
    public int totalExpected(String expected) { return audit.totalExpected(expected); }
    public void clear() { audit.clear(); samples.clear(); config=null; }
    /** Template changes must call clear(). A changed comparison configuration resets prior counts. */
    public Record record(Set<String> candidates,String expected,OfflineSceneScanner.State state,String observed,Config current,SampleKey sample) {
        if (current==null || sample==null || current.width!=sample.width || current.height!=sample.height)
            throw new IllegalArgumentException("样本或比较参数无效");
        new RecognitionAudit().record(candidates,expected,state,observed); // validate before mutating existing statistics
        boolean changed=config!=null && !config.equals(current);
        if (!changed && samples.contains(sample)) return Record.DUPLICATE;
        if (!changed && audit.total()>=RecognitionAudit.MAX_RECORDS) throw new IllegalArgumentException("最多记录100张图片，请先清空统计");
        if (changed) { audit.clear(); samples.clear(); }
        config=current; audit.record(candidates,expected,state,observed); samples.add(sample);
        return changed ? Record.RESET_AND_RECORDED : Record.RECORDED;
    }
}
