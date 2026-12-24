"""Uses the finished app on a virtual phone the way a person would, and checks what it says against what was really done.

Every step looks at the words on the screen. A step that fails is printed and the walk goes on, so one run shows everything.
"""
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
    for _ in range(4):
        sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        x = adb("exec-out", "cat", "/sdcard/ui.xml")
        if x.startswith("<?xml"):
            out = []
            for n in ET.fromstring(x).iter("node"):
                b = list(map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]"))))
                t = (n.get("text") or "", n.get("content-desc") or "")
                if any(t) and b[2] > b[0] and b[3] > b[1]: out.append((*t, b, n.get("package")))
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
        bad.append(name); print(f"FAILED  {name}: {type(e).__name__}: {str(e)[:900]}", flush=True)
        try: shot("failed-" + re.sub(r"\W+", "-", name.lower())[:40])
        except Exception: pass

# ---- First run ----
def first_run():
    sh("logcat -c"); start(); need("See what your apps can reach", 25); shot("welcome"); tap("Get started"); need("Everything stays on this phone"); shot("promise")
    tap("Allow my app list"); need("Add data use"); shot("usage"); sh(f"appops set {APP} GET_USAGE_STATS allow")
    tap("Open Android settings"); time.sleep(2.5); shot("android-usage")
    for _ in range(3):
        back()
        if see("Hear about it", 4): break
    need("Hear about it when something changes"); shot("alerts")
    if API >= 33:
        tap("Turn on alerts")
        # A slow virtual phone can lose a tap. A person would press again, and so does this.
        if not see("Allow", 8, True): print("note    Android's question didn't come on the first press", flush=True); [back() for _ in range(2) if not find("Turn on alerts")]; tap("Turn on alerts")
        tap("Allow", exact=True)
    else: tap("Continue")
    time.sleep(.8); shot("scan"); need("your phone today", 60); shot("baseline"); tap("Open Tessera"); need("Last 7 days", 20); shot("today-daylight")
def right_count():
    n = int(re.findall(r"shown=(\d+)", checked())[-1]); tap("Apps", exact=True); need(f"{n} apps", exact=True)
    mine = {l[8:].strip() for l in sh("pm list packages -3").splitlines() if l.startswith("package:")}
    assert mine and n >= len(mine), (n, len(mine)); shot("apps-daylight")

# ---- What an app can use ----
def app_page():
    tap("Search", exact=False); sh("input text fixture"); time.sleep(1)
    tap("Tessera fixture"); need("Can use"); shot("app-daylight")
    w = words()
    for x in ["Location", "All the time, precise", "Camera", "Microphone", "While in use", "Contacts"]: assert x in w, (x, w[:800])
    assert "SMS" in w.split("Asked but not allowed")[-1], w[:900]
def why_sheet(): tap("Camera", exact=True); need("Leave it"); shot("sheet-daylight"); tap("Leave it"); time.sleep(.5)
def kind():
    top(); tap("More options"); tap("Set what kind of app"); need("What is Tessera fixture for?"); shot("kinds"); tap("Torch", scroll=True, exact=True); time.sleep(1.5); need("Worth a look"); need("unusual here"); shot("worth-a-look"); back()

# ---- Changes ----
def alert():
    grant("READ_SMS"); background(); n = notices(); assert "Tessera fixture can use your SMS" in n, re.findall(r"android.title=.*", n)[:12]
    sh("cmd statusbar expand-notifications"); time.sleep(2); shot("alert"); tap("Tessera fixture can use your SMS"); need("Can use", 15); need("SMS"); shot("from-alert")
def nothing_twice():
    background(); before = checked().splitlines()[-1]; assert "new=0" in before, before
def timeline():
    start(); back(); tap("Timeline", exact=True); need("Tessera fixture can use your SMS"); need("Seen "); shot("timeline-daylight")
def update_and_loss():
    grant("READ_SMS", False); background(); start(); tap("Timeline", exact=True); need("Tessera fixture lost SMS")

# ---- Review and fix ----
def review():
    tap("Today", exact=True); top(); tap("Review"); time.sleep(1)
    for _ in range(12):
        if find("Tessera fixture"): break
        tap("Later", exact=True)
    need("Tessera fixture"); shot("review-daylight"); w = words(); b = next(x for x in ["Turn off location", "Turn off microphone", "Turn off contacts", "Turn off"] if x in w); tap(b); need("Android will take you there"); shot("fix"); tap("Open settings"); time.sleep(3); shot("android-app-info")
    # A torch has reason for the camera only, so everything else is switched off, as the person would there.
    for p in ["ACCESS_BACKGROUND_LOCATION", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "RECORD_AUDIO", "READ_CONTACTS"]: grant(p, False)
    for _ in range(3):
        back()
        if see("Done", 6): break
    need("Done"); shot("fixed")
