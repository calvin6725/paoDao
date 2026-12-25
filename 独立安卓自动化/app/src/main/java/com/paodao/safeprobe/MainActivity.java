package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground-only diagnostic screen. Not an autonomous runner. */
public final class MainActivity extends Activity {
    private static final int TRACE_EXPORT=61;
    private final ExecutorService traceWriter=Executors.newSingleThreadExecutor();
    private String pendingTraceExport;
    TextView target;
    private TextView status;
    private TextView touchStatus, traceStatus;
    private final TouchTrace trace=new TouchTrace();
    private boolean visible;
    private final TouchLedger ledger = new TouchLedger();
    private TouchObservation pendingObservation;
    private TouchReleaseCheck pendingRelease;
    private final android.os.Handler releaseHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable releaseDeadline;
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
        Button profile = new Button(this); profile.setText("记录设备和游戏布局配置");
        profile.setOnClickListener(v -> startActivity(new Intent(this, DeviceProfileActivity.class)));
        root.addView(profile);
        Button route = new Button(this); route.setText("编辑路线草稿（仅保存，不执行）");
        route.setOnClickListener(v -> startActivity(new Intent(this, RouteDraftActivity.class)));
        root.addView(route);
        Button actions = new Button(this); actions.setText("配置动作草稿（仅保存，不执行）");
        actions.setOnClickListener(v -> startActivity(new Intent(this, ActionDraftActivity.class)));
        root.addView(actions);
        Button routeTransfer = new Button(this); routeTransfer.setText("备份或恢复路线草稿");
        routeTransfer.setOnClickListener(v -> startActivity(new Intent(this, RouteTransferActivity.class)));
        root.addView(routeTransfer);
        Button transfer = new Button(this); transfer.setText("备份或恢复动作方案");
        transfer.setOnClickListener(v -> startActivity(new Intent(this, PlanTransferActivity.class)));
        root.addView(transfer);
        Button capture = new Button(this); capture.setText("单次屏幕采集诊断（需系统授权）");
        capture.setOnClickListener(v -> startActivity(new Intent(this, CaptureProbeActivity.class))); root.addView(capture);
        Button imageMatch = new Button(this); imageMatch.setText("离线图片匹配诊断（不执行）");
        imageMatch.setOnClickListener(v -> startActivity(new Intent(this, ImageMatchActivity.class)));
        root.addView(imageMatch);
        Button checkpoints = new Button(this); checkpoints.setText("模拟画面检查点（不执行）");
        checkpoints.setOnClickListener(v -> startActivity(new Intent(this, CheckpointSimulationActivity.class)));
        root.addView(checkpoints);
        Button simulation = new Button(this); simulation.setText("逐步模拟动作（不执行）");
        simulation.setOnClickListener(v -> startActivity(new Intent(this, SimulationActivity.class)));
        root.addView(simulation);
        Button settings = new Button(this); settings.setText("打开无障碍设置（由你选择是否启用）");
        settings.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(settings);
        TextView targetHint=new TextView(this);
        targetHint.setText("下方为本应用测试区。请保持整个测试区可见；仅手动单次测试，不会控制游戏。"); root.addView(targetHint);
        target = new TextView(this); target.setText("本应用测试区"); target.setGravity(Gravity.CENTER);
        target.setBackgroundColor(0xffcceee3);
        root.addView(target, new LinearLayout.LayoutParams(-1, 300));
        Button lock = new Button(this); lock.setText("锁定后续测试手势（不取消当前手势）");
        root.addView(lock);
        lock.setOnClickListener(v -> {
            markTrace(TouchTrace.Kind.LOCK_REQUESTED);
            boolean wasConnected = ProbeService.lockFurtherDispatch();
            markTrace(wasConnected ? TouchTrace.Kind.LOCK_APPLIED_TO_INSTANCE : TouchTrace.Kind.LOCK_NO_INSTANCE);
            report(wasConnected ? "已锁定后续派发；当前手势可能仍在进行，不能证明松手。"
                    : "服务未连接，没有动作可锁定。此按钮不是实机急停。");
        });
        Button once = new Button(this); once.setText("在上方测试区点击一次");
        root.addView(once);
        Button swipe = new Button(this); swipe.setText("在上方测试区滑动一次（500毫秒）");
        root.addView(swipe);
        Button hold = new Button(this); hold.setText("在上方测试区原地按住一次（1500毫秒，中途自动锁定）");
        root.addView(hold);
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
        Button clearTrace=new Button(this); clearTrace.setText("清空本页事件轨迹（不重置触点计数）"); root.addView(clearTrace);
        Button exportTrace=new Button(this); exportTrace.setText("导出本页事件轨迹快照"); root.addView(exportTrace);
        traceStatus=new TextView(this); traceStatus.setText("本页轨迹为空；仅内存保存最近32条，不记录坐标，不能证明系统触点或急停。");
        exportTrace.setOnClickListener(v -> confirmTraceExport());
        clearTrace.setOnClickListener(v -> {
            if (ledger.activeCount()!=0 || ProbeService.isBusy() || ProbeService.isLocked()) { report("本页有触点、服务忙碌或已锁定，不能清空轨迹；锁定不代表在途手势已结束。"); return; }
            trace.clear(); renderTrace();
        });
        root.addView(traceStatus);
        target.setOnTouchListener((v, event) -> {
            int type = event.getActionMasked();
            int unknownBefore=ledger.unknownCount();
            int count=event.getPointerCount(), index=event.getActionIndex();
            int[] pointerIds=null;
            if (count>0 && count<=32) {
                pointerIds=new int[count]; for (int i=0;i<count;i++) pointerIds[i]=event.getPointerId(i);
            }
            boolean pointerAction=type==MotionEvent.ACTION_DOWN || type==MotionEvent.ACTION_POINTER_DOWN || type==MotionEvent.ACTION_UP || type==MotionEvent.ACTION_POINTER_UP;
            int actionId=pointerAction && pointerIds!=null && index>=0 && index<count ? pointerIds[index] : -1;
            if (type == MotionEvent.ACTION_DOWN || type == MotionEvent.ACTION_POINTER_DOWN)
                ledger.down(actionId,pointerIds,type==MotionEvent.ACTION_DOWN);
            else if (type == MotionEvent.ACTION_MOVE) ledger.move(pointerIds);
            else if (type == MotionEvent.ACTION_UP || type == MotionEvent.ACTION_POINTER_UP)
                ledger.up(actionId,pointerIds,type==MotionEvent.ACTION_UP);
            else if (type == MotionEvent.ACTION_CANCEL) ledger.cancel();
            else ledger.invalid();
            if (recording && recorder != null) {
                if (ledger.unknownCount()!=unknownBefore) {
                    recorder.rejectEvent(type==MotionEvent.ACTION_UP || type==MotionEvent.ACTION_CANCEL);
                    recordStatus.setText("触点事件异常，本步作废；未记录动作。");
                } else if (type == MotionEvent.ACTION_DOWN) {
                    boolean started = recorder.start((int) event.getX(), (int) event.getY(), target.getWidth(), target.getHeight(), event.getEventTime());
                    if (!started) recordStatus.setText("不能开始本步：坐标无效或已达100步上限。");
                } else if (type == MotionEvent.ACTION_MOVE) {
                    for (int h=0;h<event.getHistorySize();h++)
                        recorder.move((int)event.getHistoricalX(0,h),(int)event.getHistoricalY(0,h),target.getWidth(),target.getHeight(),event.getHistoricalEventTime(h));
                    recorder.move((int)event.getX(),(int)event.getY(),target.getWidth(),target.getHeight(),event.getEventTime());
                }
                else if (type == MotionEvent.ACTION_POINTER_DOWN || type == MotionEvent.ACTION_POINTER_UP) recorder.invalidate();
                else if (type == MotionEvent.ACTION_CANCEL) { recorder.cancel(); recordStatus.setText("本步已取消，未记录。"); }
                else if (type == MotionEvent.ACTION_UP) {
                    String captured = recorder.end((int) event.getX(), (int) event.getY(), target.getWidth(), target.getHeight(), event.getEventTime());
                    recordStatus.setText(captured == null ? "本步无效，未记录。" : "已记录第 " + recorder.size() + " 步：" + captured);
                }
            }
            TouchTrace.Kind kind=null;
            if (type == MotionEvent.ACTION_DOWN) kind=TouchTrace.Kind.DOWN;
            else if (type == MotionEvent.ACTION_POINTER_DOWN) kind=TouchTrace.Kind.POINTER_DOWN;
            else if (type == MotionEvent.ACTION_MOVE) kind=TouchTrace.Kind.MOVE;
            else if (type == MotionEvent.ACTION_POINTER_UP) kind=TouchTrace.Kind.POINTER_UP;
            else if (type == MotionEvent.ACTION_UP) kind=TouchTrace.Kind.UP;
            else if (type == MotionEvent.ACTION_CANCEL) kind=TouchTrace.Kind.CANCEL;
            else kind=TouchTrace.Kind.INVALID_EVENT;
            if (kind!=null) {
                if (pointerAction && actionId<0) kind=TouchTrace.Kind.INVALID_EVENT;
                trace.add(kind,pointerAction && actionId>=0 ? actionId : -1,ledger.activeCount(),event.getEventTime());
                if (ledger.unknownCount()!=unknownBefore && kind!=TouchTrace.Kind.INVALID_EVENT)
                    trace.add(TouchTrace.Kind.INVALID_EVENT,-1,ledger.activeCount(),event.getEventTime());
                renderTrace();
            }
            renderTouchEvents();
            observePendingRelease();
            return true;
        });
        once.setOnClickListener(v -> {
            if (recording) { report("请先结束录制，再测试手势。"); return; }
            markTrace(TouchTrace.Kind.REQUEST_TAP);
            ProbeGateSnapshot snapshot=markGateSnapshot();
            if (!ProbeService.available()) {
                markTrace(TouchTrace.Kind.DISPATCH_REJECTED);
                report("未发出点击；请求时进程内服务状态："+gateDescription(snapshot)+"。状态可能变化，不能证明系统触点或急停。"); return;
            }
            int[] p = new int[2]; target.getLocationOnScreen(p);
            TouchObservation before = TouchObservation.capture(ledger);
            long now=android.os.SystemClock.uptimeMillis();
            boolean accepted = ProbeService.tapOwnTarget(this, p[0] + target.getWidth()/2, p[1] + target.getHeight()/2);
            markTrace(accepted ? TouchTrace.Kind.DISPATCH_ACCEPTED : TouchTrace.Kind.DISPATCH_REJECTED);
            if (accepted) { pendingObservation = before; pendingRelease=TouchReleaseCheck.begin(before,now,1500); armReleaseDeadline(1500); }
            if (!accepted) report("未发出点击：页面不可见、手势进行中或服务不可用。");
        });
        swipe.setOnClickListener(v -> {
            if (recording) { report("请先结束录制，再测试手势。"); return; }
            markTrace(TouchTrace.Kind.REQUEST_SWIPE);
            markGateSnapshot();
            int[] p = new int[2]; target.getLocationOnScreen(p);
            int y = p[1] + target.getHeight() / 2;
            TouchObservation before = TouchObservation.capture(ledger);
            long now=android.os.SystemClock.uptimeMillis();
            boolean accepted = ProbeService.swipeOwnTarget(this, p[0] + target.getWidth() / 4, y,
                    p[0] + target.getWidth() * 3 / 4, y);
            markTrace(accepted ? TouchTrace.Kind.DISPATCH_ACCEPTED : TouchTrace.Kind.DISPATCH_REJECTED);
            if (accepted) { pendingObservation = before; pendingRelease=TouchReleaseCheck.begin(before,now,2000); armReleaseDeadline(2000); }
            if (!accepted) report("未发出滑动：测试区不可见、服务不可用或已锁定。");
        });
        hold.setOnClickListener(v -> {
            if (recording) { report("请先结束录制，再测试手势。"); return; }
            markTrace(TouchTrace.Kind.REQUEST_HOLD);
            markGateSnapshot();
            int[] p = new int[2]; target.getLocationOnScreen(p);
            TouchObservation before = TouchObservation.capture(ledger);
            long now=android.os.SystemClock.uptimeMillis();
            boolean accepted = ProbeService.holdOwnTarget(this, p[0]+target.getWidth()/2, p[1]+target.getHeight()/2);
            markTrace(accepted ? TouchTrace.Kind.DISPATCH_ACCEPTED : TouchTrace.Kind.DISPATCH_REJECTED);
            if (accepted) {
                pendingObservation = before; pendingRelease=TouchReleaseCheck.begin(before,now,3000); armReleaseDeadline(3000);
                armLockDuringHold();
            }
            if (!accepted) report("未发出按住：测试区不可见、服务不可用或已锁定。");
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
                markTrace(TouchTrace.Kind.REQUEST_DRAFT);
                markGateSnapshot();
                long now=android.os.SystemClock.uptimeMillis();
                boolean accepted = g.swipe ? ProbeService.swipeOwnTarget(this, g.x1, g.y1, g.x2, g.y2)
                        : ProbeService.tapOwnTarget(this, g.x1, g.y1);
                markTrace(accepted ? TouchTrace.Kind.DISPATCH_ACCEPTED : TouchTrace.Kind.DISPATCH_REJECTED);
                if (accepted) {
                    pendingObservation = before;
                    long timeout=g.swipe ? 2000 : 1500;
                    pendingRelease=TouchReleaseCheck.begin(before,now,timeout);
                    armReleaseDeadline(timeout);
                }
                report(accepted ? "已向系统提交单个测试手势；请核对页面事件。不会自动执行下一步。" : "未提交：测试区未完整可见、服务不可用或动作已锁定。");
            } catch (IllegalArgumentException error) { report("不能测试：" + error.getMessage()); }
        });
        ScrollView scroll = new ScrollView(this); scroll.addView(root); setContentView(scroll);
    }
    /** Record the instantaneous service-instance gate state; not the reason for a later decision. */
    private ProbeGateSnapshot markGateSnapshot() {
        ProbeGateSnapshot snapshot=ProbeService.gateSnapshot();
        TouchTrace.Kind kind;
        switch (snapshot) {
            case NO_INSTANCE: kind=TouchTrace.Kind.GATE_NO_INSTANCE; break;
            case LOCKED: kind=TouchTrace.Kind.GATE_LOCKED; break;
            case BUSY: kind=TouchTrace.Kind.GATE_BUSY; break;
            default: kind=TouchTrace.Kind.GATE_READY;
        }
        markTrace(kind); return snapshot;
    }
    private String gateDescription(ProbeGateSnapshot snapshot) {
        switch (snapshot) {
            case NO_INSTANCE: return "没有当前服务实例（不能区分未启用和断开）";
            case LOCKED: return "当前实例已锁定";
            case BUSY: return "当前实例忙碌";
            default: return "当前实例未锁定且不忙";
        }
    }
    private void confirmTraceExport() {
        if (ledger.activeCount()!=0 || ProbeService.isBusy()) { report("本页仍有活动触点或服务忙碌；请先结束测试再考虑导出。"); return; }
        new AlertDialog.Builder(this).setMessage("导出包含测试事件、系统运行时间和触点ID，不含坐标。切换文件选择器可能影响尚未结束的手势；仅在人工确认测试已结束后继续。文件未加密，提供方可能联网；请选择可信位置。快照不包含之后的事件。")
                .setNegativeButton("取消",null).setPositiveButton("选择位置",(dialog,which) -> {
                    if (ledger.activeCount()!=0 || ProbeService.isBusy()) { report("状态已变化，未导出。仅凭本页空闲无法证明系统已释放。"); return; }
                    pendingTraceExport=TouchTraceReport.create(trace,ledger,android.os.SystemClock.uptimeMillis());
                    try {
                        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"paodao-touch-trace.txt");
                        startActivityForResult(intent,TRACE_EXPORT);
                    } catch (ActivityNotFoundException error) { pendingTraceExport=null; report("系统没有文件选择器。"); }
                }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=TRACE_EXPORT) return;
        String snapshot=pendingTraceExport; pendingTraceExport=null;
        if (result!=RESULT_OK || data==null || data.getData()==null) return;
        if (snapshot==null) { status.setText("轨迹快照已丢失；目标文件可能为空，请检查。"); return; }
        Uri destination=data.getData(); byte[] bytes=snapshot.getBytes(StandardCharsets.UTF_8);
        traceWriter.execute(() -> {
            boolean ok=false;
            try (OutputStream out=getContentResolver().openOutputStream(destination,"wt")) {
                if (out==null) throw new IOException("Cannot open"); out.write(bytes); out.flush(); ok=true;
            } catch (IOException | RuntimeException error) { ok=false; }
            final boolean success=ok;
            runOnUiThread(() -> { if (!isDestroyed()) status.setText(success ? "轨迹快照已写入所选位置；不包含选择文件之后的事件。" : "导出失败；目标文件可能为空或不完整。"); });
        });
    }
    @Override protected void onDestroy() {
        if (releaseDeadline!=null) { releaseHandler.removeCallbacks(releaseDeadline); releaseDeadline=null; }
        pendingTraceExport=null; traceWriter.shutdownNow(); super.onDestroy();
    }
    @Override protected void onResume() { super.onResume(); visible = true; }
    @Override protected void onPause() {
        visible = false; ProbeService.activityPaused();
        trace.add(TouchTrace.Kind.PAGE_PAUSE,-1,ledger.activeCount(),android.os.SystemClock.uptimeMillis());
        if (traceStatus!=null) renderTrace();
        if (recording) { recording = false; if (recorder != null) recorder.cancel(); }
        super.onPause();
    }
    private void beginRecording() {
        if (ProbeService.isBusy()) { recordStatus.setText("有测试手势进行中，不能开始录制。"); return; }
        recorder = new GestureRecorder(); recording = true;
        recordStatus.setText("录制中：仅测试区；滑动仅保存直线起终点，明显弯曲、折返或事件异常将拒绝。无法检查未收到的事件。");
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
    private void renderTrace() {
        StringBuilder text=new StringBuilder("本页事件轨迹（系统运行毫秒，连续MOVE会合并；最多32条记录，丢弃原始事件 ").append(trace.discarded()).append(" 条）：\n");
        for (TouchTrace.Entry e:trace.entries()) {
            text.append(e.kind).append(" t=").append(e.firstTimeMs);
            if (e.count>1) text.append("..").append(e.timeMs).append(" 次数=").append(e.count);
            if (!e.timeValid) text.append(" [时间异常]");
            if (e.pointerId>=0) text.append(" id=").append(e.pointerId);
            text.append(" 本页活跃=").append(e.activeCount).append('\n');
        }
        text.append("仅本页观察，来源未认证；GATE 是请求时进程内状态快照，不证明之后状态或系统触点。被忽略回调不会继续派发。页面销毁后记录可能丢失。CANCEL不是UP，不能证明系统释放或急停。");
        traceStatus.setText(text.toString());
    }
    private void markTrace(TouchTrace.Kind kind) {
        trace.add(kind,-1,ledger.activeCount(),android.os.SystemClock.uptimeMillis());
        if (traceStatus!=null) renderTrace();
    }
    void probeTimeout() {
        if (isDestroyed()) return;
        TouchReleaseCheck release=pendingRelease;
        if (release!=null && !release.finished()) {
            TouchReleaseCheck.Result result=release.timeout(ledger,android.os.SystemClock.uptimeMillis());
            reportRelease(result,false);
        }
        pendingRelease=null; pendingObservation=null; markTrace(TouchTrace.Kind.TIMEOUT_LOCKED);
    }
    void probeCallback(boolean completed, boolean acceptedByGate) {
        if (isDestroyed()) return;
        if (!acceptedByGate) {
            markTrace(completed ? TouchTrace.Kind.CALLBACK_IGNORED_COMPLETED : TouchTrace.Kind.CALLBACK_IGNORED_CANCELLED);
            report("收到已失效的回调，仅记录、不改变当前手势状态；不能判断系统释放或急停。");
            return;
        }
        markTrace(completed ? TouchTrace.Kind.CALLBACK_COMPLETED : TouchTrace.Kind.CALLBACK_CANCELLED);
        if (!visible) return;
        String callback = completed ? "系统回调：完成。" : "系统回调：取消，后续派发已锁定。";
        TouchReleaseCheck release=pendingRelease;
        if (release==null) { report(callback+"没有可用的事件基线或判定器，不能判断松手。"); return; }
        TouchReleaseCheck.Result result=release.callback(completed,ledger,android.os.SystemClock.uptimeMillis());
        if (!completed || result!=null) {
            if (!completed || result!=TouchReleaseCheck.Result.COMPLETE_OBSERVED) ProbeService.lockFurtherDispatch();
            reportRelease(result==null ? TouchReleaseCheck.Result.CANCELLED : result,true);
        }
        else report(callback+"等待页面收到最终UP/取消事件；尚未判定松手。");
    }
    private void observePendingRelease() {
        TouchReleaseCheck release=pendingRelease;
        if (release==null || release.finished()) return;
        TouchReleaseCheck.Result result=release.observe(ledger,android.os.SystemClock.uptimeMillis());
        if (result!=null) {
            if (result!=TouchReleaseCheck.Result.COMPLETE_OBSERVED) ProbeService.lockFurtherDispatch();
            reportRelease(result,true);
        }
    }
    private void reportRelease(TouchReleaseCheck.Result result,boolean callbackSeen) {
        if (releaseDeadline!=null) { releaseHandler.removeCallbacks(releaseDeadline); releaseDeadline=null; }
        markTrace(result==TouchReleaseCheck.Result.COMPLETE_OBSERVED ? TouchTrace.Kind.EVIDENCE_COMPLETE : TouchTrace.Kind.TIMEOUT_LOCKED);
        pendingRelease=null; pendingObservation=null;
        String prefix=callbackSeen ? "系统回调已到达；" : "期限内未完成判定；";
        switch (result) {
            case COMPLETE_OBSERVED:
                report(prefix+"系统回调完成，且本页恰好观察到一对DOWN/UP，无取消或异常。仅表示本页证据完整，不证明系统全局触点或自动急停已安全。"); break;
            case CANCELLED:
                report(prefix+"系统或页面报告取消/歧义事件；已锁定本服务后续派发，不能判断系统释放。"); break;
            case INCOMPLETE:
                report(prefix+"系统回调称完成，但本页未观察到完整的一对DOWN/UP；已锁定，不能判断系统释放。"); break;
            case CALLBACK_UNAVAILABLE:
                report(prefix+"本页观察到DOWN/UP，但期限内没有有效系统完成回调；已锁定，不能判断系统释放。"); break;
            case TIMEOUT:
                report(prefix+"期限内没有同时取得系统完成回调和完整页面事件，可能仍在按住；已锁定且未确认系统释放。"); break;
            default:
                report(prefix+"证据无效或不一致；已锁定，不能判断系统释放。"); break;
        }
    }
    private void armReleaseDeadline(long delayMs) {
        if (releaseDeadline!=null) releaseHandler.removeCallbacks(releaseDeadline);
        releaseDeadline=() -> {
            TouchReleaseCheck release=pendingRelease;
            if (release!=null && !release.finished()) {
                TouchReleaseCheck.Result result=release.timeout(ledger,android.os.SystemClock.uptimeMillis());
                if (result!=TouchReleaseCheck.Result.COMPLETE_OBSERVED) ProbeService.lockFurtherDispatch();
                reportRelease(result,false);
            }
        };
        try {
            if (!releaseHandler.postDelayed(releaseDeadline,delayMs)) {
                ProbeService.lockFurtherDispatch(); releaseDeadline=null;
                report("无法安排释放证据截止检查，已锁定后续派发；不能判断系统释放。");
            }
        } catch (RuntimeException error) {
            ProbeService.lockFurtherDispatch(); releaseDeadline=null;
            report("无法安排释放证据截止检查，已锁定后续派发；不能判断系统释放。");
        }
    }
    private void armLockDuringHold() {
        releaseHandler.postDelayed(() -> {
            if (pendingRelease==null) return;
            boolean locked=ProbeService.lockFurtherDispatch();
            markTrace(locked ? TouchTrace.Kind.LOCK_APPLIED_TO_INSTANCE : TouchTrace.Kind.LOCK_NO_INSTANCE);
            report(locked ? "已在按住期间自动锁定后续派发；不取消当前手势，继续观察最终页面事件。" : "按住期间未能锁定服务实例。");
        },800);
    }
    void report(String message) { if (visible) status.setText(message); }
}
