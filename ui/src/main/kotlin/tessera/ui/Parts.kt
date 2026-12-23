package tessera.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tessera.core.Access
import tessera.core.App

/** Room the phone's own bars need at the top and bottom. */
class Bars(val top: Dp, val bottom: Dp)
val LocalBars = staticCompositionLocalOf { Bars(24.dp, 24.dp) }

/** Where app icons come from. Null while one is loading, or when an app has none. */
fun interface Icons { @Composable fun of(pkg: String): ImageBitmap? }
val LocalIcons = staticCompositionLocalOf { Icons { null } }

// ---------- Text and icons ----------
@Composable fun Txt(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = look.c.ink, max: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    BasicText(text, modifier, if (align == null) style.copy(color = color) else style.copy(color = color, textAlign = align), maxLines = max, overflow = TextOverflow.Ellipsis)
@Composable fun Head(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = look.c.ink, align: TextAlign? = null) = Txt(text, style, modifier.semantics { heading() }, color, align = align)

private val paths = HashMap<Icon, Path>()
fun DrawScope.icon(i: Icon, color: Color, side: Float = size.minDimension, at: Offset = Offset((size.width - side) / 2, (size.height - side) / 2)) {
    val p = paths.getOrPut(i) { PathParser().parsePathString(i.data).toPath() }
    withTransform({ translate(at.x, at.y); scale(side / 960f, side / 960f, Offset.Zero); translate(0f, 960f) }) { drawPath(p, color) }
}
@Composable fun Glyph(i: Icon, size: Dp = 24.dp, color: Color = look.c.ink, modifier: Modifier = Modifier) = Canvas(modifier.size(size)) { icon(i, color) }

// ---------- Touch ----------
@Composable private fun <T> motion() = if (look.calm) snap<T>() else spring<T>(if (look.isMosaic) .62f else .8f, if (look.isGrid) Spring.StiffnessMedium else Spring.StiffnessMediumLow)

/** One way to press anything: Mosaic's corners tighten, Daylight sinks a little, Grid darkens. */
@Composable fun Press(onClick: () -> Unit, modifier: Modifier = Modifier, rest: Dp, held: Dp = rest, label: String? = null, role: Role = Role.Button, enabled: Boolean = true, fill: Color = Color.Transparent, border: Color = Color.Transparent, align: Alignment = Alignment.Center, content: @Composable BoxScope.() -> Unit) {
    val s = remember { MutableInteractionSource() }; val down by s.collectIsPressedAsState()
    val r by animateDpAsState(if (down && look.isMosaic) held else rest, motion())
    val z by animateFloatAsState(if (down && look.isDay && !look.calm) .97f else 1f, motion())
    val shape = RoundedCornerShape(r)
    Box(modifier.scale(z).clip(shape).background(fill).border(1.dp, border, shape).background(if (down && !look.isMosaic) look.c.ink.copy(alpha = .07f) else Color.Transparent)
        .clickable(s, null, enabled, label, role, onClick), align, content = content)
}

enum class Tone { PRIMARY, SOFT, PLAIN, HOT, ON_HERO, ON_HERO_SOFT }

@Composable fun Action(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tone: Tone = Tone.SOFT, big: Boolean = false, icon: Icon? = null, after: Icon? = null, small: Boolean = false) {
    val l = look; val h = if (big) 68.dp else if (small) 48.dp else 56.dp
    val r = if (l.isGrid) (if (big) 16.dp else 14.dp) else h / 2
    val (fill, ink) = when (tone) {
        Tone.PRIMARY -> l.c.primary to l.c.onPrimary; Tone.SOFT -> (if (l.isDay) l.c.panel else l.c.soft) to l.c.ink; Tone.PLAIN -> Color.Transparent to l.c.ink; Tone.HOT -> l.c.hot to l.c.onHot
        Tone.ON_HERO -> if (l.isGrid) Color.White to Color(0xFF0A0A0A) else Color(0xFFF0FAF9) to Color(0xFF0B4047); Tone.ON_HERO_SOFT -> Color(0x1FFFFFFF) to l.c.onHero
    }
    Press(onClick, modifier.defaultMinSize(minHeight = h), r, if (big) 20.dp else 14.dp, fill = fill, border = if (l.isDay && tone == Tone.SOFT) l.c.edge else Color.Transparent) {
        Row(Modifier.padding(horizontal = if (small) 16.dp else if (icon != null && !big) 12.dp else 22.dp, vertical = 8.dp).then(if (l.isGrid && big && after != null) Modifier.fillMaxWidth() else Modifier), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            if (icon != null) Glyph(icon, 22.dp, ink)
            Txt(text, l.t.title.at(if (big) 18 else if (small) 15 else 16), if (l.isGrid && big && after != null) Modifier.weight(1f) else Modifier, ink, align = if (l.isGrid && big && after != null) TextAlign.Start else TextAlign.Center)
            if (after != null) Glyph(after, 22.dp, ink)
        }
    }
}

@Composable fun RoundIcon(i: Icon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = look.c.ink, filled: Boolean = false) =
    Press(onClick, modifier.size(48.dp).semantics { contentDescription = label }, 24.dp, 14.dp, fill = if (filled) (if (look.isDay) look.c.panel else look.c.soft) else Color.Transparent, border = if (filled && look.isDay) look.c.edge else Color.Transparent) { Glyph(i, 24.dp, color) }

@Composable fun Link(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Icon? = null) = Press(onClick, modifier.defaultMinSize(minHeight = 48.dp), 12.dp) {
    Row(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { if (icon != null) Glyph(icon, 18.dp, look.c.primary); Txt(text, look.t.title.at(15), color = look.c.primary) }
}

// ---------- Marks ----------
enum class Shade { ACCESS, HOT, GOOD, QUIET }

/** The sign for a kind of access, or for something of the app's own. Each design draws it its own way. */
@Composable fun Mark(size: Dp, access: Access? = null, icon: Icon? = null, shade: Shade = Shade.ACCESS, part: Float = .5f, bare: Boolean = false) {
    val l = look; val i = icon ?: access?.let { Words.of(it).icon } ?: Icon.CHECK
    when (l.design) {
        Design.DAYLIGHT -> { val g = when (shade) { Shade.HOT -> Color(0xFFE0502C); Shade.GOOD -> Color(0xFF23A36B); Shade.QUIET -> Color(0xFF8595A6); Shade.ACCESS -> access?.let(l::of) ?: Color(0xFF5F88B8) }
            Canvas(Modifier.size(size)) { bead(g, l.dark); icon(i, beadInk(g, l.dark), this.size.width * part * .94f) } }
        Design.GRID -> Box(Modifier.size(if (bare) size * .62f else size).then(if (bare) Modifier else Modifier.clip(RoundedCornerShape(size * .26f)).background(if (shade == Shade.HOT) l.c.hot else l.c.soft)), if (bare) Alignment.CenterStart else Alignment.Center) {
            Glyph(i, if (bare) 26.dp else size * part, if (shade == Shade.HOT) (if (bare) l.c.hot else l.c.onHot) else l.c.ink) }
        Design.MOSAIC -> { val fill = when (shade) { Shade.HOT -> l.c.hot; Shade.GOOD -> Look.MOSAIC.getValue(Access.CONTACTS); Shade.QUIET -> l.c.line2; Shade.ACCESS -> access?.let(l::of) ?: l.c.tint }
            val tile = remember(access, shade) { if (shade == Shade.HOT) Tile.Burst else if (shade == Shade.GOOD) Tile.of(Access.CONTACTS) else access?.let { Tile.of(it) } ?: Tile.Circle }
            Canvas(Modifier.size(size)) { drawPath(tile.path(this.size), fill); icon(i, if (shade == Shade.QUIET || (access == null && shade == Shade.ACCESS)) l.c.ink else Look.DEEP, this.size.width * part) } }
    }
}
fun beadInk(g: Color, dark: Boolean) = if (dark) g.mix(Color.White, .6f) else g.mix(Color(0xFF06121F), .38f)
/** A small glass bead, lit from the upper left. */
fun DrawScope.bead(g: Color, dark: Boolean, center: Offset = this.center, r: Float = size.minDimension / 2) {
    val base = if (dark) Color(0xFF0C1016).mix(g, .48f) else Color.White.mix(g, .26f)
    drawCircle(base, r, center)
    drawCircle(Brush.verticalGradient(listOf(Color.Transparent, g.copy(alpha = if (dark) .5f else .34f)), center.y + r * .1f, center.y + r), r, center)
    drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = if (dark) .44f else 1f), .45f to Color.White.copy(alpha = if (dark) .1f else .6f), 1f to Color.Transparent, center = center + Offset(-r * .34f, -r * .5f), radius = r * .95f), r, center)
    drawCircle(Color.White.copy(alpha = if (dark) .22f else .7f), r - .5f, center, style = Stroke(1f))
}

