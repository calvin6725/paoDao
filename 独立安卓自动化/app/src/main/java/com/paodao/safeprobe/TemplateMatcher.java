package com.paodao.safeprobe;

/** Pure offline matcher over supplied opaque RGB pixels. Caller must not mutate arrays during comparison. No screen capture or input. */
public final class TemplateMatcher {
    public enum Status { MATCH, NO_MATCH, AMBIGUOUS, STALE, TOO_EXPENSIVE }
    public static final class Result {
        public final Status status;
        public final int x, y, score;
        private Result(Status status, int x, int y, int score) {
            this.status=status; this.x=x; this.y=y; this.score=score;
        }
    }
    private static final long MAX_WORK = 5_000_000L;
    private static final long MAX_PIXELS = 2_000_000L;
    private TemplateMatcher() { }
    private static Result rejected(Status status) { return new Result(status,-1,-1,-1); }
    private static void image(int[] pixels, int width, int height) {
        if (pixels == null || width < 1 || height < 1 || width > 4096 || height > 4096 ||
                (long) width * height > MAX_PIXELS || pixels.length != (long) width * height)
            throw new IllegalArgumentException("Invalid image dimensions");
    }
    /** ROI is [left,right) × [top,bottom); times must use the same monotonic clock. */
    public static Result find(int[] frame, int fw, int fh, int[] template, int tw, int th,
                              int left, int top, int right, int bottom,
                              long capturedAt, long now, long maxAgeMs, int threshold, int margin) {
        image(frame,fw,fh); image(template,tw,th);
        if (left < 0 || top < 0 || right > fw || bottom > fh || left >= right || top >= bottom ||
                tw > right-left || th > bottom-top || threshold < 0 || threshold > 10000 ||
                margin < 0 || margin > 10000 || maxAgeMs < 1 || maxAgeMs > 5000 || capturedAt < 0 || now < 0)
            throw new IllegalArgumentException("Invalid region, threshold or clock");
        if (now < capturedAt || now-capturedAt > maxAgeMs) return rejected(Status.STALE);
        long candidates = (long)(right-left-tw+1) * (bottom-top-th+1);
        long pixels = (long)tw*th;
        if (candidates > MAX_WORK / pixels) return rejected(Status.TOO_EXPENSIVE);
        // Reject transparent templates rather than silently treating transparent pixels as black.
        for (int p : template) if ((p >>> 24) != 255) throw new IllegalArgumentException("Template must be opaque");
        int best=-1, second=-1, bestX=-1, bestY=-1;
        long maximum=pixels*765L;
        for (int y=top; y<=bottom-th; y++) for (int x=left; x<=right-tw; x++) {
            long diff=0;
            for (int j=0; j<th; j++) for (int i=0; i<tw; i++) {
                int a=frame[(y+j)*fw+x+i], b=template[j*tw+i];
                if ((a >>> 24) != 255) throw new IllegalArgumentException("Frame must be opaque in ROI");
                diff += Math.abs(((a>>16)&255)-((b>>16)&255));
                diff += Math.abs(((a>>8)&255)-((b>>8)&255));
                diff += Math.abs((a&255)-(b&255));
            }
            int score=(int)((maximum-diff)*10000L/maximum);
            if (score > best) { second=best; best=score; bestX=x; bestY=y; }
            else if (score > second) second=score;
        }
        if (best < threshold) return rejected(Status.NO_MATCH);
        // Nearby positions are deliberately not suppressed; ambiguity always fails closed.
        if (second >= 0 && best-second <= margin) return rejected(Status.AMBIGUOUS);
        return new Result(Status.MATCH,bestX,bestY,best);
    }
}
