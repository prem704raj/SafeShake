import http from 'node:http';
import { mkdirSync } from 'node:fs';
import { Readable } from 'node:stream';
import { fileURLToPath } from 'node:url';
import worker from './src/worker.mjs';
import { database,limiter } from './local-db.mjs';
import { audioBucket } from './local-audio.mjs';
mkdirSync(new URL('./.data/',import.meta.url),{recursive:true});
const env={DB:database(fileURLToPath(new URL('./.data/sessions.sqlite',import.meta.url))),CREATE_LIMIT:limiter(10),READ_LIMIT:limiter(120),AUDIO:audioBucket(fileURLToPath(new URL('./.data/audio/',import.meta.url)))};
const server=http.createServer(async(req,res)=>{
 try{const request=new Request('http://localhost:8787'+req.url,{method:req.method,headers:req.headers,...(['GET','HEAD'].includes(req.method)?{}:{body:Readable.toWeb(req),duplex:'half'})});const response=await worker.fetch(request,env);res.writeHead(response.status,Object.fromEntries(response.headers));res.end(Buffer.from(await response.arrayBuffer()));}
 catch{res.writeHead(503);res.end('Unavailable');}
});
server.listen(8787,'127.0.0.1',()=>process.stdout.write('SafeShake local backend: http://localhost:8787\n'));
setInterval(()=>worker.scheduled({},env),900000).unref();