/** What an app holds, at a glance. */
@Composable fun Holds(app: App) {
    val l = look; val on = Access.entries.filter { app.grant(it).isOn }
    val says = Modifier.clearAndSetSemantics { contentDescription = if (on.isEmpty()) "No access" else on.joinToString { Words.of(it).name } }
    if (on.isEmpty()) return Txt("No access", l.t.small, says, l.c.muted)
    when (l.design) {
        Design.GRID -> Canvas(says.size(73.dp, 22.dp)) { val w = 7.dp.toPx(); val g = 2.4.dp.toPx(); Access.entries.forEachIndexed { i, a -> drawRoundRect(if (a in on) l.c.ink else l.c.soft, Offset(i * (w + g), 0f), Size(w, size.height), CornerRadius(2.dp.toPx())) } }
        else -> Row(says, Arrangement.spacedBy(if (l.isDay) 6.dp else 3.dp), Alignment.CenterVertically) {
            for (a in on.take(if (on.size > 5) 4 else 5)) if (l.isDay) Glyph(Words.of(a).icon, 17.dp, l.of(a).mix(if (l.dark) Color.White else Color(0xFF06121F), if (l.dark) .38f else .16f)) else Mark(22.dp, a, part = .56f)
            if (on.size > 5) Txt("+${on.size - 4}", l.t.small.at(13), color = l.c.muted)
        }
    }
}

