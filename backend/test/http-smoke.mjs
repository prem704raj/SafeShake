// Run against Node dev or Wrangler local D1: node test/http-smoke.mjs http://127.0.0.1:8789
import assert from 'node:assert/strict';
import { randomBytes,randomUUID } from 'node:crypto';
const origin=process.argv[2] || 'http://localhost:8787';
const reader=randomBytes(32).toString('base64url'),writer=randomBytes(32).toString('base64url');
const request=(path,method='GET',token=null,data=null)=>fetch(origin+path,{method,headers:token?{Authorization:'Bearer '+token}:{},...(data?{body:JSON.stringify(data)}:{})});
const create={readerToken:reader,writerToken:writer,expiresAt:Date.now()+7200000};
assert.equal((await request('/v1/sessions','POST',null,create)).status,201);
try {
 assert.equal((await request('/v1/sessions','POST',null,create)).status,200);
 const point={latitude:12.9,longitude:77.6,accuracyMeters:20,timestampEpochMs:Date.now()};
 assert.equal((await request('/v1/session','PUT',reader,{state:'stopped'})).status,401);
 assert.equal((await request('/v1/view','GET',writer)).status,401);
 assert.equal((await request('/v1/session','PUT',writer,{state:'active',sequence:1,point})).status,200);
 assert.equal((await(await request('/v1/view','GET',reader)).json()).point.latitude,12.9);
 assert.equal((await request('/v1/ack','POST',reader)).status,200);
 assert.ok((await(await request('/v1/view','GET',reader)).json()).acknowledgedAt>0);
 await request('/v1/session','PUT',writer,{state:'safe'});
 await request('/v1/session','PUT',writer,{state:'active',sequence:2,point});
 const ended=await(await request('/v1/view','GET',reader)).json();
 assert.equal(ended.state,'safe');assert.equal(ended.point,null);
 const html=await request('/track');assert.match(html.headers.get('content-security-policy'),/default-src 'none'/);
 assert.equal((await request('/tracking.js')).status,200);
 const clipId=randomUUID(),createdAt=Date.now(),audio=new Uint8Array([0,0,0,16,102,116,121,112,77,52,65,32,0,0,0,0]);
 const upload=()=>fetch(origin+'/v1/audio/'+clipId,{method:'PUT',headers:{Authorization:'Bearer '+writer,'Content-Type':'audio/mp4','X-Clip-Duration-Ms':'1000','X-Clip-Created-At':createdAt.toString()},body:audio});
 assert.equal((await upload()).status,200);
 assert.equal((await(await request('/v1/recordings','GET',reader)).json()).clips.length,1);
 assert.deepEqual(new Uint8Array(await(await request('/v1/audio/'+clipId,'GET',reader)).arrayBuffer()),audio);
 assert.equal((await request('/v1/audio/'+clipId,'DELETE',writer)).status,200);
 assert.equal((await request('/v1/audio/'+clipId,'GET',reader)).status,404);
 assert.equal((await upload()).status,409);
 process.stdout.write('HTTP smoke passed: session flow, audio upload/download/list, deletion and blocked re-upload.\n');
} finally {await request('/v1/session','PUT',writer,{state:'stopped'});}
