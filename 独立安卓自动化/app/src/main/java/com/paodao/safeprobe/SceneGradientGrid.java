package com.paodao.safeprobe;

/** Bounded 2x2 unsigned brightness-gradient orientation statistics for static experiments only.
 * No scene classifier, threshold, screen capture, or device input. Caller owns an unchanged pixel array during sampling. */
public final class SceneGradientGrid {
    private static final long MAX_SAMPLES=250_000;
    private static final int BINS=4;
    public static final class Grid {
        private final int width,height,left,top,right,bottom,step;
        private final double[][] bins; private final double[] weights;
        private Grid(int width,int height,int left,int top,int right,int bottom,int step,double[][] bins,double[] weights) {
            this.width=width; this.height=height; this.left=left; this.top=top; this.right=right; this.bottom=bottom; this.step=step;
            this.bins=bins; this.weights=weights;
        }
    }
    public static final class Cell {
        public final boolean available;
        /** NaN if either cell has no observed gradient; not a probability or scene decision. */
        public final double intersection;
        private Cell(boolean available,double intersection) { this.available=available; this.intersection=intersection; }
    }
    private SceneGradientGrid() { }
    private static int luminance(int pixel) {
        if ((pixel>>>24)!=255) throw new IllegalArgumentException("图片含透明像素");
        return ((pixel>>>16)&255)*77+((pixel>>>8)&255)*150+(pixel&255)*29;
    }
    /** Centered differences stay inside each cell; each cell restarts sampling one pixel from its edge. */
    public static Grid sample(int[] pixels,int width,int height,int left,int top,int right,int bottom,int step) {
        if (pixels==null || width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2_000_000 ||
                pixels.length!=(long)width*height || left<0 || top<0 || right>width || bottom>height ||
                right-left<6 || bottom-top<6 || step<1 || step>32) throw new IllegalArgumentException("梯度网格参数无效");
        int[] xs={left,left+(right-left)/2,right},ys={top,top+(bottom-top)/2,bottom}; long count=0;
        for (int y=0;y<2;y++) for (int x=0;x<2;x++) {
            long columns=((long)xs[x+1]-xs[x]-2+step-1)/step,rows=((long)ys[y+1]-ys[y]-2+step-1)/step;
            count+=columns*rows;
        }
        if (count>MAX_SAMPLES) throw new IllegalArgumentException("梯度网格采样量超限");
        double[][] bins=new double[4][BINS]; double[] weights=new double[4];
        for (int row=0;row<2;row++) for (int col=0;col<2;col++) {
            int cell=row*2+col;
            for (int y=ys[row]+1;y<ys[row+1]-1;y+=step) for (int x=xs[col]+1;x<xs[col+1]-1;x+=step) {
                int i=y*width+x; luminance(pixels[i]);
                int dx=luminance(pixels[i+1])-luminance(pixels[i-1]);
                int dy=luminance(pixels[i+width])-luminance(pixels[i-width]);
                if (dx==0 && dy==0) continue;
                // Canonicalize direction modulo 180 degrees, then use integer comparisons at
                // the 45-degree boundaries so reversing contrast cannot shift bins by rounding.
                if (dy<0 || (dy==0 && dx<0)) { dx=-dx; dy=-dy; }
                int bin=dx>0 ? (dy<dx ? 0 : 1) : dx==0 ? 2 : (dy>-dx ? 2 : 3);
                double magnitude=Math.hypot(dx,dy); bins[cell][bin]+=magnitude; weights[cell]+=magnitude;
            }
        }
        return new Grid(width,height,left,top,right,bottom,step,bins,weights);
    }
    /** Four independent intersections, row-major; no aggregate or location decision. */
    public static Cell[] intersections(Grid a,Grid b) {
        if (a==null || b==null || a.width!=b.width || a.height!=b.height || a.left!=b.left || a.top!=b.top ||
                a.right!=b.right || a.bottom!=b.bottom || a.step!=b.step) throw new IllegalArgumentException("梯度网格配置不一致");
        Cell[] result=new Cell[4];
        for (int c=0;c<4;c++) {
            if (a.weights[c]==0 || b.weights[c]==0) { result[c]=new Cell(false,Double.NaN); continue; }
            double score=0;
            for (int i=0;i<BINS;i++) score+=Math.min(a.bins[c][i]/a.weights[c],b.bins[c][i]/b.weights[c]);
            result[c]=new Cell(true,Math.max(0,Math.min(1,score)));
        }
        return result;
    }
}
