#!/usr/bin/env bash
# Mac আর Linux-এর ইনস্টলারের ভেতরে যে ইঞ্জিনগুলো যায় (bin/): yt-dlp, ffmpeg, aria2c
set -euo pipefail
mkdir -p bin
Y=https://github.com/yt-dlp/yt-dlp/releases/latest/download
if [[ "$(uname)" == Darwin ]]; then
  curl -fL -o bin/yt-dlp "$Y/yt-dlp_macos"
  # ffmpeg: ffmpeg-static (এই রানারের প্রসেসরের জন্য)
  npm install --no-save ffmpeg-static@5.2.0
  cp node_modules/ffmpeg-static/ffmpeg bin/ffmpeg
  if [[ ! -x bin/aria2c ]]; then
    # aria2: Homebrew থেকে, সাথে তার লাইব্রেরি
    brew install aria2 dylibbundler
    cp "$(brew --prefix aria2)/bin/aria2c" bin/aria2c
    chmod u+w bin/aria2c
    dylibbundler -of -cd -b -x bin/aria2c -d bin/aria2-lib -p @executable_path/aria2-lib/
    for f in bin/aria2-lib/* bin/aria2c; do codesign --force --sign - "$f"; done
    cp "$(brew --prefix aria2)/COPYING" bin/aria2-COPYING.txt
  fi
else
  curl -fL -o bin/yt-dlp "$Y/yt-dlp_linux"
  curl -fL -o ffmpeg.tar.xz https://github.com/yt-dlp/FFmpeg-Builds/releases/latest/download/ffmpeg-master-latest-linux64-gpl.tar.xz
  mkdir -p ff && tar -xf ffmpeg.tar.xz -C ff
  cp "$(find ff -type f -name ffmpeg | head -1)" bin/ffmpeg
  # aria2: Ubuntu-র প্যাকেজ থেকে, সিস্টেমের মূল লাইব্রেরি বাদে বাকিগুলো সাথে
  sudo apt-get update -qq && sudo apt-get install -y -qq aria2
  cp "$(command -v aria2c)" bin/aria2c.bin
  mkdir -p bin/aria2-lib
  ldd bin/aria2c.bin | awk '/=> \//{print $3}' | grep -vE '/(libc|libm|libdl|librt|libpthread|libgcc_s|libstdc\+\+|libresolv)\.so' | while read -r lib; do cp -L "$lib" bin/aria2-lib/; done
  printf '%s\n' '#!/bin/sh' 'd=$(dirname "$(readlink -f "$0")")' 'LD_LIBRARY_PATH="$d/aria2-lib" exec "$d/aria2c.bin" "$@"' > bin/aria2c
  cp /usr/share/doc/aria2/copyright bin/aria2-COPYING.txt
fi
chmod +x bin/yt-dlp bin/ffmpeg bin/aria2c
bin/yt-dlp --version
bin/ffmpeg -version | head -1
bin/aria2c --version | head -1
