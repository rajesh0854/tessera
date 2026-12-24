package tessera.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tessera.core.Access
import tessera.core.Alike
import tessera.core.Clean
import tessera.core.Clutter
import tessera.core.Media

/** How much of the photo library Android lets the app see. PICKED is "Select photos", where a clean-up would miss most. */
enum class Photos { NONE, PICKED, ALL }

/** Where a search for clutter stands. [done] of [of] photos have been looked at. */
@Immutable data class Search(val running: Boolean = false, val done: Int = 0, val of: Int = 0)

/** Where small pictures of photos come from. Null while one is loading, or when it can't be read. */
fun interface Thumbs { @Composable fun of(m: Media): ImageBitmap? }
val LocalThumbs = staticCompositionLocalOf { Thumbs { null } }

fun icon(k: Clutter) = when (k) { Clutter.COPIES -> Icon.COPIES; Clutter.SIMILAR -> Icon.SIMILAR; Clutter.BLURRY -> Icon.BLUR; Clutter.WHATSAPP -> Icon.CHAT; Clutter.LARGE -> Icon.VIDEO; Clutter.SCREENSHOTS -> Icon.SCREENSHOT }
/** Only to tell the rows and the bar apart. The names are always there too. */
fun tint(k: Clutter) = when (k) { Clutter.COPIES -> Access.CONTACTS; Clutter.SIMILAR -> Access.LOCATION; Clutter.BLURRY -> Access.SMS; Clutter.WHATSAPP -> Access.ACTIVITY; Clutter.LARGE -> Access.MICROPHONE; Clutter.SCREENSHOTS -> Access.CAMERA }
fun title(k: Clutter) = when (k) { Clutter.COPIES -> "Extra copies"; Clutter.SIMILAR -> "Similar photos"; Clutter.BLURRY -> "Blurry photos"; Clutter.WHATSAPP -> "Old WhatsApp media"; Clutter.LARGE -> "Large videos"; Clutter.SCREENSHOTS -> "Old screenshots" }
private fun files(n: Int, k: Clutter) = Words.plural(n, when (k) { Clutter.COPIES, Clutter.WHATSAPP -> "file"; Clutter.LARGE -> "video"; Clutter.SCREENSHOTS -> "screenshot"; else -> "photo" })
private fun months(n: Int) = if (n == 12) "1 year" else Words.plural(n, "month")

@Composable fun Tick(on: Boolean, size: Dp = 28.dp, ring: Color = look.c.muted) { val l = look
    Box(Modifier.size(size).clip(RoundedCornerShape(if (l.isGrid) 7.dp else size / 2)).background(if (on) l.c.primary else Color.Transparent).border(2.dp, if (on) Color.Transparent else ring, RoundedCornerShape(if (l.isGrid) 7.dp else size / 2)), Alignment.Center) { if (on) Glyph(Icon.CHECK, size * .72f, l.c.onPrimary) } }

/** The card on Today. One tap looks for everything at once and shows what it found. */
@Composable fun OptimizeCard() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val known = s.prefs.canFree >= 0; val m = l.isMosaic; val ink = if (m) Look.DEEP else l.c.ink
    Column(Modifier.fillMaxWidth().then(if (m) Modifier.clip(RoundedCornerShape(l.round)).background(l.of(Access.CONTACTS)) else Modifier.panel()).padding(20.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (m) Glyph(Icon.CLEAN, 44.dp, ink) else Mark(56.dp, Access.CONTACTS, Icon.CLEAN)
            Column(Modifier.weight(1f)) { if (known) { Txt(Words.size(s.prefs.canFree), l.t.number.at(34, 1.1), color = ink, max = 1); Txt("you could free up. Looked ${Words.ago(s.prefs.lookedAt, s.now)}", l.t.small, color = if (m) ink else l.c.muted) }
                else { Txt("Free up space", l.t.h2, color = ink); Txt("Finds photo and video clutter and apps you don’t open.", l.t.small, color = if (m) ink else l.c.muted) } } }
        Press({ nav.go(Page.Optimize); s.host.look() }, Modifier.fillMaxWidth().padding(top = 16.dp).defaultMinSize(minHeight = 56.dp), if (l.isGrid) 14.dp else 28.dp, 14.dp, fill = if (m) Look.DEEP else l.c.primary) { Txt("Optimize", l.t.title, color = if (m) Color(0xFFF0FAF9) else l.c.onPrimary) }
    }
}

