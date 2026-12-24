package tessera.core

enum class Reason { FILE_WITH_ACCESSIBILITY, ADDED_BY_UPDATE, UNUSUAL_FOR_KIND, ALL_THE_TIME_UNUSUAL, UNUSED_STILL_ACTIVE, SENDS_MUCH }

/** One "Worth a look" fact. It names what is true and never what the app intends. */
data class Finding(val pkg: String, val reason: Reason, val access: Access? = null)

/** What the person decided when they chose "Keep it": the app as it was then, and the reasons they saw. */
data class Kept(val app: App, val reasons: Set<Finding>)

/** Null fields mean the fact isn't known, for example because usage access is off. An unknown fact never warns. */
data class Facts(
    val now: Long,
    val lastOpened: Map<String, Long>? = null,
    /** Data over the last 7 days. Only apps with an ID of their own, since a shared ID can't be pinned on one app. */
    val week: Map<String, DataUse>? = null,
    val kinds: Map<String, Kind> = emptyMap(),
    val history: List<Event> = emptyList(),
    val kept: Map<String, Kept> = emptyMap(),
    val unusedDays: Int = Findings.UNUSED_DAYS,
)

object Findings {
    const val DAY = 86_400_000L
    const val UNUSED_DAYS = 30
    const val MB = 1_000_000L
    /**
     * "Far more sent than received, while not in use": at least this much in a week, and at least three times what came
     * in. Only off-screen data counts. Someone who copies a film to their TV or car sends a lot too, but sees it happen,
     * and Android's counters can't tell a home network from the internet.
     */
    const val SENT_FLOOR = 50 * MB
    const val SENT_RATIO = 3

    /** What the person said the app is for, or everything its Android category may stand for. Empty means nobody knows. */
    fun kindsOf(app: App, facts: Facts): Set<Kind> = facts.kinds[app.pkg]?.let(::setOf) ?: Kind.within(app.category)

    fun of(app: App, facts: Facts): List<Finding> {
        if (!app.enabled || app.archived) return emptyList()
        val out = ArrayList<Finding>()
        if (app.source == Source.FILE && Power.ACCESSIBILITY in app.powers) out += Finding(app.pkg, Reason.FILE_WITH_ACCESSIBILITY)
        // Apps that came with the phone can't be judged by kind or by when they were opened.
        if (!app.system) {
            for (a in addedByUpdate(app, facts.history)) out += Finding(app.pkg, Reason.ADDED_BY_UPDATE, a)
            val kinds = kindsOf(app, facts)
            if (kinds.isNotEmpty()) {
                for (a in Access.entries) if (app.grant(a).isOn && kinds.none { it.expects(a) }) out += Finding(app.pkg, Reason.UNUSUAL_FOR_KIND, a)
                if (app.grant(Access.LOCATION).level == Level.ALL_THE_TIME && kinds.any { it.expects(Access.LOCATION) } && kinds.none { it.alwaysLocation })
                    out += Finding(app.pkg, Reason.ALL_THE_TIME_UNUSUAL, Access.LOCATION)
                val use = facts.week?.get(app.pkg)
                if (use != null && kinds.none { it.sendsMuch } && use.offScreenSent >= SENT_FLOOR && use.offScreenSent >= SENT_RATIO * use.offScreenReceived)
                    out += Finding(app.pkg, Reason.SENDS_MUCH)
            }
            if (unusedButActive(app, facts)) out += Finding(app.pkg, Reason.UNUSED_STILL_ACTIVE)
        }
        val kept = facts.kept[app.pkg] ?: return out
        return if (hasGained(kept.app, app)) out else out.filter { it !in kept.reasons }
    }

    fun all(snapshot: Snapshot, facts: Facts) = snapshot.apps.values.sortedBy { it.pkg }.flatMap { of(it, facts) }

    /** Access the app first asked for in an update, and that is allowed now. */
    private fun addedByUpdate(app: App, history: List<Event>): List<Access> {
        val mine = history.filter { it.pkg == app.pkg }.sortedBy { it.at }
        // A fresh install starts the story again.
        val start = mine.indexOfLast { it.what == What.INSTALLED || it.what == What.REINSTALLED }
        return mine.drop(start + 1).filter { it.isNewRequest && it.withUpdate }.mapNotNull { it.access }.distinct().filter { app.grant(it).isOn }
    }

    /**
     * True only with a date to show for it. Android forgets, so no record of an app being opened is not proof that
     * it wasn't: on one tested phone most apps had none.
     */
    fun isUnused(app: App, lastOpened: Map<String, Long>?, now: Long, days: Int = UNUSED_DAYS): Boolean {
        val at = lastOpened?.get(app.pkg) ?: return false
        return now - maxOf(at, app.installedAt) >= days * DAY
    }

    private fun unusedButActive(app: App, facts: Facts): Boolean {
        // Keyboards and services work without being opened.
        if (app.powers.isNotEmpty() || !isUnused(app, facts.lastOpened, facts.now, facts.unusedDays)) return false
        return app.grant(Access.LOCATION).level == Level.ALL_THE_TIME || (facts.week?.get(app.pkg)?.offScreen ?: 0L) >= MB
    }

    fun hasGained(before: App, now: App) =
        now.powers.any { it !in before.powers } || Access.entries.any { now.grant(it).isMoreThan(before.grant(it)) }
}

/** An alert the person set up: "When any app gets microphone". */
data class WatchRule(val who: Who, val gets: Boolean, val access: Access) {
    enum class Who { ANY_APP, NEW_APP, UNUSED_APP }

    /** [app] is null when the app is gone. */
    fun matches(e: Event, app: App?, lastOpened: Map<String, Long>?, days: Int = Findings.UNUSED_DAYS): Boolean {
        val hit = when {
            // A new app can already hold access the first time it is seen.
            e.what == What.INSTALLED -> gets && app != null && app.grant(access).isOn
            e.access != access -> false
            gets -> e.isGain
            else -> e.isLoss
        }
        if (!hit || app == null) return false
        return when (who) {
            Who.ANY_APP -> true
            Who.NEW_APP -> e.at - app.installedAt < NEW_DAYS * Findings.DAY
            Who.UNUSED_APP -> Findings.isUnused(app, lastOpened, e.at, days)
        }
    }

    companion object { const val NEW_DAYS = 7 }
}
