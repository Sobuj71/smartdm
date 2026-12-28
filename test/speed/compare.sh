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
# বাড়ির লাইনের মতো: (মোট, প্রতি কানেকশন) MB/s
node test/speed/line.js 8801 4 0 & node test/speed/line.js 8802 4 0.6 & node test/speed/line.js 8803 25 0 & sleep 2
for round in 1 2; do
  for cfg in "8801 1 4MBps-line" "8801 5 4MBps-line" "8801 50 4MBps-line" "8802 50 4MBps-line-0.6-per-conn" "8803 500 25MBps-line"; do
    set -- $cfg; u="http://127.0.0.1:$1/f.bin?size=$2"
    cur "$u" "$3 $2MB curl(1 conn) #$round"
    one "$OLD" "$u" "$3 $2MB BEFORE #$round"
    one "$NEW" "$u" "$3 $2MB NOW #$round"
  done
done
base=https://cdimage.debian.org/debian-cd/current/amd64
iso=$(curl -sL $base/iso-cd/ | grep -o 'debian-[0-9.]*-amd64-netinst.iso' | head -1)
SMALL=https://github.com/yt-dlp/yt-dlp/releases/download/2025.09.05/yt-dlp.exe
for round in 1 2; do
  one "$OLD" "$base/iso-cd/$iso" "internet large BEFORE #$round"; one "$NEW" "$base/iso-cd/$iso" "internet large NOW #$round"
  one "$OLD" "$SMALL" "internet small BEFORE #$round"; one "$NEW" "$SMALL" "internet small NOW #$round"
done
export BENCH_VIDEO=1
HLS=https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8
one "$NEW" "$HLS" "warm-up video"
for round in 1 2; do one "$OLD" "$HLS" "video HLS BEFORE #$round"; one "$NEW" "$HLS" "video HLS NOW #$round"; done
unset BENCH_VIDEO
# পেছনে টরেন্ট চলার অবস্থা (বড় Debian DVD টরেন্ট)
dvd=$(curl -sL $base/bt-dvd/ | grep -o 'debian-[0-9.]*-amd64-DVD-1.iso.torrent' | head -1)
export BENCH_TORRENT="$base/bt-dvd/$dvd"
one "$NEW" "$base/iso-cd/$iso" "internet large NOW, torrent running"
for cfg in "8803 500 25MBps-line"; do set -- $cfg; one "$NEW" "http://127.0.0.1:$1/f.bin?size=$2" "$3 $2MB NOW, torrent running"; done
unset BENCH_TORRENT
taskkill //F //IM node.exe >/dev/null 2>&1 || true
