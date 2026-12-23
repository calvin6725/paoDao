package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Consent and status only; recognition and capture do not dispatch gestures. */
public final class LiveCaptureActivity extends Activity {
    private static final int CONSENT=703;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private long session=-1; private TextView status,history,diagnostics; private boolean requesting,started;
    private final Runnable refresh=new Runnable() { @Override public void run() {
        if (status!=null) {
            LiveCaptureSession.Status s=LiveCaptureSession.INSTANCE.status(session);
            status.setText(LiveCaptureSession.captureStatusText(s,SystemClock.elapsedRealtime()));
            if (history!=null) history.setText(LiveCaptureSession.historyText(s,SystemClock.elapsedRealtime()));
            if (diagnostics!=null) diagnostics.setText(LiveCaptureSession.lastComparisonText(s,SystemClock.elapsedRealtime())+"\n"+LiveCaptureMetrics.text(s.metrics));
            handler.postDelayed(this,500);
        }
    }};
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        session=state==null ? getIntent().getLongExtra("live_session",-1) : state.getLong("live_session",-1);
        requesting=state!=null && state.getBoolean("requesting",false);
        started=state!=null && state.getBoolean("started",false);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView info=new TextView(this); info.setText("实时采集诊断：只显示候选文字，不控制游戏。授权后立即共享，约60秒后自动停止（可能延迟）。请先遮挡密码和通知；系统指示或本页可停止。通知被关闭时，停止通知可能不可见。切换到安全测试画面后再返回查看；尺寸变化会停止，受保护画面可能黑屏。结果不是操作许可。"); root.addView(info);
        Button start=new Button(this); start.setText("请求系统授权并开始实时识别"); root.addView(start);
        Button stop=new Button(this); stop.setText("停止实时采集"); root.addView(stop);
        Button testScreen=new Button(this); testScreen.setText("打开本应用安全测试画面"); root.addView(testScreen);
        testScreen.setOnClickListener(v -> startActivity(new Intent(this,CaptureTestActivity.class)));
        status=new TextView(this); root.addView(status);
        history=new TextView(this); root.addView(history);
        diagnostics=new TextView(this); root.addView(diagnostics);
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll);
        start.setOnClickListener(v -> {
            if (requesting || started || !LiveCaptureSession.INSTANCE.valid(session)) { status.setText("会话不可用，请返回图片诊断重新准备。"); return; }
            new AlertDialog.Builder(this).setTitle("确认共享屏幕")
                    .setMessage("系统授权后会立即共享所选屏幕，约60秒后停止（可能延迟）。只在内存中比较画面，不自动保存或上传；可能包含隐私。请先在安全测试页面验证。")
                    .setNegativeButton("取消",null).setPositiveButton("打开系统授权",(d,w) -> {
                        try { requesting=true; MediaProjectionManager m=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE); startActivityForResult(m.createScreenCaptureIntent(),CONSENT); }
                        catch (RuntimeException ex) { requesting=false; stop("无法打开系统授权。" ); }
                    }).show();
        });
        stop.setOnClickListener(v -> stop("已请求停止。请确认系统屏幕共享指示已消失。"));
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data); if (request!=CONSENT) return; requesting=false;
        if (result!=RESULT_OK || data==null || !LiveCaptureSession.INSTANCE.valid(session)) { stop("未获得授权或会话已结束，没有采集。"); return; }
        try {
            Intent service=new Intent(this,LiveCaptureService.class).setAction(LiveCaptureService.START)
                    .putExtra(LiveCaptureService.SESSION,session).putExtra(LiveCaptureService.CONSENT_DATA,data);
            LiveCaptureSession.INSTANCE.update(session,"正在启动共享；请切换到安全测试画面。",SystemClock.elapsedRealtime());
            startForegroundService(service); started=true;
        } catch (RuntimeException ex) { stop("系统拒绝启动采集。"); }
    }
    private void stop(String message) {
        LiveCaptureSession.INSTANCE.stop(session,message,SystemClock.elapsedRealtime());
        // A stale page must not stop a newer session sharing the same service class.
        // Invalidate this token first; the service independently checks the token before cleanup.
        if (started) {
            boolean submitted=LiveCaptureStopDelivery.attempt(() -> {
                Intent request=new Intent(this,LiveCaptureService.class).setAction(LiveCaptureService.STOP)
                        .putExtra(LiveCaptureService.SESSION,session);
                startForegroundService(request);
            });
            if (submitted) {
                // Submission only: neither service receipt nor system resource release is confirmed.
                started=false;
                message="已提交停止请求，但服务接收和共享结束尚未确认；请检查系统屏幕共享指示。";
            } else {
                // Preserve started so a later tap or page close can retry; the token is already invalid.
                message="停止请求未能提交；可再次点击停止，如仍失败请使用系统屏幕共享停止控件，并确认共享指示已消失。";
            }
            LiveCaptureSession.INSTANCE.annotateStopped(session,message,SystemClock.elapsedRealtime());
        }
        if (status!=null) status.setText(message);
        LiveCaptureSession.Status s=LiveCaptureSession.INSTANCE.status(session);
        if (history!=null) history.setText(LiveCaptureSession.historyText(s,SystemClock.elapsedRealtime()));
        if (diagnostics!=null) diagnostics.setText(LiveCaptureSession.lastComparisonText(s,SystemClock.elapsedRealtime())+"\n"+LiveCaptureMetrics.text(s.metrics));
    }
    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(refresh); handler.post(refresh); }
    @Override protected void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    @Override protected void onSaveInstanceState(Bundle out) { out.putLong("live_session",session); out.putBoolean("requesting",requesting); out.putBoolean("started",started); super.onSaveInstanceState(out); }
    @Override protected void onDestroy() {
        handler.removeCallbacks(refresh);
        if (isFinishing()) { stop("页面已关闭，已请求停止采集；请确认系统屏幕共享指示已消失。"); LiveCaptureSession.INSTANCE.clearHistory(session); }
        super.onDestroy();
    }
}
