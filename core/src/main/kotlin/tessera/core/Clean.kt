package tessera.core

/** Kinds of photo and video clutter. Each says only what can be known: WhatsApp media, not "forwards". */
enum class Clutter { COPIES, SIMILAR, BLURRY, WHATSAPP, LARGE, SCREENSHOTS }

/** One photo or video, as Android's media list gives it. [folder] is its path inside shared storage. */
data class Media(
    val id: Long, val video: Boolean, val name: String, val folder: String, val size: Long,
    /** When it was taken, or when it arrived if the file doesn't say. */
    val at: Long,
    val width: Int = 0, val height: Int = 0, val length: Long = 0, val favourite: Boolean = false,
) {
    val key get() = (if (video) "v" else "i") + id
    val isWhatsApp get() = "whatsapp" in folder.lowercase()
    val isScreenshot get() = !video && ("screenshot" in folder.lowercase() || name.lowercase().startsWith("screenshot"))
}

/**
 * What a look at the picture itself found. It is kept, so that each file is looked at once.
 * [hash] is null when the picture has too little in it to compare, such as a black photo.
 * [sharp] is how crisp its crispest part is, or -1 when that isn't known.
 */
data class Print(val hash: Long?, val sharp: Float = -1f)

/** How alike two photos must be to stand together. [bits] is how many of 64 may differ. */
enum class Alike(val bits: Int, val within: Long) { VERY(4, 3_600_000L), NORMAL(8, 3_600_000L), LOOSE(12, 24 * 3_600_000L) }

data class CleanRules(
    val kinds: Set<Clutter> = Clutter.entries.toSet(), val alike: Alike = Alike.NORMAL,
    val whatsappMonths: Int = 6, val largeMb: Int = 100, val screenshotMonths: Int = 3,
)

/** Files that belong together. [keep] is the one that stays, or null when each stands alone. */
data class Pile(val items: List<Media>, val keep: Media? = null) { val extra get() = items.filter { it != keep } }

data class Clean(val piles: Map<Clutter, List<Pile>>) {
    fun of(k: Clutter) = piles[k].orEmpty()
    fun extra(k: Clutter): List<Media> = of(k).flatMap { it.extra }.distinctBy { it.key }
    fun size(k: Clutter) = extra(k).sumOf { it.size }

    /**
     * The files that go when these kinds are ticked. A file can be of several kinds and counts once. The one that a pile
     * promised to keep stays, even when another ticked kind would have taken it: otherwise nothing of it would be left.
     */
    fun picked(kinds: Set<Clutter>): List<Media> {
        val kept = kinds.flatMap { of(it) }.mapNotNull { it.keep?.key }.toSet()
        return kinds.sortedBy { it }.flatMap { extra(it) }.distinctBy { it.key }.filter { it.key !in kept }
    }
    /** Everything it found, with each file counted once. */
    val total get() = picked(piles.keys).sumOf { it.size }
    val isEmpty get() = piles.values.all { p -> p.all { it.extra.isEmpty() } }
}

/**
 * What the person ticked. [kinds] are whole kinds, [stays] and [goes] are files they decided on one by one. A file they
 * chose by hand always wins over the kinds, even the one a group would have kept.
 */
data class Choice(val kinds: Set<Clutter> = setOf(Clutter.COPIES), val stays: Set<String> = emptySet(), val goes: Set<String> = emptySet()) {
    fun files(c: Clean): List<Media> { val base = c.picked(kinds).filter { it.key !in stays }; val have = base.map { it.key }.toSet()
        return base + c.piles.values.flatten().flatMap { it.items }.filter { it.key in goes && it.key !in have }.distinctBy { it.key } }
    fun toggle(m: Media, c: Clean): Choice = if (files(c).any { it.key == m.key }) copy(stays = stays + m.key, goes = goes - m.key) else copy(goes = goes + m.key, stays = stays - m.key)
    /** Ticking a kind starts it afresh, so nothing set aside earlier stays hidden behind the tick. */
    fun toggle(k: Clutter, c: Clean): Choice { val mine = c.of(k).flatMap { it.items }.map { it.key }.toSet(); return Choice(if (k in kinds) kinds - k else kinds + k, stays - mine, goes - mine) }
}

object Cleaner {
    const val DAY = 86_400_000L
    const val MONTH = 30 * DAY
    /**
     * Below this, no part of the photo is in focus. Set by measuring 14 photos 512 dots wide: 13 sharp ones gave 12.6 to 112,
     * one with camera shake gave 5.4, and blurring the sharp ones by 2 dots gave mostly 1.7 to 4.6.
     */
    const val SOFT = 6f

    /** Groups that may be copies. Only files of the same size can be the same, so only these need reading in full. */
    fun mayBeCopies(all: List<Media>): List<List<Media>> = all.filter { it.size > 0 }.groupBy { it.video to it.size }.values.filter { it.size > 1 }

