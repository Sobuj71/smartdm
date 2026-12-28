// বিরতি দিলে yt-dlp সত্যিই থামে কিনা, আর "আবার ডাউনলোড" ভিডিওতে কাজ করে কিনা (Windows-এ আসল yt-dlp.exe)
const path=require('path'),fs=require('fs'),os=require('os'),http=require('http'),{execSync}=require('child_process');
const {DownloadManager}=require('../../src/engine.js');
let slow=true, sent=0, open=0, full=0;
const SIZE=20*1024*1024;
const srv=http.createServer((q,res)=>{
  const r=/bytes=(\d+)-/.exec(q.headers.range||''); const s=r?+r[1]:0;
  const h={'content-type':'video/mp4','content-length':SIZE-s,'accept-ranges':'bytes'}; if(r)h['content-range']=`bytes ${s}-${SIZE-1}/${SIZE}`;
  res.writeHead(r?206:200,h); if(q.method==='HEAD')return res.end();
  if(!slow){full+=SIZE-s; sent+=SIZE-s; return res.end(Buffer.alloc(SIZE-s,1));}
  open++; let left=SIZE-s; const t=setInterval(()=>{const n=Math.min(left,32*1024); if(n<=0){clearInterval(t);return res.end();} left-=n; sent+=n; res.write(Buffer.alloc(n,1));},100);
  res.on('close',()=>{clearInterval(t);open--;});
});
const sleep=(ms)=>new Promise(r=>setTimeout(r,ms));
const wait=async(f,ms=90000)=>{const t=Date.now();while(!f()&&Date.now()-t<ms)await sleep(100);};
const procs=()=>process.platform==='win32'?(execSync('tasklist').toString().match(/^yt-dlp\.exe/gmi)||[]).length:-1;
(async()=>{
  await new Promise(r=>srv.listen(0,'127.0.0.1',r)); const url='http://127.0.0.1:'+srv.address().port+'/clip.mp4';
  const d=fs.mkdtempSync(path.join(os.tmpdir(),'sdv-'));
  const m=new DownloadManager({dataDir:d+'/data',defaultDir:d+'/dl',ytdlpPath:process.env.YTDLP||'yt-dlp'});
  const v=await m.add({url,video:true});
  await wait(()=>sent>512*1024); console.log('downloading: sent='+sent,'open='+open,'yt-dlp processes='+procs(),'status='+m.items.get(v.id).status);
  m.pause(v.id); await sleep(4000); const a=sent; await sleep(5000);
  console.log('6 video PAUSE: status='+m.items.get(v.id).status,'bytes still served in 5s after pause='+(sent-a),'open connections='+open,'yt-dlp processes='+procs());
  if(process.platform==='win32'){try{execSync('taskkill /F /IM yt-dlp.exe',{stdio:'ignore'});}catch(e){}}
  await sleep(2000); slow=false; m.resume(v.id); await wait(()=>['done','error'].includes(m.items.get(v.id).status));
  console.log('   resumed: status='+m.items.get(v.id).status,m.items.get(v.id).error||'');
  const before=sent; m.redownload(v.id); await sleep(500); await wait(()=>['done','error'].includes(m.items.get(v.id).status));
  console.log('7 video REDOWNLOAD: status='+m.items.get(v.id).status,'bytes fetched again='+(sent-before),'(file size '+SIZE+')');
  m.shutdown(); process.exit(0);
})();
