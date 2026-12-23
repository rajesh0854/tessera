package tessera.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import tessera.core.Access
import tessera.core.App
import tessera.core.Power
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ---------- Daylight ----------
/** The sky a Daylight screen stands in. The other designs have a plain background. */
fun Modifier.sky(l: Look, sky: Sky = Sky.PLAIN, tint: Color? = null): Modifier = if (!l.isDay) background(l.c.bg) else drawWithCache {
    val h = size.height; val w = size.width; val bg = l.c.bg
    fun glow(c: Color, y: Float, rx: Float, ry: Float) = Triple(c, Offset(w / 2, h * y), Size(w * rx, h * ry))
    val base = when {
        tint != null -> null
        l.dark -> null
        sky == Sky.WARM -> Brush.verticalGradient(0f to Color(0xFFBCD4EC), .26f to Color(0xFFE6E3E0), .5f to Color(0xFFF8ECE3), .78f to bg)
        sky == Sky.CLEAR -> Brush.verticalGradient(0f to Color(0xFF9FCBF4), .28f to Color(0xFFCBE3F7), .56f to Color(0xFFEAF1F4), .82f to bg)
        else -> Brush.verticalGradient(0f to Color(0xFFB4D3F1), .24f to Color(0xFFD6E6F4), .48f to Color(0xFFEEF0EF), .72f to bg)
    }
    val glows = when {
        tint != null -> listOf(glow(tint.copy(alpha = .44f), .04f, 1.1f, .44f))
        l.dark -> when (sky) { Sky.WARM -> listOf(glow(Color(0xFF2B425A), -.06f, 1.3f, .42f), glow(Color(0xFF6A3B26), .26f, .8f, .36f)); Sky.CLEAR -> listOf(glow(Color(0xFF3A74A8), -.04f, 1.3f, .52f)); Sky.PLAIN -> listOf(glow(Color(0xFF34597F), -.04f, 1.3f, .46f)) }
        sky == Sky.WARM -> listOf(glow(Color(0xFFFFD2B0), .27f, .9f, .34f))
        else -> emptyList()
    }.map { (c, at, s) -> Triple(at, s, Brush.radialGradient(listOf(c, c.copy(alpha = c.alpha * .55f), c.copy(alpha = 0f)), at, max(1f, s.width))) }
    onDrawBehind {
        drawRect(bg); base?.let { drawRect(it) }
        for ((at, s, b) in glows) withTransform({ scale(1f, s.height / s.width, at) }) { drawCircle(b, s.width, at) }
    }
}

/** The colour at the very top of the sky, behind the clock. */
fun skyTop(l: Look, sky: Sky, tint: Color?): Color = when { !l.isDay -> l.c.bg; tint != null -> l.c.bg.mix(tint, .4f); l.dark -> l.c.bg.mix(Color(if (sky == Sky.WARM) 0xFF2B425A else 0xFF35608A), .8f); sky == Sky.WARM -> Color(0xFFBCD4EC); sky == Sky.CLEAR -> Color(0xFFA2CDF4); else -> Color(0xFFB6D4F1) }

enum class Sun { WARM, CALM, BLUE }
/** The glass ball at the centre of Daylight. */
@Composable fun Orb(size: Dp, sun: Sun = Sun.BLUE, content: @Composable BoxScope.() -> Unit = {}) {
    val dark = look.dark
    val (a, b) = when (sun) { Sun.WARM -> Color(0xFFFFD8A8) to Color(0xFFF0743C); Sun.CALM -> Color(0xFFB7E6D6) to Color(0xFF3FAE9A); Sun.BLUE -> Color(0xFFA9CDF2) to Color(0xFF5C9BE0) }
    Box(Modifier.size(size).drawBehind { val r = this.size.minDimension / 2; val c = center
        if (dark) drawCircle(Brush.radialGradient(listOf(b.copy(alpha = .4f), Color.Transparent), c, r * 1.7f), r * 1.7f, c)
        else withTransform({ translate(0f, r * .42f); scale(.86f, .8f, c) }) { drawCircle(Brush.radialGradient(0f to b.copy(alpha = .75f), .62f to b.copy(alpha = .42f), 1f to Color.Transparent, center = c, radius = r * 1.22f), r * 1.22f, c) }
        drawCircle(Brush.radialGradient(listOf(a, b), c + Offset(0f, -r * .16f), r * 1.16f), r, c)
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = if (dark) .55f else .9f), 1f to Color.Transparent, center = c + Offset(0f, r * 1.14f), radius = r * .95f), r, c)
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = if (dark) .85f else 1f), .4f to Color.White.copy(alpha = if (dark) .3f else .55f), 1f to Color.Transparent, center = c + Offset(-r * .28f, -r * .48f), radius = r * .92f), r, c)
        drawCircle(Color.White.copy(alpha = if (dark) .4f else .6f), r - .5f, c, style = Stroke(1f))
        withTransform({ rotate(-18f, c) }) { drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha = .85f), Color.Transparent), c.y - r * .9f, c.y - r * .35f), Offset(c.x - r * .52f, c.y - r * .9f), Size(r * .92f, r * .52f)) }
    }, Alignment.Center, content = content)
}