def review_ends():
    for _ in range(14):
        if find("Later", True): tap("Later", exact=True)
        else: break
    if find("Done", True): shot("done"); tap("Done", exact=True)
    need("Last 7 days", 10)

# ---- Data ----
def data():
    if API >= 37: grant("ACCESS_LOCAL_NETWORK")
    sh(f"am start -W -n {FIX}/.DownloadActivity --es id walk --es url http://10.0.2.2:8099/50mb.bin")
    for _ in range(60):
        if "walk" in adb("logcat", "-d", "-s", "fixture:I"): break
        time.sleep(1)
    sh("dumpsys netstats --poll"); time.sleep(1); fresh(); tap("Data", exact=True); need("By app", 25); shot("data-daylight")
    scroll_to("Tessera fixture"); n = scroll_to("Tessera fixture"); assert n, words()[:900]
    m = [float(x) for x in re.findall(r"(\d+(?:\.\d+)?) MB", words())]; assert any(50 <= x <= 56 for x in m), m
    tap("Tessera fixture"); assert scroll_to("received"), words()[:600]; shot("app-data"); back(); top(); tap("30 days"); need("By app", 25); shot("data-month")

# ---- Files, reports ----
def file_check():
    adb("push", "fixture/build/outputs/apk/debug/fixture-debug.apk", "/sdcard/Download/fixture.apk"); sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/fixture.apk")
    fresh(); tap("Check a file before installing", scroll=True); need("Check a file before you install it"); shot("file"); tap("Choose a file"); time.sleep(2.5); shot("picker")
    if not see("fixture.apk", 5): tap("Show roots"); tap("Downloads")
    tap("fixture.apk", 15); need("It would be able to ask for", 20); w = words(); shot("file-result")
    for x in ["Tessera fixture", "Location", "Camera", "Microphone"]: assert x in w, (x, w[:700])
    swipe(); swipe(); need("It doesn’t prove"); back()
def save(kind, name):
    fresh(); tap("Settings"); tap("Save a report", scroll=True); need("You choose where it goes"); shot("report-sheet"); tap(kind, exact=True); time.sleep(2); tap("Save", 15, exact=True) if see("Save", 6, True) else tap("SAVE", exact=True); need("Report saved", 25)
    sh("sleep 1"); f = [x for x in sh("ls /sdcard/Download /sdcard/Documents 2>/dev/null").splitlines() if x.endswith(name)]; assert f, f
    for d in ["Download", "Documents"]: adb("pull", f"/sdcard/{d}/{f[0]}", f"shots/report{name}")
def csv():
    save("Spreadsheet", ".csv"); t = open("shots/report.csv", encoding="utf-8-sig").read().splitlines(); assert t[0].startswith("App,App ID,Worth a look") and any("tessera.fixture" in x for x in t) and len(t) > 10, t[:2]
def pdf():
    save("PDF", ".pdf"); b = open("shots/report.pdf", "rb").read(); assert b[:5] == b"%PDF-" and len(b) > 3000, len(b)

# ---- Rules, settings, widgets ----
def rule():
    fresh(); tap("Settings"); tap("Watch rules", scroll=True); tap("New rule"); need("Tell me when"); shot("new-rule"); tap("microphone"); tap("Save rule"); need("Any app gets contacts"); shot("rules")
    grant("READ_CONTACTS"); background(); n = notices(); assert "any app gets contacts" in n, re.findall(r"android.(?:title|bigText)=.*", n)[:12]
def keep_from_alert():
    grant("ACTIVITY_RECOGNITION"); background(); assert "Tessera fixture can read your activity" in notices(); sh("cmd statusbar expand-notifications"); time.sleep(2)
    if not see("Keep it", 3): tap("Expand", 5) if find("Expand") else swipe(False)
    shot("alert-buttons"); tap("Keep it"); time.sleep(3); sh("cmd statusbar collapse"); assert "Tessera fixture can read your activity" not in re.sub(r"(?s)Historical.*", "", notices().split("mArchive")[0]), "the alert stayed"
    fresh(); tap("Settings"); tap("Trusted apps", scroll=True); need("You chose to keep it"); need("Tessera fixture")
