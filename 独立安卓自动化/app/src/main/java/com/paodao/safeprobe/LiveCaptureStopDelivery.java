package com.paodao.safeprobe;

/** A successful local dispatch is not service acknowledgement or OS resource release. */
final class LiveCaptureStopDelivery {
    private LiveCaptureStopDelivery() { }
    static boolean attempt(Runnable dispatch) {
        if (dispatch==null) return false;
        try { dispatch.run(); return true; }
        catch (RuntimeException ignored) { return false; }
    }
}
