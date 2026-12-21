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

/** User-directed, unencrypted annotation transfer; never restores a route or executes actions. */
public final class RehearsalTransferActivity extends Activity {
    private static final int EXPORT=61, IMPORT_CHECKPOINTS=62, IMPORT_STAGES=63;
    private static final String[] KEYS={"name","spawn","steps","action_name","action_snapshot","profile_snapshot"};
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private TextView status;
    private Button export,importCheckpoints,importStages;
    private byte[] pendingExport;
    private volatile boolean destroyed;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView help=new TextView(this);
        help.setText("备份当前路线绑定的检查点和阶段标签；不备份路线库、动作库或图片。文件未加密，含路线和人工文字，文件提供方可能联网，请选择可信本地位置。恢复前先手动恢复完全相同的路线，每次只能确认覆盖一种资料；不会运行游戏。"); root.addView(help);
        export=button(root,"备份当前路线演练资料");
        importCheckpoints=button(root,"从备份恢复检查点（覆盖检查点）");
        importStages=button(root,"从备份恢复阶段标签（覆盖阶段）");
        status=new TextView(this); root.addView(status);
        export.setOnClickListener(v -> confirmExport());
        importCheckpoints.setOnClickListener(v -> pick(IMPORT_CHECKPOINTS));
        importStages.setOnClickListener(v -> pick(IMPORT_STAGES));
        setContentView(root);
    }
    private Button button(LinearLayout root,String label) { Button b=new Button(this); b.setText(label); root.addView(b); return b; }
    private void busy(boolean value) { export.setEnabled(!value); importCheckpoints.setEnabled(!value); importStages.setEnabled(!value); }
    private String currentRoute() {
        SharedPreferences route=getSharedPreferences("route_draft_v1",MODE_PRIVATE);
        String[] fields=new String[KEYS.length]; for (int i=0;i<KEYS.length;i++) fields[i]=route.getString(KEYS[i],"");
        return new RouteArchive(fields).encode();
    }
    private SharedPreferences annotations(boolean checkpoints) {
        return getSharedPreferences(checkpoints ? "checkpoint_draft_v1" : "route_stage_draft_v1",MODE_PRIVATE);
    }
    /** Null marks a missing key, not an empty stored value. */
    private String[] savedState(SharedPreferences p) {
        return new String[]{p.contains("archive") ? p.getString("archive","") : null, p.contains("text") ? p.getString("text","") : null};
    }
    private String boundText(SharedPreferences p,String route) {
        String[] state=savedState(p);
        if (state[0]==null && state[1]==null) return "";
        if (state[0]==null || state[1]==null || !route.equals(state[0]) || state[1].isEmpty())
            throw new IllegalArgumentException("旧资料与当前路线不一致或数据无效");
        return state[1];
    }
    private void confirmExport() {
        final byte[] data;
        try {
            String route=currentRoute();
            data=new RehearsalArchive(route,boundText(annotations(true),route),boundText(annotations(false),route))
                    .encode().getBytes(StandardCharsets.US_ASCII);
        } catch (RuntimeException e) { status.setText("路线或演练资料缺失、损坏或不属于当前路线；未导出。"); return; }
        new AlertDialog.Builder(this).setMessage("文件未加密，包含路线和演练文字；请选择可信位置。导出的是现在的快照，继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("选择位置",(d,w) -> {
                    pendingExport=data;
                    try { startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"rehearsal.paodao"),EXPORT); }
                    catch (ActivityNotFoundException e) { pendingExport=null; status.setText("系统没有可用文件选择器。"); }
                }).show();
    }
    private void pick(int request) {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),request); }
        catch (ActivityNotFoundException e) { status.setText("系统没有可用文件选择器。"); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result!=RESULT_OK || data==null || data.getData()==null) { if (request==EXPORT) pendingExport=null; return; }
        if (request==EXPORT) {
            byte[] bytes=pendingExport; pendingExport=null;
            if (bytes==null) { status.setText("导出快照已丢失，目标文件可能为空；请重新导出。"); return; }
            write(data.getData(),bytes);
        } else if (request==IMPORT_CHECKPOINTS || request==IMPORT_STAGES) read(data.getData(),request==IMPORT_CHECKPOINTS);
    }
    private void write(Uri uri,byte[] bytes) {
        busy(true); status.setText("正在写入未加密备份……");
        worker.execute(() -> {
            boolean ok=false;
            try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                if (out==null) throw new IOException("Cannot open"); out.write(bytes); out.flush(); ok=true;
            } catch (IOException | RuntimeException e) { ok=false; }
            final boolean done=ok;
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(done ? "已写入未加密演练备份。" : "写入失败，目标文件可能为空或不完整。"); } });
        });
    }
    private void read(Uri uri,boolean checkpoints) {
        busy(true); status.setText("正在读取备份……");
        worker.execute(() -> {
            RehearsalArchive parsed=null;
            try (InputStream in=getContentResolver().openInputStream(uri)) {
                if (in==null) throw new IOException("Cannot open");
                ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buffer=new byte[4096]; int n;
                while ((n=in.read(buffer))!=-1) {
                    if (Thread.currentThread().isInterrupted() || n==0 || out.size()>RehearsalArchive.MAX_BYTES-n) throw new IOException("Invalid length");
                    for (int i=0;i<n;i++) if ((buffer[i]&0x80)!=0) throw new IOException("Non ASCII");
                    out.write(buffer,0,n);
                }
                parsed=RehearsalArchive.decode(new String(out.toByteArray(),StandardCharsets.US_ASCII));
            } catch (IOException | RuntimeException e) { parsed=null; }
            final RehearsalArchive archive=parsed;
            runOnUiThread(() -> { if (!destroyed) { busy(false); confirmRestore(archive,checkpoints); } });
        });
    }
    private void confirmRestore(RehearsalArchive archive,boolean checkpoints) {
        if (archive==null) { status.setText("文件无效或过大；未覆盖资料。"); return; }
        final String text=checkpoints ? archive.checkpoints : archive.stages;
        if (text.isEmpty()) { status.setText("备份不包含所选资料；未覆盖。"); return; }
        final String[] before;
        try {
            if (!archive.route.equals(currentRoute())) { status.setText("当前已保存路线与备份不完全一致；未覆盖。请先人工恢复并核对路线。"); return; }
            before=savedState(annotations(checkpoints));
        } catch (RuntimeException e) { status.setText("当前路线或资料无效；未覆盖。"); return; }
        String type=checkpoints ? "检查点" : "阶段标签";
        new AlertDialog.Builder(this).setMessage("将覆盖当前已保存的"+type+"；其他资料不变。已匹配路线快照，但这不验证设备或游戏。继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("确认覆盖",(d,w) -> {
                    try {
                        SharedPreferences target=annotations(checkpoints);
                        if (!archive.route.equals(currentRoute()) || !Arrays.equals(before,savedState(target))) { status.setText("路线或目标资料已变化；未覆盖，请重新选择备份。"); return; }
                        boolean ok=target.edit().putString("archive",archive.route).putString("text",text).commit();
                        status.setText(ok ? "已恢复"+type+"；请人工核对内容。" : "写入未确认，请重新打开检查。");
                    } catch (RuntimeException e) { status.setText("恢复未完成，请重新检查资料。"); }
                }).show();
    }
    @Override protected void onDestroy() { destroyed=true; worker.shutdownNow(); super.onDestroy(); }
}
