package tessera.core

import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.*

class TimelineTest {
    private val base = App("a", "A", 10_001, 1, 100, 100, mapOf(Access.CAMERA to Grant.Off))
    private fun events(was: App, now: App) = Timeline.between(Snapshot(1_000, listOf(was)), Snapshot(2_000, listOf(now)))

    /** The check that the build plan names for this step. */
    @Test fun `50 changes, all 50 appear once, and nothing else does`() {
        repeat(200) { seed ->
            val phone = Phone(Random(seed)); var last = phone.check(); val truth = ArrayList<Event>(); val found = ArrayList<Event>()
            repeat(50) {
                val expected = phone.change { phone.clock }
                val now = phone.check(); truth += expected(); found += Timeline.between(last, now); last = now
            }
            assertEquals(50, found.size, "seed $seed"); assertEquals(truth, found, "seed $seed")
        }
    }

    @Test fun `a quiet phone gives an empty timeline`() { val p = Phone(Random(1)); val s = p.check(); assertEquals(emptyList(), Timeline.between(s, p.check())) }

    /** Many changes between two checks: replaying what was found must lead from the first state to the last. */
    @Test fun `a late check still ends in the true state`() = repeat(200) { seed ->
        val phone = Phone(Random(seed), 40); val first = phone.check()
        repeat(60) { phone.change { phone.clock } }
        val last = phone.check(); val seen = Timeline.between(first, last)
        val names = first.apps.keys.toMutableSet(); val access = first.apps.mapValues { it.value.access.toMutableMap() }
        for (e in seen) when (e.what) {
            What.INSTALLED -> assertTrue(names.add(e.pkg)); What.REMOVED -> assertTrue(names.remove(e.pkg))
            What.ACCESS -> { assertEquals(e.from, access.getValue(e.pkg)[e.access]); access.getValue(e.pkg)[e.access!!] = e.to!! }
            else -> {}
        }
        assertEquals(last.apps.keys, names)
        for (p in names) if (p in access) assertEquals(last.apps.getValue(p).access, access.getValue(p) as Map<Access, Grant>)
        assertEquals(seen.size, seen.distinct().size)
    }

    @Test fun `a change made and undone between two checks is not claimed`() = assertEquals(emptyList(), events(base, base.copy()))

    @Test fun `a check that was cut short never reports a removal`() {
        val two = Snapshot(1_000, listOf(base, base.copy(pkg = "b")))
        val cut = Snapshot(2_000, listOf(base), complete = false)
        assertEquals(emptyList(), Timeline.between(two, cut))
        val kept = cut.filledFrom(two)
        assertEquals(setOf("a", "b"), kept.apps.keys)
        assertEquals(listOf(What.REMOVED), Timeline.between(kept, Snapshot(3_000, listOf(base))).map { it.what })
    }

    @Test fun `removed and installed again is told from an update`() {
        assertEquals(listOf(What.REINSTALLED), events(base, base.copy(installedAt = 1_500, updatedAt = 1_500, version = 9)).map { it.what })
        assertEquals(listOf(What.UPDATED), events(base, base.copy(updatedAt = 1_500, version = 2)).map { it.what })
    }

    @Test fun `an update that brings new access is marked`() {
        val e = events(base, base.copy(updatedAt = 1_500, access = base.access + (Access.CONTACTS to Grant(Level.ALLOWED)))).single { it.what == What.ACCESS }
        assertTrue(e.withUpdate && e.isNewRequest && e.isGain && !e.exact); assertEquals(2_000, e.at)
    }

    @Test fun `archiving is not a removal`() {
        assertEquals(listOf(What.ARCHIVED), events(base, base.copy(archived = true, access = emptyMap())).map { it.what })
        assertEquals(listOf(What.RESTORED), events(base.copy(archived = true), base).map { it.what })
    }

    @Test fun `precise to approximate is a loss`() {
        fun a(precise: Boolean) = base.copy(access = mapOf(Access.LOCATION to Grant(Level.WHILE_IN_USE, precise)))
        val e = events(a(true), a(false)).single(); assertTrue(e.isLoss && !e.isGain)
    }
}
