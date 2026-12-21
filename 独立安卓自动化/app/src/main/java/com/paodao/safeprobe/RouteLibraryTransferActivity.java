package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** User-selected unencrypted library files, with no route execution or device control. */
public final class RouteLibraryTransferActivity extends Activity {
    private static final int EXPORT=71,IMPORT=72;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SharedPreferences library;
    private TextView status;
    private Button export,importFile;
    private byte[] pendingExport;
    private volatile boolean destroyed;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); library=getSharedPreferences("route_library_v1",MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView notice=new TextView(this);
        notice.setText("备份最多10条路线快照，包含路线文字和动作/设备绑定快照，不包含检查点、阶段、图片、动作方案库或当前设备配置。文件未加密，提供方可能联网，请选择可信位置。导入合并时若名称冲突或超过10条，将整批拒绝，不自动覆盖或运行。"); root.addView(notice);
        export=button(root,"备份整个路线库"); importFile=button(root,"从备份合并路线库");
        status=new TextView(this); root.addView(status);
        export.setOnClickListener(v -> confirmExport()); importFile.setOnClickListener(v -> pickImport());
        setContentView(root);
    }
    private Button button(LinearLayout root,String title) { Button b=new Button(this); b.setText(title); root.addView(b); return b; }
    private void busy(boolean value) { export.setEnabled(!value); importFile.setEnabled(!value); }
    private String raw() { return library.getString("data","ROUTELIB1"); }
    private void confirmExport() {
        final byte[] bytes;
        try {
            RouteLibrary snapshot=RouteLibrary.decode(raw());
            if (snapshot.names().isEmpty()) throw new IllegalArgumentException("路线库为空");
            bytes=snapshot.encode().getBytes(StandardCharsets.US_ASCII);
        } catch (RuntimeException e) { status.setText("路线库为空或数据无效；未导出。"); return; }
        new AlertDialog.Builder(this).setMessage("备份文件未加密，包含路线文字和绑定快照。请选择可信位置；导出的是当前快照，继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("选择位置",(d,w) -> {
                    pendingExport=bytes;
                    try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"route-library.paodao"),EXPORT); }
                    catch (ActivityNotFoundException e) { pendingExport=null; status.setText("系统没有可用文件选择器。"); }
                }).show();
    }
    private void pickImport() {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT); }
        catch (ActivityNotFoundException e) { status.setText("系统没有可用文件选择器。"); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result!=RESULT_OK || data==null || data.getData()==null) { if (request==EXPORT) pendingExport=null; return; }
        if (request==EXPORT) {
            byte[] bytes=pendingExport; pendingExport=null;
            if (bytes==null) { status.setText("导出快照丢失，目标文件可能为空；请重新导出。"); return; }
            write(data.getData(),bytes);
        } else if (request==IMPORT) read(data.getData());
    }
    private void write(Uri uri,byte[] bytes) {
        busy(true); status.setText("正在写入未加密路线库备份……");
        worker.execute(() -> {
            boolean ok=false;
            try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                if (out==null) throw new IOException("Cannot open"); out.write(bytes); out.flush(); ok=true;
            } catch (IOException | RuntimeException e) { ok=false; }
            final boolean done=ok;
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(done ? "已写入未加密路线库备份。" : "写入失败，目标文件可能为空或不完整。"); } });
        });
    }
    private void read(Uri uri) {
        busy(true); status.setText("正在读取备份……");
        worker.execute(() -> {
            RouteLibrary parsed=null;
            try (InputStream in=getContentResolver().openInputStream(uri)) {
                if (in==null) throw new IOException("Cannot open");
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[4096]; int n;
                while ((n=in.read(buffer))!=-1) {
                    if (Thread.currentThread().isInterrupted() || n==0 || out.size()>RouteLibrary.MAX_SERIALIZED-n) throw new IOException("Invalid length");
                    for (int i=0;i<n;i++) if ((buffer[i]&0x80)!=0) throw new IOException("Non ASCII");
                    out.write(buffer,0,n);
                }
                parsed=RouteLibrary.decode(new String(out.toByteArray(),StandardCharsets.US_ASCII));
                if (parsed.names().isEmpty()) parsed=null;
            } catch (IOException | RuntimeException e) { parsed=null; }
            final RouteLibrary incoming=parsed;
            runOnUiThread(() -> { if (!destroyed) { busy(false); confirmImport(incoming); } });
        });
    }
    private void confirmImport(RouteLibrary incoming) {
        if (incoming==null) { status.setText("备份为空、无效或过大；没有导入。"); return; }
        final String before,merged;
        try { before=raw(); merged=RouteLibrary.decode(before).merged(incoming).encode(); }
        catch (RuntimeException e) { status.setText("本机路线库无效、名称冲突或超过10条；整批未导入。"); return; }
        new AlertDialog.Builder(this).setMessage("将合并 "+incoming.names().size()+" 条路线快照；不会恢复检查点、阶段、动作库或当前设备配置，也不自动运行。继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("确认合并",(d,w) -> {
                    try {
                        if (!before.equals(raw())) { status.setText("路线库已变化；整批未导入，请重新选择备份。"); return; }
                        boolean ok=library.edit().putString("data",merged).commit();
                        status.setText(ok ? "路线库已合并；请逐条人工核对绑定和设备。" : "写入未确认，请重新打开路线库检查。");
                    } catch (RuntimeException e) { status.setText("导入未完成，请重新检查路线库。"); }
                }).show();
    }
    @Override protected void onDestroy() { destroyed=true; worker.shutdownNow(); super.onDestroy(); }
}
