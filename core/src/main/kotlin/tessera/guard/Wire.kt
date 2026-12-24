package tessera.guard

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Talks to the alert service. Only Tessera Guardian uses it: Tessera has no internet permission, so there it could do nothing. */
class Wire(address: String) {
    private val base = address.trim().trimEnd('/')
    /** [code] is 0 when the service couldn't be reached. */
    class Answer(val code: Int, val text: String) { val ok get() = code in 200..299; val noNet get() = code == 0 || code >= 500 || code == 429 }

    private fun ask(how: String, l: Link, path: String, body: String? = null): Answer {
        if (base.isEmpty()) return Answer(0, "")
        return try {
            val c = URL("$base/v1/box/${l.box}$path").openConnection() as HttpURLConnection
            try {
                c.requestMethod = how; c.connectTimeout = 8000; c.readTimeout = 10_000; c.instanceFollowRedirects = false; c.useCaches = false; c.setRequestProperty("Authorization", "Bearer ${l.token}"); c.setRequestProperty("User-Agent", "guardian")
                if (body != null) { val b = body.toByteArray(); c.doOutput = true; c.setFixedLengthStreamingMode(b.size); c.setRequestProperty("Content-Type", "text/plain"); c.outputStream.use { it.write(b) } }
                val code = c.responseCode; Answer(code, if (code in 200..299) c.inputStream.use { it.readBytes().decodeToString() } else "")
            } finally { c.disconnect() }
        } catch (_: IOException) { Answer(0, "") } catch (_: RuntimeException) { Answer(0, "") }
    }
    fun make(l: Link) = ask("PUT", l, "", "")
    fun post(l: Link, lane: Lane, n: Note) = ask("POST", l, "/${lane.path}", l.seal(n, lane))
    fun get(l: Link, lane: Lane, after: Long) = ask("GET", l, "/${lane.path}?after=$after")
    /** Which phone to wake when a note comes in for [lane]'s reader. */
    fun push(l: Link, me: Lane, phone: String) = ask("PUT", l, "/push/${me.path}", phone)
    fun quiet(l: Link, hours: Int) = ask("PUT", l, "/quiet", "$hours")
}

/** Carries notes both ways. [change] applies a change to whatever the book is at that moment, so nothing done meanwhile is lost. */
class Postman(private val wire: Wire, private val read: () -> Book, private val change: ((Book) -> Book) -> Unit) {
    data class News(val link: Link, val note: Note)

    /** Sends what waits, oldest first. False when the service couldn't be reached and it has to be tried again. */
    fun send(): Boolean {
        while (true) {
            val o = read().out.firstOrNull() ?: return true
            var a = wire.post(o.link, o.lane, o.note)
            // The first note makes the box. A service that lost its boxes gets them back the same way.
            if (a.code == 404) { val m = wire.make(o.link); if (m.noNet) return false; if (m.ok) { change { it.copy(pushTold = it.pushTold - o.link.box) }; a = wire.post(o.link, o.lane, o.note) } }
            if (a.noNet) return false
            // Anything else the service refuses would be refused again, and must not hold up the rest.
            change { if (a.ok) it.went(o) else it.copy(out = it.out - o) }
        }
    }

    /** Fetches what came in. Null when the service couldn't be reached. */
    fun fetch(now: () -> Long): List<News>? {
        val news = ArrayList<News>(); var reached = true; val b = read(); val parent = b.kin.isNotEmpty(); val lane = if (parent) Lane.FROM_FAMILY else Lane.FROM_PARENT
        for (l in if (parent) b.kin.map { it.link } else b.wards.map { it.link }) while (true) {
            val x = read(); val k = x.kin.firstOrNull { it.link == l }; val p = x.wards.firstOrNull { it.link == l }?.p; if (k == null && p == null) break
            val a = wire.get(l, lane, k?.after ?: p!!.after); if (a.noNet) reached = false
            val post = if (a.ok) Post.read(a.text) else null; if (post == null) break
            // A box that was made again counts from one again.
            val made = k?.made ?: p!!.made; if (made != 0L && made != post.made && (k?.after ?: p!!.after) != 0L) { change { c -> c.copy(kin = c.kin.map { if (it.link == l) it.copy(after = 0, made = 0) else it }).ward(l.box) { it.copy(after = 0, made = 0) } }; continue }
            change { c -> val (n, new) = c.got(l, post, now()); news += new.map { News(l, it) }; n }
            if (post.notes.size < 100) break
        }
        return if (reached) news else null
    }

    /** Tells the service which phone to wake, and after how many silent hours. Once for each box, until something changes. */
    fun register(quiet: Int): Boolean {
        val b = read(); val me = if (b.kin.isNotEmpty()) Lane.FROM_PARENT else Lane.FROM_FAMILY; var ok = true
        for (l in (b.kin.map { it.link } + b.wards.map { it.link }).filter { it.box !in b.pushTold }) {
            val done = (b.push.isEmpty() || wire.push(l, me, b.push).ok) && (me == Lane.FROM_PARENT || wire.quiet(l, quiet).ok)
            if (done) change { it.copy(pushTold = it.pushTold + l.box) } else ok = false
        }
        return ok
    }

    /** The invitation behind a code: the kin it would make, or why there is none. */
    sealed interface Found { data class Yes(val kin: Kin) : Found; data object No : Found; data object Used : Found; data object NoNet : Found }
    fun lookUp(l: Link): Found {
        val a = wire.get(l, Lane.FROM_FAMILY, 0); if (a.noNet) return Found.NoNet; val p = (if (a.ok) Post.read(a.text) else null) ?: return Found.No
        val notes = p.notes.mapNotNull { l.open(it.body, Lane.FROM_FAMILY) }; if (p.lastFromParent > 0) return Found.Used
        val hello = notes.lastOrNull { it.say == Say.HELLO } ?: return Found.No; if (notes.any { it.say == Say.LEFT }) return Found.No
        return Found.Yes(Kin(l, hello["name"].orEmpty(), hello["phone"].orEmpty(), p.notes.maxOf { it.seq }, p.made))
    }
}
