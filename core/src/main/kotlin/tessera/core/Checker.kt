package tessera.core

/** Something to tell the person about, at most one for each app in a check. */
data class Alert(val pkg: String, val label: String, val events: List<Event>, val rule: WatchRule? = null) {
    val isNewApp get() = events.any { it.what == What.INSTALLED }
}

data class Outcome(val snapshot: Snapshot, val events: List<Event>, val alerts: List<Alert>, val first: Boolean)

/** One check: compare with the last one, remember what changed, and decide what is worth an alert. */
class Checker(private val store: Store) {
    fun check(read: Snapshot, lastOpened: Map<String, Long>?): Outcome = store.locked {
        val before = store.snapshot()
        val now = read.filledFrom(before)
        // Nothing can be compared with the first check, or with one that didn't survive on disk in full.
        val events = if (before == null || !before.complete) emptyList() else Timeline.between(before, now).filter { isForPeople(it, now.apps[it.pkg] ?: before.apps[it.pkg]) }
        // The timeline is saved first. If the phone stops in between, the change is found again and not lost.
        val known = store.events().toSet()
        val new = events.filter { it !in known }
        store.add(new); store.save(now)
        Outcome(now, new, alerts(new, now, lastOpened), before == null)
    }

    /** Parts of Android update all the time. For built-in apps with an icon, only a change in what they may do is told. */
    private fun isForPeople(e: Event, app: App?) = app != null && (!app.system || (app.isShown && (e.access != null || e.power != null)))

    private fun alerts(events: List<Event>, now: Snapshot, lastOpened: Map<String, Long>?): List<Alert> {
        val prefs = store.prefs(); val rules = store.rules().filter { it.on }
        return events.groupBy { it.pkg }.mapNotNull { (pkg, mine) ->
            val app = now.apps[pkg]
            val rule = rules.firstOrNull { r -> mine.any { r.rule.matches(it, app, lastOpened, prefs.unusedDays) } }?.rule
            val worth = mine.filter { (prefs.alertNewApps && it.what == What.INSTALLED) || (prefs.alertAccess && it.isGain) }
            if (rule == null && worth.isEmpty()) null else Alert(pkg, mine.first().label, worth.ifEmpty { mine }, rule)
        }
    }
}

/** The Sunday recap, from the timeline and the data counters. */
data class Week(val from: Long, val to: Long, val canDoLess: List<String>, val canDoMore: List<String>, val newApps: List<String>, val removed: List<String>)

object Weekly {
    fun of(events: List<Event>, from: Long, to: Long): Week {
        val e = events.filter { it.at in from until to }
        fun names(p: (Event) -> Boolean) = e.filter(p).map { it.pkg }.distinct()
        return Week(from, to, names { it.isLoss }, names { it.isGain }, names { it.what == What.INSTALLED }, names { it.what == What.REMOVED })
    }
}

/** The spreadsheet version of the report. */
object Csv {
    private fun cell(v: Any?): String {
        val s = (v ?: "").toString()
        // A spreadsheet runs a cell that starts like a formula, and an app chooses its own name.
        val safe = if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s
        return if (safe.any { it in ",\"\n\r" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun of(rows: List<List<Any?>>) = rows.joinToString("\r\n", postfix = "\r\n") { r -> r.joinToString(",") { cell(it) } }
}
