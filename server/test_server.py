"""python3 -m unittest server/test_server.py"""
import base64, json, os, subprocess, sys, tempfile, threading, time, unittest, urllib.error, urllib.request
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import guardian_server as g

A, B, T, U = "a" * 32, "b" * 32, "1" * 64, "2" * 64


class ServerTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory(); self.path = os.path.join(self.dir.name, "x.db"); self.woken = []
        self.fake = mock.patch.object(g.Firebase, "wake", lambda f, phone: (self.woken.append(phone), phone != "dead")[1]); self.fake.start()
        self.s = g.server(0, self.path, ""); threading.Thread(target=self.s.serve_forever, daemon=True).start(); self.url = f"http://127.0.0.1:{self.s.server_address[1]}"

    def tearDown(self): self.s.shutdown(); self.s.server_close(); self.s.boxes.db.close(); self.fake.stop(); self.dir.cleanup()

    def ask(self, how, path, body=None, token=T, **head):
        r = urllib.request.Request(self.url + path, None if body is None else body.encode(), {"Authorization": f"Bearer {token}", **head}, method=how)
        try:
            with urllib.request.urlopen(r, timeout=5) as x: return x.status, x.read().decode()
        except urllib.error.HTTPError as e: return e.code, ""

    def notes(self, box=A, lane="p", after=0): return [l.split()[2] for l in self.ask("GET", f"/v1/box/{box}/{lane}?after={after}")[1].splitlines()[1:]]
    def settle(self, n):
        for _ in range(100):
            if len(self.woken) >= n: return
            time.sleep(.02)

    def test_notes_wait_in_their_lane_in_order(self):
        self.assertEqual(201, self.ask("PUT", f"/v1/box/{A}", "")[0]); self.assertEqual(200, self.ask("PUT", f"/v1/box/{A}", "")[0])
        x = ["n" * 20 + str(i) for i in range(5)]; seqs = [int(self.ask("POST", f"/v1/box/{A}/p", n)[1]) for n in x]
        self.assertEqual(sorted(seqs), seqs); self.assertEqual(x, self.notes()); self.assertEqual(x[3:], self.notes(after=seqs[2])); self.assertEqual([], self.notes(lane="f"))
        now, p, f, made = map(int, self.ask("GET", f"/v1/box/{A}/f")[1].split()); self.assertTrue(-10 < now - p <= now - made < 3000, "Notes in the same moment are counted one after the other"); self.assertEqual(0, f)

    def test_nobody_else_gets_in(self):
        self.ask("PUT", f"/v1/box/{A}", ""); self.ask("POST", f"/v1/box/{A}/p", "s" * 30)
        for how, path, body in [("GET", "/p", None), ("POST", "/p", "x" * 30), ("DELETE", "", None), ("PUT", "/push/f", "me"), ("PUT", "/quiet", "3"), ("PUT", "", "")]: self.assertEqual(403, self.ask(how, f"/v1/box/{A}{path}", body, U)[0], path)
        self.assertEqual(["s" * 30], self.notes()); self.assertEqual(404, self.ask("GET", f"/v1/box/{B}/p")[0]); self.assertEqual(401, self.ask("GET", f"/v1/box/{A}/p", token="x")[0]); self.assertEqual(404, self.ask("GET", "/v1/box/../../etc/passwd")[0])
        self.assertNotIn(T.encode(), open(self.path, "rb").read() + (open(self.path + "-wal", "rb").read() if os.path.exists(self.path + "-wal") else b""), "Only a hash of the token is kept")

    def test_rubbish_is_turned_away(self):
        self.ask("PUT", f"/v1/box/{A}", "")
        for body, code in [("", 400), ("has space and more than twenty", 400), ("x" * 4097, 413), ("é" * 30, 400)]: self.assertEqual(code, self.ask("POST", f"/v1/box/{A}/p", body)[0], body[:20])
        self.assertEqual(400, self.ask("GET", f"/v1/box/{A}/p?after=1;drop")[0]); self.assertEqual(400, self.ask("PUT", f"/v1/box/{A}/quiet", "soon")[0]); self.assertEqual(405, self.ask("DELETE", f"/v1/box/{A}/p")[0]); self.assertEqual("ok\n", self.ask("GET", "/v1/health")[1])

    def test_the_other_phone_is_woken_and_a_dead_one_forgotten(self):
        self.ask("PUT", f"/v1/box/{A}", ""); self.ask("PUT", f"/v1/box/{A}/push/f", "family"); self.ask("PUT", f"/v1/box/{A}/push/p", "dead")
        self.ask("POST", f"/v1/box/{A}/p", "x" * 30); self.settle(1); self.assertEqual(["family"], self.woken); self.ask("POST", f"/v1/box/{A}/f", "x" * 30); self.settle(2); time.sleep(.1); self.ask("POST", f"/v1/box/{A}/f", "x" * 30); time.sleep(.2); self.assertEqual(["family", "dead"], self.woken)

    def test_silence_is_noticed_once(self):
        self.ask("PUT", f"/v1/box/{A}", ""); self.ask("PUT", f"/v1/box/{A}/quiet", "12"); b = self.s.boxes; self.assertEqual([], b.gone_quiet(), "It never wrote, so it can't be silent"); self.ask("POST", f"/v1/box/{A}/p", "x" * 30); real = g.now
        for hours, want in [(11, []), (13, [A]), (14, []), (40, [])]:
            with mock.patch.object(g, "now", lambda: real() + hours * g.HOUR): self.assertEqual(want, b.gone_quiet(), hours)
        self.ask("POST", f"/v1/box/{A}/p", "x" * 30)
        with mock.patch.object(g, "now", lambda: real() + 13 * g.HOUR): self.assertEqual([A], b.gone_quiet())

    def test_old_notes_and_boxes_go(self):
        self.ask("PUT", f"/v1/box/{A}", ""); b = self.s.boxes
        for i in range(g.KEEP_NOTES + 20): b.put(A, "p", f"{i:030d}")
        self.assertEqual(g.KEEP_NOTES, b.run("SELECT count(*) FROM note")[0][0]); self.assertEqual(f"{20:030d}", self.notes()[0]); real = g.now
        with mock.patch.object(g, "now", lambda: real() + 15 * g.DAY): b.tidy(); self.assertEqual(0, b.run("SELECT count(*) FROM note")[0][0]); self.assertEqual(1, b.run("SELECT count(*) FROM box")[0][0])
        with mock.patch.object(g, "now", lambda: real() + 200 * g.DAY): b.tidy(); self.assertEqual(0, b.run("SELECT count(*) FROM box")[0][0])

    def test_leaving_erases_everything(self):
        self.ask("PUT", f"/v1/box/{A}", ""); self.ask("POST", f"/v1/box/{A}/p", "x" * 30); self.assertEqual(200, self.ask("DELETE", f"/v1/box/{A}")[0]); self.assertEqual(404, self.ask("GET", f"/v1/box/{A}/p")[0]); self.assertEqual(0, self.s.boxes.run("SELECT count(*) FROM note")[0][0])

    def test_floods_are_slowed(self):
        self.ask("PUT", f"/v1/box/{A}", ""); codes = [self.ask("POST", f"/v1/box/{A}/p", "x" * 30)[0] for _ in range(250)]; self.assertIn(429, codes); self.assertEqual(200, codes[200])
        codes = [self.ask("PUT", f"/v1/box/{i:032x}", "", **{"X-Forwarded-For": "1.2.3.4"})[0] for i in range(40)]; self.assertEqual(30, codes.count(201)); self.assertEqual(201, self.ask("PUT", f"/v1/box/{99:032x}", "", **{"X-Forwarded-For": "5.6.7.8"})[0])

    def test_many_at_once(self):
        self.ask("PUT", f"/v1/box/{A}", ""); bad = []
        def go(i):
            for j in range(10):
                if self.ask("POST", f"/v1/box/{A}/p", f"{i:010d}{j:020d}")[0] != 200: bad.append(i)
        t = [threading.Thread(target=go, args=(i,)) for i in range(12)]; [x.start() for x in t]; [x.join() for x in t]; self.assertEqual([], bad); self.assertEqual(100, len(self.notes())); self.assertEqual(120, len(set(self.notes()) | set(self.notes(after=100))))


