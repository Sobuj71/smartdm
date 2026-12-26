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
# ২) libtorrent (তুলনার জন্য ভালো ক্লায়েন্ট)
ses = lt.session({"listen_interfaces": "0.0.0.0:6890", "dht_bootstrap_nodes": "router.bittorrent.com:6881,dht.transmissionbt.com:6881,router.utorrent.com:6881,dht.libtorrent.org:25401"})
h = ses.add_torrent({"ti": ti, "save_path": "lt_out"})
for i in range(6):
    time.sleep(10); s = h.status()
    print("LIBTORRENT %ds peers=%d seeds=%d known=%d rate=%dKB/s done=%dMB dht=%d" % ((i+1)*10, s.num_peers, s.num_seeds, s.list_peers, s.download_rate//1024, s.total_done//1048576, ses.status().dht_nodes))
ses.remove_torrent(h); del ses; shutil.rmtree("lt_out", ignore_errors=True)
# ৩) aria2, RPC দিয়ে অবস্থা
def aria(name, extra):
    proc = subprocess.Popen(["aria2c", "--dir=out", "--seed-time=0", "--enable-rpc", "--rpc-listen-port=6999", "--console-log-level=warn", "--summary-interval=0", "--quiet=true",
        "--file-allocation=none", "--enable-dht=true", "--dht-file-path=" + os.path.abspath(name + ".dat")] + extra + [sys.argv[1]])
    def rpc(m, *a):
        return json.load(urllib.request.urlopen("http://127.0.0.1:6999/jsonrpc", json.dumps({"id": 1, "method": "aria2." + m, "params": list(a)}).encode(), timeout=10))["result"]
    for i in range(6):
        time.sleep(10)
        try:
            d = rpc("tellActive")[0]; ps = rpc("getPeers", d["gid"])
            print("ARIA2 %s %ds conns=%s seeders=%s peers=%d rate=%dKB/s done=%dMB" % (name, (i+1)*10, d["connections"], d.get("numSeeders"), len(ps), int(d["downloadSpeed"])//1024, int(d["completedLength"])//1048576))
        except Exception as e: print("ARIA2 err", e)
    proc.terminate(); proc.wait(); shutil.rmtree("out", ignore_errors=True)
    if os.path.exists(name + ".dat"): print("dht file bytes", os.path.getsize(name + ".dat"))
aria("as-now", [])
aria("fixed", ["--dht-entry-point=router.bittorrent.com:6881", "--bt-max-peers=150", "--bt-request-peer-speed-limit=20M"])
