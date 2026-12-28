#!/usr/bin/env bash
# পুরনো (main) আর নতুন কোডের গতি, ব্রাউজার-সদৃশ curl-এর পাশে
NEW="$PWD"; OLD="$PWD/../old"
git fetch -q --depth=1 origin main && git worktree add -q "$OLD" FETCH_HEAD
EL="$NEW/node_modules/electron/dist/electron.exe"
node test/speed/server.js 8765 & SRV=$!; sleep 2
LOCAL=http://127.0.0.1:8765/f.bin
base=https://cdimage.debian.org/debian-cd/current/amd64/iso-cd
NET=$base/$(curl -sL $base/ | grep -o 'debian-[0-9.]*-amd64-netinst.iso' | head -1)
SMALL=https://github.com/yt-dlp/yt-dlp/releases/download/2025.09.05/yt-dlp.exe
one() { export BENCH_REPO="$2" BENCH_URL="$3" BENCH_LABEL="$4" BENCH_SEGS="${5:-8}"; if [ "$1" = electron ]; then timeout 400 "$EL" test/speed/run.js 2>&1 | grep RESULT; else timeout 400 node test/speed/run.js 2>&1 | grep RESULT; fi; }
cur() { curl -sL -o bench.tmp -w "%{size_download} %{time_total} %{http_code}" "$1" | awk -v l="$2" '{printf "RESULT %s: %.0f MB in %.1fs = %.1f MB/s (HTTP %s)\n", l, $1/1048576, $2, $1/1048576/$2, $3}'; rm -f bench.tmp; }
for round in 1 2; do
  cur "$LOCAL" "local curl #$round"
  one node "$OLD" "$LOCAL" "local node OLD 8 #$round"
  one node "$NEW" "$LOCAL" "local node NEW 8 #$round"
  one electron "$OLD" "$LOCAL" "local APP(electron) OLD 8 #$round"
  one electron "$NEW" "$LOCAL" "local APP(electron) NEW 8 #$round"
  one electron "$OLD" "$LOCAL" "local APP(electron) OLD 1 #$round" 1
  one electron "$NEW" "$LOCAL" "local APP(electron) NEW 1 #$round" 1
done
for round in 1 2; do
  cur "$NET" "internet curl #$round"
  one electron "$OLD" "$NET" "internet APP(electron) OLD 8 #$round"
  one electron "$NEW" "$NET" "internet APP(electron) NEW 8 #$round"
  cur "$SMALL" "small file curl #$round"
  one electron "$OLD" "$SMALL" "small file APP OLD #$round"
  one electron "$NEW" "$SMALL" "small file APP NEW #$round"
done
kill $SRV
node test/speed/prealloc.js
powershell -ExecutionPolicy Bypass -File test/speed/nonadmin.ps1
