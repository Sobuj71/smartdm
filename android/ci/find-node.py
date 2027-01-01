"""uiautomator dump থেকে text বা content-desc মেলা প্রথম জিনিসের মাঝখান ছাপে: find-node.py ui.xml <regex>"""
import re
import sys
import xml.etree.ElementTree as ET

for n in ET.parse(sys.argv[1]).iter("node"):
    if re.search(sys.argv[2], n.get("text", "")) or re.search(sys.argv[2], n.get("content-desc", "")):
        a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
        if c > a and d > b:
            print((a + c) // 2, (b + d) // 2)
            break
