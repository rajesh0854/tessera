#!/usr/bin/env python3
"""The post office between a parent's phone and the family's.

It keeps sealed notes until the other phone has fetched them, and asks Firebase to wake that phone. It can't read a note:
the key never leaves the two phones. It needs nothing but Python 3 and the openssl command that Ubuntu comes with.
"""
import base64, hashlib, hmac, json, os, re, sqlite3, subprocess, sys, tempfile, threading, time, urllib.error, urllib.parse, urllib.request
from collections import OrderedDict
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HOUR, DAY = 3_600_000, 86_400_000
MAX_NOTE, KEEP_NOTES, KEEP_DAYS, IDLE_DAYS, MAX_BOXES = 4096, 300, 14, 180, 20_000
PATH = re.compile(r"/v1/box/([0-9a-f]{32})(?:/(p|f|push/p|push/f|quiet))?")
now = lambda: int(time.time() * 1000)


class Boxes:
    """Everything on disk. One lock is plenty for a family server, and keeps every step whole."""

    def __init__(self, path):
        self.db = sqlite3.connect(path, check_same_thread=False, isolation_level=None); self.lock = threading.RLock()
        self.db.executescript("""PRAGMA journal_mode=WAL; PRAGMA synchronous=NORMAL; PRAGMA secure_delete=ON;
            CREATE TABLE IF NOT EXISTS box (id TEXT PRIMARY KEY, token TEXT NOT NULL, made INTEGER, used INTEGER, last_p INTEGER DEFAULT 0, last_f INTEGER DEFAULT 0, push_p TEXT, push_f TEXT, quiet INTEGER DEFAULT 0, told INTEGER DEFAULT 0);
            CREATE TABLE IF NOT EXISTS note (seq INTEGER PRIMARY KEY AUTOINCREMENT, box TEXT NOT NULL REFERENCES box(id), lane TEXT NOT NULL, at INTEGER NOT NULL, body TEXT NOT NULL);
            CREATE INDEX IF NOT EXISTS note_box ON note (box, lane, seq);""")

    def run(self, q, *a):
        with self.lock: return self.db.execute(q, a).fetchall()

    def make(self, box, token):
        with self.lock:
            if self.run("SELECT 1 FROM box WHERE id=?", box): return "ok" if self.may(box, token) else "no"
            if self.run("SELECT count(*) FROM box")[0][0] >= MAX_BOXES: return "full"
            self.run("INSERT INTO box (id, token, made, used) VALUES (?,?,?,?)", box, hash_of(token), now(), now()); return "new"

    def may(self, box, token):
        r = self.run("SELECT token FROM box WHERE id=?", box); return None if not r else hmac.compare_digest(r[0][0], hash_of(token))

    def put(self, box, lane, body):
        t = now()
        with self.lock:
            seq = self.db.execute("INSERT INTO note (box, lane, at, body) VALUES (?,?,?,?)", (box, lane, t, body)).lastrowid
            # Always a little later than the last one, also when two notes fall into the same moment or the clock is set back.
            self.run(f"UPDATE box SET used=?, last_{lane}=max(?, last_{lane}+1) WHERE id=?", t, t, box)
            self.run("DELETE FROM note WHERE box=? AND lane=? AND seq <= (SELECT seq FROM note WHERE box=? AND lane=? ORDER BY seq DESC LIMIT 1 OFFSET ?)", box, lane, box, lane, KEEP_NOTES)
        return seq

    def get(self, box, lane, after):
        with self.lock:
            self.run("UPDATE box SET used=? WHERE id=?", now(), box); p, f, made = self.run("SELECT last_p, last_f, made FROM box WHERE id=?", box)[0]
            return p, f, made, self.run("SELECT seq, at, body FROM note WHERE box=? AND lane=? AND seq>? ORDER BY seq LIMIT 100", box, lane, after)

    def drop(self, box):
        with self.lock: self.run("DELETE FROM note WHERE box=?", box); self.run("DELETE FROM box WHERE id=?", box)

    def tidy(self):
        self.run("DELETE FROM note WHERE at<?", now() - KEEP_DAYS * DAY)
        for (b,) in self.run("SELECT id FROM box WHERE used<?", now() - IDLE_DAYS * DAY): self.drop(b)

    def gone_quiet(self):
        """Boxes whose parent's phone hasn't written for as long as the family asked about, each once for every silence."""
        with self.lock:
            r = self.run("SELECT id FROM box WHERE quiet>0 AND last_p>0 AND told<>last_p AND ?-last_p >= quiet*?", now(), HOUR); self.db.executemany("UPDATE box SET told=last_p WHERE id=?", r); return [b for (b,) in r]


