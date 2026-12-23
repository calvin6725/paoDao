package com.paodao.safeprobe;

/** Fixed 2x2 spatial color statistics for offline investigation; not a classifier or action permission. */
public final class SceneColorGrid {
    private static final long MAX_SAMPLES=250_000;
    public static final class Grid {
        private final int width,height,left,top,right,bottom,step;
        private final SceneColorDistribution.Histogram[] cells;
        private Grid(int width,int height,int left,int top,int right,int bottom,int step,SceneColorDistribution.Histogram[] cells) {
            this.width=width; this.height=height; this.left=left; this.top=top; this.right=right; this.bottom=bottom; this.step=step; this.cells=cells;
        }
    }
    private SceneColorGrid() { }
    /** Divides [left,right) x [top,bottom) at integer midpoints; sampling restarts at each cell's origin. */
    public static Grid sample(int[] pixels,int width,int height,int left,int top,int right,int bottom,int step) {
        if (pixels==null || width<1 || height<1 || width>4096 || height>4096 || (long)width*height>2_000_000 ||
                pixels.length!=(long)width*height || left<0 || top<0 || right>width || bottom>height ||
                right-left<2 || bottom-top<2 || step<1 || step>32) throw new IllegalArgumentException("颜色网格参数无效");
        int midX=left+(right-left)/2,midY=top+(bottom-top)/2;
        int[] xs={left,midX,right},ys={top,midY,bottom}; long count=0;
        for (int y=0;y<2;y++) for (int x=0;x<2;x++) {
            long cols=((long)xs[x+1]-xs[x]+step-1)/step,rows=((long)ys[y+1]-ys[y]+step-1)/step;
            count+=cols*rows;
        }
        if (count>MAX_SAMPLES) throw new IllegalArgumentException("颜色网格采样量超限");
        SceneColorDistribution.Histogram[] cells=new SceneColorDistribution.Histogram[4];
        for (int y=0;y<2;y++) for (int x=0;x<2;x++)
            cells[y*2+x]=SceneColorDistribution.sample(pixels,width,height,xs[x],ys[y],xs[x+1],ys[y+1],step);
        return new Grid(width,height,left,top,right,bottom,step,cells);
    }
    /** Return four intersections in row-major order; no aggregate score, classification, or decision. */
    public static double[] intersections(Grid first,Grid second) {
        if (first==null || second==null || first.width!=second.width || first.height!=second.height ||
                first.left!=second.left || first.top!=second.top || first.right!=second.right || first.bottom!=second.bottom || first.step!=second.step)
            throw new IllegalArgumentException("颜色网格配置不一致");
        double[] values=new double[4];
        for (int i=0;i<4;i++) values[i]=SceneColorDistribution.intersection(first.cells[i],second.cells[i]);
        return values;
    }
}
