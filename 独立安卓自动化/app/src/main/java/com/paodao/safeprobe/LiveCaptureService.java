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
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.WindowManager;

/** Explicit user consent, time-limited preview. No disk, network, or input actions. */
public final class LiveCaptureService extends Service {
    static final String START="com.paodao.safeprobe.LIVE_START", STOP="com.paodao.safeprobe.LIVE_STOP";
    static final String SESSION="live_session", CONSENT_DATA="live_consent";
    private static final String CHANNEL="live_capture_preview";
    private static final int NOTIFICATION=8042;
    private HandlerThread thread; private Handler worker;
    private MediaProjection projection; private VirtualDisplay display; private ImageReader reader;
    private FrameRecognition recognition; private LiveCaptureDeadline deadlines;
    private long session=-1,frameId,lastProcessed=-1,waitingSince=-1,sessionStartedAt=-1;
    private boolean started,finished; private LiveCaptureSession.Config config;
    private final Runnable timeout=() -> finish("已达到60秒上限，已请求停止采集；请确认系统屏幕共享指示已消失。");
    private final Runnable noFrames=() -> {
        long now=SystemClock.elapsedRealtime();
        String elapsed=waitingSince<0 || now<waitingSince ? "时间未知" : "约"+(now-waitingSince)+"毫秒";
        finish("上次比较完成后（或启动后）"+elapsed+"没有完成新比较，已请求停止采集；请确认系统屏幕共享指示已消失。请结合下方回调和处理耗时诊断；原因尚不确定。");
    };
    private final MediaProjection.Callback projectionCallback=new MediaProjection.Callback() {
        @Override public void onStop() { finish("系统已停止屏幕共享。"); }
        @Override public void onCapturedContentResize(int width,int height) {
            if (config==null) return;
            try {
                CaptureDimensions d=CaptureDimensions.fit(width,height);
                if (d.width!=config.width || d.height!=config.height) finish("屏幕尺寸或方向变化，已停止。请重新准备对应尺寸的模板。");
            } catch (RuntimeException ex) { finish("画面尺寸异常，已停止。"); }
        }
    };
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onCreate() {
        super.onCreate(); thread=new HandlerThread("live-frame-preview"); thread.start(); worker=new Handler(thread.getLooper());
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if (intent!=null && STOP.equals(intent.getAction())) {
            long token=intent.getLongExtra(SESSION,-1);
            if (token==session && started) { LiveCaptureSession.INSTANCE.stop(token,"已请求从通知停止采集；请确认系统屏幕共享指示已消失。",SystemClock.elapsedRealtime()); worker.post(() -> finish("已请求从通知停止采集；请确认系统屏幕共享指示已消失。")); }
            else if (!started) stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (started) {
            if (intent!=null && START.equals(intent.getAction())) {
                long requested=intent.getLongExtra(SESSION,-1);
                LiveCaptureSession.INSTANCE.rejectOverlappingStart(session,requested,SystemClock.elapsedRealtime());
            }
            return START_NOT_STICKY;
        }
        if (intent==null || !START.equals(intent.getAction())) { stopSelf(startId); return START_NOT_STICKY; }
        session=intent.getLongExtra(SESSION,-1); config=LiveCaptureSession.INSTANCE.claim(session);
        if (config==null) { stopSelf(startId); return START_NOT_STICKY; }
        started=true; sessionStartedAt=SystemClock.elapsedRealtime();
        try {
            Intent consent;
            if (Build.VERSION.SDK_INT>=33) consent=intent.getParcelableExtra(CONSENT_DATA,Intent.class);
            else consent=intent.getParcelableExtra(CONSENT_DATA);
            if (consent==null) throw new IllegalArgumentException("missing consent");
            Notification n=notification();
            if (Build.VERSION.SDK_INT>=29) startForeground(NOTIFICATION,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            else startForeground(NOTIFICATION,n);
            final Intent data=consent;
            long elapsed=SystemClock.elapsedRealtime()-sessionStartedAt;
            if (elapsed<0) throw new IllegalStateException("clock moved backwards");
            // Include foreground-service startup in the 60s budget. The handler can still be delayed.
            if (!worker.postDelayed(timeout,Math.max(0,LiveCaptureDeadline.SESSION_MS-elapsed)) ||
                    !worker.post(() -> begin(data))) throw new IllegalStateException("worker stopped");
        } catch (RuntimeException ex) {
            LiveCaptureSession.INSTANCE.stop(session,"无法启动实时采集，检查系统授权与前台服务限制。",SystemClock.elapsedRealtime());
            worker.post(() -> finish("无法启动实时采集。"));
        }
        return START_NOT_STICKY;
    }
    private Notification notification() {
        NotificationManager m=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        m.createNotificationChannel(new NotificationChannel(CHANNEL,"实时屏幕识别诊断",NotificationManager.IMPORTANCE_LOW));
        // PendingIntent identity ignores extras; give each notification its own local data identity.
        Intent stop=new Intent(this,LiveCaptureService.class).setAction(STOP)
                .setData(new Uri.Builder().scheme("paodao-live").authority("stop").appendPath(Long.toString(session)).build())
                .putExtra(SESSION,session);
        PendingIntent action=PendingIntent.getService(this,1,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("正在采集屏幕用于识别诊断")
                .setContentText("约60秒后停止（可能延迟）；只显示结果，不执行操作。注意屏幕隐私。")
                .setOngoing(true).addAction(new Notification.Action.Builder(null,"停止采集",action).build()).build();
    }
    private void begin(Intent consent) {
        if (!LiveCaptureSession.INSTANCE.valid(session)) { finish("会话已取消。"); return; }
        try {
            MediaProjectionManager m=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            projection=m.getMediaProjection(Activity.RESULT_OK,consent);
            if (projection==null) throw new IllegalStateException("no projection");
            projection.registerCallback(projectionCallback,worker);
            DisplayMetrics metrics=new DisplayMetrics(); ((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);
            CaptureDimensions d=CaptureDimensions.fit(metrics.widthPixels,metrics.heightPixels);
            if (d.width!=config.width || d.height!=config.height || metrics.densityDpi<1) {
                finish("当前采集尺寸 "+d.width+"×"+d.height+" 与参考画面 "+config.width+"×"+config.height+" 不同；未识别。请重新准备相同尺寸的参考图。"); return;
            }
            recognition=new FrameRecognition(d.width,d.height,config.candidates,() -> System.nanoTime()/1000000L);
            reader=ImageReader.newInstance(d.width,d.height,PixelFormat.RGBA_8888,2);
            reader.setOnImageAvailableListener(this::frame,worker);
            display=projection.createVirtualDisplay("LiveRecognitionPreview",d.width,d.height,metrics.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,worker);
            if (display==null) throw new IllegalStateException("no display");
            waitingSince=SystemClock.elapsedRealtime(); deadlines=new LiveCaptureDeadline(sessionStartedAt,waitingSince);
            // Startup can run past the queued timeout; never publish a late-started session.
            if (stopIfExpired(deadlines.check(waitingSince))) return;
            if (!worker.postDelayed(noFrames,8000)) throw new IllegalStateException("timer");
            LiveCaptureSession.INSTANCE.update(session,"屏幕共享已启动；等待新画面。",SystemClock.elapsedRealtime());
        } catch (RuntimeException ex) { finish("无法启动实时采集，系统可能拒绝授权或画面不可用。"); }
    }
    private void frame(ImageReader source) {
        if (finished || source!=reader) return;
        Image image=null;
        try {
            if (!LiveCaptureSession.INSTANCE.valid(session)) { finish("采集已取消。"); return; }
            long processingStart=SystemClock.elapsedRealtime();
            if (stopIfExpired(deadlines.check(processingStart))) return;
            LiveCaptureSession.INSTANCE.frameEvent(session,LiveCaptureMetrics.Event.CALLBACK);
            image=source.acquireLatestImage();
            if (image==null) { LiveCaptureSession.INSTANCE.frameEvent(session,LiveCaptureMetrics.Event.EMPTY); return; }
            LiveCaptureSession.INSTANCE.frameEvent(session,LiveCaptureMetrics.Event.ACQUIRED);
            long now=System.nanoTime(), stamp=image.getTimestamp();
            if (stamp<=0 || now<stamp || now-stamp>1000000000L) {
                LiveCaptureSession.INSTANCE.frameEvent(session,LiveCaptureMetrics.Event.BAD_TIMESTAMP); return;
            }
            long ms=now/1000000L;
            if (lastProcessed>=0 && ms-lastProcessed<500) {
                LiveCaptureSession.INSTANCE.frameEvent(session,LiveCaptureMetrics.Event.THROTTLED); return;
            }
            lastProcessed=ms;
            if (image.getWidth()!=config.width || image.getHeight()!=config.height) { finish("画面尺寸已变化，采集已停止。"); return; }
            Image.Plane[] planes=image.getPlanes(); if (planes.length!=1) throw new IllegalStateException("pixel format");
            int[] pixels=CapturePixels.decode(planes[0].getBuffer(),image.getWidth(),image.getHeight(),planes[0].getPixelStride(),planes[0].getRowStride());
            image.close(); image=null;
            FrameRecognition.Result r=recognition.accept(++frameId,stamp/1000000L,pixels,config.width,config.height,false);
            long processingEnd=SystemClock.elapsedRealtime();
            // The worker may have been busy past a timer deadline. Do not publish or refresh a late result.
            if (stopIfExpired(deadlines.completed(processingEnd))) return;
            if (!LiveCaptureSession.INSTANCE.publishCompleted(session,r,stamp/1000000L,processingEnd-processingStart,processingEnd)) {
                finish("采集会话已结束或比较结果无法发布。"); return;
            }
            if (r.state==FrameRecognition.State.CLOCK_FAILED) { finish("采集时钟异常，已停止。"); return; }
            waitingSince=processingEnd;
            worker.removeCallbacks(noFrames);
            if (!worker.postDelayed(noFrames,8000)) {
                finish("无法安排无新比较超时检查，已请求停止采集；请确认系统共享指示已消失。"); return;
            }
        } catch (RuntimeException ex) { finish("读取或比较画面失败，采集已停止。"); }
        finally { if (image!=null) image.close(); }
    }
    private boolean stopIfExpired(LiveCaptureDeadline.Expiry expiry) {
        switch (expiry) {
            case NONE: return false;
            case SESSION: finish("已达到60秒上限，已请求停止采集；请确认系统屏幕共享指示已消失。"); return true;
            case NO_COMPARISON: noFrames.run(); return true;
            default: finish("采集计时异常，已停止。"); return true;
        }
    }
    /** All resources are owned by the worker thread. */
    private void finish(String reason) {
        if (finished) return; finished=true;
        worker.removeCallbacks(timeout); worker.removeCallbacks(noFrames);
        LiveCaptureSession.INSTANCE.stop(session,reason,SystemClock.elapsedRealtime());
        if (reader!=null) { try { reader.setOnImageAvailableListener(null,null); } catch (RuntimeException ignored) { } }
        if (display!=null) { try { display.release(); } catch (RuntimeException ignored) { } display=null; }
        if (reader!=null) { try { reader.close(); } catch (RuntimeException ignored) { } reader=null; }
        if (projection!=null) {
            try { projection.unregisterCallback(projectionCallback); } catch (RuntimeException ignored) { }
            try { projection.stop(); } catch (RuntimeException ignored) { }
            projection=null;
        }
        recognition=null; deadlines=null; config=null;
        try { stopForeground(true); } catch (RuntimeException ignored) { }
        stopSelf();
    }
    @Override public void onTaskRemoved(Intent intent) {
        LiveCaptureSession.INSTANCE.stop(session,"任务已关闭，已请求停止采集；请确认系统屏幕共享指示已消失。",SystemClock.elapsedRealtime());
        worker.post(() -> finish("任务已关闭，已请求停止采集；请确认系统屏幕共享指示已消失。")); super.onTaskRemoved(intent);
    }
    @Override public void onDestroy() {
        LiveCaptureSession.INSTANCE.stop(session,"采集服务正在结束；请确认系统屏幕共享指示已消失。",SystemClock.elapsedRealtime());
        worker.post(() -> {
            finish("采集服务正在结束；请确认系统屏幕共享指示已消失。");
            LiveCaptureSession.INSTANCE.serviceCleanupFinished(session);
            thread.quitSafely();
        }); super.onDestroy();
    }
}