private val ORDER = listOf(Access.LOCATION, Access.NEARBY, Access.CAMERA, Access.CONTACTS, Access.MICROPHONE, Access.ACTIVITY, Access.PHOTOS, Access.SMS)

/** Eight beads on a ring. It turns under a finger and coasts to a stop. */
@Composable fun Orbit(counts: Map<Access, Int>, height: Dp, middle: @Composable BoxScope.() -> Unit, onOpen: ((Access) -> Unit)?) {
    val l = look; val turn = remember { Animatable(.35f) }; val scope = rememberCoroutineScope(); val top = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
    BoxWithConstraints(Modifier.fillMaxWidth().height(height).pointerInput(Unit) {
        val v = VelocityTracker()
        detectHorizontalDragGestures(onDragStart = { v.resetTracking() }, onDragEnd = { val speed = v.calculateVelocity().x / size.width * 2.6f; if (!l.calm) scope.launch { turn.animateDecay(speed, exponentialDecay(.9f)) } }) { p, d ->
            v.addPosition(p.uptimeMillis, p.position); p.consume(); scope.launch { turn.snapTo(turn.value + (if (p.position.y > size.height / 2) -d else d) / size.width * 2.6f) } }
    }, Alignment.Center) {
        val rx = min(158f, maxWidth.value / 2 - 38f); val ry = min(122f, height.value / 2 - 52f)
        Canvas(Modifier.fillMaxSize()) { drawOval(Color.White.copy(alpha = if (l.dark) .17f else .85f), Offset(center.x - rx.dp.toPx(), center.y - ry.dp.toPx()), Size(rx.dp.toPx() * 2, ry.dp.toPx() * 2), style = Stroke(1.5.dp.toPx())) }
        Box(Modifier.zIndex(50f), contentAlignment = Alignment.Center, content = middle)
        ORDER.forEachIndexed { i, a ->
            val n = counts[a] ?: 0; val z = (40 + 24 * sqrt(n.toFloat() / top)).dp; val g = l.of(a); val w = Words.of(a)
            fun depth() = sin(i * PI.toFloat() / 4 + turn.value)
            Column(Modifier.zIndex(50 + depth() * 40).graphicsLayer { val t = i * PI.toFloat() / 4 + turn.value; translationX = (cos(t) * rx).dp.toPx(); translationY = (sin(t) * ry).dp.toPx(); val k = .9f + .1f * (sin(t) + 1); scaleX = k; scaleY = k }
                .then(if (onOpen == null) Modifier.clearAndSetSemantics { } else Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onOpen(a) }.semantics(true) { contentDescription = "${w.name}, ${Words.plural(n, "app")}" }), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
                Canvas(Modifier.size(z)) { if (!l.dark) drawOval(Brush.radialGradient(listOf(g.copy(alpha = .42f), Color.Transparent), center + Offset(0f, size.height * .42f), size.width * .5f), Offset(0f, size.height * .3f), Size(size.width, size.height * .82f)); bead(g, l.dark); icon(w.icon, beadInk(g, l.dark), size.width * .43f) }
                if (onOpen != null) Row(Modifier.clearAndSetSemantics { }, Arrangement.spacedBy(3.dp)) { Txt("$n", l.t.title.at(13).held(), max = 1); Txt(w.short, l.t.small.at(13).held(), color = l.c.muted, max = 1) }
            }
        }
    }
}

