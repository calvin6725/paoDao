package com.paodao.safeprobe;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.view.MotionEvent;

/** Image-only preview; markers represent image pixels and cannot issue input. */
public final class DiagnosticPreview extends View {
    private int[] pixels;
    private int imageWidth,imageHeight;
    private int left,top,right,bottom;
    private boolean marked;
    private PreviewSelection selection;
    public interface SelectionListener { void selected(PreviewSelection.Rect rect); }
    private SelectionListener listener;
    public void setSelectionListener(SelectionListener listener) { this.listener=listener; }
    public void cancelSelection() {
        if (selection != null) { selection.cancel(); selection=null; marked=false; invalidate(); }
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
    }
    private final Paint imagePaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint marker=new Paint(Paint.ANTI_ALIAS_FLAG);
    public DiagnosticPreview(Context context) {
        super(context); setContentDescription("所选图片预览，可拖动选取模板区域；不是设备触控位置");
        marker.setStyle(Paint.Style.STROKE); marker.setColor(Color.RED);
        // The int-array bitmap overload is drawn on a software canvas across supported Android versions.
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }
    public void setImage(int[] pixels,int width,int height) {
        cancelSelection(); this.pixels=pixels; imageWidth=width; imageHeight=height; marked=false; invalidate();
    }
    public void clearMarker() { marked=false; invalidate(); }
    public void mark(int l,int t,int r,int b) {
        if (pixels == null || l < 0 || t < 0 || l >= r || t >= b || r > imageWidth || b > imageHeight) { clearMarker(); return; }
        left=l; top=t; right=r; bottom=b; marked=true; invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        int action=event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (pixels == null || getWidth() < 1 || getHeight() < 1) return false;
            selection=new PreviewSelection(imageWidth,imageHeight,getWidth(),getHeight());
            if (!selection.start(event.getX(),event.getY())) { selection=null; return false; }
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            PreviewSelection.Rect r=selection.current(); mark(r.left,r.top,r.right,r.bottom); return true;
        }
        if (selection == null) return false;
        if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL) {
            cancelSelection(); return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (!selection.move(event.getX(),event.getY())) { cancelSelection(); return true; }
            PreviewSelection.Rect r=selection.current(); mark(r.left,r.top,r.right,r.bottom); return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            PreviewSelection.Rect r=selection.end(event.getX(),event.getY()); selection=null;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            if (r == null) clearMarker(); else { mark(r.left,r.top,r.right,r.bottom); if (listener != null) listener.selected(r); performClick(); }
            return true;
        }
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas); canvas.drawColor(0xffeeeeee);
        if (pixels == null || getWidth() < 1 || getHeight() < 1) return;
        PreviewFit fit=PreviewFit.calculate(imageWidth,imageHeight,getWidth(),getHeight());
        int save=canvas.save(); canvas.translate(fit.x,fit.y); canvas.scale(fit.scale,fit.scale);
        canvas.drawBitmap(pixels,0,imageWidth,0,0,imageWidth,imageHeight,false,imagePaint);
        if (marked) { marker.setStrokeWidth(2f/fit.scale); canvas.drawRect(left,top,right,bottom,marker); }
        canvas.restoreToCount(save);
    }
}
