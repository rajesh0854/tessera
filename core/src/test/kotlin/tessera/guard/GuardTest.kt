package tessera.guard

import org.junit.jupiter.api.Test
import tessera.core.App
import tessera.core.Power
import tessera.core.Source
import kotlin.random.Random
import kotlin.test.*

class LinkTest {
    private val note = Note(Say.CALL_ME, 1_800_000_000_000, with = mapOf("text" to "Line one\nline = two \\n ₹ हिन्दी", "empty" to ""))
    @Test fun `a note opens only with the same code, in its own lane and unchanged`() {
        val a = Link.new(); val b = Link.new(); val s = a.seal(note, Lane.FROM_PARENT)
        assertEquals(note, Link.find(a.shown)!!.open(s, Lane.FROM_PARENT)); assertNull(b.open(s, Lane.FROM_PARENT)); assertNull(a.open(s, Lane.FROM_FAMILY))
        for (i in s.indices step 7) assertNull(a.open(s.replaceRange(i, i + 1, if (s[i] == 'A') "B" else "A"), Lane.FROM_PARENT)); assertNull(a.open("", Lane.FROM_PARENT)); assertNull(a.open("not base 64 !", Lane.FROM_PARENT))
        assertNotEquals(s, a.seal(note, Lane.FROM_PARENT), "The same words must not look the same twice")
    }
    @Test fun `what the server sees doesn't give the code or the note away`() { val a = Link.new(); val s = a.seal(note, Lane.FROM_PARENT); for (x in listOf(a.box, a.token, Link.hash(a.token), s)) { assertFalse(a.code in x.uppercase()); assertFalse("CALL_ME" in x) }; assertEquals(32, a.box.length); assertNotEquals(a.box, a.token.take(32)) }
    @Test fun `a code is found the way people type and paste it`() {
        val c = Link.find("KQ7F-9M2X-TR4B-WJ8P")!!; for (t in listOf("kq7f9m2xtr4bwj8p", " KQ7F 9M2X TR4B WJ8P ", "Hi Amma, open Tessera Guardian and type KQ7F-9M2X-TR4B-WJ8P there. Love, R", "Code:\nKQ7F-9M2X-TR4B-WJ8P")) assertEquals(c, Link.find(t), t)
        assertEquals(Link.find("0111-0000-0000-0000"), Link.find("oIl1-0000-0000-0000")); for (t in listOf("", "KQ7F-9M2X-TR4B", "KQ7F-9M2X-TR4B-WJ8U", "call me when you are home please")) assertNull(Link.find(t), t)
        assertEquals("KQ7F-9M2X-TR4B-WJ8P", c.shown); assertEquals(1000, List(1000) { Link.new().code }.toSet().size)
    }
    @Test fun `known answer, so that phones with different versions keep understanding each other`() { val c = Link.find("0123-4567-89AB-CDEF")!!; assertEquals("851865198859516abc403e0991e8f7c7 aca6588947e767c3d7fcabc46e069dd8d5a035d411c09b0411683b1df5996370", c.box + " " + c.token) }
    @Test fun `the server's answer is read, and rubbish isn't`() { assertEquals(Post(9, 5, 0, 3, listOf(Post.Item(1, 5, "abc"))), Post.read("9 5 0 3\n1 5 abc\n")); assertEquals(0, Post.read("9 0 0 3\n")!!.notes.size); assertNull(Post.read("<html>")); assertNull(Post.read("")) }
}

