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
    private static final int FRAME=11, TEMPLATE=12, EXPORT_TEMPLATE=13, CAPTURE_FRAME=14, CAPTURE_IMAGE=15, MAX_BYTES=8*1024*1024, MAX_PIXELS=2_000_000;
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
    private final LandmarkGroup landmarkGroup=new LandmarkGroup();
    private final StaticCandidateComparison staticCandidates=new StaticCandidateComparison();
    private Image frame,template;
    private LandmarkPatch landmarkPatch;
    private SceneColorGridReference colorReference;
    private SceneGradientGridReference gradientReference;
    private AnnularMapReference annularReference;
    private final AnnularCandidateComparison annularCandidates=new AnnularCandidateComparison();
    private TextView status, selection, bankStatus, auditStatus,coverageStatus,auditBreakdown,landmarkGroupStatus,colorReferenceStatus,gradientReferenceStatus,gradientResult,staticCandidateStatus,annularStatus,annularCandidatesStatus,annularResult;
    private Spinner expectedScene,templateToRemove;
    private DiagnosticPreview preview;
    private RadioGroup selectionMode;
    private RadioButton selectTemplate, selectSearch;
    private CheckBox saveCandidateRegion;
    private Button landmarkCompare,captureImage,landmarkAdd,landmarkGroupCompare,landmarkCommonCompare,landmarkGroupRemove,landmarkGroupClear,colorReferenceSet,colorReferenceRoi,colorReferenceCompare,colorReferenceClear,annularSet,annularCompare,annularClear,annularCandidateAdd,annularCandidateCompare,annularCandidateClear,staticCandidateAdd,staticCandidateCompare,staticCandidateClear;
    private Button chooseFrame,chooseTemplate,live,run,crop,exportTemplate,clearRegion,addScene,clearScenes,scanScenes,clearAudit,checkCoverage,removeScene,captureFrame,previewCandidate;
    private Button gradientReferenceSet,gradientReferenceRoi,gradientReferenceCompare,gradientReferenceClear;
    private EditText left, top, right, bottom, threshold, cropLeft, cropTop, cropRight, cropBottom, sceneName,staticCandidateNote,annularCandidateNote;
    private volatile boolean destroyed;
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24,24,24,24);
        TextView help=new TextView(this);
        help.setText("离线图片诊断：手动选择一张画面图和一张模板图。本页只比较手选图片或采集页手动传入的单帧，不主动截图、不自动保存图片、不触发动作。请选择可信本地文件，系统文件提供方可能使用网络。图片需不透明；关闭或旋转页面后需重新选择。结果坐标是图片像素，不是设备触控坐标。按文件像素方向读取，不自动旋转；可调阈值仅供实验，不能证明游戏识别可靠。"); root.addView(help);
        chooseFrame=new Button(this); chooseFrame.setText("选择画面图"); root.addView(chooseFrame);
        captureImage=new Button(this); captureImage.setText("采集单帧作为画面图（需系统授权）"); root.addView(captureImage);
        captureImage.setOnClickListener(v -> startActivityForResult(new Intent(this,CaptureProbeActivity.class).putExtra("return_capture",true),CAPTURE_IMAGE));
        captureFrame=new Button(this); captureFrame.setText("采集单帧并显示候选（需系统授权）"); root.addView(captureFrame);
        live=new Button(this); live.setText("实时采集并显示候选（需模板及系统授权）"); root.addView(live);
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
        TextView landmarkHelp=new TextView(this);
        landmarkHelp.setText("亮度归一化实验：先从来源图裁剪模板，再选择同尺寸的另一张画面，点击下方按钮。仅比较原位置附近4像素，显示分数，不判断地点、不操作游戏。图片需自行确认身份与独立性。"); root.addView(landmarkHelp);
        landmarkCompare=new Button(this); landmarkCompare.setText("亮度归一化对照（仅静态图）"); root.addView(landmarkCompare);
        landmarkCompare.setOnClickListener(v -> compareLandmark());
        landmarkGroupStatus=new TextView(this); landmarkGroupStatus.setText("多区域实验：0/4 块，仅内存。请从同一来源图添加不重叠区域。"); root.addView(landmarkGroupStatus);
        landmarkAdd=new Button(this); landmarkAdd.setText("将当前裁剪块加入多区域实验"); root.addView(landmarkAdd);
        landmarkAdd.setOnClickListener(v -> {
            try {
                landmarkGroup.add(landmarkPatch); renderLandmarkGroup();
                status.setText("已添加实验区域；结果不代表地点或操作许可。");
            } catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；未添加。"); }
        });
        landmarkGroupCompare=new Button(this); landmarkGroupCompare.setText("对当前画面做多区域静态对照"); root.addView(landmarkGroupCompare);
        landmarkGroupCompare.setOnClickListener(v -> compareLandmarkGroup());
        landmarkCommonCompare=new Button(this); landmarkCommonCompare.setText("共同平移静态对照（范围128，步长8）"); root.addView(landmarkCommonCompare);
        landmarkCommonCompare.setOnClickListener(v -> compareCommonShift());
        landmarkGroupRemove=new Button(this); landmarkGroupRemove.setText("撤销最后加入的区域"); root.addView(landmarkGroupRemove);
        landmarkGroupRemove.setOnClickListener(v -> {
            boolean removed=landmarkGroup.removeLast(); renderLandmarkGroup();
            status.setText(removed ? "已撤销最后加入的区域；请重新对照，旧结果已失效。" : "没有可撤销的区域。");
        });
        landmarkGroupClear=new Button(this); landmarkGroupClear.setText("清空多区域实验"); root.addView(landmarkGroupClear);
        landmarkGroupClear.setOnClickListener(v -> { landmarkGroup.clear(); renderLandmarkGroup(); status.setText("已清空多区域实验，不影响普通模板候选。"); });
        colorReferenceStatus=new TextView(this); colorReferenceStatus.setText("颜色实验：尚无参考；只保存统计在本页内存，不保存截图。"); root.addView(colorReferenceStatus);
        colorReferenceSet=new Button(this); colorReferenceSet.setText("将当前画面设为颜色参考（中心区域）"); root.addView(colorReferenceSet);
        colorReferenceSet.setOnClickListener(v -> setColorReference(false));
        colorReferenceRoi=new Button(this); colorReferenceRoi.setText("将搜索区域设为颜色参考（仅静态图）"); root.addView(colorReferenceRoi);
        colorReferenceRoi.setOnClickListener(v -> setColorReference(true));
        TextView colorRoiHelp=new TextView(this); colorRoiHelp.setText("自选颜色区域：先选画面，再选“搜索区域”并拖框或填写下方四个边界。右下不包含，步长固定为4；区域可能包含界面元素，不能证明出生点。"); root.addView(colorRoiHelp);
        colorReferenceCompare=new Button(this); colorReferenceCompare.setText("对照当前画面颜色分布（仅静态图）"); root.addView(colorReferenceCompare);
        colorReferenceCompare.setOnClickListener(v -> compareColorReference());
        colorReferenceClear=new Button(this); colorReferenceClear.setText("清空颜色参考"); root.addView(colorReferenceClear);
        colorReferenceClear.setOnClickListener(v -> { colorReference=null; renderColorReference(); status.setText("已清空颜色参考；不影响其他模板或候选。"); });
        gradientReferenceStatus=new TextView(this); gradientReferenceStatus.setText("梯度实验：尚无参考；仅保存四格梯度统计在本页内存，不保留截图。"); root.addView(gradientReferenceStatus);
        gradientReferenceSet=new Button(this); gradientReferenceSet.setText("将当前画面设为梯度参考（中心区域，仅静态图）"); root.addView(gradientReferenceSet);
        gradientReferenceSet.setOnClickListener(v -> setGradientReference(false));
        gradientReferenceRoi=new Button(this); gradientReferenceRoi.setText("将搜索区域设为梯度参考（仅静态图）"); root.addView(gradientReferenceRoi);
        gradientReferenceRoi.setOnClickListener(v -> setGradientReference(true));
        TextView gradientHelp=new TextView(this); gradientHelp.setText("梯度网格：中心区域或上方搜索区域；区域宽高至少6像素、右侧和下侧不包含，步长固定为4。比较只显示四格方向统计，不设置阈值、不判断地点或纹理可靠。"); root.addView(gradientHelp);
        gradientReferenceCompare=new Button(this); gradientReferenceCompare.setText("对照当前画面梯度网格（仅静态图）"); root.addView(gradientReferenceCompare);
        gradientReferenceCompare.setOnClickListener(v -> compareGradientReference());
        gradientReferenceClear=new Button(this); gradientReferenceClear.setText("清空梯度参考"); root.addView(gradientReferenceClear);
        gradientReferenceClear.setOnClickListener(v -> { gradientReference=null; renderGradientReference(); clearGradientResult(); status.setText("已清空梯度参考；不影响颜色参考、模板或候选。"); });
        gradientResult=new TextView(this); gradientResult.setText("梯度对照结果：尚未比较。"); root.addView(gradientResult);
        annularStatus=new TextView(this); annularStatus.setText("小地图环形实验：无参考；仅1280×579固定布局，结果不是地点判断。"); root.addView(annularStatus);
        annularSet=new Button(this); annularSet.setText("设置小地图环形参考（仅静态图）"); root.addView(annularSet);
        annularSet.setOnClickListener(v -> setAnnularReference());
        annularCompare=new Button(this); annularCompare.setText("对照当前画面的小地图环形区域"); root.addView(annularCompare);
        annularCompare.setOnClickListener(v -> compareAnnularReference());
        annularClear=new Button(this); annularClear.setText("清空小地图环形参考"); root.addView(annularClear);
        annularClear.setOnClickListener(v -> { annularReference=null; renderAnnularReference(); clearAnnularResult(); status.setText("已清空小地图环形参考。"); });
        annularCandidatesStatus=new TextView(this); annularCandidatesStatus.setText("小地图多候选：0/4；仅1280×579，添加顺序不代表地点。"); root.addView(annularCandidatesStatus);
        annularCandidateNote=new EditText(this); annularCandidateNote.setSingleLine(true); annularCandidateNote.setHint("小地图候选人工备注（可留空，最多40字）");
        annularCandidateNote.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)}); root.addView(annularCandidateNote);
        annularCandidateAdd=new Button(this); annularCandidateAdd.setText("添加当前画面为小地图候选"); root.addView(annularCandidateAdd);
        annularCandidateAdd.setOnClickListener(v -> addAnnularCandidate());
        annularCandidateCompare=new Button(this); annularCandidateCompare.setText("对照全部小地图候选（仅静态图）"); root.addView(annularCandidateCompare);
        annularCandidateCompare.setOnClickListener(v -> compareAnnularCandidates());
        annularCandidateClear=new Button(this); annularCandidateClear.setText("清空小地图候选"); root.addView(annularCandidateClear);
        annularCandidateClear.setOnClickListener(v -> { annularCandidates.clear(); renderAnnularCandidates(); clearAnnularResult(); status.setText("已清空小地图候选；不影响单参考和其他模板。"); });
        annularResult=new TextView(this); annularResult.setText("小地图对照结果：尚未比较。"); root.addView(annularResult);
        staticCandidateStatus=new TextView(this); staticCandidateStatus.setText("多候选静态实验：0/4。先从当前画面加入至少两块区域，再添加候选；编号按添加顺序，需自行记录地点。"); root.addView(staticCandidateStatus);
        staticCandidateNote=new EditText(this); staticCandidateNote.setSingleLine(true);
        staticCandidateNote.setHint("候选人工备注（可留空，最多40字）"); staticCandidateNote.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)}); root.addView(staticCandidateNote);
        staticCandidateAdd=new Button(this); staticCandidateAdd.setText("用当前画面及区域添加实验候选"); root.addView(staticCandidateAdd);
        staticCandidateAdd.setOnClickListener(v -> addStaticCandidate());
        staticCandidateCompare=new Button(this); staticCandidateCompare.setText("对当前画面对照全部实验候选"); root.addView(staticCandidateCompare);
        staticCandidateCompare.setOnClickListener(v -> compareStaticCandidates());
        staticCandidateClear=new Button(this); staticCandidateClear.setText("清空实验候选（不清空选区）"); root.addView(staticCandidateClear);
        staticCandidateClear.setOnClickListener(v -> { staticCandidates.clear(); renderStaticCandidates(); status.setText("已清空实验候选，不影响原有模板和选区。"); });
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
        clearAnnularResult(); clearGradientResult(); busy(true); status.setText("正在准备单帧诊断画面……");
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
        if (request==CAPTURE_IMAGE) {
            if (result==RESULT_OK && data!=null) acceptCapture(data.getLongExtra("capture_session",-1),false);
            else status.setText("未接收采集画面；原画面、模板和候选未更改。");
            return;
        }
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        if (request == EXPORT_TEMPLATE) { exportTo(data.getData()); return; }
        if (request != FRAME && request != TEMPLATE) return;
        Uri uri=data.getData(); if (request==FRAME) { clearAnnularResult(); clearGradientResult(); }
        busy(true); status.setText("正在读取所选图片……");
        worker.execute(() -> {
            Image loaded=null; String failure=null;
            try { loaded=readImage(uri); } catch (IOException | RuntimeException e) { failure=ImageImport.message(e); }
            final Image value=loaded; final String error=failure;
            runOnUiThread(() -> {
                if (destroyed) return;
                if (request == FRAME) {
                    frame=value;
                    if (value == null) preview.setImage(null,0,0); else preview.setImage(value.pixels,value.width,value.height);
                } else { template=value; landmarkPatch=null; preview.clearMarker(); }
                renderSelection(); busy(false);
                status.setText(value == null ? (error==null ? "图片读取失败。" : error)+"该选择已清除；其他候选未更改。" : "图片已载入内存；尚未比较。");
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
        final byte[] bytes;
        try (InputStream in=getContentResolver().openInputStream(uri)) {
            bytes=ImageImport.readBounded(in,MAX_BYTES);
        }
        BitmapFactory.Options bounds=new BitmapFactory.Options(); bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if (bounds.outWidth < 1 || bounds.outHeight < 1) throw new ImageImport.Failure(ImageImport.Reason.FORMAT);
        if (bounds.outWidth > 4096 || bounds.outHeight > 4096 || (long)bounds.outWidth*bounds.outHeight > MAX_PIXELS)
            throw new ImageImport.Failure(ImageImport.Reason.DIMENSIONS);
        BitmapFactory.Options opts=new BitmapFactory.Options(); opts.inPreferredConfig=Bitmap.Config.ARGB_8888; opts.inScaled=false;
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if (bitmap == null) throw new ImageImport.Failure(ImageImport.Reason.DECODE);
        try {
            int w=bitmap.getWidth(), h=bitmap.getHeight();
            if (w != bounds.outWidth || h != bounds.outHeight || (long)w*h > MAX_PIXELS) throw new ImageImport.Failure(ImageImport.Reason.DECODE);
            int[] pixels=new int[w*h]; bitmap.getPixels(pixels,0,w,0,0,w,h);
            for (int p:pixels) if ((p >>> 24) != 255) throw new ImageImport.Failure(ImageImport.Reason.TRANSPARENT);
            OfflineAuditSession.SampleKey sample=OfflineAuditSession.fingerprint(pixels,w,h);
            return new Image(pixels,w,h,sample,sample);
        } finally { bitmap.recycle(); }
    }
    private void cropTemplate() {
        if (frame == null) { status.setText("请先选择画面图片。"); return; }
        try {
            ImageCrop.Result result=ImageCrop.crop(frame.pixels,frame.width,frame.height,
                    cropLeft.getText().toString(),cropTop.getText().toString(),cropRight.getText().toString(),cropBottom.getText().toString());
            int l=Integer.parseInt(cropLeft.getText().toString()), t=Integer.parseInt(cropTop.getText().toString());
            LandmarkPatch patch=null;
            try { patch=new LandmarkPatch(result.pixels,result.width,result.height,frame.width,frame.height,l,t,frame.sample); }
            catch (IllegalArgumentException ignored) { /* conventional template can still be used */ }
            template=new Image(result.pixels,result.width,result.height,null,frame.sample); landmarkPatch=patch;
            preview.mark(l,t,l+result.width,t+result.height); renderSelection();
            status.setText("已从当前画面裁剪模板，仅存在本页内存。与来源画面匹配不代表能识别其他画面。"
                    +(patch==null ? " 此模板不能用于亮度归一化实验。" : " 可另选同尺寸对照画面进行亮度归一化实验。"));
        } catch (IllegalArgumentException e) { status.setText(e.getMessage()+"；保留原模板。"); }
    }
    /** User-selected still images only; scores never enter live recognition, audit or action logic. */
    private void compareLandmark() {
        if (frame==null || landmarkPatch==null) { status.setText("请先从来源画面裁剪至少2×2的模板，再选择同尺寸对照画面。"); return; }
        final Image target=frame; final LandmarkPatch patch=landmarkPatch;
        preview.clearMarker(); busy(true); status.setText("正在进行静态亮度归一化对照……");
        worker.execute(() -> {
            String message;
            try {
                LandmarkCorrelation.Result r=patch.compare(target.pixels,target.width,target.height,4);
                if (!r.available) message="实验无可用分数：模板或目标区域纹理不足。";
                else message=String.format(java.util.Locale.ROOT,"实验最高相关分数 %.4f；图片坐标 (%d, %d)；有效位置 %d；%s。",r.score,r.x,r.y,r.positions,
                        r.atSearchBoundary ? "最高分位于搜索边界" : "最高分位于搜索范围内");
            } catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+" 仅供静态探索，高分不证明同一地点；边界提示不证明真实位移。不参与实时识别、统计或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(text); } });
        });
    }
    private void renderLandmarkGroup() {
        StringBuilder text=new StringBuilder("多区域实验："+landmarkGroup.size()+"/4 块，仅内存。来源选区坐标（右、下不包含）：");
        for (int i=0;i<landmarkGroup.size();i++) {
            int[] b=landmarkGroup.boundsAt(i);
            text.append("\n").append(i+1).append("：(").append(b[0]).append(", ").append(b[1])
                    .append(") 至 (").append(b[2]).append(", ").append(b[3]).append(")");
        }
        landmarkGroupStatus.setText(text.toString());
    }
    private void compareLandmarkGroup() {
        if (frame==null) { status.setText("请先选择同尺寸的对照画面。"); return; }
        if (landmarkGroup.size()<2) { status.setText("请先从同一来源画面加入至少2块不重叠区域。"); return; }
        final Image target=frame; preview.clearMarker(); busy(true); status.setText("正在进行多区域静态对照……");
        worker.execute(() -> {
            String message;
            try {
                LandmarkGroup.Result r=landmarkGroup.compare(target.pixels,target.width,target.height,4);
                StringBuilder values=new StringBuilder("多区域原始数据（按加入顺序）：");
                for (int i=0;i<r.total;i++) {
                    values.append("\n").append(i+1).append("：");
                    if (!r.availableAt(i)) values.append("无可用分数（模板或目标纹理不足）");
                    else {
                        values.append(String.format(java.util.Locale.ROOT,"相关 %.4f；偏移 (%d, %d)",r.scoreAt(i),r.dxAt(i),r.dyAt(i)));
                        values.append(r.atSearchBoundaryAt(i) ? "；最高分位于搜索边界" : "；最高分位于搜索范围内");
                    }
                }
                if (!r.complete) values.append("\n数据不足：").append(r.scored).append("/").append(r.total).append("块有分数；未汇总。");
                else values.append(String.format(java.util.Locale.ROOT,"\n最低 %.4f；横向偏移 %d至%d，纵向偏移 %d至%d。",
                        r.minimumScore,r.minDx,r.maxDx,r.minDy,r.maxDy));
                message=values.toString();
            } catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+" 仅供静态探索；分数和偏移一致不证明同一地点，边界提示不证明真实位移。不参与实时识别或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(text); } });
        });
    }
    /** Sparse still-image experiment only; never used as a live candidate or action permit. */
    private void compareCommonShift() {
        if (frame==null) { status.setText("请先选择同尺寸的对照画面。"); return; }
        if (landmarkGroup.size()<2) { status.setText("请先从同一来源画面加入至少2块不重叠区域。"); return; }
        final Image target=frame; preview.clearMarker(); busy(true); status.setText("正在做共同平移静态对照（稀疏采样）……");
        worker.execute(() -> {
            String message;
            try {
                LandmarkCommonShift.Result r=LandmarkCommonShift.compare(landmarkGroup,target.pixels,target.width,target.height,128,8);
                if (!r.available) message="无共同可用分数；采样="+r.sampled+"，可能存在纹理不足。";
                else {
                    StringBuilder values=new StringBuilder();
                    for (int i=0;i<r.size();i++) {
                        if (i>0) values.append("、");
                        values.append(String.format(java.util.Locale.ROOT,"%d: %.4f",i+1,r.scoreAt(i)));
                    }
                    message=String.format(java.util.Locale.ROOT,"共同偏移 (%d, %d)；各区域 %s；最低 %.4f；采样 %d，全部有分 %d；%s。",
                            r.dx,r.dy,values,r.minimum,r.sampled,r.scored,r.boundary ? "位于搜索边界" : "不在搜索边界");
                }
            } catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+" 稀疏采样并非穷举；共同偏移与高分不证明地点或真实位移，不参与实时识别或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(text); } });
        });
    }
    private void renderColorReference() {
        if (colorReference==null) colorReferenceStatus.setText("颜色实验：尚无参考；只保存统计在本页内存，不保存截图。");
        else colorReferenceStatus.setText("颜色参考："+colorReference.width+" × "+colorReference.height+"，区域 ("+colorReference.left+", "+colorReference.top+") 至 ("+
                colorReference.right+", "+colorReference.bottom+")（右、下不包含），步长 "+colorReference.step+"，整体采样 "+colorReference.samples+"；网格分区从各自起点采样。仅内存。");
    }
    private void setColorReference(boolean useSearchRegion) {
        if (frame==null) { status.setText("请先选择参考画面。"); return; }
        final Image source=frame; DiagnosticMatchConfig selected=null;
        if (useSearchRegion) {
            try {
                String l=left.getText().toString(),t=top.getText().toString(),r=right.getText().toString(),b=bottom.getText().toString();
                if (l.isEmpty() || t.isEmpty() || r.isEmpty() || b.isEmpty()) throw new IllegalArgumentException("请先填写搜索区域的四个边界");
                selected=DiagnosticMatchConfig.parse(l,t,r,b,"100",source.width,source.height,2,2);
            } catch (IllegalArgumentException ex) { status.setText("未设置颜色参考："+ex.getMessage()+"；保留原参考。"); return; }
        }
        final DiagnosticMatchConfig bounds=selected;
        busy(true); status.setText("正在统计参考画面颜色……");
        worker.execute(() -> {
            SceneColorGridReference result=null; String failure=null;
            try { result=bounds==null ? SceneColorGridReference.center(source.pixels,source.width,source.height) :
                    SceneColorGridReference.create(source.pixels,source.width,source.height,bounds.left,bounds.top,bounds.right,bounds.bottom,4); }
            catch (IllegalArgumentException ex) { failure=ex.getMessage(); }
            catch (RuntimeException ex) { failure="图片或计算异常"; }
            final SceneColorGridReference value=result; final String error=failure;
            runOnUiThread(() -> { if (!destroyed) {
                if (value!=null) colorReference=value; renderColorReference(); busy(false);
                status.setText(value!=null ? "已保存颜色统计；请选择另一张同尺寸画面。此参考不识别地点。" : "未设置颜色参考："+error+"；保留原参考。");
            } });
        });
    }
    private void compareColorReference() {
        if (frame==null || colorReference==null) { status.setText("请先设置颜色参考，再选择另一张同尺寸画面。"); return; }
        final Image target=frame; final SceneColorGridReference reference=colorReference;
        busy(true); status.setText("正在对照颜色分布……");
        worker.execute(() -> {
            String message;
            try {
                SceneColorGridReference.Comparison result=reference.compare(target.pixels,target.width,target.height);
                message=String.format(java.util.Locale.ROOT,"整体颜色交集 %.4f（采样 %d）；网格：左上 %.4f、右上 %.4f、左下 %.4f、右下 %.4f。",
                        result.overall,reference.samples,result.cell(0),result.cell(1),result.cell(2),result.cell(3));
            }
            catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+" 仅静态探索；网格只保留粗略布局，区内仍忽略位置；受画面移动、光照、界面和遮挡影响，不判断地点，不参与实时识别或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(text); } });
        });
    }
    private void renderGradientReference() {
        if (gradientReference==null) gradientReferenceStatus.setText("梯度实验：尚无参考；仅保存四格梯度统计在本页内存，不保留截图。");
        else gradientReferenceStatus.setText("梯度参考："+gradientReference.width+" × "+gradientReference.height+"，区域 ("+gradientReference.left+", "+gradientReference.top+") 至 ("+
                gradientReference.right+", "+gradientReference.bottom+")（右、下不包含），步长 "+gradientReference.step+"；四格从各自起点采样。仅内存。");
    }
    /** Display only; avoids showing an old result as if it matched a changed reference. */
    private void clearGradientResult() {
        gradientResult.setText("梯度对照结果：尚未比较或输入已变化，请重新对照。");
    }
    private void showGradientResult(String text) {
        gradientResult.setText(text); status.setText(text);
    }
    private void setGradientReference(boolean useSearchRegion) {
        if (frame==null) { status.setText("请先选择参考画面。"); return; }
        final Image source=frame; DiagnosticMatchConfig selected=null;
        if (useSearchRegion) {
            try {
                String l=left.getText().toString(),t=top.getText().toString(),r=right.getText().toString(),b=bottom.getText().toString();
                if (l.isEmpty() || t.isEmpty() || r.isEmpty() || b.isEmpty()) throw new IllegalArgumentException("请先填写搜索区域的四个边界");
                selected=DiagnosticMatchConfig.parse(l,t,r,b,"100",source.width,source.height,1,1);
                if (selected.right-selected.left<6 || selected.bottom-selected.top<6) throw new IllegalArgumentException("梯度区域宽、高均至少需要6像素");
            } catch (IllegalArgumentException ex) { status.setText("未设置梯度参考："+ex.getMessage()+"；保留原参考。"); return; }
        }
        final DiagnosticMatchConfig bounds=selected;
        clearGradientResult(); busy(true); status.setText("正在统计参考画面梯度……");
        worker.execute(() -> {
            SceneGradientGridReference result=null; String failure=null;
            try { result=bounds==null ? SceneGradientGridReference.center(source.pixels,source.width,source.height) :
                    SceneGradientGridReference.create(source.pixels,source.width,source.height,bounds.left,bounds.top,bounds.right,bounds.bottom,4); }
            catch (IllegalArgumentException ex) { failure=ex.getMessage(); }
            catch (RuntimeException ex) { failure="图片或计算异常"; }
            final SceneGradientGridReference value=result; final String error=failure;
            runOnUiThread(() -> { if (!destroyed) {
                if (value!=null) gradientReference=value; renderGradientReference(); busy(false);
                if (value!=null) { clearGradientResult(); status.setText("已保存四格梯度统计；请选择另一张同尺寸画面。此参考不识别地点。"); }
                else status.setText("未设置梯度参考："+error+"；保留原参考。");
            } });
        });
    }
    private void compareGradientReference() {
        if (frame==null || gradientReference==null) { showGradientResult("请先设置梯度参考，再选择另一张同尺寸画面。"); return; }
        final Image target=frame; final SceneGradientGridReference reference=gradientReference;
        busy(true); showGradientResult("正在对照梯度网格……");
        worker.execute(() -> {
            String message;
            try {
                SceneGradientGridReference.Comparison result=reference.compare(target.pixels,target.width,target.height);
                String[] names={"左上","右上","左下","右下"}; StringBuilder text=new StringBuilder();
                for (int i=0;i<4;i++) {
                    SceneGradientGrid.Cell cell=result.cell(i);
                    if (i>0) text.append('\n');
                    text.append(names[i]).append('：');
                    if (cell.available) text.append(String.format(java.util.Locale.ROOT,"方向交集 %.4f",cell.intersection));
                    else text.append("无可用分数（至少一方无梯度）");
                    text.append(String.format(java.util.Locale.ROOT,"；非零梯度点（来源/对照） %d/%d、%d/%d；平均幅度 %.4f/%.4f。",
                            cell.firstNonzero,cell.firstSamples,cell.secondNonzero,cell.secondSamples,cell.firstMeanMagnitude,cell.secondMeanMagnitude));
                }
                message=text.toString();
            }
            catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+"\n仅静态探索；无梯度不可视为零分，非零或幅度不证明纹理可靠，高分不判断地点，不参与实时识别或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); showGradientResult(text); } });
        });
    }
    /** Display only; invalidation prevents a prior result looking current after inputs change. */
    private void clearAnnularResult() {
        if (annularResult!=null) annularResult.setText("小地图对照结果：尚未比较或输入已变化，请重新对照。");
    }
    private void showAnnularResult(String text) {
        annularResult.setText(text); status.setText(text);
    }
    private void renderAnnularReference() {
        annularStatus.setText(annularReference==null ? "小地图环形实验：无参考；仅1280×579固定布局，结果不是地点判断。" :
                "小地图环形实验：已保存129×129参考局部，中心(166,115)，内/外半径16/60，步长2，搜索±4；仅页面内存，不判断地点。");
    }
    private void setAnnularReference() {
        if (frame==null) { status.setText("请先选择参考画面。"); return; }
        final Image source=frame; clearAnnularResult(); busy(true); status.setText("正在准备小地图环形参考……");
        worker.execute(() -> {
            AnnularMapReference result=null; String failure=null;
            try { result=AnnularMapReference.create(source.pixels,source.width,source.height); }
            catch (IllegalArgumentException ex) { failure=ex.getMessage(); }
            catch (RuntimeException ex) { failure="图片或计算异常"; }
            final AnnularMapReference value=result; final String error=failure;
            runOnUiThread(() -> { if (!destroyed) {
                if (value!=null) annularReference=value; renderAnnularReference(); busy(false);
                status.setText(value!=null ? "已保存参考局部；请选择另一张同尺寸静态画面。此参考不识别地点。" : "未设置环形参考："+error+"；保留原参考。");
            } });
        });
    }
    private void compareAnnularReference() {
        if (frame==null || annularReference==null) { showAnnularResult("请先设置环形参考，再选择另一张同尺寸画面。"); return; }
        final Image target=frame; final AnnularMapReference reference=annularReference;
        busy(true); showAnnularResult("正在对照小地图环形区域……");
        worker.execute(() -> {
            String message;
            try {
                AnnularCorrelation.Result r=reference.compare(target.pixels,target.width,target.height);
                if (!r.available) message="环形区域无可用分数（低纹理）。";
                else message=String.format(java.util.Locale.ROOT,"环形相关 %.4f；偏移 (%d,%d)；采样 %d，有分 %d/%d，%s。",
                        r.score,r.dx,r.dy,r.samples,r.scored,r.positions,r.boundary ? "位于搜索边界" : "不在搜索边界");
            } catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+" 仅静态探索；UI、缩放和位置可能变化，高分不判断地点，不参与实时识别或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); showAnnularResult(text); } });
        });
    }
    private void renderAnnularCandidates() {
        StringBuilder text=new StringBuilder("小地图多候选："+annularCandidates.size()+"/4；只保留局部和人工备注，顺序不代表地点：");
        for (int i=0;i<annularCandidates.size();i++) {
            String note=annularCandidates.noteAt(i); text.append("\n候选 ").append(i+1).append("（人工备注：").append(note.isEmpty() ? "无" : note).append("）");
        }
        annularCandidatesStatus.setText(text.toString());
    }
    private void addAnnularCandidate() {
        if (frame==null) { status.setText("请先选择候选来源画面。"); return; }
        final Image source=frame; final String note=annularCandidateNote.getText().toString();
        clearAnnularResult(); busy(true); status.setText("正在加入小地图候选……");
        worker.execute(() -> {
            String message; boolean added=false;
            try { annularCandidates.add(source.pixels,source.width,source.height,note); added=true; message="已加入候选；备注由人工填写，不证明地点。"; }
            catch (IllegalArgumentException ex) { message="未添加候选："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="未添加候选：图片或计算异常。"; }
            final String text=message; final boolean success=added;
            runOnUiThread(() -> { if (!destroyed) { if (success) annularCandidateNote.setText(""); renderAnnularCandidates(); busy(false); status.setText(text); } });
        });
    }
    private void compareAnnularCandidates() {
        if (frame==null || annularCandidates.size()<2) { showAnnularResult("请先添加至少两个小地图候选，并选择同尺寸对照图。"); return; }
        final Image target=frame; busy(true); showAnnularResult("正在对照全部小地图候选……");
        worker.execute(() -> {
            String message;
            try {
                java.util.List<AnnularCandidateComparison.Observation> results=annularCandidates.compare(target.pixels,target.width,target.height);
                StringBuilder text=new StringBuilder("小地图环形原始数据（按添加顺序）：");
                for (AnnularCandidateComparison.Observation item:results) {
                    text.append("\n候选 ").append(item.index).append("（人工备注：").append(item.note.isEmpty() ? "无" : item.note).append("）：");
                    AnnularCorrelation.Result r=item.result;
                    if (!r.available) text.append("无可用分数（低纹理）");
                    else text.append(String.format(java.util.Locale.ROOT,"相关 %.4f，偏移 (%d,%d)，有分 %d/%d，%s",r.score,r.dx,r.dy,r.scored,r.positions,r.boundary ? "触及搜索边界" : "未触及搜索边界"));
                }
                message=text.toString();
            } catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+" 仅静态数据；不排序、不选择地点，不参与实时识别或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); showAnnularResult(text); } });
        });
    }
    private void renderStaticCandidates() {
        StringBuilder text=new StringBuilder("多候选静态实验："+staticCandidates.size()+"/4。编号按添加顺序；需自行记录来源图片及地点。更换来源前请清空并重建多区域选区。来源像素坐标（右、下不包含，不是触控坐标）：");
        for (int c=0;c<staticCandidates.size();c++) {
            text.append("\n候选 ").append(c+1).append("（人工备注：").append(staticCandidates.noteAt(c).isEmpty() ? "无" : staticCandidates.noteAt(c)).append("）：");
            for (int i=0;i<staticCandidates.regionCountAt(c);i++) {
                int[] b=staticCandidates.sourceBoundsAt(c,i);
                text.append(String.format(java.util.Locale.ROOT," %d=(%d,%d)-(%d,%d)",i+1,b[0],b[1],b[2],b[3]));
            }
        }
        staticCandidateStatus.setText(text.toString());
    }
    private void addStaticCandidate() {
        if (frame==null) { status.setText("请先选择候选来源画面并添加区域。"); return; }
        final Image source=frame; final String note=staticCandidateNote.getText().toString();
        busy(true); status.setText("正在核对候选来源和选区……");
        worker.execute(() -> {
            String message; boolean added=false;
            try { staticCandidates.add(source.pixels,source.width,source.height,landmarkGroup,note); added=true; message="已加入第 "+staticCandidates.size()+" 个实验候选；备注仅供人工记录，不能证明地点。"; }
            catch (IllegalArgumentException ex) { message="未添加候选："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="未添加候选：图片或计算异常。"; }
            final String text=message; final boolean success=added;
            runOnUiThread(() -> { if (!destroyed) { if (success) staticCandidateNote.setText(""); renderStaticCandidates(); busy(false); status.setText(text); } });
        });
    }
    private void compareStaticCandidates() {
        if (frame==null) { status.setText("请先选择同尺寸对照画面。"); return; }
        if (staticCandidates.size()<2) { status.setText("请先加入至少2个实验候选。"); return; }
        final Image target=frame; preview.clearMarker(); busy(true); status.setText("正在对照全部静态候选……");
        worker.execute(() -> {
            String message;
            try {
                java.util.List<StaticCandidateComparison.Observation> results=staticCandidates.compare(target.pixels,target.width,target.height);
                StringBuilder text=new StringBuilder("多候选原始数据（按添加顺序）：");
                for (StaticCandidateComparison.Observation item:results) {
                    text.append(String.format(java.util.Locale.ROOT,
                            "\n候选 %d（人工备注：%s）：整体颜色 %.4f；分区颜色（左上 %.4f、右上 %.4f、左下 %.4f、右下 %.4f）；",
                            item.index,item.note.isEmpty() ? "无" : item.note,item.colorIntersection,item.colorCellIntersection(0),item.colorCellIntersection(1),
                            item.colorCellIntersection(2),item.colorCellIntersection(3)));
                    if (!item.landmark.available) text.append("区域无共同可用分数");
                    else {
                        text.append(String.format(java.util.Locale.ROOT,"共同最低 %.4f，偏移 (%d,%d)，有分 %d/%d，%s；各区域（按添加顺序）：",
                                item.landmark.minimum,item.landmark.dx,item.landmark.dy,item.landmark.scored,item.landmark.sampled,
                                item.landmark.boundary ? "位于搜索边界" : "不在搜索边界"));
                        for (int i=0;i<item.landmark.size();i++)
                            text.append(String.format(java.util.Locale.ROOT," %d=%.4f",i+1,item.landmark.scoreAt(i)));
                    }
                    text.append("；来源区域像素坐标（右、下不包含）：");
                    for (int i=0;i<item.landmark.size();i++) {
                        int[] b=item.sourceBoundsAt(i);
                        text.append(String.format(java.util.Locale.ROOT," %d=(%d,%d)-(%d,%d)",i+1,b[0],b[1],b[2],b[3]));
                    }
                }
                message=text.toString();
            } catch (IllegalArgumentException ex) { message="实验未完成："+ex.getMessage()+"。"; }
            catch (RuntimeException ex) { message="实验未完成：图片或计算异常。"; }
            final String text=message+" 仅静态数据；分区只保留粗略布局，画面移动、光照、界面和遮挡均可影响数值；不选最高分、不判断地点、不参与实时识别或动作。";
            runOnUiThread(() -> { if (!destroyed) { busy(false); status.setText(text); } });
        });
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
        chooseFrame.setEnabled(!value); chooseTemplate.setEnabled(!value); live.setEnabled(!value); captureFrame.setEnabled(!value); captureImage.setEnabled(!value); previewCandidate.setEnabled(!value); crop.setEnabled(!value);
        exportTemplate.setEnabled(!value); clearRegion.setEnabled(!value); run.setEnabled(!value); landmarkCompare.setEnabled(!value); landmarkAdd.setEnabled(!value); landmarkGroupCompare.setEnabled(!value); landmarkCommonCompare.setEnabled(!value); landmarkGroupRemove.setEnabled(!value); landmarkGroupClear.setEnabled(!value); colorReferenceSet.setEnabled(!value); colorReferenceRoi.setEnabled(!value); colorReferenceCompare.setEnabled(!value); colorReferenceClear.setEnabled(!value); gradientReferenceSet.setEnabled(!value); gradientReferenceRoi.setEnabled(!value); gradientReferenceCompare.setEnabled(!value); gradientReferenceClear.setEnabled(!value); annularSet.setEnabled(!value); annularCompare.setEnabled(!value); annularClear.setEnabled(!value); annularCandidateAdd.setEnabled(!value); annularCandidateCompare.setEnabled(!value); annularCandidateClear.setEnabled(!value); staticCandidateAdd.setEnabled(!value); staticCandidateCompare.setEnabled(!value); staticCandidateClear.setEnabled(!value);
        addScene.setEnabled(!value); saveCandidateRegion.setEnabled(!value); removeScene.setEnabled(!value); templateToRemove.setEnabled(!value); clearScenes.setEnabled(!value); scanScenes.setEnabled(!value); clearAudit.setEnabled(!value); checkCoverage.setEnabled(!value); expectedScene.setEnabled(!value);
        for (EditText input : new EditText[]{left,top,right,bottom,threshold,cropLeft,cropTop,cropRight,cropBottom,sceneName,staticCandidateNote,annularCandidateNote}) input.setEnabled(!value);
    }
    private void renderSelection() {
        selection.setText("画面："+size(frame)+"；模板："+size(template));
    }
    private String size(Image image) { return image == null ? "未选择" : image.width+" × "+image.height; }
    @Override protected void onPause() { preview.cancelSelection(); if (coverageStatus!=null) coverageStatus.setText("页面离开，路线或模板可能变化；请重新核对名称。"); super.onPause(); }
    @Override protected void onDestroy() { destroyed=true; worker.shutdownNow(); frame=null; template=null; colorReference=null; gradientReference=null; annularReference=null; bank.clear(); preview.setImage(null,0,0); super.onDestroy(); }
}
