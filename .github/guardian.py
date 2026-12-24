"""Uses Tessera Guardian on one virtual phone the way two people would: one copy is the parent's phone, the other the family's.

Between them runs the real alert service, on the computer that runs the virtual phone. Calls and the battery are the virtual phone's own.
"""
import os, re, signal, subprocess, sys, time, urllib.request
import hands
from hands import *

P, F, BAIT = "tessera.guardian.one", "tessera.guardian.two", "tessera.bait"
code = ""; server = None

def service(on=True):
    global server
    if on:
        server = subprocess.Popen([sys.executable, "server/guardian_server.py"], env={**os.environ, "PORT": "8787", "STATE_DIRECTORY": "/tmp/guardian"}, stdout=open("/tmp/guardian.log", "a"), stderr=subprocess.STDOUT)
        for _ in range(50):
            try: urllib.request.urlopen("http://127.0.0.1:8787/v1/health", timeout=2).close(); return
            except OSError: time.sleep(.2)
        raise AssertionError("The service didn't start")
    server.terminate(); server.wait()
def log(what=""): return [l for l in adb("logcat", "-d", "-s", "guardian:V").splitlines() if what in l]
def show(pkg): sh(f"am start -W -n {pkg}/tessera.guardian.MainActivity"); time.sleep(1.5)
def round(pkg):
    """Asks Android to run the 15-minute round now, with the app in the background, as it would be."""
    sh(f"cmd jobscheduler run -f {pkg} 1"); time.sleep(4)
def notes(pkg):
    """What the app's notifications say, title and text."""
    out = []
    for r in re.split(r"NotificationRecord\(", sh("dumpsys notification --noredact").split("mArchive")[0])[1:]:
        if f"pkg={pkg} " not in r[:400]: continue
        t = re.search(r"android\.title=\w+ \((.*?)\)\n", r); x = re.search(r"android\.text=\w+ \((.*?)\)\n", r); c = re.search(r"channel=(\w+)", r); out.append(f"{c and c[1]}: {t and t[1]} / {x and x[1]}")
    return out
def front(pkg):
    """The app's own first page, from wherever it was left. Its Settings button is at the top."""
    show(pkg)
    for _ in range(4):
        top()
        if find("Settings", True): return
        back()
def told(what, pkg=F, secs=30):
    end = time.time() + secs
    while time.time() < end:
        n = notes(pkg)
        if any(what in x for x in n): return n
        round(pkg)
    raise AssertionError(f"“{what}” never came: {notes(pkg)}")
def keys_shown(): return re.search(r"mInputShown=true|mIsInputViewShown=true", sh("dumpsys input_method")) is not None
def hide_keys():
    if keys_shown(): back()
def type_in(field, text, hide=True):
    tap(field); sh(f"input text '{text.replace(' ', '%s')}'"); time.sleep(1)
    if hide: hide_keys()
def allow_for(title):
    """Presses the Allow that belongs to a title: the nearest one below it."""
    n = scroll_to(title); assert n, words()[:500]
    if n[2][3] > 1700: swipe(); n = find(title)
    l, t, r, b = min((x[2] for x in nodes() if x[0] == "Allow" and x[2][1] > n[2][1]), key=lambda x: x[1]); sh(f"input tap {(l + r) // 2} {(t + b) // 2}"); time.sleep(2)
def must(name, body):
    """What everything after it rests on. Without it the other steps would only fail one by one."""
    n = len(bad); step(name, body)
    if len(bad) > n: service(False); print("Stopped here, because the two copies aren't a pair."); sys.exit(1)
def device(pkg): return re.sub(r"\s+", " ", sh(f"dumpsys package {pkg}"))

hands_step = step
def step(name, body):
    """The same, and after a failure what the two apps wrote down."""
    n = len(bad); hands_step(name, body)
    if len(bad) > n: print("\n".join("        " + l[:240] for l in [x for x in adb("logcat", "-d", "-s", "guardian:V", "AndroidRuntime:E").splitlines() if "guardian" in x][-14:]), flush=True)