@Composable fun AppIcon(pkg: String, label: String, size: Dp = 48.dp) {
    val b = LocalIcons.current.of(pkg)
    if (b != null) Image(b, null, Modifier.size(size))
    else Box(Modifier.size(size).clip(RoundedCornerShape(size * .31f)).background(look.c.soft), Alignment.Center) { Txt(label.take(1).uppercase(), look.t.h2.at(size.value * .42f), color = look.c.muted) }
}

@Composable fun Logo(size: Dp = 28.dp) {
    val l = look
    Canvas(Modifier.size(size)) { val k = this.size.width / 28f
        when (l.design) {
            Design.DAYLIGHT -> { drawCircle(Brush.radialGradient(0f to Color.White, .45f to Color(0xFF9CC6F2), 1f to Color(0xFF2C6CB8), center = Offset(11f * k, 10f * k), radius = 13f * k), 8.6f * k)
                withTransform({ rotate(-24f) }) { drawOval(Color(0xFFF08A5D), Offset(1f * k, 8.6f * k), Size(26f * k, 10.8f * k), style = Stroke(1.9f * k)) } }
            Design.GRID -> for (y in 0..2) for (x in 0..2) drawRoundRect(if (x == 2 && y == 0) l.c.hot else l.c.ink.copy(alpha = if ((x + y * 2) % 3 == 1) .22f else 1f), Offset((2 + x * 8.6f) * k, (2 + y * 8.6f) * k), Size(6.8f * k, 6.8f * k), CornerRadius(1.8f * k))
            Design.MOSAIC -> for ((t, c, at) in listOf(Triple(Tile.of(Access.CONTACTS), Look.MOSAIC.getValue(Access.LOCATION), Offset(0f, 0f)), Triple(Tile.of(Access.CAMERA), Look.MOSAIC.getValue(Access.CAMERA), Offset(14f, 0f)), Triple(Tile.of(Access.PHOTOS), Look.MOSAIC.getValue(Access.MICROPHONE), Offset(0f, 14f)), Triple(Tile.Circle, Color(0xFFFF7E62), Offset(14.6f, 14.6f))))
                withTransform({ translate(at.x * k, at.y * k) }) { drawPath(t.path(Size(13.2f * k, 13.2f * k)), c) }
        }
    }
}
@Composable fun Brand(color: Color = look.c.ink) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Logo(); Txt("Tessera", look.t.h2.at(19), color = color) }

