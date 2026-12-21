package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A read-only view of manually supplied actions and checkpoint labels. */
public final class RouteStepTable {
    public static final class Row {
        public final int step,sourceLine;
        public final String action,before,after;
        private Row(int index,CompiledPlan.Action action,CheckpointPlan checkpoints) {
            step=index+1; sourceLine=action.sourceLine; this.action=action.source;
            before=checkpoints.before(index); after=checkpoints.after(index);
        }
    }
    private RouteStepTable() { }
    public static List<Row> build(String actions,String text) {
        CompiledPlan plan=CompiledPlan.compile(actions);
        CheckpointPlan checkpoints=CheckpointPlan.parse(text,actions);
        List<Row> rows=new ArrayList<>();
        for (int i=0;i<plan.size();i++) rows.add(new Row(i,plan.action(i),checkpoints));
        return Collections.unmodifiableList(rows);
    }
}