@Composable fun Optimize() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return; val c = s.clean; val unused = p.unused(s.now)
    LaunchedEffect(p.checkedAt, p.unusedDays) { unused.forEach { s.host.loadApp(it.pkg) } }
    val appBytes = unused.sumOf { s.appSize[it.pkg] ?: 0 }; val go = remember(c, s.choice) { if (c == null) emptyList() else s.choice.files(c) }; val bytes = go.sumOf { it.size }
    val total = (c?.total ?: 0) + appBytes; val busy = s.search.running
    Box(Modifier.fillMaxSize()) {
        Scroller(Sky.CLEAR) { wide { TopBar({ nav.pop() }) { RoundIcon(Icon.TUNE, "Clean-up settings", { nav.go(Page.CleanRules) }) } }; put {
            Head("Optimize", l.t.display, Modifier.padding(bottom = 18.dp))
            when {
                busy -> Looking(s.search)
                !s.hasPhotos -> { }
                s.photos == Photos.NONE || (s.photos == Photos.PICKED && c == null) -> AskPhotos(s)
                else -> Card(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    if (total == 0L && c?.isEmpty != false && unused.isEmpty()) { Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { Mark(64.dp, icon = Icon.CHECK, shade = Shade.GOOD); Column(Modifier.weight(1f)) { Txt("Nothing to clear", l.t.h2); Txt("No clutter by your settings, and no unused apps.", l.t.small, color = l.c.muted) } } }
                    else { Txt("You could free up", l.t.body.at(15), color = l.c.muted); Txt(Words.size(total), l.t.number.at(54, 1.1).held(), max = 1); if (c != null) { Spacer(Modifier.height(12.dp)); Parts(c, appBytes) } } }
            }
            if (!busy && c != null) { val kinds = s.prefs.clean.kinds.sorted().filter { c.extra(it).isNotEmpty() }
                if (kinds.isNotEmpty()) { Section("Photos and videos")
                    Group(*kinds.map { k -> val n = c.extra(k).size; val on = k in s.choice.kinds
                        val r: @Composable (Boolean, Boolean) -> Unit = { a, b -> Item(a, b, onClick = { nav.go(Page.Pile(k)) }) { Mark(48.dp, tint(k), icon(k)); Lines(title(k), "${files(n, k)}, ${Words.size(c.size(k))}")
                            Press({ s.choice = s.choice.toggle(k, c) }, Modifier.size(48.dp).semantics { contentDescription = "Remove ${title(k).lowercase()}"; toggleableState = if (on) ToggleableState.On else ToggleableState.Off }, 24.dp, role = Role.Checkbox) { Tick(on) } } }; r }.toTypedArray())
                    Txt("Tap a row to see the files. Favourites are never included.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 12.dp), l.c.muted) }
                else if (s.photos == Photos.ALL) { Section("Photos and videos"); Card { Txt("No clutter found with your settings.", l.t.body, color = l.c.muted) } } }
            if (!busy && s.photos == Photos.PICKED && c != null) { Spacer(Modifier.height(8.dp)); Note(Icon.EYE_OFF, "Only the photos you picked were checked", "Allow all photos to find the rest.") { Link("Allow all photos", { s.host.askPhotos() }) } }
            if (!busy) { Section("Apps")
                if (!p.usage) Group(row({ Mark(48.dp, Access.PHOTOS, Icon.HOURGLASS) }, "Find unused apps", "Turn on usage access to see when apps were last opened.", { nav.go(Page.AskUsage) }))
                else Group(row({ Mark(48.dp, Access.PHOTOS, Icon.HOURGLASS) }, if (unused.isEmpty()) "No unused apps" else Words.plural(unused.size, "unused app"), if (unused.isEmpty()) "Nothing left unopened for ${p.unusedDays} days or more" else "${Words.size(appBytes)}, not opened for ${p.unusedDays} days or more", { nav.go(Page.Unused) }))
                Spacer(Modifier.height(if (go.isEmpty()) 12.dp else 110.dp)) }
        } }
        if (!busy && go.isNotEmpty()) Foot { Action(if (s.canBin && s.prefs.bin) "Move ${Words.plural(go.size, "file")} to the bin" else "Delete ${Words.plural(go.size, "file")}, ${Words.size(bytes)}", { ask(s, nav, go) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true) }
    }
}
/** Android asks its own question from Android 11. Before that the app has to ask, because nothing comes back. */
private fun ask(s: Session, nav: Nav, go: List<Media>) { if (s.canBin) s.host.remove(go) else nav.sheet = Sheet.Delete }

/** A button that stays in reach while the list above it scrolls. */
@Composable fun Foot(content: @Composable () -> Unit) { val l = look; Box(Modifier.fillMaxSize(), Alignment.BottomCenter) { Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to l.c.bg.copy(alpha = 0f), .4f to l.c.bg.copy(alpha = .94f), 1f to l.c.bg)).padding(start = LocalSide.current, end = LocalSide.current, top = 28.dp, bottom = LocalBars.current.bottom.coerceAtLeast(12.dp) + 10.dp)) { content() } } }

