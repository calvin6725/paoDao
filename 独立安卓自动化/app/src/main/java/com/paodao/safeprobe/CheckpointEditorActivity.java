package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Saves human-authored labels against an exact saved route snapshot, never executes. */
public final class CheckpointEditorActivity extends Activity {
    private EditText input;
    private TextView status;
    private SharedPreferences prefs;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); prefs=getSharedPreferences("checkpoint_draft_v1",MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView help=new TextView(this); help.setText("为每一步动作填写一行：前画面 -> 后画面。行数须等于动作步数。仅作为人工文字模拟假设，不做画面识别或游戏动作。请先保存路线绑定及设备配置；修改或恢复路线后需重新核对。路线备份不含这些检查点。"); root.addView(help);
        input=new EditText(this); input.setHint("出生点 -> 道路\n道路 -> 门口"); input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setGravity(Gravity.TOP); input.setMinLines(8); input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(CheckpointPlan.MAX_TEXT)});
        input.setText(prefs.getString("text","")); root.addView(input);
        Button save=new Button(this); save.setText("核对并保存检查点"); root.addView(save);
        Button remove=new Button(this); remove.setText("删除已保存检查点"); root.addView(remove);
        status=new TextView(this); root.addView(status);
        save.setOnClickListener(v -> save());
        remove.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("删除已保存检查点？路线和动作不受影响，可重新手填模拟；编辑框文字不会清空。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(dialog,which) -> {
                    boolean ok=prefs.edit().remove("archive").remove("text").commit();
                    status.setText(ok ? "已删除保存的检查点，编辑框文字未清空。" : "删除失败，请重新检查。");
                }).show());
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll);
        if (prefs.contains("archive")) {
            try { SavedRouteContext r=SavedRouteContext.read(this);
                status.setText(r.archive.equals(prefs.getString("archive","")) ? "显示已保存检查点；请自行核对内容。" : "显示旧检查点；路线已变化，须重新核对后保存。");
            } catch (IllegalArgumentException e) { status.setText("无法核对已保存路线；旧检查点保留在编辑框中。"); }
        }
    }
    private void save() {
        try {
            SavedRouteContext route=SavedRouteContext.read(this); String text=input.getText().toString();
            CheckpointPlan plan=CheckpointPlan.parse(text,route.actions);
            boolean ok=prefs.edit().putString("archive",route.archive).putString("text",text).commit();
            status.setText(ok ? "已保存 "+plan.size()+" 步检查点，仅供文字模拟；不会识别或执行。" : "保存失败，请重新检查。");
        } catch (IllegalArgumentException e) { status.setText("未保存："+e.getMessage()); }
    }
}
