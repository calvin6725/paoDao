package com.paodao.safeprobe;

/** Converts one validated draft step for the app's own diagnostic target only. */
public final class ProbeActionMapper {
    public static final class Gesture {
        public final boolean swipe;
        public final int x1, y1, x2, y2;
        private Gesture(boolean swipe, int x1, int y1, int x2, int y2) {
            this.swipe=swipe; this.x1=x1; this.y1=y1; this.x2=x2; this.y2=y2;
        }
    }
    private ProbeActionMapper() { }
    private static int coordinate(int percentage, int start, int length) {
        if (percentage < 10 || percentage > 90 || length < 40) throw new IllegalArgumentException("测试坐标须在10至90之间，且测试区足够大");
        if (start < 0 || (long) start + length - 1 > Integer.MAX_VALUE) throw new IllegalArgumentException("测试区范围无效");
        int margin = length / 10;
        int safeLength = length - 2 * margin;
        return start + margin + (int) (((long) (safeLength - 1) * (percentage - 10) + 40) / 80);
    }
    public static Gesture map(CompiledPlan.Action a, int left, int top, int width, int height) {
        if (a == null) throw new IllegalArgumentException("没有动作");
        if (a.kind == CompiledPlan.Kind.WAIT) throw new IllegalArgumentException("等待动作不发送触控");
        boolean swipe = a.kind == CompiledPlan.Kind.SWIPE;
        if (swipe && a.argument(4) != 500) throw new IllegalArgumentException("安全测试只支持500毫秒滑动");
        int x1=coordinate(a.argument(0),left,width), y1=coordinate(a.argument(1),top,height);
        int x2=swipe ? coordinate(a.argument(2),left,width) : x1;
        int y2=swipe ? coordinate(a.argument(3),top,height) : y1;
        return new Gesture(swipe,x1,y1,x2,y2);
    }
}
