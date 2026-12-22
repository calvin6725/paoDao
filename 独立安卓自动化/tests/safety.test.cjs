// Static guardrails, not Android build or device verification.
const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.join(__dirname,'../app/src/main');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
test('manifest permits only explicitly approved foreground screen-capture service permissions',()=>{
 const m=read('AndroidManifest.xml');
 const permissions=[...m.matchAll(/<uses-permission\s+android:name="([^"]+)"/g)].map(x=>x[1]).sort();
 assert.deepEqual(permissions,['android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION']);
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
 assert.doesNotMatch(s,/scheduleAtFixedRate|willContinue|continueStroke/);
 assert.equal((s.match(/postDelayed\(/g)||[]).length,1);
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
 assert.match(s,/service\.gate\.finish\(token,SystemClock\.uptimeMillis\(\)\)/);
 assert.match(s,/onInterrupt\(\) \{ gate\.lock\(\); \}/);
 assert.match(gate,/active\s*!=\s*token/);
 assert.match(gate,/locked\s*\|\|\s*active\s*!=\s*null/);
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
test('route binding checks saved snapshot and does not enable gestures',()=>{
 const ui=read('java/com/paodao/safeprobe/RouteDraftActivity.java');
 const core=read('java/com/paodao/safeprobe/RouteBinding.java');
 assert.match(ui,/putString\("action_snapshot", content\)/);
 assert.match(ui,/remove\("action_name"\)\.remove\("action_snapshot"\)/);
 assert.match(core,/!snapshot\.equals\(current\)/);
 assert.doesNotMatch(ui+core,/dispatchGesture|ProbeService|startService/);
});
test('route preflight is tied to manually entered profile and cannot dispatch',()=>{
 const r=read('java/com/paodao/safeprobe/RouteDraftActivity.java');
 const p=read('java/com/paodao/safeprobe/RoutePreflight.java');
 const m=read('AndroidManifest.xml');
 assert.match(m,/android:name="\.DeviceProfileActivity" android:exported="false"/);
 assert.match(r,/putString\("profile_snapshot", profile\)/);
 assert.match(r,/remove\("profile_snapshot"\)/);
 assert.match(p,/!boundProfile\.equals\(currentProfile\)/);
 assert.doesNotMatch(r+p,/dispatchGesture|ProbeService|startService/);
});
test('offline matcher rejects stale or ambiguous frames without screen or gesture API',()=>{
 const s=read('java/com/paodao/safeprobe/TemplateMatcher.java');
 assert.match(s,/Status\.STALE/); assert.match(s,/Status\.AMBIGUOUS/);
 assert.match(s,/Status\.TOO_EXPENSIVE/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|INTERNET/);
});
test('scene decisions stay isolated from Android actions and fail closed on conflicts',()=>{
 const s=read('java/com/paodao/safeprobe/SceneDecision.java');
 assert.match(s,/State\.CONFLICT/); assert.match(s,/State\.INVALID_EVIDENCE/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|android\./);
});
test('offline scan composes matching without capture or gesture execution',()=>{
 const s=read('java/com/paodao/safeprobe/OfflineSceneScanner.java');
 assert.match(s,/TemplateMatcher\.find/); assert.match(s,/SceneDecision\.decide/);
 assert.match(s,/MAX_TOTAL_WORK/); assert.match(s,/end-capturedAt > maxAgeMs/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|android\./);
});
test('manual image diagnostics can accept a single in-process frame without starting capture or gestures',()=>{
 const s=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 const m=read('AndroidManifest.xml');
 assert.match(m,/android:name="\.ImageMatchActivity" android:exported="false"/);
 assert.match(s,/ACTION_OPEN_DOCUMENT/); assert.match(s,/MAX_BYTES/); assert.match(s,/MAX_PIXELS/);
 assert.match(s,/TemplateMatcher\.find/); assert.match(s,/worker\.execute/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|takePersistableUriPermission/);
});
test('image diagnostics applies validated ROI and conservative ambiguity margin',()=>{
 const s=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 const c=read('java/com/paodao/safeprobe/DiagnosticMatchConfig.java');
 assert.match(s,/DiagnosticMatchConfig\.parse/); assert.match(s,/config\.left,config\.top,config\.right,config\.bottom/);
 assert.match(s,/DiagnosticMatchConfig\.MARGIN/); assert.match(c,/p < 90 \|\| p > 100/);
 assert.doesNotMatch(s+c,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('template crop is local, bounded and does not dispatch actions',()=>{
 const s=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 const c=read('java/com/paodao/safeprobe/ImageCrop.java');
 assert.match(s,/ImageCrop\.crop/); assert.match(c,/MAX_CROP_PIXELS=200_000/);
 assert.match(s,/保留原模板/); assert.doesNotMatch(s+c,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('diagnostic preview only displays manually selected image and noninteractive markers',()=>{
 const s=read('java/com/paodao/safeprobe/DiagnosticPreview.java');
 const a=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(s,/PreviewFit\.calculate/); assert.match(a,/preview\.mark\(result\.x/);
 assert.match(a,/preview\.clearMarker\(\)/); assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService/);
});

test('preview selection only fills local template bounds and handles cancellation',()=>{
 const p=read('java/com/paodao/safeprobe/DiagnosticPreview.java');
 const a=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(p,/ACTION_CANCEL/); assert.match(p,/ACTION_POINTER_DOWN/);
 assert.match(a,/cropLeft\.setText/); assert.match(a,/preview\.cancelSelection/);
 assert.doesNotMatch(p+a,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('template export requires confirmation and user-selected destination',()=>{
 const s=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(s,/new AlertDialog\.Builder/); assert.match(s,/Intent\.ACTION_CREATE_DOCUMENT/);
 assert.match(s,/Bitmap\.CompressFormat\.PNG/); assert.match(s,/所选文件可能为空或不完整/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|takePersistableUriPermission/);
});
test('checkpoint simulation is text only and stops on uncertain results',()=>{
 const core=read('java/com/paodao/safeprobe/CheckpointSimulation.java');
 const ui=read('java/com/paodao/safeprobe/CheckpointSimulationActivity.java');
 const manifest=read('AndroidManifest.xml');
 assert.match(manifest,/android:name="\.CheckpointSimulationActivity" android:exported="false"/);
 assert.match(core,/BEFORE_STATE_UNCERTAIN/); assert.match(core,/coordinator\.complete\(request,matched\)/);
 assert.match(ui,/onPause\(\)/); assert.doesNotMatch(core+ui,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('bound route rehearsal validates snapshots before loading and never dispatches',()=>{
 const core=read('java/com/paodao/safeprobe/BoundRouteRehearsal.java');
 const ui=read('java/com/paodao/safeprobe/CheckpointSimulationActivity.java');
 const route=read('java/com/paodao/safeprobe/RouteDraftActivity.java');
 assert.match(core,/RouteBinding\.check/); assert.match(core,/RoutePreflight\.check/);
 assert.match(core,/new CheckpointSimulation\(actionSnapshot\)/); assert.match(ui,/SavedRouteContext\.read/);
 assert.match(route,/putExtra\("bound_route",true\)/);
 assert.doesNotMatch(core+ui,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('route backup uses user-selected files and confirms overwrite',()=>{
 const s=read('java/com/paodao/safeprobe/RouteTransferActivity.java');
 const m=read('AndroidManifest.xml');
 assert.match(m,/android:name="\.RouteTransferActivity" android:exported="false"/);
 assert.match(s,/ACTION_CREATE_DOCUMENT/); assert.match(s,/ACTION_OPEN_DOCUMENT/);
 assert.match(s,/Arrays\.equals\(before,current\(\)\)/); assert.match(s,/new AlertDialog\.Builder/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|takePersistableUriPermission/);
});
test('preview can select search region and freezes controls during file operations',()=>{
 const a=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(a,/selectSearch\.getId\(\)/); assert.match(a,/left\.setText\(Integer\.toString\(rect\.left\)\)/);
 assert.match(a,/清除搜索区域（改为全图）/); assert.match(a,/input\.setEnabled\(!value\)/);
 assert.doesNotMatch(a,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('multiple scene diagnostics uses bounded in-memory templates without screen control',()=>{
 const a=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 const b=read('java/com/paodao/safeprobe/OfflineTemplateBank.java');
 assert.match(b,/MAX_ENTRIES=8/); assert.match(b,/pixels\.clone\(\)/);
 assert.match(a,/OfflineSceneScanner\.scan/); assert.match(a,/bank\.clear\(\)/);
 assert.doesNotMatch(a+b,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('multi-scene statistics rely on user labels and do not control screen',()=>{
 const a=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 const c=read('java/com/paodao/safeprobe/RecognitionAudit.java');
 assert.match(a,/audit\.record\(expectedCandidates,expected,result\.state,result\.scene,config,sample\)/);
 assert.match(c,/MAX_RECORDS=100/); assert.match(c,/FALSE_POSITIVE/); assert.match(c,/INCONCLUSIVE/);
 assert.doesNotMatch(a+c,/dispatchGesture|MediaProjection|ProbeService|startService/);
});

test('saved checkpoints are route-bound text only and never dispatch',()=>{
 const plan=read('java/com/paodao/safeprobe/CheckpointPlan.java');
 const editor=read('java/com/paodao/safeprobe/CheckpointEditorActivity.java');
 const ui=read('java/com/paodao/safeprobe/CheckpointSimulationActivity.java');
 assert.match(plan,/!storedRoute\.equals\(currentRoute\)/);
 assert.match(editor,/SavedRouteContext\.read/); assert.match(ui,/CheckpointPlan\.load/);
 assert.doesNotMatch(plan+editor+ui,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('offline safety decision retains stop priorities without device APIs',()=>{
 const s=read('java/com/paodao/safeprobe/SafetyDecision.java');
 assert.ok(s.indexOf('Reason.USER_STOP') < s.indexOf('Reason.INCOMPLETE_OBSERVATION'));
 assert.ok(s.indexOf('Reason.INVENTORY_UNCERTAIN') < s.indexOf('Reason.SETTLEMENT_VISIBLE'));
 assert.match(s,/REQUEST_EARLY_EXTRACT/); assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|android\./);
});
test('offline session links priority decisions without device or scheduling APIs',()=>{
 const s=read('java/com/paodao/safeprobe/OfflineRunSession.java');
 assert.match(s,/SafetyDecision\.choose/); assert.match(s,/EARLY_EXIT_REVIEW/); assert.match(s,/used\.contains\(e\.id\)/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|android\.|postDelayed|scheduleAtFixedRate/);
});
test('offline route rehearsal composes checkpoints and safety without executing',()=>{
 const s=read('java/com/paodao/safeprobe/OfflineRouteRehearsal.java');
 assert.match(s,/CheckpointPlan\.parse/); assert.match(s,/new OfflineRunSession/);
 assert.match(s,/session\.step/); assert.match(s,/steps\.finish/);
 assert.doesNotMatch(s,/dispatchGesture|MediaProjection|ProbeService|startService|android\./);
});
test('interactive run rehearsal uses only explicitly synthetic scenarios',()=>{
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 const s=read('java/com/paodao/safeprobe/SimulationScenario.java');
 const m=read('AndroidManifest.xml');
 assert.match(m,/android:name="\.OfflineRunRehearsalActivity" android:exported="false"/);
 assert.match(ui,/SimulationScenario\.create/); assert.match(ui,/CheckpointPlan\.load/); assert.match(ui,/onPause\(\)/);
 assert.doesNotMatch(ui+s,/dispatchGesture|MediaProjection|ProbeService|startService/);
});
test('action diagrams only draw illustrative draft steps without device interaction',()=>{
 const u=read('java/com/paodao/safeprobe/SimulationActivity.java');
 const d=read('java/com/paodao/safeprobe/ActionDiagram.java');
 const v=read('java/com/paodao/safeprobe/ActionDiagramView.java');
 assert.match(u,/ActionDiagram\.from/); assert.match(u,/不代表游戏实际画面或触控坐标/);
 assert.doesNotMatch(u+d+v,/dispatchGesture|MediaProjection|ProbeService|startService|onTouchEvent/);
});
test('touch trace is bounded, local and does not claim cancellation is release',()=>{
 const t=read('java/com/paodao/safeprobe/TouchTrace.java');
 const m=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(t,/MAX_ENTRIES=32/); assert.match(m,/CANCEL不是UP/); assert.match(m,/PAGE_PAUSE/);
 assert.doesNotMatch(t,/dispatchGesture|MediaProjection|ProbeService|startService|android\./);
});
test('touch trace records local dispatch and locks without claiming in-flight cancellation',()=>{
 const t=read('java/com/paodao/safeprobe/TouchTrace.java');
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(t,/LOCK_REQUESTED/); assert.match(a,/CALLBACK_COMPLETED/);
 assert.match(a,/ProbeService\.isLocked\(\)/); assert.match(a,/被忽略回调不会继续派发/);
 assert.ok(a.indexOf('root.addView(target,') < a.indexOf('root.addView(traceStatus)'));
});
test('test target precedes changing status and remains adjacent to manual test controls',()=>{
 const s=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.ok(s.indexOf('root.addView(target,') < s.indexOf('root.addView(lock)'));
 assert.ok(s.indexOf('root.addView(target,') < s.indexOf('root.addView(status)'));
 assert.ok(s.indexOf('root.addView(target,') < s.indexOf('root.addView(recordStatus)'));
 assert.match(s,/保持整个测试区可见/);
});

test('late callbacks are logged without consuming the active observation or unlocking',()=>{
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(s,/boolean acceptedByGate=service\.gate\.finish\(token,SystemClock\.uptimeMillis\(\)\)/);
 assert.match(s,/if \(acceptedByGate && !completed\) service\.gate\.lock\(\)/);
 assert.match(a,/CALLBACK_IGNORED_COMPLETED/);
 assert.ok(a.indexOf('if (!acceptedByGate)') < a.indexOf('TouchObservation snapshot = pendingObservation'));
});
test('touch observation validates pointer sets instead of treating stray move as normal',()=>{
 const l=read('java/com/paodao/safeprobe/TouchLedger.java');
 const m=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(l,/!active\.equals\(reported\)/); assert.match(l,/primary!=\(active\.size\(\)==1\)/);
 assert.match(m,/pointerIds\[i\]=event\.getPointerId\(i\)/); assert.match(m,/TouchTrace\.Kind\.INVALID_EVENT/);
});
test('recording validates pointer sequence before processing gesture events',()=>{
 const s=read('java/com/paodao/safeprobe/MainActivity.java');
 const r=read('java/com/paodao/safeprobe/GestureRecorder.java');
 assert.ok(s.indexOf('ledger.down(actionId,pointerIds') < s.indexOf('recorder.start('));
 assert.match(s,/recorder\.rejectEvent\(type==MotionEvent\.ACTION_UP/);
 assert.match(r,/rejectEvent\(boolean finalEvent\)/);
});
test('touch trace summarizes only consecutive ordered move events',()=>{
 const t=read('java/com/paodao/safeprobe/TouchTrace.java');
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(t,/kind==Kind\.MOVE && valid/); assert.match(t,/last\.activeCount==activeCount/);
 assert.match(t,/removed\.count/); assert.match(a,/连续MOVE会合并/);
});
test('trace export requires user confirmation, selected destination and local snapshot',()=>{
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const r=read('java/com/paodao/safeprobe/TouchTraceReport.java');
 assert.match(a,/confirmTraceExport/); assert.match(a,/ACTION_CREATE_DOCUMENT/);
 assert.match(a,/TouchTraceReport\.create\(trace,ledger/); assert.match(a,/目标文件可能为空或不完整/);
 assert.match(r,/Events after snapshot are not included/); assert.doesNotMatch(r,/getX\(|getY\(|dispatchGesture|android\./);
});
test('recorder checks historical motion and rejects non-straight paths',()=>{
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const r=read('java/com/paodao/safeprobe/GestureRecorder.java');
 assert.match(a,/event\.getHistorySize\(\)/); assert.match(a,/event\.getHistoricalEventTime\(h\)/);
 assert.match(r,/approximatelyStraight/); assert.match(r,/MAX_SAMPLES=256/); assert.match(r,/time < lastTime/);
});

test('single test gesture watchdog only locks and cannot reschedule gestures',()=>{
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 const g=read('java/com/paodao/safeprobe/DispatchGate.java');
 assert.match(s,/CALLBACK_TIMEOUT_MS=3000/); assert.match(s,/service\.gate\.timeout\(token\)/);
 assert.match(g,/now>=deadline/); assert.match(g,/if \(locked \|\| token==null \|\| active!=token\) return false/);
 assert.doesNotMatch(s,/scheduleAtFixedRate|continueStroke/);
});
test('synthetic fault suite stays separate from device action and actual observation',()=>{
 const suite=read('java/com/paodao/safeprobe/OfflineFaultSuite.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.match(suite,/BEFORE_UNKNOWN, AFTER_UNKNOWN, INVENTORY_UNCERTAIN, USER_STOP/);
 assert.match(suite,/targets=\{0,plan\.size\(\)\/2,plan\.size\(\)-1\}/);
 assert.doesNotMatch(suite,/android\.|ProbeService|dispatchGesture|Thread\.sleep|startActivity/);
 assert.match(ui,/演练用预期标签造数据，不验证实际路线、识别或触控/);
 assert.match(ui,/OfflineFaultSuite\.run\(suiteActions,suiteCheckpoints\)/);
});
test('spawn choice is synthetic, exact and not a real route dispatch',()=>{
 const chooser=read('java/com/paodao/safeprobe/OfflineSpawnSelection.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.match(chooser,/matches>1/);
 assert.doesNotMatch(chooser,/android\.|ProbeService|dispatchGesture|startActivity|OfflineSceneScanner/);
 assert.match(ui,/假设出生点（仅手填，不是识别结果）/);
 assert.match(ui,/OfflineSpawnSelection\.select\(candidates,assumedSpawn\.getText\(\)\.toString\(\)\)/);
 assert.match(ui,/rehearsal\.advance\(OfflineRunSession\.Phase\.IDENTIFY,same,observation\(\)\)/);
});
test('route stage review is text-only and does not grant execution',()=>{
 const review=read('java/com/paodao/safeprobe/RouteStageReview.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.doesNotMatch(review,/android\.|ProbeService|dispatchGesture|startActivity|OfflineSceneScanner/);
 assert.match(review,/NON_EXIT_AFTER_EXIT/);
 assert.match(ui,/RouteStageReview\.review\(suiteActions,stages\.getText\(\)\.toString\(\)\)/);
 assert.match(ui,/仅审阅文字，不证明动作、路线或撤离有效/);
});
test('stage draft is route-snapshot bound and explicitly saved locally',()=>{
 const draft=read('java/com/paodao/safeprobe/RouteStageDraft.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.match(draft,/!boundArchive\.equals\(currentArchive\)/);
 assert.match(draft,/!actions\.equals\(route\.get\(4\)\)/);
 assert.match(ui,/RouteStageDraft\.validate\(expected,current\.archive,current\.actions,captured\)/);
 assert.match(ui,/putString\("archive",expected\)\.putString\("text",captured\)\.commit\(\)/);
 assert.match(ui,/保留原数据但不载入/);
 assert.doesNotMatch(draft,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('simulated loot never controls devices and uncertain pickup stops rehearsal',()=>{
 const loot=read('java/com/paodao/safeprobe/OfflineLootRehearsal.java');
 const route=read('java/com/paodao/safeprobe/OfflineRouteRehearsal.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.doesNotMatch(loot,/android\.|ProbeService|dispatchGesture|startActivity|OfflineSceneScanner/);
 assert.match(loot,/fail\("LOOT_INVENTORY_UNCERTAIN"\)/);
 assert.match(route,/loot\.state\(\)!=OfflineLootRehearsal\.State\.DONE/);
 assert.match(route,/session\.haltForRehearsal\(loot\.reason\(\)\)/);
 assert.match(ui,/没有读取或修改任何背包/);
});
test('strict simulated search uses saved snapshot and cannot skip loot subflow',()=>{
 const route=read('java/com/paodao/safeprobe/OfflineRouteRehearsal.java');
 const plan=read('java/com/paodao/safeprobe/RouteStagePlan.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.match(route,/currentStage\(\)==RouteStagePlan\.Stage\.SEARCH && loot==null/);
 assert.match(route,/haltForRehearsal\("LOOT_REQUIRED"\)/);
 assert.match(ui,/RouteStageDraft\.validate\(stored,route\.archive,route\.actions,strictText\)/);
 assert.match(ui,/load\(true\)/);
 assert.doesNotMatch(plan,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('strict simulated exit requires explicit sequence and separate result',()=>{
 const exit=read('java/com/paodao/safeprobe/OfflineExitRehearsal.java');
 const route=read('java/com/paodao/safeprobe/OfflineRouteRehearsal.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.doesNotMatch(exit,/android\.|ProbeService|dispatchGesture|startActivity|OfflineSceneScanner/);
 assert.match(route,/exit\.state\(\)!=OfflineExitRehearsal\.State\.DONE/);
 assert.match(route,/\(stages!=null \|\| exit!=null\) && !routeCompletionAccepted/);
 assert.match(ui,/没有实际撤离或读取游戏/);
});
test('route library is local manual snapshots, without device execution',()=>{
 const m=read('AndroidManifest.xml'); const lib=read('java/com/paodao/safeprobe/RouteLibrary.java');
 const a=read('java/com/paodao/safeprobe/RouteLibraryActivity.java'); const editor=read('java/com/paodao/safeprobe/RouteDraftActivity.java');
 assert.match(m,/android:name="\.RouteLibraryActivity" android:exported="false"/);
 assert.match(lib,/MAX_ROUTES=10/);
 assert.match(a,/getSharedPreferences\("route_library_v1",MODE_PRIVATE\)/);
 assert.match(a,/!Arrays\.equals\(currentBefore,current\(\)\)/);
 assert.match(editor,/!Arrays\.equals\(displayedRoute,readRoute\(\)\)/);
 assert.doesNotMatch(lib+a,/dispatchGesture|ProbeService|startService|OfflineSceneScanner/);
});
test('route library candidates are snapshot-only and never auto-switch',()=>{
 const c=read('java/com/paodao/safeprobe/OfflineRouteCandidates.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.match(c,/sameName!=null && !sameName\.equals\(currentArchive\)/);
 assert.match(c,/Collections\.unmodifiableList\(result\)/);
 assert.match(ui,/未自动切换/);
 assert.match(ui,/OfflineRouteCandidates\.snapshot\(route\.archive/);
 assert.doesNotMatch(c,/android\.|ProbeService|dispatchGesture|startActivity|OfflineSceneScanner/);
});
test('static image route diagnostic only reports manual candidates',()=>{
 const d=read('java/com/paodao/safeprobe/OfflineSceneRouteDiagnostic.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(d,/!routeSpawns\.equals\(templateNames\)/);
 assert.match(d,/State\.AMBIGUOUS_ROUTE/);
 assert.doesNotMatch(d,/android\.|ProbeService|dispatchGesture|startActivity/);
 assert.match(ui,/OfflineSceneRouteDiagnostic\.compare\(result,expectedCandidates,routeLabels\)/);
 assert.match(ui,/不自动切换或执行/);
});
test('rehearsal annotations transfer is manual bounded and route-matched',()=>{
 const m=read('AndroidManifest.xml'); const a=read('java/com/paodao/safeprobe/RehearsalTransferActivity.java');
 const c=read('java/com/paodao/safeprobe/RehearsalArchive.java');
 assert.match(m,/android:name="\.RehearsalTransferActivity" android:exported="false"/);
 assert.match(a,/Intent\.ACTION_CREATE_DOCUMENT/); assert.match(a,/Intent\.ACTION_OPEN_DOCUMENT/);
 assert.match(a,/!archive\.route\.equals\(currentRoute\(\)\)/);
 assert.match(a,/!Arrays\.equals\(before,savedState\(target\)\)/);
 assert.match(c,/MAX_BYTES=200000/); assert.match(c,/CheckpointPlan\.load\(route,route,checkpoints,parsed\.get\(4\)\)/);
 assert.doesNotMatch(a+c,/dispatchGesture|ProbeService|startService|OfflineSceneScanner/);
});
test('route library transfer merges manually without overwriting',()=>{
 const m=read('AndroidManifest.xml'); const t=read('java/com/paodao/safeprobe/RouteLibraryTransferActivity.java');
 const l=read('java/com/paodao/safeprobe/RouteLibrary.java');
 assert.match(m,/android:name="\.RouteLibraryTransferActivity" android:exported="false"/);
 assert.match(t,/Intent\.ACTION_CREATE_DOCUMENT/); assert.match(t,/Intent\.ACTION_OPEN_DOCUMENT/);
 assert.match(t,/RouteLibrary\.decode\(before\)\.merged\(incoming\)/); assert.match(t,/!before\.equals\(raw\(\)\)/);
 assert.match(l,/result\.put\(archive,false\)/);
 assert.doesNotMatch(t+l,/dispatchGesture|ProbeService|startService|OfflineSceneScanner/);
});
test('offline coverage reports missing labels without claiming visual recognition',()=>{
 const c=read('java/com/paodao/safeprobe/OfflineRouteCoverage.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(c,/missing\.removeAll\(names\)/); assert.match(c,/duplicate\.add\(route\.spawn\)/);
 assert.match(ui,/OfflineRouteCoverage\.check\(routeCandidatesForDiagnostic\(\),bank\.names\(\),bank\.size\(\)\)/);
 assert.match(ui,/不代表实际出生点覆盖或识别准确率/);
 assert.doesNotMatch(c,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('static same-scene variants share a label but remain bounded and offline',()=>{
 const b=read('java/com/paodao/safeprobe/OfflineTemplateBank.java');
 const s=read('java/com/paodao/safeprobe/OfflineSceneScanner.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(b,/MAX_ENTRIES=8/); assert.match(b,/new OfflineSceneScanner\.Candidate\("variant-"\+\(\+\+variant\),e\.name/);
 assert.match(s,/grouped\.get\(c\.scene\)/); assert.match(s,/TemplateMatcher\.Status\.AMBIGUOUS/);
 assert.match(ui,/增加模板可能增加误报/);
 assert.doesNotMatch(b+s,/dispatchGesture|ProbeService|startService/);
});
test('static image audit separates settings and flags possible repeat samples',()=>{
 const a=read('java/com/paodao/safeprobe/OfflineAuditSession.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(a,/samples\.contains\(sample\)/); assert.match(a,/audit\.clear\(\); samples\.clear\(\)/);
 assert.match(ui,/OfflineAuditSession\.fingerprint\(pixels,w,h\)/);
 assert.match(ui,/样本是否独立仍需人工确认/);
 assert.doesNotMatch(a,/android\.|ProbeService|dispatchGesture|startActivity/);
});

test('known template source images are not validation results or route candidates',()=>{
 const bank=read('java/com/paodao/safeprobe/OfflineTemplateBank.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(bank,/usesSource\(OfflineAuditSession\.SampleKey sample\)/);
 assert.match(ui,/bank\.usesSource\(f\.sample\)/);
 assert.match(ui,/不关联路线、不计入验证统计/);
 assert.match(ui,/result\.width,result\.height,null,frame\.sample/);
});
test('route continuity review reports adjacent labels without device operations',()=>{
 const r=read('java/com/paodao/safeprobe/RouteContinuityReview.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.match(r,/checkpoints\.after\(i-1\)\.equals\(checkpoints\.before\(i\)\)/);
 assert.match(ui,/RouteContinuityReview\.review\(suiteActions,suiteCheckpoints\)/);
 assert.match(ui,/相同不代表画面或路线真实连续/);
 assert.doesNotMatch(r,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('read-only step table joins loaded action snapshot and checkpoint labels',()=>{
 const table=read('java/com/paodao/safeprobe/RouteStepTable.java');
 const ui=read('java/com/paodao/safeprobe/OfflineRunRehearsalActivity.java');
 assert.match(table,/checkpoints\.before\(index\)/); assert.match(table,/checkpoints\.after\(index\)/);
 assert.match(ui,/RouteStepTable\.build\(suiteActions,suiteCheckpoints\)/);
 assert.match(ui,/仅展示已加载快照，不能验证画面、动作或路线/);
 assert.doesNotMatch(table,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('route notes preview is manual and does not save or generate actions',()=>{
 const d=read('java/com/paodao/safeprobe/RouteNotesDraft.java');
 const ui=read('java/com/paodao/safeprobe/RouteDraftActivity.java');
 assert.match(d,/待补充/); assert.match(ui,/RouteNotesDraft\.prepare/);
 assert.match(ui,/确认将替换当前步骤输入框，不会保存/);
 assert.match(ui,/original\.equals\(steps\.getText\(\)\.toString\(\)\)/);
 assert.doesNotMatch(d,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('one offline candidate can be removed without clearing unrelated templates',()=>{
 const bank=read('java/com/paodao/safeprobe/OfflineTemplateBank.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(bank,/revision!=expectedRevision/); assert.match(bank,/total-=removed\.pixels\.length/);
 assert.match(ui,/bank\.remove\(position,revision\); audit\.clear\(\); renderBank\(\); renderAudit\(\)/);
 assert.match(ui,/原始图片和当前模板不会删除/); assert.match(ui,/templateToRemove\.setEnabled\(!value\)/);
});
test('offline scene audit shows counts grouped by human label, including negatives',()=>{
 const audit=read('java/com/paodao/safeprobe/RecognitionAudit.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(audit,/perExpected\.get\(expected\)/); assert.match(audit,/perExpected\.clear\(\)/);
 assert.match(ui,/audit\.totalExpected\(name\)/); assert.match(ui,/audit\.totalExpected\(null\)/);
 assert.match(ui,/不是按预测结果；不计算准确率/);
 assert.doesNotMatch(audit,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('gate trace distinguishes lock application and diagnostic snapshots without adding control',()=>{
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 const a=read('java/com/paodao/safeprobe/MainActivity.java');
 const g=read('java/com/paodao/safeprobe/ProbeGateSnapshot.java');
 assert.match(s,/ProbeGateSnapshot\.observe\(service==null \? null : service\.gate\)/);
 assert.match(a,/LOCK_APPLIED_TO_INSTANCE : TouchTrace\.Kind\.LOCK_NO_INSTANCE/);
 assert.match(a,/GATE 是请求时进程内状态快照，不证明之后状态或系统触点/);
 assert.match(g,/if \(gate==null\) return NO_INSTANCE/);
 assert.doesNotMatch(g,/android\.|dispatchGesture|startActivity|\.lock\(\)/);
});
test('offline candidates can retain separate dimension-bound search windows',()=>{
 const bank=read('java/com/paodao/safeprobe/OfflineTemplateBank.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(bank,/width!=frameWidth \|\| height!=frameHeight/);
 assert.match(bank,/e\.window==null/); assert.match(bank,/e\.window\.config\(threshold,width,height/);
 assert.match(ui,/OfflineTemplateBank\.Window\.create/);
 assert.match(ui,/区域以外不比较，不代表全图唯一/);
 assert.doesNotMatch(bank,/android\.|ProbeService|dispatchGesture|startActivity/);
});
test('desktop spawn experiment stays local and excludes known template sources',()=>{
 const fs=require('node:fs');
 const t=fs.readFileSync(path.join(__dirname,'../tools/OfflineSpawnCheck.java'),'utf8');
 assert.match(t,/bank\.usesSource\(image\.fingerprint\)/);
 assert.match(t,/不控制设备/); assert.match(t,/不能代表实际识别率/);
 assert.doesNotMatch(t,/android\.|dispatchGesture|java\.net\.|ProcessBuilder/);
});
test('one-shot capture requires explicit system consent, is private, bounded and isolated from gestures',()=>{
 const m=read('AndroidManifest.xml');
 const a=read('java/com/paodao/safeprobe/CaptureProbeActivity.java');
 const s=read('java/com/paodao/safeprobe/OneShotCaptureService.java');
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(m,/android:name="\.CaptureProbeActivity" android:exported="false"/);
 assert.match(m,/android:name="\.OneShotCaptureService" android:exported="false" android:foregroundServiceType="mediaProjection"/);
 assert.match(a,/createScreenCaptureIntent\(\)/); assert.match(a,/result!=RESULT_OK \|\| data==null/);
 assert.match(s,/registerCallback\(projectionCallback,handler\)/); assert.match(s,/startForeground\(NOTIFICATION,notification,ServiceInfo\.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION\)/);
 assert.match(s,/postDelayed\(arm,8000\)/); assert.match(s,/postDelayed\(timeout,12000\)/);
 assert.match(s,/ACTION_CANCEL/); assert.match(s,/projection\.stop\(\)/);
 assert.match(ui,/CaptureInbox\.INSTANCE\.take\(id,SystemClock\.elapsedRealtime\(\)\)/);
 assert.doesNotMatch(s+a,/dispatchGesture|ProbeService|java\.net\.|openOutputStream|ACTION_CREATE_DOCUMENT/);
});
test('single-frame candidate preview returns no action and capture handoff preserves existing in-memory templates',()=>{
 const ui=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 const cap=read('java/com/paodao/safeprobe/CaptureProbeActivity.java');
 const core=read('java/com/paodao/safeprobe/SceneCandidatePreview.java');
 assert.match(ui,/putExtra\("return_capture",true\)/);
 assert.match(cap,/handedBack=true; setResult\(RESULT_OK/);
 assert.match(cap,/isFinishing\(\) && !handedBack/);
 assert.match(ui,/autoPreview && bank\.size\(\)>0\) previewCandidates\(\)/);
 assert.match(ui,/不代表实时识别，不切换路线、不执行动作/);
 assert.match(core,/State\.SOURCE_OVERLAP/);
 assert.doesNotMatch(core,/android\.|dispatchGesture|ProbeService|MediaProjection|startService/);
});
test('future run coordination remains pure and has no device, capture or input adapter',()=>{
 const files=['SceneStability.java','RunStepEvidenceGate.java','RunPlan.java','RunCoordinator.java'];
 for (const f of files) {
   const code=read('java/com/paodao/safeprobe/'+f);
   assert.doesNotMatch(code,/import android\.|dispatchGesture|ProbeService|MediaProjection|startService|java\.net\./);
 }
 const coordinator=read('java/com/paodao/safeprobe/RunCoordinator.java');
 const gate=read('java/com/paodao/safeprobe/RunStepEvidenceGate.java');
 assert.match(coordinator,/SEARCH_EMPTY && pickupFollows/);
 assert.match(coordinator,/FOUND_WITHOUT_PICKUP_POLICY/);
 assert.match(gate,/UNCERTAIN|UNCERTAINTY/);
 assert.match(gate,/after\.firstCapturedMs<=callbackTime/);
 assert.match(gate,/EXIT_PROGRESS\) return false/);
});
test('pixel recognition pipeline stays separate from capture and physical actions',()=>{
 const code=read('java/com/paodao/safeprobe/FrameRecognition.java');
 assert.doesNotMatch(code,/import android\.|dispatchGesture|ProbeService|MediaProjection|startService|java\.net\./);
 assert.match(code,/SceneCandidatePreview\.compare/);
 assert.match(code,/stability\.observe/);
 assert.match(code,/clockFailed=true/);
});
test('live capture is bounded, consent-gated and isolated from input dispatch',()=>{
 const manifest=read('AndroidManifest.xml');
 assert.match(manifest,/android:name="\.LiveCaptureService" android:exported="false" android:foregroundServiceType="mediaProjection"/);
 assert.match(manifest,/android:name="\.LiveCaptureActivity" android:exported="false"/);
 const a=read('java/com/paodao/safeprobe/LiveCaptureActivity.java');
 const s=read('java/com/paodao/safeprobe/LiveCaptureService.java');
 const h=read('java/com/paodao/safeprobe/LiveCaptureSession.java');
 assert.match(a,/createScreenCaptureIntent/); assert.match(a,/result!=RESULT_OK/);
 assert.match(s,/postDelayed\(timeout,60000\)/); assert.match(s,/postDelayed\(noFrames,8000\)/);
 assert.match(s,/acquireLatestImage/); assert.match(s,/FrameRecognition/); assert.match(s,/projection\.stop\(\)/);
 for (const code of [a,s,h]) assert.doesNotMatch(code,/dispatchGesture|ProbeService|RunCoordinator|java\.net|openFileOutput/);
});
test('live recognition history remains text-only and is not used to dispatch',()=>{
 const session=read('java/com/paodao/safeprobe/LiveCaptureSession.java');
 const activity=read('java/com/paodao/safeprobe/LiveCaptureActivity.java');
 const service=read('java/com/paodao/safeprobe/LiveCaptureService.java');
 assert.match(session,/lastStableScene/); assert.match(session,/不代表当前画面或识别正确/);
 assert.match(activity,/historyText/); assert.match(activity,/clearHistory/);
 assert.match(service,/State\.STABLE.*r\.stable\.scene/);
 assert.match(service,/publishRecognition/);
 for (const c of [session,activity,service]) assert.doesNotMatch(c,/dispatchGesture|ProbeService|RunCoordinator|java\.net|openFileOutput/);
});
test('live recognition rejects excessive candidate work before requesting consent',()=>{
 const scanner=read('java/com/paodao/safeprobe/OfflineSceneScanner.java');
 const activity=read('java/com/paodao/safeprobe/ImageMatchActivity.java');
 assert.match(scanner,/checkedWork\(width,height,specs\)/);
 assert.match(scanner,/计算量超限/);
 assert.match(activity,/checkedWork\(frame\.width,frame\.height,specs\)/);
 assert.ok(activity.indexOf('checkedWork(frame.width,frame.height,specs)') < activity.indexOf('LiveCaptureSession.INSTANCE.create'));
});
test('live preview exposes only in-memory aggregate diagnostics, not actions or stored frames',()=>{
 const metrics=read('java/com/paodao/safeprobe/LiveCaptureMetrics.java');
 const session=read('java/com/paodao/safeprobe/LiveCaptureSession.java');
 const service=read('java/com/paodao/safeprobe/LiveCaptureService.java');
 const activity=read('java/com/paodao/safeprobe/LiveCaptureActivity.java');
 assert.match(service,/frameEvent\(session,LiveCaptureMetrics\.Event\.BAD_TIMESTAMP\)/);
 assert.match(service,/frameResult\(session,r,stamp\/1000000L\)/);
 assert.match(activity,/LiveCaptureMetrics\.text\(s\.metrics\)/);
 assert.match(session,/lastComparison=text/);
 assert.match(metrics,/不证明画面正确、帧独立或识别准确/);
 for (const s of [metrics,session,service,activity]) assert.doesNotMatch(s,/dispatchGesture|ProbeService|RunCoordinator|java\.net|openFileOutput/);
});
test('live streak interruption diagnostics use tracker conditions without input control',()=>{
 const tracker=read('java/com/paodao/safeprobe/SceneStability.java');
 const metrics=read('java/com/paodao/safeprobe/LiveCaptureMetrics.java');
 assert.match(tracker,/enum BreakReason/); assert.match(tracker,/interruptedFrom/);
 assert.match(metrics,/actual\.breakReasons/); assert.match(metrics,/单次可能同时有多项/);
 assert.match(metrics,/不代表当前画面或停止前发生中断/);
 for(const s of [tracker,metrics]) assert.doesNotMatch(s,/dispatchGesture|ProbeService|RunCoordinator|java\.net|openFileOutput/);
});

test('idle diagnostics count callbacks and do not relax capture and freshness bounds',()=>{
 const service=read('java/com/paodao/safeprobe/LiveCaptureService.java');
 const metrics=read('java/com/paodao/safeprobe/LiveCaptureMetrics.java');
 const tracker=read('java/com/paodao/safeprobe/SceneStability.java');
 assert.match(service,/Event\.CALLBACK/); assert.match(service,/Event\.EMPTY/);
 assert.match(service,/comparisonCompleted\(session/); assert.match(service,/postDelayed\(noFrames,8000\)/);
 assert.match(metrics,/windowCallbacks/); assert.match(metrics,/maxDurationMs/);
 assert.match(tracker,/MAX_GAP_MS=1500/); assert.match(tracker,/MAX_AGE_MS=1000/);
 assert.doesNotMatch(service,/dispatchGesture|ProbeService|RunCoordinator|java\.net|openFileOutput/);
});

test('capture deadlines are checked before and after comparison on the worker',()=>{
 const service=read('java/com/paodao/safeprobe/LiveCaptureService.java');
 const deadline=read('java/com/paodao/safeprobe/LiveCaptureDeadline.java');
 assert.match(service,/stopIfExpired\(deadlines\.check\(processingStart\)\)/);
 assert.match(service,/stopIfExpired\(deadlines\.completed\(processingEnd\)\)/);
 assert.ok(service.indexOf('deadlines.completed(processingEnd)')<service.indexOf('frameResult(session,r,stamp/1000000L)'));
 assert.match(deadline,/SESSION_MS=60000, IDLE_MS=8000/);
});
test('capture test screen has separate fixed target, visible animation and lifecycle cleanup',()=>{
 const manifest=read('AndroidManifest.xml');
 const target=read('java/com/paodao/safeprobe/CaptureTestActivity.java');
 const live=read('java/com/paodao/safeprobe/LiveCaptureActivity.java');
 const once=read('java/com/paodao/safeprobe/CaptureProbeActivity.java');
 assert.match(manifest,/android:name="\.CaptureTestActivity" android:exported="false"/);
 assert.match(target,/安全测试/); assert.match(target,/静止画面/); assert.match(target,/变化画面/);
 assert.match(target,/handler\.postDelayed\(this,500\)/); assert.match(target,/onPause\(\).*removeCallbacks\(tick\)/);
 assert.match(live,/CaptureTestActivity\.class/); assert.match(once,/CaptureTestActivity\.class/);
 assert.doesNotMatch(target,/MediaProjection|dispatchGesture|ProbeService|RunCoordinator|java\.net|openFileOutput/);
});