# ---- The build for everyone, before there is a service ----
def without_service():
    show("tessera.guardian"); need("Look out for each other", 25); shot("start"); tap("I look out for someone"); type_in("Your name", "Ravi", hide=False); shot("name"); tap("Continue"); need("Who do you look out for?"); need("The alert service isn’t running yet"); shot("empty")
    tap("See an example"); need("Amma wants you to call"); shot("example"); back(); tap("Add a parent"); need("Pay once, keep it"); shot("unlock"); tap("Test build: unlock"); need("Who do you look out for?"); sh("pm uninstall tessera.guardian")

# ---- Two phones become a pair ----
def invite():
    global code
    show(F); tap("I look out for someone", 25); type_in("Your name", "Ravi"); type_in("Your phone number", "9876543210"); tap("Continue"); tap("Add a parent"); tap("Test build: unlock"); tap("Amma", exact=True); type_in("Their phone number", "9123456789"); shot("new-parent"); tap("Make a code"); need("Give Amma this code"); shot("code")
    code = next(d.replace(" ", "") for t, d, _, _ in nodes() if re.fullmatch(r"([0-9A-Z] ){15}[0-9A-Z]", d)); assert len(code) == 16
def wrong_code():
    show(P); need("Look out for each other", 25); tap("My family looks out for me"); type_in("Code", "KQ7F9M2XTR4BWJ8P"); tap("Continue"); need("No invitation has this code"); shot("wrong-code"); tap("Clear", exact=True); assert not find("KQ7F9M2X")
def join():
    type_in("Code", code); shot("join"); tap("Continue"); need("Ravi wants to look out for you", 15); shot("agree"); type_in("Your name", "Amma"); tap("I agree, start", scroll=True); need("Let your phone help"); shot("allow")
def allow():
    if API >= 33: allow_for("Show notices"); tap("Allow", exact=True); time.sleep(1)
    allow_for("Check unknown calls"); shot("allow-calls")
    if find("Guardian one", True): tap("Guardian one", exact=True)
    tap(next(x for x in ["Set as default", "SET AS DEFAULT", "Yes", "Allow"] if find(x, True)), exact=True); time.sleep(1.5); h = sh("dumpsys role"); assert re.search(r"CALL_SCREENING(?:(?!app\.role\.).)*?" + re.escape(P), h, re.S), h[:600]
    sh(f"appops set {P} GET_USAGE_STATS allow; appops set {P} SYSTEM_ALERT_WINDOW allow; dumpsys deviceidle whitelist +{P}"); home(); show(P); top(); need("Your phone is ready"); shot("ready"); tap("Done", scroll=True); need("Call me"); shot("parent")
def both_see_it():
    show(F); need("Heard from", 20); need("100%"); assert not find("Not shared"), words()[:400]
    if API >= 33: need("Alerts are off"); shot("family-alerts-off"); tap("Turn on alerts"); tap("Allow", exact=True); time.sleep(1); assert not find("Alerts are off"), words()[:400]
    shot("family-calm"); n = " ".join(notes(P)); assert "Ravi looks out for you" in n, n; show(P); tap("What was sent", scroll=True); need("You joined", 10); shot("sent"); back()

# ---- Alerts ----
def call_me():
    home(); show(P); top(); tap("Call me. Tells", 10); need("Sent", 15); shot("asked"); home(); n = told("Amma wants you to call"); assert any(x.startswith("callme") for x in n), n; sh("cmd statusbar expand-notifications"); time.sleep(1.5); shot("notice"); sh("cmd statusbar collapse")
    show(F); need("Amma wants you to call"); shot("family-hot"); tap("Heard from"); need("Pressed the button"); shot("one-parent"); time.sleep(3); show(P); need("Ravi has seen it", 25); shot("seen")
