import subprocess, time, json, urllib.request, shutil, os, sys
def run(name, extra, dht_dir=None):
    shutil.rmtree("out", ignore_errors=True)
    p = subprocess.Popen(["node", "-e", "const t=require('./src/torrent');process.stdout.write(JSON.stringify(t.args({url:'u.torrent',dir:'out',dataDir:'"+(dht_dir or "d_"+name)+"'})))"], stdout=subprocess.PIPE)
    base = [a for a in json.loads(p.communicate()[0]) if not a.startswith(("--bt-max-peers", "--bt-request-peer-speed-limit", "--max-overall-upload-limit", "--summary-interval")) and a not in ("--", "u.torrent")]
    os.makedirs(dht_dir or "d_" + name, exist_ok=True)
    entry = subprocess.run(["node", "-e", "require('./src/dht').findEntryPoint().then(e=>{process.stdout.write(e||'');process.exit()})"], capture_output=True, text=True).stdout
    proc = subprocess.Popen(["aria2c"] + base + extra + ["--dht-entry-point=" + entry, "--enable-rpc", "--rpc-listen-port=6999", "--quiet=true", "u.torrent"])
    def rpc(m, *a):
        return json.load(urllib.request.urlopen("http://127.0.0.1:6999/jsonrpc", json.dumps({"id": 1, "method": "aria2." + m, "params": list(a)}).encode(), timeout=20))["result"]
    print("LOAD", name, "entry", entry)
    for i in range(9):
        time.sleep(10)
        try:
            d = rpc("tellActive")
            if not d: print(name, "finished"); break
            d = d[0]
            tcp = subprocess.run("ss -tanp | grep aria2c | wc -l", shell=True, capture_output=True, text=True).stdout.strip()
            print("LOAD %s %ds conns=%s tcp=%s seeds=%s down=%dKB/s up=%dKB/s done=%dMB uploaded=%dMB" % (name, (i+1)*10, d["connections"], tcp, d.get("numSeeders"), int(d["downloadSpeed"])//1024, int(d["uploadSpeed"])//1024, int(d["completedLength"])//1048576, int(d["uploadLength"])//1048576))
        except Exception as e: print("LOAD err", e)
    proc.terminate(); proc.wait()
V = {"released": ["--bt-max-peers=128", "--bt-request-peer-speed-limit=10M"],
     "upcap": ["--bt-max-peers=128", "--bt-request-peer-speed-limit=10M", "--max-overall-upload-limit=100K"],
     "peers55": ["--bt-max-peers=55", "--bt-request-peer-speed-limit=10M", "--max-overall-upload-limit=100K"],
     "low": ["--bt-max-peers=55", "--bt-request-peer-speed-limit=500K", "--max-overall-upload-limit=100K"]}
run(sys.argv[1], V[sys.argv[1]])
