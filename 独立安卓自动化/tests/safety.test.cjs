// Static guardrails, not Android build or device verification.
const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.join(__dirname,'../app/src/main');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
test('manifest does not declare runtime or network permissions',()=>{
 const m=read('AndroidManifest.xml');
 assert.doesNotMatch(m,/<uses-permission\b/);
 assert.match(m,/android:allowBackup="false"/);
 assert.match(m,/android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"/);
});
test('service declares no window-content retrieval',()=>{
 const c=read('res/xml/accessibility_service.xml');
 assert.match(c,/android:canRetrieveWindowContent="false"/);
 assert.match(c,/android:canPerformGestures="true"/);
});
test('probe has fixed finite gestures without a scheduled repeat',()=>{
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 assert.match(s,/StrokeDescription\(path, 0, duration\)/);
 assert.match(s,/x, y, x, y, 100, false/);
 assert.match(s,/x1, y1, x2, y2, 500, true/);
 assert.match(s,/service\.gate\.locked\(\)/);
 assert.match(s,/service\.gate\.busy\(\)/);
 assert.match(s,/activity\.isProbeVisible\(\)/);
 assert.doesNotMatch(s,/postDelayed|scheduleAtFixedRate|willContinue|continueStroke/);
});
test('activity directs the test to its own target',()=>{
 const s=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(s,/target\.getLocationOnScreen/);
 assert.match(s,/ACTION_ACCESSIBILITY_SETTINGS/);
 assert.match(s,/onPause\(\) \{\s*visible = false/);
});
test('route draft is private and has no execution path',()=>{
 const m=read('AndroidManifest.xml');
 const a=read('java/com/paodao/safeprobe/RouteDraftActivity.java');
 assert.match(m, /android:name="\.RouteDraftActivity" android:exported="false"/);
 assert.match(a, /getSharedPreferences\(PREFS, MODE_PRIVATE\)/);
 assert.match(a, /if \(n\.isEmpty\(\) \|\| p\.isEmpty\(\) \|\| s\.isEmpty\(\)\)/);
 assert.match(a, /\.commit\(\)/);
 assert.doesNotMatch(a, /dispatchGesture|ProbeService|startService|INTERNET/);
});
test('action draft remains private and cannot dispatch gestures',()=>{
 const m=read('AndroidManifest.xml');
 const a=read('java/com/paodao/safeprobe/ActionDraftActivity.java');
 assert.match(m, /android:name="\.ActionDraftActivity" android:exported="false"/);
 assert.match(a, /lib\.put\(n, input\)/);
 assert.match(read('java/com/paodao/safeprobe/ActionLibrary.java'), /ActionPlan\.validate\(actions\)/);
 assert.match(a, /getSharedPreferences\("action_draft_v1", MODE_PRIVATE\)/);
 assert.doesNotMatch(a, /dispatchGesture|ProbeService|startService|INTERNET/);
});
test('simulation only displays validated draft, does not dispatch or schedule',()=>{
 const m=read('AndroidManifest.xml');
 const a=read('java/com/paodao/safeprobe/SimulationActivity.java');
 const s=read('java/com/paodao/safeprobe/DraftSimulation.java');
 assert.match(m, /android:name="\.SimulationActivity" android:exported="false"/);
 assert.match(s, /CompiledPlan\.compile\(draft\)/);
 assert.match(a, /onPause\(\)/);
 assert.doesNotMatch(a+s, /dispatchGesture|ProbeService|postDelayed|Thread\.sleep|startService/);
});
test('compiled plan has no device side effects and uses explicit bounded geometry',()=>{
 const s=read('java/com/paodao/safeprobe/CompiledPlan.java');
 assert.match(s, /ActionPlan\.validate\(draft\)/);
 assert.match(s, /length < 1/);
 assert.doesNotMatch(s, /dispatchGesture|ProbeService|postDelayed|Thread\.sleep|startService/);
});
test('gesture callback checks current token and locks on interruption',()=>{
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 const gate=read('java/com/paodao/safeprobe/DispatchGate.java');
 assert.match(s,/service\.gate\.finish\(token\)/);
 assert.match(s,/onInterrupt\(\) \{ gate\.lock\(\); \}/);
 assert.match(gate,/active != token/);
 assert.match(gate,/locked \|\| active != null/);
});
test('touch ledger is fed only by view events; lifecycle does not fabricate release',()=>{
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const l=read('java/com/paodao/safeprobe/TouchLedger.java');
 assert.match(a,/MotionEvent\.ACTION_CANCEL\) ledger\.cancel\(\)/);
 assert.match(a,/MotionEvent\.ACTION_POINTER_UP/);
 assert.doesNotMatch(a,/onPause\(\)[^\n]*ledger\.(?:up|cancel)/);
 assert.match(l,/active\.remove\(id\)/);
});
test('draft gesture testing is explicit single-step through own-target guard',()=>{
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const m=read('java/com/paodao/safeprobe/ProbeActionMapper.java');
 assert.match(a,/ProbeActionMapper\.map\(plan\.action\(index\)/);
 assert.match(a,/ProbeService\.swipeOwnTarget\(this/);
 assert.match(a,/ProbeService\.tapOwnTarget\(this/);
 assert.match(m,/a\.argument\(4\) != 500/);
 assert.match(m,/percentage < 10 \|\| percentage > 90/);
 assert.doesNotMatch(m,/dispatchGesture|postDelayed|startService/);
});

test('focus loss during a gesture locks further dispatch',()=>{
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 assert.match(a,/if \(!hasFocus\) ProbeService\.activityPaused\(\)/);
 assert.match(s,/instance\.gate\.busy\(\)\) instance\.gate\.lock\(\)/);
});
test('probe observation reports view evidence only and never controls the coordinator',()=>{
 const o=read('java/com/paodao/safeprobe/TouchObservation.java');
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(a,/不能确认事件来源或系统触点/);
 assert.match(o,/ledger\.cancelCount\(\) != cancel/);
 assert.match(o,/ledger\.unknownCount\(\) != unknown/);
 assert.doesNotMatch(o,/dispatchGesture|StepCoordinator|BoundedRunner/);
});
test('manual lock blocks future dispatch without claiming to cancel the gesture',()=>{
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 assert.match(a,/锁定后续测试手势（不取消当前手势）/);
 assert.match(a,/ProbeService\.lockFurtherDispatch\(\)/);
 assert.match(s,/static boolean lockFurtherDispatch\(\)/);
 assert.match(s,/instance\.gate\.lock\(\)/);
});

test('action library operations require confirmation before loading or deleting',()=>{
 const a=read('java/com/paodao/safeprobe/ActionDraftActivity.java');
 assert.match(a,/setPositiveButton\("加载"/);
 assert.match(a,/setPositiveButton\("删除"/);
 assert.match(a,/setPositiveButton\("覆盖"/);
 assert.match(a,/保留现有数据/);
});
test('backup transfer uses user-selected documents and refuses conflicts',()=>{
 const a=read('java/com/paodao/safeprobe/PlanTransferActivity.java');
 const l=read('java/com/paodao/safeprobe/ActionLibrary.java');
 const m=read('AndroidManifest.xml');
 assert.match(m,/android:name="\.PlanTransferActivity" android:exported="false"/);
 assert.match(a,/Intent\.ACTION_OPEN_DOCUMENT/); assert.match(a,/Intent\.ACTION_CREATE_DOCUMENT/);
 assert.match(a,/currentLibrary\(\)\.merged\(incoming\)/);
 assert.match(a,/out\.size\(\) \+ n > MAX_BYTES/);
 assert.match(l,/result\.entries\.containsKey\(e\.getKey\(\)\)/);
 assert.doesNotMatch(a,/dispatchGesture|ProbeService|startService|INTERNET/);
});
test('recording remains app-surface only, never injects actions and rejects multitouch',()=>{
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const r=read('java/com/paodao/safeprobe/GestureRecorder.java');
 assert.match(a,/target\.setOnTouchListener/);
 assert.match(a,/MotionEvent\.ACTION_POINTER_DOWN \|\| type == MotionEvent\.ACTION_POINTER_UP/);
 assert.match(a,/if \(recording\) \{ report\("请先结束录制/);
 assert.doesNotMatch(r,/dispatchGesture|ProbeService|startService|INTERNET/);
 assert.match(r,/lines\.size\(\) >= 100/);
});
