package com.paodao.safeprobe;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;

/** Limited probe: one finite tap only, no scheduler, no game integration. */
public final class ProbeService extends AccessibilityService {
    private static ProbeService instance;
    private boolean busy;

    @Override protected void onServiceConnected() { instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { busy = false; }
    @Override public void onDestroy() { instance = null; busy = false; super.onDestroy(); }

    static boolean available() { return instance != null; }

    static boolean tapOwnTarget(MainActivity activity, int x, int y) {
        ProbeService service = instance;
        if (service == null || service.busy || !activity.isProbeVisible()) return false;
        int[] pos = new int[2];
        activity.target.getLocationOnScreen(pos);
        if (x < pos[0] || y < pos[1] || x >= pos[0] + activity.target.getWidth()
                || y >= pos[1] + activity.target.getHeight()) return false;
        Path path = new Path(); path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 100)).build();
        service.busy = true;
        boolean accepted = service.dispatchGesture(gesture, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) { service.busy = false; activity.report("系统回调：手势完成；请核对页面计数。"); }
            @Override public void onCancelled(GestureDescription g) { service.busy = false; activity.report("系统回调：手势取消；请人工核对触点状态。"); }
        }, new Handler(Looper.getMainLooper()));
        if (!accepted) service.busy = false;
        return accepted;
    }
}