class CallsTest {
    @Test fun `numbers from abroad, at home, hidden and failed`() {
        fun c(n: String?, home: String = "in", failed: Boolean = false) = Calls.of(n, failed, home)
        assertEquals(Caller(Sign.ABROAD, "PK", "567"), c("+923001234567")); assertEquals(Caller(Sign.ABROAD, "PK", "567"), c("00923001234567")); assertEquals(Caller(Sign.ABROAD, "VN", "678"), c("+84 912 345 678")); assertEquals("ET", c("+251911234567").region); assertEquals("LA", c("+8562012345678").region)
        for (n in listOf("+919876543210", "09876543210", "9876543210", "0091 98765 43210", "1600123456", "140 555 1234")) assertEquals(Sign.UNKNOWN, c(n).sign, n)
        for (n in listOf(null, "", "anonymous", "-")) assertEquals(Caller(Sign.HIDDEN), c(n)); assertEquals(Sign.FAILED, c("+919876543210", failed = true).sign); assertEquals(Caller(Sign.FAILED, "PK", "567"), c("+923001234567", failed = true))
        // Canada and the United States share a code, so one can't be told from the other. Dialled the American way, 011 leads abroad.
        assertEquals(Sign.UNKNOWN, c("+14165550123", "US").sign); assertEquals("IN", c("011919876543210", "US").region); assertEquals(Sign.UNKNOWN, c("+447911123456", "gb").sign); assertEquals(Sign.ABROAD, c("+447911123456").sign)
        // A phone without a SIM has no country. Then nothing can be called foreign from a missing code, but a full number still shows where it is from.
        assertEquals(Sign.ABROAD, c("+923001234567", "").sign)
    }
    @Test fun `every calling code leads back to a country`() { for (r in listOf("IN", "US", "GB", "PK", "BD", "NP", "LK", "AE", "SG", "NG", "KE", "PH", "ID", "MY", "TH", "KH", "MM", "UA", "RU")) assertEquals(Calls.code(r), Calls.code(Calls.region(Calls.code(r) + "123456789")!!), r) }
    @Test fun `where contacts can't be told apart, an ordinary number never counts`() { assertFalse(Calls.counts(Caller(Sign.UNKNOWN), CallRules(on = setOf(Sign.UNKNOWN)), strangersOnly = false)); assertTrue(Calls.counts(Caller(Sign.ABROAD, "PK"), CallRules(), strangersOnly = false)) }
    @Test fun `only the chosen signs count, and anyone unknown covers all`() { val abroad = Caller(Sign.ABROAD, "PK"); val home = Caller(Sign.UNKNOWN); assertTrue(Calls.counts(abroad, CallRules())); assertFalse(Calls.counts(home, CallRules())); assertFalse(Calls.counts(abroad, CallRules(setOf(Sign.HIDDEN)))); for (s in Sign.entries) assertTrue(Calls.counts(Caller(s), CallRules(setOf(Sign.UNKNOWN)))) }
}

class WatchTest {
    private val h = Watch.HOUR; private val t0 = 1_800_000_000_000L
    private fun app(p: String, source: Source = Source.PLAY, powers: Set<Power> = emptySet(), system: Boolean = false) = App(p, p.uppercase(), 1, 1, 0, 0, source = source, powers = powers, system = system)
    private fun seen(at: Long = t0, battery: Int? = 80, charging: Boolean = false, used: Long? = at, apps: List<App>? = null) = Seen(at, battery, charging, used, apps?.associateBy { it.pkg })
    private fun says(t: Watch.Told) = t.notes.map { it.say }.filter { it != Say.STATUS }