// ---------- Panels and rows ----------
@Composable fun Modifier.panel(shape: Shape = RoundedCornerShape(look.round), fill: Color = look.c.panel): Modifier = clip(shape).background(fill).border(1.dp, if (look.isMosaic) Color.Transparent else look.c.edge, shape)
@Composable fun Card(modifier: Modifier = Modifier, fill: Color = look.c.panel, onClick: (() -> Unit)? = null, pad: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    if (onClick == null) Column(modifier.fillMaxWidth().panel(fill = fill).padding(pad), content = content)
    else Press(onClick, modifier.fillMaxWidth(), look.round, fill = fill, border = if (look.isMosaic) Color.Transparent else look.c.edge, align = Alignment.TopStart) { Column(Modifier.fillMaxWidth().padding(pad), content = content) }
}

/** One row of a list. The first and last know their place, so long lists can be built as they scroll. */
@Composable fun Item(first: Boolean, last: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, role: Role = Role.Button, content: @Composable RowScope.() -> Unit) {
    val l = look; val s = remember { MutableInteractionSource() }; val down by s.collectIsPressedAsState()
    val out = 28.dp; val inner by animateDpAsState(if (down) out else 8.dp, motion())
    val shape = when (l.design) { Design.GRID -> RoundedCornerShape(0.dp)
        Design.DAYLIGHT -> RoundedCornerShape(if (first) l.round else 0.dp, if (first) l.round else 0.dp, if (last) l.round else 0.dp, if (last) l.round else 0.dp)
        Design.MOSAIC -> RoundedCornerShape(if (first) out else inner, if (first) out else inner, if (last) out else inner, if (last) out else inner) }
    val line = l.c.line
    Row(modifier.fillMaxWidth().padding(bottom = if (l.isMosaic && !last) 3.dp else 0.dp).clip(shape).background(if (l.isGrid) Color.Transparent else l.c.panel).background(if (down && !l.isMosaic) l.c.soft else Color.Transparent)
        .drawBehind { val inset = if (l.isDay) 16.dp.toPx() else 0f; val w = 1.dp.toPx()
            if (l.isDay && !first) drawRect(line, Offset(inset, 0f), Size(size.width - 2 * inset, w))
            if (l.isGrid) { if (first) drawRect(line, size = Size(size.width, w)); drawRect(line, Offset(0f, size.height - w), Size(size.width, w)) } }
        .then(if (onClick == null) Modifier else Modifier.clickable(s, null, role = role, onClick = onClick))
        .defaultMinSize(minHeight = 72.dp).padding(horizontal = if (l.isGrid) 0.dp else 16.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically, content)
}
@Composable fun RowScope.Lines(title: String, sub: String? = null, max: Int = 2) = Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Txt(title, look.t.title, max = max); if (!sub.isNullOrEmpty()) Txt(sub, look.t.small, color = look.c.muted, max = 3) }
@Composable fun Go() = Glyph(Icon.RIGHT, 22.dp, look.c.muted)

/** A short list that is always built whole. */
@Composable fun Group(vararg rows: (@Composable (Boolean, Boolean) -> Unit)?) { val r = rows.filterNotNull(); Column { r.forEachIndexed { i, x -> x(i == 0, i == r.lastIndex) } } }
fun row(lead: @Composable () -> Unit, title: String, sub: String? = null, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = { if (onClick != null) Go() }): @Composable (Boolean, Boolean) -> Unit = { a, b -> Item(a, b, onClick = onClick) { lead(); Lines(title, sub); end() } }
fun switchRow(title: String, sub: String?, on: Boolean, lead: (@Composable () -> Unit)? = null, change: (Boolean) -> Unit): @Composable (Boolean, Boolean) -> Unit = { a, b ->
    Item(a, b, Modifier.semantics { toggleableState = if (on) ToggleableState.On else ToggleableState.Off }, { change(!on) }, Role.Switch) { lead?.invoke(); Lines(title, sub); Switch(on) } }

