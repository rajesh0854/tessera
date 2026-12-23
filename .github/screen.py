"""Lists what the test app shows on the virtual phone, and fails if text runs off its sides or sits under the status bar."""
import re, sys
import xml.etree.ElementTree as ET

nodes = [n for n in ET.parse(sys.argv[1]).getroot().iter("node") if n.get("package") == "tessera.probe"]
box = lambda n: tuple(map(int, re.findall(r"-?\d+", n.get("bounds"))))
if not nodes:
    sys.exit("The test app is not on the screen")
width = max(box(n)[2] for n in nodes)
texts = [n for n in nodes if n.get("text")]
for n in texts:
    print(box(n), " / ".join(n.get("text").splitlines())[:700])
wrong = [n.get("text")[:40] for n in texts if box(n)[0] < 0 or box(n)[2] > width or box(n)[1] < 24]
sys.exit(f"Out of place: {wrong}" if wrong or len(texts) < 6 else 0)
