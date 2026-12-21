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

/** Manually entered profile; no reading phone identifiers or game state. */
public final class DeviceProfileActivity extends Activity {
    @Override protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        SharedPreferences prefs = getSharedPreferences("device_profile_v1", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView note = new TextView(this);
        note.setText("手动记录游戏横屏配置：这不是设备测量或验证。不要填写账号、手机号等隐私信息；修改后路线需重新核对。"); root.addView(note);
        EditText width = field(root, "横屏宽度（像素）", 5, true);
        EditText height = field(root, "横屏高度（像素）", 5, true);
        EditText version = field(root, "游戏版本", 64, false);
        EditText layout = field(root, "键位布局标识", 64, false);
        EditText sensitivity = field(root, "灵敏度记录", 64, false);
        String existing = prefs.getString("profile", "");
        if (DeviceProfile.valid(existing)) {
            String[] p=existing.split("\\|", -1); width.setText(p[1]); height.setText(p[2]);
            version.setText(p[3]); layout.setText(p[4]); sensitivity.setText(p[5]);
        }
        TextView status = new TextView(this); root.addView(status);
        if (!existing.isEmpty() && !DeviceProfile.valid(existing)) status.setText("已存配置格式无效；不会自动覆盖，请人工核对。");
        Button save = new Button(this); save.setText("保存设备配置"); root.addView(save);
        save.setOnClickListener(v -> {
            try {
                String profile=DeviceProfile.create(width.getText().toString(),height.getText().toString(),version.getText().toString(),layout.getText().toString(),sensitivity.getText().toString());
                boolean ok=prefs.edit().putString("profile",profile).commit();
                status.setText(ok ? "已保存手填配置；不代表已验证。" : "保存失败，请重新检查。");
            } catch (IllegalArgumentException e) { status.setText(e.getMessage() + "；未保存。"); }
        });
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll);
    }
    private EditText field(LinearLayout root, String hint, int limit, boolean numeric) {
        EditText e=new EditText(this); e.setHint(hint); e.setSingleLine(true);
        if (numeric) e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)}); root.addView(e); return e;
    }
}
