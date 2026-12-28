#!/usr/bin/env bash
# টরেন্ট (অ্যাপের একই aria2 সেটিং) আর টুকরো-করা ভিডিও (yt-dlp)
mkdir -p bin t && cd t
curl -sL -o ../bin/yt-dlp.exe https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe
curl -sL -o a.zip https://github.com/aria2/aria2/releases/download/release-1.37.0/aria2-1.37.0-win-64bit-build1.zip && powershell -c "Expand-Archive -Force a.zip aria2x" && cp aria2x/*/aria2c.exe ../bin/ && ls -l ../bin
base=https://cdimage.debian.org/debian-cd/current/amd64
iso=$(curl -sL $base/iso-cd/ | grep -o 'debian-[0-9.]*-amd64-netinst.iso' | head -1)
curl -sL -o x.iso -w "%{size_download} %{time_total}" $base/iso-cd/$iso | awk '{printf "RESULT curl same ISO over HTTPS: %.0f MB in %.1fs = %.1f MB/s\n", $1/1048576, $2, $1/1048576/$2}'; rm -f x.iso
curl -sL -o x.torrent $base/bt-cd/$iso.torrent
node -e "const t=require('../src/torrent');const {spawnSync}=require('child_process');const path=require('path');const a=t.args({url:path.resolve('x.torrent'),dir:path.resolve('tor'),dataDir:process.cwd()});const s=Date.now();const r=spawnSync(path.resolve('../bin/aria2c.exe'),a,{timeout:90000,maxBuffer:5e7,encoding:'utf8'});const l=String(r.stdout).split(/\r?\n/).filter(x=>/^\[#/.test(x));console.log('RESULT torrent exit',r.status,r.error?r.error.message:'','after',(Date.now()-s)/1000,'s');for(let i=4;i<l.length;i+=10)console.log('RESULT torrent',l[i]);console.log('RESULT torrent last',l[l.length-1])"
HLS=https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8
for n in 1 8; do
  s=$(date +%s%3N); ../bin/yt-dlp.exe --no-warnings -q -N $n -f 'b[height<=720]/b' -o "v$n.%(ext)s" "$HLS"; rc=$?; e=$(date +%s%3N)
  echo "RESULT video (HLS 720p) concurrent-fragments=$n rc=$rc: $(du -m v$n.* | cut -f1 | head -1) MB in $(((e - s)/1000)) s"
done
