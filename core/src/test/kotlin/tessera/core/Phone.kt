package tessera.core

import kotlin.random.Random

/** A make-believe phone. It changes, writes down the truth, and lets a check read it, so that a test can compare the two. */
class Phone(private val rnd: Random, start: Int = 120) {
    var clock = 1_000_000L; private set
    val apps = LinkedHashMap<String, App>()
    private var serial = 0

    init { repeat(start) { put() } }

    private fun put(): App {
        val n = serial++
        val a = App("app.n$n", "App $n", 10_000 + n, 1, clock, clock, Access.entries.associateWith { Grant(levels(it).random(rnd)) })
        apps[a.pkg] = a; return a
    }

    private fun levels(a: Access) = when (a) {
        Access.LOCATION -> listOf(Level.NOT_ASKED, Level.OFF, Level.WHILE_IN_USE, Level.ALL_THE_TIME)
        Access.CAMERA, Access.MICROPHONE -> listOf(Level.NOT_ASKED, Level.OFF, Level.WHILE_IN_USE)
        Access.PHOTOS -> listOf(Level.NOT_ASKED, Level.OFF, Level.PICKED_ONLY, Level.ALLOWED)
        else -> listOf(Level.NOT_ASKED, Level.OFF, Level.ALLOWED)
    }

    fun pass(ms: Long = rnd.nextLong(1_000, 900_000)) { clock += ms }

    /** Makes one change and returns the one event that should appear for it. [seenAt] is when the next check runs. */
    fun change(seenAt: () -> Long): () -> Event {
        pass()
        val a = apps.values.random(rnd)
        return when (rnd.nextInt(5)) {
            0 -> { val n = put(); { Event(What.INSTALLED, n.pkg, n.label, n.installedAt, true) } }
            1 -> { val u = a.copy(version = a.version + 1, updatedAt = clock); apps[a.pkg] = u; { Event(What.UPDATED, u.pkg, u.label, u.updatedAt, true) } }
            2 -> { apps -= a.pkg; { Event(What.REMOVED, a.pkg, a.label, seenAt(), false) } }
            3 -> {
                val p = Power.entries.random(rnd); val on = p !in a.powers
                apps[a.pkg] = a.copy(powers = if (on) a.powers + p else a.powers - p)
                ;{ Event(if (on) What.POWER_ON else What.POWER_OFF, a.pkg, a.label, seenAt(), false, power = p) }
            }
            else -> {
                val x = Access.entries.random(rnd); val from = a.grant(x)
                val to = Grant(levels(x).filter { it != from.level }.random(rnd))
                apps[a.pkg] = a.copy(access = a.access + (x to to))
                ;{ Event(What.ACCESS, a.pkg, a.label, seenAt(), false, x, from, to) }
            }
        }
    }

    fun check(): Snapshot { pass(); return Snapshot(clock, apps.toMap()) }
}
