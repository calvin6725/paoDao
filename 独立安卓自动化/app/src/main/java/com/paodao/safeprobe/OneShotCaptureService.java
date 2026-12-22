package com.paodao.safeprobe;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;

/** Explicitly authorized one-shot capture. Never dispatches input or persists/exports the frame. */
public final class OneShotCaptureService extends Service {
    static final String ACTION_START="com.paodao.safeprobe.CAPTURE_ONCE", ACTION_CANCEL="com.paodao.safeprobe.CANCEL_CAPTURE";
    static final String EXTRA_DATA="consent_data", EXTRA_SESSION="session";
    private static final String CHANNEL="one_shot_capture";
    private static final int NOTIFICATION=8041;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaProjection projection; private VirtualDisplay display; private ImageReader reader;
    private long session=-1; private int density; private boolean finished,armed,running;
    private final Runnable arm=() -> { if (!finished && running) armed=true; };
    private final Runnable timeout=() -> finish("采集超时或没有新画面，请重新授权后再试。",null);
    private final MediaProjection.Callback projectionCallback=new MediaProjection.Callback() {
        @Override public void onStop() { finish("系统已停止屏幕共享；未保留新画面。",null); }
        @Override public void onCapturedContentResize(int width,int height) {
            if (finished || display==null) return;
            try { resize(width,height); }
            catch (RuntimeException error) { finish("画面尺寸变化无法处理，已停止采集。",null); }
        }
    };
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if (intent!=null && ACTION_CANCEL.equals(intent.getAction())) { finish("用户取消采集。",null); return START_NOT_STICKY; }
        if (intent==null || !ACTION_START.equals(intent.getAction()) || running || finished) {
            if (intent!=null) CaptureInbox.INSTANCE.fail(intent.getLongExtra(EXTRA_SESSION,-1),"已有采集任务或请求无效。");
            if (!running) stopSelf(); return START_NOT_STICKY;
        }
        session=intent.getLongExtra(EXTRA_SESSION,-1);
        if (CaptureInbox.INSTANCE.status(session,SystemClock.elapsedRealtime()).state!=CaptureInbox.State.PENDING) { stopSelf(); return START_NOT_STICKY; }
        try {
            Intent consent;
            if (Build.VERSION.SDK_INT>=33) consent=intent.getParcelableExtra(EXTRA_DATA,Intent.class);
            else consent=intent.getParcelableExtra(EXTRA_DATA);
            if (consent==null) throw new IllegalArgumentException("系统授权数据缺失");
            Notification notification=notification();
            if (Build.VERSION.SDK_INT>=29) startForeground(NOTIFICATION,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(NOTIFICATION,notification);
            MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            projection=manager.getMediaProjection(Activity.RESULT_OK,consent);
            if (projection==null) throw new IllegalStateException("系统未授予屏幕采集");
            projection.registerCallback(projectionCallback,handler);
            DisplayMetrics metrics=new DisplayMetrics();
            ((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);
            density=metrics.densityDpi; if (density<1) throw new IllegalArgumentException("屏幕密度无效");
            CaptureDimensions dims=CaptureDimensions.fit(metrics.widthPixels,metrics.heightPixels);
            reader=createReader(dims.width,dims.height);
            display=projection.createVirtualDisplay("OneShotPreview",dims.width,dims.height,density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
            if (display==null) throw new IllegalStateException("无法创建采集画面");
            running=true;
            if (!handler.postDelayed(arm,8000) || !handler.postDelayed(timeout,12000)) throw new IllegalStateException("无法调度采集");
        } catch (RuntimeException error) { finish("无法启动采集，请检查系统授权或前台服务限制。",null); }
        return START_NOT_STICKY;
    }
    private Notification notification() {
        NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"单次屏幕采集",NotificationManager.IMPORTANCE_LOW));
        Intent cancel=new Intent(this,OneShotCaptureService.class).setAction(ACTION_CANCEL);
        PendingIntent action=PendingIntent.getService(this,0,cancel,PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("正在准备单次屏幕采集")
                .setContentText("屏幕共享已启动，约8秒后保留一帧并停止；请勿显示隐私。")
                .setOngoing(true).addAction(new Notification.Action.Builder(null,"取消采集",action).build()).build();
    }
    private ImageReader createReader(int width,int height) {
        ImageReader next=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
        next.setOnImageAvailableListener(this::onFrame,handler); return next;
    }
    private void resize(int width,int height) {
        CaptureDimensions d=CaptureDimensions.fit(width,height);
        if (reader!=null && reader.getWidth()==d.width && reader.getHeight()==d.height) return;
        ImageReader replacement=createReader(d.width,d.height);
        try { display.resize(d.width,d.height,density); display.setSurface(replacement.getSurface()); }
        catch (RuntimeException error) { replacement.close(); throw error; }
        ImageReader old=reader; reader=replacement; if (old!=null) old.close();
    }
    private void onFrame(ImageReader source) {
        if (finished || source!=reader) return;
        Image image=null;
        try {
            image=source.acquireLatestImage();
            if (image==null || !armed) return;
            // MediaProjection image timestamp must be comparable to the monotonic clock;
            // stale or unknown timebases are rejected rather than assumed fresh.
            long timestamp=image.getTimestamp(),now=System.nanoTime();
            if (timestamp<=0 || now<timestamp || now-timestamp>1000000000L) return;
            Image.Plane[] planes=image.getPlanes();
            if (planes.length!=1) throw new IllegalArgumentException("不支持的画面格式");
            int w=image.getWidth(),h=image.getHeight();
            int[] pixels=CapturePixels.decode(planes[0].getBuffer(),w,h,planes[0].getPixelStride(),planes[0].getRowStride());
            image.close(); image=null;
            if (!CaptureInbox.INSTANCE.complete(session,w,h,pixels,SystemClock.elapsedRealtime()))
                throw new IllegalStateException("采集已失效或超时");
            final long completed=session;
            if (!handler.postDelayed(() -> CaptureInbox.INSTANCE.expire(completed),60000)) {
                CaptureInbox.INSTANCE.clear(completed); throw new IllegalStateException("无法安排画面清除");
            }
            finish(null,pixels);
        } catch (RuntimeException error) { finish("读取采集画面失败，已停止。",null); }
        finally { if (image!=null) image.close(); }
    }
    /** Main-thread only. A non-null frame means the inbox already owns the successful result. */
    private void finish(String error,int[] frame) {
        if (finished) return;
        finished=true; running=false; handler.removeCallbacks(arm); handler.removeCallbacks(timeout);
        if (frame==null) CaptureInbox.INSTANCE.fail(session,error==null ? "采集已停止。" : error);
        if (display!=null) { try { display.release(); } catch (RuntimeException ignored) { } display=null; }
        if (reader!=null) { try { reader.close(); } catch (RuntimeException ignored) { } reader=null; }
        if (projection!=null) {
            try { projection.unregisterCallback(projectionCallback); } catch (RuntimeException ignored) { }
            try { projection.stop(); } catch (RuntimeException ignored) { }
            projection=null;
        }
        try { stopForeground(true); } catch (RuntimeException ignored) { }
        stopSelf();
    }
    @Override public void onTaskRemoved(Intent rootIntent) { CaptureInbox.INSTANCE.clear(session); finish("页面已关闭，采集已取消。",null); super.onTaskRemoved(rootIntent); }
    @Override public void onDestroy() { finish("采集服务已结束。",null); super.onDestroy(); }
}
