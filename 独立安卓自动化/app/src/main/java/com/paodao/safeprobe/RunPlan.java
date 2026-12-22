package com.paodao.safeprobe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Explicit user-authored step draft. Syntax validation cannot prove routes, controls or checkpoints. */
public final class RunPlan {
    public static final class Step {
        public final RunStepEvidenceGate.Kind kind; public final CompiledPlan.Action action;
        public final String before,after; public final long timeoutMs;
        public Step(RunStepEvidenceGate.Kind kind,String action,String before,String after,long timeoutMs) {
            new RunStepEvidenceGate(kind,before,after,timeoutMs); // validate labels and bounds
            CompiledPlan parsed=CompiledPlan.compile(action);
            if (parsed.size()!=1) throw new IllegalArgumentException("每个步骤须有且只有一个动作");
            this.kind=kind; this.action=parsed.action(0); this.before=before; this.after=after; this.timeoutMs=timeoutMs;
        }
    }
    private final String spawn; private final List<Step> steps;
    public RunPlan(String spawn,List<Step> steps) {
        if (spawn==null || spawn.isEmpty() || spawn.length()>40 || !spawn.equals(spawn.trim()) || steps==null || steps.isEmpty() || steps.size()>100)
            throw new IllegalArgumentException("出生点或步骤无效");
        for (int i=0;i<spawn.length();i++) if (Character.isISOControl(spawn.charAt(i))) throw new IllegalArgumentException("出生点无效");
        List<Step> copy=new ArrayList<>(steps);
        for (int i=0;i<copy.size();i++) {
            Step step=copy.get(i);
            if (step==null || (step.kind==RunStepEvidenceGate.Kind.EXIT && i!=copy.size()-1) ||
                    (step.kind==RunStepEvidenceGate.Kind.PICKUP && (i==0 || copy.get(i-1)==null || copy.get(i-1).kind!=RunStepEvidenceGate.Kind.SEARCH)))
                throw new IllegalArgumentException("步骤顺序无效");
        }
        if (copy.get(copy.size()-1).kind!=RunStepEvidenceGate.Kind.EXIT) throw new IllegalArgumentException("必须以撤离步骤结束");
        this.spawn=spawn; this.steps=Collections.unmodifiableList(copy);
    }
    public String spawn() { return spawn; }
    public int size() { return steps.size(); }
    public Step step(int index) { return steps.get(index); }
}