@Composable private fun Looking(x: Search) { val l = look
    Card(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Txt("Looking through your photos and videos", l.t.body.at(15), color = l.c.muted)
        Txt(if (x.of == 0) "Starting" else "${x.done * 100 / x.of.coerceAtLeast(1)}%", l.t.number.at(54, 1.1).held(), max = 1); Spacer(Modifier.height(12.dp))
        val move = if (l.calm) null else rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart))
        val soft = l.c.soft; val on = l.c.primary; Canvas(Modifier.fillMaxWidth().height(10.dp).clearAndSetSemantics { }) { val r = CornerRadius(if (l.isGrid) 3.dp.toPx() else size.height / 2); drawRoundRect(soft, cornerRadius = r); val part = if (x.of == 0) 0f else x.done.toFloat() / x.of
            if (part > 0) drawRoundRect(on, size = Size((size.width * part).coerceAtLeast(size.height), size.height), cornerRadius = r) else if (move != null) drawRoundRect(on, Offset((size.width * 1.3f) * move.value - size.width * .3f, 0f).let { it.copy(x = it.x.coerceAtLeast(0f)) }, Size(size.width * .22f, size.height), r) }
        Txt("Each photo is looked at once, on this phone. The next search is much quicker.", l.t.small, Modifier.padding(top = 14.dp), l.c.muted) } }

@Composable private fun AskPhotos(s: Session) { val l = look
    Card { Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { Mark(60.dp, Access.PHOTOS); Txt("Let Tessera look at your photos", l.t.h2, Modifier.weight(1f)) }
        Txt("It looks for copies, blurry shots and old WhatsApp media. Your photos never leave this phone, because Tessera has no internet permission.", l.t.body, Modifier.padding(top = 14.dp, bottom = 18.dp), l.c.muted)
        Action(if (s.photosRefused) "Open Android settings" else "Allow photos and videos", { if (s.photosRefused) s.host.open(Place.APP_INFO) else s.host.askPhotos() }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true)
        if (s.photosRefused) Txt("Tap Permissions, then Photos and videos, then Always allow all.", l.t.small, Modifier.padding(top = 12.dp), l.c.muted) } }

