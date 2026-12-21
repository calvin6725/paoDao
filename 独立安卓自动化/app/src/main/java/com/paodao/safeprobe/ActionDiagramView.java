package com.paodao.safeprobe;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Illustrative 16:9 drawing. It cannot receive gestures or perform actions. */
public final class ActionDiagramView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private ActionDiagram diagram;
    public ActionDiagramView(Context context) { super(context); setContentDescription("动作示意图，仅展示百分比，不代表设备实际坐标"); }
    public void setDiagram(ActionDiagram value) { diagram=value; invalidate(); }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas); canvas.drawColor(0xffeeeeee);
        float pad=12*getResources().getDisplayMetrics().density;
        float availableW=getWidth()-2*pad, availableH=getHeight()-2*pad;
        if (availableW<=0 || availableH<=0) return;
        float w=Math.min(availableW,availableH*16f/9f), h=w*9f/16f;
        float left=(getWidth()-w)/2f, top=(getHeight()-h)/2f;
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xfff9f9f9); canvas.drawRect(left,top,left+w,top+h,paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2); paint.setColor(0xff555555); canvas.drawRect(left,top,left+w,top+h,paint);
        if (diagram==null || diagram.kind==CompiledPlan.Kind.WAIT) return;
        float x1=left+w*diagram.x1/100f, y1=top+h*diagram.y1/100f;
        float x2=left+w*diagram.x2/100f, y2=top+h*diagram.y2/100f;
        float radius=Math.max(4,getResources().getDisplayMetrics().density*4);
        if (diagram.kind==CompiledPlan.Kind.SWIPE) {
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(Math.max(2,radius/2)); paint.setColor(0xffbd311d);
            canvas.drawLine(x1,y1,x2,y2,paint); canvas.drawCircle(x2,y2,radius,paint);
        }
        paint.setStyle(Paint.Style.FILL); paint.setColor(0xff1458c0); canvas.drawCircle(x1,y1,radius,paint);
    }
}
