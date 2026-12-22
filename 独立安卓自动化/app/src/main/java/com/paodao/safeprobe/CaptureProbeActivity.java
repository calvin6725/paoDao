package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** User-directed capture consent and explicit handoff to manual image diagnostics. */
public final class CaptureProbeActivity extends Activity {
    private static final int CONSENT=702;
    private long session=-1;
    private boolean handedBack;
    private TextView status;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state!=null) session=state.getLong("session",-1);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView warning=new TextView(this);
        warning.setText("单次屏幕采集诊断：必须每次亲自同意系统屏幕共享。授权后立即启动屏幕共享，约8秒后只保留一帧，其余帧丢弃；最多等待12秒并自动停止；仅限本机内存，不联网、不自动保存、不触控游戏。所选屏幕可能包含密码、通知和其他隐私，请先关闭或遮挡。受保护内容可能为空白。不同尺寸可能缩放；不是实时识别或操作许可。请先在安全页面验证。"); root.addView(warning);
        Button start=button(root,"请求系统授权并准备单次采集");
        Button testScreen=button(root,"打开本应用安全测试画面");
        testScreen.setOnClickListener(v -> startActivity(new Intent(this,CaptureTestActivity.class)));
        Button cancel=button(root,"取消采集并清除画面");
        Button refresh=button(root,"查看采集状态");
        Button diagnose=button(root,"把已采集画面送到图片诊断（手动）");
        status=new TextView(this); root.addView(status); setContentView(root);
        start.setOnClickListener(v -> {
            if (CaptureInbox.INSTANCE.status(session,SystemClock.elapsedRealtime()).state==CaptureInbox.State.PENDING) { status.setText("已有采集任务，请等待或取消。"); return; }
            new AlertDialog.Builder(this).setTitle("确认单次屏幕采集")
                    .setMessage("继续会清除上次未使用的采集画面，然后显示系统授权。授权后立即启动屏幕共享，约8秒后保留一帧，其余帧丢弃；画面可能包含隐私；采集页缓存最多保留60秒；如手动送入图片诊断，将保留在诊断页内存直到页面销毁。期间可通过系统共享指示或本页取消。通知权限关闭时取消通知可能不可见。继续吗？")
                    .setNegativeButton("取消",null).setPositiveButton("打开系统授权",(d,w) -> {
                        CaptureInbox.INSTANCE.clear(session); session=-1;
                        try {
                            MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
                            startActivityForResult(manager.createScreenCaptureIntent(),CONSENT);
                        } catch (RuntimeException error) { status.setText("无法打开系统屏幕采集授权。"); }
                    }).show();
        });
        cancel.setOnClickListener(v -> {
            CaptureInbox.INSTANCE.clear(session); stopService(new Intent(this,OneShotCaptureService.class));
            status.setText("已请求取消并清除本次画面；请同时确认系统共享指示已消失。");
        });
        refresh.setOnClickListener(v -> showStatus());
        diagnose.setOnClickListener(v -> {
            CaptureInbox.Status current=CaptureInbox.INSTANCE.status(session,SystemClock.elapsedRealtime());
            if (current.state!=CaptureInbox.State.READY) { status.setText("没有可用画面；"+current.message); return; }
            if (getIntent().getBooleanExtra("return_capture",false)) {
                handedBack=true; setResult(RESULT_OK,new Intent().putExtra("capture_session",session)); finish();
            } else startActivity(new Intent(this,ImageMatchActivity.class).putExtra("capture_session",session));
        });
        showStatus();
    }
    private Button button(LinearLayout root,String text) { Button button=new Button(this); button.setText(text); root.addView(button); return button; }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=CONSENT) return;
        if (result!=RESULT_OK || data==null) { status.setText("未获得屏幕共享授权，没有采集。"); return; }
        try {
            session=CaptureInbox.INSTANCE.begin(SystemClock.elapsedRealtime());
            Intent service=new Intent(this,OneShotCaptureService.class).setAction(OneShotCaptureService.ACTION_START)
                    .putExtra(OneShotCaptureService.EXTRA_SESSION,session).putExtra(OneShotCaptureService.EXTRA_DATA,data);
            startForegroundService(service);
            status.setText("已请求单次采集；请人工切换到已授权的安全测试画面，约8秒后采集。完成后返回并查看状态。");
        } catch (RuntimeException error) { CaptureInbox.INSTANCE.fail(session,"系统拒绝启动采集。"); status.setText("系统拒绝启动采集；没有可用画面。"); }
    }
    private void showStatus() {
        CaptureInbox.Status current=CaptureInbox.INSTANCE.status(session,SystemClock.elapsedRealtime());
        status.setText(current.message+(current.state==CaptureInbox.State.READY ? "（"+current.width+" × "+current.height+"）" : "")
                +"。仅人工诊断；不读取实时状态、不允许执行路线。");
    }
    @Override protected void onResume() { super.onResume(); if (status!=null) showStatus(); }
    @Override protected void onSaveInstanceState(Bundle out) { out.putLong("session",session); super.onSaveInstanceState(out); }
    @Override protected void onDestroy() {
        if (isFinishing() && !handedBack) { CaptureInbox.INSTANCE.clear(session); stopService(new Intent(this,OneShotCaptureService.class)); }
        super.onDestroy();
    }
}
