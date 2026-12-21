package com.paodao.safeprobe;

import android.app.Activity;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Text-only, user-supplied rehearsal. No recognition, capture, gesture or execution. */
public final class CheckpointSimulationActivity extends Activity {
    private CheckpointSimulation simulation;
    private CheckpointPlan checkpoints;
    private boolean boundRoute;
    private TextView status;
    private EditText before, simulatedBefore, after, simulatedAfter;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        boundRoute=getIntent().getBooleanExtra("bound_route",false);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView note=new TextView(this);
        note.setText((boundRoute ? "已保存路线绑定模拟：使用已保存内容，而非路线编辑框中未保存的修改。" : "当前动作草稿模拟。") + "手动填写假设画面名称，不识别画面、不发出动作、不证明成功或急停。前后状态不一致或未知时停止；离开页面会停止。"); root.addView(note);
        before=field(root,"预期动作前画面"); simulatedBefore=field(root,"假设观察到的动作前画面");
        after=field(root,"预期动作后画面"); simulatedAfter=field(root,"假设观察到的动作后画面");
        Button begin=new Button(this); begin.setText("模拟检查前置并显示下一步"); root.addView(begin);
        Button finish=new Button(this); finish.setText("模拟检查动作后画面"); root.addView(finish);
        Button uncertain=new Button(this); uncertain.setText("模拟结果未知，停止"); root.addView(uncertain);
        Button restart=new Button(this); restart.setText(boundRoute ? "重新检查已保存路线并模拟" : "从已保存草稿重新模拟"); root.addView(restart);
        status=new TextView(this); root.addView(status);
        begin.setOnClickListener(v -> {
            if (simulation == null) { status.setText("没有有效的动作草稿。"); return; }
            String action=simulation.begin(before.getText().toString(),simulatedBefore.getText().toString(),after.getText().toString());
            if (action != null) {
                simulatedAfter.setText("");
                status.setText("模拟第 "+(simulation.position()+1)+"/"+simulation.size()+" 步："+action+"\n未执行动作；请模拟输入动作后画面。");
            } else report();
        });
        finish.setOnClickListener(v -> {
            if (simulation == null) { status.setText("没有有效的动作草稿。"); return; }
            boolean ok=simulation.finish(simulatedAfter.getText().toString());
            if (ok) {
                status.setText("模拟前进到 "+simulation.position()+"/"+simulation.size()+"；没有执行动作。" + (simulation.state()==StepCoordinator.State.DONE ? " 本次模拟结束。" : ""));
                if (checkpoints != null && simulation.state()==StepCoordinator.State.READY) showCheckpoint();
            } else report();
        });
        uncertain.setOnClickListener(v -> { if (simulation != null) simulation.stop(); status.setText("本次模拟已停止；这不是设备急停。"); });
        restart.setOnClickListener(v -> load());
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll); load();
    }
    private EditText field(LinearLayout root,String hint) {
        EditText input=new EditText(this); input.setSingleLine(true); input.setHint(hint);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)}); root.addView(input); return input;
    }
    private void load() {
        simulation=null; checkpoints=null; before.setEnabled(true); after.setEnabled(true);
        try {
            if (boundRoute) {
                SavedRouteContext route=SavedRouteContext.read(this);
                SharedPreferences saved=getSharedPreferences("checkpoint_draft_v1",MODE_PRIVATE);
                if (saved.contains("archive") || saved.contains("text")) {
                    checkpoints=CheckpointPlan.load(saved.getString("archive",""),route.archive,saved.getString("text",""),route.actions);
                    before.setEnabled(false); after.setEnabled(false);
                }
                simulation=route.simulation;
            } else simulation=new CheckpointSimulation(getSharedPreferences("action_draft_v1",MODE_PRIVATE).getString("actions",""));
            if (checkpoints != null) showCheckpoint();
            status.setText("已加载 "+simulation.size()+" 步"+(checkpoints == null ? "，手填预期画面" : "及已保存检查点")+"。填写假设观察画面；不是运行许可。");
        } catch (IllegalArgumentException e) {
            simulation=null; checkpoints=null;
            status.setText(boundRoute ? "无法模拟：路线、绑定、配置或检查点无效/已变化，请返回核对。" : "草稿无效，请先保存有效动作草稿。");
        }
    }
    private void showCheckpoint() {
        int index=simulation.position();
        before.setText(checkpoints.before(index)); after.setText(checkpoints.after(index));
        simulatedBefore.setText(""); simulatedAfter.setText("");
    }
    private void report() {
        switch (simulation.state()) {
            case STOPPED: status.setText("画面未知或不一致，本次模拟停止；请检查后手动重新模拟。"); break;
            case IN_FLIGHT: status.setText("已显示模拟动作，请先输入并检查假设的动作后画面。"); break;
            case DONE: status.setText("模拟结束；未执行动作。"); break;
            default: status.setText("请先模拟检查动作前画面。");
        }
    }
    @Override protected void onPause() { if (simulation != null) simulation.stop(); super.onPause(); }
}
