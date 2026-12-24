package tessera.core

import org.junit.jupiter.api.Test
import kotlin.random.Random
import kotlin.test.*

class CleanTest {
    private val now = 1_800_000_000_000L
    private var id = 0L
    private fun photo(size: Long = 3_000_000 + id, daysAgo: Int = 1, folder: String = "DCIM/Camera/", at: Long = now - daysAgo * Cleaner.DAY, fav: Boolean = false, video: Boolean = false, w: Int = 4000, name: String = "IMG_$id.jpg") = Media(++id, video, name, folder, size, at, w, 3000, favourite = fav)
    private fun find(all: List<Media>, prints: Map<String, Print> = emptyMap(), digests: Map<String, String> = emptyMap(), rules: CleanRules = CleanRules()) = Cleaner.find(all, prints, digests, rules, now)

    @Test fun `only files that are exactly the same are copies, and one always stays`() {
        val a = photo(500, 30); val b = photo(500, 10); val wa = photo(500, 60, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"); val same = photo(500, 5); val other = photo(501)
        assertEquals(listOf(setOf(a, b, wa, same)), Cleaner.mayBeCopies(listOf(a, b, wa, same, other)).map { it.toSet() })
        val c = find(listOf(a, b, wa, same, other), digests = mapOf(a.key to "x", b.key to "x", wa.key to "x", same.key to "y"))
        // The oldest one outside WhatsApp stays, although the WhatsApp copy is older. Same size with other contents is no copy.
        assertEquals(listOf(Pile(listOf(a, b, wa), a)), c.of(Clutter.COPIES)); assertEquals(1000, c.size(Clutter.COPIES))
        assertTrue(find(listOf(a, b)).of(Clutter.COPIES).isEmpty(), "Nothing is a copy until the whole file has been read")
        assertTrue(find(listOf(photo(9), photo(9, video = true)), digests = mapOf("i1" to "x", "v2" to "x")).of(Clutter.COPIES).isEmpty())
    }

    @Test fun `favourites are never suggested`() {
        val f = photo(500, 400, "Pictures/Screenshots/", fav = true); val g = photo(500, 400, "Pictures/Screenshots/", fav = true); val v = photo(900_000_000, 400, "Movies/WhatsApp Video/", fav = true, video = true)
        val c = find(listOf(f, g, v), listOf(f, g).associate { it.key to Print(1, 1f) }, mapOf(f.key to "x", g.key to "x")); assertTrue(c.isEmpty, "$c"); assertEquals(0, c.total)
        val plain = photo(500, 900); assertEquals(listOf(plain), find(listOf(f, plain), digests = mapOf(f.key to "x", plain.key to "x")).extra(Clutter.COPIES))
    }

    @Test fun `similar photos keep the sharpest and stay close in time`() {
        val t = now - Cleaner.DAY; val a = photo(at = t); val b = photo(at = t + 2_000); val c = photo(at = t + 4_000); val later = photo(at = t + 2 * 3_600_000); val shot = photo(at = t + 1000, folder = "Pictures/Screenshots/"); val far = photo(at = t + 3_000)
        val prints = mapOf(a.key to Print(0b0, 20f), b.key to Print(0b11, 44f), c.key to Print(0b1111, 30f), later.key to Print(0, 99f), shot.key to Print(0, 99f), far.key to Print(-1, 99f))
        val all = listOf(a, b, c, later, shot, far)
        assertEquals(listOf(Pile(listOf(b, a, c), b)), find(all, prints).of(Clutter.SIMILAR))
        assertEquals(setOf(later, a, b, c), find(all, prints, rules = CleanRules(alike = Alike.LOOSE)).of(Clutter.SIMILAR).single().items.toSet())
        val tight = mapOf(a.key to Print(0, 1f), b.key to Print(0b11111, 2f)); assertTrue(find(listOf(a, b), tight, rules = CleanRules(alike = Alike.VERY)).of(Clutter.SIMILAR).isEmpty()); assertEquals(1, find(listOf(a, b), tight).of(Clutter.SIMILAR).size)
    }

    @Test fun `a group can't wander from its first photo`() {
        val t = now - Cleaner.DAY; val chain = List(6) { photo(at = t + it * 1000) }; val prints = chain.mapIndexed { i, m -> m.key to Print((1L shl (i * 5)) - 1, 10f) }.toMap()
        for (p in find(chain, prints).of(Clutter.SIMILAR)) { val first = p.items.minBy { it.at }; for (m in p.items) assertTrue(java.lang.Long.bitCount(prints.getValue(m.key).hash!! xor prints.getValue(first.key).hash!!) <= Alike.NORMAL.bits) }
    }

    @Test fun `ages and sizes follow the person's settings`() {
        val wa = photo(1000, 100, "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"); val shot = photo(1000, 100, "DCIM/Screenshots/"); val v = photo(120_000_000, video = true); val old = photo(1000, 900)
        val all = listOf(wa, shot, v, old); val c = find(all); assertEquals(emptyList(), c.extra(Clutter.WHATSAPP)); assertEquals(listOf(shot), c.extra(Clutter.SCREENSHOTS)); assertEquals(listOf(v), c.extra(Clutter.LARGE))
        val r = CleanRules(whatsappMonths = 3, largeMb = 250, screenshotMonths = 6); val d = find(all, rules = r); assertEquals(listOf(wa), d.extra(Clutter.WHATSAPP)); assertEquals(emptyList(), d.extra(Clutter.SCREENSHOTS)); assertEquals(emptyList(), d.extra(Clutter.LARGE))
        val off = find(all, rules = CleanRules(kinds = setOf(Clutter.BLURRY))); assertEquals(setOf(Clutter.BLURRY), off.piles.keys); assertTrue(off.isEmpty)
    }

    @Test fun `blurry needs a measure, and screenshots and videos have none`() {
        val soft = photo(); val sharp = photo(); val unknown = photo(); val shot = photo(folder = "Pictures/Screenshots/"); val c = find(listOf(soft, sharp, unknown, shot), mapOf(soft.key to Print(null, 3f), sharp.key to Print(null, 40f), unknown.key to Print(null), shot.key to Print(null, 1f)))
        assertEquals(listOf(soft), c.extra(Clutter.BLURRY))
    }

    @Test fun `ticking everything still leaves one of each group`() = repeat(300) { seed ->
        val rnd = Random(seed); id = 0; val folders = listOf("DCIM/Camera/", "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/", "Pictures/Screenshots/")
        val all = List(60) { photo(listOf(500L, 600, 200_000_000).random(rnd), folder = folders.random(rnd), at = now - rnd.nextLong(0, 400) * Cleaner.DAY + rnd.nextLong(0, 5) * 1000, fav = rnd.nextInt(8) == 0, video = rnd.nextInt(4) == 0) }
        val prints = all.associate { it.key to Print(rnd.nextLong(0, 40), rnd.nextFloat() * 20) }; val digests = all.associate { it.key to "${it.size}${rnd.nextInt(4)}" }; val c = find(all, prints, digests)
        val kinds = Clutter.entries.filter { rnd.nextBoolean() }.toSet(); val gone = c.picked(kinds); val keys = gone.map { it.key }.toSet()
        assertEquals(gone.size, keys.size, "A file counts once"); assertTrue(gone.none { it.favourite })
        for (k in kinds) for (p in c.of(k)) if (p.keep != null) { assertTrue(p.keep!!.key !in keys, "$k lost the one it promised to keep"); assertTrue(p.keep in p.items && p.items.size > 1) }
        assertTrue(c.total <= all.sumOf { it.size }); assertEquals(c.picked(Clutter.entries.toSet()).sumOf { it.size }, c.total)
    }

    @Test fun `a file chosen by hand wins, and unticking a kind forgets it`() {
        val a = photo(500, 30); val b = photo(500, 10); val shot = photo(700, 200, "Pictures/Screenshots/"); val c = find(listOf(a, b, shot), digests = mapOf(a.key to "x", b.key to "x"))
        val start = Choice(); assertEquals(listOf(b), start.files(c)); assertEquals(emptyList(), start.toggle(b, c).files(c)); assertEquals(listOf(b), start.toggle(b, c).toggle(b, c).files(c))
        assertEquals(listOf(b, a), start.toggle(a, c).files(c)); assertEquals(listOf(b, shot), start.toggle(shot, c).files(c)); assertEquals(listOf(b, shot), start.toggle(Clutter.SCREENSHOTS, c).files(c))
        assertEquals(emptyList(), start.toggle(a, c).toggle(Clutter.COPIES, c).files(c))
    }

    @Test fun `twenty thousand photos take under a second`() {
        val rnd = Random(1); val all = List(20_000) { photo(at = now - rnd.nextLong(0, 300 * Cleaner.DAY)) }; val prints = all.associate { it.key to Print(rnd.nextLong(), 20f) }
        find(all, prints); val t = System.nanoTime(); find(all, prints, rules = CleanRules(alike = Alike.LOOSE)); assertTrue((System.nanoTime() - t) / 1e9 < 1)
    }
}

class PictureTest {
    private fun scene(w: Int, h: Int, seed: Int): IntArray { val r = Random(seed); val spots = List(40) { floatArrayOf(r.nextFloat(), r.nextFloat(), .02f + r.nextFloat() * .15f, r.nextFloat() * 255) }
        return IntArray(w * h) { i -> val x = (i % w) / w.toFloat(); val y = (i / w) / h.toFloat(); var v = 90f; for (s in spots) if ((x - s[0]) * (x - s[0]) + (y - s[1]) * (y - s[1]) < s[2] * s[2]) v = s[3]; v.toInt() } }
    private fun blur(g: IntArray, w: Int, h: Int, r: Int): IntArray { var a = g; repeat(2) { a = IntArray(g.size) { i -> val x = i % w; val y = i / w; var s = 0; var n = 0; for (j in maxOf(0, y - r)..minOf(h - 1, y + r)) for (k in maxOf(0, x - r)..minOf(w - 1, x + r)) { s += a[j * w + k]; n++ }; s / n } }; return a }

