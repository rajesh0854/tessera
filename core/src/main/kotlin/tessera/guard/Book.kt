package tessera.guard

import tessera.core.App
import tessera.core.Lines

enum class Role { NONE, PARENT, FAMILY }

/** How the app looks and what the person set. Everything has a default. */
data class Setup(
    val role: Role = Role.NONE, val design: String = "DAYLIGHT", val theme: String = "SYSTEM", val calm: Boolean = false, val big: Boolean = true,
    /** The words on the big button. */
    val button: String = "Call me",
    /** The person's own name, as the other side sees it. */
    val name: String = "", val phone: String = "",
    /** Family: notes that make a sound. The others arrive quietly. */
    val loud: Set<Say> = setOf(Say.CALL_ME, Say.CALL, Say.UNUSED, Say.LOW),
    val silentHours: Int = 12, val tellSilent: Boolean = true,
    /** The apps on the simple home screen, in order. */
    val homeApps: List<String> = emptyList(), val homeOn: Boolean = false,
    /** The alert service's address, only in builds for testing. */
    val server: String = "",
)

/** Family side: one parent. [link] is what the two phones share. */
data class Ward(val link: Link, val p: Parent)
/** Parent side: one person who is told. */
data class Kin(val link: Link, val name: String, val phone: String, val after: Long = 0, val made: Long = 0)
/** Parent side: a note as it was sent. [state] says how far it got. */
data class Sent(val note: Note, val to: String, val state: State, val box: String = "") { enum class State { WAITING, SENT, SEEN } }
/** A note that still has to reach the server. */
data class Out(val link: Link, val lane: Lane, val note: Note)