def pages():
    fresh(); tap("High-power access", scroll=True); need("Sees what you type"); shot("power"); back(); tap("Phone settings", scroll=True); need("USB debugging is on"); shot("health"); back(); tap("unused app", scroll=True); shot("unused"); back()
    top(); tap("Settings"); tap("Your week in apps", scroll=True); need("Save a report"); shot("weekly"); back(); tap("How often Tessera checks", scroll=True); shot("checks"); back(); tap("Trusted apps", scroll=True); need("Trusted apps"); shot("trusted")
def looks(name):
    fresh(); tap("Settings"); need("Design"); tap(name, exact=True); time.sleep(1.2); shot(f"settings-{name}"); back(); shot(f"today-{name}")
    n = nodes(); tap("Apps", exact=True); shot(f"apps-{name}"); tap("Tessera fixture", scroll=True); shot(f"app-{name}"); back(); tap("Data", exact=True); need("By app", 20); shot(f"data-{name}"); tap("Timeline", exact=True); shot(f"timeline-{name}"); tap("Today", exact=True); top()
def access_page(name): tap("Camera, ") if find("Camera, ") else tap("Camera"); need("use your camera"); shot(f"access-{name}"); back()
def chart_drag():
    fresh(); b = find("Camera, ")[2]; y = (b[1] + b[3]) // 2; x = b[0] + (b[2] - b[0]) * 0.3
    sh(f"input swipe {int(x)} {y} {int(x) + 60} {y} 600"); need(" of 8"); shot("grid-drag"); tap(" of 8"); need("Can use")
def pin(name):
    """Presses Add beside a widget's name, and answers Android's question."""
    n = scroll_to(name, exact=True); assert n, words()[:500]; y = (n[2][1] + n[2][3]) / 2
    l, t, r, b = min((x for x in nodes() if x[0] == "Add"), key=lambda x: abs((x[2][1] + x[2][3]) / 2 - y))[2]; sh(f"input tap {(l + r) // 2} {(t + b) // 2}"); time.sleep(3); shot("widget-ask")
    ask = next((x for x in ["Add automatically", "Add to home screen", "Add to Home screen", "ADD AUTOMATICALLY"] if find(x, True)), None) or ("Add" if not find("Put one on your home screen") and find("Add", True) else None); assert ask, words()[:500]
    tap(ask, exact=True); time.sleep(2)
def on_home(what):
    home(); time.sleep(1.5)
    for _ in range(4):
        if what in words(): return
        sh("input swipe 900 1000 120 1000 200"); time.sleep(1.5)
    raise AssertionError(f"{what} isn't on the home screen: {words()[:500]}")
def new_widgets():
    for name, says in [("Data today", "used today"), ("Space to free", "You can free up")]:
        fresh(); tap("Settings"); tap("Widgets", scroll=True, exact=True); pin(name); background(); on_home(says); shot("home-" + name.split()[0].lower())
    tap("You can free up"); need("Optimize", 15); need("Photos and videos", 40); home()

# ---- Clean-up ----
def exists(p): return "yes" in sh(f"[ -e '/sdcard/{p}' ] && echo yes")
def optimize():
    r = subprocess.run([sys.executable, ".github/photos.py"], capture_output=True, text=True, timeout=240); print("       ", r.stdout.strip(), r.stderr.strip()[-300:], flush=True); assert "photos ready" in r.stdout
    fresh(); tap("Optimize", scroll=True, exact=True); need("Let Tessera look at your photos"); shot("photos-ask"); tap("Allow photos and videos"); time.sleep(1.5); shot("android-photos")
    b = next((x for x in ["Allow all", "Always allow all", "ALLOW ALL", "Allow", "ALLOW"] if find(x, True)), None); assert b, words()[:500]; tap(b, exact=True)
    need("Extra copies", 60); time.sleep(1); shot("optimize"); w = words(); assert "You could free up" in w, w[:500]
    for name, n in [("Extra copies", "1 file"), ("Similar photos", "1 photo"), ("Blurry photos", "1 photo"), ("Old WhatsApp media", "1 file"), ("Large videos", "1 video"), ("Old screenshots", "1 screenshot")]: assert re.search(rf"{name}[^|]*\|[^|]*\b{n}, |{name}\W+{n}, ", w), (name, n, w[:1200])
    want = int(re.search(r"ready (\d+)", r.stdout)[1]); got = int(re.findall(r"looked files=\d+ bytes=(\d+)", checked())[-1]); two = [os.path.getsize(f"photo-test/{x}") for x in ["IMG_two.jpg", "IMG_two_again.jpg"]]; assert got - want in two, (got, want, two)
def piles():
    tap("Similar photos", exact=True); need("The sharpest one stays"); need("Stays"); time.sleep(1.5); shot("similar"); back(); tap("Large videos", exact=True); need("the largest first"); time.sleep(1.5); shot("large"); back()
