package tessera.probe

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import tessera.core.Access
import tessera.core.App
import tessera.core.DataTotals
import tessera.core.DataUse
import tessera.core.Level
import tessera.core.Power
import tessera.core.Snapshot
import tessera.core.Source
import tessera.reader.PhoneReader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Apps are written into [lines] as marks, not names, so the screen can show names and the saved report can leave them out. */
class Answer(val question: String, val lines: List<String>, val howToCheck: String? = null)

/** Every question from the build plan that only a real phone can answer. */
class Questions(private val context: Context) {
    private val reader = PhoneReader(context)
    private val clock = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
    private val day = SimpleDateFormat("d MMM", Locale.getDefault())

    private var labels: Map<String, String> = emptyMap()

    fun ask(): List<Answer> {
        val start = System.nanoTime()
        val s = reader.snapshot()
        val ms = (System.nanoTime() - start) / 1_000_000
        labels = s.apps.mapValues { it.value.label }
        return listOf(safely("This phone") { phone() }, safely("Can it see every app?") { apps(s, ms) }, safely("Who can use what?") { access(s) },
            safely("Can it tell a one-time permission from a lasting one?") { oneTime(s) }, safely("Can it see wider access?") { powers(s) },
            safely("Does it know where apps came from?") { sources(s) }, safely("Does it know when apps were last opened?") { opened(s) },
            safely("How far back does data use go?") { history() }, safely("Do the data totals match Android's own screen?") { totals(s) },
            safely("Do checks keep running?") { checks() })
    }

    private fun safely(q: String, body: () -> Answer): Answer =
        try { body() } catch (e: Exception) { Log.w("probe", q, e); Answer(q, listOf("Failed: ${e.javaClass.simpleName}")) }

    private fun phone() = reader.phone().let {
        Answer("This phone", listOf("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Security update: ${it.securityUpdate}", "Screen lock: ${yes(it.screenLock)}", "USB debugging: ${yes(it.usbDebugging)}"))
    }

    private fun apps(s: Snapshot, ms: Long): Answer {
        val all = s.apps.values
        return Answer("Can it see every app?", listOf("${all.size} apps, read in $ms ms", "${all.count { !it.system }} installed by you, ${all.count { it.system }} came with the phone",
            "Turned off: ${all.count { !it.enabled }}. Archived: ${all.count { it.archived }}", "Complete read: ${yes(s.complete)}"),
            "Open Settings, Apps, See all apps, and compare the number with system apps shown.")
    }

    private fun access(s: Snapshot): Answer {
        val lines = Access.entries.flatMap { a ->
            val on = s.apps.values.filter { !it.system && it.grant(a).isOn }.sortedBy { it.label.lowercase() }
            listOf("${name(a)}: ${on.size}") + on.map { "   ${mark(it.pkg)}: ${level(it, a)}" }
        }
        return Answer("Who can use what?", lines, "Open Settings, Privacy, Permission manager, and compare each list.")
    }

    private fun oneTime(s: Snapshot): Answer {
        val lines = s.apps.values.filter { !it.system && listOf(Access.LOCATION, Access.CAMERA, Access.MICROPHONE).any { a -> it.grant(a).isOn } }.sortedBy { it.label.lowercase() }.map { app ->
            val p = context.packageManager.getPackageInfo(app.pkg, PackageManager.GET_PERMISSIONS)
            val raw = listOf("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "CAMERA", "RECORD_AUDIO").mapNotNull { n ->
                val i = p.requestedPermissions?.indexOf("android.permission.$n") ?: -1
                if (i < 0) null else "$n flags=0x${Integer.toHexString(p.requestedPermissionsFlags!![i])} op=${AppOpsManager.permissionToOp("android.permission.$n")?.let { reader.opMode(it, app.uid, app.pkg) }}"
            }
            "${mark(app.pkg)}: ${raw.joinToString("; ")}"
        }
        return Answer("Can it tell a one-time permission from a lasting one?", lines.ifEmpty { listOf("No app holds location, camera or microphone yet.") },
            "Set one app to \"Only this time\" and another to \"While using the app\". If their lines look the same, the answer is no.")
    }

    private fun powers(s: Snapshot): Answer {
        val named = Power.entries.map { p -> "${name(p)}: ${s.apps.values.filter { p in it.powers }.joinToString { mark(it.pkg) }.ifEmpty { "none" }}" }
        val extra = listOf(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW to "Appear on top", "android:request_install_packages" to "Install unknown apps",
            "android:manage_external_storage" to "All files", AppOpsManager.OPSTR_GET_USAGE_STATS to "Usage access").map { (op, label) ->
            val modes = s.apps.values.filter { !it.system }.groupingBy { reader.opMode(op, it.uid, it.pkg) }.eachCount()
            "$label, answers Android gave: ${modes.entries.joinToString { "${it.key ?: "refused"} for ${it.value} apps" }}"
        }
        return Answer("Can it see wider access?", named + extra, "Compare with Settings, Apps, Special app access.")
    }

    private fun sources(s: Snapshot): Answer {
        val mine = s.apps.values.filter { !it.system }
        return Answer("Does it know where apps came from?", Source.entries.map { x -> "${x.name.lowercase().replace('_', ' ')}: ${mine.count { it.source == x }}" } +
            mine.filter { it.source != Source.PLAY }.sortedBy { it.label.lowercase() }.map { "   ${mark(it.pkg)}: ${it.source.name.lowercase().replace('_', ' ')}" })
    }

