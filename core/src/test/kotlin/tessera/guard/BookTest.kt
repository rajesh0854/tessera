package tessera.guard

import org.junit.jupiter.api.Test
import tessera.core.App
import tessera.core.Power
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import kotlin.test.*

private const val T0 = 1_800_000_000_000L
private const val H = Watch.HOUR

class UsedTest {
    private fun a(min: Long, w: Act.What, pkg: String = "") = Act(T0 + min * 60_000, w, pkg); private val dialer = setOf("dialer"); private val end = T0 + 600 * 60_000
    private fun last(vararg x: Act) = Used.last(x.toList(), end, dialer)?.let { (it - T0) / 60_000 }
    @Test fun `using the phone counts, a screen that lights up by itself doesn't`() {
        assertEquals(20, last(a(0, Act.What.UNLOCKED), a(10, Act.What.OPENED, "x"), a(20, Act.What.LOCKED), a(200, Act.What.OPENED, "clock"), a(210, Act.What.CLOSED, "clock"), a(300, Act.What.OPENED, "dialer"), a(301, Act.What.CLOSED, "dialer")))
        assertNull(last(), "Nothing known"); assertNull(last(a(5, Act.What.LOCKED), a(6, Act.What.OPENED, "clock"), a(7, Act.What.TOUCHED, "clock"))); assertEquals(30, last(a(5, Act.What.OPENED, "x"), a(30, Act.What.TOUCHED, "x")), "A phone without a lock screen")
    }
    @Test fun `a call answered without unlocking counts`() { assertEquals(304, last(a(0, Act.What.LOCKED), a(300, Act.What.OPENED, "dialer"), a(304, Act.What.CLOSED, "dialer"))); assertEquals(600, last(a(0, Act.What.LOCKED), a(590, Act.What.OPENED, "dialer")), "Still talking"); assertNull(last(a(0, Act.What.LOCKED), a(300, Act.What.OPENED, "clock"), a(320, Act.What.CLOSED, "clock")), "An alarm nobody turned off") }

    /** What five versions of Android really logged on phones without a screen lock, in seconds. */
    private fun log(lit: Boolean, now: Int, text: String) = Used.last(text.trim().trimEnd(';').split(";").map { val (t, w, p) = (it.trim() + " -").split(" "); Act(T0 + t.toInt() * 1000L, Act.What.valueOf(w), if (p == "-") "" else p) }, T0 + now * 1000L, dialer, lit, 30_000)?.let { (it - T0) / 1000 }
    private val day = "10 LIT; 10 OPENED home; 40 OPENED chat; 50 OPENED home; 100 DARK;"
    @Test fun `without a screen lock a missed call, an alarm and the power coming back don't count`() {
        assertEquals(100, log(false, 9000, day))
        val old = "$day 500 OPENED dialer; 501 CLOSED dialer; 501 OPENED dialer; 501 LIT; 510 CLOSED dialer; 510 OPENED home;"; assertEquals(100, log(false, 9000, "$old 548 DARK"), "Android 10 to 14"); assertEquals(100, log(true, 520, old), "Still lit after it rang")
        val new = "$day 102 OPENED sheet; 102 OPENED home; 500 OPENED home; 500 LIT; 501 OPENED dialer; 505 CLOSED dialer; 505 OPENED home;"; assertEquals(100, log(false, 9000, "$new 543 DARK"), "Android 16 and 17"); assertEquals(100, log(true, 503, new.substringBefore("505")), "Ringing right now")
        assertEquals(100, log(false, 9000, "$day 500 OPENED home; 500 LIT; 501 OPENED clock; 560 OPENED home; 600 DARK"), "An alarm"); assertEquals(100, log(false, 9000, "$day 500 OPENED home; 500 LIT; 530 DARK"), "The power came back"); assertEquals(100, log(true, 510, "$day 500 OPENED home; 500 LIT"), "The power came back just now")
    }
    @Test fun `without a screen lock a person still counts`() {
        assertEquals(506, log(false, 9000, "$day 500 OPENED home; 500 LIT; 506 DARK"), "Looked at the time and put it away"); assertEquals(570, log(false, 9000, "$day 500 OPENED home; 500 LIT; 570 DARK"), "Read something for a while"); assertEquals(540, log(true, 540, "$day 500 OPENED home; 500 LIT"), "Reading right now")
        assertEquals(700, log(false, 9000, "$day 500 OPENED dialer; 501 LIT; 510 CLOSED dialer; 510 OPENED home; 520 OPENED chat; 700 DARK"), "Missed the call, then wrote back"); assertEquals(640, log(false, 9000, "$day 500 OPENED dialer; 501 LIT; 640 CLOSED dialer; 640 OPENED home; 650 DARK"), "Answered the call"); assertEquals(530, log(false, 9000, "$day 500 OPENED home; 500 LIT; 502 OPENED chat; 530 DARK"), "Opened an app at once")
    }
}