@Composable fun Section(title: String, note: String? = null, end: (@Composable () -> Unit)? = null) = Row(Modifier.fillMaxWidth().padding(start = if (look.isGrid) 0.dp else 6.dp, top = if (look.isGrid) 28.dp else 22.dp, bottom = 8.dp).defaultMinSize(minHeight = 34.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Head(title, look.t.h2, Modifier.weight(1f)); if (note != null) Txt(note, look.t.small, Modifier.padding(end = 6.dp), look.c.muted); end?.invoke()
}

@Composable fun Switch(on: Boolean) {
    val l = look; val x by animateFloatAsState(if (on) 1f else 0f, motion()); val fill by animateColorAsState(if (on) l.c.primary else l.c.line2)
    Canvas(Modifier.size(56.dp, 34.dp)) { val r = if (l.isGrid) 9.dp.toPx() else size.height / 2
        drawRoundRect(fill, cornerRadius = CornerRadius(r)); val d = (20.dp + 4.dp * x).toPx(); val at = Offset((7.dp + 19.dp * x).toPx(), (size.height - d) / 2)
        drawRoundRect(if (on) l.c.onPrimary else l.c.muted, at, Size(d, d), CornerRadius(if (l.isGrid) 5.dp.toPx() else d / 2)) }
}

@Composable fun Chip(text: String, on: Boolean, onClick: () -> Unit, tick: Boolean = true) {
    val l = look; val r by animateDpAsState(when (l.design) { Design.GRID -> 10.dp; Design.DAYLIGHT -> 24.dp; Design.MOSAIC -> if (on) 24.dp else 14.dp }, motion())
    Press(onClick, Modifier.defaultMinSize(minHeight = 48.dp).semantics { selected = on }, r, 22.dp, fill = if (on) l.c.primary else if (l.isDay) l.c.panel else l.c.soft, border = if (l.isDay && !on) l.c.edge else Color.Transparent) {
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (on && tick) Glyph(Icon.CHECK, 18.dp, l.c.onPrimary); Txt(text, l.t.title.at(15), color = if (on) l.c.onPrimary else l.c.ink) } }
}
/** Chips that scroll sideways past the page's own margins. */
@Composable fun Chips(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp), content = content)

@Composable fun Choice(options: List<String>, at: Int, onPick: (Int) -> Unit) {
    val l = look
    Row(Modifier.fillMaxWidth().then(if (l.isMosaic) Modifier else Modifier.clip(RoundedCornerShape(if (l.isDay) 27.dp else 12.dp)).background(l.c.soft).padding(3.dp)), Arrangement.spacedBy(if (l.isMosaic) 3.dp else 0.dp)) {
        options.forEachIndexed { i, o -> val on = i == at; val e = 24.dp; val s = 10.dp
            val a by animateDpAsState(if (on || i == 0) e else s, motion()); val b by animateDpAsState(if (on || i == options.lastIndex) e else s, motion())
            val shape = when (l.design) { Design.DAYLIGHT -> CircleShape; Design.GRID -> RoundedCornerShape(9.dp); Design.MOSAIC -> RoundedCornerShape(a, b, b, a) }
            Box(Modifier.weight(1f).height(48.dp).clip(shape).background(if (on) l.c.primary else if (l.isMosaic) l.c.soft else Color.Transparent).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { onPick(i) }.semantics { selected = on }, Alignment.Center) { Txt(o, l.t.title.at(15), color = if (on) l.c.onPrimary else l.c.ink, max = 1) } }
    }
}

@Composable fun HotPill(text: String = "Worth a look") { val l = look; Box(Modifier.clip(RoundedCornerShape(if (l.isGrid) 7.dp else 12.dp)).background(if (l.isGrid) l.c.hot else l.c.hotSoft).padding(horizontal = 10.dp, vertical = 4.dp)) { Txt(text, l.t.title.at(13), color = if (l.isGrid) l.c.onHot else l.c.onHotSoft, max = 1) } }

@Composable fun Meter(part: Float, modifier: Modifier = Modifier, color: Color = look.c.wifi) { val l = look; Canvas(modifier.fillMaxWidth().height(8.dp)) { val r = CornerRadius(if (l.isGrid) 3.dp.toPx() else size.height / 2); drawRoundRect(l.c.soft, cornerRadius = r); if (part > 0) drawRoundRect(color, size = Size((size.width * part).coerceAtLeast(size.height), size.height), cornerRadius = r) } }