    private fun opened(s: Snapshot): Answer {
        val q = "Does it know when apps were last opened?"
        val opened = reader.lastOpened() ?: return Answer(q, listOf(NEEDS_ACCESS))
        val mine = s.apps.values.filter { !it.system }.sortedBy { opened[it.pkg] ?: 0 }
        return Answer(q, listOf("${mine.count { it.pkg in opened }} of ${mine.size} have a time") + mine.map { a -> "   ${mark(a.pkg)}: ${opened[a.pkg]?.let { clock.format(Date(it)) } ?: "no record"}" },
            "Open one app now, come back, run the checks again and look for its time.")
    }

    private fun history(): Answer {
        val q = "How far back does data use go?"
        if (!reader.hasUsageAccess()) return Answer(q, listOf(NEEDS_ACCESS))
        val lines = (0..34).map { ago ->
            val from = midnight(ago); val to = if (ago == 0) System.currentTimeMillis() else midnight(ago - 1)
            val rows = reader.data(from, to).orEmpty()
            "${day.format(Date(from))}: ${size(rows.sumOf { it.received + it.sent })}, ${rows.map { it.uid }.distinct().size} apps"
        }
        return Answer(q, lines, "The first day with data, counted back from today, is how far the 30-day view can reach on this phone.")
    }

    private fun totals(s: Snapshot): Answer {
        val q = "Do the data totals match Android's own screen?"
        val from = Calendar.getInstance().apply { timeInMillis = midnight(0); set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
        val rows = reader.data(from, System.currentTimeMillis()) ?: return Answer(q, listOf(NEEDS_ACCESS))
        val lines = DataTotals.of(rows, s.apps.values).take(25).map { e ->
            val who = when { e.uid == DataTotals.REMOVED_APPS -> "Removed apps"; e.uid == DataTotals.HOTSPOT -> "Hotspot"; e.pkgs.isEmpty() -> "Android ID ${e.uid}"
                e.pkgs.size > 3 -> "${e.pkgs.size} apps sharing one ID"; else -> e.pkgs.joinToString(" + ") { mark(it) } }
            "$who: ${line(e.use)}"
        }
        return Answer(q, listOf("Since ${day.format(Date(from))}") + lines, "Open Settings, Network and internet, app data usage, choose this month, and compare. Goal: within 2%.")
    }

    private fun checks(): Answer {
        val c = CheckJob.read(context)
        val q = "Do checks keep running?"
        if (c.size < 2) return Answer(q, listOf(if (CheckJob.isOn(context)) "Test is on. ${c.size} checks so far. Come back tomorrow." else "Test is off. Start it below, then leave the phone alone for a day."))
        val gaps = c.zipWithNext { a, b -> (b.at - a.at) / 60_000 }.sorted()
        return Answer(q, listOf("${c.size} checks from ${clock.format(Date(c.first().at))} to ${clock.format(Date(c.last().at))}",
            "Usual gap: ${gaps[gaps.size / 2]} min. Longest gap: ${gaps.last()} min", "Gaps over 1 hour: ${gaps.count { it > 60 }}. Over 6 hours: ${gaps.count { it > 360 }}",
            "Battery groups seen: ${c.map { it.bucket }.distinct().sorted().joinToString()} (10 active, 20 working set, 30 frequent, 40 rare, 45 restricted)",
            "Last check: ${(System.currentTimeMillis() - c.last().at) / 60_000} min ago"))
    }

    private fun midnight(daysAgo: Int) = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.DAY_OF_YEAR, -daysAgo)
    }.timeInMillis

    private fun line(u: DataUse) = "${size(u.total)} (Wi-Fi ${size(u.wifiReceived + u.wifiSent)}, mobile ${size(u.mobileReceived + u.mobileSent)}, sent ${size(u.sent)}, off screen ${size(u.offScreen)})"
    private fun level(app: App, a: Access): String = app.grant(a).let { g ->
        when (g.level) { Level.ALL_THE_TIME -> "all the time"; Level.WHILE_IN_USE -> "while in use"; Level.PICKED_ONLY -> "only picked photos"; else -> "allowed" } + if (a == Access.LOCATION && !g.precise) ", approximate" else ""
    }

    companion object {
        const val NEEDS_ACCESS = "Needs usage access. Allow it with the button below."
        fun size(b: Long) = when { b >= 1_000_000_000 -> String.format(Locale.US, "%.2f GB", b / 1e9); b >= 1_000_000 -> String.format(Locale.US, "%.1f MB", b / 1e6); else -> "${b / 1000} kB" }
        fun yes(b: Boolean) = if (b) "yes" else "no"
        fun name(e: Enum<*>) = e.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

        private const val OPEN = '\u0001'; private const val CLOSE = '\u0002'
        private val MARK = Regex("$OPEN([^$CLOSE]*)$CLOSE")
        private fun mark(pkg: String) = "$OPEN$pkg$CLOSE"
    }

    /** One line with the app names in it, for the screen. */
    fun named(line: String) = MARK.replace(line) { labels[it.groupValues[1]] ?: it.groupValues[1] }

    /** Everything on the screen as text, with "app 1", "app 2" and so on in place of names. */
    fun report(answers: List<Answer>): String {
        val numbers = HashMap<String, Int>()
        return answers.joinToString("\n\n") { a ->
            a.question + "\n" + a.lines.joinToString("\n") { line -> MARK.replace(line) { "app ${numbers.getOrPut(it.groupValues[1]) { numbers.size + 1 }}" } }
        }
    }
}