class BookTest {
    private val link = Link.find("KQ7F-9M2X-TR4B-WJ8P")!!; private val kin = Kin(link, "Ravi", "+91 98765"); private val parent = Book().join(kin, "Amma", T0)
    private fun seen(at: Long, battery: Int = 80, used: Long = at) = Seen(at, battery, false, used, emptyMap())

    @Test fun `everything comes back from the disk as it was`() {
        val apps = mapOf("a.b" to App("a.b", "Tab\tand\nline", 1, 2, 3, 4, powers = setOf(Power.ACCESSIBILITY)))
        val b = parent.copy(setup = Setup(Role.PARENT, "GRID", "DARK", true, false, "Help\tme", "Am\nma", "12", setOf(Say.APP), 24, false, listOf("a.b", "c.d"), true, "https://x.y"), sharing = Sharing(false, 30, false, 24, false, CallRules(setOf(Sign.UNKNOWN), false, true), false, false, true, false), memory = Memory(true, 5, apps, 6, 7, mapOf("ABROADPK567" to 9L), 11), pausedUntil = -1, unlocked = true, push = "tok:en_1", pushTold = setOf(link.box))
            .invite("Dad", "+1", T0).let { x -> x.ward(x.wards[0].link.box) { it.copy(joined = true, battery = 5, used = 8, heard = 9, alerts = listOf(Note(Say.APP, 1, "i", mapOf("app" to "Tab\tx"))), seen = setOf("i"), after = 3, made = 4, toldSilent = 5) } }
        assertEquals(b, Book.read(b.write())); assertEquals(Book(), Book.read(Book().write())); assertEquals(Book(), Book.read("rubbish\nsetup\t\nkin\tx\n")); assertEquals(b.kin, Book.read(b.write().replace("sharing\tfalse", "sharing\tmaybe")).kin, "One broken line doesn't take the rest along")
    }
    @Test fun `offline, only the newest state waits, and every alert does`() {
        var b = parent; for (i in 0..5) b = b.checked(seen(T0 + i * H, if (i == 3) 10 else 80)); assertEquals(listOf(Say.JOINED, Say.LOW, Say.STATUS), b.out.map { it.note.say }); assertEquals(T0 + 5 * H, b.out.last().note.at); assertEquals(listOf(Say.STATUS, Say.LOW, Say.JOINED), b.sent.map { it.note.say })
        for (o in b.out) b = b.went(o); assertTrue(b.out.isEmpty()); assertTrue(b.sent.all { it.state == Sent.State.SENT })
    }
    @Test fun `while paused nothing leaves but the button, and nothing is told afterwards`() {
        var b = parent.copy(out = emptyList()).pause(T0 + 2 * H, T0); assertEquals(listOf(Say.PAUSED), b.out.map { it.note.say }); b = b.checked(seen(T0 + H, 10)).called(Caller(Sign.ABROAD, "PK", "1"), T0 + H); assertEquals(1, b.out.size)
        b = b.tell(listOf(Note(Say.CALL_ME, T0 + H))); assertEquals(Say.CALL_ME, b.out.last().note.say); b = b.checked(seen(T0 + 3 * H, 10)); assertNull(b.pausedUntil); assertEquals(listOf(Say.PAUSED, Say.CALL_ME, Say.STATUS), b.out.map { it.note.say })
    }
    @Test fun `with nobody connected nothing is kept or sent`() { val b = Book().checked(seen(T0, 5)).tell(listOf(Note(Say.CALL_ME, T0))); assertTrue(b.out.isEmpty() && b.sent.isEmpty()) }
}

/** Two phones and the real server, with everything but the phones being real. */
class TwoPhonesTest {
    private class Phone(address: String, var book: Book = Book()) { var net = true; val post = Postman(Wire(address), { book }, { book = Book.read(it(book).write()) }); fun go(at: Long = System.currentTimeMillis()): List<Note> { check(post.send()); return post.fetch { at }!!.map { it.note } } }
    private fun <T> withServer(body: (String, Int, File, restart: (Boolean) -> Unit) -> T) {
        val dir = Files.createTempDirectory("g").toFile(); val port = java.net.ServerSocket(0).use { it.localPort }; val script = File("../server/guardian_server.py").absoluteFile
        fun start() = ProcessBuilder("python3", script.path).apply { environment().apply { put("PORT", "$port"); put("STATE_DIRECTORY", dir.path) }; redirectErrorStream(true); redirectOutput(File(dir, "log")) }.start().also { for (i in 0..200) try { (URL("http://127.0.0.1:$port/v1/health").openConnection() as HttpURLConnection).inputStream.close(); break } catch (_: java.io.IOException) { Thread.sleep(50) } }
        var p = start(); try { body("http://127.0.0.1:$port", port, dir) { wipe -> p.destroy(); p.waitFor(); if (wipe) dir.listFiles()!!.filter { it.name.startsWith("guardian.db") }.forEach { it.delete() }; p = start() } } finally { p.destroy(); p.waitFor(); dir.deleteRecursively() }
    }

