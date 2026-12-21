package com.paodao.safeprobe;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputFilter;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.Collections;

/** Interactive fictional rehearsal; never captures screen, connects to service, or issues actions. */
public final class OfflineRunRehearsalActivity extends Activity {
    private OfflineRouteRehearsal rehearsal;
    private boolean wasPaused;
    private String suiteActions,suiteCheckpoints,routeName,routeSpawn;
    private Spinner scenario,outcome;
    private EditText before,after,assumedSpawn,stages;
    private TextView stageActions;
    private TextView status,detail;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView note=new TextView(this);
        note.setText("完整单局文字演练：以下所有状态、画面、结果均由你假设，不读取手机或游戏，不触摸屏幕，不是急停或执行许可。需要事先保存路线绑定及每步检查点。离开页面会停止本次演练。"); root.addView(note);
        scenario=new Spinner(this); scenario.setAdapter(adapter(new String[]{"假设正常（不是实际检测）","假设用户停止","假设控制丢失","假设死亡或断线","假设库存变化不明","假设动作结果不明","假设时间未知","假设时间不足","假设出现结算"})); root.addView(scenario);
        detail=new TextView(this); root.addView(detail);
        assumedSpawn=field(root,"假设出生点（仅手填，不是识别结果）",160);
        before=field(root,"假设观察到的动作前画面"); after=field(root,"假设观察到的动作后画面");
        Button advance=button(root,"模拟推进一个准备阶段");
        Button begin=button(root,"模拟检查前画面并显示动作");
        Button finish=button(root,"模拟检查后画面并完成一步");
        Button routeDone=button(root,"模拟已确认出口，进入结果核验");
        outcome=new Spinner(this); outcome.setAdapter(adapter(new String[]{"假设撤离","假设失败","假设人工停止","假设未知"})); root.addView(outcome);
        Button result=button(root,"模拟已核验结果");
        Button stop=button(root,"停止本次文字演练（不是急停）");
        Button suite=button(root,"运行虚构故障演练（不操作设备）");
        TextView stageNote=new TextView(this);
        stageNote.setText("路线阶段文字审阅：按下面的动作序号，每步填一行：移动、搜索、其他或撤离。仅检查人工标注的顺序，不识别、不运行；未保存，重新加载会清空。"); root.addView(stageNote);
        stageActions=new TextView(this); root.addView(stageActions);
        stages=new EditText(this); stages.setSingleLine(false); stages.setMinLines(3);
        stages.setHint("每步一行，如：移动\n搜索\n撤离"); stages.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)}); root.addView(stages);
        Button reviewStages=button(root,"审阅路线阶段（仅文字）");
        Button reload=button(root,"重新加载已保存路线和检查点");
        status=new TextView(this); root.addView(status);
        advance.setOnClickListener(v -> {
            if (!ready()) return;
            if (rehearsal.phase()==OfflineRunSession.Phase.IDENTIFY) {
                OfflineSpawnSelection.Result selected=OfflineSpawnSelection.select(
                        Collections.singletonList(new OfflineSpawnSelection.Entry(routeSpawn,routeName)),assumedSpawn.getText().toString());
                boolean same=selected.state==OfflineSpawnSelection.State.SINGLE_CANDIDATE && routeName.equals(selected.route);
                rehearsal.advance(OfflineRunSession.Phase.IDENTIFY,same,observation());
                if (!same) render("假设出生点未唯一匹配已加载路线（"+selected.state+"），本次文字演练不能继续。请核对后重新加载。");
                else if (rehearsal.phase()==OfflineRunSession.Phase.ROUTE) render("仅按手填出生点选中了已加载的路线草稿，不是实际识别。");
                else render("假设出生点文字匹配，但安全场景未允许进入路线演练。");
            } else { rehearsal.advance(rehearsal.phase(),true,observation()); render("已处理一次假设准备事件。"); }
        });
        begin.setOnClickListener(v -> {
            if (!ready()) return;
            String action=rehearsal.begin(before.getText().toString(),observation());
            after.setText(""); render(action == null ? "没有显示动作。" : "仅模拟显示："+action+"；未执行。");
        });
        finish.setOnClickListener(v -> { if (ready()) { boolean ok=rehearsal.finish(after.getText().toString(),observation()); if (ok) { before.setText(""); after.setText(""); } render(ok ? "仅模拟确认了该步。" : "模拟步骤未通过。"); } });
        routeDone.setOnClickListener(v -> { if (ready()) { rehearsal.finishRoute(true,observation()); render("已处理假设出口核验；没有实际撤离。"); } });
        result.setOnClickListener(v -> { if (ready()) { int index=outcome.getSelectedItemPosition();
            if (index<0 || index>=OfflineRunSession.Outcome.values().length) { status.setText("请选择假设结果。"); return; }
            rehearsal.verifyResult(OfflineRunSession.Outcome.values()[index],true,observation()); render("已处理假设结算结果；不是实际战绩。");
        } });
        stop.setOnClickListener(v -> { if (rehearsal!=null) rehearsal.stop(); render("已停止文字演练；不是设备急停。"); });
        suite.setOnClickListener(v -> {
            if (!ready()) return;
            OfflineFaultSuite.Report report=OfflineFaultSuite.run(suiteActions,suiteCheckpoints);
            render("虚构故障演练："+report.passed+"/"+report.checks+" 项符合预期；相邻检查点文字不连续："+report.discontinuities+" 处。"+(report.failures.isEmpty() ? "" : "未符合预期："+report.failures+"。")+"该演练用预期标签造数据，不验证实际路线、识别或触控。");
        });
        reviewStages.setOnClickListener(v -> {
            if (!ready()) return;
            RouteStageReview.Result r=RouteStageReview.review(suiteActions,stages.getText().toString());
            String message;
            switch (r.status) {
                case OK: message="阶段文字检查完成：移动 "+r.moveCount+"、搜索 "+r.searchCount+"、其他 "+r.otherCount+"、撤离 "+r.exitCount+"。"; break;
                case COUNT_MISMATCH: message="请按动作序号填写 "+r.actionCount+" 行阶段标签。"; break;
                case INVALID_STAGE: message="第 "+r.actionIndex+" 步的阶段标签无效。"; break;
                case EXIT_MISSING: message="未标注撤离阶段；如果这只是路线片段，请人工确认。"; break;
                case NON_EXIT_AFTER_EXIT: message="第 "+r.actionIndex+" 步排在撤离阶段之后；请人工核对。"; break;
                default: message="动作或阶段文字无效。";
            }
            render(message+" 仅审阅文字，不证明动作、路线或撤离有效。");
        });
        reload.setOnClickListener(v -> load());
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll); load();
    }
    private ArrayAdapter<String> adapter(String[] values) {
        ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); return a;
    }
    private EditText field(LinearLayout root,String hint) { return field(root,hint,64); }
    private EditText field(LinearLayout root,String hint,int max) {
        EditText e=new EditText(this); e.setSingleLine(true); e.setHint(hint); e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)}); root.addView(e); return e;
    }
    private Button button(LinearLayout root,String title) { Button b=new Button(this); b.setText(title); root.addView(b); return b; }
    private SafetyDecision.Observation observation() {
        int selected=scenario.getSelectedItemPosition();
        return selected < 0 || selected >= SimulationScenario.Kind.values().length ? null : SimulationScenario.create(SimulationScenario.Kind.values()[selected]);
    }
    private boolean ready() { if (rehearsal!=null) return true; status.setText("未加载有效路线和检查点。"); return false; }
    private void load() {
        if (rehearsal!=null) rehearsal.stop(); rehearsal=null; suiteActions=null; suiteCheckpoints=null; routeName=null; routeSpawn=null;
        stages.setText(""); stageActions.setText("未加载路线动作。");
        try {
            SavedRouteContext route=SavedRouteContext.read(this);
            SharedPreferences saved=getSharedPreferences("checkpoint_draft_v1",MODE_PRIVATE);
            String text=saved.getString("text","");
            CheckpointPlan.load(saved.getString("archive",""),route.archive,text,route.actions);
            RouteArchive archive=RouteArchive.decode(route.archive);
            rehearsal=new OfflineRouteRehearsal(route.actions,text); suiteActions=route.actions; suiteCheckpoints=text;
            routeName=archive.get(0); routeSpawn=archive.get(1); assumedSpawn.setText(""); before.setText(""); after.setText(""); scenario.setSelection(0); outcome.setSelection(0);
            CompiledPlan plan=CompiledPlan.compile(route.actions); StringBuilder actionList=new StringBuilder("已加载的动作（仅文字）：");
            for (int i=0;i<plan.size();i++) actionList.append("\n").append(i+1).append(". ").append(plan.action(i).source);
            stageActions.setText(actionList.toString());
            render("已加载已保存路线和检查点。所有状态均为人工假设。");
        } catch (IllegalArgumentException e) { detail.setText("没有可用演练。"); status.setText("无法加载：请保存并核对路线绑定、设备配置和逐步检查点。"); }
    }
    private void render(String message) {
        if (rehearsal==null) { status.setText(message); return; }
        String pre=rehearsal.expectedBefore(), post=rehearsal.expectedAfter();
        detail.setText("已加载路线："+routeName+"；草稿出生点："+routeSpawn+"（均非识别）\n模拟阶段："+rehearsal.phase()+"；已模拟完成 "+rehearsal.completedSteps()+"/"+rehearsal.size()
                +(pre == null ? "\n没有剩余步骤。" : "\n当前预期（非识别）："+pre+" -> "+post)
                +(rehearsal.reason() == null ? "" : "\n模拟原因："+rehearsal.reason())
                +(rehearsal.outcome() == null ? "" : "\n假设结果："+rehearsal.outcome()));
        status.setText(message+" 所有结果均为假设，不代表设备状态。");
    }
    @Override protected void onPause() { if (rehearsal!=null) rehearsal.stop(); wasPaused=true; super.onPause(); }
    @Override protected void onResume() { super.onResume(); if (wasPaused && rehearsal!=null && detail!=null) render("从其他页面返回后，本次演练已停止或结束。"); wasPaused=false; }
}
