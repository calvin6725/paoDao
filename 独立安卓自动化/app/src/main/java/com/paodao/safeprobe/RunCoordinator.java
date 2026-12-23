package com.paodao.safeprobe;

/** In-memory step coordinator. It returns descriptions only; no device adapter, scheduler or physical stop.
 * The caller must provide authenticated observations, reliable frame ids and a validated emergency stop before any future integration.
 * Not thread-safe. This class is not wired to the accessibility service or a game. */
public final class RunCoordinator {
    public enum State { IDENTIFY, READY, IN_FLIGHT, DONE, STOPPED }
    public static final class Request {
        public final int index; public final RunStepEvidenceGate.Kind kind; public final CompiledPlan.Action action;
        private final RunStepEvidenceGate.Ticket ticket;
        private Request(int index,RunPlan.Step step,RunStepEvidenceGate.Ticket ticket) {
            this.index=index; kind=step.kind; action=step.action; this.ticket=ticket;
        }
    }
    private final RunPlan plan; private State state=State.IDENTIFY; private int index;
    private RunStepEvidenceGate gate; private Request active; private String reason;
    private long lastFrame=-1,lastCaptured=-1,lastTime=-1;
    private String lastScene;
    public RunCoordinator(RunPlan plan) { if (plan==null) throw new IllegalArgumentException("缺少路线"); this.plan=plan; }
    public State state() { return state; }
    public int position() { return index; }
    public String reason() { return reason; }
    private void halt(String why) { if (state!=State.DONE && state!=State.STOPPED) { if (gate!=null) gate.stop(); active=null; state=State.STOPPED; reason=why; } }
    public void stop() { halt("USER_STOP"); }
    private boolean safe(SafetyDecision.Observation observation) {
        SafetyDecision.Result decision=SafetyDecision.choose(observation);
        if (decision.next!=SafetyDecision.Next.CONTINUE_REVIEW) { halt(decision.reason.name()); return false; }
        return true;
    }
    /** Only a fresh stable supplied scene that matches this draft's spawn may enter the route. */
    public boolean identify(SceneStability.Result scene,long now,SafetyDecision.Observation observation) {
        if (state!=State.IDENTIFY) return false;
        if (!safe(observation)) return false;
        if (scene==null || scene.state!=SceneStability.State.STABLE || scene.scene==null || !plan.spawn().equals(scene.scene) ||
                now<0 || scene.capturedMs<0 || now<scene.capturedMs || now-scene.capturedMs>1000 ||
                !Boolean.TRUE.equals(observation.touchIdle) || !Boolean.TRUE.equals(observation.anchorVerified)) {
            halt("SPAWN_UNCERTAIN"); return false;
        }
        lastFrame=scene.frameId; lastCaptured=scene.capturedMs; lastScene=scene.scene; lastTime=now;
        state=State.READY; return true;
    }
    /** Produces a proposed step description and identity ticket, never sends a gesture. */
    public Request request(SceneStability.Result scene,long now,SafetyDecision.Observation observation) {
        if (state!=State.READY) return null;
        // Reuse of the exact last verified frame is allowed, but an id cannot be paired with a
        // different capture time (or vice versa); that could disguise an old frame as new.
        if (scene==null || scene.frameId<lastFrame || scene.capturedMs<lastCaptured || now<lastTime ||
                ((scene.frameId==lastFrame)!=(scene.capturedMs==lastCaptured)) ||
                (scene.frameId==lastFrame && !java.util.Objects.equals(lastScene,scene.scene))) {
            halt("FRAME_OR_TIME_REGRESSION"); return null;
        }
        RunPlan.Step step=plan.step(index);
        gate=new RunStepEvidenceGate(step.kind,step.before,step.after,step.timeoutMs);
        RunStepEvidenceGate.Ticket ticket=gate.request(scene,now,observation);
        if (ticket==null) { halt(gate.reason()==null ? "STEP_NOT_READY" : gate.reason()); return null; }
        lastTime=now; active=new Request(index,step,ticket); state=State.IN_FLIGHT; return active;
    }
    public boolean submitted(Request request,boolean accepted,long now) {
        if (state!=State.IN_FLIGHT || request==null || request!=active) return false;
        boolean ok=gate.submitted(request.ticket,accepted,now); if (now>=lastTime) lastTime=now; syncFailure(); return ok;
    }
    public boolean callback(Request request,boolean completed,long now) {
        if (state!=State.IN_FLIGHT || request==null || request!=active) return false;
        boolean ok=gate.callback(request.ticket,completed,now); if (now>=lastTime) lastTime=now; syncFailure(); return ok;
    }
    /** Confirmation advances at most one step, except explicitly skipping a pickup after a verified empty search. */
    public boolean verify(Request request,SceneStability.Result scene,RunStepEvidenceGate.Evidence evidence,long now,SafetyDecision.Observation observation) {
        if (state!=State.IN_FLIGHT || request==null || request!=active) return false;
        boolean ok=gate.verify(request.ticket,scene,evidence,now,observation);
        if (now>=lastTime) lastTime=now;
        if (!ok) {
            if (gate.state()==RunStepEvidenceGate.State.WAIT_EVIDENCE && evidence==RunStepEvidenceGate.Evidence.EXIT_PROGRESS) {
                lastFrame=scene.frameId; lastCaptured=scene.capturedMs; lastScene=scene.scene;
            }
            syncFailure(); return false;
        }
        lastFrame=scene.frameId; lastCaptured=scene.capturedMs; lastScene=scene.scene;
        RunStepEvidenceGate.Kind kind=plan.step(index).kind; index++; active=null; gate=null;
        if (kind==RunStepEvidenceGate.Kind.SEARCH) {
            boolean pickupFollows=index<plan.size() && plan.step(index).kind==RunStepEvidenceGate.Kind.PICKUP;
            if (evidence==RunStepEvidenceGate.Evidence.SEARCH_EMPTY && pickupFollows) index++;
            else if (evidence==RunStepEvidenceGate.Evidence.SEARCH_FOUND && !pickupFollows) { halt("FOUND_WITHOUT_PICKUP_POLICY"); return false; }
        }
        if (kind==RunStepEvidenceGate.Kind.EXIT) { state=State.DONE; return true; }
        if (index>=plan.size()) { halt("PLAN_MISSING_EXIT"); return false; }
        state=State.READY; return true;
    }
    /** Optional caller-driven safety update between step events. No polling thread or physical stop is provided.
     * The caller must continue reporting observations and enforce any real emergency stop independently. */
    public void observeSafety(long now,SafetyDecision.Observation observation) {
        if (state!=State.READY && state!=State.IN_FLIGHT) return;
        if (!safe(observation)) return;
        if (now<0 || now<lastTime) { halt("TIME_INVALID_OR_EXPIRED"); return; }
        // Between steps, a lost idle/anchor baseline cannot be silently repaired by a later request.
        // During an in-flight step these signals may legitimately be false; postconditions are checked by the gate.
        if (state==State.READY && (!Boolean.TRUE.equals(observation.touchIdle) || !Boolean.TRUE.equals(observation.anchorVerified))) {
            halt("READY_BASELINE_LOST"); return;
        }
        if (state==State.IN_FLIGHT) { gate.checkTimeout(now); syncFailure(); }
        if (state!=State.STOPPED) lastTime=now;
    }
    public void checkTimeout(long now) { if (state==State.IN_FLIGHT) { gate.checkTimeout(now); if (now>=lastTime) lastTime=now; syncFailure(); } }
    private void syncFailure() { if (gate!=null && gate.state()==RunStepEvidenceGate.State.STOPPED) halt(gate.reason()); }
}
