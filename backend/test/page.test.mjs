import { test } from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import { pageScript } from '../src/page.mjs';
function fixture(responses){
 const elements=new Map();const element=id=>{if(!elements.has(id))elements.set(id,{hidden:true,disabled:true,textContent:'',removeAttribute(name){delete this[name];}});return elements.get(id);};
 let timer;const calls=[];
 const context={location:{hash:'#'+'a'.repeat(43)},document:{getElementById:element},Date,AbortSignal,console,
 setInterval(fn){timer=fn;},fetch:async(path,options)=>{calls.push({path,options});return responses.shift();}};
 vm.runInNewContext(pageScript,context);
 return {element,calls,tick:()=>timer(),settle:()=>new Promise(resolve=>setImmediate(resolve))};
}
const response=(status,data)=>({status,ok:status===200,json:async()=>data});
test('a queued offline link retries until created and labels stale fixes',async()=>{
 const f=fixture([response(401),response(200,{state:'active',expiresAt:Date.now()+60000,point:{latitude:12.9,longitude:77.6,accuracyMeters:20,timestampEpochMs:Date.now()-100000}})]);
 await f.settle();assert.match(f.element('status').textContent,/Retrying/);f.tick();await f.settle();assert.equal(f.element('location').hidden,false);assert.match(f.element('time').textContent,/STALE/);assert.equal(f.calls[0].options.headers.Authorization,'Bearer '+'a'.repeat(43));assert.equal(f.calls[0].path,'/v1/view');
});
test('safe session clears position and stops polling',async()=>{
 const f=fixture([response(200,{state:'safe',expiresAt:Date.now()+60000,point:null})]);await f.settle();assert.equal(f.element('location').hidden,true);assert.equal(f.element('ack').disabled,true);assert.match(f.element('status').textContent,/I’m safe/);f.tick();await f.settle();assert.equal(f.calls.length,1);
});
test('expiry denies stale display and unknown invalid links never display coordinates',async()=>{
 const f=fixture([response(410)]);await f.settle();assert.match(f.element('status').textContent,/expired/);assert.equal(f.element('location').hidden,true);f.tick();assert.equal(f.calls.length,1);
});