class FirebaseTest(unittest.TestCase):
    def test_the_request_is_signed_and_empty_of_content(self):
        with tempfile.TemporaryDirectory() as d:
            subprocess.run(["openssl", "genrsa", "-out", f"{d}/k.pem", "2048"], check=True, capture_output=True); subprocess.run(["openssl", "rsa", "-in", f"{d}/k.pem", "-pubout", "-out", f"{d}/p.pem"], check=True, capture_output=True)
            json.dump({"client_email": "x@y", "project_id": "proj", "private_key": open(f"{d}/k.pem").read()}, open(f"{d}/f.json", "w")); f = g.Firebase(f"{d}/f.json"); sent = []
            class R:
                def __init__(s, b): s.b = b
                def read(s, *a): return s.b
                def close(s): pass
            def answer(r, data=None, timeout=0):
                sent.append((r, data)); return R(b'{"access_token":"tok","expires_in":3600}')
            with mock.patch("urllib.request.urlopen", answer): self.assertTrue(f.wake("phone")); self.assertTrue(f.wake("phone"))
            self.assertEqual(3, len(sent), "The access token is used again"); jwt = g.urllib.parse.parse_qs(sent[0][1].decode())["assertion"][0]; h, c, s = jwt.split("."); pad = lambda x: base64.urlsafe_b64decode(x + "=" * (-len(x) % 4))
            open(f"{d}/s", "wb").write(pad(s)); self.assertIn("OK", subprocess.run(["openssl", "dgst", "-sha256", "-verify", f"{d}/p.pem", "-signature", f"{d}/s"], input=f"{h}.{c}".encode(), capture_output=True).stdout.decode()); self.assertEqual("x@y", json.loads(pad(c))["iss"])
            self.assertEqual({"message": {"token": "phone", "data": {"go": "look"}, "android": {"priority": "HIGH", "ttl": "86400s"}}}, json.loads(sent[1][0].data)); self.assertTrue(sent[1][0].full_url.endswith("/projects/proj/messages:send"))
    def test_without_a_key_it_stays_quiet(self): self.assertIsNone(g.Firebase("").wake("phone"))


if __name__ == "__main__": unittest.main()