def low_battery():
    home(); sh("dumpsys battery unplug; dumpsys battery set level 12")
    try: round(P); told("Amma’s battery is at 12%"); round(P); round(F); assert sum("SENT LOW" in l or "got LOW" in l for l in log("got LOW")) == 1, log("got LOW")
    # A virtual phone that thinks it is unplugged falls asleep with the screen off, and then nothing answers.
    finally: sh("dumpsys battery reset")
def unknown_call(number, title, who):
    home(); before = len(log("call sign=")); adb("emu", "gsm", "call", number); time.sleep(5); l = log("call sign=")[before:]; shot("call-" + who); seen = "Tessera Guardian warning" in sh("dumpsys window windows"); adb("emu", "gsm", "cancel", number); time.sleep(4); gone = "Tessera Guardian warning" not in sh("dumpsys window windows"); assert l, "Android didn't ask about the call"
    n = notes(P); assert any(title in x and "Ravi has been told" in x for x in n), (n, l); assert seen, "No warning on the ringing screen"; assert gone, "The warning stayed after the call"
def foreign_call(): unknown_call("+923001234567", "Call from Pakistan", "foreign"); n = told("Call from Pakistan"); assert any("ends in 567" in x for x in n), n
def known_caller():
    """Android 10 also asks about contacts. There an ordinary number must not count."""
    uri = "content://com.android.contacts"; sh(f"content insert --uri {uri}/raw_contacts --bind account_type:n: --bind account_name:n:"); i = re.findall(r"_id=(\d+)", sh(f"content query --uri {uri}/raw_contacts --projection _id"))[-1]
    sh(f"content insert --uri {uri}/data --bind raw_contact_id:i:{i} --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:+15550100300"); time.sleep(2); home(); before = len(log("call sign=")); adb("emu", "gsm", "call", "+15550100300"); time.sleep(5); adb("emu", "gsm", "cancel", "+15550100300"); time.sleep(1); assert P in sh("dumpsys role")
    if API < 30: assert "counts=true" not in " ".join(log("call sign=")[before:]); return
    assert len(log("call sign=")) == before, "A call from a contact was shown to the app: " + sh("content query --uri content://com.android.contacts/phone_lookup/+15550100300 --projection _id:number")
def file_app():
    adb("push", "bait/build/outputs/apk/debug/bait-debug.apk", "/data/local/tmp/bait.apk"); out = sh("pm install -i com.google.android.packageinstaller /data/local/tmp/bait.apk"); assert "Success" in out, out; home(); round(P); told("Amma installed Quick Help from a file")
def screen_reader():
    sh(f"settings put secure enabled_accessibility_services {BAIT}/{BAIT}.EmptyService; settings put secure accessibility_enabled 1"); time.sleep(2); home(); round(P); n = told("Quick Help can now read Amma’s screen"); sh("settings put secure enabled_accessibility_services ''; settings put secure accessibility_enabled 0"); sh(f"pm uninstall {BAIT}")
def idle(): round(P); time.sleep(2); return int(re.findall(r"idle=(\d+)", log("looked")[-1])[0])
def last_used():
    """A dark phone counts as unused, and a missed call doesn't change that."""
    show(P); assert idle() == 0; home(); sh("input keyevent 223"); time.sleep(75); a = idle(); assert a >= 1, a; adb("emu", "gsm", "call", "+15550100200"); time.sleep(6); adb("emu", "gsm", "cancel", "+15550100200"); time.sleep(8); sh("input keyevent 223"); time.sleep(3); b = idle(); events = re.findall(r'time="[^ ]* ([^"]*)" type=(\w+) package=(\S+)', sh("dumpsys usagestats")); assert b >= a, f"A missed call counted as use: {a} then {b} min {sorted(set(e for e in events if 'STANDBY' not in e[1] and 'NOTIF' not in e[1]))[-45:]}"; sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(4); show(P); time.sleep(1); assert idle() == 0
