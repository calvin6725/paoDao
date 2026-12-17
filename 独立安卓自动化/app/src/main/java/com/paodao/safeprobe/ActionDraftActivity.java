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

/** Configures a single local draft. Intentionally no action executor. */
public final class ActionDraftActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL); layout.setPadding(24, 24, 24, 24);
        TextView help = new TextView(this);
        help.setText("动作草稿：每行一条。坐标用 0–100 百分比；时间单位毫秒。\nTAP 50 50\nSWIPE 20 80 80 20 500\nWAIT 1000\n只保存不执行，不代表游戏路线有效。保存将覆盖旧草稿。");
        layout.addView(help);
        EditText actions = new EditText(this);
        actions.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        actions.setMinLines(8); actions.setGravity(android.view.Gravity.TOP);
        actions.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8000)});
        SharedPreferences prefs = getSharedPreferences("action_draft_v1", MODE_PRIVATE);
        actions.setText(prefs.getString("actions", ""));
        layout.addView(actions);
        Button save = new Button(this); save.setText("校验并保存动作草稿"); layout.addView(save);
        TextView status = new TextView(this); layout.addView(status);
        save.setOnClickListener(v -> {
            String input = actions.getText().toString();
            String error = ActionPlan.validate(input);
            if (error != null) { status.setText(error + "；未保存。"); return; }
            boolean ok = prefs.edit().putString("actions", input).commit();
            status.setText(ok ? "已保存到本机应用私有存储；无法执行。" : "保存失败；请重试。");
        });
        ScrollView scroll = new ScrollView(this); scroll.addView(layout); setContentView(scroll);
    }
}
