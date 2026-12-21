package com.paodao.safeprobe;

/** Offline rectangular pixel crop. Right/bottom bounds are exclusive. */
public final class ImageCrop {
    public static final int MAX_CROP_PIXELS=200_000;
    public static final class Result {
        public final int width, height;
        public final int[] pixels;
        private Result(int width,int height,int[] pixels) { this.width=width; this.height=height; this.pixels=pixels; }
    }
    private ImageCrop() { }
    private static int coordinate(String value) {
        if (value == null || !value.matches("[0-9]{1,5}")) throw new IllegalArgumentException("裁剪边界必须是非负整数");
        return Integer.parseInt(value);
    }
    /** Caller must not mutate source during copying. */
    public static Result crop(int[] source,int width,int height,String left,String top,String right,String bottom) {
        if (source == null || width < 1 || height < 1 || width > 4096 || height > 4096 ||
                (long)width*height != source.length || source.length > 2_000_000) throw new IllegalArgumentException("画面尺寸无效");
        int l=coordinate(left),t=coordinate(top),r=coordinate(right),b=coordinate(bottom);
        if (l >= r || t >= b || r > width || b > height) throw new IllegalArgumentException("裁剪边界超出图片或面积为空");
        int w=r-l,h=b-t;
        if ((long)w*h > MAX_CROP_PIXELS) throw new IllegalArgumentException("裁剪模板最多20万像素");
        int[] pixels=new int[w*h];
        for (int y=0;y<h;y++) System.arraycopy(source,(t+y)*width+l,pixels,y*w,w);
        return new Result(w,h,pixels);
    }
}
