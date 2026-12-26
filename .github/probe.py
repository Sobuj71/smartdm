import sys, time, os, socket, subprocess, json, urllib.parse, urllib.request, shutil
import libtorrent as lt
ti = lt.torrent_info(sys.argv[1]); ih = bytes.fromhex(str(ti.info_hash()))
# ১) ট্র্যাকার কতজন পিয়ার দেয়
q = "info_hash=%s&peer_id=-SD0001-123456789012&port=6881&uploaded=0&downloaded=0&left=%d&compact=1&numwant=200&event=started" % (urllib.parse.quote(ih), ti.total_size())
r = urllib.request.urlopen("https://torrent.ubuntu.com/announce?" + q, timeout=30).read()
t = lt.bdecode(r); p = t.get(b"peers", b""); p6 = t.get(b"peers6", b"")
peers = [(socket.inet_ntoa(p[i:i+4]), int.from_bytes(p[i+4:i+6], "big")) for i in range(0, len(p), 6)] if isinstance(p, bytes) else p
print("TRACKER seeds=%s leechers=%s peers4=%d peers6=%d" % (t.get(b"complete"), t.get(b"incomplete"), len(peers), len(p6)//18))
ok = 0
for h, port in peers[:40]:
    try:
        s = socket.create_connection((h, port), 4); s.sendall(b"\x13BitTorrent protocol" + bytes(8) + ih + b"-SD0001-123456789012"); s.settimeout(4)
        ok += s.recv(20)[1:] == b"BitTorrent protocol"; s.close()
    except Exception: pass
print("HANDSHAKE ok=%d of %d" % (ok, min(40, len(peers))))
for ep in ["router.bittorrent.com:6881", "dht.transmissionbt.com:6881", "router.utorrent.com:6881", "dht.libtorrent.org:25401", "dht.aelitis.com:6881"]:
    name = ep.split(":")[0]; log = name + ".log"
    subprocess.run("timeout 40 aria2c --dir=o_%s --seed-time=0 --quiet=true --enable-dht=true --dht-file-path=%s --dht-listen-port=6881-6999 --dht-entry-point=%s --log=%s --log-level=info %s" % (name, os.path.abspath(name + ".dat"), ep, log, sys.argv[1]), shell=True)
    L = open(log, errors="ignore").read().split("\n")
    sent = sum("Message sent: dht" in l for l in L); got = sum("Message received: dht response" in l for l in L); other = sum("Message received: dht" in l for l in L)
    print("ARIA2 entry %s sent=%d responses=%d received=%d datfile=%d" % (ep, sent, got, other, os.path.getsize(name + ".dat") if os.path.exists(name + ".dat") else -1))
    seen = set()
    for l in L:
        if "DHT" in l and ("Exception" in l or "Message" in l or "entry" in l.lower() or "Resolv" in l):
            k = l[28:75]
            if k not in seen and len(seen) < 12: seen.add(k); print("ARIA2 log", l[28:260])
