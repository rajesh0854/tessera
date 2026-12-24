package tessera.core

import java.io.File

/** What the person chose. Everything has a default, so a new or damaged file never stops the app. */
data class Prefs(
    val design: String = "DAYLIGHT", val theme: String = "SYSTEM", val calm: Boolean = false, val wallpaper: Boolean = false,
    val started: Boolean = false, val skippedUsage: Boolean = false,
    val alertNewApps: Boolean = true, val alertAccess: Boolean = true, val weekly: Boolean = true,
    val lastWeekly: Long = 0,
    /** Days without being opened before an app counts as unused. */
    val unusedDays: Int = Findings.UNUSED_DAYS,
    val clean: CleanRules = CleanRules(),
    /** Photos go to Android's bin first. Android 10 has no bin. */
    val bin: Boolean = true,
    /** The data widget counts mobile data only. */
    val mobileOnly: Boolean = false,
    /** What the last clean-up search found, for the widget. -1 before the first one. */
    val canFree: Long = -1, val lookedAt: Long = 0,
)

data class SavedRule(val rule: WatchRule, val addedAt: Long, val on: Boolean = true)

/** Turns records into one line of text each and back. A line that can't be read is skipped, never guessed. */
internal object Lines {
    fun pack(vararg f: Any?) = f.joinToString("\t") { (it ?: "").toString().replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r") }
    fun unpack(line: String): List<String> = line.split('\t').map { s ->
        if ('\\' !in s) return@map s
        val b = StringBuilder(); var i = 0
        while (i < s.length) {
            val c = s[i++]
            if (c != '\\' || i == s.length) b.append(c) else b.append(when (val n = s[i++]) { 't' -> '\t'; 'n' -> '\n'; 'r' -> '\r'; else -> n })
        }
        b.toString()
    }

    fun grant(g: Grant) = g.level.name + if (g.precise) "" else "~"
    fun grant(s: String) = Grant(Level.valueOf(s.removeSuffix("~")), !s.endsWith("~"))
    private inline fun <reified E : Enum<E>> set(s: String) = s.split(',').filter { it.isNotEmpty() }.map { enumValueOf<E>(it) }.toSet()

    fun app(a: App) = pack(a.pkg, a.label, a.uid, a.version, a.installedAt, a.updatedAt, a.access.entries.joinToString(",") { "${it.key}=${grant(it.value)}" },
        a.powers.joinToString(","), a.source, a.system, a.enabled, a.archived, a.category, a.hasIcon, a.store)
    fun app(line: String): App? = runCatching {
        val f = unpack(line)
        App(f[0], f[1], f[2].toInt(), f[3].toLong(), f[4].toLong(), f[5].toLong(),
            f[6].split(',').filter { it.isNotEmpty() }.associate { val (k, v) = it.split('='); Access.valueOf(k) to grant(v) },
            set(f[7]), Source.valueOf(f[8]), f[9].toBooleanStrict(), f[10].toBooleanStrict(), f[11].toBooleanStrict(), f[12].toInt(), f[13].toBooleanStrict(), f[14])
    }.getOrNull()

    fun event(e: Event) = pack(e.what, e.pkg, e.label, e.at, e.exact, e.access, e.from?.let(::grant), e.to?.let(::grant), e.power, e.withUpdate)
    fun event(line: String): Event? = runCatching {
        val f = unpack(line)
        Event(What.valueOf(f[0]), f[1], f[2], f[3].toLong(), f[4].toBooleanStrict(), f[5].ifEmpty { null }?.let(Access::valueOf),
            f[6].ifEmpty { null }?.let(::grant), f[7].ifEmpty { null }?.let(::grant), f[8].ifEmpty { null }?.let(Power::valueOf), f[9].toBooleanStrict())
    }.getOrNull()

    fun finding(x: Finding) = "${x.reason}:${x.access ?: ""}"
    fun finding(pkg: String, s: String) = runCatching { s.split(':').let { Finding(pkg, Reason.valueOf(it[0]), it[1].ifEmpty { null }?.let(Access::valueOf)) } }.getOrNull()
}

/**
 * Everything the app remembers, as plain text files in its own private folder.
 * Each file is written beside the old one and swapped in, so a phone that switches off in the middle keeps the old one.
 */
class Store(private val dir: File) {
    private val lock = Any()
    private fun file(name: String) = File(dir, name)
    private fun read(name: String): List<String> = runCatching { file(name).readLines() }.getOrDefault(emptyList())
    private fun write(name: String, lines: List<String>) {
        dir.mkdirs()
        val next = file("$name.new"); next.writeText(lines.joinToString("\n", postfix = "\n"))
        if (!next.renameTo(file(name))) { file(name).delete(); check(next.renameTo(file(name))) { "Could not save $name" } }
    }

    fun <T> locked(body: () -> T): T = synchronized(lock, body)

    fun snapshot(): Snapshot? = locked {
        val l = read("snapshot"); val head = l.firstOrNull()?.split('\t') ?: return@locked null
        val at = head.getOrNull(0)?.toLongOrNull() ?: return@locked null
        val apps = l.drop(1).filter { it.isNotEmpty() }.mapNotNull(Lines::app)
        // A file that lost lines must not turn into a list of removed apps.
        Snapshot(at, apps, complete = apps.size == head.getOrNull(1)?.toIntOrNull())
    }
    fun save(s: Snapshot) = locked { write("snapshot", listOf("${s.takenAt}\t${s.apps.size}") + s.apps.values.map(Lines::app)) }