// ---------- Grid ----------
/** The apps that hold the most, one column each. Real phones have hundreds, so the caption says which these are. */
class Columns(phone: Phone, private val hot: Set<String> = phone.worth.map { it.first.pkg }.toSet()) {
    val apps: List<App> = phone.shown.filter { it.accessCount + it.powers.size > 0 }.sortedWith(compareByDescending<App> { it.pkg in hot }.thenByDescending { it.accessCount + it.powers.size }.thenBy { it.label.lowercase() }).take(24).sortedWith(compareByDescending<App> { it.accessCount }.thenBy { it.label.lowercase() })
    private val why = phone.findings.groupBy({ it.pkg }, { it.access })
    fun on(a: App, row: Access?) = if (row == null) a.powers.isNotEmpty() else a.grant(row).isOn
    fun isHot(a: App, row: Access?) = a.pkg in hot && on(a, row) && (why[a.pkg].orEmpty().let { w -> if (row == null) w.any { it == null } && Power.ACCESSIBILITY in a.powers else row in w })
}
val ROWS: List<Access?> = listOf(Access.LOCATION, Access.CAMERA, Access.MICROPHONE, Access.CONTACTS, Access.SMS, Access.PHOTOS, Access.ACTIVITY, Access.NEARBY, null)

@Composable fun Matrix(phone: Phone, rowHeight: Dp = 27.dp, labels: Boolean = true, onRow: (Access?) -> Unit = {}, onApp: ((App) -> Unit)? = null) {
    val l = look; val cols = remember(phone) { Columns(phone) }; var at by remember { mutableStateOf<Int?>(null) }
    val grow = remember { Animatable(if (l.calm) 1f else 0f) }; LaunchedEffect(Unit) { grow.animateTo(1f, androidx.compose.animation.core.tween(520)) }
    val count = 24; val gapX = 2.5.dp
    Column {
        Box {
            Column(Modifier.clearAndSetSemantics { if (!labels) contentDescription = "Access by app" }, Arrangement.spacedBy(if (labels) 4.dp else 5.dp)) {
                for (r in ROWS) Row(Modifier.fillMaxWidth().height(rowHeight), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    if (labels) Txt(if (r == null) "High power" else Words.of(r).short, l.t.title.at(14).held(), Modifier.width(76.dp), max = 1)
                    Canvas(Modifier.weight(1f).height(rowHeight)) { val g = gapX.toPx(); val w = (size.width - g * (count - 1)) / count; val row = ROWS.indexOf(r)
                        for (i in 0 until count) { val a = cols.apps.getOrNull(i); val shown = grow.value * (count + ROWS.size) > i + row
                            val c = if (a == null || !shown || !cols.on(a, r)) l.c.soft else if (cols.isHot(a, r)) l.c.hot else l.c.ink
                            drawRoundRect(if (at != null && at != i) c.copy(alpha = .22f) else c, Offset(i * (w + g), 0f), Size(w, size.height), CornerRadius(3.dp.toPx())) } }
                    if (labels) Txt("${if (r == null) phone.shown.count { it.powers.isNotEmpty() } else phone.holding(r).size}", l.t.title.at(14).held(), Modifier.width(28.dp), align = TextAlign.End, max = 1)
                }
            }
            if (labels) {
                // Touch areas lie over the picture: a row opens its kind of access, a sideways drag reads one app at a time.
                // The drag sits around the rows and not above them, because a layer above would keep every tap for itself.
                Column(Modifier.fillMaxWidth().pointerInput(cols) {
                    val left = 84.dp.toPx(); val wide = size.width - left - 36.dp.toPx()
                    fun col(x: Float) = ((x - left) / wide * count).toInt().coerceIn(0, count - 1).takeIf { it < cols.apps.size }
                    detectHorizontalDragGestures(onDragStart = { at = col(it.x) }) { p, _ -> p.consume(); at = col(p.position.x) } }, Arrangement.spacedBy(0.dp)) { for (r in ROWS) { val n = if (r == null) phone.shown.count { it.powers.isNotEmpty() } else phone.holding(r).size
                    Box(Modifier.fillMaxWidth().height(rowHeight + 4.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onRow(r) }.semantics { contentDescription = "${if (r == null) "High power" else Words.of(r).name}, ${Words.plural(n, "app")}" }) } }
            }
        }
        if (onApp != null) { val a = at?.let { cols.apps.getOrNull(it) }
            Press({ a?.let(onApp) }, Modifier.fillMaxWidth().height(60.dp), 10.dp, enabled = a != null, align = Alignment.CenterStart) {
                if (a == null) Txt(if (cols.apps.size < 24) "One column for each app. Drag across to read them." else "The 24 apps with the most access, one column each. Drag across to read them.", l.t.small, color = l.c.muted)
                else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { AppIcon(a.pkg, a.label, 32.dp); Txt(a.label, l.t.title, Modifier.weight(1f), max = 1); Txt("${a.accessCount} of 8", l.t.small, color = l.c.muted); Glyph(Icon.RIGHT, 20.dp, l.c.muted) } } }
    }
}

