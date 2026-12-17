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

/** Local action library editor. Nothing here executes gestures. */
public final class ActionDraftActivity extends Activity {
    private SharedPreferences prefs;
    private EditText name, actions;
    private Spinner selector;
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("action_draft_v1", MODE_PRIVATE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL); layout.setPadding(24, 24, 24, 24);
        TextView help = new TextView(this);
        help.setText("本机动作方案，最多20份。每行一条：\nTAP 50 50\nSWIPE 20 80 80 20 500\nWAIT 1000\n坐标百分比、时间毫秒。不会自动执行；卸载应用会删除方案。");
        layout.addView(help);
        selector = new Spinner(this); layout.addView(selector);
        Button load = new Button(this); load.setText("加载选中方案到编辑框"); layout.addView(load);
        Button delete = new Button(this); delete.setText("删除选中方案"); layout.addView(delete);
        name = new EditText(this); name.setHint("方案名称（最多40字）"); name.setSingleLine(true);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        name.setText(prefs.getString("selected_name", "")); layout.addView(name);
        actions = new EditText(this);
        actions.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        actions.setMinLines(8); actions.setGravity(android.view.Gravity.TOP);
        actions.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8000)});
        String recorded = getIntent().getStringExtra("recorded_draft");
        actions.setText(recorded != null ? recorded : prefs.getString("actions", "")); layout.addView(actions);
        Button save = new Button(this); save.setText("校验并保存方案"); layout.addView(save);
        status = new TextView(this); layout.addView(status);
        save.setOnClickListener(v -> {
            try {
                ActionLibrary lib = readLibrary();
                String n = name.getText().toString().trim(), input = actions.getText().toString();
                // Validate before asking about replacement or changing saved data.
                boolean exists = !n.isEmpty() && lib.names().contains(n);
                lib.put(n, input);
                if (exists) new AlertDialog.Builder(this).setMessage("将覆盖同名方案，是否继续？")
                        .setNegativeButton("取消", null).setPositiveButton("覆盖", (d, w) -> persist(lib, n, input)).show();
                else persist(lib, n, input);
            } catch (IllegalArgumentException e) { status.setText(e.getMessage() + "；未保存。"); }
        });
        load.setOnClickListener(v -> {
            String chosen = (String) selector.getSelectedItem();
            if (chosen == null) { status.setText("没有已保存的方案。"); return; }
            new AlertDialog.Builder(this).setMessage("加载会替换编辑框中尚未保存的内容，是否继续？")
                    .setNegativeButton("取消", null).setPositiveButton("加载", (d, w) -> loadPlan(chosen)).show();
        });
        delete.setOnClickListener(v -> {
            String chosen = (String) selector.getSelectedItem();
            if (chosen == null) { status.setText("没有已保存的方案。"); return; }
            new AlertDialog.Builder(this).setMessage("确定删除选中的方案？此操作不可撤销。")
                    .setNegativeButton("取消", null).setPositiveButton("删除", (d, w) -> deletePlan(chosen)).show();
        });
        ScrollView scroll = new ScrollView(this); scroll.addView(layout); setContentView(scroll);
        refresh();
    }
    private ActionLibrary readLibrary() {
        if (prefs.contains("library")) return ActionLibrary.decode(prefs.getString("library", ""));
        ActionLibrary library = new ActionLibrary();
        String legacy = prefs.getString("actions", "");
        if (!legacy.isEmpty()) {
            try { library.put("旧版草稿", legacy); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("旧草稿无效，请先复制备份，未覆盖原数据"); }
        }
        return library;
    }
    private void persist(ActionLibrary lib, String selected, String input) {
        try {
            boolean ok = prefs.edit().putString("library", lib.encode()).putString("actions", input)
                    .putString("selected_name", selected).commit();
            status.setText(ok ? "已保存在本机；此方案可用于本应用内单步测试。" : "保存失败，请重试。");
            if (ok) refresh();
        } catch (IllegalArgumentException e) { status.setText(e.getMessage() + "；未保存。"); }
    }
    private void loadPlan(String chosen) {
        try {
            ActionLibrary lib = readLibrary(); String content = lib.get(chosen);
            if (content == null) { status.setText("方案不存在。"); return; }
            boolean ok = prefs.edit().putString("library", lib.encode()).putString("actions", content)
                    .putString("selected_name", chosen).commit();
            if (ok) { name.setText(chosen); actions.setText(content); status.setText("已加载方案；未执行任何动作。"); }
            else status.setText("加载失败；未改写编辑框。");
        } catch (IllegalArgumentException e) { status.setText(e.getMessage() + "；未加载。"); }
    }
    private void deletePlan(String chosen) {
        try {
            ActionLibrary lib=readLibrary();
            String deletedContent = lib.get(chosen);
            if (!lib.remove(chosen)) { status.setText("方案不存在。"); return; }
            SharedPreferences.Editor edit=prefs.edit().putString("library", lib.encode());
            String selected = prefs.getString("selected_name", "");
            boolean legacySelected = selected.isEmpty() && chosen.equals("旧版草稿")
                    && deletedContent.equals(prefs.getString("actions", ""));
            if (chosen.equals(selected) || legacySelected) {
                edit.remove("actions").remove("selected_name");
            }
            boolean ok=edit.commit();
            status.setText(ok ? "已删除方案；编辑框中的内容未清除。" : "删除失败，请重试。");
            if (ok) refresh();
        } catch (IllegalArgumentException e) { status.setText(e.getMessage() + "；未删除。"); }
    }
    private void refresh() {
        try {
            List<String> names=readLibrary().names();
            ArrayAdapter<String> adapter=new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, names);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); selector.setAdapter(adapter);
            String current=prefs.getString("selected_name", "");
            int index=names.indexOf(current); if(index >= 0) selector.setSelection(index);
        } catch (IllegalArgumentException e) { status.setText(e.getMessage() + "；保留现有数据。"); }
    }
}
