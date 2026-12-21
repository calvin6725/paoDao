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
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** User-directed single-route backup; never imports the action library or current device profile. */
public final class RouteTransferActivity extends Activity {
    private static final int EXPORT=31, IMPORT=32;
    private static final String[] KEYS={"name","spawn","steps","action_name","action_snapshot","profile_snapshot"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private Button backup, restore;
    private TextView status;
    private volatile boolean destroyed;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); prefs=getSharedPreferences("route_draft_v1",MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView help=new TextView(this);
        help.setText("路线备份含已保存路线文字及绑定快照，不含动作方案库、当前设备配置或图片。文件未加密，可能包含敏感内容；文件提供方可能联网，请选择可信位置。恢复会覆盖本机已保存路线，不代表设备匹配或可以执行。"); root.addView(help);
        backup=new Button(this); backup.setText("备份已保存路线"); root.addView(backup);
        restore=new Button(this); restore.setText("恢复路线（覆盖当前路线）"); root.addView(restore);
        status=new TextView(this); root.addView(status);
        backup.setOnClickListener(v -> {
            try { new RouteArchive(current()); }
            catch (IllegalArgumentException e) { status.setText("当前已保存路线不完整或无效；未导出。"); return; }
            new AlertDialog.Builder(this).setMessage("路线备份未加密，可能包含敏感内容。请选择可信位置，继续吗？")
                    .setNegativeButton("取消",null).setPositiveButton("选择位置",(d,w)->launch(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"route.paodao"),EXPORT)).show();
        });
        restore.setOnClickListener(v -> launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT));
        setContentView(root);
    }
    private void launch(Intent i,int request) {
        try { startActivityForResult(i,request); } catch (ActivityNotFoundException e) { status.setText("系统没有可用文件选择器。"); }
    }
    private String[] current() {
        String[] values=new String[KEYS.length]; for (int i=0;i<KEYS.length;i++) values[i]=prefs.getString(KEYS[i],""); return values;
    }
    private void busy(boolean b) { backup.setEnabled(!b); restore.setEnabled(!b); }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == EXPORT) export(data.getData()); else if (request == IMPORT) load(data.getData());
    }
    private void export(Uri uri) {
        final byte[] bytes;
        try { bytes=new RouteArchive(current()).encode().getBytes(StandardCharsets.US_ASCII); }
        catch (IllegalArgumentException e) { status.setText("当前路线无效；目标文件可能为空，请检查。"); return; }
        busy(true); status.setText("正在备份路线……");
        worker.execute(() -> {
            boolean ok=false;
            try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                if (out == null) throw new IOException("Cannot open"); out.write(bytes); out.flush(); ok=true;
            } catch (IOException | RuntimeException e) { ok=false; }
            final boolean done=ok;
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(done ? "已写入路线备份，未加密。" : "备份失败，目标文件可能为空或不完整。"); } });
        });
    }
    private void load(Uri uri) {
        busy(true); status.setText("正在读取备份……");
        worker.execute(() -> {
            RouteArchive parsed=null;
            try (InputStream in=getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot open");
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[4096]; int n;
                while ((n=in.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted() || n==0 || out.size()>RouteArchive.MAX_BYTES-n) throw new IOException("Invalid length");
                    for (int i=0;i<n;i++) if ((buffer[i]&0x80)!=0) throw new IOException("Non ASCII");
                    out.write(buffer,0,n);
                }
                parsed=RouteArchive.decode(new String(out.toByteArray(),StandardCharsets.US_ASCII));
            } catch (IOException | RuntimeException e) { parsed=null; /* preserve current route */ }
            final RouteArchive archive=parsed;
            runOnUiThread(() -> {
                if (destroyed) return; busy(false);
                if (archive == null) { status.setText("文件无效或过大；没有覆盖路线。"); return; }
                final String[] before=current();
                new AlertDialog.Builder(this).setMessage("将覆盖本机已保存路线。动作方案库和当前设备配置不会恢复；绑定需要重新核对。继续吗？")
                        .setNegativeButton("取消",null).setPositiveButton("覆盖路线",(d,w)->restore(archive,before)).show();
            });
        });
    }
    private void restore(RouteArchive archive,String[] before) {
        if (!Arrays.equals(before,current())) { status.setText("本机路线已变化；未覆盖，请重新选择备份。"); return; }
        SharedPreferences.Editor edit=prefs.edit();
        for (int i=0;i<KEYS.length;i++) {
            String value=archive.get(i);
            if (i>=3 && value.isEmpty()) edit.remove(KEYS[i]); else edit.putString(KEYS[i],value);
        }
        boolean ok=edit.commit();
        status.setText(ok ? "路线已恢复；请恢复动作方案并重新核对设备配置和绑定，不可直接运行。" : "写入失败；请重新打开应用检查路线数据。");
    }
    @Override protected void onDestroy() { destroyed=true; worker.shutdownNow(); super.onDestroy(); }
}
