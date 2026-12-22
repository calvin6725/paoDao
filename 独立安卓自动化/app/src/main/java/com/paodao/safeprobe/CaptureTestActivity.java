package com.paodao.safeprobe;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** User-visible capture target only. No capture, persistence, device actions or access to the game. */
public final class CaptureTestActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TextView indicator;
    private boolean animated=true,phase;
    private final Runnable tick=new Runnable() {
        @Override public void run() {
            if (!animated) return;
            phase=!phase; render(); handler.postDelayed(this,500);
        }
    };
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state!=null) { animated=state.getBoolean("animated",true); phase=state.getBoolean("phase",false); }
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView hint=new TextView(this);
        hint.setText("安全采集测试：固定标记用于裁剪模板；下方色块可变或静止。仅在本应用内显示，不执行操作。采集完请按系统返回键查看结果。"); root.addView(hint);
        TextView target=new TextView(this); target.setText("◆ 安全测试 ◆\n蓝绿标记 2468"); target.setTextSize(24);
        target.setTextColor(0xff123654); target.setGravity(Gravity.CENTER); target.setBackgroundColor(0xffc4eee2);
        root.addView(target,new LinearLayout.LayoutParams(-1,240));
        TextView caption=new TextView(this); caption.setText("下方是变化区，不要把它选进模板或搜索区域："); root.addView(caption);
        indicator=new TextView(this); indicator.setTextSize(20); indicator.setGravity(Gravity.CENTER);
        root.addView(indicator,new LinearLayout.LayoutParams(-1,140));
        Button still=new Button(this); still.setText("静止画面"); root.addView(still);
        Button moving=new Button(this); moving.setText("变化画面"); root.addView(moving);
        still.setOnClickListener(v -> { animated=false; handler.removeCallbacks(tick); render(); });
        moving.setOnClickListener(v -> { animated=true; handler.removeCallbacks(tick); render(); handler.postDelayed(tick,500); });
        setContentView(root); render();
    }
    private void render() {
        if (!animated) { indicator.setText("静止模式"); indicator.setBackgroundColor(0xffffe3a6); }
        else if (phase) { indicator.setText("变化模式 ●"); indicator.setBackgroundColor(0xffffc8b8); }
        else { indicator.setText("变化模式 ■"); indicator.setBackgroundColor(0xffbddbff); }
    }
    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(tick); if (animated) handler.postDelayed(tick,500); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("animated",animated); out.putBoolean("phase",phase); super.onSaveInstanceState(out);
    }
}
