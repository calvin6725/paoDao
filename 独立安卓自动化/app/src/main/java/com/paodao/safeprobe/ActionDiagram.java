package com.paodao.safeprobe;

/** Normalized diagram data, not a device or game coordinate transform. */
public final class ActionDiagram {
    public final CompiledPlan.Kind kind;
    public final int x1,y1,x2,y2,durationMs;
    private ActionDiagram(CompiledPlan.Kind kind,int x1,int y1,int x2,int y2,int durationMs) {
        this.kind=kind; this.x1=x1; this.y1=y1; this.x2=x2; this.y2=y2; this.durationMs=durationMs;
    }
    public static ActionDiagram from(CompiledPlan.Action action) {
        if (action == null) throw new IllegalArgumentException("没有动作");
        switch (action.kind) {
            case TAP: return new ActionDiagram(action.kind,action.argument(0),action.argument(1),action.argument(0),action.argument(1),0);
            case SWIPE: return new ActionDiagram(action.kind,action.argument(0),action.argument(1),action.argument(2),action.argument(3),action.argument(4));
            case WAIT: return new ActionDiagram(action.kind,-1,-1,-1,-1,action.argument(0));
            default: throw new IllegalArgumentException("未知动作");
        }
    }
}