def bin():
    top(); need("1 file to the bin" if API >= 30 else "Delete 1 file"); tap("1 file to the bin" if API >= 30 else "Delete 1 file"); time.sleep(2); shot("android-bin")
    if API >= 30:
        b = next((x for x in ["Allow", "ALLOW", "Move to trash", "Move to bin"] if find(x, True)), None); assert b, words()[:500]; tap(b, exact=True); need("moved to the bin", 8)
    else: need("They can’t be brought back"); tap("Delete", exact=True); need("1 file deleted", 8)
    time.sleep(2); assert not exists("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-WA0001.jpg") and exists("DCIM/Camera/IMG_one.jpg"), sh("ls -la /sdcard/DCIM/Camera")
    need("Similar photos", 30); assert not find("Extra copies"), "Still says there are copies"; shot("after-bin")
def no_is_no():
    tap("Blurry photos", exact=True); need("No part of these looks sharp"); tap("Pick all"); time.sleep(.5); shot("picked"); tap("Done, 1 file"); tap("1 file to the bin" if API >= 30 else "Delete 1 file"); time.sleep(2)
    if API >= 30: b = next((x for x in ["Deny", "DENY", "Don’t allow", "Don't allow", "Cancel"] if find(x, True)), None); assert b, words()[:400]; tap(b, exact=True)
    else: tap("Cancel", exact=True)
    time.sleep(2); assert exists("DCIM/Camera/IMG_soft.jpg"), "It was removed although the answer was no"
def clean_settings():
    fresh(); tap("Optimize", scroll=True, exact=True); need("Large videos", 40); tap("Clean-up settings"); need("Choose what Optimize looks for"); shot("clean-settings"); tap("250", scroll=True, exact=True); time.sleep(1); back(); time.sleep(2); assert not find("Large videos"), words()[:600]
    tap("Clean-up settings"); tap("90", scroll=True, exact=True); swipe(); shot("clean-settings-2"); back(); assert scroll_to("90 days"), words()[:600]
def widget():
    fresh(); tap("Settings"); tap("How often Tessera checks", scroll=True); tap("Add a widget"); need("Put one on your home screen"); shot("widgets"); pin("Overview"); time.sleep(2); home(); time.sleep(2); background(); home(); time.sleep(1.5)
    # Android's own home screen puts a new widget on the second page, even when the first has room.
    for _ in range(3):
        if "Tessera. " in words(): break
        sh("input swipe 900 1000 120 1000 200"); time.sleep(1.5)
    assert "Tessera. " in words(), words()[:600] + " || " + "; ".join(l.strip() for l in sh("dumpsys appwidget").splitlines() if "tessera" in l)[:900]; shot("widget-home")
    tap("Tessera. "); need("Checked", 15); need("Settings"); home()
def is_dark(name):
    """A pixel near the bottom edge of the screen, read without any picture library."""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=60).stdout; w, h = struct.unpack("<II", raw[:8]); at = len(raw) - w * h * 4 + ((h - 300) * w + 6) * 4
    assert max(raw[at:at + 3]) < 90, f"{name} is still light: {tuple(raw[at:at + 3])} " + " ".join(l.strip() for l in sh("dumpsys uimode").splitlines() if "ight" in l or "UiMode" in l)[:300]
def night(on): sh(f"su 0 cmd uimode night {on}" if API == 29 else f"cmd uimode night {on}"); time.sleep(2)  # Android 10 only lets root switch it.
def dark(): night("yes"); fresh(); tap("Apps", exact=True); time.sleep(1); shot("dark-apps"); is_dark("The app"); tap("Today", exact=True); shot("dark-today"); tap("Data", exact=True); need("By app", 20); shot("dark-data"); night("no")
def dark_by_hand():
    fresh(); tap("Settings"); tap("Dark", exact=True); time.sleep(1.2); shot("settings-dark"); is_dark("Settings"); tap("System", exact=True)
def big_text():
    sh("settings put system font_scale 1.5"); fresh(); need("Tessera"); shot("big-today"); scroll_to("Phone settings"); shot("big-today-2"); tap("Apps", exact=True); shot("big-apps"); sh("settings put system font_scale 1.0")
def turned():
    sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(1); fresh(); need("Tessera"); shot("sideways"); tap("Apps", exact=True); sh("settings put system user_rotation 0"); time.sleep(2); need("Search"); shot("turned-back")
