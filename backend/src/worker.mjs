import { page, pageScript, pageStyle } from './page.mjs';
import { audioRoute,cleanupSessions,audioMarkup,audioScript } from './audio.mjs';

const tokenPattern = /^[A-Za-z0-9_-]{43}$/;
const headers = {
  'Cache-Control':'no-store', 'Referrer-Policy':'no-referrer',
  'X-Content-Type-Options':'nosniff',
  'Content-Security-Policy':"default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; media-src blob:; base-uri 'none'; frame-ancestors 'none'; form-action 'none'"
};
const json = (value, status=200) => new Response(JSON.stringify(value), {status, headers:{...headers,'Content-Type':'application/json'}});
async function hash(token) {
  const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(token));
  return [...new Uint8Array(bytes)].map(b=>b.toString(16).padStart(2,'0')).join('');
}
async function body(request) {
  if (Number(request.headers.get('Content-Length') || 0) > 2048) throw new Error('body');
  // Read with a strict cap even when a client omits Content-Length.
  const reader=request.body?.getReader(); if (!reader) throw new Error('body');
  const chunks=[]; let size=0;
  try { while(true) {const {done,value}=await reader.read(); if(done) break; size+=value.length; if(size>2048) {await reader.cancel(); throw new Error('body');} chunks.push(value);} }
  finally {reader.releaseLock();}
  const buffer=new Uint8Array(size); let offset=0; for(const chunk of chunks){buffer.set(chunk,offset);offset+=chunk.length;}
  const value=JSON.parse(new TextDecoder().decode(buffer));
  if(!value || Array.isArray(value) || typeof value!=='object') throw new Error('body');
  return value;
}
function validPoint(p, now) {
  return p && Number.isFinite(p.latitude) && p.latitude>=-90 && p.latitude<=90 &&
    Number.isFinite(p.longitude) && p.longitude>=-180 && p.longitude<=180 &&
    Number.isFinite(p.accuracyMeters) && p.accuracyMeters>=0 && p.accuracyMeters<=100000 &&
    Number.isSafeInteger(p.timestampEpochMs) && p.timestampEpochMs<=now+60000 && p.timestampEpochMs>=now-900000;
}
async function authenticate(request, env, column) {
  const token=request.headers.get('Authorization')?.replace(/^Bearer /,'');
  if(!tokenPattern.test(token || '')) return null;
  const hashed=await hash(token);
  const session=await env.DB.prepare(`SELECT * FROM sessions WHERE ${column} = ?`).bind(hashed).first();
  if(session)return session;
  if(column==='reader_hash' && await env.DB.prepare('SELECT reader_hash FROM revoked_readers WHERE reader_hash = ?').bind(hashed).first())return {expires_at:0};
  return null;
}
export async function handle(request, env, now=Date.now()) {
  const url=new URL(request.url), path=url.pathname;
  const audio=await audioRoute(request,env,now,authenticate,json,headers);
  if(audio)return audio;
  if(request.method==='GET' && path==='/health') return json({ok:true});
  if(request.method==='GET' && ['/track','/'].includes(path)) return new Response(page.replace('</main>',audioMarkup+'</main>'),{headers:{...headers,'Content-Type':'text/html; charset=utf-8'}});
  if(request.method==='GET' && path==='/tracking.js') return new Response(pageScript+audioScript,{headers:{...headers,'Content-Type':'text/javascript; charset=utf-8'}});
  if(request.method==='GET' && path==='/tracking.css') return new Response(pageStyle,{headers:{...headers,'Content-Type':'text/css; charset=utf-8'}});
  if(path==='/v1/sessions' && request.method==='POST') {
    const ip=request.headers.get('CF-Connecting-IP') || 'local';
    if(!(await env.CREATE_LIMIT.limit({key:ip})).success) return json({error:'rate_limited'},429);
    const data=await body(request);
    if(!tokenPattern.test(data.readerToken || '') || !tokenPattern.test(data.writerToken || '') || data.readerToken===data.writerToken) return json({error:'invalid_tokens'},400);
    const reader=await hash(data.readerToken), writer=await hash(data.writerToken);
    const revoked=await env.DB.prepare('SELECT reader_hash FROM revoked_readers WHERE reader_hash = ?').bind(reader).first();
    if(revoked)return json({error:'expired'},410);
    const existing=await env.DB.prepare('SELECT * FROM sessions WHERE reader_hash = ?').bind(reader).first();
    if(existing) {
      if(existing.writer_hash!==writer) return json({error:'conflict'},409);
      if(existing.expires_at<=now) return json({error:'expired'},410);
      return json({state:existing.state, expiresAt:existing.expires_at});
    }
    if(!Number.isSafeInteger(data.expiresAt) || data.expiresAt<=now || data.expiresAt>now+21600000) return json({error:'invalid_expiry'},400);
    const result=await env.DB.prepare('INSERT OR IGNORE INTO sessions(reader_hash,writer_hash,expires_at,updated_at) SELECT ?,?,?,? WHERE NOT EXISTS (SELECT 1 FROM revoked_readers WHERE reader_hash = ?)').bind(reader,writer,data.expiresAt,now,reader).run();
    if(result.meta.changes!==1) {
      const raced=await env.DB.prepare('SELECT * FROM sessions WHERE reader_hash = ?').bind(reader).first();
      if(raced && raced.writer_hash===writer) return json({state:raced.state,expiresAt:raced.expires_at});
      if(await env.DB.prepare('SELECT reader_hash FROM revoked_readers WHERE reader_hash = ?').bind(reader).first())return json({error:'expired'},410);
      return json({error:'conflict'},409);
    }
    return json({state:'active',expiresAt:data.expiresAt},201);
  }
  const write=path==='/v1/session';
  const read=path==='/v1/view' || path==='/v1/ack';
  if(!write && !read) return json({error:'not_found'},404);
  if(!((path==='/v1/view' && request.method==='GET') || (path==='/v1/ack' && request.method==='POST') || (write && request.method==='PUT'))) return json({error:'method'},405);
  const session=await authenticate(request,env,write?'writer_hash':'reader_hash');
  if(!session) return json({error:'unauthorized'},401);
  if(session.expires_at<=now) return json({error:'expired'},410);
  if(read && !(await env.READ_LIMIT.limit({key:session.reader_hash})).success) return json({error:'rate_limited'},429);
  if(path==='/v1/view') return json({state:session.state, expiresAt:session.expires_at, updatedAt:session.updated_at,
    acknowledgedAt:session.acknowledged_at, point:session.point?JSON.parse(session.point):null});
  if(path==='/v1/ack') {
    await env.DB.prepare('UPDATE sessions SET acknowledged_at = COALESCE(acknowledged_at, ?) WHERE reader_hash = ?').bind(now,session.reader_hash).run();
    return json({acknowledged:true});
  }
  const data=await body(request);
  if(!['active','safe','stopped'].includes(data.state)) return json({error:'invalid_state'},400);
  if(session.state!=='active') return json({state:session.state}); // cannot reopen an ended session
  if(data.state!=='active') {
    await env.DB.prepare("UPDATE sessions SET state = ?, point = NULL, updated_at = ? WHERE writer_hash = ? AND state = 'active'").bind(data.state,now,session.writer_hash).run();
    const ended=await env.DB.prepare('SELECT * FROM sessions WHERE writer_hash = ?').bind(session.writer_hash).first();
    return json({state:ended.state});
  }
  if(!Number.isSafeInteger(data.sequence) || data.sequence<=0 || !validPoint(data.point,now)) return json({error:'invalid_point'},400);
  const point={latitude:data.point.latitude,longitude:data.point.longitude,accuracyMeters:data.point.accuracyMeters,timestampEpochMs:data.point.timestampEpochMs};
  await env.DB.prepare("UPDATE sessions SET sequence = ?, point = ?, updated_at = ? WHERE writer_hash = ? AND state = 'active' AND sequence < ? AND expires_at > ?")
    .bind(data.sequence,JSON.stringify(point),now,session.writer_hash,data.sequence,now).run();
  return json({state:'active'});
}
export default {
  async fetch(request,env) {
    try {return await handle(request,env);} catch(error) {return json({error:error instanceof SyntaxError || error.message==='body' ? 'invalid_body':'server_error'},error instanceof SyntaxError || error.message==='body'?400:503);}
  },
  async scheduled(_event,env) {await cleanupSessions(env,Date.now());}
};