    @Test fun `the same scene at another size or a little brighter looks alike, another scene doesn't`() {
        for (seed in 1..20) { val a = Picture.hash(scene(512, 384, seed), 512, 384)!!; val small = Picture.hash(scene(256, 192, seed), 256, 192)!!; val bright = Picture.hash(scene(512, 384, seed).map { minOf(255, it * 11 / 10) }.toIntArray(), 512, 384)!!; val other = Picture.hash(scene(512, 384, seed + 100), 512, 384)!!
            assertTrue(java.lang.Long.bitCount(a xor small) <= Alike.VERY.bits, "$seed size"); assertTrue(java.lang.Long.bitCount(a xor bright) <= Alike.NORMAL.bits, "$seed light"); assertTrue(java.lang.Long.bitCount(a xor other) > Alike.LOOSE.bits, "$seed other ${java.lang.Long.bitCount(a xor other)}") }
    }
    @Test fun `plain and tiny pictures can't be compared`() { assertNull(Picture.hash(IntArray(512 * 384) { 3 }, 512, 384)); assertNull(Picture.hash(IntArray(16), 4, 4)); assertEquals(-1f, Picture.sharpness(IntArray(50 * 50), 50, 50)) }
    @Test fun `blur is found, and a sharp subject on a soft background isn't blur`() {
        for (seed in 1..10) { val g = scene(512, 384, seed); val soft = blur(g, 512, 384, 4); assertTrue(Picture.sharpness(g, 512, 384) > 12, "$seed"); assertTrue(Picture.sharpness(soft, 512, 384) < Cleaner.SOFT, "$seed ${Picture.sharpness(soft, 512, 384)}") }
        val g = scene(512, 384, 3); val soft = blur(g, 512, 384, 4); val portrait = IntArray(g.size) { i -> val x = i % 512; val y = i / 512; if (x in 130..380 && y in 90..330) scene3[i] else soft[i] }; assertTrue(Picture.sharpness(portrait, 512, 384) > Cleaner.SOFT)
    }
    private val scene3 = scene(512, 384, 3)
}