def wipe():
    fresh(); tap("Settings"); tap("Delete history", scroll=True, exact=True); need("Delete your history?"); shot("wipe"); n = [x for x in nodes() if "Delete history" in x[0]]; l, t, r, b = max(n, key=lambda x: x[2][3])[2]; sh(f"input tap {(l + r) // 2} {(t + b) // 2}"); need("History deleted", 20); back(); tap("Timeline", exact=True); need("Your history starts now"); shot("empty-timeline")
def removed():
    sh(f"pm uninstall {FIX}"); background(); start(); tap("Timeline", exact=True); need("Tessera fixture removed"); shot("removed")
def sunday():
    adb("root"); time.sleep(3); adb("wait-for-device"); sh("settings put global auto_time 0")
    now = int(sh("date +%s")); day = now + 86400
    while time.gmtime(day).tm_wday != 6: day += 86400
    d = time.gmtime(day); sh(f"date -u {time.strftime('%m%d', d)}1130{time.strftime('%Y', d)}.00"); assert "Sun" in sh("date"), sh("date")
    background(); n = notices(); assert "Your week in apps" in n and "app" in n, re.findall(r"android.title=.*", n)[:12]
    sh("cmd notification cancel_all 2>/dev/null; true"); background(); assert notices().count("title=String (Your week in apps)") <= 1
def alerts_refused():
    """Android stops asking after two refusals. The button must still lead to the place where alerts go on."""
    p = f"{APP} android.permission.POST_NOTIFICATIONS"; sh(f"pm revoke {p}; pm set-permission-flags {p} user-set user-fixed"); fresh(); tap("Settings"); tap("Turn on alerts", scroll=True); time.sleep(3); shot("alerts-refused")
    assert any("settings" in (n[3] or "") for n in nodes()), words()[:400]
    sh(f"pm clear-permission-flags {p} user-set user-fixed; pm grant {p}"); home()
def no_crash():
    log = adb("logcat", "-d", "-b", "crash"); ours = [l for l in log.splitlines() if "tessera.app" in l]; assert not ours, ours[:12]
    err = [l for l in checked().splitlines() if " E " in l or "failed" in l]; assert not err, err[:8]

for p in ["ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "ACCESS_BACKGROUND_LOCATION", "CAMERA", "RECORD_AUDIO", "READ_CONTACTS"]: grant(p)
# The phone's own home screen can still be starting, and hang. That is waited out before the app is judged.
time.sleep(12)
for _ in range(6):
    if not find("isn't responding"): break
    print("note    The virtual phone itself wasn't ready", flush=True); tap("Wait", exact=True); time.sleep(12)
step("First run, from welcome to Today", first_run)
step("The number of apps is right", right_count)
step("An app's page shows its real access", app_page)
step("Tapping access explains it", why_sheet)
step("Saying what an app is for finds the unusual access", kind)
step("New access brings an alert that opens the app", alert)
step("Nothing is told twice", nothing_twice)
step("The timeline shows the change", timeline)
step("Losing access is seen too", update_and_loss)
step("Review leads to the fix and notices that it worked", review)
step("Review can be finished", review_ends)
step("Data shows a download of a known size", data)
step("A file is checked before installing", file_check)
step("The spreadsheet is saved", csv)
step("The PDF is saved", pdf)
step("A watch rule comes true", rule)
step("Keep it works from the alert", keep_from_alert)
step("Other pages open", pages)
step("Optimize finds each kind of clutter, and the right amount", optimize)
step("The files of one kind can be seen", piles)
step("An extra copy goes and the original stays", bin)
step("Saying no to Android removes nothing", no_is_no)
step("Clean-up settings change what is found", clean_settings)
step("The two new widgets work on the home screen", new_widgets)
for d in ["Grid", "Mosaic", "Daylight"]:
    step(f"Design: {d}", lambda d=d: looks(d)); step(f"One kind of access in {d}", lambda d=d: access_page(d))
    if d == "Grid": step("Dragging across Grid's chart names an app", chart_drag); step("The widget works on the home screen", widget)
    if d == "Mosaic": step("Dark theme", dark); step("Dark chosen in Settings", dark_by_hand)
step("Large text", big_text)
step("Turning the phone", turned)
step("Removing an app is seen", removed)
step("Deleting history starts over", wipe)
step("The Sunday summary comes", sunday)
if API >= 33: step("Alerts refused for good still lead to Android's settings", alerts_refused)
step("No crash and no failed read", no_crash)
print(f"{good} worked, {len(bad)} failed on API {API}"); print("\n".join(l for l in checked().splitlines() if "checked apps" in l)[-900:]); print("\n".join(l for l in checked().splitlines() if "alerts allowed" in l))
sys.exit(bool(bad))
