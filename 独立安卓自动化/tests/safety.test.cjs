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