    fun events(): List<Event> = locked { read("events").mapNotNull(Lines::event) }
    fun add(new: List<Event>) = locked {
        if (new.isEmpty()) return@locked
        write("events", (events() + new).sortedBy { it.at }.takeLast(MAX_EVENTS).map(Lines::event))
    }

    fun kept(): Map<String, Kept> = locked {
        read("kept").mapNotNull { l ->
            val cut = l.indexOf('|'); if (cut < 0) return@mapNotNull null
            val app = Lines.app(l.substring(cut + 1)) ?: return@mapNotNull null
            app.pkg to Kept(app, l.substring(0, cut).split(',').filter { it.isNotEmpty() }.mapNotNull { Lines.finding(app.pkg, it) }.toSet())
        }.toMap()
    }
    fun keep(app: App, reasons: Set<Finding>) = locked { saveKept(kept() + (app.pkg to Kept(app, reasons))) }
    fun unkeep(pkg: String) = locked { saveKept(kept() - pkg) }
    private fun saveKept(m: Map<String, Kept>) = write("kept", m.values.map { k -> k.reasons.joinToString(",", transform = Lines::finding) + "|" + Lines.app(k.app) })

    fun kinds(): Map<String, Kind> = locked { read("kinds").mapNotNull { l -> val f = Lines.unpack(l); runCatching { f[0] to Kind.valueOf(f[1]) }.getOrNull() }.toMap() }
    fun setKind(pkg: String, kind: Kind?) = locked { write("kinds", (if (kind == null) kinds() - pkg else kinds() + (pkg to kind)).map { Lines.pack(it.key, it.value) }) }

    /** What was found by looking at each photo, by the photo's key and size, so a changed file is looked at again. */
    fun prints(): Map<String, Print> = locked { read("prints").mapNotNull { l -> runCatching { val f = l.split('\t'); f[0] to Print(f[1].takeIf { it != "-" }?.toLong(), f[2].toFloat()) }.getOrNull() }.toMap() }
    fun savePrints(m: Map<String, Print>) = locked { write("prints", m.map { "${it.key}\t${it.value.hash ?: "-"}\t${it.value.sharp}" }) }
    fun digests(): Map<String, String> = locked { read("digests").mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap() }
    fun saveDigests(m: Map<String, String>) = locked { write("digests", m.map { "${it.key}\t${it.value}" }) }

    fun rules(): List<SavedRule> = locked {
        read("rules").mapNotNull { l -> runCatching { val f = Lines.unpack(l); SavedRule(WatchRule(WatchRule.Who.valueOf(f[0]), f[1].toBooleanStrict(), Access.valueOf(f[2])), f[3].toLong(), f[4].toBooleanStrict()) }.getOrNull() }
    }
    fun save(rules: List<SavedRule>) = locked { write("rules", rules.map { Lines.pack(it.rule.who, it.rule.gets, it.rule.access, it.addedAt, it.on) }) }

    fun prefs(): Prefs = locked {
        val m = read("prefs").mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap(); val d = Prefs()
        fun b(k: String, v: Boolean) = m[k]?.toBooleanStrictOrNull() ?: v
        fun n(k: String, v: Int) = m[k]?.toIntOrNull()?.takeIf { it > 0 } ?: v
        Prefs(m["design"] ?: d.design, m["theme"] ?: d.theme, b("calm", d.calm), b("wallpaper", d.wallpaper), b("started", d.started), b("skippedUsage", d.skippedUsage),
            b("alertNewApps", d.alertNewApps), b("alertAccess", d.alertAccess), b("weekly", d.weekly), m["lastWeekly"]?.toLongOrNull() ?: 0,
            n("unusedDays", d.unusedDays), CleanRules(m["cleanKinds"]?.split(',')?.mapNotNull { x -> Clutter.entries.firstOrNull { it.name == x } }?.toSet() ?: d.clean.kinds, Alike.entries.firstOrNull { it.name == m["alike"] } ?: d.clean.alike,
                n("whatsappMonths", d.clean.whatsappMonths), n("largeMb", d.clean.largeMb), n("screenshotMonths", d.clean.screenshotMonths)), b("bin", d.bin), b("mobileOnly", d.mobileOnly), m["canFree"]?.toLongOrNull() ?: d.canFree, m["lookedAt"]?.toLongOrNull() ?: 0)
    }
    fun save(p: Prefs) = locked {
        write("prefs", listOf("design=${p.design}", "theme=${p.theme}", "calm=${p.calm}", "wallpaper=${p.wallpaper}", "started=${p.started}", "skippedUsage=${p.skippedUsage}",
            "alertNewApps=${p.alertNewApps}", "alertAccess=${p.alertAccess}", "weekly=${p.weekly}", "lastWeekly=${p.lastWeekly}",
            "unusedDays=${p.unusedDays}", "cleanKinds=${p.clean.kinds.sorted().joinToString(",")}", "alike=${p.clean.alike}", "whatsappMonths=${p.clean.whatsappMonths}", "largeMb=${p.clean.largeMb}", "screenshotMonths=${p.clean.screenshotMonths}",
            "bin=${p.bin}", "mobileOnly=${p.mobileOnly}", "canFree=${p.canFree}", "lookedAt=${p.lookedAt}"))
    }

    /** "Delete history": the timeline, the last check and trusted apps go. Rules and looks stay. */
    fun forget() = locked { for (n in listOf("snapshot", "events", "kept", "kinds", "prints", "digests")) file(n).delete() }

    private companion object { const val MAX_EVENTS = 5_000 }
}
