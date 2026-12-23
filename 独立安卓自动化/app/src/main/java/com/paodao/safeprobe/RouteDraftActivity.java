package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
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
import java.util.Arrays;

/** One private draft and a version-sensitive local association; no executor. */
public final class RouteDraftActivity extends Activity {
    private static final String PREFS = "route_draft_v1";
    private static final String[] ROUTE_KEYS={"name","spawn","steps","action_name","action_snapshot","profile_snapshot"};
    private String[] displayedRoute;
    private EditText name, spawn, steps;
    private Spinner plans;
    private TextView status;
    private SharedPreferences routePrefs, planPrefs;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        routePrefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        planPrefs = getSharedPreferences("action_draft_v1", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24, 24, 24, 24);
        TextView notice = new TextView(this);
        notice.setText("编辑当前本机路线草稿；可另存至多路线库。绑定动作仅表示文字配置关联，不会识别出生点或执行路线；卸载应用会删除数据。");
        root.addView(notice);
        name = field(root, "路线名称", 80, false);
        spawn = field(root, "出生点描述", 160, false);
        steps = field(root, "路线步骤（每行一项）", 8000, true);
        name.setText(routePrefs.getString("name", ""));
        spawn.setText(routePrefs.getString("spawn", ""));
        steps.setText(routePrefs.getString("steps", ""));
        displayedRoute=readRoute();
        TextView guide=new TextView(this);
        guide.setText("路线资料整理（仅本页临时输入，不自动保存）：可先填写已知信息；未知项保留待补充，不生成动作或坐标。出生点使用上方输入框。"); root.addView(guide);
        EditText mapNote=field(root,"地图名称（可留空）",160,false);
        EditText searchNote=field(root,"途经或搜索点，按顺序描述（可留空）",160,false);
        EditText forkNote=field(root,"岔路或注意事项（可留空）",160,false);
        EditText exitNote=field(root,"撤离点（可留空）",160,false);
        Button prepareNotes=new Button(this); prepareNotes.setText("预览路线资料并填入步骤"); root.addView(prepareNotes);
        prepareNotes.setOnClickListener(v -> {
            final RouteNotesDraft.Result draft;
            try { draft=RouteNotesDraft.prepare(mapNote.getText().toString(),spawn.getText().toString(),searchNote.getText().toString(),forkNote.getText().toString(),exitNote.getText().toString()); }
            catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；没有修改步骤。"); return; }
            final String original=steps.getText().toString();
            new AlertDialog.Builder(this).setTitle("预览路线资料（未保存）")
                    .setMessage(draft.steps+"\n\n待补充 "+draft.missing+" 项。确认将替换当前步骤输入框，不会保存，也不会修改已保存路线或绑定；如需保留旧文字请取消。")
                    .setNegativeButton("取消",null).setPositiveButton("替换输入框",(d,w) -> {
                        if (!original.equals(steps.getText().toString())) { status.setText("步骤输入已变化，未替换；请重新预览。"); return; }
                        steps.setText(draft.steps);
                        status.setText("已填入未保存的资料草稿；仍须人工补全核对。要保存请使用下方保存按钮，其绑定清除规则不变。");
                    }).show();
        });
        TextView videoHelp=new TextView(this);
        videoHelp.setText("人工路线录像标注（不读取录像）：每行填 MM:SS 空格 观察内容，至少2条，时间须递增。未知请写待确认；不要填账号等隐私。输入仅在本页，确认后只替换步骤文字，不自动保存或生成动作。"); root.addView(videoHelp);
        EditText videoNotes=field(root,"例如：00:00 出生画面；下一行 00:15 途经门口",3000,true);
        Button prepareVideo= new Button(this); prepareVideo.setText("预览人工录像标注"); root.addView(prepareVideo);
        TextView videoStatus=new TextView(this); videoStatus.setText("录像标注尚未预览。"); root.addView(videoStatus);
        prepareVideo.setOnClickListener(v -> {
            final String source=videoNotes.getText().toString(),original=steps.getText().toString();
            final RouteVideoNotes.Result draft;
            try { draft=RouteVideoNotes.prepare(source); }
            catch (IllegalArgumentException e) { videoStatus.setText(e.getMessage()+"；未更改步骤。"); return; }
            videoStatus.setText("已准备 "+draft.events+" 条人工标注；须确认预览后才替换输入框。");
            new AlertDialog.Builder(this).setTitle("录像标注预览（未保存）")
                    .setMessage(draft.steps+"\n\n替换会丢弃当前步骤输入框的文字，但不会保存、修改已保存路线或绑定。录像未被读取，内容与时间均需人工核对。")
                    .setNegativeButton("取消",null).setPositiveButton("替换输入框",(dialog,which) -> {
                        if (!source.equals(videoNotes.getText().toString()) || !original.equals(steps.getText().toString())) {
                            videoStatus.setText("标注或步骤已变化，未替换；请重新预览。"); return;
                        }
                        steps.setText(draft.steps);
                        videoStatus.setText("已替换未保存的步骤输入；不会生成或执行动作。需要保存请使用下方保存按钮。");
                    }).show();
        });
        TextView label = new TextView(this); label.setText("选择已保存的动作方案："); root.addView(label);
        plans = new Spinner(this); root.addView(plans);
        Button refresh = new Button(this); refresh.setText("刷新方案列表"); root.addView(refresh);
        Button routes = new Button(this); routes.setText("打开多路线草稿库"); root.addView(routes);
        Button reloadRoute = new Button(this); reloadRoute.setText("重新载入已保存路线"); root.addView(reloadRoute);
        Button saveOnly = new Button(this); saveOnly.setText("仅保存路线文字（清除旧绑定）"); root.addView(saveOnly);
        Button bind = new Button(this); bind.setText("保存路线并绑定所选方案"); root.addView(bind);
        Button inspect = new Button(this); inspect.setText("检查已保存的草稿绑定"); root.addView(inspect);
        Button checkpoints = new Button(this); checkpoints.setText("编辑已保存路线的检查点"); root.addView(checkpoints);
        Button transferRehearsal = new Button(this); transferRehearsal.setText("备份或恢复检查点和阶段标签"); root.addView(transferRehearsal);
        Button runRehearsal = new Button(this); runRehearsal.setText("完整单局文字演练（不执行）"); root.addView(runRehearsal);
        Button rehearse = new Button(this); rehearse.setText("模拟已保存的路线绑定（不执行）"); root.addView(rehearse);
        status = new TextView(this); root.addView(status);
        refresh.setOnClickListener(v -> refreshPlans());
        routes.setOnClickListener(v -> startActivity(new Intent(this, RouteLibraryActivity.class)));
        reloadRoute.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("重新载入会丢弃本页未保存文字，继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("重新载入",(d,w) -> reloadSavedRoute()).show());
        saveOnly.setOnClickListener(v -> save(false));
        bind.setOnClickListener(v -> save(true));
        inspect.setOnClickListener(v -> inspectSaved());
        checkpoints.setOnClickListener(v -> startActivity(new Intent(this, CheckpointEditorActivity.class)));
        transferRehearsal.setOnClickListener(v -> startActivity(new Intent(this, RehearsalTransferActivity.class)));
        runRehearsal.setOnClickListener(v -> startActivity(new Intent(this, OfflineRunRehearsalActivity.class)));
        rehearse.setOnClickListener(v -> startActivity(new Intent(this, CheckpointSimulationActivity.class).putExtra("bound_route",true)));
        scroll.addView(root); setContentView(scroll); refreshPlans();
    }
    private ActionLibrary library() {
        if (planPrefs.contains("library")) return ActionLibrary.decode(planPrefs.getString("library", ""));
        ActionLibrary l = new ActionLibrary(); String old = planPrefs.getString("actions", "");
        if (!old.isEmpty()) l.put("旧版草稿", old);
        return l;
    }
    private void refreshPlans() {
        try {
            List<String> names = library().names();
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); plans.setAdapter(adapter);
            int selected = names.indexOf(routePrefs.getString("action_name", ""));
            if (selected >= 0) plans.setSelection(selected);
            status.setText(names.isEmpty() ? "没有动作方案；可先仅保存文字。" : "选择方案后可绑定；尚未验证游戏或设备。");
        } catch (IllegalArgumentException e) { plans.setAdapter(null); status.setText("方案数据无效；保留原数据，不能绑定。"); }
    }
    private void save(boolean bind) {
        if (!Arrays.equals(displayedRoute,readRoute())) { status.setText("已保存路线在别处发生变化，未覆盖；请先重新载入并核对本页文字。"); return; }
        String n = name.getText().toString().trim(), p = spawn.getText().toString().trim(), s = steps.getText().toString().trim();
        if (n.isEmpty() || p.isEmpty() || s.isEmpty()) { status.setText("请填写路线名称、出生点和步骤；没有保存。"); return; }
        try {
            SharedPreferences.Editor edit = routePrefs.edit().putString("name", n).putString("spawn", p).putString("steps", s);
            if (bind) {
                String selected = (String) plans.getSelectedItem();
                if (selected == null) { status.setText("请先选择已保存的动作方案。"); return; }
                String content = library().get(selected);
                if (content == null || ActionPlan.validate(content) != null) { status.setText("方案不存在或无效；没有保存。"); return; }
                String profile = getSharedPreferences("device_profile_v1", MODE_PRIVATE).getString("profile", "");
                if (!DeviceProfile.valid(profile)) { status.setText("请先记录完整的横屏设备配置；没有保存绑定。"); return; }
                edit.putString("action_name", selected).putString("action_snapshot", content).putString("profile_snapshot", profile);
            } else edit.remove("action_name").remove("action_snapshot").remove("profile_snapshot");
            boolean ok = edit.commit();
            if (ok) displayedRoute=readRoute();
            status.setText(ok ? (bind ? "已绑定方案快照，仅供人工核对；不可运行。" : "已保存路线文字，并清除旧绑定。") : "保存失败，请重新检查数据。");
        } catch (IllegalArgumentException e) { status.setText("方案数据无效；没有保存。"); }
    }
    private void inspectSaved() {
        try {
            RouteBinding.Status result = RouteBinding.check(routePrefs.getString("name", ""), routePrefs.getString("spawn", ""),
                    routePrefs.getString("steps", ""), routePrefs.getString("action_name", ""),
                    routePrefs.getString("action_snapshot", ""), library());
            switch (result) {
                case MATCHES_DRAFT:
                    RoutePreflight.Status preflight = RoutePreflight.check(result,
                            routePrefs.getString("profile_snapshot", ""),
                            getSharedPreferences("device_profile_v1", MODE_PRIVATE).getString("profile", ""));
                    if (preflight == RoutePreflight.Status.PROFILE_MISSING_OR_INVALID)
                        status.setText("设备配置缺失或无效；请记录配置并重新绑定。");
                    else if (preflight == RoutePreflight.Status.PROFILE_CHANGED)
                        status.setText("设备配置已改变；请人工核对并重新绑定。");
                    else status.setText("本地配置一致，仍需人工核对；路线、急停和游戏运行均未验证，不可执行。");
                    break;
                case PLAN_CHANGED: status.setText("绑定方案已修改；请人工核对并重新绑定。"); break;
                case PLAN_MISSING: status.setText("绑定方案已删除或不存在；请重新选择。"); break;
                case ROUTE_INCOMPLETE: status.setText("已保存路线信息不完整。"); break;
                case INVALID_SNAPSHOT: status.setText("绑定快照无效；请重新核对。"); break;
                default: status.setText("没有有效的方案绑定。");
            }
        } catch (IllegalArgumentException e) { status.setText("方案数据损坏；不能核对，保留原数据。"); }
    }
    private String[] readRoute() {
        String[] result=new String[ROUTE_KEYS.length]; for (int i=0;i<ROUTE_KEYS.length;i++) result[i]=routePrefs.getString(ROUTE_KEYS[i],""); return result;
    }
    private void reloadSavedRoute() {
        String[] saved=readRoute(); name.setText(saved[0]); spawn.setText(saved[1]); steps.setText(saved[2]); displayedRoute=saved;
        refreshPlans(); status.setText("已重新载入路线文字；请核对绑定、设备和检查点。");
    }
    @Override protected void onResume() {
        super.onResume();
        if (displayedRoute!=null && !Arrays.equals(displayedRoute,readRoute())) status.setText("已保存路线已变化，本页旧文字未覆盖；请重新载入并核对。");
    }
    private EditText field(LinearLayout root, String hint, int maxLength, boolean multiline) {
        EditText input = new EditText(this); input.setHint(hint);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        if (multiline) { input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE); input.setMinLines(5); input.setGravity(android.view.Gravity.TOP); }
        else input.setSingleLine(true);
        root.addView(input); return input;
    }
}