    /** @param digests a fingerprint of the whole file, for those that [mayBeCopies] named. */
    fun find(all: List<Media>, prints: Map<String, Print>, digests: Map<String, String>, rules: CleanRules, now: Long): Clean {
        // What the person marked as a favourite is never suggested.
        val out = LinkedHashMap<Clutter, List<Pile>>()
        fun alone(p: (Media) -> Boolean) = all.filter { !it.favourite && p(it) }.sortedByDescending { it.size }.map { Pile(listOf(it)) }
        fun old(m: Media, months: Int) = now - m.at >= months * MONTH
        val copies = mayBeCopies(all).flatMap { g -> g.filter { it.key in digests }.groupBy { digests.getValue(it.key) }.values }.filter { it.size > 1 }.mapNotNull { pile(it, ORIGINAL) }
        val spare = copies.flatMap { it.extra }.map { it.key }.toSet()
        for (k in rules.kinds.sortedBy { it }) out[k] = when (k) {
            Clutter.COPIES -> copies.sortedByDescending { p -> p.extra.sumOf { it.size } }
            Clutter.SIMILAR -> similar(all.filter { !it.video && it.key !in spare && !it.isScreenshot }, prints, rules.alike)
            Clutter.BLURRY -> alone { m -> !m.video && !m.isScreenshot && (prints[m.key]?.sharp ?: -1f).let { it >= 0 && it < SOFT } }
            Clutter.WHATSAPP -> alone { it.isWhatsApp && old(it, rules.whatsappMonths) }
            Clutter.LARGE -> alone { it.video && it.size >= rules.largeMb * 1_000_000L }
            Clutter.SCREENSHOTS -> alone { it.isScreenshot && old(it, rules.screenshotMonths) }
        }
        return Clean(out)
    }

    /** Favourites all stay. When a group is only favourites there is nothing to suggest. */
    private fun pile(items: List<Media>, best: Comparator<Media>): Pile? {
        val keep = items.sortedWith(best).first(); val rest = items.filter { it != keep && !it.favourite }
        return if (rest.isEmpty()) null else Pile(listOf(keep) + rest, keep)
    }
    /** Of files that are the same, the favourite stays, then the one outside WhatsApp, then the oldest. */
    private val ORIGINAL = compareByDescending<Media> { it.favourite }.thenBy { it.isWhatsApp }.thenBy { it.at }.thenBy { it.id }

    /** Photos taken close together that look nearly the same. Each is compared with the first, so a group can't wander. */
    private fun similar(all: List<Media>, prints: Map<String, Print>, alike: Alike): List<Pile> {
        val list = all.mapNotNull { m -> prints[m.key]?.hash?.let { m to it } }.sortedBy { it.first.at }; val used = BooleanArray(list.size); val out = ArrayList<Pile>()
        val best = compareByDescending<Media> { it.favourite }.thenByDescending { prints[it.key]?.sharp ?: -1f }.thenByDescending { it.width.toLong() * it.height }.thenByDescending { it.size }.thenBy { it.id }
        for (i in list.indices) { if (used[i]) continue
            val (first, h) = list[i]; val group = arrayListOf(first)
            for (j in i + 1 until list.size) { val (m, g) = list[j]; if (m.at - first.at > alike.within) break
                if (!used[j] && java.lang.Long.bitCount(h xor g) <= alike.bits) { used[j] = true; group += m } }
            if (group.size > 1) pile(group, best)?.let { out += it } }
        return out.sortedByDescending { p -> p.extra.sumOf { it.size } }
    }
}

/** Looks at a small grey copy of a picture. Values go from 0 (black) to 255 (white), row by row. */
object Picture {
    fun of(grey: IntArray, w: Int, h: Int) = Print(hash(grey, w, h), sharpness(grey, w, h))

    /** Whether each of 8 by 8 patches is brighter than the one beside it. Copies at another size give the same answer. */
    fun hash(grey: IntArray, w: Int, h: Int): Long? {
        if (w < 9 || h < 8) return null
        val cell = Array(8) { y -> FloatArray(9) { x -> mean(grey, w, x * w / 9, (x + 1) * w / 9, y * h / 8, (y + 1) * h / 8) } }
        var bits = 0L; var clear = 0
        for (y in 0 until 8) for (x in 0 until 8) { val d = cell[y][x] - cell[y][x + 1]; if (d > 0) bits = bits or (1L shl (y * 8 + x)); if (kotlin.math.abs(d) > 2f) clear++ }
        // Plain walls, night skies and black frames all look alike this way, and would be put together wrongly.
        return if (clear < 16) null else bits
    }
    private fun mean(g: IntArray, w: Int, x0: Int, x1: Int, y0: Int, y1: Int): Float { var s = 0L; for (y in y0 until y1) for (x in x0 until x1) s += g[y * w + x]; return s.toFloat() / ((x1 - x0) * (y1 - y0)).coerceAtLeast(1) }

    /**
     * The crispest parts decide, so a portrait with a soft background isn't called blurry. For each of 8 by 8 patches this
     * measures how strongly neighbouring dots differ, and takes the patch that 9 in 10 others don't reach.
     */
    fun sharpness(grey: IntArray, w: Int, h: Int): Float {
        if (w < 64 || h < 64) return -1f
        val all = ArrayList<Float>(64)
        for (py in 0 until 8) for (px in 0 until 8) {
            var s = 0.0; var n = 0
            for (y in maxOf(1, py * h / 8) until minOf(h - 1, (py + 1) * h / 8)) for (x in maxOf(1, px * w / 8) until minOf(w - 1, (px + 1) * w / 8)) {
                val i = y * w + x; val d = 4 * grey[i] - grey[i - 1] - grey[i + 1] - grey[i - w] - grey[i + w]; s += d * d; n++ }
            all += kotlin.math.sqrt(s / n.coerceAtLeast(1)).toFloat()
        }
        all.sort(); return all[57]
    }
}
