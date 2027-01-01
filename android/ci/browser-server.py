"""ভেতরের ব্রাউজার পরীক্ষার ছোট সাইট: মিডিয়াসহ লম্বা পাতা, অ্যাপে পাঠানোর চেষ্টা, কুকি-লগইন, পুরো পর্দার বোতাম।"""
import http.server
import sys
import time

HEAD = "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'><body style='font:18px sans-serif;margin:16px'>"
PAGES = {
    "/media": "<h2>Test page</h2><script>setTimeout(function(){fetch('/clip.mp4')},1500)</script>" + "<p>line</p>" * 120,
    "/redirect": "<p>redirecting</p><script>setTimeout(function(){location.href='intent://open#Intent;scheme=nflx;"
                 "S.browser_fallback_url=http%3A%2F%2F10.0.2.2%3A8098%2Ffallback;end'},1500)</script>",
    "/fallback": "<h2>Stayed in SmartDM</h2>",
    "/market": "<h2>Store test</h2><script>setTimeout(function(){location.href='market://details?id=com.netflix.mediaclient'},1500)</script>",
    "/login": "<form method=post action='/login'><input name=u value=a><button style='font-size:28px'>Sign in</button></form><script>setTimeout(function(){document.forms[0].submit()},2000)</script>",
    "/video": "<div id=v style='background:#246;color:#fff;height:200px'>player</div><p><button style='font-size:28px' "
              "onclick=\"document.getElementById('v').requestFullscreen()\">Go fullscreen</button></p>",
}


class H(http.server.BaseHTTPRequestHandler):
    def send(self, code, body, headers=()):
        self.send_response(code)
        for k, v in headers:
            self.send_header(k, v)
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = self.path.split("?")[0]
        if path == "/clip.mp4":
            return self.send(200, b"\0" * 2048, [("Content-Type", "video/mp4")])
        if path == "/home":
            ok = "s=ok" in (self.headers.get("Cookie") or "")
            if ok:
                print("LOGGED IN", flush=True)
            return self.send(200, (HEAD + ("<h2>Welcome, signed in</h2>" if ok else "<h2>Not signed in</h2>")).encode(), [("Content-Type", "text/html")])
        if path in PAGES:
            return self.send(200, (HEAD + PAGES[path].replace("/clip.mp4", "/clip.mp4?%d" % time.time_ns())).encode(), [("Content-Type", "text/html")])
        self.send(404, b"")

    def do_POST(self):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
        self.send(303, b"", [("Location", "/home"), ("Set-Cookie", "s=ok; Path=/")])

    def log_message(self, fmt, *args):
        print(self.command, self.path, flush=True)


http.server.ThreadingHTTPServer(("0.0.0.0", int(sys.argv[1])), H).serve_forever()
