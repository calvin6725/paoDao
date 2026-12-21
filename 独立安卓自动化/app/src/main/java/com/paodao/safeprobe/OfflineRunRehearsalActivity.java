package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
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
import java.util.List;

/** Interactive fictional rehearsal; never captures screen, connects to service, or issues actions. */
public final class OfflineRunRehearsalActivity extends Activity {
    private OfflineRouteRehearsal rehearsal;
    private boolean wasPaused;
    private String suiteActions,suiteCheckpoints,routeName,routeSpawn,loadedArchive;
    private List<OfflineSpawnSelection.Entry> candidates;
    private Spinner scenario,outcome,lootEvent,exitEvent;
    private EditText before,after,assumedSpawn,stages;
    private TextView stageActions,continuityDetail,stepDetail;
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
        TextView lootHelp=new TextView(this);
        lootHelp.setText("单点物资模拟：先显示当前动作，再依次手选搜索事件。普通模式可选；严格阶段模式中，搜索步必须完成该模拟点。结果都是假设，不会自动识别或拾取。"); root.addView(lootHelp);
        lootEvent=new Spinner(this); lootEvent.setAdapter(adapter(new String[]{"假设开始搜索","假设搜索完成：空","假设搜索完成：发现物资","假设无法到达","假设放弃拾取（未变更）","假设开始拾取（可能变更）","假设拾取后已人工核对","假设搜索结果不明","假设拾取结果不明"})); root.addView(lootEvent);
        Button simulateLoot=button(root,"输入一个假设物资事件");
        Button finish=button(root,"模拟检查后画面并完成一步");
        TextView exitHelp=new TextView(this); exitHelp.setText("单次撤离文字模拟：路线所有步骤结束后，依次假设到达、出口可用、开始撤离、撤离过程已确认；这不等于结算成功。严格模式必须完成；普通模式可选。"); root.addView(exitHelp);
        exitEvent=new Spinner(this); exitEvent.setAdapter(adapter(new String[]{"假设到达出口","假设出口可用","假设出口不可用","假设开始撤离","假设撤离过程已确认","假设出口或过程不明"})); root.addView(exitEvent);
        Button simulateExit=button(root,"输入一个假设撤离事件");
        Button routeDone=button(root,"模拟已确认出口，进入结果核验");
        outcome=new Spinner(this); outcome.setAdapter(adapter(new String[]{"假设撤离","假设失败","假设人工停止","假设未知"})); root.addView(outcome);
        Button result=button(root,"模拟已核验结果");
        Button stop=button(root,"停止本次文字演练（不是急停）");
        Button suite=button(root,"运行虚构故障演练（不操作设备）");
        Button continuity=button(root,"定位相邻检查点文字不一致");
        continuityDetail=new TextView(this); root.addView(continuityDetail);
        Button showSteps=button(root,"查看动作与前后检查点对应表");
        stepDetail=new TextView(this); root.addView(stepDetail);
        TextView stageNote=new TextView(this);
        stageNote.setText("路线阶段文字审阅：按动作序号每步填一行：移动、搜索、其他或撤离。可确认后保存一份本机草稿，未保存更改会在重新加载时丢失。只检查文字，不识别或运行。"); root.addView(stageNote);
        stageActions=new TextView(this); root.addView(stageActions);
        stages=new EditText(this); stages.setSingleLine(false); stages.setMinLines(3);
        stages.setHint("每步一行，如：移动\n搜索\n撤离"); stages.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)}); root.addView(stages);
        Button reviewStages=button(root,"审阅路线阶段（仅文字）");
        Button saveStages=button(root,"保存路线阶段草稿");
        Button deleteStages=button(root,"删除已保存阶段草稿");
        Button strict=button(root,"按已保存阶段启动严格文字演练");
        Button reload=button(root,"重新加载普通文字演练");
        status=new TextView(this); root.addView(status);
        advance.setOnClickListener(v -> {
            if (!ready()) return;
            if (rehearsal.phase()==OfflineRunSession.Phase.IDENTIFY) {
                OfflineSpawnSelection.Result selected=OfflineSpawnSelection.select(candidates,assumedSpawn.getText().toString());
                boolean same=selected.state==OfflineSpawnSelection.State.SINGLE_CANDIDATE && routeName.equals(selected.route);
                rehearsal.advance(OfflineRunSession.Phase.IDENTIFY,same,observation());
                if (!same && selected.state==OfflineSpawnSelection.State.SINGLE_CANDIDATE)
                    render("假设出生点对应另一条路线「"+selected.route+"」；未自动切换，本次演练不能继续。请人工核对并切换路线。");
                else if (!same) render("假设出生点未唯一匹配已加载路线（"+selected.state+"），本次文字演练不能继续。请核对后重新加载。");
                else if (rehearsal.phase()==OfflineRunSession.Phase.ROUTE) render("仅按手填出生点选中了已加载的路线草稿，不是实际识别。");
                else render("假设出生点文字匹配，但安全场景未允许进入路线演练。");
            } else { rehearsal.advance(rehearsal.phase(),true,observation()); render("已处理一次假设准备事件。"); }
        });
        begin.setOnClickListener(v -> {
            if (!ready()) return;
            String action=rehearsal.begin(before.getText().toString(),observation());
            after.setText(""); render(action == null ? "没有显示动作。" : "仅模拟显示："+action+"；未执行。");
        });
        simulateLoot.setOnClickListener(v -> {
            if (!ready()) return;
            int index=lootEvent.getSelectedItemPosition();
            OfflineLootRehearsal.Event[] events=OfflineLootRehearsal.Event.values();
            rehearsal.lootEvent(index>=0 && index<events.length ? events[index] : null,observation());
            render("已处理假设物资事件；没有读取或修改任何背包。");
        });
        finish.setOnClickListener(v -> { if (ready()) { boolean ok=rehearsal.finish(after.getText().toString(),observation()); if (ok) { before.setText(""); after.setText(""); } render(ok ? "仅模拟确认了该步。" : "模拟步骤未通过。"); } });
        simulateExit.setOnClickListener(v -> {
            if (!ready()) return;
            int index=exitEvent.getSelectedItemPosition(); OfflineExitRehearsal.Event[] events=OfflineExitRehearsal.Event.values();
            rehearsal.exitEvent(index>=0 && index<events.length ? events[index] : null,observation());
            render("已处理假设撤离事件；没有实际撤离或读取游戏。");
        });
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
        showSteps.setOnClickListener(v -> {
            if (!ready()) return;
            try {
                List<RouteStepTable.Row> rows=RouteStepTable.build(suiteActions,suiteCheckpoints);
                StringBuilder text=new StringBuilder("加载快照的逐步对应表（仅手填文字）：\n");
                for (RouteStepTable.Row row:rows) {
                    text.append("步骤 ").append(row.step).append("（动作原文第 ").append(row.sourceLine).append(" 行）\n")
                            .append("动作：").append(row.action).append("\n前：").append(row.before)
                            .append("\n后：").append(row.after).append("\n");
                }
                text.append("仅展示已加载快照，不能验证画面、动作或路线。修改后须重新加载。");
                stepDetail.setText(text.toString());
            } catch (IllegalArgumentException e) { stepDetail.setText("动作或检查点无效，未生成对应表。"); }
        });
        continuity.setOnClickListener(v -> {
            if (!ready()) return;
            try {
                RouteContinuityReview.Report report=RouteContinuityReview.review(suiteActions,suiteCheckpoints);
                StringBuilder text=new StringBuilder("已加载的检查点文字：共 ").append(report.actionCount)
                        .append(" 步，不一致 ").append(report.gaps.size()).append(" 处。\n");
                for (RouteContinuityReview.Gap gap:report.gaps) {
                    text.append("步骤 ").append(gap.previousAction).append("（动作原文第 ").append(gap.previousSourceLine)
                            .append(" 行）后：").append(gap.previousAfter).append("；步骤 ").append(gap.nextAction)
                            .append("（原文第 ").append(gap.nextSourceLine).append(" 行）前：").append(gap.nextBefore).append("\n");
                }
                text.append("仅比较手填名称；相同不代表画面或路线真实连续，不同也不一定是错误。修改后请重新加载。");
                continuityDetail.setText(text.toString());
            } catch (IllegalArgumentException e) { continuityDetail.setText("检查点或动作无效，未生成报告；请重新加载核对。"); }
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
        saveStages.setOnClickListener(v -> saveStageDraft());
        deleteStages.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("删除唯一已保存阶段草稿？不会删除路线、动作或当前输入框内容。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> {
                    boolean ok=getSharedPreferences("route_stage_draft_v1",MODE_PRIVATE).edit().clear().commit();
                    render(ok ? "已删除阶段草稿，当前输入框未清空。" : "删除未确认，请重新加载核对。");
                }).show());
        strict.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("重新开始会停止本次演练并丢弃未保存输入。严格模式使用已保存的完整阶段草稿，搜索步必须完成假设物资流程；仅是文字模拟，继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("开始",(d,w) -> load(true)).show());
        reload.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("重新加载会停止当前文字演练并丢弃未保存输入，切回普通模式，继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("重新加载",(d,w) -> load(false)).show());
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll); load(false);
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
    private void saveStageDraft() {
        if (!ready()) return;
        final String captured=stages.getText().toString();
        final String expected=loadedArchive;
        final RouteStageReview.Result result;
        try {
            SavedRouteContext current=SavedRouteContext.read(this);
            result=RouteStageDraft.validate(expected,current.archive,current.actions,captured);
        } catch (IllegalArgumentException e) { render("未保存：路线已变化或阶段数量、标签无效，请重新核对。"); return; }
        String warning=result.status==RouteStageReview.Status.EXIT_MISSING ? "未标注撤离；" :
                result.status==RouteStageReview.Status.NON_EXIT_AFTER_EXIT ? "撤离后仍有其他阶段；" : "";
        new AlertDialog.Builder(this).setMessage(warning+"保存会覆盖本机唯一的阶段草稿（即使它属于另一条路线）。仅保存人工文字，不验证路线；路线备份不含它。")
                .setNegativeButton("取消",null).setPositiveButton("确认保存",(d,w) -> {
                    if (!captured.equals(stages.getText().toString()) || !expected.equals(loadedArchive)) {
                        render("输入或已加载路线已变化，未保存，请重新核对。"); return;
                    }
                    try {
                        SavedRouteContext current=SavedRouteContext.read(this);
                        RouteStageDraft.validate(expected,current.archive,current.actions,captured);
                        boolean ok=getSharedPreferences("route_stage_draft_v1",MODE_PRIVATE).edit()
                                .putString("archive",expected).putString("text",captured).commit();
                        render(ok ? "已保存阶段草稿；仅作文字审阅。" : "保存未确认，请重新加载核对。");
                    } catch (IllegalArgumentException e) { render("保存前路线或输入已失效，未写入。"); }
                }).show();
    }
    private String restoreStageDraft(String archive,String actions) {
        SharedPreferences saved=getSharedPreferences("route_stage_draft_v1",MODE_PRIVATE);
        if (!saved.contains("archive") && !saved.contains("text")) return "尚无已保存阶段草稿。";
        try {
            String stored=saved.getString("archive",""); String text=saved.getString("text","");
            RouteStageReview.Result result=RouteStageDraft.validate(stored,archive,actions,text);
            stages.setText(text);
            return "已载入阶段草稿（审阅状态："+result.status+"），仍需人工核对。";
        } catch (RuntimeException e) { return "旧阶段草稿属于其他路线或数据无效，保留原数据但不载入；请人工核对。"; }
    }
    private void load(boolean strict) {
        continuityDetail.setText("尚未检查当前加载内容的相邻文字。");
        stepDetail.setText("尚未查看当前加载内容的逐步对应表。");
        if (rehearsal!=null) rehearsal.stop(); rehearsal=null; suiteActions=null; suiteCheckpoints=null; routeName=null; routeSpawn=null; loadedArchive=null; candidates=null;
        stages.setText(""); stageActions.setText("未加载路线动作。");
        try {
            SavedRouteContext route=SavedRouteContext.read(this);
            SharedPreferences saved=getSharedPreferences("checkpoint_draft_v1",MODE_PRIVATE);
            String text=saved.getString("text","");
            CheckpointPlan.load(saved.getString("archive",""),route.archive,text,route.actions);
            RouteArchive archive=RouteArchive.decode(route.archive);
            List<OfflineSpawnSelection.Entry> candidateSnapshot=OfflineRouteCandidates.snapshot(route.archive,
                    getSharedPreferences("route_library_v1",MODE_PRIVATE).getString("data","ROUTELIB1"));
            String strictText=null;
            if (strict) {
                SharedPreferences stageSaved=getSharedPreferences("route_stage_draft_v1",MODE_PRIVATE);
                String stored=stageSaved.getString("archive","");
                strictText=stageSaved.getString("text","");
                RouteStageDraft.validate(stored,route.archive,route.actions,strictText);
                if (RouteStageReview.review(route.actions,strictText).status!=RouteStageReview.Status.OK)
                    throw new IllegalArgumentException("阶段草稿需完整且顺序通过审阅");
            }
            rehearsal=new OfflineRouteRehearsal(route.actions,text,strictText); suiteActions=route.actions; suiteCheckpoints=text;
            candidates=candidateSnapshot; loadedArchive=route.archive; routeName=archive.get(0); routeSpawn=archive.get(1); assumedSpawn.setText(""); before.setText(""); after.setText(""); scenario.setSelection(0); outcome.setSelection(0); lootEvent.setSelection(0); exitEvent.setSelection(0);
            CompiledPlan plan=CompiledPlan.compile(route.actions); StringBuilder actionList=new StringBuilder("已加载的动作（仅文字）：");
            for (int i=0;i<plan.size();i++) actionList.append("\n").append(i+1).append(". ").append(plan.action(i).source);
            stageActions.setText(actionList.toString());
            render("已加载已保存路线和检查点。"+restoreStageDraft(loadedArchive,suiteActions)+" 所有状态均为人工假设。");
        } catch (IllegalArgumentException | ClassCastException e) {
            rehearsal=null; detail.setText("没有可用演练。");
            status.setText(strict ? "严格演练无法加载：请核对路线库、路线绑定、检查点及已保存阶段（须含撤离且顺序通过）。" : "无法加载：请核对路线库、路线绑定、设备配置和逐步检查点；同名路线快照不同也需先核对。");
        }
    }
    private void render(String message) {
        if (rehearsal==null) { status.setText(message); return; }
        String pre=rehearsal.expectedBefore(), post=rehearsal.expectedAfter();
        detail.setText("模式："+(rehearsal.strictStages() ? "严格阶段文字演练" : "普通文字演练")+"；假设候选数："+candidates.size()+"；已加载路线："+routeName+"；草稿出生点："+routeSpawn+"（均非识别）\n模拟阶段："+rehearsal.phase()+"；已模拟完成 "+rehearsal.completedSteps()+"/"+rehearsal.size()
                +(rehearsal.currentStage()==null ? "" : "\n当前步骤标注："+rehearsal.currentStage())
                +(pre == null ? "\n没有剩余步骤。" : "\n当前预期（非识别）："+pre+" -> "+post)
                +(rehearsal.lootState() == null ? "" : "\n假设物资状态："+rehearsal.lootState()+(rehearsal.lootOutcome()==null ? "" : " / "+rehearsal.lootOutcome()))
                +(rehearsal.exitState() == null ? "" : "\n假设撤离过程："+rehearsal.exitState())
                +(rehearsal.reason() == null ? "" : "\n模拟原因："+rehearsal.reason())
                +(rehearsal.outcome() == null ? "" : "\n假设结果："+rehearsal.outcome()));
        status.setText(message+" 所有结果均为假设，不代表设备状态。");
    }
    @Override protected void onPause() { if (rehearsal!=null) rehearsal.stop(); wasPaused=true; super.onPause(); }
    @Override protected void onResume() { super.onResume(); if (wasPaused && rehearsal!=null && detail!=null) render("从其他页面返回后，本次演练已停止或结束。"); wasPaused=false; }
}
