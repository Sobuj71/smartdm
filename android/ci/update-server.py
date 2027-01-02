# অ্যাপের ভেতরের আপডেট পরীক্ষার ছোট সার্ভার। mode ফাইলে "fail" থাকলে APK-র বদলে 500 দেয়।
import http.server, os, sys, time
apk, mode = sys.argv[1], sys.argv[2]

class H(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        if 'check' in self.path:
            body = b'{"ok":true,"version":"1.0.1-new"}'
            self.send_response(200); self.send_header('Content-Length', str(len(body))); self.end_headers(); self.wfile.write(body); return
        if open(mode).read().strip() == 'fail':
            self.send_error(500); return
        size = os.path.getsize(apk)
        self.send_response(200); self.send_header('Content-Length', str(size)); self.end_headers()
        with open(apk, 'rb') as f:
            while True:
                b = f.read(262144)
                if not b: break
                self.wfile.write(b); time.sleep(min(0.25, 20 * 262144 / size))   # অগ্রগতি দেখা যায় এমন গতি

http.server.ThreadingHTTPServer(('0.0.0.0', 8765), H).serve_forever()
