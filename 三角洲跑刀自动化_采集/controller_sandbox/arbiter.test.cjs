// Pure synthetic observations only; design §4.1/§8 and contract §3.
const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const ctx = vm.createContext({});
vm.runInContext(fs.readFileSync(__dirname + '/arbiter.js', 'utf8'), ctx);
const choose = ctx.SafetyArbiter.choose;
const good = () => ({user_stop:false, safety_ok:true, control_ok:true, dead_or_disconnected:false,
  settlement_visible:false, action_result_known:true, inventory_result:'NONE', time_budget:'SUFFICIENT',
  touch_idle:true, anchor_verified:true, exit_available:true});
function check(input, next, reason) { const result = choose(input); assert.equal(result.next,next); assert.equal(result.reason,reason); }
test('complete normal observations request review only', () => check(good(),'CONTINUE_REVIEW','NO_PRIORITY_INTERRUPT'));
for (const input of [null, undefined, [], 'text']) test('invalid input fails closed '+String(input), () => check(input,'SAFE_STOP','INVALID_OBSERVATION'));
test('user stop wins even with missing or conflicting data', () => check({user_stop:true,settlement_visible:true},'SAFE_STOP','USER_STOP'));
for (const field of ['safety_ok','control_ok']) test(field+' false wins over settlement', () => check({...good(),[field]:false,settlement_visible:true},'SAFE_STOP','SAFETY_OR_CONTROL_LOST'));
test('death cannot be turned into a success by settlement', () => check({...good(),dead_or_disconnected:true,settlement_visible:true},'SAFE_STOP','DEAD_OR_DISCONNECTED'));
test('uncertain inventory change blocks even extraction and settlement', () => check({...good(),inventory_result:'UNCERTAIN_AFTER_CHANGE',settlement_visible:true,time_budget:'INSUFFICIENT'},'SAFE_STOP','INVENTORY_UNCERTAIN'));
test('unknown action result stops', () => check({...good(),action_result_known:false},'SAFE_STOP','ACTION_UNCERTAIN'));
test('settlement requires further verification, not extraction success', () => check({...good(),settlement_visible:true},'VERIFY_RESULT','SETTLEMENT_VISIBLE'));
test('unknown time stops', () => check({...good(),time_budget:'UNKNOWN'},'SAFE_STOP','TIME_UNKNOWN'));
test('insufficient time requires verified exit conditions', () => check({...good(),time_budget:'INSUFFICIENT'},'REQUEST_EARLY_EXTRACT','TIME_INSUFFICIENT'));
for (const field of ['touch_idle','anchor_verified','exit_available']) test('insufficient time without '+field+' stops', () => check({...good(),time_budget:'INSUFFICIENT',[field]:false},'SAFE_STOP','NO_VERIFIED_EXIT'));
for (const field of Object.keys(good())) test('missing '+field+' fails closed', () => {const o=good(); delete o[field]; check(o,'SAFE_STOP','INCOMPLETE_OBSERVATION');});
for (const patch of [{user_stop:'false'},{safety_ok:1},{inventory_result:'SUCCESS'},{time_budget:'ENOUGH'},{touch_idle:null}])
 test('invalid input value fails closed '+JSON.stringify(patch), () => check({...good(),...patch},'SAFE_STOP','INCOMPLETE_OBSERVATION'));
for (const inventory_result of ['SKIPPED_NO_CHANGE','VERIFIED_CHANGE']) test('recognized inventory status '+inventory_result, () => check({...good(),inventory_result},'CONTINUE_REVIEW','NO_PRIORITY_INTERRUPT'));
