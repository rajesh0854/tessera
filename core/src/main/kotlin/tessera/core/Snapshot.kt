package tessera.core

/** Access that reaches further than a permission and has its own page in Android's settings. */
enum class Power { ACCESSIBILITY, NOTIFICATIONS, KEYBOARD, DEVICE_ADMIN }

/** Where an app came from. UNKNOWN is shown as unknown and never raises a warning. */
enum class Source { PLAY, OTHER_STORE, FILE, PREINSTALLED, UNKNOWN }

data class App(
    val pkg: String,
    val label: String,
    val uid: Int,
    val version: Long,
    /** Android's own record of the two moments, in milliseconds. */
    val installedAt: Long,
    val updatedAt: Long,
    val access: Map<Access, Grant> = emptyMap(),
    val powers: Set<Power> = emptySet(),
    val source: Source = Source.UNKNOWN,
    val system: Boolean = false,
    val enabled: Boolean = true,
    /** Android 15 can archive an app: its icon and data stay, the app itself is gone. */
    val archived: Boolean = false,
    /** ApplicationInfo.category, or -1 when the app doesn't say. */
    val category: Int = -1,
    /** It has an icon in the app drawer, or is one people open some other way. */
    val hasIcon: Boolean = true,
    /** The name of the store or app that installed it, when Android gives one. */
    val store: String = "",
) {
    /** Hundreds of parts of Android count as apps too. Lists show the ones people can recognise. */
    val isShown get() = !system || hasIcon
    val accessCount get() = Access.entries.count { grant(it).isOn }

    fun grant(a: Access) = access[a] ?: Grant.NotAsked
}

/**
 * Everything read in one check.
 * [complete] is false when Android cut the read short. Such a check never reports a removal,
 * because an app that is missing from it may still be there.
 */
data class Snapshot(val takenAt: Long, val apps: Map<String, App>, val complete: Boolean = true) {
    constructor(takenAt: Long, apps: Collection<App>, complete: Boolean = true) : this(takenAt, apps.associateBy { it.pkg }, complete)

    /** This check, with apps kept from [before] when it was cut short, so the next comparison starts from what is known. */
    fun filledFrom(before: Snapshot?) = if (complete || before == null) this else Snapshot(takenAt, before.apps + apps, true)
}

enum class What { INSTALLED, REINSTALLED, UPDATED, REMOVED, ARCHIVED, RESTORED, TURNED_OFF, TURNED_ON, ACCESS, POWER_ON, POWER_OFF }

/**
 * One line in the timeline.
 * [exact] is true when [at] is Android's own time. Otherwise [at] is when the app noticed, and the screen says "Seen".
 */
data class Event(
    val what: What, val pkg: String, val label: String, val at: Long, val exact: Boolean,
    val access: Access? = null, val from: Grant? = null, val to: Grant? = null, val power: Power? = null,
    /** The change arrived in the same check as an update or a new install of the app. */
    val withUpdate: Boolean = false,
) {
    /** The app can now do more than before. */
    val isGain get() = what == What.POWER_ON || (what == What.ACCESS && to!!.isMoreThan(from!!))
    val isLoss get() = what == What.POWER_OFF || (what == What.ACCESS && from!!.isMoreThan(to!!))
    /** The app started asking for something it never asked for. It may not be allowed yet. */
    val isNewRequest get() = what == What.ACCESS && from!!.level == Level.NOT_ASKED && to!!.level != Level.NOT_ASKED
}

/** Compares two checks. A change that was made and undone between them leaves no trace, and none is claimed. */
object Timeline {
    fun between(old: Snapshot, new: Snapshot): List<Event> {
        val out = ArrayList<Event>()
        for (now in new.apps.values) {
            val was = old.apps[now.pkg]
            if (was == null) out += Event(What.INSTALLED, now.pkg, now.label, now.installedAt, true)
            else compare(was, now, new.takenAt, out)
        }
        if (new.complete) for (was in old.apps.values) if (was.pkg !in new.apps)
            out += Event(What.REMOVED, was.pkg, was.label, new.takenAt, false)
        return out.sortedWith(compareBy({ it.at }, { it.pkg }, { it.what }))
    }

    private fun compare(was: App, now: App, seen: Long, out: MutableList<Event>) {
        fun add(what: What, at: Long = seen, exact: Boolean = false) { out += Event(what, now.pkg, now.label, at, exact) }
        if (now.archived != was.archived) { add(if (now.archived) What.ARCHIVED else What.RESTORED); return }
        val again = now.installedAt != was.installedAt
        val updated = !again && (now.updatedAt != was.updatedAt || now.version != was.version)
        if (again) add(What.REINSTALLED, now.installedAt, true)
        if (updated) add(What.UPDATED, now.updatedAt, now.updatedAt != was.updatedAt)
        if (now.enabled != was.enabled) add(if (now.enabled) What.TURNED_ON else What.TURNED_OFF)
        for (a in Access.entries) {
            val from = was.grant(a); val to = now.grant(a)
            if (from != to) out += Event(What.ACCESS, now.pkg, now.label, seen, false, a, from, to, withUpdate = updated || again)
        }
        for (p in Power.entries) if ((p in now.powers) != (p in was.powers))
            out += Event(if (p in now.powers) What.POWER_ON else What.POWER_OFF, now.pkg, now.label, seen, false, power = p, withUpdate = updated || again)
    }
}
