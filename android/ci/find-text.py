# uiautomator-এর XML-এ লেখা খুঁজে মাঝখানের স্থানাঙ্ক ছাপে
import re, sys, xml.etree.ElementTree as ET
pat = re.compile(sys.argv[1], re.I)
try:
    root = ET.parse(sys.argv[2]).getroot()
except Exception:
    sys.exit(0)
for n in root.iter('node'):
    for t in (n.get('text') or '', n.get('content-desc') or ''):
        if t and pat.search(t.strip()):
            a, b, c, d = map(int, re.findall(r'\d+', n.get('bounds')))
            if c > a and d > b:
                print((a + c) // 2, (b + d) // 2)
                sys.exit(0)
