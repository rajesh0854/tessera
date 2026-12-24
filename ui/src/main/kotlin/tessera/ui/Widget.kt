package tessera.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import tessera.core.Access

/** The two widgets, drawn as pictures in the chosen design, because a home screen can't run the app's own drawing. */
class WidgetArt(private val l: Look, screen: Density, fonts: FontFamily.Resolver) {
    // A widget keeps its size whatever the text size, so its letters do too.
    private val still = Density(screen.density, 1f)
    private val dpi = screen.density
    private companion object { const val CAP = .71f }
    private val measurer = TextMeasurer(fonts, still, LayoutDirection.Ltr)
    private fun text(t: String, s: TextStyle, width: Float = 4000f, lines: Int = 1): TextLayoutResult = measurer.measure(androidx.compose.ui.text.AnnotatedString(t), s, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = width.toInt().coerceAtLeast(1)))
    private fun picture(w: Int, h: Int, body: DrawScope.() -> Unit): ImageBitmap { val b = ImageBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1)); CanvasDrawScope().draw(still, LayoutDirection.Ltr, Canvas(b), Size(b.width.toFloat(), b.height.toFloat()), body); return b }

    private val ink = Color(0xFF11161D)
    private fun words(n: Int?) = when (n) { null -> "Not checked yet"; 0 -> "Nothing needs you"; else -> "worth a look" }

    /** [n] is how many apps are worth a look, or null before the first check. [line] is one more fact for the bottom. */
    fun wide(w: Int, h: Int, n: Int?, line: String, phone: Phone?) = picture(w, h) {
        val pad = 18.dp.toPx(); val num = n?.toString() ?: "–"; val hot = (n ?: 0) > 0
        when (l.design) {
            Design.DAYLIGHT -> { panel(if (l.dark) Color(0xF01B2128) else Color(0xF2F3F6F9), 34.dp.toPx()); val z = minOf(size.height - 2 * pad, 112.dp.toPx()); val c = Offset(pad + z / 2, size.height / 2); orb(c, z / 2, hot)
                if (n == 0) icon(Icon.CHECK, ink, z * .44f, c - Offset(z * .22f, z * .22f)) else center(text(num, l.t.number.at(z / dpi * (if (num.length > 2) .36f else .52f), 1.0)), c, ink)
                val x = pad + z + 16.dp.toPx(); val room = size.width - x - pad; val a = text(words(n).replaceFirstChar { it.uppercase() }, l.t.h2.at(20), room, 2); val b = text(line, l.t.small, room, 2); val gap = 4.dp.toPx(); val y = (size.height - a.size.height - b.size.height - gap) / 2
                put(a, x, y, l.c.ink); put(b, x, y + a.size.height + gap, l.c.muted) }
            Design.GRID -> { panel(l.c.bg, 24.dp.toPx()); val b = text(line, l.t.small, size.width - 2 * pad, 1); val low = size.height < 120.dp.toPx(); val cap = if (low) minOf(size.height - 2 * pad - 24.dp.toPx(), 56.dp.toPx()) else 42.dp.toPx()
                val big = text(num, l.t.number.at(cap / dpi / CAP, 1.0)); top(big, pad - cap * .06f, pad, if (hot) l.c.hot else l.c.ink); val x = pad + big.size.width + 6.dp.toPx(); val t = text(words(n), l.t.h2, size.width - x - pad, 1); top(t, x, pad + cap - t.cap(), l.c.ink)
                val y = pad + cap + 14.dp.toPx(); val foot = size.height - pad - 4.dp.toPx(); val room = foot - b.cap() - 12.dp.toPx() - y
                if (phone != null && room > 44.dp.toPx()) { val cols = Columns(phone); val gx = 3.dp.toPx(); val cw = (size.width - 2 * pad - 23 * gx) / 24; val ch = (room - 8 * gx) / 9
                    ROWS.forEachIndexed { r, a -> for (i in 0 until 24) { val v = cols.apps.getOrNull(i); drawRoundRect(if (v == null || !cols.on(v, a)) l.c.soft else if (cols.isHot(v, a)) l.c.hot else l.c.ink, Offset(pad + i * (cw + gx), y + r * (ch + gx)), Size(cw, ch), CornerRadius(minOf(2.5.dp.toPx(), ch / 3))) } } }
                top(b, pad, foot - b.cap(), l.c.muted) }
            Design.MOSAIC -> { panel(l.c.hero, 36.dp.toPx()); val b = text(line, l.t.small, size.width - 2 * pad, 1); val tall = size.height > 130.dp.toPx(); val top = size.height - if (tall) b.size.height + pad + 10.dp.toPx() else 0f
                val big = text(num, l.t.number.at(60, 1.0)); val t = text(if (n == 0) "All clear" else words(n), l.t.title.at(17), size.width * .42f, 1); val gap = 13.dp.toPx(); val y = (top - big.cap() - t.cap() - gap) / 2 + if (tall) 5.dp.toPx() else 0f; top(big, pad, y, l.c.onHero); top(t, pad, y + big.cap() + gap, l.c.onHero)
                val z = minOf((top - pad * 1.6f) / 2, 58.dp.toPx(), (size.width * .5f - pad) / 3); val g = 4.dp.toPx(); val x0 = size.width - pad - 3 * z - 2 * g; val y0 = (top - 2 * z - g) / 2 + if (tall) 5.dp.toPx() else 0f
                listOf(Access.LOCATION, Access.CAMERA, Access.MICROPHONE, Access.PHOTOS, Access.CONTACTS, Access.SMS).forEachIndexed { i, a -> val o = Offset(x0 + i % 3 * (z + g), y0 + i / 3 * (z + g)); withTransform({ translate(o.x, o.y) }) { drawPath(Tile.of(a).path(Size(z, z)), l.of(a)) }
                    if (phone == null) icon(Words.of(a).icon, Look.DEEP, z * .46f, o + Offset(z * .27f, z * .27f)) else { icon(Words.of(a).icon, Look.DEEP, z * .3f, o + Offset(z * .35f, z * .17f)); center(text("${phone.holding(a).size}", l.t.number.at(z / dpi * .32f, 1.0)), o + Offset(z / 2, z * .64f), Look.DEEP) } }
                if (tall) { drawRect(Color(0x26FFFFFF), Offset(pad, top), Size(size.width - 2 * pad, 1.dp.toPx())); top(b, pad, top + 16.dp.toPx(), l.c.mutedHero) } }
        }
    }

    fun small(w: Int, h: Int, n: Int?) = picture(w, h) {
        val z = minOf(size.width, size.height); val c = Offset(size.width / 2, size.height / 2); val num = n?.toString() ?: "–"; val hot = (n ?: 0) > 0; val k = z / dpi
        val label = if (n == 0) "All clear" else if (n == null) "Not checked" else "worth a look"
        when (l.design) {
            Design.DAYLIGHT -> { orb(c, z * .46f, hot); val t = text(label, l.t.small.at(k * .092f), z * .8f); if (n == 0) icon(Icon.CHECK, ink, z * .3f, c - Offset(z * .15f, z * .2f)) else center(text(num, l.t.number.at(k * (if (num.length > 2) .3f else .4f), 1.0)), c - Offset(0f, z * .05f), ink); center(t, c + Offset(0f, z * .2f), ink) }
            Design.GRID -> withTransform({ translate(c.x - z / 2, c.y - z / 2) }) { drawRoundRect(l.c.bg, size = Size(z, z), cornerRadius = CornerRadius(24.dp.toPx())); val p = z * .125f; top(text(num, l.t.number.at(k * (if (num.length > 2) .36f else .62f), 1.0)), p - z * .03f, p, if (hot) l.c.hot else l.c.ink); val t = text(label, l.t.h2.at(k * .115f), z - 2 * p); top(t, p, z - p - t.cap(), l.c.ink) }
            Design.MOSAIC -> { val tile = if (n == 0) Tile.of(Access.CONTACTS) else Tile.of(Access.CAMERA); withTransform({ translate(c.x - z / 2, c.y - z / 2) }) { drawPath(tile.path(Size(z, z)), l.of(if (n == 0) Access.CONTACTS else Access.CAMERA)) }
                if (n == 0) icon(Icon.CHECK, Look.DEEP, z * .3f, c - Offset(z * .15f, z * .22f)) else center(text(num, l.t.number.at(k * (if (num.length > 2) .28f else .38f), 1.0)), c - Offset(0f, z * .07f), Look.DEEP); center(text(label, l.t.title.at(k * .088f), z * .8f), c + Offset(0f, z * .17f), Look.DEEP) }
        }
    }

    /** One number in a square: [value] such as "1.2 GB", and a few words under it. */
    private fun fact(w: Int, h: Int, value: String?, label: String, i: Icon, a: Access) = picture(w, h) {
        val z = minOf(size.width, size.height); val c = Offset(size.width / 2, size.height / 2); val k = z / dpi; val split = (value ?: "–").split(' ', '\u00A0', '\u202F'); val num = split[0]; val unit = split.getOrNull(1).orEmpty(); val big = if (num.length > 3) .25f else .31f
        fun DrawScope.number(at: Offset, col: Color, s: Float) { val t = text(num, l.t.number.at(k * s, 1.0)); val u = text(unit, l.t.title.at(k * .1f)); val g = z * .02f; val x = at.x - (t.size.width + g + u.size.width) / 2; top(t, x, at.y - t.cap() / 2, col); top(u, x + t.size.width + g, at.y + t.cap() / 2 - u.cap(), col) }
        when (l.design) {
            Design.DAYLIGHT -> withTransform({ translate(c.x - z / 2, c.y - z / 2) }) { drawRoundRect(if (l.dark) Color(0xF01B2128) else Color(0xF2F3F6F9), size = Size(z, z), cornerRadius = CornerRadius(34.dp.toPx())); val m = Offset(z / 2, z * .25f); bead(l.of(a), l.dark, m, z * .135f); icon(i, beadInk(l.of(a), l.dark), z * .14f, m - Offset(z * .07f, z * .07f)); number(Offset(z / 2, z * .57f), l.c.ink, big); center(text(label, l.t.small.at(k * .092f), z * .86f), Offset(z / 2, z * .8f), l.c.muted) }
            Design.GRID -> withTransform({ translate(c.x - z / 2, c.y - z / 2) }) { drawRoundRect(l.c.bg, size = Size(z, z), cornerRadius = CornerRadius(24.dp.toPx())); val p = z * .125f; icon(i, l.c.ink, z * .17f, Offset(z - p - z * .17f, p - z * .02f)); top(text(num, l.t.number.at(k * (if (num.length > 3) .3f else .36f), 1.0)), p - z * .015f, z * .36f, l.c.ink)
                val t = text(label, l.t.title.at(k * .092f), z - 2 * p); top(t, p, z - p - t.cap(), l.c.muted); val n = text(num, l.t.number.at(k * (if (num.length > 3) .3f else .36f), 1.0)); val u = text(unit, l.t.h2.at(k * .115f)); top(u, p + n.size.width + z * .02f, z * .36f + n.cap() - u.cap(), l.c.ink) }
            Design.MOSAIC -> withTransform({ translate(c.x - z / 2, c.y - z / 2) }) { drawPath(Tile.of(a).path(Size(z, z)), l.of(a)); icon(i, Look.DEEP, z * .16f, Offset(z * .42f, z * .17f)); number(Offset(z / 2, z * .5f), Look.DEEP, big); center(text(label, l.t.title.at(k * .082f), z * .72f), Offset(z / 2, z * .71f), Look.DEEP) }
        }
    }
    /** [use] is null while usage access is off. */
    fun data(w: Int, h: Int, use: tessera.core.DataUse?, mobileOnly: Boolean) = fact(w, h, use?.let { Words.size(if (mobileOnly) it.mobile else it.total) }, if (use == null) "Usage access is off" else if (mobileOnly) "mobile today" else "used today", if (mobileOnly) Icon.MOBILE else Icon.DATA, Access.LOCATION)
    /** [bytes] is -1 before the first search. */
    fun space(w: Int, h: Int, bytes: Long) = fact(w, h, if (bytes < 0) null else Words.size(bytes), if (bytes < 0) "Tap to look" else if (bytes == 0L) "nothing to clear" else "you can free up", Icon.CLEAN, Access.PHOTOS)

    /** The guardian's "Call me": one big button that says what it does. */
    fun button(w: Int, h: Int, words: String) = picture(w, h) {
        val z = minOf(size.width, size.height); val c = Offset(size.width / 2, size.height / 2); val k = z / dpi; val col = if (l.isGrid) l.c.bg else Look.DEEP
        when (l.design) { Design.DAYLIGHT -> orb(c, z * .47f, false); Design.GRID -> withTransform({ translate(c.x - z / 2, c.y - z / 2) }) { drawRoundRect(l.c.ink, size = Size(z, z), cornerRadius = CornerRadius(24.dp.toPx())) }; Design.MOSAIC -> withTransform({ translate(c.x - z / 2, c.y - z / 2) }) { drawPath(Tile.of(Access.CONTACTS).path(Size(z, z)), l.of(Access.CONTACTS)) } }
        icon(Icon.CALL, col, z * .3f, c - Offset(z * .15f, z * .24f)); center(text(words, l.t.h2.at(k * (if (words.length > 8) .105f else .15f)), z * .82f), c + Offset(0f, z * .19f), col)
    }
    /** One parent in the glance widget. [text] is the newest alert or, when all is well, when the phone was last used. */
    class Row(val name: String, val text: String, val hot: Boolean, val battery: Int?, val icon: Icon)
    fun glance(w: Int, h: Int, rows: List<Row>) = picture(w, h) {
        panel(when (l.design) { Design.DAYLIGHT -> if (l.dark) Color(0xF01B2128) else Color(0xF2F3F6F9); Design.GRID -> l.c.bg; Design.MOSAIC -> l.c.hero }, 32.dp.toPx()); val pad = 18.dp.toPx(); val ink = if (l.isMosaic) l.c.onHero else l.c.ink; val mute = if (l.isMosaic) l.c.mutedHero else l.c.muted
        if (rows.isEmpty()) { center(text("Nobody has joined yet", l.t.title.at(17), size.width - 2 * pad), Offset(size.width / 2, size.height / 2), ink); return@picture }
        val fit = ((size.height - pad) / 58.dp.toPx()).toInt().coerceIn(1, minOf(4, rows.size)); val each = (size.height - pad) / fit; val slim = size.width < 250.dp.toPx(); val z = if (slim) 0f else minOf(each - 12.dp.toPx(), 60.dp.toPx())
        rows.sortedByDescending { it.hot }.take(fit).forEachIndexed { i, r -> val y = pad / 2 + i * each + each / 2; val m = Offset(pad + z / 2, y)
            if (!slim) when (l.design) { Design.DAYLIGHT -> { bead(if (r.hot) Color(0xFFE8602F) else l.of(Access.CONTACTS), l.dark, m, z / 2); icon(r.icon, beadInk(if (r.hot) Color(0xFFE8602F) else l.of(Access.CONTACTS), l.dark), z * .46f, m - Offset(z * .23f, z * .23f)) }
                Design.GRID -> { drawRoundRect(if (r.hot) l.c.hot else l.c.soft, m - Offset(z / 2, z / 2), Size(z, z), CornerRadius(14.dp.toPx())); icon(r.icon, if (r.hot) l.c.onHot else l.c.ink, z * .46f, m - Offset(z * .23f, z * .23f)) }
                Design.MOSAIC -> { withTransform({ translate(m.x - z / 2, m.y - z / 2) }) { drawPath(Tile.of(if (r.hot) Access.CAMERA else Access.CONTACTS).path(Size(z, z)), if (r.hot) l.c.hot else l.of(Access.CONTACTS)) }; icon(r.icon, Look.DEEP, z * .46f, m - Offset(z * .23f, z * .23f)) } }
            val b = r.battery?.let { text("$it%", l.t.h2.at(20)) }; val x = pad + if (slim) 0f else z + 14.dp.toPx(); val room = size.width - x - pad - (b?.size?.width?.plus(12.dp.toPx()) ?: 0f); val lines = if (each > 84.dp.toPx()) 2 else 1
            val n = text(r.name, l.t.h2.at(if (fit == 1) 22 else 19), room); val t = text(r.text, l.t.small, room, lines); val y0 = y - (n.size.height + t.size.height) / 2f; put(n, x, y0, ink); put(t, x, y0 + n.size.height, if (r.hot && !l.isMosaic) l.c.hot else mute); if (b != null) put(b, size.width - pad - b.size.width, y - b.size.height / 2f, if ((r.battery ?: 100) <= 15 && !l.isMosaic) l.c.hot else ink) }
    }

    private fun DrawScope.panel(c: Color, r: Float) = drawRoundRect(c, cornerRadius = CornerRadius(minOf(r, size.height / 2)))
    private fun DrawScope.put(t: TextLayoutResult, x: Float, y: Float, c: Color) = drawText(t, c, Offset(x, y))
    // Placed by its capitals, not by its line, so it sits the same whatever room a font asks for above and below.
    private fun TextLayoutResult.cap() = layoutInput.style.fontSize.value * dpi * CAP
    private fun DrawScope.top(t: TextLayoutResult, x: Float, y: Float, c: Color) = put(t, x, y + t.cap() - t.firstBaseline, c)
    private fun DrawScope.center(t: TextLayoutResult, at: Offset, c: Color) = top(t, at.x - t.size.width / 2f, at.y - t.cap() / 2, c)
    private fun DrawScope.orb(c: Offset, r: Float, hot: Boolean) {
        val (a, b) = if (hot) Color(0xFFFFD8A8) to Color(0xFFF0743C) else Color(0xFFB7E6D6) to Color(0xFF3FAE9A)
        drawCircle(Brush.radialGradient(listOf(a, b), c + Offset(0f, -r * .16f), r * 1.16f), r, c)
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = .9f), 1f to Color.Transparent, center = c + Offset(0f, r * 1.14f), radius = r * .95f), r, c)
        drawCircle(Brush.radialGradient(0f to Color.White, .4f to Color.White.copy(alpha = .55f), 1f to Color.Transparent, center = c + Offset(-r * .28f, -r * .48f), radius = r * .92f), r, c)
        withTransform({ rotate(-18f, c) }) { drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.Transparent), c.y - r * .9f, c.y - r * .35f), Offset(c.x - r * .52f, c.y - r * .9f), Size(r * .92f, r * .52f)) }
    }
}
