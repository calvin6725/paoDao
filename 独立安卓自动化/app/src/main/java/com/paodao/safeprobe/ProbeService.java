package com.paodao.safeprobe;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.lang.ref.WeakReference;
import android.view.accessibility.AccessibilityEvent;

/** Fixed diagnostic gestures only. No playback, no cancellation guarantee. */
public final class ProbeService extends AccessibilityService {
    private static ProbeService instance;
    private final DispatchGate gate = new DispatchGate();
    private static final long CALLBACK_TIMEOUT_MS=3000;
    private static final long HOLD_CALLBACK_TIMEOUT_MS=4500;

    @Override protected void onServiceConnected() { instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { gate.lock(); }
    @Override public void onDestroy() { if (instance == this) instance = null; gate.lock(); super.onDestroy(); }
    static boolean available() { return instance != null && !instance.gate.locked(); }
    /** Diagnostic snapshot only: it cannot prove system touch release or predict future dispatch. */
    static ProbeGateSnapshot gateSnapshot() {
        ProbeService service=instance;
        return ProbeGateSnapshot.observe(service==null ? null : service.gate);
    }
    static boolean isBusy() { return instance != null && instance.gate.busy(); }
    static boolean isLocked() { return instance != null && instance.gate.locked(); }
    static void activityPaused() { if (instance != null && instance.gate.busy()) instance.gate.lock(); }
    /** Blocks future dispatches on this service instance; does not cancel an in-flight gesture. */
    static boolean lockFurtherDispatch() {
        if (instance == null) return false;
        instance.gate.lock();
        return true;
    }

    static boolean tapOwnTarget(MainActivity activity, int x, int y) {
        return dispatchOwnTarget(activity, x, y, x, y, 100, false,CALLBACK_TIMEOUT_MS);
    }
    static boolean swipeOwnTarget(MainActivity activity, int x1, int y1, int x2, int y2) {
        return dispatchOwnTarget(activity, x1, y1, x2, y2, 500, true,CALLBACK_TIMEOUT_MS);
    }
    static boolean holdOwnTarget(MainActivity activity, int x, int y) {
        return dispatchOwnTarget(activity, x, y, x, y, 1500, true,HOLD_CALLBACK_TIMEOUT_MS);
    }
    private static boolean dispatchOwnTarget(MainActivity activity, int x1, int y1, int x2, int y2, int duration, boolean swipe,long callbackTimeoutMs) {
        ProbeService service = instance;
        if (service == null || service.gate.busy() || service.gate.locked() || !activity.isProbeVisible()) return false;
        int[] pos = new int[2]; activity.target.getLocationOnScreen(pos);
        int width = activity.target.getWidth(), height = activity.target.getHeight();
        Rect visible = new Rect();
        if (width < 40 || height < 40 || !activity.target.getGlobalVisibleRect(visible)
                || visible.width() != width || visible.height() != height) return false;
        // Leave a 10% margin from all edges; never accept a caller's out-of-target coordinates.
        int left = pos[0] + width / 10, right = pos[0] + width - 1 - width / 10;
        int top = pos[1] + height / 10, bottom = pos[1] + height - 1 - height / 10;
        if (x1 < left || x1 > right || x2 < left || x2 > right ||
                y1 < top || y1 > bottom || y2 < top || y2 > bottom) return false;
        Path path = new Path(); path.moveTo(x1, y1); if (swipe) path.lineTo(x2, y2);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, duration)).build();
        final Object token=service.gate.begin(SystemClock.uptimeMillis(),callbackTimeoutMs);
        if (token==null) return false;
        final Handler handler=new Handler(Looper.getMainLooper());
        final WeakReference<MainActivity> page=new WeakReference<>(activity);
        final Runnable watchdog=() -> {
            if (service.gate.timeout(token)) {
                MainActivity a=page.get(); if (a!=null) a.probeTimeout();
            }
        };
        // If the watchdog cannot be scheduled, lock before submitting any gesture.
        try {
            if (!handler.postDelayed(watchdog,callbackTimeoutMs)) { service.gate.lock(); return false; }
        } catch (RuntimeException error) { service.gate.lock(); return false; }
        try {
            boolean accepted=service.dispatchGesture(gesture,new GestureResultCallback() {
                private void result(boolean completed) {
                    handler.removeCallbacks(watchdog);
                    boolean wasLocked=service.gate.locked();
                    boolean acceptedByGate=service.gate.finish(token,SystemClock.uptimeMillis());
                    boolean lateAfterLock=!acceptedByGate && service.gate.finishAfterLock(token,SystemClock.uptimeMillis());
                    MainActivity a=page.get();
                    if (!acceptedByGate && !wasLocked && service.gate.locked() && a!=null) a.probeTimeout();
                    if (acceptedByGate && !completed) service.gate.lock();
                    if (a!=null && (acceptedByGate || lateAfterLock)) a.probeCallback(completed,true);
                    else if (a!=null) a.probeCallback(completed,false);
                }
                @Override public void onCompleted(GestureDescription g) { result(true); }
                @Override public void onCancelled(GestureDescription g) { result(false); }
            },handler);
            if (!accepted) { handler.removeCallbacks(watchdog); service.gate.lock(); }
            return accepted;
        } catch (RuntimeException error) {
            handler.removeCallbacks(watchdog); service.gate.lock(); return false;
        }
    }
}
