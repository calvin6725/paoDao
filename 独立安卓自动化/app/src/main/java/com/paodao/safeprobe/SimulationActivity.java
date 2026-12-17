package com.paodao.safeprobe;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Displays one draft step per user tap; no game interaction. */
public final class SimulationActivity extends Activity {
    private DraftSimulation simulation;
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24, 24, 24, 24);
        TextView note = new TextView(this);
        note.setText("动作逐步模拟：只显示草稿，不触摸屏幕、不计时、不控制游戏。停止会锁定本次模拟。");
        root.addView(note);
        status = new TextView(this); root.addView(status);
        Button next = new Button(this); next.setText("查看下一步"); root.addView(next);
        Button stop = new Button(this); stop.setText("停止本次模拟"); root.addView(stop);
        Button restart = new Button(this); restart.setText("从已保存草稿重新开始"); root.addView(restart);
        next.setOnClickListener(v -> {
            if (simulation == null) { status.setText("没有可用草稿，请先保存动作草稿。"); return; }
            if (simulation.isStopped()) { status.setText("本次模拟已停止；不会继续。可手动重新开始。"); return; }
            String step = simulation.next();
            if (step == null) status.setText("模拟已结束；没有执行任何动作。");
            else status.setText("模拟 " + simulation.position() + "/" + simulation.size() + "：" + step + "\n没有执行触控或等待。");
        });
        stop.setOnClickListener(v -> {
            if (simulation != null) simulation.stop();
            status.setText("已停止本次模拟。此按钮不控制系统触摸，也不是实机急停。");
        });
        restart.setOnClickListener(v -> loadDraft());
        setContentView(root); loadDraft();
    }
    private void loadDraft() {
        String draft = getSharedPreferences("action_draft_v1", MODE_PRIVATE).getString("actions", "");
        simulation = null;
        try {
            simulation = DraftSimulation.create(draft);
            status.setText("已载入 " + simulation.size() + " 步，仅用于模拟。");
        } catch (IllegalArgumentException error) { status.setText("无法载入：" + error.getMessage()); }
    }
    @Override protected void onPause() {
        if (simulation != null) simulation.stop();
        super.onPause();
    }
}
