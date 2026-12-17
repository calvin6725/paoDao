package com.paodao.safeprobe;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputFilter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** A private, human-readable plan. It has no execution or gesture capability. */
public final class RouteDraftActivity extends Activity {
    private static final String PREFS = "route_draft_v1";
    private EditText name, spawn, steps;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24, 24, 24, 24);
        TextView notice = new TextView(this);
        notice.setText("路线草稿仅供记录，不会录制、识别或执行游戏动作。保存会覆盖上次草稿；卸载应用会删除数据。");
        root.addView(notice);
        name = field(root, "路线名称", 80, false);
        spawn = field(root, "出生点描述", 160, false);
        steps = field(root, "路线步骤（每行一项）", 8000, true);
        SharedPreferences saved = getSharedPreferences(PREFS, MODE_PRIVATE);
        name.setText(saved.getString("name", ""));
        spawn.setText(saved.getString("spawn", ""));
        steps.setText(saved.getString("steps", ""));
        Button save = new Button(this); save.setText("保存草稿"); root.addView(save);
        status = new TextView(this); root.addView(status);
        save.setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String p = spawn.getText().toString().trim();
            String s = steps.getText().toString().trim();
            if (n.isEmpty() || p.isEmpty() || s.isEmpty()) {
                status.setText("请填写路线名称、出生点和步骤；没有保存。"); return;
            }
            boolean ok = saved.edit().putString("name", n).putString("spawn", p)
                    .putString("steps", s).commit();
            status.setText(ok ? "已保存在此设备的应用私有存储中。草稿不可执行。" : "保存失败；请重试。");
        });
        scroll.addView(root); setContentView(scroll);
    }

    private EditText field(LinearLayout root, String hint, int maxLength, boolean multiline) {
        EditText input = new EditText(this); input.setHint(hint);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        if (multiline) { input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE); input.setMinLines(5); input.setGravity(android.view.Gravity.TOP); }
        else input.setSingleLine(true);
        root.addView(input); return input;
    }
}
