package com.paodao.safeprobe;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Displays one draft step per user tap; no game interaction. */
public final class SimulationActivity extends Activity {
    private DraftSimulation simulation;
    private TextView status;
    private CompiledPlan diagramPlan;
    private ActionDiagramView diagram;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24, 24, 24, 24);
        TextView note = new TextView(this);
        note.setText("动作逐步模拟：只显示草稿，不触摸屏幕、不计时、不控制游戏。示意图是固定16:9比例，不代表游戏实际画面或触控坐标；蓝点为起点，红圈为滑动终点。等待动作不显示坐标。停止会锁定本次模拟。");
        root.addView(note);
        status = new TextView(this); root.addView(status);
        diagram=new ActionDiagramView(this); root.addView(diagram,new LinearLayout.LayoutParams(-1,(int)(220*getResources().getDisplayMetrics().density)));
        Button next = new Button(this); next.setText("查看下一步"); root.addView(next);
        Button stop = new Button(this); stop.setText("停止本次模拟"); root.addView(stop);
        Button restart = new Button(this); restart.setText("从已保存草稿重新开始"); root.addView(restart);
        next.setOnClickListener(v -> {
            if (simulation == null) { status.setText("没有可用草稿，请先保存动作草稿。"); return; }
            if (simulation.isStopped()) { status.setText("本次模拟已停止；不会继续。可手动重新开始。"); return; }
            String step = simulation.next();
            if (step == null) { diagram.setDiagram(null); status.setText("模拟已结束；没有执行任何动作。"); }
            else {
                diagram.setDiagram(ActionDiagram.from(diagramPlan.action(simulation.position()-1)));
                status.setText("模拟 " + simulation.position() + "/" + simulation.size() + "：" + step + "\n没有执行触控或等待；示意图不代表设备坐标。");
            }
        });
        stop.setOnClickListener(v -> {
            if (simulation != null) simulation.stop(); diagram.setDiagram(null);
            status.setText("已停止本次模拟。此按钮不控制系统触摸，也不是实机急停。");
        });
        restart.setOnClickListener(v -> loadDraft());
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll); loadDraft();
    }
    private void loadDraft() {
        String draft = getSharedPreferences("action_draft_v1", MODE_PRIVATE).getString("actions", "");
        simulation = null; diagramPlan=null; diagram.setDiagram(null);
        try {
            diagramPlan=CompiledPlan.compile(draft);
            simulation = DraftSimulation.create(draft);
            status.setText("已载入 " + simulation.size() + " 步，仅用于模拟。");
        } catch (IllegalArgumentException error) { status.setText("无法载入：" + error.getMessage()); }
    }
    @Override protected void onPause() {
        if (simulation != null) simulation.stop(); if (diagram!=null) diagram.setDiagram(null);
        super.onPause();
    }
}
