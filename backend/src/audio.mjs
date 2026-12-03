const clipPattern=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
export const audioMarkup = '<section><h2>Shared emergency audio</h2><p>Audio appears only if the sender enabled backup. Access expires with this SOS link, including after the sender marks safe. Downloaded copies cannot be recalled.</p><button id="load-audio">Load shared audio</button><p id="audio-status" role="status"></p><div id="clips"></div></section>';
export const audioScript = `
const audioUrls=new Set();
let audioGeneration=0;const validAudioToken=/^[A-Za-z0-9_-]{43}$/.test(token);
function clearAudio(){audioGeneration++;document.querySelectorAll('#clips audio').forEach(a=>a.pause());el('clips').replaceChildren();audioUrls.forEach(u=>URL.revokeObjectURL(u));audioUrls.clear();}
el('load-audio').disabled=!validAudioToken;
el('load-audio').onclick=async()=>{
 if(!validAudioToken)return;clearAudio();const generation=audioGeneration;el('load-audio').disabled=true;
 try{
  if(deadline && Date.now()>=deadline)throw Error('expired');
  const response=await fetch('/v1/recordings',{headers:{Authorization:'Bearer '+token},cache:'no-store',signal:AbortSignal.timeout(10000)});
  if(response.status===410)deadline=Date.now();if(!response.ok)throw Error('unavailable');const data=await response.json();if(generation!==audioGeneration)return;if(data.expiresAt)deadline=deadline?Math.min(deadline,data.expiresAt):data.expiresAt;if(deadline && Date.now()>=deadline)throw Error('expired');
  el('audio-status').textContent=data.clips.length?'Choose a clip to listen.':'No shared clips yet. Reload after the sender connects and saves audio.';
  for(const clip of data.clips){
   const container=document.createElement('div'),label=document.createElement('p'),button=document.createElement('button');
   label.textContent=new Date(clip.createdAt).toLocaleString()+' — '+Math.round(clip.durationMs/1000)+' seconds';
   button.textContent='Load this clip';button.onclick=async()=>{
    button.disabled=true;
    try{if(generation!==audioGeneration || (deadline && Date.now()>=deadline))throw Error('expired');const r=await fetch('/v1/audio/'+clip.id,{headers:{Authorization:'Bearer '+token},cache:'no-store',signal:AbortSignal.timeout(10000)});if(r.status===410){deadline=Date.now();clearAudio();}if(!r.ok)throw Error();const blob=await r.blob();if(generation!==audioGeneration || (deadline && Date.now()>=deadline))throw Error();const url=URL.createObjectURL(blob);audioUrls.add(url);const player=document.createElement('audio');player.controls=true;player.src=url;container.append(player);button.remove();}
    catch{button.textContent='Clip unavailable — reload or check connection';button.disabled=false;}
   };
   container.append(label,button);el('clips').append(container);
  }
 }catch{el('audio-status').textContent='Audio unavailable, expired, or backup is not configured. Check with the sender.';}
 finally{if(generation===audioGeneration)el('load-audio').disabled=!validAudioToken || (!!deadline && Date.now()>=deadline);}
};
setInterval(()=>{if(deadline && Date.now()>=deadline){clearAudio();el('load-audio').disabled=true;el('audio-status').textContent='Audio access expired.';}},1000);
`;
async function binary(request){
 if(Number(request.headers.get('Content-Length') || 0)>1048576) return null;
 const reader=request.body?.getReader();if(!reader)return null;
 const chunks=[];let size=0;
 try{while(true){const {done,value}=await reader.read();if(done)break;size+=value.length;if(size>1048576){await reader.cancel();return null;}chunks.push(value);}}finally{reader.releaseLock();}
 const bytes=new Uint8Array(size);let offset=0;for(const chunk of chunks){bytes.set(chunk,offset);offset+=chunk.length;}return bytes;
}
export async function audioRoute(request,env,now,authenticate,json,headers){
 const path=new URL(request.url).pathname;
 const id=path.startsWith('/v1/audio/')?path.slice('/v1/audio/'.length):null;
 if(path!=='/v1/recordings' && id===null)return null;
 if(id!==null && !clipPattern.test(id))return json({error:'invalid_id'},400);
 const writer=request.method==='PUT' || request.method==='DELETE';
 if((path==='/v1/recordings' && request.method!=='GET') || (id!==null && !['GET','PUT','DELETE'].includes(request.method)))return json({error:'method'},405);
 const session=await authenticate(request,env,writer?'writer_hash':'reader_hash');
 if(!session)return json({error:'unauthorized'},401);
 if(session.expires_at<=now)return json({error:'expired'},410);
 if(!env.AUDIO)return json({error:'backup_unconfigured'},503);
 if(!(await env.READ_LIMIT.limit({key:session.reader_hash})).success)return json({error:'rate_limited'},429);
 if(path==='/v1/recordings'){
  const rows=await env.DB.prepare('SELECT id,duration_ms,created_at,bytes FROM recordings WHERE reader_hash = ? AND deleted = 0 AND ready = 1 ORDER BY created_at').bind(session.reader_hash).all();
  return json({expiresAt:session.expires_at,clips:rows.results.map(row=>({id:row.id,durationMs:row.duration_ms,createdAt:row.created_at,bytes:row.bytes}))});
 }
 const key=session.reader_hash+'/'+id;
 let existing=await env.DB.prepare('SELECT * FROM recordings WHERE reader_hash = ? AND id = ?').bind(session.reader_hash,id).first();
 if(request.method==='GET'){
  if(!existing || existing.deleted || !existing.ready)return json({error:'not_found'},404);
  const object=await env.AUDIO.get(key);if(!object)return json({error:'unavailable'},503);
  return new Response(object.body,{headers:{...headers,'Content-Type':'audio/mp4','Content-Disposition':`attachment; filename="safeshake-${id}.m4a"`}});
 }
 if(request.method==='DELETE'){
  await env.DB.prepare('INSERT OR IGNORE INTO recordings(reader_hash,id,object_key,duration_ms,created_at,bytes,deleted) SELECT ?,?,?,0,?,0,1 WHERE (SELECT COUNT(*) FROM recordings WHERE reader_hash = ?) < 30').bind(session.reader_hash,id,key,now,session.reader_hash).run();
  await env.DB.prepare('UPDATE recordings SET deleted = 1, ready = 0 WHERE reader_hash = ? AND id = ?').bind(session.reader_hash,id).run();
  await env.AUDIO.delete(key);return json({deleted:true});
 }
 if(existing?.deleted)return json({error:'deleted'},409);
 if(request.headers.get('Content-Type')!=='audio/mp4')return json({error:'content_type'},415);
 const duration=Number(request.headers.get('X-Clip-Duration-Ms'));
 const created=Number(request.headers.get('X-Clip-Created-At'));
 if(!request.headers.has('X-Clip-Duration-Ms') || !Number.isSafeInteger(duration) || duration<0 || duration>65000)return json({error:'duration'},400);
 if(!request.headers.has('X-Clip-Created-At') || !Number.isSafeInteger(created) || created>now+60000 || created<now-21600000)return json({error:'capture_time'},400);
 const bytes=await binary(request);if(!bytes)return json({error:'too_large'},413);
 if(bytes.length<12 || new TextDecoder().decode(bytes.slice(4,8))!=='ftyp')return json({error:'invalid_mp4'},422);
 await env.DB.prepare('INSERT OR IGNORE INTO recordings(reader_hash,id,object_key,duration_ms,created_at,bytes) SELECT ?,?,?,?,?,? WHERE (SELECT COUNT(*) FROM recordings WHERE reader_hash = ?) < 30')
  .bind(session.reader_hash,id,key,duration,created,bytes.length,session.reader_hash).run();
 existing=await env.DB.prepare('SELECT * FROM recordings WHERE reader_hash = ? AND id = ?').bind(session.reader_hash,id).first();
 if(!existing)return json({error:'quota'},409);
 if(existing.deleted || existing.bytes!==bytes.length || existing.duration_ms!==duration || existing.created_at!==created)return json({error:'conflict'},409);
 if(existing.ready)return json({uploaded:true});
 await env.AUDIO.put(key,bytes,{httpMetadata:{contentType:'audio/mp4'}});
 const current=await env.DB.prepare('SELECT deleted FROM recordings WHERE reader_hash = ? AND id = ?').bind(session.reader_hash,id).first();
 if(!current || current.deleted){await env.AUDIO.delete(key);return json({error:'deleted'},409);}
 await env.DB.prepare('UPDATE recordings SET ready = 1 WHERE reader_hash = ? AND id = ? AND deleted = 0').bind(session.reader_hash,id).run();
 return json({uploaded:true});
}
export async function cleanupSessions(env,now){
 const sessions=await env.DB.prepare('SELECT reader_hash FROM sessions WHERE expires_at <= ? LIMIT 100').bind(now).all();
 for(const session of sessions.results){
  const clips=await env.DB.prepare('SELECT object_key FROM recordings WHERE reader_hash = ?').bind(session.reader_hash).all();
  if(clips.results.length){if(!env.AUDIO)throw Error('backup_unconfigured');await env.AUDIO.delete(clips.results.map(row=>row.object_key));}
  await env.DB.prepare('DELETE FROM recordings WHERE reader_hash = ?').bind(session.reader_hash).run();
  await env.DB.prepare('INSERT OR IGNORE INTO revoked_readers(reader_hash) VALUES(?)').bind(session.reader_hash).run();
  await env.DB.prepare('DELETE FROM sessions WHERE reader_hash = ? AND expires_at <= ?').bind(session.reader_hash,now).run();
 }
}
