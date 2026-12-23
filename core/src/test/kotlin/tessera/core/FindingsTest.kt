package tessera.core

import org.junit.jupiter.api.Test
import tessera.core.Findings.DAY
import tessera.core.Findings.MB
import kotlin.test.*

class FindingsTest {
    private val now = 400 * DAY
    private val always = Grant(Level.ALL_THE_TIME); private val on = Grant(Level.ALLOWED); private val inUse = Grant(Level.WHILE_IN_USE)
    private fun app(vararg g: Pair<Access, Grant>) = App("a", "A", 10_001, 1, 10 * DAY, 10 * DAY, mapOf(*g), source = Source.PLAY)
    private fun facts(kind: Kind? = null) = Facts(now, kinds = if (kind == null) emptyMap() else mapOf("a" to kind))
    private fun reasons(a: App, f: Facts) = Findings.of(a, f).map { it.reason to it.access }

    @Test fun `a torch with location is worth a look, a torch with camera is not`() {
        assertEquals(listOf(Reason.UNUSUAL_FOR_KIND to Access.LOCATION), reasons(app(Access.CAMERA to inUse, Access.LOCATION to inUse), facts(Kind.TORCH)))
        assertEquals(emptyList(), reasons(app(Access.CAMERA to inUse, Access.LOCATION to Grant.Off), facts(Kind.TORCH)))
    }

    @Test fun `without a kind nothing is called unusual`() {
        assertEquals(emptyList(), reasons(app(*Access.entries.map { it to on }.toTypedArray()), facts()))
        assertEquals(null, Kind.fromCategory(7)); assertEquals(Kind.GAME, Kind.fromCategory(0)); assertEquals(null, Kind.fromCategory(-1))
    }

    @Test fun `a wide Android category gets the benefit of the doubt`() {
        // "Social" may be a messenger, and "maps" may be a taxi or running app: neither is called unusual for what those need.
        for (c in 0..6) for (k in Kind.within(c)) for (a in Access.entries) if (k.expects(a)) assertEquals(emptyList(), reasons(app(a to inUse).copy(category = c), facts()))
        assertTrue((0..6).all { Kind.fromCategory(it) in Kind.within(it) }); assertTrue(Kind.within(7).isEmpty())
        // Once the person says which kind it is, only that kind counts.
        assertEquals(1, reasons(app(Access.CONTACTS to on).copy(category = 6), facts(Kind.SHOPPING)).size)
    }

    @Test fun `the person's own choice of kind wins over the app's`() {
        val a = app(Access.LOCATION to inUse).copy(category = 0)
        assertEquals(1, reasons(a, facts()).size); assertEquals(0, reasons(a, facts(Kind.MAPS)).size)
    }

    @Test fun `location all the time is only ordinary for some kinds`() {
        assertEquals(listOf(Reason.ALL_THE_TIME_UNUSUAL to Access.LOCATION), reasons(app(Access.LOCATION to always), facts(Kind.TRAVEL)))
        assertEquals(emptyList(), reasons(app(Access.LOCATION to always), facts(Kind.MAPS)))
    }

    @Test fun `from a file with accessibility, and only from a file`() {
        val a = app().copy(powers = setOf(Power.ACCESSIBILITY))
        assertEquals(listOf(Reason.FILE_WITH_ACCESSIBILITY to null), reasons(a.copy(source = Source.FILE), facts()))
        for (s in Source.entries - Source.FILE) assertEquals(emptyList(), reasons(a.copy(source = s), facts()))
    }

    @Test fun `access added by an update counts while it is allowed`() {
        fun ev(what: What, at: Long, from: Grant, to: Grant, upd: Boolean) = Event(what, "a", "A", at, false, Access.CONTACTS, from, to, withUpdate = upd)
        val h = listOf(ev(What.ACCESS, 20, Grant.NotAsked, Grant.Off, true), ev(What.ACCESS, 30, Grant.Off, on, false))
        assertEquals(listOf(Reason.ADDED_BY_UPDATE to Access.CONTACTS), reasons(app(Access.CONTACTS to on), facts().copy(history = h)))
        assertEquals(emptyList(), reasons(app(Access.CONTACTS to Grant.Off), facts().copy(history = h)))
        assertEquals(emptyList(), reasons(app(Access.CONTACTS to on), facts().copy(history = h.map { it.copy(withUpdate = false) })))
        val again = h + Event(What.REINSTALLED, "a", "A", 40, true)
        assertEquals(emptyList(), reasons(app(Access.CONTACTS to on), facts().copy(history = again)))
    }