/** A line of words with a sign beside it, for things worth knowing and not for alarm. */
@Composable fun Note(icon: Icon, title: String, text: String, modifier: Modifier = Modifier, hot: Boolean = false, end: (@Composable () -> Unit)? = null) { val l = look; val ink = if (hot) l.c.onHotSoft else l.c.ink
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(l.round)).background(if (hot) l.c.hotSoft else l.c.soft).padding(18.dp), Arrangement.spacedBy(14.dp)) { Glyph(icon, 24.dp, ink); Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Txt(title, l.t.title, color = ink); Txt(text, l.t.small, color = if (hot) ink else l.c.muted); end?.invoke() } } }

// ---------- Bars ----------
@Composable fun TopBar(onBack: () -> Unit, title: String = "", back: Icon = Icon.BACK, color: Color = look.c.ink, end: (@Composable () -> Unit)? = null) = Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = LocalBars.current.top + 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    RoundIcon(back, if (back == Icon.CLOSE) "Close" else "Back", onBack, color = color); Txt(title, look.t.h2, Modifier.weight(1f).padding(horizontal = 6.dp), color, 1); end?.invoke()
}

enum class Tab(val label: String, val icon: Icon) { TODAY("Today", Icon.HOME), APPS("Apps", Icon.APPS), DATA("Data", Icon.DATA), TIMELINE("Timeline", Icon.TIMELINE) }

@Composable fun NavBar(at: Tab, modifier: Modifier = Modifier, go: (Tab) -> Unit) {
    val l = look; val bottom = LocalBars.current.bottom
    @Composable fun RowScope.cell(t: Tab) { val on = t == at
        val ink = when (l.design) { Design.DAYLIGHT -> if (on) l.c.onPrimary else l.c.muted; Design.GRID -> if (on) l.c.ink else l.c.muted; Design.MOSAIC -> if (on) Color(0xFF0B4047) else l.c.mutedHero }
        val fill = when (l.design) { Design.DAYLIGHT -> if (on) l.c.primary else Color.Transparent; Design.GRID -> Color.Transparent; Design.MOSAIC -> if (on) Color(0xFFF0FAF9) else Color.Transparent }
        val bar = l.c.ink
        Press({ go(t) }, Modifier.weight(1f).height(if (l.isGrid) 68.dp else 60.dp).semantics { selected = on }.then(if (l.isGrid && on) Modifier.drawBehind { drawRect(bar, Offset(size.width * .22f, 0f), Size(size.width * .56f, 3.dp.toPx())) } else Modifier), if (l.isGrid) 0.dp else 30.dp, 14.dp, role = Role.Tab, fill = fill) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) { Glyph(t.icon, 24.dp, ink); Txt(t.label, l.t.title.at(13).held(), color = ink, max = 1) } } }
    if (l.isGrid) Column(modifier.fillMaxWidth().background(l.c.bg)) { Box(Modifier.fillMaxWidth().height(1.dp).background(l.c.line)); Row(Modifier.padding(horizontal = 8.dp)) { Tab.entries.forEach { cell(it) } }; Spacer(Modifier.height(bottom)) }
    else Box(modifier.fillMaxWidth().background(Brush.verticalGradient(0f to l.c.bg.copy(alpha = 0f), (if (l.isMosaic) .9f else .62f) to l.c.bg.copy(alpha = if (l.isMosaic) .9f else 1f))).padding(start = if (l.isDay) 26.dp else 16.dp, end = if (l.isDay) 26.dp else 16.dp, top = 26.dp, bottom = bottom.coerceAtLeast(14.dp) + 4.dp), Alignment.Center) {
        val fill = if (l.isMosaic) l.c.hero else if (l.dark) Color(0xFF2A313A) else Color(0xFFF1F5F8)
        Row(Modifier.widthIn(max = 460.dp).shadow(if (l.dark) 0.dp else 14.dp, RoundedCornerShape(38.dp), ambientColor = Color(0x661B355A), spotColor = Color(0x661B355A)).clip(RoundedCornerShape(38.dp)).background(fill).border(1.dp, if (l.isMosaic) Color.Transparent else if (l.dark) Color(0x2EFFFFFF) else Color.White, RoundedCornerShape(38.dp)).padding(7.dp), Arrangement.spacedBy(4.dp)) { Tab.entries.forEach { cell(it) } }
    }
}
