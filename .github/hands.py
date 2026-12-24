"""Hands and eyes for a virtual phone: taps, reads the words on the screen, takes pictures and counts what worked."""
import re, subprocess, sys, time, os, struct
import xml.etree.ElementTree as ET

APP, FIX = "tessera.app", "tessera.fixture"
API = int(float(subprocess.run(["adb", "shell", "getprop", "ro.build.version.sdk"], capture_output=True, text=True).stdout))
bad, good, shots = [], 0, 0
os.makedirs("shots", exist_ok=True)

def adb(*a, wait=60):
    try: return subprocess.run(["adb", *a], capture_output=True, timeout=wait).stdout.decode(errors="replace")
    except subprocess.TimeoutExpired: return ""
def sh(c, wait=60): return adb("shell", c, wait=wait)

def nodes():
    for _ in range(9):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        x = adb("exec-out", "cat", "/sdcard/ui.xml")
        if x.startswith("<?xml"):
            out = []
            for n in ET.fromstring(x).iter("node"):
                b = list(map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]"))))
                t = (n.get("text") or "", n.get("content-desc") or "")
                if any(t) and b[2] > b[0] and b[3] > b[1]: out.append((*t, b, n.get("package")))
            # The virtual phone's own parts can hang while it is still busy. A person would press Wait, and after a while Close. If one of our apps hangs, it stays on the screen and fails the step.
            hung = next((n[0] for n in out if "isn't responding" in n[0]), None); hangs = globals().setdefault("hangs", []); way = "Wait" if len(hangs) % 3 < 2 else "Close app"; at = next((n[2] for n in out if n[0] == way), None)
            if hung and at and "Tessera" not in hung and "Guardian" not in hung: hangs.append(hung); print("note   ", hung, "->", way, flush=True); sh(f"input tap {(at[0] + at[2]) // 2} {(at[1] + at[3]) // 2}"); time.sleep(8); continue
            return out
        time.sleep(1)
    return []
def words(): return " | ".join(f"{t} {d}".strip() for t, d, _, _ in nodes())
def find(what, exact=False):
    hits = [n for n in nodes() if any((v == what) if exact else (what.lower() in v.lower()) for v in n[:2])]
    return hits[-1] if exact and hits else (min(hits, key=lambda n: len(n[0] or n[1])) if hits else None)
def see(what, secs=12, exact=False):
    end = time.time() + secs
    while True:
        n = find(what, exact)
        if n: return n
        if time.time() > end: return None
        time.sleep(.6)
def swipe(up=True): sh("input swipe 540 1750 540 750 350" if up else "input swipe 540 800 540 2000 200"); time.sleep(.7)
def scroll_to(what, times=9, exact=False):
    for _ in range(times):
        n = find(what, exact)
        if n and n[2][3] < 2060: return n
        swipe()
    return find(what, exact)
def top():
    for _ in range(4): sh("input swipe 540 700 540 2100 120")
    time.sleep(.6)
def tap(what, secs=12, exact=False, scroll=False):
    n = scroll_to(what, exact=exact) if scroll else see(what, secs, exact)
    if not n: raise AssertionError(f"“{what}” is not on the screen: {words()[:600]}")
    l, t, r, b = n[2]; sh(f"input tap {(l + r) // 2} {(t + b) // 2}"); time.sleep(.9)
def need(what, secs=12, exact=False):
    if not see(what, secs, exact): raise AssertionError(f"“{what}” is not on the screen: {words()[:600]}")
def shot(name):
    global shots
    with open(f"shots/{shots:02d}-{name}.png", "wb") as f: subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)
    shots += 1
def back(): sh("input keyevent 4"); time.sleep(.9)
def home(): sh("input keyevent 3"); time.sleep(1)
def start(): sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(1.5)
def fresh(): sh(f"am force-stop {APP}"); start()
def grant(p, on=True, pkg=FIX): sh(f"pm {'grant' if on else 'revoke'} {pkg} android.permission.{p}")
def checked(): return adb("logcat", "-d", "-s", "tessera:I")
def background():
    """Asks Android to run the 15-minute check now, and waits until it has."""
    home(); time.sleep(1); n = checked().count("checked apps="); sh(f"cmd jobscheduler run -f {APP} 1")
    for _ in range(40):
        if checked().count("checked apps=") > n: time.sleep(1.5); return
        time.sleep(1)
    raise AssertionError("The background check never ran")
def notices(): return sh("dumpsys notification --noredact")
def step(name, body):
    global good
    t = time.time()
    try: body(); good += 1; print(f"ok      {name} ({time.time() - t:.0f} s)", flush=True)
    except Exception as e:
        bad.append(name); print(f"FAILED  {name}: {type(e).__name__}: {str(e)[:4000]}", flush=True)
        try: shot("failed-" + re.sub(r"\W+", "-", name.lower())[:40])
        except Exception: pass
