package com.paodao.safeprobe;

/** Composes simulated checkpoints and simulated session. No device access, timer or action dispatch.
 * All supplied observations and labels are fictional test inputs. Single-threaded, in-memory only.
 */
public final class OfflineRouteRehearsal {
    private final CheckpointPlan checkpoints;
    private final CheckpointSimulation steps;
    private final RouteStagePlan stages;
    private final OfflineRunSession session=new OfflineRunSession();
    private String activeId;
    private OfflineLootRehearsal loot;
    private OfflineExitRehearsal exit;
    private boolean routeCompletionAccepted;
    public OfflineRouteRehearsal(String actions,String checkpointText) {
        this(actions,checkpointText,null);
    }
    /** Non-null labels enable stricter synthetic sequencing; not a device safety mechanism. */
    public OfflineRouteRehearsal(String actions,String checkpointText,String stageText) {
        checkpoints=CheckpointPlan.parse(checkpointText,actions);
        steps=new CheckpointSimulation(actions);
        stages=stageText==null ? null : RouteStagePlan.compile(actions,stageText);
    }
    public boolean strictStages() { return stages!=null; }
    public RouteStagePlan.Stage currentStage() { return stages==null || steps.position()>=stages.size() ? null : stages.at(steps.position()); }
    public OfflineRunSession.Phase phase() { return session.phase(); }
    public String reason() { return session.reason(); }
    public OfflineRunSession.Outcome outcome() { return session.outcome(); }
    public OfflineExitRehearsal.State exitState() { return exit==null ? null : exit.state(); }
    public OfflineLootRehearsal.State lootState() { return loot==null ? null : loot.state(); }
    public OfflineLootRehearsal.Outcome lootOutcome() { return loot==null ? null : loot.outcome(); }
    public int completedSteps() { return steps.position(); }
    public int size() { return checkpoints.size(); }
    public String expectedBefore() { return steps.position()<checkpoints.size() ? checkpoints.before(steps.position()) : null; }
    public String expectedAfter() { return steps.position()<checkpoints.size() ? checkpoints.after(steps.position()) : null; }
    private OfflineRunSession.Event event(OfflineRunSession.EventType t,OfflineRunSession.Phase from,String id,Boolean confirmed,OfflineRunSession.Outcome result) {
        return new OfflineRunSession.Event(t,from,id,confirmed,result);
    }
    private boolean terminal() {
        return session.phase()==OfflineRunSession.Phase.SAFE_STOP || session.phase()==OfflineRunSession.Phase.EARLY_EXIT_REVIEW || session.phase()==OfflineRunSession.Phase.DONE;
    }
    private void syncStop() {
        if (terminal()) {
            activeId=null; steps.stop();
            if (loot!=null) loot.stopForParent();
            if (exit!=null) exit.stopForParent();
        }
    }
    /** Explicitly rehearse one pre-route phase, never makes a real preflight check. */
    public void advance(OfflineRunSession.Phase from,boolean confirmed,SafetyDecision.Observation observation) {
        session.step(event(OfflineRunSession.EventType.ADVANCE,from,null,confirmed,null),observation); syncStop();
    }
    /** Returns action text for display only; no gesture is issued. */
    public String begin(String simulatedBefore,SafetyDecision.Observation observation) {
        if (terminal()) return null;
        if (steps.position()>=checkpoints.size() || activeId!=null) {
            if (!haltOnUnsafeDuringStep(observation)) haltInvalid("BEGIN_NOT_READY");
            return null;
        }
        String id="step-"+(steps.position()+1);
        session.step(event(OfflineRunSession.EventType.BEGIN_SEGMENT,null,id,null,null),observation);
        if (session.phase()!=OfflineRunSession.Phase.ROUTE || !session.segmentActive()) { syncStop(); return null; }
        int index=steps.position();
        String text=steps.begin(checkpoints.before(index),simulatedBefore,checkpoints.after(index));
        if (text==null) { haltInvalid(steps.stopReason()==null ? "STEP_BEGIN_FAILED" : steps.stopReason()); return null; }
        activeId=id; return text;
    }
    /** Optional simulated loot point within an active step. Missing/uncertain inputs never authorize a real action. */
    public void lootEvent(OfflineLootRehearsal.Event input,SafetyDecision.Observation observation) {
        if (terminal()) return;
        if (haltOnUnsafeDuringStep(observation)) return;
        if (session.phase()!=OfflineRunSession.Phase.ROUTE || activeId==null) {
            session.haltForRehearsal("LOOT_WITHOUT_ACTIVE_STEP"); syncStop(); return;
        }
        if (stages!=null && currentStage()!=RouteStagePlan.Stage.SEARCH) {
            session.haltForRehearsal("LOOT_WRONG_STAGE"); syncStop(); return;
        }
        if (loot==null) loot=new OfflineLootRehearsal();
        loot.event(input);
        if (loot.state()==OfflineLootRehearsal.State.STOPPED) { session.haltForRehearsal(loot.reason()); syncStop(); }
    }
    private void haltInvalid(String why) { session.haltForRehearsal(why); syncStop(); }
    private boolean haltOnUnsafeDuringStep(SafetyDecision.Observation observation) {
        SafetyDecision.Result safety=SafetyDecision.choose(observation);
        if (safety.next==SafetyDecision.Next.CONTINUE_REVIEW) return false;
        String why=safety.next==SafetyDecision.Next.REQUEST_EARLY_EXTRACT ? "EARLY_EXIT_NOT_READY" :
                safety.next==SafetyDecision.Next.VERIFY_RESULT ? "UNEXPECTED_SETTLEMENT" : safety.reason.name();
        session.haltForRehearsal(why); syncStop(); return true;
    }
    /** Even successful output is a fictional rehearsal, not a physical observation. */
    public boolean finish(String simulatedAfter,SafetyDecision.Observation observation) {
        if (terminal()) return false;
        if (activeId==null) {
            if (!haltOnUnsafeDuringStep(observation)) haltInvalid("NO_ACTIVE_STEP");
            return false;
        }
        if (haltOnUnsafeDuringStep(observation)) return false;
        if (stages!=null && currentStage()==RouteStagePlan.Stage.SEARCH && loot==null) {
            session.haltForRehearsal("LOOT_REQUIRED"); syncStop(); return false;
        }
        if (loot!=null && loot.state()!=OfflineLootRehearsal.State.DONE) { session.haltForRehearsal("LOOT_INCOMPLETE"); syncStop(); return false; }
        boolean matched=checkpoints.after(steps.position()).equals(simulatedAfter);
        session.step(event(OfflineRunSession.EventType.SEGMENT_RESULT,null,activeId,matched,null),observation);
        activeId=null;
        if (session.phase()!=OfflineRunSession.Phase.ROUTE || session.segmentActive()) { syncStop(); return false; }
        if (!steps.finish(simulatedAfter)) { haltInvalid(steps.stopReason()==null ? "STEP_FINISH_FAILED" : steps.stopReason()); return false; }
        loot=null; return true;
    }
    /** Synthetic exit events are separate from route actions and result verification. */
    public void exitEvent(OfflineExitRehearsal.Event input,SafetyDecision.Observation observation) {
        if (terminal()) return;
        if (haltOnUnsafeDuringStep(observation)) return;
        if (session.phase()!=OfflineRunSession.Phase.ROUTE || activeId!=null || steps.position()!=checkpoints.size()) {
            session.haltForRehearsal("EXIT_BEFORE_ROUTE_COMPLETE"); syncStop(); return;
        }
        if (exit==null) exit=new OfflineExitRehearsal();
        exit.event(input);
        if (exit.state()==OfflineExitRehearsal.State.STOPPED) { session.haltForRehearsal(exit.reason()); syncStop(); }
    }
    /** Route completion only transitions to simulated result verification, never claims extraction. */
    public void finishRoute(boolean exitSimulatedVerified,SafetyDecision.Observation observation) {
        if (terminal()) return;
        if (activeId!=null || steps.position()!=checkpoints.size()) {
            if (!haltOnUnsafeDuringStep(observation)) haltInvalid("ROUTE_NOT_READY");
            return;
        }
        if (stages!=null || exit!=null) {
            if (haltOnUnsafeDuringStep(observation)) return;
            if (exit==null || exit.state()!=OfflineExitRehearsal.State.DONE) {
                session.haltForRehearsal("EXIT_INCOMPLETE"); syncStop(); return;
            }
        }
        session.step(event(OfflineRunSession.EventType.ROUTE_FINISHED,null,null,exitSimulatedVerified,null),observation);
        if (session.phase()==OfflineRunSession.Phase.VERIFY_RESULT) routeCompletionAccepted=true;
        syncStop();
    }
    public void verifyResult(OfflineRunSession.Outcome outcome,boolean evidenceSimulatedVerified,SafetyDecision.Observation observation) {
        if (terminal()) return;
        if (activeId!=null || steps.position()!=checkpoints.size()) {
            if (!haltOnUnsafeDuringStep(observation)) haltInvalid("RESULT_NOT_READY");
            return;
        }
        // Even free-mode rehearsals require the explicit route-finish event; a supplied
        // settlement label must not bypass that event. This is synthetic sequencing only.
        if (!routeCompletionAccepted) {
            SafetyDecision.Result safety=SafetyDecision.choose(observation);
            session.haltForRehearsal(safety.next==SafetyDecision.Next.SAFE_STOP ? safety.reason.name() : "EXIT_NOT_CONFIRMED");
            syncStop(); return;
        }
        session.step(event(OfflineRunSession.EventType.RESULT,null,null,evidenceSimulatedVerified,outcome),observation); syncStop();
    }
    public void stop() { session.step(event(OfflineRunSession.EventType.STOP,null,null,null,null),null); syncStop(); }
}
