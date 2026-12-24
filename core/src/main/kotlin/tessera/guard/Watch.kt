package tessera.guard

import tessera.core.App
import tessera.core.Power
import tessera.core.Source

/** What the parent lets the family know. Everything can be switched off, and nothing else is ever sent. */
data class Sharing(
    val battery: Boolean = true, val batteryAt: Int = 15,
    val unused: Boolean = true, val unusedHours: Int = 12,
    val calls: Boolean = true, val callRules: CallRules = CallRules(),
    val fileApps: Boolean = true, val screenApps: Boolean = true, val everyApp: Boolean = false,
    /** Battery, last used and "phone is on", for the family's own screen. */
    val status: Boolean = true,
)

/** What one check on the parent's phone saw. Null means Android didn't say. */
data class Seen(val at: Long, val battery: Int?, val charging: Boolean, val lastUsed: Long?, val apps: Map<String, App>?)

/** What the last checks left behind, so that nothing is told twice. */
data class Memory(val toldLow: Boolean = false, val toldUnused: Long = 0, val apps: Map<String, App>? = null, val lastStatus: Long = 0, val lastStatusBattery: Int = -1, val callsTold: Map<String, Long> = emptyMap(), val lastUsed: Long = 0)

/** Decides what to tell the family. It is given facts and changes nothing, so every rule can be tested on any computer. */
object Watch {
    const val HOUR = 3_600_000L
    /** The battery has to rise this far above the limit before a new warning, or one that hovers would warn again and again. */
    const val RISE = 5
    /** A status goes out this often even when nothing changed. The family's phone takes silence for a phone that is off. */
    const val STATUS_EVERY = 1 * HOUR
    const val SAME_CALLER = 1 * HOUR

    data class Told(val notes: List<Note>, val memory: Memory)

    fun check(s: Seen, share: Sharing, m: Memory): Told {
        val out = ArrayList<Note>(); var toldLow = m.toldLow; var toldUnused = m.toldUnused; var status = m.lastStatus; var statusBattery = m.lastStatusBattery
        val b = s.battery
        if (b != null) { if (s.charging || b >= share.batteryAt + RISE) toldLow = false
            if (share.battery && !s.charging && b <= share.batteryAt && !toldLow) { out += Note(Say.LOW, s.at, with = mapOf("battery" to "$b")); toldLow = true } }
        val used = s.lastUsed
        // The moment of last use names the quiet stretch: one stretch, one note, however many checks fall into it.
        if (share.unused && used != null && used > 0 && used <= s.at && s.at - used >= share.unusedHours * HOUR && toldUnused != used) { out += Note(Say.UNUSED, s.at, with = mapOf("used" to "$used", "hours" to "${(s.at - used) / HOUR}")); toldUnused = used }
        // The first list is only remembered. What was there before isn't news.
        if (s.apps != null && m.apps != null) for (a in s.apps.values.sortedBy { it.pkg }) { val was = m.apps[a.pkg]; val new = was == null && !a.system
            val why = when { share.screenApps && Power.ACCESSIBILITY in a.powers && (was == null || Power.ACCESSIBILITY !in was.powers) -> "screen"; new && share.fileApps && a.source == Source.FILE -> "file"; new && share.everyApp -> "new"; else -> null }
            if (why != null) out += Note(Say.APP, s.at, with = mapOf("app" to a.label, "why" to why)) }
        if (share.status && (s.at - status >= STATUS_EVERY || (b != null && kotlin.math.abs(b - statusBattery) >= 10) || (used != null && m.lastUsed == 0L) || out.isNotEmpty() || s.at < status)) { out += status(s); status = s.at; statusBattery = b ?: -1 }
        return Told(out, m.copy(toldLow = toldLow, toldUnused = toldUnused, apps = s.apps ?: m.apps, lastStatus = status, lastStatusBattery = statusBattery, lastUsed = used ?: m.lastUsed))
    }
    fun status(s: Seen) = Note(Say.STATUS, s.at, with = listOfNotNull(s.battery?.let { "battery" to "$it" }, "charging" to "${s.charging}", s.lastUsed?.let { "used" to "$it" }).toMap())

    /** When the next look has to happen for the quiet rule to be on time. Null when nothing needs one. */
    fun nextLook(lastUsed: Long?, share: Sharing, m: Memory): Long? = if (!share.unused || lastUsed == null || m.toldUnused == lastUsed) null else lastUsed + share.unusedHours * HOUR

    /** The same caller within the hour is one story. */
    fun call(c: Caller, at: Long, share: Sharing, m: Memory): Told {
        val who = "${c.sign}${c.region}${c.end}"; val before = m.callsTold.filterValues { at - it in 0 until SAME_CALLER }
        if (!share.calls || !Calls.counts(c, share.callRules) || who in before) return Told(emptyList(), m.copy(callsTold = before))
        return Told(listOf(Note(Say.CALL, at, with = listOfNotNull("sign" to c.sign.name, c.region?.let { "region" to it }, c.end.takeIf { it.isNotEmpty() }?.let { "end" to it }).toMap())), m.copy(callsTold = before + (who to at)))
    }
}

