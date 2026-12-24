package tessera.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.random.Random
import kotlin.test.*

class StoreTest {
    @TempDir lateinit var dir: File
    private val strange = "Tab\there, new\nline, back\\slash\\t, \"quote\", ₹ हिन्दी 🙂 |=,~:"

    @Test fun `everything comes back as it was saved`() = repeat(30) { seed ->
        val s = Store(File(dir, "s$seed")); val phone = Phone(Random(seed), 60)
        val truth = List(40) { phone.change { phone.clock }() }
        val snap = phone.check().let { x -> Snapshot(x.takenAt, x.apps.values.mapIndexed { i, a -> if (i == 0) a.copy(label = strange, store = strange, archived = true, enabled = false) else a }) }
        s.save(snap); assertEquals(snap, s.snapshot())
        s.add(truth); assertEquals(truth.sortedBy { it.at }, s.events())
        val a = snap.apps.values.first(); val why = setOf(Finding(a.pkg, Reason.SENDS_MUCH), Finding(a.pkg, Reason.UNUSUAL_FOR_KIND, Access.SMS))
        s.keep(a, why); assertEquals(mapOf(a.pkg to Kept(a, why)), s.kept()); s.unkeep(a.pkg); assertEquals(emptyMap(), s.kept())
        s.setKind(a.pkg, Kind.TORCH); assertEquals(mapOf(a.pkg to Kind.TORCH), s.kinds()); s.setKind(a.pkg, null); assertEquals(emptyMap(), s.kinds())
        val rules = listOf(SavedRule(WatchRule(WatchRule.Who.NEW_APP, true, Access.CAMERA), 5), SavedRule(WatchRule(WatchRule.Who.ANY_APP, false, Access.NEARBY), 6, false))
        s.save(rules); assertEquals(rules, s.rules())
        val p = Prefs("GRID", "DARK", true, true, true, true, false, false, false, 99, 90, CleanRules(setOf(Clutter.LARGE, Clutter.COPIES), Alike.LOOSE, 1, 500, 12), false, true, 7_000_000_000, 5); s.save(p); assertEquals(p, s.prefs())
        s.save(Prefs(clean = CleanRules(emptySet()))); assertEquals(emptySet(), s.prefs().clean.kinds)
        val prints = mapOf("i1:20" to Print(-5, 7.25f), "i2:9" to Print(null)); s.savePrints(prints); assertEquals(prints, s.prints()); s.saveDigests(mapOf("v1:3" to "ab")); assertEquals(mapOf("v1:3" to "ab"), s.digests())
    }

    @Test fun `a new or damaged store starts from the defaults`() {
        val s = Store(File(dir, "none")); assertNull(s.snapshot()); assertEquals(emptyList(), s.events()); assertEquals(Prefs(), s.prefs())
        for (n in listOf("snapshot", "events", "kept", "kinds", "rules", "prefs")) { File(dir, "none").mkdirs(); File(dir, "none/$n").writeText("garbage\u0000\t|=\nmore") }
        assertNull(s.snapshot()); assertEquals(emptyList(), s.events()); assertEquals(emptyMap(), s.kept()); assertEquals(emptyList(), s.rules()); assertEquals(Prefs(), s.prefs())
    }

    @Test fun `a cut file is known to be cut`() {
        val s = Store(dir); s.save(Phone(Random(1), 20).check())
        val f = File(dir, "snapshot"); f.writeText(f.readLines().take(12).joinToString("\n")); assertFalse(s.snapshot()!!.complete)
    }

    @Test fun `forgetting keeps rules and looks`() {
        val s = Store(dir); val x = Phone(Random(1), 5).check(); s.save(x); s.save(Prefs(design = "MOSAIC")); s.save(listOf(SavedRule(WatchRule(WatchRule.Who.ANY_APP, true, Access.CAMERA), 1)))
        s.add(listOf(Event(What.INSTALLED, "a", "A", 1, true))); s.forget()
        assertNull(s.snapshot()); assertEquals(emptyList(), s.events()); assertEquals("MOSAIC", s.prefs().design); assertEquals(1, s.rules().size)
    }
}

class CheckerTest {
    @TempDir lateinit var dir: File
    private val on = Grant(Level.WHILE_IN_USE)
    private fun app(pkg: String, vararg g: Pair<Access, Grant>) = App(pkg, pkg.uppercase(), 1, 1, 10, 10, mapOf(*g))

    @Test fun `the first check only remembers`() {
        val o = Checker(Store(dir)).check(Snapshot(100, listOf(app("a", Access.CAMERA to on))), null)
        assertTrue(o.first && o.events.isEmpty() && o.alerts.isEmpty())
    }