hash_of = lambda token: hashlib.sha256(token.encode()).hexdigest()


class Firebase:
    """Wakes a phone. The message is empty on purpose: the phone fetches the sealed note from here by itself."""

    def __init__(self, path):
        self.key = json.load(open(path)) if path and os.path.exists(path) else None; self.token, self.until, self.lock = None, 0, threading.Lock()

    def access(self):
        with self.lock:
            if self.token and time.time() < self.until - 120: return self.token
            b = lambda x: base64.urlsafe_b64encode(x).rstrip(b"="); t = int(time.time())
            head = b(b'{"alg":"RS256","typ":"JWT"}') + b"." + b(json.dumps({"iss": self.key["client_email"], "scope": "https://www.googleapis.com/auth/firebase.messaging", "aud": "https://oauth2.googleapis.com/token", "iat": t, "exp": t + 3600}).encode())
            with tempfile.NamedTemporaryFile("w", dir=os.environ.get("RUNTIME_DIRECTORY")) as f:  # Only this user can read it, and it is gone at once.
                f.write(self.key["private_key"]); f.flush(); sign = subprocess.run(["openssl", "dgst", "-sha256", "-sign", f.name], input=head, capture_output=True, check=True).stdout
            body = urllib.parse.urlencode({"grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": (head + b"." + b(sign)).decode()}).encode()
            r = json.load(urllib.request.urlopen("https://oauth2.googleapis.com/token", body, timeout=15)); self.token, self.until = r["access_token"], time.time() + r["expires_in"]; return self.token

    def wake(self, phone):
        """True when sent, False when the phone is gone for good, None when it should be tried again another time."""
        if not self.key: return None
        body = json.dumps({"message": {"token": phone, "data": {"go": "look"}, "android": {"priority": "HIGH", "ttl": "86400s"}}}).encode()
        for wait in (0, 2, 8):
            time.sleep(wait)
            try:
                urllib.request.urlopen(urllib.request.Request(f"https://fcm.googleapis.com/v1/projects/{self.key['project_id']}/messages:send", body, {"Authorization": "Bearer " + self.access(), "Content-Type": "application/json"}), timeout=15).close(); return True
            except urllib.error.HTTPError as e:
                if e.code == 404: return False
                if e.code == 401: self.token = None
                elif e.code < 500 and e.code != 429: print("firebase said", e.code, flush=True); return None
            except OSError: pass
        return None


class Limit:
    """At most [n] in [secs] for one key. It is kept in memory only, so no address is ever written down."""

    def __init__(self, n, secs): self.n, self.secs, self.seen, self.lock = n, secs, OrderedDict(), threading.Lock()

    def ok(self, key):
        t = time.time()
        with self.lock:
            left, at = self.seen.pop(key, (self.n, t)); left = min(self.n, left + (t - at) * self.n / self.secs); self.seen[key] = (left - 1 if left >= 1 else left, t)
            while len(self.seen) > 50_000: self.seen.popitem(last=False)
            return left >= 1