    @Test fun `a low battery is told once until it has been charged`() {
        var m = Memory(); val told = ArrayList<Int>()
        for ((i, b) in listOf(40, 20, 16, 15, 14, 9, 16, 15, 12, 30, 15, 14, 21, 10).withIndex()) { val r = Watch.check(seen(t0 + i * h / 4, b), Sharing(), m); m = r.memory; if (Say.LOW in says(r)) told += i }
        assertEquals(listOf(3, 10, 13), told)
        assertEquals(emptyList(), says(Watch.check(seen(battery = 5, charging = true), Sharing(), Memory()))); assertEquals(emptyList(), says(Watch.check(seen(battery = 5), Sharing(battery = false), Memory()))); assertEquals(listOf(Say.LOW), says(Watch.check(seen(battery = 28), Sharing(batteryAt = 30), Memory()))); assertEquals(emptyList(), says(Watch.check(seen(battery = null), Sharing(), Memory())))
    }
    @Test fun `a phone nobody touches is told once for each quiet stretch`() {
        var m = Memory(); var n = 0; for (i in 0..100) { val r = Watch.check(seen(t0 + i * h / 4, used = t0), Sharing(), m); m = r.memory; if (Say.UNUSED in says(r)) { n++; assertEquals(48, i); assertEquals("12", r.notes.first()["hours"]) } }; assertEquals(1, n)
        val later = Watch.check(seen(t0 + 60 * h, used = t0 + 40 * h), Sharing(), m); assertEquals(listOf(Say.UNUSED), says(later)); assertEquals(emptyList(), says(Watch.check(seen(t0 + 60 * h, used = null), Sharing(), m)), "Unknown is not unused"); assertEquals(emptyList(), says(Watch.check(seen(t0, used = t0 + h), Sharing(), m)), "A clock that went back")
        assertEquals(listOf(Say.UNUSED), says(Watch.check(seen(t0 + 6 * h, used = t0), Sharing(unusedHours = 6), Memory())))
        assertEquals(t0 + 12 * h, Watch.nextLook(t0, Sharing(), Memory())); assertNull(Watch.nextLook(t0, Sharing(), Memory(toldUnused = t0))); assertNull(Watch.nextLook(t0, Sharing(unused = false), Memory()))
    }
    @Test fun `apps are told when they come from a file or can read the screen`() {
        val old = listOf(app("a"), app("b", Source.FILE)); val first = Watch.check(seen(apps = old), Sharing(), Memory()); assertEquals(emptyList(), says(first), "What was there before isn't news")
        val now = old + app("c") + app("d", Source.FILE) + app("e", powers = setOf(Power.ACCESSIBILITY)) + app("f", Source.FILE, system = true); val r = Watch.check(seen(apps = now), Sharing(), first.memory)
        assertEquals(listOf("D" to "file", "E" to "screen"), r.notes.filter { it.say == Say.APP }.map { it["app"] to it["why"] }); assertEquals(emptyList(), says(Watch.check(seen(apps = now), Sharing(), r.memory)))
        assertEquals(listOf("A"), Watch.check(seen(apps = now.map { if (it.pkg == "a") it.copy(powers = setOf(Power.ACCESSIBILITY)) else it }), Sharing(), r.memory).notes.mapNotNull { it["app"] })
        assertEquals(setOf("C", "D", "E"), Watch.check(seen(apps = now), Sharing(everyApp = true), first.memory).notes.mapNotNull { it["app"] }.toSet()); assertEquals(emptyList(), says(Watch.check(seen(apps = now), Sharing(fileApps = false, screenApps = false), first.memory)))
        // A list that couldn't be read must not make every app new the next time.
        val gap = Watch.check(seen(apps = null), Sharing(), first.memory); assertEquals(2, Watch.check(seen(apps = now), Sharing(), gap.memory).notes.count { it.say == Say.APP })
    }
    @Test fun `a status goes out every hour and when the battery moves, unless it is switched off`() {
        var m = Memory(); val at = ArrayList<Int>(); for (i in 0..12) { val r = Watch.check(seen(t0 + i * h / 4, if (i < 6) 80 else 65), Sharing(), m); m = r.memory; if (r.notes.any { it.say == Say.STATUS }) at += i }; assertEquals(listOf(0, 4, 6, 10), at); assertTrue(Watch.check(seen(), Sharing(status = false), Memory()).notes.isEmpty())
        // The parent has just allowed Android to say when the phone was used. The family shouldn't see "Not shared" for another hour.
        val before = Watch.check(seen(used = null), Sharing(), Memory()); val after = Watch.check(seen(t0 + 60_000), Sharing(), before.memory); assertEquals("${t0 + 60_000}", after.notes.single().let { it["used"] }); assertTrue(Watch.check(seen(t0 + 120_000), Sharing(), after.memory).notes.isEmpty())
    }
    @Test fun `the same caller is told once an hour`() {
        val c = Caller(Sign.ABROAD, "PK", "567"); val a = Watch.call(c, t0, Sharing(), Memory()); assertEquals("PK", a.notes.single()["region"]); assertEquals(0, Watch.call(c, t0 + h / 2, Sharing(), a.memory).notes.size); assertEquals(1, Watch.call(c.copy(end = "111"), t0 + h / 2, Sharing(), a.memory).notes.size); assertEquals(1, Watch.call(c, t0 + h, Sharing(), a.memory).notes.size)
        assertEquals(0, Watch.call(c, t0, Sharing(calls = false), Memory()).notes.size); assertEquals(0, Watch.call(Caller(Sign.UNKNOWN), t0, Sharing(), Memory()).notes.size)
    }

    @Test fun `the family's picture follows the notes`() {
        var p = Parent("Amma"); assertFalse(p.isSilent(t0, 12)); p = p.take(Note(Say.JOINED, t0), t0).take(Note(Say.STATUS, t0, with = mapOf("battery" to "64", "charging" to "false", "used" to "$t0")), t0); assertTrue(p.joined); assertEquals(64, p.battery)
        val n = Note(Say.CALL_ME, t0 + 5); p = p.take(n, t0 + 9).take(n, t0 + 10); assertEquals(listOf(n), p.alerts); assertEquals(t0 + 10, p.heard); assertFalse(p.isSilent(t0 + 11 * h, 12)); assertTrue(p.isSilent(t0 + 13 * h, 12))
        val paused = p.take(Note(Say.PAUSED, t0, with = mapOf("until" to "${t0 + 20 * h}")), t0 + 10); assertFalse(paused.isSilent(t0 + 13 * h, 12)); assertTrue(paused.isSilent(t0 + 21 * h, 12)); assertFalse(paused.take(Note(Say.RESUMED, t0), t0 + h).isPaused(t0 + h)); assertTrue(p.take(Note(Say.PAUSED, t0), t0).isPaused(t0 + 999 * h))
        val gone = p.take(Note(Say.LEFT, t0), t0 + 20); assertTrue(gone.left); assertNull(gone.battery); assertFalse(gone.isSilent(t0 + 99 * h, 12))
        val r = Random(4); var q = Parent("x"); repeat(500) { q = q.take(Note(Say.LOW, t0 + r.nextLong(0, 1000)), t0) }; assertEquals(Parent.MAX, q.alerts.size); assertEquals(q.alerts.sortedByDescending { it.at }, q.alerts)
    }
}