/** A count drawn as part of a whole. */
@Composable fun Strip(part: Int, whole: Int, hot: Int = 0, height: Dp = 26.dp) { val l = look; val n = if (whole <= 0) 0 else (part * 24f / whole).roundToInt().coerceIn(if (part > 0) 1 else 0, 24); val h = if (hot <= 0 || whole <= 0) 0 else (hot * 24f / whole).roundToInt().coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(height)) { val g = 3.dp.toPx(); val w = (size.width - 23 * g) / 24; for (i in 0 until 24) drawRoundRect(if (i < h) l.c.hot else if (i < n) l.c.ink else l.c.soft, Offset(i * (w + g), 0f), Size(w, size.height), CornerRadius(3.dp.toPx())) } }

// ---------- Mosaic ----------
private class Ball(val a: Access, val n: Int, var r: Float, var x: Float, var y: Float) { var held = false }
/** Tiles that settle against each other like stones in a tray. Their size follows the number of apps. */
@Composable fun Mosaic(counts: Map<Access, Int>, height: Dp, plain: Boolean = false, onOpen: (Access) -> Unit = {}) {
    val l = look
    BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
        val w = maxWidth.value; val h = height.value; val top = counts.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        val balls = remember(counts, w, h) {
            // Even a tile for no apps must hold its icon, number and word, and the pointed shapes hold less than the round ones.
            val room = mapOf(Access.NEARBY to 1.3f, Access.ACTIVITY to 1.15f, Access.LOCATION to 1.05f)
            val weight = Access.entries.associateWith { (5600f + 7600f * (counts[it] ?: 0) / top) * (room[it] ?: 1f) }; val k = w * h * .8f / weight.values.sum()
            Access.entries.mapIndexed { i, a -> Ball(a, counts[a] ?: 0, sqrt(weight.getValue(a) * k / PI.toFloat()), w * (.16f + .68f * ((i * .618f) % 1f)), h * (.2f + .6f * ((i * .382f + .1f) % 1f))) }.also { b -> repeat(500) { relax(b, w, h) } }
        }
        var frame by remember { mutableStateOf(0) }; var moving by remember { mutableStateOf(false) }
        LaunchedEffect(moving) { while (moving) { withFrameNanos { }; repeat(3) { relax(balls, w, h) }; frame++ } }
        for (b in balls) { val word = Words.of(b.a); val tight = b.a == Access.NEARBY || b.a == Access.ACTIVITY; val shape = remember { Tile.of(b.a) }
            Box(Modifier.offset { frame; IntOffset((b.x - b.r).dp.roundToPx(), (b.y - b.r).dp.roundToPx()) }.size((b.r * 2).dp)
                .drawWithCache { val p = shape.path(size); onDrawBehind { drawPath(p, l.of(b.a)) } }
                .then(if (plain) Modifier.clearAndSetSemantics { } else Modifier
                    .pointerInput(b) { detectDragGestures({ b.held = true; moving = true }, { b.held = false }, { b.held = false }) { p, d -> p.consume(); b.x += d.x.toDp().value; b.y += d.y.toDp().value; frame++ } }
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { onOpen(b.a) }.semantics(true) { contentDescription = "${word.name}, ${Words.plural(b.n, "app")}" }), Alignment.Center) {
                if (plain) Glyph(word.icon, 34.dp, Look.DEEP)
                else Column(Modifier.offset(y = if (b.a == Access.ACTIVITY) (b.r * .06f).dp else 0.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) { Glyph(word.icon, if (b.r > 58 && !tight) 24.dp else if (b.r > 46 && !tight) 20.dp else 16.dp, Look.DEEP); Txt("${b.n}", l.t.number.at((b.r * if (tight) .42f else .49f).roundToInt(), 1.05).held(1f), color = Look.DEEP, max = 1); Txt(word.short, l.t.title.at(if (b.r > 46 && !tight) 13 else 12, 1.05).held(1.05f), color = Look.DEEP, max = 1) }
            } }
    }
}
private fun relax(b: List<Ball>, w: Float, h: Float) {
    for (a in b) if (!a.held) { a.x += (w / 2 - a.x) * .002f; a.y += (h / 2 - a.y) * .006f }
    for (i in b.indices) for (j in i + 1 until b.size) { val a = b[i]; val c = b[j]; val dx = c.x - a.x; val dy = c.y - a.y; val d = hypot(dx, dy).coerceAtLeast(.01f); val o = (a.r + c.r) * .985f - d
        if (o > 0) { val ux = dx / d * o * .5f; val uy = dy / d * o * .5f; if (!a.held) { a.x -= ux; a.y -= uy }; if (!c.held) { c.x += ux; c.y += uy } } }
    for (a in b) if (!a.held) { a.x = a.x.coerceIn(min(a.r * .97f, w / 2), max(w - a.r * .97f, w / 2)); a.y = a.y.coerceIn(min(a.r * .97f, h / 2), max(h - a.r * .97f, h / 2)) }
}

