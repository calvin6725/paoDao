package com.paodao.safeprobe;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Foreground-only diagnostic screen. Not an autonomous runner. */
public final class MainActivity extends Activity {
    TextView target;
    private TextView status;
    private boolean visible;
    private int downs, ups, cancels;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24, 24, 24, 24);
        TextView explanation = new TextView(this);
        explanation.setText("离线安全验证：仅在此页面测试一次短点击。不可用于游戏；急停和跑刀尚未实现。");
        root.addView(explanation);
        Button route = new Button(this); route.setText("编辑路线草稿（仅保存，不执行）");
        route.setOnClickListener(v -> startActivity(new Intent(this, RouteDraftActivity.class)));
        root.addView(route);
        Button actions = new Button(this); actions.setText("配置动作草稿（仅保存，不执行）");
        actions.setOnClickListener(v -> startActivity(new Intent(this, ActionDraftActivity.class)));
        root.addView(actions);
        Button settings = new Button(this); settings.setText("打开无障碍设置（由你选择是否启用）");
        settings.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(settings);
        Button once = new Button(this); once.setText("在下方测试区点击一次");
        root.addView(once);
        status = new TextView(this); status.setText("尚未测试。无障碍服务需由用户启用。"); root.addView(status);
        target = new TextView(this); target.setText("测试区"); target.setGravity(Gravity.CENTER);
        target.setBackgroundColor(0xffcceee3);
        root.addView(target, new LinearLayout.LayoutParams(-1, 300));
        target.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) downs++;
            else if (event.getActionMasked() == MotionEvent.ACTION_UP) ups++;
            else if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) cancels++;
            report("触点事件：DOWN=" + downs + " UP=" + ups + " CANCEL=" + cancels);
            return true;
        });
        once.setOnClickListener(v -> {
            if (!ProbeService.available()) { report("服务未启用；未发出点击。"); return; }
            int[] p = new int[2]; target.getLocationOnScreen(p);
            boolean accepted = ProbeService.tapOwnTarget(this, p[0] + target.getWidth()/2, p[1] + target.getHeight()/2);
            if (!accepted) report("未发出点击：页面不可见、手势进行中或服务不可用。");
        });
        setContentView(root);
    }
    @Override protected void onResume() { super.onResume(); visible = true; }
    @Override protected void onPause() { visible = false; super.onPause(); }
    boolean isProbeVisible() { return visible && hasWindowFocus() && !isFinishing(); }
    void report(String message) { if (visible) status.setText(message); }
}