/** How the total is made up. A file in two kinds is drawn in the first one only, so the bar adds up. */
@Composable private fun Parts(c: Clean, apps: Long) { val l = look; val seen = HashSet<String>(); val list = c.piles.keys.sorted().map { k -> k to c.extra(k).filter { seen.add(it.key) }.sumOf { it.size } }.filter { it.second > 0 }
    val rest = l.c.line2; Canvas(Modifier.fillMaxWidth().height(14.dp).clearAndSetSemantics { }) { val all = (list.sumOf { it.second } + apps).coerceAtLeast(1); val g = 3.dp.toPx(); var x = 0f; val n = list.size + if (apps > 0) 1 else 0; val room = size.width - g * (n - 1); val r = CornerRadius(if (l.isGrid) 3.dp.toPx() else size.height / 2)
        val parts = list.map { l.of(tint(it.first)) to it.second } + if (apps > 0) listOf(rest to apps) else emptyList()
        // Every kind can be seen, however little it is, and the others share what is left.
        val least = 4.dp.toPx(); val tiny = parts.filter { room * it.second / all < least }; val share = (room - tiny.size * least) / (all - tiny.sumOf { it.second }).coerceAtLeast(1)
        for ((i, e) in parts.withIndex()) { val w = if (e in tiny) least else (share * e.second).coerceAtLeast(least); drawRoundRect(if (l.isGrid) l.c.ink.copy(alpha = 1f - i * .13f) else e.first, Offset(x, 0f), Size(w, size.height), r); x += w + g } } }

