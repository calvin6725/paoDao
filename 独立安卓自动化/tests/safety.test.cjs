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
test('probe is a single finite tap without a scheduled repeat',()=>{
 const s=read('java/com/paodao/safeprobe/ProbeService.java');
 assert.match(s,/StrokeDescription\(path, 0, 100\)/);
 assert.match(s,/service\.busy/);
 assert.match(s,/activity\.isProbeVisible\(\)/);
 assert.doesNotMatch(s,/postDelayed|scheduleAtFixedRate|willContinue|continueStroke/);
});
test('activity directs the test to its own target',()=>{
 const s=read('java/com/paodao/safeprobe/MainActivity.java');
 assert.match(s,/target\.getLocationOnScreen/);
 assert.match(s,/ACTION_ACCESSIBILITY_SETTINGS/);
 assert.match(s,/onPause\(\) \{ visible = false/);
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
 assert.match(a, /ActionPlan\.validate\(input\)/);
 assert.match(a, /getSharedPreferences\("action_draft_v1", MODE_PRIVATE\)/);
 assert.doesNotMatch(a, /dispatchGesture|ProbeService|startService|INTERNET/);
});
