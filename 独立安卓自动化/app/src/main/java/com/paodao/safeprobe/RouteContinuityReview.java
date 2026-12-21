package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Advisory comparison of adjacent user-authored labels, not visual recognition. */
public final class RouteContinuityReview {
    public static final class Gap {
        public final int previousAction,nextAction,previousSourceLine,nextSourceLine;
        public final String previousAfter,nextBefore;
        private Gap(int index,CompiledPlan plan,CheckpointPlan checkpoints) {
            previousAction=index; nextAction=index+1;
            previousSourceLine=plan.action(index-1).sourceLine; nextSourceLine=plan.action(index).sourceLine;
            previousAfter=checkpoints.after(index-1); nextBefore=checkpoints.before(index);
        }
    }
    public static final class Report {
        public final int actionCount;
        public final List<Gap> gaps;
        private Report(int count,List<Gap> gaps) { actionCount=count; this.gaps=Collections.unmodifiableList(new ArrayList<>(gaps)); }
    }
    private RouteContinuityReview() { }
    public static Report review(String actions,String checkpointText) {
        CompiledPlan plan=CompiledPlan.compile(actions);
        CheckpointPlan checkpoints=CheckpointPlan.parse(checkpointText,actions);
        List<Gap> gaps=new ArrayList<>();
        for (int i=1;i<plan.size();i++) {
            if (!checkpoints.after(i-1).equals(checkpoints.before(i))) gaps.add(new Gap(i,plan,checkpoints));
        }
        return new Report(plan.size(),gaps);
    }
}