// ---------- One kind ----------
@Composable fun PilePage(k: Clutter) {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val c = s.clean ?: return; val piles = c.of(k); val gone = remember(c, s.choice) { s.choice.files(c).map { it.key }.toSet() }; val mine = piles.flatMap { it.items }.distinctBy { it.key }.filter { it.key in gone }
    if (piles.isEmpty()) return Scroller { wide { TopBar({ nav.pop() }) }; put { Head(title(k), l.t.h1, Modifier.padding(bottom = 12.dp)); Card { Txt("Nothing left here.", l.t.body, color = l.c.muted) } } }
    val on = k in s.choice.kinds; val cols = 3; val grouped = piles.any { it.keep != null }
    Box(Modifier.fillMaxSize()) {
        Scroller {
            wide { TopBar({ nav.pop() }) { RoundIcon(Icon.TUNE, "Clean-up settings", { nav.go(Page.CleanRules) }) } }
            put { Head(title(k), l.t.h1); val r = s.prefs.clean
                Txt(when (k) { Clutter.COPIES -> "These files are exactly the same. One of each stays."; Clutter.SIMILAR -> "Taken close together and nearly the same. The sharpest one stays."; Clutter.BLURRY -> "No part of these looks sharp. Fog and night skies can end up here too, so take a look."; Clutter.WHATSAPP -> "Saved by WhatsApp ${months(r.whatsappMonths)} ago or more. Removing them here removes them from the chats too."; Clutter.LARGE -> "Videos of ${r.largeMb} MB or more, the largest first."; Clutter.SCREENSHOTS -> "Taken ${months(r.screenshotMonths)} ago or more." }, l.t.body, Modifier.padding(top = 8.dp, bottom = 14.dp), l.c.muted)
                Group(switchRow(c.extra(k).size.let { n -> if (on) "${if (n == 1) "" else "All "}${files(n, k)} picked" else "Pick ${if (n == 1) "" else "all "}${files(n, k)}" }, Words.size(c.size(k)), on) { s.choice = s.choice.toggle(k, c) })
                Txt("Tap one to pick it or leave it. Hold one to open it.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 14.dp), l.c.muted) }
            if (grouped) many(piles, { it.items.first().key }) { p, _, _ -> Card(Modifier.padding(bottom = 10.dp), pad = 12.dp) { for (r in p.items.chunked(cols)) Row(Modifier.padding(bottom = if (p.items.size > cols) 6.dp else 0.dp), Arrangement.spacedBy(6.dp)) { for (m in r) Shot(m, m.key in gone, m == p.keep && m.key !in gone, Modifier.weight(1f)); repeat(cols - r.size) { Spacer(Modifier.weight(1f)) } }
                Txt("${Words.size(p.extra.sumOf { it.size })} extra, ${Words.date(p.items.first().at)}", l.t.small, Modifier.padding(start = 4.dp, top = 8.dp), l.c.muted) } }
            else many(piles.map { it.items.first() }.chunked(cols), { it.first().key }) { r, _, _ -> Row(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(6.dp)) { for (m in r) Shot(m, m.key in gone, false, Modifier.weight(1f)); repeat(cols - r.size) { Spacer(Modifier.weight(1f)) } } }
            put { Spacer(Modifier.height(100.dp)) }
        }
        if (mine.isNotEmpty()) Foot { Action("Done, ${Words.plural(mine.size, "file")} picked", { nav.pop() }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true) }
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun Shot(m: Media, gone: Boolean, stays: Boolean, modifier: Modifier) { val l = look; val s = LocalHere.current.s; val c = s.clean ?: return; val b = LocalThumbs.current.of(m); val shape = RoundedCornerShape(if (l.isGrid) 10.dp else 18.dp)
    Box(modifier.aspectRatio(1f).clip(shape).background(l.c.soft).combinedClickable(remember { MutableInteractionSource() }, null, role = Role.Checkbox, onLongClickLabel = "Open it", onLongClick = { s.host.view(m) }) { s.choice = s.choice.toggle(m, c) }
        .semantics { contentDescription = "${if (m.video) "Video" else "Photo"} from ${Words.date(m.at)}, ${Words.size(m.size)}${if (stays) ", stays" else ""}"; toggleableState = if (gone) ToggleableState.On else ToggleableState.Off }) {
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Glyph(if (m.video) Icon.VIDEO else Icon.IMAGE, 34.dp, l.c.muted, Modifier.align(Alignment.Center))
        if (gone) Box(Modifier.fillMaxSize().background(Color(0x66000000)))
        Box(Modifier.align(Alignment.TopEnd).padding(7.dp).clip(RoundedCornerShape(if (l.isGrid) 7.dp else 14.dp)).background(if (gone) Color.Transparent else Color(0x55000000))) { Tick(gone, ring = Color.White) }
        Box(Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(if (l.isGrid) 5.dp else 10.dp)).background(if (stays) Color.White else Color(0xB3000000)).padding(horizontal = 7.dp, vertical = 2.dp)) { Txt(if (stays) "Stays" else Words.size(m.size), l.t.title.at(12), color = if (stays) Color(0xFF11161D) else Color.White, max = 1) }
        if (m.video) Glyph(Icon.PLAY, 22.dp, Color.White, Modifier.align(Alignment.TopStart).padding(7.dp)) }
}

// ---------- What it looks for ----------
@Composable fun CleanSettings() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.prefs; val r = p.clean
    fun set(x: tessera.core.CleanRules) = s.change(p.copy(clean = x))
    @Composable fun pick(label: String, options: List<Pair<String, Int>>, at: Int, on: (Int) -> Unit) { Txt(label, l.t.small, Modifier.padding(start = if (l.isGrid) 0.dp else 6.dp, top = 12.dp, bottom = 8.dp), l.c.muted); Choice(options.map { it.first }, options.indexOfFirst { it.second == at }) { on(options[it].second) } }
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("Clean-up settings", l.t.h1, Modifier.padding(bottom = 8.dp)); Txt("Choose what Optimize looks for. It never removes anything by itself.", l.t.body, Modifier.padding(bottom = 14.dp), l.c.muted)
        for (k in Clutter.entries) { val on = k in r.kinds; Spacer(Modifier.height(10.dp))
            Group(switchRow(title(k), when (k) { Clutter.COPIES -> "Files that are exactly the same"; Clutter.SIMILAR -> "Shots taken close together"; Clutter.BLURRY -> "No part of the photo is sharp"; Clutter.WHATSAPP -> "Photos and videos WhatsApp saved"; Clutter.LARGE -> "Your biggest videos"; Clutter.SCREENSHOTS -> "Ones you may be done with" }, on, { Mark(46.dp, tint(k), icon(k)) }) { set(r.copy(kinds = if (on) r.kinds - k else r.kinds + k)) })
            val ages = listOf("1 month" to 1, "3" to 3, "6" to 6, "1 year" to 12)
            if (on) when (k) {
                Clutter.SIMILAR -> pick("How alike they must be", listOf("Strict" to 0, "Normal" to 1, "Loose" to 2), r.alike.ordinal) { set(r.copy(alike = Alike.entries[it])) }
                Clutter.WHATSAPP -> pick("Only older than", ages, r.whatsappMonths) { set(r.copy(whatsappMonths = it)) }
                Clutter.SCREENSHOTS -> pick("Only older than", ages, r.screenshotMonths) { set(r.copy(screenshotMonths = it)) }
                Clutter.LARGE -> pick("Only from", listOf("50 MB" to 50, "100" to 100, "250" to 250, "500" to 500), r.largeMb) { set(r.copy(largeMb = it)) }
                else -> { } } }
        Section("Unused apps"); pick("Counts as unused after", listOf("30 days" to 30, "60" to 60, "90" to 90, "180" to 180), p.unusedDays) { s.change(p.copy(unusedDays = it)); s.host.judgeAgain() }
        Section("When you remove files")
        if (s.canBin) Group(switchRow("Use Android’s bin", if (p.bin) "Files wait there for 30 days. The space comes back when the bin is emptied." else "Files are deleted at once and can’t be brought back.", p.bin, { Mark(46.dp, Access.PHOTOS, Icon.BIN) }) { s.change(p.copy(bin = it)) }) else Card { Txt("This version of Android has no bin, so files are deleted at once.", l.t.body, color = l.c.muted) }
    } }
    // What was found follows the settings as soon as they change.
    LaunchedEffect(r) { if (s.clean != null) s.host.look() }
}

