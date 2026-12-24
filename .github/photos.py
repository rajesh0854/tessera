"""Puts photos and videos with known faults on the virtual phone, and prints what a clean-up should find.

The pictures are drawn here from shapes, so nobody's photo is in the project.
"""
import os, random, subprocess, sys, time
from PIL import Image, ImageDraw, ImageFilter

OUT = "photo-test"; DAY = 86400; now = int(time.time()); os.makedirs(OUT, exist_ok=True)
def scene(seed, w=1600, h=1200, shift=0):
    r = random.Random(seed); im = Image.new("RGB", (w, h), tuple(r.randrange(60, 200) for _ in range(3))); d = ImageDraw.Draw(im)
    for _ in range(90):
        x, y, s = r.randrange(w), r.randrange(h), r.randrange(20, 260); c = tuple(r.randrange(256) for _ in range(3))
        (d.ellipse if r.random() < .5 else d.rectangle)([x + shift, y, x + s + shift, y + s * r.uniform(.4, 1.4)], fill=c)
    return im
def put(im, folder, name, age, **kw):
    p = f"{OUT}/{name}"; ex = Image.Exif(); t = time.localtime(now - age); ex[0x9003] = ex[0x0132] = time.strftime("%Y:%m:%d %H:%M:%S", t); im.save(p, quality=90, exif=ex) if name.endswith("jpg") else im.save(p); push(p, folder, name, age)
def push(p, folder, name, age):
    os.utime(p, (now - age, now - age)); d = f"/sdcard/{folder}"; subprocess.run(["adb", "shell", f"mkdir -p '{d}'"], check=True); subprocess.run(["adb", "push", "-q", p, f"{d}/{name}"], check=True, stdout=subprocess.DEVNULL)

WA = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images"
put(scene(1), "DCIM/Camera", "IMG_one.jpg", 3 * DAY)
os.system(f"cp {OUT}/IMG_one.jpg {OUT}/IMG-WA0001.jpg"); push(f"{OUT}/IMG-WA0001.jpg", WA, "IMG-WA0001.jpg", 2 * DAY)     # the same file twice
put(scene(9), WA, "IMG-WA0002.jpg", 400 * DAY)                                                                               # old WhatsApp photo
put(scene(2), "DCIM/Camera", "IMG_two.jpg", 5 * DAY); put(scene(2, shift=6), "DCIM/Camera", "IMG_two_again.jpg", 5 * DAY - 4)   # two shots of one scene
put(scene(3).filter(ImageFilter.GaussianBlur(14)), "DCIM/Camera", "IMG_soft.jpg", 6 * DAY)                                   # out of focus
put(scene(4), "DCIM/Camera", "IMG_good.jpg", 700 * DAY)                                                                      # nothing wrong with it
put(scene(5, 1080, 2400), "Pictures/Screenshots", "Screenshot_old.png", 200 * DAY); put(scene(6, 1080, 2400), "Pictures/Screenshots", "Screenshot_new.png", 2 * DAY)
clip = open(".github/clip.mp4", "rb").read(); pad = 120_000_000 - len(clip)
with open(f"{OUT}/VID_big.mp4", "wb") as f: f.write(clip + pad.to_bytes(4, "big") + b"free"); f.truncate(120_000_000)
push(f"{OUT}/VID_big.mp4", "DCIM/Camera", "VID_big.mp4", 1 * DAY)
old = int(subprocess.run(["adb", "shell", "getprop ro.build.version.sdk"], capture_output=True, text=True).stdout) < 30
# Android 10 is told about each file. Later versions look through the whole storage when asked.
if old: subprocess.run(["adb", "shell", "find /sdcard/DCIM /sdcard/Pictures /sdcard/Android/media -type f | while read f; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d \"file://$(echo \"$f\" | sed 's/ /%20/g')\" < /dev/null; done"], stdout=subprocess.DEVNULL, timeout=120)
else: subprocess.run(["adb", "shell", "content call --uri content://media --method scan_volume --arg external_primary"], stdout=subprocess.DEVNULL)
time.sleep(6)
size = lambda n: os.path.getsize(f"{OUT}/{n}")
print("photos ready", sum(size(n) for n in ["IMG-WA0001.jpg", "IMG-WA0002.jpg", "IMG_soft.jpg", "Screenshot_old.png", "VID_big.mp4"]))
