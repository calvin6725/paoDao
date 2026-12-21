package com.paodao.safeprobe;

/** Immutable user-authored labels for simulated steps only; not evidence of real action meaning. */
public final class RouteStagePlan {
    public enum Stage { MOVE, SEARCH, OTHER, EXIT }
    private final Stage[] stages;
    private RouteStagePlan(Stage[] stages) { this.stages=stages; }
    public static RouteStagePlan compile(String actions,String text) {
        RouteStageReview.Result review=RouteStageReview.review(actions,text);
        if (review.status!=RouteStageReview.Status.OK) throw new IllegalArgumentException("阶段草稿需要完整且顺序通过审阅");
        String[] lines=text.split("\\R",-1);
        Stage[] result=new Stage[lines.length];
        for (int i=0;i<lines.length;i++) {
            switch (lines[i].trim()) {
                case "移动": result[i]=Stage.MOVE; break;
                case "搜索": result[i]=Stage.SEARCH; break;
                case "撤离": result[i]=Stage.EXIT; break;
                case "其他": result[i]=Stage.OTHER; break;
                default: throw new IllegalArgumentException("阶段无效");
            }
        }
        return new RouteStagePlan(result);
    }
    public int size() { return stages.length; }
    public Stage at(int index) { return stages[index]; }
}
