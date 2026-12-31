#!/usr/bin/env python3
"""ইমুলেটর পরীক্ষার ছোট সার্ভার: একটা ZIP, ওয়েব-সিড টরেন্ট আর চলতে থাকা HLS স্ট্রিম (বাইরের কোনো সাইট লাগে না)।"""
import hashlib, io, os, re, socket, subprocess, sys, tempfile, threading, time, zipfile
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

# দুই ভাষার অডিও আর ইংরেজি সাবটাইটেলওয়ালা ভিডিও (HLS), ট্র্যাক বাছাই পরীক্ষার জন্য
def vod(prefix, args):
    subprocess.run(["ffmpeg", "-loglevel", "error"] + args + ["-t", "6", "-f", "hls", "-hls_time", "2", "-hls_playlist_type", "vod",
                    "-hls_segment_filename", os.path.join(SEGS, prefix + "%d.ts"), os.path.join(SEGS, prefix + ".m3u8")], check=True)


vod("v_", ["-f", "lavfi", "-i", "testsrc=size=320x240:rate=25", "-c:v", "libx264", "-preset", "ultrafast", "-g", "50", "-pix_fmt", "yuv420p"])
vod("aen_", ["-f", "lavfi", "-i", "sine=frequency=300", "-c:a", "aac"])
vod("ahi_", ["-f", "lavfi", "-i", "sine=frequency=900", "-c:a", "aac"])
open(os.path.join(SEGS, "sub.vtt"), "w").write("WEBVTT\n\n00:00:00.000 --> 00:00:05.000\nhello\n")
open(os.path.join(SEGS, "sub_en.m3u8"), "w").write("#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXT-X-PLAYLIST-TYPE:VOD\n#EXTINF:6,\nsub.vtt\n#EXT-X-ENDLIST\n")
open(os.path.join(SEGS, "master.m3u8"), "w").write("""#EXTM3U
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="English",LANGUAGE="en",DEFAULT=YES,URI="aen_.m3u8"
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a",NAME="Hindi",LANGUAGE="hi",DEFAULT=NO,URI="ahi_.m3u8"
#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="s",NAME="English",LANGUAGE="en",URI="sub_en.m3u8"
#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=320x240,CODECS="avc1.42c00d,mp4a.40.2",AUDIO="a",SUBTITLES="s"
v_.m3u8
""")


# মাঝের একটা টুকরা প্রথম ১৫ বার 503 দেয়: অ্যাপ যেন টুকরা বাদ দিয়ে ছোট ভিডিও না রাখে
open(os.path.join(SEGS, "flaky.m3u8"), "w").write("#EXTM3U\n#EXT-X-TARGETDURATION:2\n#EXT-X-PLAYLIST-TYPE:VOD\n"
                                                + "".join("#EXTINF:2.0,\nf%d.ts\n" % i for i in range(10)) + "#EXT-X-ENDLIST\n")
FLAKY = {"left": 15}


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
        if p == "/big.bin" or p == "/big2.bin":
            return self.send(DATA * 4, "application/octet-stream")
        if p == "/flaky.m3u8":
            with open(os.path.join(SEGS, "flaky.m3u8"), "rb") as fh:
                return self.send(fh.read(), "application/vnd.apple.mpegurl")
        m = re.match(r"/f(\d)\.ts$", p)
        if m:
            if m.group(1) == "4" and FLAKY["left"] > 0:
                FLAKY["left"] -= 1
                return self.send_error(503)
            with open(os.path.join(SEGS, "s%s.ts" % m.group(1)), "rb") as fh:
                return self.send(fh.read(), "video/mp2t")
        name = p[1:]
        if re.match(r"(master|v_|aen_|ahi_|sub_en|sub)[\w]*\.(m3u8|ts|vtt)$", name) and os.path.exists(os.path.join(SEGS, name)):
            with open(os.path.join(SEGS, name), "rb") as f:
                return self.send(f.read(), "text/vtt" if name.endswith(".vtt") else "video/mp2t" if name.endswith(".ts") else "application/vnd.apple.mpegurl")
        m = re.match(r"/s(\d+)\.ts$", p)
        if m and os.path.exists(os.path.join(SEGS, "s%s.ts" % m.group(1))):
            with open(os.path.join(SEGS, "s%s.ts" % m.group(1)), "rb") as f:
                return self.send(f.read(), "video/mp2t")
        self.send_error(404)


# ছোট্ট FTP সার্ভার (passive), ইমুলেটর থেকে ftp://10.0.2.2:8021/big.bin
def ftp_client(c):
    f = c.makefile("rb")
    say = lambda t: c.sendall((t + "\r\n").encode())
    data, rest, pasv = DATA * 4, 0, None
    say("220 hi")
    for raw in f:
        cmd, _, arg = raw.decode().strip().partition(" ")
        print("FTP", cmd, arg, flush=True)
        if cmd == "USER": say("331 pass")
        elif cmd == "PASS": say("230 ok")
        elif cmd == "TYPE": say("200 ok")
        elif cmd == "CWD": say("250 ok")
        elif cmd == "PWD": say('257 "/"')
        elif cmd == "SIZE": say("213 %d" % len(data))
        elif cmd == "MDTM": say("213 20260101000000")
        elif cmd == "REST": rest = int(arg); say("350 ok")
        elif cmd == "PASV":
            pasv = socket.socket(); pasv.bind(("0.0.0.0", 0)); pasv.listen(1); port = pasv.getsockname()[1]
            say("227 ok (10,0,2,2,%d,%d)" % (port >> 8, port & 255))
        elif cmd == "RETR":
            say("150 ok")
            d, _ = pasv.accept()
            try: d.sendall(data[rest:]); say("226 done")
            except OSError: pass
            d.close(); rest = 0
        elif cmd == "QUIT": say("221 bye"); break
        else: say("502 no")
    c.close()


def ftp_serve():
    s = socket.socket(); s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); s.bind(("0.0.0.0", 8021)); s.listen(20)
    while True:
        c, _ = s.accept()
        threading.Thread(target=ftp_client, args=(c,), daemon=True).start()


threading.Thread(target=ftp_serve, daemon=True).start()
ThreadingHTTPServer(("0.0.0.0", PORT), H).serve_forever()