// ---------- The picker's small pictures ----------
@Composable fun Thumb(d: Design, dark: Boolean, modifier: Modifier = Modifier) = Canvas(modifier) {
    val k = size.width / 112f
    fun bar(x: Float, y: Float, w: Float, h: Float, c: Color, r: Float = h / 2) = drawRoundRect(c, Offset((x - w / 2) * k, y * k), Size(w * k, h * k), CornerRadius(r * k))
    when (d) {
        Design.DAYLIGHT -> { val ink = if (dark) Color(0xFFF2F5F8) else Color(0xFF11161D)
            drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF3B2A22), Color(0xFF1A1B20), Color(0xFF0C0E11)) else listOf(Color(0xFFC4D8EC), Color(0xFFF9E0CC), Color(0xFFF2F2F0))))
            drawOval(Color.White.copy(alpha = if (dark) .25f else .9f), Offset(15 * k, 24 * k), Size(82 * k, 64 * k), style = Stroke(1.2f * k))
            drawCircle(Brush.radialGradient(0f to Color.White, .45f to Color(0xFFFFC491), 1f to Color(0xFFF0743C), center = Offset(51 * k, 47.4f * k), radius = 30 * k), 18 * k, Offset(56 * k, 56 * k))
            ORDER.forEachIndexed { i, a -> val t = i * PI / 4 + .35; val c = Offset((56 + cos(t) * 41).toFloat() * k, (56 + sin(t) * 32).toFloat() * k); drawCircle(Look.GLASS.getValue(a).copy(alpha = if (dark) .85f else .62f), 5.6f * k, c); drawCircle(Color.White.copy(alpha = .7f), 5.6f * k, c, style = Stroke(k)) }
            bar(56f, 103f, 58f, 7f, ink); bar(56f, 114f, 38f, 7f, ink); bar(56f, 131f, 88f, 15f, ink) }
        Design.GRID -> { val ink = if (dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A); val off = if (dark) Color(0xFF262626) else Color(0xFFE9E9E6); val hot = Color(0xFFFF4A1C)
            drawRect(if (dark) Color.Black else Color.White); drawRoundRect(hot, Offset(11 * k, 14 * k), Size(24 * k, 32 * k), CornerRadius(5 * k)); bar(60f, 33f, 38f, 5f, ink); bar(54f, 41f, 26f, 5f, ink)
            for (y in 0 until 8) for (x in 0 until 12) { val on = (x * 7 + y * 5 + x * y) % 11 < 9 - x * .55; drawRoundRect(if (y == 0 && x in 4..5) hot else if (on) ink else off, Offset((11 + x * 7.6f) * k, (60 + y * 8) * k), Size(5.8f * k, 6.2f * k), CornerRadius(1.4f * k)) }
            bar(56f, 131f, 90f, 15f, ink, 4f) }
        Design.MOSAIC -> { drawRect(if (dark) Color(0xFF0A2E33) else Color(0xFF0B4047)); val light = Color(0xFFF0FAF9)
            for ((a, x, y, r) in listOf(Q(Access.LOCATION, 26, 30, 20), Q(Access.PHOTOS, 66, 28, 18), Q(Access.CONTACTS, 95, 24, 12), Q(Access.SMS, 49, 53, 13), Q(Access.ACTIVITY, 88, 50, 13), Q(Access.MICROPHONE, 24, 78, 19), Q(Access.NEARBY, 57, 80, 15), Q(Access.CAMERA, 88, 77, 18)))
                withTransform({ translate((x - r) * k, (y - r) * k) }) { drawPath(Tile.of(a).path(Size(r * 2 * k, r * 2 * k)), Look.MOSAIC.getValue(a)) }
            bar(49f, 103f, 76f, 8f, light); bar(38f, 115f, 54f, 8f, light); bar(56f, 131f, 90f, 15f, light) }
    }
}
private data class Q(val a: Access, val x: Int, val y: Int, val r: Int)