    @Test fun `from the code to a seen call for help`() = withServer { url, _, dir, _ ->
        val f = Phone(url, Book(setup = Setup(Role.FAMILY, name = "Ravi", phone = "+91 98765"))); val a = Phone(url); val now = System.currentTimeMillis()
        f.book = f.book.invite("Amma", "+91 1", now); val code = f.book.wards[0].link.shown; assertEquals(Postman.Found.No, a.post.lookUp(Link.find(code)!!), "Not sent yet"); f.go()
        val k = (a.post.lookUp(Link.find(code)!!) as Postman.Found.Yes).kin; assertEquals("Ravi", k.name); a.book = a.book.join(k, "Amma", now); a.go(); assertEquals(Postman.Found.Used, a.post.lookUp(Link.find(code)!!), "A code works once")
        assertEquals(listOf(Say.JOINED), f.go().map { it.say }); assertTrue(f.book.wards[0].p.joined)
        a.book = a.book.tell(listOf(Note(Say.CALL_ME, now + 5))); a.go(); assertEquals(Sent.State.SENT, a.book.sent[0].state); assertEquals(listOf(Say.CALL_ME), f.go().map { it.say }); assertEquals(emptyList(), f.go(), "Nothing comes twice")
        f.book = f.book.looked(f.book.wards[0].link.box, now + 9); f.go(); a.go(); assertEquals(Sent.State.SEEN, a.book.sent[0].state)
        val disk = dir.listFiles()!!.filter { it.name.startsWith("guardian.db") }.joinToString("") { String(it.readBytes(), Charsets.ISO_8859_1) }; for (secret in listOf("Ravi", "Amma", "98765", "CALL_ME", f.book.wards[0].link.code, f.book.wards[0].link.token)) assertFalse(secret in disk, "$secret is readable on the server")
        // The parent stops, and the family hears it once.
        a.book = a.book.leave(a.book.kin[0], now + 20); a.go(); assertEquals(listOf(Say.LEFT), f.go().map { it.say }); assertTrue(f.book.wards[0].p.left); assertTrue(a.book.kin.isEmpty())
    }
    @Test fun `the family can end it too`() = withServer { url, _, _, _ ->
        val f = Phone(url).also { it.book = it.book.invite("Amma", "", 1) }; f.go(); val a = Phone(url); a.book = a.book.join((a.post.lookUp(f.book.wards[0].link) as Postman.Found.Yes).kin, "Amma", 2); a.go(); f.go(); f.book = f.book.remove(f.book.wards[0], 3); f.go(); assertEquals(listOf(Say.LEFT), a.go().map { it.say }); assertTrue(a.book.kin.isEmpty())
    }
    @Test fun `a server that is away, or that lost everything, loses no alert`() = withServer { url, _, _, restart ->
        val f = Phone(url).also { it.book = it.book.invite("Amma", "", 1) }; f.go(); val a = Phone(url); a.book = a.book.join((a.post.lookUp(f.book.wards[0].link) as Postman.Found.Yes).kin, "Amma", 2); for (i in 0..4) a.book = a.book.tell(listOf(Note(Say.CALL_ME, 10L + i))); a.go(); assertEquals(6, f.go().size)
        val gone = Phone("http://127.0.0.1:1", a.book.tell(listOf(Note(Say.CALL_ME, 20)))); assertFalse(gone.post.send()); assertNull(gone.post.fetch { 0 }); assertEquals(1, gone.book.out.size); a.book = gone.book
        restart(true); a.go(); assertEquals(listOf(20L), f.go().map { it.at }); f.book = f.book.looked(f.book.wards[0].link.box, 30); f.go(); a.go(); assertTrue(a.book.sent.filter { it.note.say == Say.CALL_ME }.all { it.state == Sent.State.SEEN })
        for (i in 0 until 230) a.book = a.book.tell(listOf(Note(Say.APP, 100L + i, with = mapOf("app" to "x", "why" to "new")))); a.go(); assertEquals(230, f.go().size, "More than one page")
    }
    @Test fun `phones are registered once and again after a change`() = withServer { url, _, _, _ -> val f = Phone(url, Book(push = "abc:def")).also { it.book = it.book.invite("Amma", "", 1) }; assertFalse(f.post.register(12), "The box isn't there yet"); f.go(); assertTrue(f.post.register(12)); assertEquals(1, f.book.pushTold.size) }
}
