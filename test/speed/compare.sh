#!/usr/bin/env bash
# টরেন্ট যোগের আগের কোড (493f62f) বনাম এখনকার কোড, একই ফাইল
NEW="$PWD"; OLD="$PWD/../before"
git worktree add -q "$OLD" 493f62f
EL="$NEW/node_modules/electron/dist/electron.exe"
mkdir -p bin
curl -sL -o bin/yt-dlp.exe https://github.com/yt-dlp/yt-dlp/releases/latest/download/yt-dlp.exe
curl -sL -o a.zip https://github.com/aria2/aria2/releases/download/release-1.37.0/aria2-1.37.0-win-64bit-build1.zip && powershell -c "Expand-Archive -Force a.zip aria2x" && cp aria2x/*/aria2c.exe bin/
one() { export BENCH_REPO="$1" BENCH_URL="$2" BENCH_LABEL="$3"; timeout 600 "$EL" test/speed/run.js 2>&1 | grep RESULT; }
cur() { curl -sL -o bench.tmp -w "%{size_download} %{time_total}" "$1" | awk -v l="$2" '{printf "RESULT %s: %.0f MB in %.1fs = %.2f MB/s\n", l, $1/1048576, $2, $1/1048576/$2}'; rm -f bench.tmp; }
# ব্যবহারকারীর ছবির ফাইল (নিজের Cloudflare Worker থেকে)
F=https://bdtv-pro-native.sksobuj7171.workers.dev/update/windows/BDTV-Pro-Setup.exe
curl -sI "$F" | tr -d '\r' | grep -iE "^HTTP|content-length|accept-ranges|cf-cache|server:|age:" | sed 's/^/RESULT header /'
curl -s -o /dev/null -D - -r 1000-1999 "$F" | tr -d '\r' | grep -iE "^HTTP|content-range|cf-cache" | sed 's/^/RESULT range /'
for round in 1 2 3; do
  cur "$F" "89MB curl(1 conn) #$round"
  one "$OLD" "$F" "89MB BEFORE 8 conn #$round"
  one "$NEW" "$F" "89MB NOW 8 conn #$round"
  BENCH_SEGS=4 one "$NEW" "$F" "89MB NOW 4 conn #$round"
  BENCH_SEGS=1 one "$NEW" "$F" "89MB NOW 1 conn #$round"
done
base=https://cdimage.debian.org/debian-cd/current/amd64
iso=$(curl -sL $base/iso-cd/ | grep -o 'debian-[0-9.]*-amd64-netinst.iso' | head -1)
SMALL=https://github.com/yt-dlp/yt-dlp/releases/download/2025.09.05/yt-dlp.exe
export BENCH_VIDEO=1
HLS=https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8
one "$NEW" "$HLS" "warm-up video"
for round in 1 2; do one "$OLD" "$HLS" "video HLS BEFORE #$round"; one "$NEW" "$HLS" "video HLS NOW #$round"; done
unset BENCH_VIDEO
# পেছনে টরেন্ট চলার অবস্থা (বড় Debian DVD টরেন্ট)
dvd=$(curl -sL $base/bt-dvd/ | grep -o 'debian-[0-9.]*-amd64-DVD-1.iso.torrent' | head -1)
one "$NEW" "$base/iso-cd/$iso" "internet large NOW, no torrent"
export BENCH_TORRENT="$base/bt-dvd/$dvd"
one "$NEW" "$base/iso-cd/$iso" "internet large NOW, torrent running"
one "$NEW" "$F" "89MB NOW, torrent running"
unset BENCH_TORRENT
