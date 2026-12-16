/* Offline single-round state model, not a device controller.
 * Design §4/§4.1 and local contract §3/§4. No side effects or persistence.
 * Callers must not treat transitions as authorization or verified observations.
 */
var SessionModel = (function () {
  var phases = ['PRECHECK', 'SESSION_INIT', 'PREMATCH_CHECK', 'READY', 'WAIT_SPAWN', 'IDENTIFY', 'ROUTE', 'VERIFY_RESULT', 'DONE', 'SAFE_STOP'];
  var nextPhase = {PRECHECK:'SESSION_INIT', SESSION_INIT:'PREMATCH_CHECK', PREMATCH_CHECK:'READY', READY:'WAIT_SPAWN', WAIT_SPAWN:'IDENTIFY', IDENTIFY:'ROUTE'};
  function text(v) { return typeof v === 'string' && v.trim().length > 0; }
  function start() { return {phase:'PRECHECK', active:null, used:[], reason:null, outcome:null}; }
  function copy(s) { return {phase:s.phase, active:s.active, used:s.used.slice(), reason:s.reason, outcome:s.outcome}; }
  function stop(s, reason) { var n = copy(s); n.phase = 'SAFE_STOP'; n.active = null; n.reason = reason; return n; }
  function valid(s) {
    if (!s || phases.indexOf(s.phase) < 0 || !Array.isArray(s.used) ||
        !(s.active === null || text(s.active))) return false;
    for (var i=0; i<s.used.length; i++) if (!text(s.used[i]) || s.used.indexOf(s.used[i]) !== i) return false;
    if (s.active !== null && (s.phase !== 'ROUTE' || s.used.indexOf(s.active) < 0)) return false;
    return true;
  }
  function step(s, event) {
    // Malformed or restored state is never an implicit restart.
    if (!valid(s)) return {phase:'SAFE_STOP', active:null, used:[], reason:'INVALID_STATE', outcome:null};
    if (s.phase === 'SAFE_STOP' || s.phase === 'DONE') return copy(s);
    if (!event || typeof event !== 'object' || Array.isArray(event)) return stop(s, 'INVALID_EVENT');
    if (event.type === 'STOP') return stop(s, 'USER_STOP');
    if (event.type === 'FAULT') return stop(s, 'FAULT');
    if (event.type === 'ADVANCE') {
      if (!Object.prototype.hasOwnProperty.call(nextPhase, s.phase) || event.from !== s.phase || event.verified !== true) return stop(s, 'INVALID_TRANSITION');
      var advanced = copy(s); advanced.phase = nextPhase[s.phase]; return advanced;
    }
    if (event.type === 'DISPATCH') {
      if (s.phase !== 'ROUTE' || s.active !== null || !text(event.id) || s.used.indexOf(event.id) !== -1) return stop(s, 'INVALID_DISPATCH');
      var dispatched = copy(s); dispatched.active = event.id; dispatched.used.push(event.id); return dispatched;
    }
    if (event.type === 'SEGMENT_RESULT') {
      if (s.phase !== 'ROUTE' || s.active === null || event.id !== s.active || event.confirmed !== true) return stop(s, 'INVALID_SEGMENT_RESULT');
      var received = copy(s); received.active = null; return received;
    }
    if (event.type === 'ROUTE_FINISHED') {
      if (s.phase !== 'ROUTE' || s.active !== null || event.exit_verified !== true) return stop(s, 'INVALID_ROUTE_FINISH');
      var verify = copy(s); verify.phase = 'VERIFY_RESULT'; return verify;
    }
    if (event.type === 'RESULT') {
      if (s.phase !== 'VERIFY_RESULT' || ['extracted','failed','manual_stop','unknown'].indexOf(event.outcome) < 0 || event.evidence_verified !== true) return stop(s, 'INVALID_RESULT');
      var done = copy(s); done.phase = 'DONE'; done.outcome = event.outcome; return done;
    }
    return stop(s, 'INVALID_EVENT');
  }
  return {start:start, step:step};
}());
