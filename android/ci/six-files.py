# ইমুলেটরের "six" পরীক্ষার ফাইল বানায়
import os, sys, zipfile
d = sys.argv[1]
os.makedirs(d, exist_ok=True)
with zipfile.ZipFile(d + '/pack.zip', 'w', zipfile.ZIP_DEFLATED) as z:
    z.writestr('a.txt', 'hello')
    z.writestr('sub/b.txt', 'world')
with zipfile.ZipFile(d + '/evil.zip', 'w') as z:
    z.writestr('ok.txt', 'ok')
    z.writestr('../evil.txt', 'evil')
open(d + '/file2.bin', 'wb').write(os.urandom(2000))
open(d + '/file10.bin', 'wb').write(os.urandom(10000))