def server(port, db, firebase, host="127.0.0.1"):
    boxes, fire = Boxes(db), Firebase(firebase); makes, writes, wrong = Limit(30, 86_400), Limit(240, 3600), Limit(60, 3600); slots = threading.Semaphore(8)

    def wake(box, side):
        r = boxes.run(f"SELECT push_{side} FROM box WHERE id=?", box); phone = r[0][0] if r else None
        if not phone: return
        def go():
            with slots:
                if fire.wake(phone) is False: boxes.run(f"UPDATE box SET push_{side}=NULL WHERE id=? AND push_{side}=?", box, phone)
        threading.Thread(target=go, daemon=True).start()

    class Handler(BaseHTTPRequestHandler):
        protocol_version, server_version, sys_version, timeout = "HTTP/1.1", "guardian", "", 20

        def log_message(self, *a): pass

        def say(self, code, text=""):
            b = text.encode(); self.send_response(code); self.send_header("Content-Type", "text/plain; charset=utf-8"); self.send_header("Content-Length", str(len(b))); self.send_header("Cache-Control", "no-store"); self.end_headers(); self.wfile.write(b)

        def handle_any(self):
            n = self.headers.get("Content-Length") or "0"
            if not n.isdigit() or int(n) > MAX_NOTE or self.headers.get("Transfer-Encoding"): self.close_connection = True; return self.say(413)
            body = self.rfile.read(int(n)).decode("ascii", "replace"); url = urllib.parse.urlsplit(self.path)
            if url.path == "/v1/health": return self.say(200, "ok\n")
            m = PATH.fullmatch(url.path); token = (self.headers.get("Authorization") or "").removeprefix("Bearer "); who = self.headers.get("X-Forwarded-For", self.client_address[0]).split(",")[-1].strip()
            if not m: return self.say(404)
            box, what = m.groups()
            if not re.fullmatch(r"[0-9a-f]{64}", token): return self.say(401)
            if self.command == "PUT" and what is None:
                if not makes.ok(who): return self.say(429)
                return self.say({"new": 201, "ok": 200, "no": 403, "full": 507}[boxes.make(box, token)])
            may = boxes.may(box, token)
            if not may: return self.say((404 if may is None else 403) if wrong.ok(who) else 429)
            if self.command == "DELETE" and what is None: boxes.drop(box); return self.say(200)
            if self.command == "POST" and what in ("p", "f"):
                if not re.fullmatch(r"[A-Za-z0-9_-]{20,4096}", body): return self.say(400)
                if not writes.ok(box): return self.say(429)
                seq = boxes.put(box, what, body); wake(box, "f" if what == "p" else "p"); return self.say(200, f"{seq}\n")
            if self.command == "GET" and what in ("p", "f"):
                after = urllib.parse.parse_qs(url.query).get("after", ["0"])[0]
                if not re.fullmatch(r"\d{1,18}", after): return self.say(400)
                p, f, made, notes = boxes.get(box, what, int(after)); return self.say(200, f"{now()} {p} {f} {made}\n" + "".join(f"{s} {t} {b}\n" for s, t, b in notes))
            if self.command == "PUT" and what in ("push/p", "push/f"):
                if not re.fullmatch(r"[A-Za-z0-9:_-]{0,1024}", body): return self.say(400)
                boxes.run(f"UPDATE box SET push_{what[-1]}=? WHERE id=?", body or None, box); return self.say(200)
            if self.command == "PUT" and what == "quiet":
                if not re.fullmatch(r"\d{1,3}", body): return self.say(400)
                boxes.run("UPDATE box SET quiet=? WHERE id=?", int(body), box); return self.say(200)
            self.say(405)

        def do_GET(self): self.handle_any()
        do_POST = do_PUT = do_DELETE = do_GET

    s = ThreadingHTTPServer((host, port), Handler); s.daemon_threads = True; s.boxes = boxes

    def rounds():
        n = 0
        while True:
            try:
                for b in boxes.gone_quiet(): wake(b, "f")
                if n % 60 == 0: boxes.tidy()
            except sqlite3.Error as e: print("database:", e, flush=True)
            n += 1; time.sleep(60)
    threading.Thread(target=rounds, daemon=True).start(); return s


if __name__ == "__main__":
    state = os.environ.get("STATE_DIRECTORY", "."); s = server(int(os.environ.get("PORT", "8787")), os.path.join(state, "guardian.db"), os.environ.get("FIREBASE_KEY", ""), os.environ.get("HOST", "127.0.0.1"))
    print("listening on", s.server_address, "firebase", "on" if os.path.exists(os.environ.get("FIREBASE_KEY", "")) else "off", flush=True)
    try: s.serve_forever()
    except KeyboardInterrupt: sys.exit(0)