def quiet_phone():
    """The whole way of the inactivity alert. Nobody can wait 12 hours here, so the limit in the app's own file is set to none."""
    adb("root"); time.sleep(3); adb("wait-for-device"); adb("reverse", "tcp:8787", "tcp:8787"); f = f"/data/data/{P}/files/book"; sh("input keyevent 223"); time.sleep(70); sh(f"am force-stop {P}"); assert "sharing" in sh(f"cat {f}"); adb("pull", f, "/tmp/book"); t = open("/tmp/book", encoding="utf-8").read(); assert "\nsharing\ttrue\t15\ttrue\t12\t" in t, t[:300]; open("/tmp/book", "w", encoding="utf-8").write(t.replace("\nsharing\ttrue\t15\ttrue\t12\t", "\nsharing\ttrue\t15\ttrue\t0\t")); adb("push", "/tmp/book", "/data/local/tmp/book")
    # Written into the same file, so that it still belongs to the app.
    sh(f"cat /data/local/tmp/book > {f}; rm /data/local/tmp/book"); assert "\ttrue\t0\t" in sh(f"cat {f}")
    sh("input keyevent 224; wm dismiss-keyguard"); show(P); sh("input keyevent 223"); time.sleep(3); round(P); sh("input keyevent 224; wm dismiss-keyguard"); show(P); tap("Change the details", scroll=True); tap("12 h", exact=True); shot("details"); told("Amma’s phone hasn’t been used"); round(P); round(F)

# ---- The parent decides ----
def pause():
    front(P); tap("Pause", scroll=True, exact=True); need("Pause for how long?"); shot("pause"); tap("1 hour"); time.sleep(1.5); top(); need("Paused", 10); told("Amma paused sharing"); home(); sh("dumpsys battery unplug; dumpsys battery set level 9"); round(P); round(F); assert not log("got LOW battery=9") and "9%" not in " ".join(notes(F)); sh("dumpsys battery reset"); assert any("Paused" in x for x in notes(P))
    show(F); need("Paused until", 15); shot("family-paused"); show(P); top(); tap("Turn it on now"); time.sleep(3); told("Amma is sharing again")
def offline():
    service(False); show(P); top(); time.sleep(9); tap("Call me. Tells"); need("Not sent yet", 25); shot("not-sent"); n = len(log("got CALL_ME")); service(True); home(); sh(f"cmd jobscheduler run -f {P} 2"); time.sleep(3)
    for _ in range(8):
        if len(log("got CALL_ME")) > n: return
        round(F)
    raise AssertionError("The call for help got lost")

# ---- Widgets, home screen, looks ----
def add_widget():
    time.sleep(2); shot("widget-ask"); tap(next(x for x in ["Add automatically", "Add to home screen", "Add to Home screen", "ADD AUTOMATICALLY", "Add"] if find(x, True)), exact=True); time.sleep(2)
def on_home(what):
    home(); time.sleep(1.5)
    for _ in range(4):
        n = find(what)
        if n: return n
        sh("input swipe 900 1000 120 1000 200"); time.sleep(1.5)
    raise AssertionError(f"{what} isn't on the home screen: {words()[:400]}")
def button_widget():
    show(P); tap("Put the button on my home screen", scroll=True); add_widget(); l, t, r, b = on_home("Asks your family")[2]; shot("home-button"); time.sleep(8); n = len(log("pressed")); sh(f"input tap {(l + r) // 2} {(t + b) // 2}"); time.sleep(4); assert len(log("pressed")) == n + 1, "The widget did nothing"; shot("home-pressed")
def glance_widget():
    front(F); tap("Settings", exact=True); shot("family-settings"); tap("Add the widget", scroll=True); add_widget(); round(F); on_home("Amma."); shot("home-glance")