    @Test fun `unused needs a date, 30 full days and real activity`() {
        val a = app(Access.LOCATION to always); val f = facts(Kind.MAPS); val old = f.copy(lastOpened = mapOf("a" to now - 30 * DAY))
        assertEquals(emptyList(), reasons(a, f))
        assertEquals(emptyList(), reasons(a, f.copy(lastOpened = mapOf("a" to now - 30 * DAY + 1))))
        assertEquals(listOf(Reason.UNUSED_STILL_ACTIVE to null), reasons(a, old))
        assertEquals(emptyList(), reasons(a, f.copy(lastOpened = emptyMap())), "no record is not proof")
        assertEquals(emptyList(), reasons(a.copy(installedAt = now - DAY), old))
        val b = app()
        assertEquals(emptyList(), reasons(b, old))
        assertEquals(emptyList(), reasons(b, old.copy(week = mapOf("a" to DataUse(wifiReceived = 9 * MB)))))
        assertEquals(1, reasons(b, old.copy(week = mapOf("a" to DataUse(wifiReceived = 9 * MB, offScreenReceived = MB)))).size)
        assertEquals(emptyList(), reasons(a.copy(powers = setOf(Power.KEYBOARD)), old))
    }

    private fun off(sent: Long, received: Long = 0) = DataUse(wifiSent = sent, wifiReceived = received, offScreenSent = sent, offScreenReceived = received)

    @Test fun `sending much is ordinary for backup and photos`() {
        val f = facts(Kind.TORCH).copy(week = mapOf("a" to off(90 * MB, 30 * MB)))
        assertEquals(listOf(Reason.SENDS_MUCH to null), reasons(app(), f))
        assertEquals(emptyList(), reasons(app(), f.copy(kinds = mapOf("a" to Kind.BACKUP))))
        assertEquals(emptyList(), reasons(app(), f.copy(kinds = emptyMap())))
        assertEquals(emptyList(), reasons(app(), f.copy(week = mapOf("a" to off(49 * MB)))))
        assertEquals(emptyList(), reasons(app(), f.copy(week = mapOf("a" to off(90 * MB, 31 * MB)))))
    }

    @Test fun `a large transfer that the person watches is not a warning`() {
        val f = facts(Kind.TORCH).copy(week = mapOf("a" to DataUse(wifiSent = 20_000 * MB, wifiReceived = 500 * MB, offScreenSent = MB)))
        assertEquals(emptyList(), reasons(app(), f))
    }

    @Test fun `keep it stays quiet until something new`() {
        val a = app(Access.LOCATION to inUse); val f = facts(Kind.TORCH)
        val kept = f.copy(kept = mapOf("a" to Kept(a, Findings.of(a, f).toSet())))
        assertEquals(emptyList(), reasons(a, kept))
        assertEquals(1, reasons(a.copy(access = mapOf(Access.LOCATION to always)), kept).size)
        assertEquals(2, reasons(a.copy(access = a.access + (Access.SMS to on)), kept).size)
        assertEquals(emptyList(), reasons(a.copy(access = a.access + (Access.SMS to Grant.Off)), kept))
        assertEquals(listOf(Reason.SENDS_MUCH to null), reasons(a, kept.copy(week = mapOf("a" to off(90 * MB)))))
    }

    @Test fun `apps that are off, archived or part of the phone are left alone`() {
        val a = app(Access.LOCATION to always)
        for (x in listOf(a.copy(enabled = false), a.copy(archived = true), a.copy(system = true))) assertEquals(emptyList(), reasons(x, facts(Kind.GAME)))
    }

    @Test fun `watch rules`() {
        val a = app(Access.MICROPHONE to inUse).copy(installedAt = 0)
        val gain = Event(What.ACCESS, "a", "A", 8 * DAY, false, Access.MICROPHONE, Grant.Off, inUse)
        val loss = gain.copy(from = inUse, to = Grant.Off)
        fun rule(w: WatchRule.Who, gets: Boolean = true) = WatchRule(w, gets, Access.MICROPHONE)
        assertTrue(rule(WatchRule.Who.ANY_APP).matches(gain, a, null)); assertFalse(rule(WatchRule.Who.ANY_APP).matches(loss, a, null))
        assertTrue(rule(WatchRule.Who.ANY_APP, false).matches(loss, a, null))
        assertFalse(rule(WatchRule.Who.NEW_APP).matches(gain, a, null)); assertTrue(rule(WatchRule.Who.NEW_APP).matches(gain.copy(at = 6 * DAY), a, null))
        assertFalse(rule(WatchRule.Who.UNUSED_APP).matches(gain, a, null)); assertTrue(rule(WatchRule.Who.UNUSED_APP).matches(gain.copy(at = 30 * DAY + 1), a, mapOf("a" to 1L)))
        assertFalse(rule(WatchRule.Who.UNUSED_APP).matches(gain.copy(at = 30 * DAY), a, emptyMap()))
        assertTrue(rule(WatchRule.Who.NEW_APP).matches(Event(What.INSTALLED, "a", "A", 0, true), a, null))
        assertFalse(WatchRule(WatchRule.Who.ANY_APP, true, Access.CAMERA).matches(gain, a, null))
    }
}
