/* Pure decision prototype only: design §4.1 and contract §3.
 * No device APIs, dispatch, persistence, retries, or proof of real-world safety.
 * Every input must be supplied from the current observation; unknown fails closed.
 */
var SafetyArbiter = (function () {
  function decision(next, reason) { return {next: next, reason: reason}; }
  function choose(o) {
    if (!o || typeof o !== 'object' || Array.isArray(o)) return decision('SAFE_STOP', 'INVALID_OBSERVATION');
    // A positive stop signal wins even if other observations are missing or contradictory.
    if (o.user_stop === true) return decision('SAFE_STOP', 'USER_STOP');
    if (o.safety_ok === false || o.control_ok === false) return decision('SAFE_STOP', 'SAFETY_OR_CONTROL_LOST');
    if (o.dead_or_disconnected === true) return decision('SAFE_STOP', 'DEAD_OR_DISCONNECTED');
    if (o.inventory_result === 'UNCERTAIN_AFTER_CHANGE') return decision('SAFE_STOP', 'INVENTORY_UNCERTAIN');
    if (o.action_result_known === false) return decision('SAFE_STOP', 'ACTION_UNCERTAIN');
    if (typeof o.user_stop !== 'boolean' || typeof o.safety_ok !== 'boolean' ||
        typeof o.control_ok !== 'boolean' || typeof o.dead_or_disconnected !== 'boolean' ||
        typeof o.settlement_visible !== 'boolean' || typeof o.action_result_known !== 'boolean' ||
        (o.inventory_result !== 'NONE' && o.inventory_result !== 'SKIPPED_NO_CHANGE' &&
         o.inventory_result !== 'VERIFIED_CHANGE' && o.inventory_result !== 'UNCERTAIN_AFTER_CHANGE') ||
        (o.time_budget !== 'SUFFICIENT' && o.time_budget !== 'INSUFFICIENT' && o.time_budget !== 'UNKNOWN') ||
        typeof o.touch_idle !== 'boolean' || typeof o.anchor_verified !== 'boolean' ||
        typeof o.exit_available !== 'boolean') return decision('SAFE_STOP', 'INCOMPLETE_OBSERVATION');
    // Settlement is not evidence of successful extraction; it only requests verification.
    if (o.settlement_visible) return decision('VERIFY_RESULT', 'SETTLEMENT_VISIBLE');
    if (o.time_budget === 'UNKNOWN') return decision('SAFE_STOP', 'TIME_UNKNOWN');
    if (o.time_budget === 'INSUFFICIENT') {
      if (!o.touch_idle || !o.anchor_verified || !o.exit_available) return decision('SAFE_STOP', 'NO_VERIFIED_EXIT');
      return decision('REQUEST_EARLY_EXTRACT', 'TIME_INSUFFICIENT');
    }
    return decision('CONTINUE_REVIEW', 'NO_PRIORITY_INTERRUPT');
  }
  return {choose: choose};
}());