    /** The 50-change test again, now through the files, as the real app runs it. */
    @Test fun `50 changes through the store, each told once`() = repeat(20) { seed ->
        val s = Store(File(dir, "$seed")); val phone = Phone(Random(seed), 80); Checker(s).check(phone.check(), null)
        val truth = List(50) { val e = phone.change { phone.clock }; val now = phone.check(); val o = Checker(s).check(now, null); val x = e(); assertEquals(listOf(x), o.events); x }
        assertEquals(truth.sortedBy { it.at }, s.events())
        assertEquals(emptyList(), Checker(s).check(phone.check(), null).events)
    }

    @Test fun `alerts follow the switches`() {
        val s = Store(dir); val c = Checker(s); c.check(Snapshot(100, listOf(app("a", Access.CAMERA to Grant.Off))), null)
        val next = Snapshot(200, listOf(app("a", Access.CAMERA to on), app("b", Access.SMS to Grant(Level.ALLOWED))))
        assertEquals(listOf("a", "b"), Checker(s).check(next, null).alerts.map { it.pkg }.sorted())
        assertEquals(emptyList(), c.check(next.copy(takenAt = 300), null).alerts)
        s.save(Prefs(alertNewApps = false, alertAccess = false)); assertEquals(emptyList(), c.check(Snapshot(400, listOf(app("a", Access.CAMERA to on, Access.SMS to on), app("b"), app("c"))), null).alerts)
        s.save(listOf(SavedRule(WatchRule(WatchRule.Who.ANY_APP, false, Access.SMS), 1)))
        val o = c.check(Snapshot(500, listOf(app("a", Access.CAMERA to on), app("b"), app("c"))), null)
        assertEquals("a", o.alerts.single().pkg); assertEquals(Access.SMS, o.alerts.single().rule!!.access)
    }

    @Test fun `a loss alone is written down and not alerted`() {
        val s = Store(dir); Checker(s).check(Snapshot(100, listOf(app("a", Access.CAMERA to on))), null)
        val o = Checker(s).check(Snapshot(200, listOf(app("a", Access.CAMERA to Grant.Off))), null)
        assertEquals(1, o.events.size); assertEquals(emptyList(), o.alerts)
    }

    @Test fun `parts of Android stay out, but a built-in app that gains access is told`() {
        fun sys(pkg: String, icon: Boolean, v: Long, g: Grant) = App(pkg, pkg, 1, v, 1, v, mapOf(Access.CAMERA to g), system = true, hasIcon = icon)
        val s = Store(dir); Checker(s).check(Snapshot(100, listOf(sys("part", false, 1, Grant.Off), sys("camera", true, 1, Grant.Off))), null)
        val o = Checker(s).check(Snapshot(200, listOf(sys("part", false, 2, on), sys("camera", true, 2, on))), null)
        assertEquals(listOf("camera" to What.ACCESS), o.events.map { it.pkg to it.what })
    }

    @Test fun `a cut read or a cut file never invents removals`() {
        val s = Store(dir); Checker(s).check(Snapshot(100, listOf(app("a"), app("b"))), null)
        assertEquals(emptyList(), Checker(s).check(Snapshot(200, listOf(app("a")), complete = false), null).events)
        assertEquals(setOf("a", "b"), s.snapshot()!!.apps.keys)
        val f = File(dir, "snapshot"); f.writeText(f.readLines().take(2).joinToString("\n"))
        assertEquals(emptyList(), Checker(s).check(Snapshot(300, listOf(app("a"), app("b"), app("c"))), null).events)
    }

    @Test fun `the week counts each app once`() {
        fun e(p: String, at: Long, a: Grant, b: Grant) = Event(What.ACCESS, p, p, at, false, Access.CAMERA, a, b)
        val w = Weekly.of(listOf(e("a", 5, on, Grant.Off), e("a", 6, Grant.Off, on), e("a", 7, on, Grant.Off), e("b", 99, on, Grant.Off), Event(What.INSTALLED, "c", "c", 5, true)), 5, 50)
        assertEquals(listOf("a"), w.canDoLess); assertEquals(listOf("a"), w.canDoMore); assertEquals(listOf("c"), w.newApps); assertEquals(emptyList(), w.removed)
    }

    @Test fun `an app can't put a formula into the spreadsheet`() =
        assertEquals("'=HYPERLINK(1),\"a,b\",\"say \"\"hi\"\"\",5\r\n", Csv.of(listOf(listOf("=HYPERLINK(1)", "a,b", "say \"hi\"", 5))))
}
