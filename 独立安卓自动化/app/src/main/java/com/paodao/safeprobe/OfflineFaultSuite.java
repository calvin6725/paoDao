package com.paodao.safeprobe;

/** Bounded synthetic fault injection against independent in-memory rehearsals. Not device evidence. */
public final class OfflineFaultSuite {
    private enum Fault { BEFORE_UNKNOWN, AFTER_UNKNOWN, INVENTORY_UNCERTAIN, USER_STOP }
    public static final class Report {
        public final int checks, passed, discontinuities;
        public final String failures;
        private Report(int checks,int passed,int discontinuities,String failures) {
            this.checks=checks; this.passed=passed; this.discontinuities=discontinuities; this.failures=failures;
        }
    }
    private OfflineFaultSuite() { }

    /** Uses expected labels as invented inputs. Does not observe a screen or execute the displayed actions. */
    public static Report run(String actions,String checkpointText) {
        CheckpointPlan plan=CheckpointPlan.parse(checkpointText,actions);
        int gaps=0;
        for (int i=1;i<plan.size();i++) if (!plan.after(i-1).equals(plan.before(i))) gaps++;
        boolean baseline=normal(actions,checkpointText,plan.size());
        int checks=1, passed=baseline ? 1 : 0;
        StringBuilder failures=new StringBuilder();
        if (!baseline) failures.append("正常假设");
        int[] targets={0,plan.size()/2,plan.size()-1};
        for (int i=0;i<targets.length;i++) {
            boolean duplicate=false;
            for (int j=0;j<i;j++) if (targets[j]==targets[i]) duplicate=true;
            if (duplicate) continue;
            for (Fault fault:Fault.values()) {
                checks++;
                if (injected(actions,checkpointText,targets[i],fault)) passed++;
                else {
                    if (failures.length()>0) failures.append("、");
                    failures.append("第").append(targets[i]+1).append("步:").append(fault.name());
                }
            }
        }
        return new Report(checks,passed,gaps,failures.toString());
    }
    private static OfflineRouteRehearsal ready(String actions,String text) {
        OfflineRouteRehearsal r=new OfflineRouteRehearsal(actions,text);
        for (int i=0;i<6;i++) r.advance(r.phase(),true,SimulationScenario.create(SimulationScenario.Kind.NORMAL));
        return r;
    }
    private static SafetyDecision.Observation normalObservation() {
        return SimulationScenario.create(SimulationScenario.Kind.NORMAL);
    }
    private static boolean normal(String actions,String text,int size) {
        OfflineRouteRehearsal r=ready(actions,text);
        if (r.phase()!=OfflineRunSession.Phase.ROUTE) return false;
        for (int i=0;i<size;i++) {
            if (r.begin(r.expectedBefore(),normalObservation())==null) return false;
            if (!r.finish(r.expectedAfter(),normalObservation())) return false;
        }
        r.finishRoute(true,normalObservation());
        if (r.phase()!=OfflineRunSession.Phase.VERIFY_RESULT || r.outcome()!=null) return false;
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,normalObservation());
        return r.phase()==OfflineRunSession.Phase.DONE && r.completedSteps()==size;
    }
    private static boolean injected(String actions,String text,int target,Fault fault) {
        OfflineRouteRehearsal r=ready(actions,text);
        if (r.phase()!=OfflineRunSession.Phase.ROUTE) return false;
        for (int i=0;i<target;i++) {
            if (r.begin(r.expectedBefore(),normalObservation())==null || !r.finish(r.expectedAfter(),normalObservation())) return false;
        }
        if (fault==Fault.BEFORE_UNKNOWN) r.begin(null,normalObservation());
        else if (fault==Fault.USER_STOP) r.begin(r.expectedBefore(),SimulationScenario.create(SimulationScenario.Kind.USER_STOP));
        else {
            if (r.begin(r.expectedBefore(),normalObservation())==null) return false;
            if (fault==Fault.AFTER_UNKNOWN) r.finish(null,normalObservation());
            else r.finish(r.expectedAfter(),SimulationScenario.create(SimulationScenario.Kind.INVENTORY_UNCERTAIN));
        }
        if (r.phase()!=OfflineRunSession.Phase.SAFE_STOP || r.completedSteps()!=target || r.outcome()!=null) return false;
        r.begin(r.expectedBefore(),normalObservation());
        r.finishRoute(true,normalObservation());
        r.verifyResult(OfflineRunSession.Outcome.EXTRACTED,true,normalObservation());
        return r.phase()==OfflineRunSession.Phase.SAFE_STOP && r.completedSteps()==target && r.outcome()==null;
    }
}
