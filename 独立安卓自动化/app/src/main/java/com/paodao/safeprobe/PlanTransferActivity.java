package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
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

/** User-selected local document transfer; a backup is not encryption. */
public final class PlanTransferActivity extends Activity {
    private static final int IMPORT = 1, EXPORT = 2, MAX_BYTES = 300000;
    private TextView status;
    private SharedPreferences prefs;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("action_draft_v1", MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView help=new TextView(this);
        help.setText("动作方案备份（不包含路线文字草稿）。备份不是加密文件，可能含私人信息；请选择可信本地文件。恢复只合并不同名称，发现同名或超限则整批拒绝。不会执行任何动作。");
        root.addView(help);
        Button backup=new Button(this); backup.setText("备份动作方案到文件"); root.addView(backup);
        Button restore=new Button(this); restore.setText("从文件恢复动作方案"); root.addView(restore);
        status=new TextView(this); root.addView(status);
        backup.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("备份未加密，将写入你选择的位置。继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("选择位置",(d,w)-> {
                    Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"action-plans.paodao");
                    launch(i,EXPORT);
                }).show());
        restore.setOnClickListener(v -> {
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            launch(i,IMPORT);
        });
        setContentView(root);
    }
    private void launch(Intent intent, int request) {
        try { startActivityForResult(intent, request); }
        catch (android.content.ActivityNotFoundException e) { status.setText("系统未提供文件选择器。"); }
    }
    private ActionLibrary currentLibrary() {
        if (prefs.contains("library")) return ActionLibrary.decode(prefs.getString("library", ""));
        ActionLibrary lib=new ActionLibrary(); String legacy=prefs.getString("actions", "");
        if (!legacy.isEmpty()) {
            try { lib.put("旧版草稿",legacy); }
            catch (IllegalArgumentException e) { throw new IllegalArgumentException("旧草稿无效，请先复制备份；原数据未覆盖"); }
        }
        return lib;
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri=data.getData();
        if (request == EXPORT) exportTo(uri);
        else if (request == IMPORT) importFrom(uri);
    }
    private void exportTo(Uri uri) {
        try {
            byte[] bytes=currentLibrary().encode().getBytes(StandardCharsets.US_ASCII);
            try (OutputStream output=getContentResolver().openOutputStream(uri, "wt")) {
                if (output == null) throw new IOException("文件无法打开");
                output.write(bytes); output.flush();
            }
            status.setText("备份已写入所选文件；未加密。路线文字草稿不在备份中。");
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            status.setText("备份失败；目标文件可能不完整，请检查后重试。");
        }
    }
    private void importFrom(Uri uri) {
        try {
            byte[] buffer=new byte[4096]; ByteArrayOutputStream out=new ByteArrayOutputStream();
            try (InputStream input=getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("文件无法打开");
                int n;
                while ((n=input.read(buffer)) != -1) {
                    if (n == 0) throw new IOException("文件读取未推进");
                    if (out.size() + n > MAX_BYTES) throw new IOException("文件过大");
                    for (int k=0;k<n;k++) if ((buffer[k] & 0x80) != 0) throw new IOException("格式错误");
                    out.write(buffer,0,n);
                }
            }
            String encoded=new String(out.toByteArray(), StandardCharsets.US_ASCII);
            ActionLibrary incoming=ActionLibrary.decode(encoded);
            currentLibrary().merged(incoming); // Validate the whole merge before asking.
            new AlertDialog.Builder(this).setMessage("将恢复 " + incoming.names().size() + " 个方案，保留现有方案。继续吗？")
                    .setNegativeButton("取消",null).setPositiveButton("恢复",(d,w)->mergeAndSave(encoded)).show();
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            status.setText("恢复失败：文件无效、过大、存在同名方案或超过上限；原方案未覆盖。");
        }
    }
    private void mergeAndSave(String encoded) {
        try {
            // Re-read current data in case it changed while the confirmation was open.
            ActionLibrary merged=currentLibrary().merged(ActionLibrary.decode(encoded));
            boolean ok=prefs.edit().putString("library",merged.encode()).commit();
            status.setText(ok ? "恢复完成；当前选中方案未改变。" : "恢复写入失败，请重新打开应用检查方案列表。");
        } catch (IllegalArgumentException e) { status.setText("恢复失败：当前方案已变化、存在同名或超过上限；未提交合并。"); }
    }
}