/** Something that happened on the parent's phone, as Android's own log has it. LIT and DARK are the screen, and OPENED also means that an app is back in front. */
data class Act(val at: Long, val what: What, val pkg: String = "") { enum class What { UNLOCKED, LOCKED, TOUCHED, OPENED, CLOSED, LIT, DARK } }

object Used {
    /** Nobody lets a phone ring this long. A call screen that stays up longer means that somebody answered. */
    const val ANSWERED = 90_000L

    /**
     * The last moment a person used the phone. A screen that lights up by itself for a message, an alarm or a missed call
     * doesn't count, and a call that was answered without unlocking does. [phoneApps] are the apps that show calls.
     * Null when nothing in [acts] tells.
     *
     * Many parents have no screen lock, and then Android never says that somebody unlocked. What tells then is how the screen
     * came on: an app that wasn't in front before means that the app lit it, and a screen that went dark again after exactly
     * [timeout] was touched by nobody, as when the power comes back. [lit] is the screen right now.
     */
    fun last(acts: List<Act>, now: Long, phoneApps: Set<String>, lit: Boolean = false, timeout: Long? = null): Long? {
        val all = acts.sortedBy { it.at }; val opened = all.filter { it.what == Act.What.OPENED }; val lights = all.filter { it.what == Act.What.LIT }
        var last: Long? = null; val open = HashMap<String, Long>(); fun used(t: Long) { if (t <= now && t > (last ?: 0)) last = t }
        var locked: Boolean? = null; var on: Boolean? = null; var onAt = 0L; var top: String? = null; var front: String? = null; var wakers = emptySet<String>(); var somebody = false
        fun leftAlone(until: Long) = timeout != null && until - onAt in timeout - 1500..timeout + 2500
        for (a in all) when (a.what) {
            Act.What.UNLOCKED -> { locked = false; somebody = true; used(a.at) }
            Act.What.LOCKED -> { if (locked == false) used(a.at); locked = true }
            Act.What.TOUCHED -> if (locked != true) { somebody = true; used(a.at) }
            Act.What.LIT -> { if (on != true) { onAt = a.at; somebody = false; val before = top
                wakers = opened.filter { it.pkg != before && (it.at - a.at in -3000L..1500L && before != null || it.pkg in phoneApps && it.at - a.at in -5000L..5000L) }.map { it.pkg }.toSet() }; on = true }
            Act.What.DARK -> { if (on == true && locked != true && (somebody || wakers.isEmpty() && !leftAlone(a.at))) used(a.at); on = false; top = front }
            Act.What.OPENED -> { if (a.pkg in phoneApps) open.putIfAbsent(a.pkg, a.at)
                val coming = on == false && lights.any { it.at - a.at in 0L..3000L }
                // Nobody opens an app on a dark screen, and what an app that lit the screen brings along isn't a person either.
                if (locked != true && !coming && on != false && a.pkg !in wakers && (on == null || a.pkg != top || somebody)) { somebody = true; used(a.at) }
                if (on != false) front = a.pkg }
            Act.What.CLOSED -> open.remove(a.pkg)?.let { if (a.at - it >= ANSWERED) used(a.at) }
        }
        for (t in open.values) if (now - t >= ANSWERED) used(now)
        if (lit && locked != true && (on != true || somebody || wakers.isEmpty() && timeout != null && now - onAt > timeout + 2500)) used(now)
        return last
    }
}

/** The family's side: what is known about one parent's phone, put together from the notes as they come in. */
data class Parent(
    val name: String, val phone: String = "", val joined: Boolean = false, val left: Boolean = false, val pausedUntil: Long? = null,
    val battery: Int? = null, val charging: Boolean = false, val used: Long? = null, val heard: Long = 0,
    val alerts: List<Note> = emptyList(), val seen: Set<String> = emptySet(), val after: Long = 0, val made: Long = 0, val toldSilent: Long = 0, val addedAt: Long = 0,
) {
    /** Whether the phone has been silent for too long. A pause is no silence, because the parent chose it. */
    fun isSilent(now: Long, hours: Int) = joined && !left && !isPaused(now) && heard > 0 && now - heard >= hours * Watch.HOUR
    fun isPaused(now: Long) = pausedUntil != null && (pausedUntil == FOREVER || now < pausedUntil)

    /** @param at the server's time for the note, which a wrong clock on the parent's phone can't move. */
    fun take(n: Note, at: Long): Parent {
        val p = copy(heard = maxOf(heard, at))
        return when (n.say) {
            Say.JOINED -> p.copy(joined = true, left = false, pausedUntil = null, name = p.name.ifEmpty { n["name"].orEmpty() })
            Say.STATUS -> p.copy(battery = n["battery"]?.toIntOrNull(), charging = n["charging"] == "true", used = n["used"]?.toLongOrNull())
            Say.PAUSED -> p.copy(pausedUntil = n["until"]?.toLongOrNull() ?: FOREVER)
            Say.RESUMED -> p.copy(pausedUntil = null)
            Say.LEFT -> p.copy(left = true, joined = false, pausedUntil = null, battery = null, used = null)
            Say.HELLO, Say.SEEN -> this
            else -> if (alerts.any { it.id == n.id }) p else p.copy(alerts = (listOf(n) + alerts).sortedByDescending { it.at }.take(MAX))
        }
    }
    companion object { const val FOREVER = -1L; const val MAX = 200 }
}