// ---------- Widgets ----------
enum class WidgetKind(val title: String, val text: String, val wide: Boolean) {
    WIDE("Overview", "Apps worth a look, and one more fact", true), SMALL("Worth a look", "How many apps need a look", false),
    DATA("Data today", "What your phone has used since midnight", false), SPACE("Space to free", "What Optimize last found", false),
}
@Composable fun WidgetsPage() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone; val fonts = androidx.compose.ui.platform.LocalFontFamilyResolver.current; val density = androidx.compose.ui.platform.LocalDensity.current
    val art = remember(l, density) { WidgetArt(l, density, fonts) }; LaunchedEffect(p?.checkedAt) { if (p?.usage == true) s.host.loadData(Range.DAY) }; val today = s.data[Range.DAY]?.sum
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("Widgets", l.t.h1, Modifier.padding(bottom = 8.dp)); Txt("Put one on your home screen. They follow the design you picked.", l.t.body, Modifier.padding(bottom = 18.dp), l.c.muted)
        for (k in WidgetKind.entries) Card(Modifier.padding(bottom = 12.dp)) {
            val w = with(density) { (if (k.wide) 296.dp else 150.dp).roundToPx() }; val h = with(density) { 150.dp.roundToPx() }
            val b = remember(art, k, p, today, s.prefs) { when (k) { WidgetKind.WIDE -> art.wide(w, h, p?.worth?.size, Words.plural(p?.shown?.size ?: 0, "app") + " checked", p); WidgetKind.SMALL -> art.small(w, h, p?.worth?.size); WidgetKind.DATA -> art.data(w, h, today, s.prefs.mobileOnly); WidgetKind.SPACE -> art.space(w, h, s.prefs.canFree) } }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 12.dp else 22.dp)).background(Brush.linearGradient(if (l.dark) listOf(Color(0xFF27404F), Color(0xFF3A2F4E)) else listOf(Color(0xFFBBD3E4), Color(0xFFD9CDE8)))).padding(vertical = 18.dp).clearAndSetSemantics { }, Alignment.Center) { Image(b, null, Modifier.size(if (k.wide) 296.dp else 150.dp, 150.dp)) }
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Lines(k.title, k.text); Action("Add", { s.host.addWidget(k) }, small = true, icon = Icon.ADD) }
            if (k == WidgetKind.DATA) { Spacer(Modifier.height(12.dp)); Choice(listOf("All data", "Mobile only"), if (s.prefs.mobileOnly) 1 else 0) { s.change(s.prefs.copy(mobileOnly = it == 1)) } } }
        Txt("You can also hold an empty spot on your home screen, tap Widgets and look for Tessera.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 6.dp), l.c.muted) } }
}
