package com.paodao.safeprobe;

/** Bounded color-distribution statistics for offline investigation only.
 * Ignores spatial arrangement; no classification, thresholds, capture, or input. */
public final class SceneColorDistribution {
    private static final int MAX_SAMPLES=250_000, BINS=64;
    public static final class Histogram {
        private final int[] bins;
        public final int samples;
        private Histogram(int[] bins,int samples) { this.bins=bins; this.samples=samples; }
    }
    private SceneColorDistribution() { }
    /** Sample every step pixels from [left,right) x [top,bottom), anchoring at left/top. */
    public static Histogram sample(int[] pixels,int width,int height,int left,int top,int right,int bottom,int step) {
        if (pixels==null || width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2_000_000L ||
                pixels.length!=(long)width*height || left<0 || top<0 || right>width || bottom>height ||
                right<=left || bottom<=top || step<1 || step>32) throw new IllegalArgumentException("颜色统计图片、区域或步长无效");
        long cols=((long)right-left+step-1)/step,rows=((long)bottom-top+step-1)/step;
        if (cols*rows>MAX_SAMPLES) throw new IllegalArgumentException("颜色统计采样量超限");
        int[] bins=new int[BINS]; int count=0;
        for (int y=top;y<bottom;y+=step) for (int x=left;x<right;x+=step) {
            int pixel=pixels[y*width+x];
            if ((pixel>>>24)!=255) throw new IllegalArgumentException("图片含透明像素");
            int r=(pixel>>>22)&3,g=(pixel>>>14)&3,b=(pixel>>>6)&3;
            bins[(r<<4)|(g<<2)|b]++; count++;
        }
        return new Histogram(bins,count);
    }
    /** Histogram intersection in [0,1]; no meaning as probability or location identity. */
    public static double intersection(Histogram first,Histogram second) {
        if (first==null || second==null) throw new IllegalArgumentException("颜色统计缺失");
        double sum=0;
        for (int i=0;i<BINS;i++) sum+=Math.min((double)first.bins[i]/first.samples,(double)second.bins[i]/second.samples);
        return Math.max(0,Math.min(1,sum));
    }
}
