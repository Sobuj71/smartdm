# ইমুলেটরের গ্যালারির জন্য কয়েকটা রঙিন ছবি (কোনো বাড়তি লাইব্রেরি ছাড়া)
import os, struct, sys, zlib
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
colors = [(34, 211, 238), (59, 130, 246), (34, 197, 94), (245, 158, 11), (240, 82, 82), (155, 107, 255)]
for n, (r, g, b) in enumerate(colors):
    w = h = 320
    rows = b''.join(b'\x00' + b''.join(bytes(((r * (h - y) + 20 * y) // h, (g * (w - x) + 40 * x) // w, b)) for x in range(w)) for y in range(h))
    chunk = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    with open(os.path.join(out, 'photo_%d.png' % (n + 1)), 'wb') as f:
        f.write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(rows)) + chunk(b'IEND', b''))
