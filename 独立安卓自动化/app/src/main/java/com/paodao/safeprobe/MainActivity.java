package com.paodao.safeprobe;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Foreground-only diagnostic screen. Not an autonomous runner. */
public final class MainActivity extends Activity {
    TextView target;
    private TextView status;
    private TextView touchStatus;
    private boolean visible;
    private final TouchLedger ledger = new TouchLedger();
    private TouchObservation pendingObservation;
    private GestureRecorder recorder;
    private boolean recording;
    private TextView recordStatus;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24, 24, 24, 24);
        TextView explanation = new TextView(this);
        explanation.setText("离线安全验证：仅在此页面手动测试单次短点击或短滑动。不可用于游戏；急停和跑刀尚未实现。");
        root.addView(explanation);
        Button route = new Button(this); route.setText("编辑路线草稿（仅保存，不执行）");
        route.setOnClickListener(v -> startActivity(new Intent(this, RouteDraftActivity.class)));
        root.addView(route);
        Button actions = new Button(this); actions.setText("配置动作草稿（仅保存，不执行）");
        actions.setOnClickListener(v -> startActivity(new Intent(this, ActionDraftActivity.class)));
        root.addView(actions);
        Button transfer = new Button(this); transfer.setText("备份或恢复动作方案");
        transfer.setOnClickListener(v -> startActivity(new Intent(this, PlanTransferActivity.class)));
        root.addView(transfer);
        Button simulation = new Button(this); simulation.setText("逐步模拟动作（不执行）");
        simulation.setOnClickListener(v -> startActivity(new Intent(this, SimulationActivity.class)));
        root.addView(simulation);
        Button settings = new Button(this); settings.setText("打开无障碍设置（由你选择是否启用）");
        settings.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(settings);
        Button lock = new Button(this); lock.setText("锁定后续测试手势（不取消当前手势）");
        root.addView(lock);
        lock.setOnClickListener(v -> {
            boolean wasConnected = ProbeService.lockFurtherDispatch();
            pendingObservation = null;
            report(wasConnected ? "已锁定后续派发；当前手势可能仍在进行，不能证明松手。"
                    : "服务未连接，没有动作可锁定。此按钮不是实机急停。");
        });
        Button once = new Button(this); once.setText("在下方测试区点击一次");
        root.addView(once);
        Button swipe = new Button(this); swipe.setText("在下方测试区滑动一次（500毫秒）");
        root.addView(swipe);
        EditText stepNumber = new EditText(this); stepNumber.setSingleLine(true);
        stepNumber.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        stepNumber.setHint("草稿步骤序号（从1开始）"); root.addView(stepNumber);
        Button draftStep = new Button(this); draftStep.setText("在测试区执行草稿中的单步"); root.addView(draftStep);
        Button recordStart = new Button(this); recordStart.setText("开始录制测试区动作"); root.addView(recordStart);
        Button recordStop = new Button(this); recordStop.setText("结束录制"); root.addView(recordStop);
        Button recordEdit = new Button(this); recordEdit.setText("将录制结果带入编辑器"); root.addView(recordEdit);
        recordStatus = new TextView(this); recordStatus.setText("未录制。仅记录本页测试区；离开或重建页面可能丢失未保存结果。"); root.addView(recordStatus);
        recordStart.setOnClickListener(v -> {
            if (ProbeService.isBusy()) { recordStatus.setText("有测试手势进行中，不能开始录制。"); return; }
            if (recorder != null && recorder.size() > 0) {
                new android.app.AlertDialog.Builder(this).setMessage("开始新录制会丢弃当前尚未送入编辑器的结果，是否继续？")
                    .setNegativeButton("取消", null).setPositiveButton("开始", (dialog, which) -> beginRecording()).show();
            } else beginRecording();
        });
        recordStop.setOnClickListener(v -> {
            if (recorder != null) recorder.cancel(); recording = false;
            recordStatus.setText("录制已停止；" + (recorder == null ? 0 : recorder.size()) + "步。可带入编辑器并手动保存。");
        });
        recordEdit.setOnClickListener(v -> {
            if (recording) { recordStatus.setText("请先结束录制。"); return; }
            if (recorder == null || recorder.size() == 0) { recordStatus.setText("没有录制结果。"); return; }
            Intent intent = new Intent(this, ActionDraftActivity.class);
            intent.putExtra("recorded_draft", recorder.draft()); startActivity(intent);
        });
        status = new TextView(this); status.setText("尚未测试。无障碍服务需由用户启用。"); root.addView(status);
        touchStatus = new TextView(this); touchStatus.setText("页面触点事件：尚无"); root.addView(touchStatus);
        target = new TextView(this); target.setText("测试区"); target.setGravity(Gravity.CENTER);
        target.setBackgroundColor(0xffcceee3);
        root.addView(target, new LinearLayout.LayoutParams(-1, 300));
        target.setOnTouchListener((v, event) -> {
            int type = event.getActionMasked();
            if (recording && recorder != null) {
                if (type == MotionEvent.ACTION_DOWN) {
                    boolean started = recorder.start((int) event.getX(), (int) event.getY(), target.getWidth(), target.getHeight(), event.getEventTime());
                    if (!started) recordStatus.setText("不能开始本步：坐标无效或已达100步上限。");
                } else if (type == MotionEvent.ACTION_MOVE)
                    recorder.move((int) event.getX(), (int) event.getY(), target.getWidth(), target.getHeight());
                else if (type == MotionEvent.ACTION_POINTER_DOWN || type == MotionEvent.ACTION_POINTER_UP) recorder.invalidate();
                else if (type == MotionEvent.ACTION_CANCEL) { recorder.cancel(); recordStatus.setText("本步已取消，未记录。"); }
                else if (type == MotionEvent.ACTION_UP) {
                    String captured = recorder.end((int) event.getX(), (int) event.getY(), target.getWidth(), target.getHeight(), event.getEventTime());
                    recordStatus.setText(captured == null ? "本步无效，未记录。" : "已记录第 " + recorder.size() + " 步：" + captured);
                }
            }
            if (type == MotionEvent.ACTION_DOWN || type == MotionEvent.ACTION_POINTER_DOWN)
                ledger.down(event.getPointerId(event.getActionIndex()));
            else if (type == MotionEvent.ACTION_MOVE) ledger.move();
            else if (type == MotionEvent.ACTION_UP || type == MotionEvent.ACTION_POINTER_UP)
                ledger.up(event.getPointerId(event.getActionIndex()));
            else if (type == MotionEvent.ACTION_CANCEL) ledger.cancel();
            renderTouchEvents();
            return true;
        });
        once.setOnClickListener(v -> {
            if (recording) { report("请先结束录制，再测试手势。"); return; }
            if (!ProbeService.available()) { report("服务未启用；未发出点击。"); return; }
            int[] p = new int[2]; target.getLocationOnScreen(p);
            TouchObservation before = TouchObservation.capture(ledger);
            boolean accepted = ProbeService.tapOwnTarget(this, p[0] + target.getWidth()/2, p[1] + target.getHeight()/2);
            if (accepted) pendingObservation = before;
            if (!accepted) report("未发出点击：页面不可见、手势进行中或服务不可用。");
        });
        swipe.setOnClickListener(v -> {
            if (recording) { report("请先结束录制，再测试手势。"); return; }
            int[] p = new int[2]; target.getLocationOnScreen(p);
            int y = p[1] + target.getHeight() / 2;
            TouchObservation before = TouchObservation.capture(ledger);
            boolean accepted = ProbeService.swipeOwnTarget(this, p[0] + target.getWidth() / 4, y,
                    p[0] + target.getWidth() * 3 / 4, y);
            if (accepted) pendingObservation = before;
            if (!accepted) report("未发出滑动：测试区不可见、服务不可用或已锁定。");
        });
        draftStep.setOnClickListener(v -> {
            if (recording) { report("请先结束录制，再测试手势。"); return; }
            String saved = getSharedPreferences("action_draft_v1", MODE_PRIVATE).getString("actions", "");
            try {
                int index = Integer.parseInt(stepNumber.getText().toString()) - 1;
                CompiledPlan plan = CompiledPlan.compile(saved);
                if (index < 0 || index >= plan.size()) { report("步骤序号超出草稿范围。"); return; }
                int[] p = new int[2]; target.getLocationOnScreen(p);
                ProbeActionMapper.Gesture g = ProbeActionMapper.map(plan.action(index), p[0], p[1], target.getWidth(), target.getHeight());
                TouchObservation before = TouchObservation.capture(ledger);
                boolean accepted = g.swipe ? ProbeService.swipeOwnTarget(this, g.x1, g.y1, g.x2, g.y2)
                        : ProbeService.tapOwnTarget(this, g.x1, g.y1);
                if (accepted) pendingObservation = before;
                report(accepted ? "已向系统提交单个测试手势；请核对页面事件。不会自动执行下一步。" : "未提交：测试区未完整可见、服务不可用或动作已锁定。");
            } catch (IllegalArgumentException error) { report("不能测试：" + error.getMessage()); }
        });
        ScrollView scroll = new ScrollView(this); scroll.addView(root); setContentView(scroll);
    }
    @Override protected void onResume() { super.onResume(); visible = true; }
    @Override protected void onPause() {
        visible = false; ProbeService.activityPaused();
        if (recording) { recording = false; if (recorder != null) recorder.cancel(); }
        super.onPause();
    }
    private void beginRecording() {
        if (ProbeService.isBusy()) { recordStatus.setText("有测试手势进行中，不能开始录制。"); return; }
        recorder = new GestureRecorder(); recording = true;
        recordStatus.setText("录制中：仅记录测试区；滑动只记录起点和终点。完成后请先结束录制。");
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        // This blocks further dispatch if focus is lost mid-gesture; it cannot cancel the gesture.
        if (!hasFocus) ProbeService.activityPaused();
    }
    boolean isProbeVisible() { return visible && hasWindowFocus() && !isFinishing(); }
    private void renderTouchEvents() {
        touchStatus.setText("本页面事件：ACTIVE=" + ledger.activeCount() + " DOWN=" + ledger.downCount()
                + " MOVE=" + ledger.moveCount() + " UP=" + ledger.upCount()
                + " CANCEL=" + ledger.cancelCount() + " 异常=" + ledger.unknownCount()
                + "\n仅表示页面收到的事件，不代表系统实时触点。");
    }
    void probeCallback(boolean completed) {
        TouchObservation snapshot = pendingObservation;
        pendingObservation = null;
        if (!visible) return;
        String callback = completed ? "系统回调：完成。" : "系统回调：取消，后续派发已锁定。";
        if (snapshot == null) { report(callback + "没有可用的事件基线。不能判断松手。"); return; }
        TouchObservation.Result result = snapshot.compare(ledger);
        String observed = result == TouchObservation.Result.OBSERVED_PAIR ? "本页观察到一对DOWN/UP。"
                : result == TouchObservation.Result.INCOMPLETE ? "本页事件不完整。" : "本页事件有取消或其他干扰。";
        report(callback + observed + "不能确认事件来源或系统触点，也不代表急停通过。");
    }
    void report(String message) { if (visible) status.setText(message); }
}