/** Everything the app remembers. It only changes as a whole, so it can't be caught half done. */
data class Book(
    val setup: Setup = Setup(), val sharing: Sharing = Sharing(), val memory: Memory = Memory(), val pausedUntil: Long? = null,
    val kin: List<Kin> = emptyList(), val sent: List<Sent> = emptyList(), val out: List<Out> = emptyList(), val wards: List<Ward> = emptyList(),
    val unlocked: Boolean = false, val push: String = "", val pushTold: Set<String> = emptySet(),
) {
    fun isPaused(now: Long) = pausedUntil != null && (pausedUntil == Parent.FOREVER || now < pausedUntil)

    // ---- The parent's phone ----

    /** Puts notes on their way to everyone who is told. A newer state replaces one that never got out. */
    fun tell(notes: List<Note>): Book {
        if (notes.isEmpty() || kin.isEmpty()) return this
        val fresh = notes.any { it.say == Say.STATUS }
        fun old(n: Note) = fresh && n.say == Say.STATUS
        return copy(out = out.filterNot { old(it.note) } + notes.flatMap { n -> kin.map { Out(it.link, Lane.FROM_PARENT, n) } },
            sent = (notes.reversed().flatMap { n -> kin.map { Sent(n, it.name, Sent.State.WAITING, it.link.box) } } + sent.filterNot { it.state == Sent.State.WAITING && old(it.note) }).take(KEEP))
    }
    fun join(i: Kin, name: String, now: Long): Book {
        if (kin.any { it.link == i.link }) return this
        val n = Note(Say.JOINED, now, with = mapOf("name" to name)); val b = copy(setup = setup.copy(role = Role.PARENT, name = name), kin = kin + i)
        return b.copy(out = out + Out(i.link, Lane.FROM_PARENT, n), sent = (listOf(Sent(n, i.name, Sent.State.WAITING, i.link.box)) + sent).take(KEEP), memory = memory.copy(lastStatus = 0))
    }
    /** The goodbye still goes out, and after it nothing does. */
    fun leave(k: Kin, now: Long) = copy(kin = kin.filter { it.link != k.link }, out = out.filter { it.link != k.link } + Out(k.link, Lane.FROM_PARENT, Note(Say.LEFT, now)), pushTold = pushTold - k.link.box)
    /** @param until null to go on sharing. */
    fun pause(until: Long?, now: Long) = tell(listOf(if (until == null) Note(Say.RESUMED, now) else Note(Say.PAUSED, now, with = mapOf("until" to "$until")))).copy(pausedUntil = until, memory = if (until == null) memory.copy(lastStatus = 0) else memory)
    /** What a check found goes out, unless the parent paused. What it saw is remembered either way, so a pause isn't told afterwards. */
    fun checked(s: Seen): Book { val t = Watch.check(s, sharing, memory); return (if (isPaused(s.at)) this else tell(t.notes)).copy(memory = t.memory, pausedUntil = pausedUntil.takeIf { isPaused(s.at) }) }
    fun called(c: Caller, at: Long): Book { val t = Watch.call(c, at, sharing, memory); return (if (isPaused(at)) this else tell(t.notes)).copy(memory = t.memory) }

    // ---- The family's phone ----

    fun invite(name: String, phone: String, now: Long, link: Link = Link.new()) = copy(wards = wards + Ward(link, Parent(name, phone, addedAt = now)), out = out + Out(link, Lane.FROM_FAMILY, Note(Say.HELLO, now, with = mapOf("name" to setup.name, "phone" to setup.phone))))
    fun remove(w: Ward, now: Long) = copy(wards = wards.filter { it.link != w.link }, out = out.filter { it.link != w.link } + Out(w.link, Lane.FROM_FAMILY, Note(Say.LEFT, now)), pushTold = pushTold - w.link.box)
    /** Tells the parent that their notes were looked at, once for each new one. */
    fun looked(box: String, now: Long): Book { val w = wards.firstOrNull { it.link.box == box } ?: return this; val new = w.p.alerts.filter { it.id !in w.p.seen }; if (new.isEmpty()) return this
        return ward(box) { it.copy(seen = it.alerts.map { n -> n.id }.toSet()) }.copy(out = out + Out(w.link, Lane.FROM_FAMILY, Note(Say.SEEN, now, with = mapOf("upTo" to "${new.maxOf { it.at }}")))) }
    fun ward(box: String, change: (Parent) -> Parent) = copy(wards = wards.map { if (it.link.box == box) it.copy(p = change(it.p)) else it })

    // ---- The post ----

    fun went(o: Out) = copy(out = out.filterNot { it == o }, sent = sent.map { if (it.note.id == o.note.id && it.box == o.link.box && it.state == Sent.State.WAITING) it.copy(state = Sent.State.SENT) else it })
    /** What came in for one box. The server's times are moved to this phone's clock. The second part is what is new to this phone. */
    fun got(link: Link, p: Post, now: Long): Pair<Book, List<Note>> {
        val last = p.notes.maxOfOrNull { it.seq }; val k = kin.firstOrNull { it.link == link }; val w = wards.firstOrNull { it.link == link }
        if (k != null) {
            var b = copy(kin = kin.map { if (it.link == link) it.copy(after = last ?: it.after, made = p.made) else it }); val new = p.notes.mapNotNull { link.open(it.body, Lane.FROM_FAMILY) }
            for (n in new) b = when (n.say) {
                Say.SEEN -> { val upTo = n["upTo"]?.toLongOrNull() ?: 0; b.copy(sent = b.sent.map { if (it.box == link.box && it.state == Sent.State.SENT && it.note.at <= upTo) it.copy(state = Sent.State.SEEN) else it }) }
                Say.LEFT -> b.copy(kin = b.kin.filter { it.link != link }, out = b.out.filter { it.link != link })
                Say.HELLO -> b.copy(kin = b.kin.map { if (it.link == link) it.copy(name = n["name"] ?: it.name, phone = n["phone"] ?: it.phone) else it })
                else -> b
            }
            return b to new.filter { it.say == Say.LEFT }
        }
        if (w != null) {
            var q = w.p.copy(after = last ?: w.p.after, made = p.made); val new = ArrayList<Note>()
            for (i in p.notes) { val n = link.open(i.body, Lane.FROM_PARENT) ?: continue; if (q.alerts.none { it.id == n.id }) new += n; q = q.take(n, i.at + now - p.now) }
            return ward(link.box) { q } to new
        }
        return this to emptyList()
    }

    // ---- On disk ----

    fun write(): String = buildList {
        val s = setup; val x = sharing; val r = x.callRules; val m = memory
        fun set(e: Collection<*>) = e.joinToString(",")
        fun two(o: Map<String, Long>) = o.entries.joinToString(",") { "${it.key}=${it.value}" }
        add(Lines.pack("setup", s.role, s.design, s.theme, s.calm, s.big, s.button, s.name, s.phone, set(s.loud), s.silentHours, s.tellSilent, set(s.homeApps), s.homeOn, s.server))
        add(Lines.pack("sharing", x.battery, x.batteryAt, x.unused, x.unusedHours, x.calls, set(r.on), r.warn, r.silence, x.fileApps, x.screenApps, x.everyApp, x.status))
        add(Lines.pack("memory", m.toldLow, m.toldUnused, m.lastStatus, m.lastStatusBattery, two(m.callsTold), m.apps != null, m.lastUsed)); for (a in m.apps?.values.orEmpty()) add("app\t" + Lines.app(a))
        add(Lines.pack("more", pausedUntil, unlocked, push, set(pushTold)))
        for (k in kin) add(Lines.pack("kin", k.link.code, k.name, k.phone, k.after, k.made)); for (e in sent) add(Lines.pack("sent", e.to, e.state, e.box, e.note.write())); for (o in out) add(Lines.pack("out", o.link.code, o.lane, o.note.write()))
        for (w in wards) { val p = w.p; add(Lines.pack("ward", w.link.code, p.name, p.phone, p.joined, p.left, p.pausedUntil, p.battery, p.charging, p.used, p.heard, set(p.seen), p.after, p.made, p.toldSilent, p.addedAt)); for (n in p.alerts) add(Lines.pack("alert", w.link.code, n.write())) }
    }.joinToString("\n", postfix = "\n")

    companion object {
        const val KEEP = 400
        /** A line that can't be read is left out, and the rest still counts. */
        fun read(text: String): Book {
            var b = Book(); val apps = LinkedHashMap<String, App>(); var hadApps = false
            fun String.list() = split(',').filter { it.isNotEmpty() }
            for (line in text.split('\n')) runCatching {
                if (line.startsWith("app\t")) { Lines.app(line.drop(4))?.let { apps[it.pkg] = it }; return@runCatching }
                val f = Lines.unpack(line)
                fun flag(i: Int) = f[i].toBooleanStrict()
                when (f[0]) {
                    "setup" -> b = b.copy(setup = Setup(Role.valueOf(f[1]), f[2], f[3], flag(4), flag(5), f[6], f[7], f[8], f[9].list().map { Say.valueOf(it) }.toSet(), f[10].toInt(), flag(11), f[12].list(), flag(13), f[14]))
                    "sharing" -> b = b.copy(sharing = Sharing(flag(1), f[2].toInt(), flag(3), f[4].toInt(), flag(5), CallRules(f[6].list().map { Sign.valueOf(it) }.toSet(), flag(7), flag(8)), flag(9), flag(10), flag(11), flag(12)))
                    "memory" -> { hadApps = flag(6); b = b.copy(memory = Memory(flag(1), f[2].toLong(), null, f[3].toLong(), f[4].toInt(), f[5].list().associate { it.substringBefore('=') to it.substringAfter('=').toLong() }, f[7].toLong())) }
                    "more" -> b = b.copy(pausedUntil = f[1].toLongOrNull(), unlocked = flag(2), push = f[3], pushTold = f[4].list().toSet())
                    "kin" -> b = b.copy(kin = b.kin + Kin(Link.find(f[1])!!, f[2], f[3], f[4].toLong(), f[5].toLong()))
                    "sent" -> b = b.copy(sent = b.sent + Sent(Note.read(f[4])!!, f[1], Sent.State.valueOf(f[2]), f[3]))
                    "out" -> b = b.copy(out = b.out + Out(Link.find(f[1])!!, Lane.valueOf(f[2]), Note.read(f[3])!!))
                    "ward" -> b = b.copy(wards = b.wards + Ward(Link.find(f[1])!!, Parent(f[2], f[3], flag(4), flag(5), f[6].toLongOrNull(), f[7].toIntOrNull(), flag(8), f[9].toLongOrNull(), f[10].toLong(), emptyList(), f[11].list().toSet(), f[12].toLong(), f[13].toLong(), f[14].toLong(), f[15].toLong())))
                    "alert" -> { val l = Link.find(f[1])!!; val n = Note.read(f[2])!!; b = b.ward(l.box) { it.copy(alerts = it.alerts + n) } }
                }
            }
            return if (hadApps) b.copy(memory = b.memory.copy(apps = apps)) else b
        }
    }
}
