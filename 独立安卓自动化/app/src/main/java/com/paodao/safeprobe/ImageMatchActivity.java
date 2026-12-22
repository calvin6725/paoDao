package com.paodao.safeprobe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.EditText;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Manual, disposable diagnostics; can receive one explicitly captured in-process frame. */
public final class ImageMatchActivity extends Activity {
    private static final int FRAME=11, TEMPLATE=12, EXPORT_TEMPLATE=13, CAPTURE_FRAME=14, MAX_BYTES=8*1024*1024, MAX_PIXELS=2_000_000;
    private static final class Image {
        final int[] pixels; final int width,height;
        final OfflineAuditSession.SampleKey sample,source;
        Image(int[] pixels,int width,int height,OfflineAuditSession.SampleKey sample,OfflineAuditSession.SampleKey source) {
            this.pixels=pixels; this.width=width; this.height=height; this.sample=sample; this.source=source;
        }
    }
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final OfflineTemplateBank bank=new OfflineTemplateBank();
    private final OfflineAuditSession audit=new OfflineAuditSession();
    private Image frame,template;
    private TextView status, selection, bankStatus, auditStatus,coverageStatus,auditBreakdown;
    private Spinner expectedScene,templateToRemove;
    private DiagnosticPreview preview;
    private RadioGroup selectionMode;
    private RadioButton selectTemplate, selectSearch;
    private CheckBox saveCandidateRegion;
    private Button chooseFrame,chooseTemplate,run,crop,exportTemplate,clearRegion,addScene,clearScenes,scanScenes,clearAudit,checkCoverage,removeScene,captureFrame,previewCandidate;
    private EditText left, top, right, bottom, threshold, cropLeft, cropTop, cropRight, cropBottom, sceneName;
    private volatile boolean destroyed;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView help=new TextView(this);
        help.setText("离线图片诊断：手动选择一张画面图和一张模板图。本页只比较手选图片或采集页手动传入的单帧，不主动截图、不自动保存图片、不触发动作。请选择可信本地文件，系统文件提供方可能使用网络。图片需不透明；关闭或旋转页面后需重新选择。结果坐标是图片像素，不是设备触控坐标。按文件像素方向读取，不自动旋转；可调阈值仅供实验，不能证明游戏识别可靠。"); root.addView(help);
        chooseFrame=new Button(this); chooseFrame.setText("选择画面图"); root.addView(chooseFrame);
        captureFrame=new Button(this); captureFrame.setText("采集单帧并显示候选（需系统授权）"); root.addView(captureFrame);
        Button live=new Button(this); live.setText("实时采集并显示候选（需模板及系统授权）"); root.addView(live);
        live.setOnClickListener(v -> startLiveCapture());
        previewCandidate=new Button(this); previewCandidate.setText("显示当前画面的候选（不需标注）"); root.addView(previewCandidate);
        chooseTemplate=new Button(this); chooseTemplate.setText("选择模板图"); root.addView(chooseTemplate);
        TextView previewHelp=new TextView(this); previewHelp.setText("选择选区用途后在画面中拖动；红框为选择、裁剪或匹配区域，不是设备触控位置。"); root.addView(previewHelp);
        selectionMode=new RadioGroup(this); selectionMode.setOrientation(RadioGroup.HORIZONTAL);
        selectTemplate=new RadioButton(this); selectTemplate.setText("选择模板"); selectTemplate.setId(android.view.View.generateViewId());
        selectSearch=new RadioButton(this); selectSearch.setText("选择搜索区域"); selectSearch.setId(android.view.View.generateViewId());
        selectionMode.addView(selectTemplate); selectionMode.addView(selectSearch); selectionMode.check(selectTemplate.getId()); root.addView(selectionMode);
        preview=new DiagnosticPreview(this);
        root.addView(preview,new LinearLayout.LayoutParams(-1,(int)(220*getResources().getDisplayMetrics().density)));
        TextView cropHelp=new TextView(this); cropHelp.setText("也可从已选画面裁剪模板：填写图片像素边界，右、下不包含。裁剪会替换当前模板，仅保存在本页内存。最大20万像素。"); root.addView(cropHelp);
        cropLeft=numberField(root,"模板左边界"); cropTop=numberField(root,"模板上边界");
        cropRight=numberField(root,"模板右边界（不含）"); cropBottom=numberField(root,"模板下边界（不含）");
        preview.setSelectionListener(rect -> {
            if (selectionMode.getCheckedRadioButtonId() == selectSearch.getId()) {
                left.setText(Integer.toString(rect.left)); top.setText(Integer.toString(rect.top));
                right.setText(Integer.toString(rect.right)); bottom.setText(Integer.toString(rect.bottom));
                status.setText("已填入搜索区域；尚未匹配。区域外的候选不会参与比较。");
            } else {
                cropLeft.setText(Integer.toString(rect.left)); cropTop.setText(Integer.toString(rect.top));
                cropRight.setText(Integer.toString(rect.right)); cropBottom.setText(Integer.toString(rect.bottom));
                status.setText("已填入模板选区；请点击裁剪模板。当前尚未裁剪或匹配。");
            }
        });
        crop=new Button(this); crop.setText("从画面裁剪模板"); root.addView(crop);
        exportTemplate=new Button(this); exportTemplate.setText("导出当前模板为 PNG"); root.addView(exportTemplate);
        exportTemplate.setOnClickListener(v -> confirmExport());
        TextView roiHelp=new TextView(this); roiHelp.setText("搜索区域：全留空搜索整张画面；或填写左、上、右、下像素边界（右、下不包含）。缩小区域可减少计算。匹配位置仅在所选区域内唯一。"); root.addView(roiHelp);
        left=numberField(root,"左边界"); top=numberField(root,"上边界");
        right=numberField(root,"右边界（不含）"); bottom=numberField(root,"下边界（不含）");
        clearRegion=new Button(this); clearRegion.setText("清除搜索区域（改为全图）"); root.addView(clearRegion);
        clearRegion.setOnClickListener(v -> { left.setText(""); top.setText(""); right.setText(""); bottom.setText(""); preview.clearMarker(); status.setText("搜索范围已改为全图；尚未匹配。"); });
        threshold=numberField(root,"相似度百分比（90–100）"); threshold.setText("100");
        run=new Button(this); run.setText("开始离线比较"); root.addView(run);
        TextView multiHelp=new TextView(this); multiHelp.setText("多场景静态图片诊断：将当前模板命名后加入候选（总共最多8张）；同名不同图片属于同一场景。增加模板可能增加误报，需用独立图片验证。再选择要比较的画面。若模板名称与所有路线出生点文字完全对应，可显示供人工核对的路线候选；只比较手选静态图，不识别实时画面、不切换或执行路线。离开页面后模板候选丢失。"); root.addView(multiHelp);
        sceneName=new EditText(this); sceneName.setSingleLine(true); sceneName.setHint("场景名称（最多40字）"); sceneName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)}); root.addView(sceneName);
        saveCandidateRegion=new CheckBox(this);
        saveCandidateRegion.setText("加入候选时保存上方搜索区域（须填写四个边界，之后仅适用于相同尺寸画面）"); root.addView(saveCandidateRegion);
        TextView perRegionHelp=new TextView(this);
        perRegionHelp.setText("勾选后每张候选可用独立区域；未勾选的候选使用比较时上方的共用区域。改动候选须删除后重新添加。区域以外不比较，不代表全图唯一。"); root.addView(perRegionHelp);
        addScene=new Button(this); addScene.setText("将当前模板加入场景候选"); root.addView(addScene);
        templateToRemove=new Spinner(this); root.addView(templateToRemove);
        removeScene=new Button(this); removeScene.setText("删除选中的一张候选模板"); root.addView(removeScene);
        clearScenes=new Button(this); clearScenes.setText("清空场景候选"); root.addView(clearScenes);
        scanScenes=new Button(this); scanScenes.setText("比较当前画面的场景候选"); root.addView(scanScenes);
        bankStatus=new TextView(this); root.addView(bankStatus);
        checkCoverage=new Button(this); checkCoverage.setText("核对路线出生点模板名称（离线）"); root.addView(checkCoverage);
        coverageStatus=new TextView(this); coverageStatus.setText("尚未核对本机路线及模板名称。结果仅基于本地草稿，不代表真实出生点或识别准确率。"); root.addView(coverageStatus);
        checkCoverage.setOnClickListener(v -> checkCoverage());
        TextView auditHelp=new TextView(this); auditHelp.setText("人工标注：每次比较前选择图片所属候选或不属于任何候选。仅记录本页内存；相同像素的图片会被提示可能重复而不计数，参数变化后下一次有效记录会重置统计。指纹可能碰撞或漏掉修改过的副本，不能证明样本独立或实机准确率。"); root.addView(auditHelp);
        expectedScene=new Spinner(this); root.addView(expectedScene);
        auditStatus=new TextView(this); root.addView(auditStatus);
        auditBreakdown=new TextView(this); root.addView(auditBreakdown);
        clearAudit=new Button(this); clearAudit.setText("清空人工标注统计"); root.addView(clearAudit);
        clearAudit.setOnClickListener(v -> { audit.clear(); renderAudit(); status.setText("统计已清空。"); });
        renderBank(); renderAudit();
        selection=new TextView(this); root.addView(selection);
        status=new TextView(this); status.setText("请选择两张图片。单个文件最多8 MiB、200万像素；模板需不大于画面。"); root.addView(status);
        chooseFrame.setOnClickListener(v -> choose(FRAME)); chooseTemplate.setOnClickListener(v -> choose(TEMPLATE));
        captureFrame.setOnClickListener(v -> {
            if (bank.size()==0) { status.setText("请先添加出生点候选模板，再请求单帧采集。"); return; }
            startActivityForResult(new Intent(this,CaptureProbeActivity.class).putExtra("return_capture",true),CAPTURE_FRAME);
        });
        previewCandidate.setOnClickListener(v -> previewCandidates());
        run.setOnClickListener(v -> compare()); crop.setOnClickListener(v -> cropTemplate());
        addScene.setOnClickListener(v -> addScene());
        removeScene.setOnClickListener(v -> removeScene());
        clearScenes.setOnClickListener(v -> { bank.clear(); audit.clear(); renderBank(); renderAudit(); status.setText("场景候选和统计已清空。"); });
        scanScenes.setOnClickListener(v -> scanScenes()); renderSelection();
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll);
        if (getIntent().hasExtra("capture_session")) acceptCapture(getIntent().getLongExtra("capture_session",-1),false);
    }
    /** Snapshot the existing diagnostic configuration; no image frames leave this process. */
    private void startLiveCapture() {
        if (frame==null) { status.setText("请先选择与采集画面相同尺寸的参考画面，准备模板及搜索区域。"); return; }
        try {
            List<OfflineSceneScanner.Candidate> specs=bank.candidates(left.getText().toString(),top.getText().toString(),right.getText().toString(),bottom.getText().toString(),
                    threshold.getText().toString(),frame.width,frame.height);
            OfflineSceneScanner.checkedWork(frame.width,frame.height,specs);
            long token=LiveCaptureSession.INSTANCE.create(frame.width,frame.height,specs,android.os.SystemClock.elapsedRealtime());
            try { startActivity(new Intent(this,LiveCaptureActivity.class).putExtra("live_session",token)); }
            catch (RuntimeException ex) { LiveCaptureSession.INSTANCE.stop(token,"页面无法打开。",android.os.SystemClock.elapsedRealtime()); throw ex; }
        } catch (RuntimeException error) {
            String message="无法准备实时识别："+error.getMessage();
            status.setText(message);
            new AlertDialog.Builder(this).setTitle("尚未开始实时采集").setMessage(message).setPositiveButton("知道了",null).show();
        }
    }
    /** Takes the one-use frame only after the user explicitly returns it from the capture page. */
    private void acceptCapture(long id,boolean autoPreview) {
        CaptureInbox.Frame captured=CaptureInbox.INSTANCE.take(id,SystemClock.elapsedRealtime());
        if (captured==null) { status.setText("采集画面已过期、清除或不可用；未载入。"); return; }
        busy(true); status.setText("正在准备单帧诊断画面……");
        worker.execute(() -> {
            OfflineAuditSession.SampleKey key=OfflineAuditSession.fingerprint(captured.pixels,captured.width,captured.height);
            Image selected=new Image(captured.pixels,captured.width,captured.height,key,key);
            runOnUiThread(() -> { if (!destroyed) {
                frame=selected; preview.setImage(selected.pixels,selected.width,selected.height); renderSelection(); busy(false);
                if (autoPreview && bank.size()>0) previewCandidates();
                else status.setText("已载入单次采集画面。它可能已过时或缩放，仅可人工比较，不能代表实时状态，也不允许执行路线。");
            } });
        });
    }
    private void choose(int request) {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),request); }
        catch (ActivityNotFoundException e) { status.setText("系统没有可用的文件选择器。"); }
    }
    private void confirmExport() {
        if (template == null) { status.setText("请先选择或裁剪模板。"); return; }
        new AlertDialog.Builder(this).setMessage("模板可能包含私人或游戏画面。PNG 未加密；系统文件提供方可能联网。请自行选择可信位置，继续吗？")
                .setNegativeButton("取消",null).setPositiveButton("选择位置",(dialog,which) -> {
                    try {
                        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("image/png").putExtra(Intent.EXTRA_TITLE,"paodao-template.png");
                        startActivityForResult(i,EXPORT_TEMPLATE);
                    } catch (ActivityNotFoundException e) { status.setText("系统没有可用的文件选择器。"); }
                }).show();
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (request==CAPTURE_FRAME) {
            if (result==RESULT_OK && data!=null) acceptCapture(data.getLongExtra("capture_session",-1),true);
            else status.setText("未接收采集画面；原画面和候选未更改。");
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == EXPORT_TEMPLATE) { exportTo(data.getData()); return; }
        if (request != FRAME && request != TEMPLATE) return;
        Uri uri=data.getData(); busy(true); status.setText("正在读取所选图片……");
        worker.execute(() -> {
            Image loaded=null;
            try { loaded=readImage(uri); } catch (IOException | RuntimeException e) { /* report generic error on main thread */ }
            final Image value=loaded;
            runOnUiThread(() -> {
                if (destroyed) return;
                if (request == FRAME) {
                    frame=value;
                    if (value == null) preview.setImage(null,0,0); else preview.setImage(value.pixels,value.width,value.height);
                } else { template=value; preview.clearMarker(); }
                renderSelection(); busy(false);
                status.setText(value == null ? "图片读取失败、格式无效或超过限制；该选择已清除。" : "图片已载入内存；尚未比较。");
            });
        });
    }
    private void exportTo(Uri uri) {
        final Image selected=template;
        if (selected == null) { status.setText("模板已丢失，未写入；所选文件可能为空，请重新选择模板并检查文件。"); return; }
        busy(true); status.setText("正在写入模板……");
        worker.execute(() -> {
            boolean ok=false; Bitmap bitmap=null;
            try {
                bitmap=Bitmap.createBitmap(selected.pixels,selected.width,selected.height,Bitmap.Config.ARGB_8888);
                try (OutputStream output=getContentResolver().openOutputStream(uri,"wt")) {
                    if (output == null) throw new IOException("Cannot open document");
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG,100,output)) throw new IOException("Cannot encode PNG");
                    output.flush();
                }
                ok=true;
            } catch (IOException | RuntimeException e) { /* report generic error without exposing paths */ }
            finally { if (bitmap != null) bitmap.recycle(); }
            final boolean success=ok;
            runOnUiThread(() -> { if (!destroyed) {
                busy(false); status.setText(success ? "模板已写入所选位置；未加密，不能证明识别有效。" : "导出失败；所选文件可能为空或不完整，请检查后重试。");
            } });
        });
    }
    private Image readImage(Uri uri) throws IOException {
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        try (InputStream in=getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot open image");
            byte[] block=new byte[8192]; int n;
            while ((n=in.read(block)) != -1) {
                if (Thread.currentThread().isInterrupted() || n == 0 || output.size() > MAX_BYTES-n) throw new IOException("Image too large or interrupted");
                output.write(block,0,n);
            }
        }
        byte[] bytes=output.toByteArray();
        BitmapFactory.Options bounds=new BitmapFactory.Options(); bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if (bounds.outWidth < 1 || bounds.outHeight < 1 || bounds.outWidth > 4096 || bounds.outHeight > 4096 ||
                (long)bounds.outWidth*bounds.outHeight > MAX_PIXELS) throw new IOException("Invalid image size");
        BitmapFactory.Options opts=new BitmapFactory.Options(); opts.inPreferredConfig=Bitmap.Config.ARGB_8888; opts.inScaled=false;
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if (bitmap == null) throw new IOException("Invalid image");
        try {
            int w=bitmap.getWidth(), h=bitmap.getHeight();
            if (w != bounds.outWidth || h != bounds.outHeight || (long)w*h > MAX_PIXELS) throw new IOException("Unexpected image size");
            int[] pixels=new int[w*h]; bitmap.getPixels(pixels,0,w,0,0,w,h);
            for (int p:pixels) if ((p >>> 24) != 255) throw new IOException("Transparent image");
            OfflineAuditSession.SampleKey sample=OfflineAuditSession.fingerprint(pixels,w,h);
            return new Image(pixels,w,h,sample,sample);
        } finally { bitmap.recycle(); }
    }
    private void cropTemplate() {
        if (frame == null) { status.setText("请先选择画面图片。"); return; }
        try {
            ImageCrop.Result result=ImageCrop.crop(frame.pixels,frame.width,frame.height,
                    cropLeft.getText().toString(),cropTop.getText().toString(),cropRight.getText().toString(),cropBottom.getText().toString());
            template=new Image(result.pixels,result.width,result.height,null,frame.sample);
            int l=Integer.parseInt(cropLeft.getText().toString()), t=Integer.parseInt(cropTop.getText().toString());
            preview.mark(l,t,l+result.width,t+result.height); renderSelection();
            status.setText("已从当前画面裁剪模板，仅存在本页内存。与来源画面匹配不代表能识别其他画面。");
        } catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；保留原模板。"); }
    }
    private void addScene() {
        if (template == null) { status.setText("请先选择或裁剪当前模板。"); return; }
        try {
            OfflineTemplateBank.Window window=null;
            if (saveCandidateRegion.isChecked()) {
                if (frame==null) throw new IllegalArgumentException("保存独立区域前请先选择参考画面");
                window=OfflineTemplateBank.Window.create(left.getText().toString(),top.getText().toString(),right.getText().toString(),bottom.getText().toString(),
                        frame.width,frame.height,template.width,template.height);
            }
            bank.add(sceneName.getText().toString(),template.pixels,template.width,template.height,template.source,window); audit.clear(); renderBank(); renderAudit();
            status.setText("已复制为内存候选并清空统计。"+(window==null ? "使用比较时的共用区域。" : "已保存独立区域及参考尺寸。")+"更换当前模板不会修改已添加的候选。");
        } catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；没有添加。"); }
    }
    private void removeScene() {
        final int position=templateToRemove.getSelectedItemPosition();
        final long revision=bank.revision();
        List<String> descriptions=bank.templateDescriptions();
        if (position<1 || position>descriptions.size()) { status.setText("请选择要删除的候选模板。"); return; }
        String selected=descriptions.get(position-1);
        new AlertDialog.Builder(this).setTitle("删除候选模板")
                .setMessage("删除"+selected+"？其他候选保留，人工统计会清空；原始图片和当前模板不会删除。")
                .setNegativeButton("取消",null).setPositiveButton("删除",(d,w) -> {
                    try {
                        bank.remove(position,revision); audit.clear(); renderBank(); renderAudit();
                        status.setText("已删除一张候选并清空统计。请重新核对名称覆盖并使用独立图片验证。");
                    } catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；没有删除。"); }
                }).show();
    }
    private void renderBank() {
        if (coverageStatus!=null) coverageStatus.setText("模板候选已变化，请重新核对路线名称；不代表真实出生点覆盖。");
        List<String> names=bank.names(); List<String> descriptions=bank.descriptions();
        bankStatus.setText("候选（仅内存，共"+bank.size()+"张模板）："+(names.isEmpty() ? "无" : android.text.TextUtils.join("、",descriptions)));
        List<String> templateLabels=new ArrayList<>(); templateLabels.add("请选择要删除的模板"); templateLabels.addAll(bank.templateDescriptions());
        ArrayAdapter<String> removeAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,templateLabels);
        removeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); templateToRemove.setAdapter(removeAdapter);
        List<String> labels=new ArrayList<>(); labels.add("请选择人工标注"); labels.add("人工标注：不属于任何候选");
        for (String name:names) labels.add("人工标注："+name);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); expectedScene.setAdapter(adapter);
    }
    private void renderAudit() {
        auditStatus.setText("人工标注统计 "+audit.total()+"/100：正确场景 "+audit.count(RecognitionAudit.Verdict.CORRECT_SCENE)
                +"，正确排除 "+audit.count(RecognitionAudit.Verdict.CORRECT_NONE)+"，误报 "+audit.count(RecognitionAudit.Verdict.FALSE_POSITIVE)
                +"，错场景 "+audit.count(RecognitionAudit.Verdict.WRONG_SCENE)+"，漏报 "+audit.count(RecognitionAudit.Verdict.MISSED_SCENE)
                +"，未判定 "+audit.count(RecognitionAudit.Verdict.INCONCLUSIVE)+"。仅针对手选静态图片。");
        StringBuilder detail=new StringBuilder("按人工标注分组（不是按预测结果；不计算准确率）：\n");
        for (String name:bank.names()) {
            detail.append(name).append("：共 ").append(audit.totalExpected(name))
                    .append("，正确场景 ").append(audit.countExpected(name,RecognitionAudit.Verdict.CORRECT_SCENE))
                    .append("，错场景 ").append(audit.countExpected(name,RecognitionAudit.Verdict.WRONG_SCENE))
                    .append("，漏报 ").append(audit.countExpected(name,RecognitionAudit.Verdict.MISSED_SCENE))
                    .append("，未判定 ").append(audit.countExpected(name,RecognitionAudit.Verdict.INCONCLUSIVE)).append("\n");
        }
        detail.append("人工标注为不属于任何候选：共 ").append(audit.totalExpected(null))
                .append("，正确排除 ").append(audit.countExpected(null,RecognitionAudit.Verdict.CORRECT_NONE))
                .append("，误报 ").append(audit.countExpected(null,RecognitionAudit.Verdict.FALSE_POSITIVE))
                .append("，未判定 ").append(audit.countExpected(null,RecognitionAudit.Verdict.INCONCLUSIVE))
                .append("。每组需要独立样本，标注错误会影响结果；不代表实机准确率。");
        auditBreakdown.setText(detail.toString());
    }
    private List<OfflineSpawnSelection.Entry> routeCandidatesForDiagnostic() {
        SharedPreferences route=getSharedPreferences("route_draft_v1",MODE_PRIVATE);
        String[] keys={"name","spawn","steps","action_name","action_snapshot","profile_snapshot"};
        String[] values=new String[keys.length];
        for (int i=0;i<keys.length;i++) values[i]=route.getString(keys[i],"");
        String archive=new RouteArchive(values).encode();
        return OfflineRouteCandidates.snapshot(archive,getSharedPreferences("route_library_v1",MODE_PRIVATE).getString("data","ROUTELIB1"));
    }
    private void checkCoverage() {
        try {
            OfflineRouteCoverage.Report r=OfflineRouteCoverage.check(routeCandidatesForDiagnostic(),bank.names(),bank.size());
            coverageStatus.setText("本机路线出生点文字："+r.uniqueSpawns+" 个；未添加同名模板："+displayLabels(r.missing)
                    +"；多余模板名："+displayLabels(r.extra)+"；对应多条路线："+displayLabels(r.ambiguous)
                    +"；超过模板名称40字限制："+displayLabels(r.tooLong)
                    +(r.exceedsTemplateCapacity ? "；出生点数超过8个模板上限" : "")
                    +"；当前模板 "+r.templateCount+" 张，剩余 "+r.remainingSlots+" 个位置"
                    +(r.missingExceedsRemainingSlots ? "，不足以给每个缺失出生点添加一张模板" : "")
                    +"。只核对加载时文字，不检查图片内容，也不代表实际出生点覆盖或识别准确率。");
        } catch (RuntimeException e) { coverageStatus.setText("无法核对：当前路线或路线库缺失、损坏或同名快照不一致。未识别图片。"); }
    }
    private String displayLabels(List<String> labels) { return labels.isEmpty() ? "无" : android.text.TextUtils.join("、",labels); }
    /** Classification of the selected single frame; no manual labels, route choice or action dispatch. */
    private void previewCandidates() {
        if (frame==null) { status.setText("请先选择图片或采集单帧。"); return; }
        final Image f=frame; final List<OfflineSceneScanner.Candidate> candidates;
        try {
            candidates=bank.candidates(left.getText().toString(),top.getText().toString(),right.getText().toString(),bottom.getText().toString(),
                    threshold.getText().toString(),f.width,f.height);
        } catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；未识别。"); return; }
        final boolean sourceOverlap=bank.usesSource(f.sample);
        preview.clearMarker(); busy(true); status.setText("正在比较已添加的候选模板……");
        worker.execute(() -> {
            long started=SystemClock.elapsedRealtime(); // Comparison start, not the actual capture time.
            SceneCandidatePreview.Result result=SceneCandidatePreview.compare(f.pixels,f.width,f.height,sourceOverlap,candidates,started,SystemClock::elapsedRealtime);
            String message;
            switch (result.state) {
                case CANDIDATE: message="单帧唯一候选："+result.scene+"。"; break;
                case UNKNOWN: message="没有已添加的候选匹配。"; break;
                case CONFLICT: message="多个候选或位置相近，无法确定。"; break;
                case SOURCE_OVERLAP: message="疑似模板来源图，未显示识别候选。"; break;
                default: message="区域无效、计算量超限或比较超时，未得到结果。";
            }
            final String text=message+" 仅比较已添加模板及指定区域；画面可能过时、缩放或缺少未知出生点，不代表实时识别，不切换路线、不执行动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(text); } });
        });
    }
    private void scanScenes() {
        if (frame == null) { status.setText("请先选择画面图。"); return; }
        final String roiLeft=left.getText().toString(), roiTop=top.getText().toString(), roiRight=right.getText().toString(),
                roiBottom=bottom.getText().toString(), similarity=threshold.getText().toString();
        final List<OfflineSceneScanner.Candidate> candidates;
        final OfflineAuditSession.Config config;
        try {
            candidates=bank.candidates(roiLeft,roiTop,roiRight,roiBottom,similarity,frame.width,frame.height);
            config=new OfflineAuditSession.Config(roiLeft,roiTop,roiRight,roiBottom,similarity,frame.width,frame.height);
        } catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；未比较。"); return; }
        final List<String> names=bank.names(); final int selected=expectedScene.getSelectedItemPosition();
        if (selected < 1 || selected > names.size()+1) { status.setText("请先选择本张图片的人工标注。"); return; }
        final String expected=selected==1 ? null : names.get(selected-2);
        final Set<String> expectedCandidates=new HashSet<>(names);
        List<OfflineSpawnSelection.Entry> routeSnapshot;
        try { routeSnapshot=routeCandidatesForDiagnostic(); }
        catch (RuntimeException e) { routeSnapshot=null; }
        final List<OfflineSpawnSelection.Entry> routeLabels=routeSnapshot;
        Image f=frame; final boolean sourceOverlap=bank.usesSource(f.sample);
        preview.clearMarker(); busy(true); status.setText("正在离线比较场景候选……");
        worker.execute(() -> {
            long timestamp=SystemClock.elapsedRealtime(); // Static file comparison, not live capture.
            OfflineSceneScanner.Result result=OfflineSceneScanner.scan(f.pixels,f.width,f.height,timestamp,5000,candidates,SystemClock::elapsedRealtime);
            final OfflineAuditSession.SampleKey sample=f.sample;
            String message;
            switch (result.state) {
                case OBSERVED_SINGLE_CANDIDATE: message="静态图片在所选区域内的唯一候选："+result.scene+"。需人工核对，不代表真实场景或允许执行。"; break;
                case UNKNOWN: message="没有场景候选匹配，需人工核对。"; break;
                case CONFLICT: message="场景候选冲突或匹配位置不唯一，需人工核对。"; break;
                default: message="候选无效、计算量超限或比较超时；没有识别结果。";
            }
            OfflineSceneRouteDiagnostic.Result route=OfflineSceneRouteDiagnostic.compare(result,expectedCandidates,routeLabels);
            String routeMessage;
            if (sourceOverlap) routeMessage="图片疑似某模板的来源图，不关联路线、不计入验证统计。";
            else switch (route.state) {
                case MANUAL_CANDIDATE: routeMessage="静态图对应的待核对路线候选："+route.route+"；不自动切换或执行。"; break;
                case INCOMPLETE_LABEL_SET: routeMessage="模板名称未覆盖全部路线出生点或含多余名称，未关联路线。"; break;
                case AMBIGUOUS_ROUTE: routeMessage="该出生点对应多条路线，未选择路线。"; break;
                case IMAGE_UNDECIDED: routeMessage="图片比较未确定唯一场景，未选择路线。"; break;
                default: routeMessage="路线快照不可用或冲突，未关联路线。";
            }
            final String text=message+" "+routeMessage+" 仅限手选图片或手动传入的单次采集帧及加载时快照，不能证明实机识别。";
            runOnUiThread(() -> { if (!destroyed) {
                try {
                    if (sourceOverlap) {
                        expectedScene.setSelection(0); status.setText(text+" 请选择与模板来源不同的独立图片；仍需人工确认样本独立。");
                        busy(false); return;
                    }
                    OfflineAuditSession.Record recorded=audit.record(expectedCandidates,expected,result.state,result.scene,config,sample);
                    renderAudit(); expectedScene.setSelection(0);
                    String auditMessage=recorded==OfflineAuditSession.Record.DUPLICATE ? " 疑似重复图片，未重复计入统计；如需更正标注可先清空统计。" :
                            recorded==OfflineAuditSession.Record.RESET_AND_RECORDED ? " 比较参数已变化，旧统计已清空并记录本次。" : " 已按人工标注计入统计。";
                    status.setText(text+auditMessage+" 样本是否独立仍需人工确认。");
                } catch (IllegalArgumentException e) { status.setText(text+" 统计未记录："+e.getMessage()); }
                busy(false);
            } });
        });
    }
    private void compare() {
        if (frame == null || template == null) { status.setText("请先选择两张有效图片。"); return; }
        if (template.width > frame.width || template.height > frame.height) { status.setText("模板尺寸不能大于画面。"); return; }
        final DiagnosticMatchConfig config;
        try { config=DiagnosticMatchConfig.parse(left.getText().toString(),top.getText().toString(),right.getText().toString(),
                bottom.getText().toString(),threshold.getText().toString(),frame.width,frame.height,template.width,template.height); }
        catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；未比较。"); return; }
        Image f=frame, t=template; preview.clearMarker(); busy(true); status.setText("正在比较；大型搜索会被拒绝。");
        worker.execute(() -> {
            String message; TemplateMatcher.Result matched=null;
            try {
                // Static file test only: this timestamp marks the comparison, not a live capture.
                long now=SystemClock.elapsedRealtime();
                TemplateMatcher.Result r=TemplateMatcher.find(f.pixels,f.width,f.height,t.pixels,t.width,t.height,
                        config.left,config.top,config.right,config.bottom,now,now,5000,config.threshold,DiagnosticMatchConfig.MARGIN);
                if (r.status == TemplateMatcher.Status.MATCH) matched=r;
                switch (r.status) {
                    case MATCH: message="区域内唯一候选：图片内左上角 ("+r.x+", "+r.y+")，相似度 "+(r.score/100.0)+"%。不是设备坐标，也不是执行许可。"; break;
                    case NO_MATCH: message="区域内没有达到所设相似度的模板。"; break;
                    case AMBIGUOUS: message="最佳位置与另一候选相差不超过1个百分点，无法确定坐标。"; break;
                    case TOO_EXPENSIVE: message="计算量超限；请缩小搜索区域或使用更小图片。"; break;
                    default: message="比较未得到有效结果。";
                }
            } catch (RuntimeException e) { message="比较失败：图片数据或参数无效。"; }
            final String text=message; final TemplateMatcher.Result result=matched;
            runOnUiThread(() -> { if (!destroyed) {
                if (result != null) preview.mark(result.x,result.y,result.x+t.width,result.y+t.height);
                busy(false); status.setText(text);
            } });
        });
    }
    private EditText numberField(LinearLayout root,String hint) {
        EditText e=new EditText(this); e.setHint(hint); e.setSingleLine(true); e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)}); root.addView(e); return e;
    }
    private void busy(boolean value) {
        if (value) preview.cancelSelection();
        preview.setEnabled(!value); selectTemplate.setEnabled(!value); selectSearch.setEnabled(!value);
        chooseFrame.setEnabled(!value); chooseTemplate.setEnabled(!value); captureFrame.setEnabled(!value); previewCandidate.setEnabled(!value); crop.setEnabled(!value);
        exportTemplate.setEnabled(!value); clearRegion.setEnabled(!value); run.setEnabled(!value);
        addScene.setEnabled(!value); saveCandidateRegion.setEnabled(!value); removeScene.setEnabled(!value); templateToRemove.setEnabled(!value); clearScenes.setEnabled(!value); scanScenes.setEnabled(!value); clearAudit.setEnabled(!value); checkCoverage.setEnabled(!value); expectedScene.setEnabled(!value);
        for (EditText input : new EditText[]{left,top,right,bottom,threshold,cropLeft,cropTop,cropRight,cropBottom,sceneName}) input.setEnabled(!value);
    }
    private void renderSelection() {
        selection.setText("画面："+size(frame)+"；模板："+size(template));
    }
    private String size(Image image) { return image == null ? "未选择" : image.width+" × "+image.height; }
    @Override protected void onPause() { preview.cancelSelection(); if (coverageStatus!=null) coverageStatus.setText("页面离开，路线或模板可能变化；请重新核对名称。"); super.onPause(); }
    @Override protected void onDestroy() { destroyed=true; worker.shutdownNow(); frame=null; template=null; bank.clear(); preview.setImage(null,0,0); super.onDestroy(); }
}