def simple_home():
    show(P); tap("Simple home screen", scroll=True); need("Apps on it"); time.sleep(1); shot("home-setup"); tap("Use it", exact=True); time.sleep(2); shot("home-ask")
    if find("Guardian one", True): tap("Guardian one", exact=True)
    elif find("Simple home screen", True): tap("Simple home screen", exact=True)
    tap(next(x for x in ["Set as default", "SET AS DEFAULT", "Yes", "Allow"] if find(x, True)), exact=True); time.sleep(2); home(); need("All apps", 15); shot("simple-home"); n = len(log("pressed")); time.sleep(7); tap("Call me", exact=True); time.sleep(3); assert len(log("pressed")) > n
    tap("All apps"); need("Calendar"); shot("all-apps"); assert scroll_to("Settings"), "Settings isn't in the list"; back(); show(P); [back() for _ in range(2) if not find("Go back to my old")]; tap("Go back to my old home screen"); time.sleep(3); home(); time.sleep(2); assert not find("All apps", True), "The simple home screen stayed"
def looks(d):
    front(F); tap("Settings", exact=True); tap(d, exact=True, scroll=True); time.sleep(1); back(); time.sleep(1); shot(f"family-{d.lower()}"); front(P); tap("Settings", exact=True); tap(d, exact=True, scroll=True); time.sleep(1); back(); time.sleep(1); shot(f"parent-{d.lower()}")
def big_text(): sh("settings put system font_scale 1.5"); show(P); top(); shot("parent-large"); show(F); shot("family-large"); sh("settings put system font_scale 1.0"); time.sleep(2)

def leave():
    front(P); tap("Stop", exact=True, scroll=True); need("Nobody is connected", 10); shot("left"); told("Amma stopped sharing"); show(F); need("Stopped sharing", 15); assert not any("looks out for you" in x for x in notes(P)), notes(P)
def server_knows_nothing():
    b = b"".join(open(f"/tmp/guardian/{f}", "rb").read() for f in os.listdir("/tmp/guardian")); assert len(b) > 5000
    for w in ["Amma", "Ravi", "CALL_ME", "9876543210", "Quick Help", "Pakistan", code]: assert w and w.encode() not in b, f"{w} can be read on the server"
def no_crash():
    c = adb("logcat", "-d", "-b", "crash"); assert "tessera.guardian" not in c, c[-1500:]; err = [l for l in log() if " E " in l]; assert not err, err[:6]

os.makedirs("/tmp/guardian", exist_ok=True); service(); adb("reverse", "tcp:8787", "tcp:8787"); sh("settings put global stay_on_while_plugged_in 0; settings put system screen_off_timeout 1800000"); time.sleep(12)
for _ in range(3): nodes(); time.sleep(2)
sh("logcat -c")
step("Without a service the app says so, and the example works", without_service)
must("The family makes a code", invite)
step("A wrong code is refused", wrong_code)
must("The parent sees what is shared, and agrees", join)
must("Android allows what is needed", allow)
step("Both phones show that they are connected", both_see_it)
step("Call me reaches the family, and the parent sees that it was seen", call_me)
step("A low battery is told once", low_battery)
step("An unknown call from abroad warns on the screen and is told", foreign_call)
step("A call from a contact is never seen by the app", known_caller)
step("An app from a file is told", file_app)
step("An app that can read the screen is told", screen_reader)
step("When the phone was last used is read right", last_used)
step("A phone that isn't used is told", quiet_phone)
step("Pausing stops everything", pause)
step("Without a connection nothing gets lost", offline)
step("The button works from the home screen", button_widget)
step("The family's widget shows how the parent is", glance_widget)
step("The simple home screen", simple_home)
for d in ["Grid", "Mosaic", "Daylight"]: step(f"Design: {d}", lambda d=d: looks(d))
step("Large text", big_text)
step("The parent stops, and the family hears it", leave)
step("The service can't read anything", server_knows_nothing)
step("No crash and no failed read", no_crash)
service(False); print(f"{hands.good} worked, {len(bad)} failed on API {API}"); print("\n".join(l[-200:] for l in log("got ")[-12:])); print(open("/tmp/guardian.log").read()[-800:]); sys.exit(bool(bad))
