// Offline model tests only: design §4/§4.1 and local contract §3/§4.
const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'), vm=require('node:vm');
const ctx=vm.createContext({});
vm.runInContext(fs.readFileSync(__dirname+'/session.js','utf8'),ctx);
const model=ctx.SessionModel;
function route(){let s=model.start(); for(const from of ['PRECHECK','SESSION_INIT','PREMATCH_CHECK','READY','WAIT_SPAWN','IDENTIFY']) s=model.step(s,{type:'ADVANCE',from,verified:true}); return s;}
test('one synthetic round reaches done only after result verification',()=>{let s=route(); assert.equal(s.phase,'ROUTE'); s=model.step(s,{type:'DISPATCH',id:'d1'}); s=model.step(s,{type:'SEGMENT_RESULT',id:'d1',confirmed:true}); s=model.step(s,{type:'ROUTE_FINISHED',exit_verified:true}); assert.equal(s.phase,'VERIFY_RESULT'); s=model.step(s,{type:'RESULT',outcome:'extracted',evidence_verified:true}); assert.equal(s.phase,'DONE'); assert.equal(s.outcome,'extracted'); assert.equal(model.step(s,{type:'ADVANCE',from:'DONE',verified:true}).phase,'DONE');});
test('input state remains unchanged on dispatch',()=>{const s=route(), n=model.step(s,{type:'DISPATCH',id:'d1'}); assert.equal(s.active,null); assert.equal(s.used.length,0); assert.equal(n.active,'d1');});
for(const event of [{type:'ADVANCE',from:'READY',verified:true},{type:'ADVANCE',from:'PRECHECK',verified:false},{type:'ADVANCE',from:'PRECHECK',verified:'true'},null,{type:'RESULT',outcome:'extracted',evidence_verified:true}]) test('bad transition stops '+JSON.stringify(event),()=>assert.equal(model.step(model.start(),event).phase,'SAFE_STOP'));
test('only one dispatch at a time',()=>{let s=model.step(route(),{type:'DISPATCH',id:'d1'}); assert.equal(model.step(s,{type:'DISPATCH',id:'d2'}).phase,'SAFE_STOP');});
test('stale and unconfirmed results stop',()=>{const s=model.step(route(),{type:'DISPATCH',id:'d1'}); for(const e of [{type:'SEGMENT_RESULT',id:'old',confirmed:true},{type:'SEGMENT_RESULT',id:'d1',confirmed:false},{type:'SEGMENT_RESULT',id:'d1',confirmed:'true'}]) assert.equal(model.step(s,e).phase,'SAFE_STOP');});
test('dispatch id cannot be reused after completion',()=>{let s=model.step(route(),{type:'DISPATCH',id:'d1'}); s=model.step(s,{type:'SEGMENT_RESULT',id:'d1',confirmed:true}); assert.equal(model.step(s,{type:'DISPATCH',id:'d1'}).phase,'SAFE_STOP');});
test('stop invalidates active dispatch and late result cannot revive it',()=>{let s=model.step(route(),{type:'DISPATCH',id:'d1'}); s=model.step(s,{type:'STOP'}); assert.equal(s.active,null); assert.equal(model.step(s,{type:'SEGMENT_RESULT',id:'d1',confirmed:true}).phase,'SAFE_STOP');});
test('route cannot finish while a dispatch remains active',()=>{const s=model.step(route(),{type:'DISPATCH',id:'d1'}); assert.equal(model.step(s,{type:'ROUTE_FINISHED',exit_verified:true}).phase,'SAFE_STOP');});
test('unverified result is never success',()=>{let s=model.step(route(),{type:'ROUTE_FINISHED',exit_verified:true}); assert.equal(model.step(s,{type:'RESULT',outcome:'extracted',evidence_verified:false}).phase,'SAFE_STOP');});
test('fault latches stop',()=>{let s=model.step(route(),{type:'FAULT'}); assert.equal(model.step(s,{type:'ADVANCE',from:'IDENTIFY',verified:true}).phase,'SAFE_STOP');});
for(const s of [null,{}, {phase:'ROUTE',active:'d',used:[],reason:null,outcome:null}]) test('invalid state fails closed '+JSON.stringify(s),()=>assert.equal(model.step(s,{type:'STOP'}).phase,'SAFE_STOP'));
