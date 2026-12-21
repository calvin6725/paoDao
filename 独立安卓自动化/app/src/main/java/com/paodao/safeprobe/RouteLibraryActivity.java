package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Arrays;
import java.util.List;

/** Manually maintains local route snapshots; no game selection or execution. */
public final class RouteLibraryActivity extends Activity {
    private static final String[] KEYS={"name","spawn","steps","action_name","action_snapshot","profile_snapshot"};
    private SharedPreferences library,route;
    private Spinner choices;
    private TextView status;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        library=getSharedPreferences("route_library_v1",MODE_PRIVATE); route=getSharedPreferences("route_draft_v1",MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView notice=new TextView(this);
        notice.setText("最多保存10份本机路线快照。只能手动切换，不能识别出生点或运行游戏；同名覆盖需确认。只包含路线及动作/设备绑定快照，不包含动作方案库、检查点、阶段标签或图片；卸载会删除。现有单路线备份不包含此路线库。"); root.addView(notice);
        choices=new Spinner(this); root.addView(choices);
        Button save=button(root,"将当前已保存路线存入路线库");
        Button use=button(root,"将选中路线载入当前草稿");
        Button delete=button(root,"删除选中路线快照");
        Button transfer=button(root,"备份或合并路线库");
        status=new TextView(this); root.addView(status);
        save.setOnClickListener(v -> save()); use.setOnClickListener(v -> use()); delete.setOnClickListener(v -> delete());
        transfer.setOnClickListener(v -> startActivity(new Intent(this,RouteLibraryTransferActivity.class)));
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll); refresh();
    }
    @Override protected void onResume() { super.onResume(); if (choices!=null && status!=null) refresh(); }
    private Button button(LinearLayout root,String text) { Button b=new Button(this); b.setText(text); root.addView(b); return b; }
    private String raw() { return library.getString("data","ROUTELIB1"); }
    private String[] current() { String[] v=new String[KEYS.length]; for (int i=0;i<KEYS.length;i++) v[i]=route.getString(KEYS[i],""); return v; }
    private void refresh() {
        try {
            List<String> names=RouteLibrary.decode(raw()).names();
            ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
            a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); choices.setAdapter(a);
            status.setText(names.isEmpty() ? "路线库为空。" : "选择一条快照；仍须人工核对绑定与设备。");
        } catch (RuntimeException e) { choices.setAdapter(null); status.setText("路线库数据无效；已保留原数据，不允许覆盖。"); }
    }
    private void save() {
        final String before, snapshot; final boolean exists;
        try {
            before=raw(); RouteLibrary parsed=RouteLibrary.decode(before);
            snapshot=new RouteArchive(current()).encode();
            String name=RouteArchive.decode(snapshot).get(0); exists=parsed.get(name)!=null;
            parsed.put(snapshot,exists); parsed.encode();
        } catch (RuntimeException e) { status.setText("路线不完整、路线库无效或已满；没有保存。"); return; }
        new AlertDialog.Builder(this).setMessage(exists ? "路线库已有同名快照，将覆盖它。检查点和阶段标签不会保存。继续吗？" : "将已保存路线存为快照。检查点和阶段标签不会保存。继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("确认保存",(d,w) -> {
                    try {
                        if (!before.equals(raw()) || !snapshot.equals(new RouteArchive(current()).encode())) { status.setText("路线或路线库已变化，未覆盖；请重新操作。"); return; }
                        RouteLibrary next=RouteLibrary.decode(before); next.put(snapshot,exists);
                        boolean ok=library.edit().putString("data",next.encode()).commit();
                        if (ok) { refresh(); status.setText("路线快照已保存；仅用于人工核对。"); }
                        else status.setText("保存未确认，请重新打开检查。");
                    } catch (RuntimeException e) { status.setText("保存未完成，请重新检查数据。"); }
                }).show();
    }
    private void use() {
        final String before,selected; final String[] currentBefore;
        try {
            before=raw(); RouteLibrary parsed=RouteLibrary.decode(before); String name=(String)choices.getSelectedItem();
            selected=parsed.get(name); if (selected==null) throw new IllegalArgumentException();
            currentBefore=current();
        } catch (RuntimeException e) { status.setText("请先选择有效路线快照。"); return; }
        new AlertDialog.Builder(this).setMessage("载入会覆盖当前已保存路线；检查点和阶段草稿不随路线切换，需重新核对。动作方案库和设备配置不会改变。继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("确认载入",(d,w) -> {
                    try {
                        if (!before.equals(raw()) || !Arrays.equals(currentBefore,current())) { status.setText("路线或路线库已变化，未覆盖；请重新操作。"); return; }
                        RouteArchive archive=RouteArchive.decode(selected); SharedPreferences.Editor edit=route.edit();
                        for (int i=0;i<KEYS.length;i++) { String value=archive.get(i); if (i>=3 && value.isEmpty()) edit.remove(KEYS[i]); else edit.putString(KEYS[i],value); }
                        boolean ok=edit.commit();
                        status.setText(ok ? "已载入当前路线；请返回编辑页重新载入并核对绑定、设备和检查点。" : "写入未确认，请重新检查当前路线。");
                    } catch (RuntimeException e) { status.setText("载入未完成，请重新检查数据。"); }
                }).show();
    }
    private void delete() {
        final String before,name;
        try { before=raw(); RouteLibrary parsed=RouteLibrary.decode(before); name=(String)choices.getSelectedItem(); if (parsed.get(name)==null) throw new IllegalArgumentException(); }
        catch (RuntimeException e) { status.setText("请先选择有效路线快照。"); return; }
        new AlertDialog.Builder(this).setMessage("删除所选路线快照？不会删除当前已保存路线。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> {
                    try {
                        if (!before.equals(raw())) { status.setText("路线库已变化，未删除；请重新操作。"); return; }
                        RouteLibrary next=RouteLibrary.decode(before); if (!next.remove(name)) throw new IllegalArgumentException();
                        boolean ok=library.edit().putString("data",next.encode()).commit();
                        if (ok) { refresh(); status.setText("已删除所选快照，当前路线不变。"); }
                        else status.setText("删除未确认，请重新打开检查。");
                    } catch (RuntimeException e) { status.setText("删除未完成，请重新检查数据。"); }
                }).show();
    }
}
