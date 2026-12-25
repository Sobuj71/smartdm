#!/usr/bin/env python3
"""ইমুলেটর পরীক্ষার ছোট সার্ভার: একটা ZIP, ওয়েব-সিড টরেন্ট আর চলতে থাকা HLS স্ট্রিম (বাইরের কোনো সাইট লাগে না)।"""
import hashlib, io, os, re, subprocess, sys, tempfile, time, zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8099
HOST = "http://10.0.2.2:%d" % PORT
DATA = os.urandom(1024 * 1024)


def bencode(v):
    if isinstance(v, int):
        return b"i%de" % v
    if isinstance(v, str):
        v = v.encode()
    if isinstance(v, bytes):
        return b"%d:%s" % (len(v), v)
    if isinstance(v, list):
        return b"l" + b"".join(bencode(x) for x in v) + b"e"
    return b"d" + b"".join(bencode(k) + bencode(v[k]) for k in sorted(v)) + b"e"


PIECE = 32768
TORRENT = bencode({"info": {"name": "movie.bin", "length": len(DATA), "piece length": PIECE,
                            "pieces": b"".join(hashlib.sha1(DATA[i:i + PIECE]).digest() for i in range(0, len(DATA), PIECE))},
                   "url-list": [HOST + "/seed.bin"]})

buf = io.BytesIO()
with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("docs/readme.txt", "আমার সোনার বাংলা\n" * 2000)
    z.writestr("photos/data.bin", os.urandom(200000))
ZIP = buf.getvalue()

# ৬০টা ২ সেকেন্ডের টুকরা বানিয়ে, সময় অনুযায়ী জানালা সরিয়ে "লাইভ" দেখানো
SEGS = tempfile.mkdtemp()
subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc=size=320x240:rate=25", "-f", "lavfi", "-i", "sine=frequency=440",
                "-t", "120", "-c:v", "libx264", "-preset", "ultrafast", "-g", "50", "-pix_fmt", "yuv420p", "-c:a", "aac",
                "-f", "segment", "-segment_time", "2", "-segment_format", "mpegts", os.path.join(SEGS, "s%d.ts")], check=True)
START = time.time()


class H(BaseHTTPRequestHandler):
    def send(self, body, ctype):
        m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or "")
        a, b = 0, len(body) - 1
        if m:
            a = int(m.group(1))
            if m.group(2):
                b = min(int(m.group(2)), b)
        self.send_response(206 if m else 200)
        self.send_header("Content-Type", ctype)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(b - a + 1))
        if m:
            self.send_header("Content-Range", "bytes %d-%d/%d" % (a, b, len(body)))
        self.end_headers()
        try:
            self.wfile.write(body[a:b + 1])
        except (BrokenPipeError, ConnectionResetError):
            pass

    def do_GET(self):
        p = self.path.split("?")[0]
        if p == "/ready":
            return self.send(b"ok", "text/plain")
        if p == "/t.torrent":
            return self.send(TORRENT, "application/x-bittorrent")
        if p == "/seed.bin":
            return self.send(DATA, "application/octet-stream")
        if p == "/a.zip":
            return self.send(ZIP, "application/zip")
        if p == "/live.m3u8":
            n = int((time.time() - START) / 2) % 50
            lines = ["#EXTM3U", "#EXT-X-VERSION:3", "#EXT-X-TARGETDURATION:2", "#EXT-X-MEDIA-SEQUENCE:%d" % n]
            for i in range(n, n + 4):
                lines += ["#EXTINF:2.0,", "s%d.ts" % i]
            return self.send(("\n".join(lines) + "\n").encode(), "application/vnd.apple.mpegurl")
        m = re.match(r"/s(\d+)\.ts$", p)
        if m and os.path.exists(os.path.join(SEGS, "s%s.ts" % m.group(1))):
            with open(os.path.join(SEGS, "s%s.ts" % m.group(1)), "rb") as f:
                return self.send(f.read(), "video/mp2t")
        self.send_error(404)


ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
