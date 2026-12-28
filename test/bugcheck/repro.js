const path=require('path'),fs=require('fs'),os=require('os'),http=require('http'),crypto=require('crypto');
const R=process.argv[2];
const {DownloadManager}=require(path.join(R,'src/engine.js'));
const data=crypto.randomBytes(4*1024*1024);
const sha=(b)=>crypto.createHash('sha1').update(b).digest('hex').slice(0,10);
const hits={};
const srv=http.createServer((q,res)=>{
  const u=q.url.split('?')[0]; hits[u]=(hits[u]||0)+1;
  const range=/bytes=(\d+)-(\d*)/.exec(q.headers.range||'');
  if(u==='/norange'){ // no resume; first transfer drops halfway
    res.writeHead(200,{'content-length':data.length});
    if(hits[u]===2){res.write(data.subarray(0,data.length/2),()=>setTimeout(()=>res.destroy(),300));return;}
    return res.end(data);
  }
  if(u==='/norange-pause'){res.writeHead(200,{'content-length':data.length});
    if(hits[u]===2){res.write(data.subarray(0,data.length/2));return;} return res.end(data);}
  if(u==='/a/file.bin'||u==='/b/file.bin'){const b=u[1]==='a'?Buffer.alloc(3e6,'A'):Buffer.alloc(2e6,'B');
    const s=range?+range[1]:0,e=range&&range[2]?+range[2]:b.length-1;
    res.writeHead(range?206:200,{'content-length':e-s+1,'content-range':`bytes ${s}-${e}/${b.length}`,'accept-ranges':'bytes'});return res.end(b.subarray(s,e+1));}
  if(u==='/redir'){res.writeHead(302,{location:'/signed?t='+srv.token});return res.end();}
  if(u==='/signed'){ if(!q.url.endsWith('t='+srv.token)){res.writeHead(403);return res.end();}
    const s=+range[1],e=range[2]?+range[2]:data.length-1;
    res.writeHead(206,{'content-length':e-s+1,'content-range':`bytes ${s}-${e}/${data.length}`});
    if(srv.slow){res.write(data.subarray(s,s+Math.floor((e-s+1)/3)));return;} return res.end(data.subarray(s,e+1));}
  res.writeHead(404);res.end();
});
const wait=(f,ms=15000)=>new Promise(r=>{const t0=Date.now();const i=setInterval(()=>{if(f()||Date.now()-t0>ms){clearInterval(i);r();}},50)});
(async()=>{
  await new Promise(r=>srv.listen(0,'127.0.0.1',r));const B='http://127.0.0.1:'+srv.address().port;
  const mk=()=>{const d=fs.mkdtempSync(path.join(os.tmpdir(),'sd-'));const m=new DownloadManager({dataDir:d+'/data',defaultDir:d+'/dl'});m.settings.retryDelay=100;return [m,d+'/dl'];};
  const report=(m,dir,id,label,want)=>{const it=m.items.get(id);const f=path.join(dir,it.filename);const b=fs.existsSync(f)?fs.readFileSync(f):null;console.log(label,'status='+it.status,'size='+(b&&b.length),want?'intact='+(!!b&&sha(b)===sha(want)):'',it.error||'');};
  let [m,dir]=mk(); let v=await m.add({url:B+'/norange'}); await wait(()=>['done','error','waiting'].includes(m.items.get(v.id).status)); report(m,dir,v.id,'1 no-resume server, drop mid-way:',data); m.shutdown();
  [m,dir]=mk(); v=await m.add({url:B+'/norange-pause'}); await wait(()=>m.items.get(v.id).segments&&m.items.get(v.id).segments[0].downloaded>1e6); m.pause(v.id); await new Promise(r=>setTimeout(r,200)); m.resume(v.id); await wait(()=>['done','error','waiting'].includes(m.items.get(v.id).status)); report(m,dir,v.id,'2 no-resume server, pause+resume:',data); m.shutdown();
  [m,dir]=mk(); fs.mkdirSync(dir,{recursive:true}); fs.writeFileSync(dir+'/file.bin','MY OLD FILE'); v=await m.add({url:B+'/a/file.bin',filename:'file.bin'}); await wait(()=>m.items.get(v.id).status!=='downloading'&&m.items.get(v.id).status!=='queued'); console.log('3 existing file, same name: name='+m.items.get(v.id).filename,'files=',fs.readdirSync(dir),'oldKept=',fs.readFileSync(dir+'/file.bin','utf8').startsWith('MY OLD')); m.shutdown();
  [m,dir]=mk(); const a=await m.add({url:B+'/a/file.bin',filename:'file.bin'}), b=await m.add({url:B+'/b/file.bin',filename:'file.bin'}); await wait(()=>[a,b].every(x=>['done','error','waiting'].includes(m.items.get(x.id).status))); console.log('4 two downloads same name:',[a,b].map(x=>m.items.get(x.id).status+' '+(m.items.get(x.id).error||'')+' '+m.items.get(x.id).filename),fs.readdirSync(dir)); m.shutdown();
  [m,dir]=mk(); srv.token=1; srv.slow=true; v=await m.add({url:B+'/redir'}); await wait(()=>(m.items.get(v.id).segments||[]).some(s=>s.downloaded>0)); m.pause(v.id); await new Promise(r=>setTimeout(r,200)); srv.token=2; srv.slow=false; m.resume(v.id); await wait(()=>['done','error','waiting'].includes(m.items.get(v.id).status),40000); report(m,dir,v.id,'5 expired signed redirect, resume:',data); m.shutdown();
  process.exit(0);
})();
