package tessera.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tessera.core.Access
import tessera.core.App
import tessera.core.DataEntry
import tessera.core.DataTotals
import tessera.core.Event
import tessera.core.Level
import tessera.core.Power
import tessera.core.Source
import tessera.core.What
import kotlin.math.roundToInt

// ---------- Today ----------
@Composable fun Today() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone
    LaunchedEffect(p?.checkedAt, p?.usage) { if (p?.usage == true) s.host.loadData(Range.WEEK) }
    if (p == null) return Scroller(tab = Tab.TODAY) { put { Row(Modifier.padding(top = LocalBars.current.top + 26.dp)) { Brand() }; Txt("Checking your apps", l.t.h1, Modifier.padding(top = 60.dp)); Txt("This takes a few seconds.", l.t.body, Modifier.padding(top = 8.dp), l.c.muted) } }
    val n = p.worth.size; val counts = remember(p) { Access.entries.associateWith { p.holding(it).size } }
    val review = { nav.go(Page.Review(p.worth.map { it.first.pkg })) }
    val when_ = if (s.checking) "Checking now" else "Checked ${Words.ago(p.checkedAt, s.now)}"
    Scroller(if (n > 0) Sky.WARM else Sky.CLEAR, tab = Tab.TODAY, darkTop = if (l.isMosaic) true else null) {
        wide {
            val side = LocalSide.current; val hero = l.isMosaic
            Column(Modifier.fillMaxWidth().then(if (hero) Modifier.clip(RoundedCornerShape(0.dp, 0.dp, 44.dp, 44.dp)).background(l.c.hero) else Modifier).padding(top = LocalBars.current.top + 8.dp, bottom = if (hero) 20.dp else 0.dp)) {
                val ink = if (hero) l.c.onHero else l.c.ink; val mute = if (hero) l.c.mutedHero else l.c.muted
                Row(Modifier.fillMaxWidth().padding(start = side, end = if (l.isGrid) side - 12.dp else side), Arrangement.SpaceBetween, Alignment.CenterVertically) { Brand(ink)
                    Press({ nav.go(Page.Settings) }, Modifier.size(48.dp).semantics { contentDescription = "Settings" }, 24.dp, 14.dp, fill = if (hero) Color(0x1FFFFFFF) else if (l.isDay) l.c.panel else Color.Transparent, border = if (l.isDay) l.c.edge else Color.Transparent) { Glyph(Icon.SETTINGS, 24.dp, ink) } }
                when (l.design) {
                    Design.DAYLIGHT -> Column(Modifier.padding(horizontal = side), horizontalAlignment = Alignment.CenterHorizontally) {
                        Orbit(counts, 384.dp, { Orb(134.dp, if (n > 0) Sun.WARM else Sun.CALM) { if (n > 0) Txt("$n", l.t.number.at(if (n > 99) 56 else 78).held(1f), Modifier.clearAndSetSemantics { }, Color(0xFF11161D)) else Glyph(Icon.CHECK, 58.dp, Color(0xFF11161D)) } }) { nav.go(Page.Reach(it)) }
                        Head(if (n > 0) Words.worth(n) else "Nothing needs you", l.t.display, Modifier.fillMaxWidth(), align = TextAlign.Center)
                        Txt(if (n > 0) "$when_. Spin the ring to explore." else "$when_. Spin the ring to explore.", l.t.body, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 20.dp), mute, align = TextAlign.Center)
                    }
                    Design.GRID -> Column(Modifier.padding(horizontal = side)) {
                        Row(Modifier.padding(top = 20.dp, bottom = 22.dp).semantics(true) { }, Arrangement.spacedBy(14.dp), Alignment.Bottom) { Txt("$n", l.t.number.at(168, .8).held(1f), Modifier.offset(x = (-9).dp), if (n > 0) l.c.hot else l.c.ink, 1); Txt(if (n == 1) "thing worth\na look" else if (n > 0) "worth\na look" else "things\nneed you", l.t.h1, Modifier.padding(bottom = 4.dp)) }
                        Matrix(p, onRow = { nav.go(if (it == null) Page.HighPower else Page.Reach(it)) }) { nav.go(Page.OneApp(it.pkg)) }
                        Txt(when_, l.t.small, Modifier.padding(bottom = 12.dp), l.c.muted)
                    }
                    Design.MOSAIC -> { Box(Modifier.padding(horizontal = (side - 8.dp)).padding(top = 6.dp, bottom = 10.dp)) { Mosaic(counts, 330.dp) { nav.go(Page.Reach(it)) } }
                        Column(Modifier.padding(horizontal = side)) { Head(if (n > 0) Words.worth(n) else "Nothing needs you", l.t.display, color = ink); Txt("$when_. Tap a shape to see more.", l.t.body.at(15), Modifier.padding(top = 10.dp, bottom = 18.dp), mute) } }
                }
                Column(Modifier.padding(horizontal = side)) {
                    if (n > 0) Action(if (n == 1) "Review it" else "Review all $n", review, Modifier.fillMaxWidth(), if (hero) Tone.ON_HERO else Tone.PRIMARY, big = true, after = if (l.isDay) null else Icon.FORWARD)
                    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Action("See all apps", { nav.tab(Tab.APPS) }, Modifier.weight(1f), if (hero) Tone.ON_HERO_SOFT else Tone.SOFT); Action("Check now", { s.host.check() }, Modifier.weight(1f), if (hero) Tone.ON_HERO_SOFT else Tone.SOFT, icon = Icon.REFRESH) }
                }
            }
        }
        put {
            val recent = remember(p) { p.events.filter { s.now - it.at < 7 * 86_400_000L }.sortedWith(compareByDescending<Event> { it.isGain || it.what == What.INSTALLED }.thenByDescending { it.at }).distinctBy { it.pkg to it.what }.take(3).sortedByDescending { it.at } }
            Section("Last 7 days", end = { Link("Timeline", { nav.tab(Tab.TIMELINE) }) })
            if (recent.isEmpty()) Group(row({ Mark(44.dp, icon = Icon.HISTORY, shade = Shade.QUIET) }, if (p.events.isEmpty()) "Your history starts now" else "No changes", "New apps, updates and access changes show up here."))
            else Group(*recent.map { e -> row({ AppIcon(e.pkg, e.label) }, Words.title(e), Words.detail(e, p.apps[e.pkg]), { open(nav, e, p) }) { Txt(Words.shortDay(e.at, s.now), l.t.small, color = l.c.muted) } }.toTypedArray())
            val d = s.data[Range.WEEK]
            if (p.usage) { Section("Data, last 7 days", end = { Link("See all", { nav.tab(Tab.DATA) }) })
                Card(onClick = { nav.tab(Tab.DATA) }) { if (d == null) Txt("Adding it up", l.t.body, color = l.c.muted) else { val top = d.bars.maxOf { it.total }.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Txt(Words.size(d.sum.total), l.t.number.at(42, 1.0), Modifier.weight(1f), max = 1)
                        Canvas(Modifier.size(126.dp, 56.dp).clearAndSetSemantics { }) { val g = 5.dp.toPx(); val w = (size.width - g * (d.bars.size - 1)) / d.bars.size; d.bars.forEachIndexed { i, b -> val h = (size.height * b.total / top).coerceAtLeast(3.dp.toPx()); drawRoundRect(l.c.wifi, Offset(i * (w + g), size.height - h), Size(w, h), CornerRadius(if (l.isGrid) 2.dp.toPx() else w / 2)) } } }
                    Spacer(Modifier.height(16.dp)); Split(d.sum.wifi, d.sum.mobile); Spacer(Modifier.height(12.dp)); Key(d.sum.wifi, d.sum.mobile) } } }
            else { Spacer(Modifier.height(20.dp)); Press({ nav.go(Page.AskUsage) }, Modifier.fillMaxWidth(), l.round, fill = if (l.isMosaic) l.c.tint else l.c.soft) { Row(Modifier.fillMaxWidth().padding(18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Mark(52.dp, Access.PHOTOS, Icon.DATA); Lines("Add data use", "Turn on usage access to see what each app sends."); Go() } } }
            Section("Clean up"); OptimizeCard()
            Section("More to check")
            val un = p.unused(s.now).size
            Group(if (p.usage) row({ Mark(48.dp, Access.PHOTOS, Icon.HOURGLASS) }, if (un == 0) "Unused apps" else Words.plural(un, "unused app"), "Not opened for ${p.unusedDays} days or more", { nav.go(Page.Unused) }) else null,
                row({ Mark(48.dp, Access.SMS, Icon.KEY) }, "High-power access", "Apps that can read or control more", { nav.go(Page.HighPower) }),
                row({ Mark(48.dp, Access.ACTIVITY, Icon.LOCK) }, "Phone settings", "Lock, updates and debugging", { nav.go(Page.Health) }),
                row({ Mark(48.dp, Access.NEARBY, Icon.FILE) }, "Check a file before installing", "See what an app file will ask for", { nav.go(Page.File) }))
        }
    }
}
/** Opens what an event is about, when it is still on the phone. */
fun open(nav: Nav, e: Event, p: Phone) { if (e.pkg !in p.apps) return; nav.go(if (e.what == What.INSTALLED || e.what == What.REINSTALLED) Page.NewApp(e.pkg) else Page.OneApp(e.pkg)) }

@Composable fun Split(a: Long, b: Long, ca: Color = look.c.wifi, cb: Color = look.c.mobile, height: Int = 12) { val l = look; Canvas(Modifier.fillMaxWidth().height(height.dp).clearAndSetSemantics { }) { val t = a + b; val g = 3.dp.toPx(); val r = CornerRadius(if (l.isGrid) 3.dp.toPx() else size.height / 2)
    if (t <= 0) drawRoundRect(l.c.soft, cornerRadius = r) else if (minOf(a, b) * 200 < t) drawRoundRect(if (a > b) ca else cb, cornerRadius = r) else { val w = ((size.width - g) * a / t).coerceIn(size.height, size.width - g - size.height); drawRoundRect(ca, size = Size(w, size.height), cornerRadius = r); drawRoundRect(cb, Offset(w + g, 0f), Size(size.width - w - g, size.height), r) } } }
@Composable fun Key(wifi: Long, mobile: Long) { val l = look; Flow(gap = 14.dp) { for ((n, v, c) in listOf(Triple("Wi-Fi", wifi, l.c.wifi), Triple("Mobile", mobile, l.c.mobile))) Row(Modifier.semantics(true) { }, Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Box(Modifier.size(11.dp).clip(RoundedCornerShape(if (l.isGrid) 3.dp else 6.dp)).background(c)); Txt("$n ${Words.size(v)}", l.t.title.at(14)) } } }

// ---------- One kind of access ----------
@Composable fun Reach(a: Access) {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return; val w = Words.of(a); val n = p.holding(a).size
    val all = remember(p, a) { p.shown.filter { it.grant(a).level != Level.NOT_ASKED }.groupBy { it.grant(a).level } }
    val hot = remember(p, a) { p.findings.filter { it.access == a }.map { it.pkg }.toSet() }
    Scroller(tint = if (l.isDay) l.of(a) else null, darkTop = if (l.isMosaic) false else null) {
        wide {
            val side = LocalSide.current; val m = l.isMosaic; val ink = if (m) Look.DEEP else l.c.ink; val tile = remember(a) { Tile.of(a) }
            Column(Modifier.fillMaxWidth().then(if (m) Modifier.clip(RoundedCornerShape(0.dp, 0.dp, 44.dp, 44.dp)).background(l.of(a)).drawBehind { val z = 300.dp.toPx(); translate(size.width - z + 92.dp.toPx(), -34.dp.toPx()) { drawPath(tile.path(Size(z, z)), Color.White.copy(alpha = .3f)) } } else Modifier)) {
                TopBar({ nav.pop() }, color = ink) { RoundIcon(Icon.INFO, "What this allows", { nav.sheet = Sheet.Why(a) }, color = ink) }
                when (l.design) {
                    Design.DAYLIGHT -> Column(Modifier.fillMaxWidth().padding(horizontal = side), horizontalAlignment = Alignment.CenterHorizontally) {
                        val g = l.of(a); Box(Modifier.size(196.dp).drawBehind { drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(g.copy(alpha = if (l.dark) .5f else .55f), Color.Transparent), center + Offset(0f, size.height * .24f), size.width * .62f), size.width * .62f, center + Offset(0f, size.height * .24f)); bead(if (l.dark) g else g.mix(Color.White, .1f), l.dark) }, Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Glyph(w.icon, 34.dp, beadInk(g, l.dark)); Txt("$n", l.t.number.at(84, 1.0).held(1f), color = beadInk(g, l.dark), max = 1) } }
                        Head("${if (n == 1) "app" else "apps"} ${w.can}", l.t.h1, Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp), align = TextAlign.Center) }
                    Design.GRID -> Column(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = 14.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Txt("$n", l.t.number.at(if (n > 99) 140 else 184, .85).held(1f), Modifier.offset(x = (-9).dp), max = 1); Glyph(w.icon, 60.dp) }
                        Head("of ${p.shown.size} apps ${w.can}", l.t.h1, Modifier.padding(top = 18.dp, bottom = 18.dp)); Strip(n, p.shown.size, hot.size) }
                    Design.MOSAIC -> Column(Modifier.padding(start = side + 8.dp, end = side, top = 24.dp, bottom = 26.dp)) { Txt("$n", l.t.number.at(108, .95).held(1f), color = ink, max = 1); Head("${if (n == 1) "app" else "apps"} ${w.can}", l.t.h1, Modifier.padding(top = 10.dp), ink) }
                }
            }
            Chips(Modifier.padding(top = 16.dp)) { for (x in Access.entries) Chip(Words.of(x).name, x == a, { nav.swap(Page.Reach(x)) }, tick = false) }
        }
        if (all.isEmpty()) put { Spacer(Modifier.height(20.dp)); Card { Txt("No app asks for this.", l.t.title) } }
        for (level in listOf(Level.ALL_THE_TIME, Level.ALLOWED, Level.WHILE_IN_USE, Level.PICKED_ONLY, Level.OFF)) { val g = all[level] ?: continue
            put { Section(Words.level(Access.CAMERA, tessera.core.Grant(level)), "${g.size}") }
            many(g, { "${level.name}${it.pkg}" }) { x, first, last -> Item(first, last, onClick = { nav.go(Page.OneApp(x.pkg)) }) { AppIcon(x.pkg, x.label); Lines(x.label, listOfNotNull(Words.about(x, p, s.now), if (a == Access.LOCATION && level != Level.OFF) (if (x.grant(a).precise) "precise" else "approximate") else null).joinToString(", ")); if (x.pkg in hot) HotPill() else Go() } } }
        if (s.hasDashboard && (a == Access.LOCATION || a == Access.CAMERA || a == Access.MICROPHONE)) put { Spacer(Modifier.height(22.dp)); Note(Icon.HISTORY, "When was it last used?", "Only Android can record that. It’s in Android’s own privacy dashboard.") { Link("Open Android’s privacy page", { s.host.open(Place.PRIVACY_DASHBOARD) }, icon = Icon.OPEN) } }
    }
}
private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.translate(x: Float, y: Float, body: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) { drawContext.transform.translate(x, y); try { body() } finally { drawContext.transform.translate(-x, -y) } }

// ---------- Apps ----------
private enum class Pick(val label: String) { ALL("All"), LOOK("Worth a look"), UNUSED("Unused"), FILE("From a file"), POWER("High power"), PARTS("Parts of Android") }
private enum class Sort(val label: String) { ACCESS("Most access"), DATA("Most data"), RECENT("Newest"), NAME("Name") }
@Composable fun AppList() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return
    var q by rememberSaveable { mutableStateOf("") }; var pick by rememberSaveable { mutableStateOf(Pick.ALL) }; var sort by rememberSaveable { mutableStateOf(Sort.ACCESS) }
    LaunchedEffect(p.checkedAt, p.usage) { if (p.usage) s.host.loadData(Range.WEEK) }
    val use = remember(s.data[Range.WEEK]) { DataTotals.byApp(s.data[Range.WEEK]?.entries.orEmpty()) }
    val list = remember(p, q, pick, sort, use) { val t = q.trim().lowercase()
        (if (pick == Pick.PARTS) p.apps.values.filter { !it.isShown } else p.shown).filter { a -> when (pick) { Pick.ALL, Pick.PARTS -> true; Pick.LOOK -> p.isHot(a.pkg); Pick.UNUSED -> tessera.core.Findings.isUnused(a, p.opened, s.now, p.unusedDays) && !a.system; Pick.FILE -> a.source == Source.FILE; Pick.POWER -> a.powers.isNotEmpty() } }
            .filter { a -> t.isEmpty() || a.label.lowercase().contains(t) || a.pkg.contains(t) }
            .sortedWith(when (sort) { Sort.ACCESS -> compareByDescending<App> { it.accessCount + it.powers.size }; Sort.DATA -> compareByDescending { use[it.pkg]?.total ?: 0 }; Sort.RECENT -> compareByDescending { it.installedAt }; Sort.NAME -> compareBy { it.label.lowercase() } }.thenBy { it.label.lowercase() }) }
    Scroller(tab = Tab.APPS) {
        put { Head("Apps", l.t.display, Modifier.padding(top = LocalBars.current.top + 26.dp, bottom = 18.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 14.dp else 28.dp)).background(if (l.isDay) l.c.panel else l.c.soft).padding(start = 20.dp, end = 4.dp).defaultMinSize(minHeight = 56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Glyph(Icon.SEARCH)
                Box(Modifier.weight(1f)) { if (q.isEmpty()) Txt("Search ${Words.plural(p.shown.size, "app")}", l.t.body, Modifier.clearAndSetSemantics { }, l.c.muted); BasicTextField(q, { q = it }, Modifier.fillMaxWidth().semantics { contentDescription = "Search apps" }, textStyle = l.t.body.copy(color = l.c.ink), singleLine = true, cursorBrush = SolidColor(l.c.primary)) }
                if (q.isNotEmpty()) RoundIcon(Icon.CLOSE, "Clear the search", { q = "" }) } }
        wide { Chips(Modifier.padding(top = 12.dp)) { for (x in Pick.entries) if (x != Pick.UNUSED || p.usage) Chip(x.label, x == pick, { pick = x }) } }
        if (list.isEmpty()) put { Column(Modifier.fillMaxWidth().padding(vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) { Mark(120.dp, icon = Icon.SEARCH_OFF, shade = Shade.QUIET, part = .4f); Txt("No app matches", l.t.h2, Modifier.padding(top = 18.dp)); Txt(if (q.isEmpty()) "Nothing on your phone fits this filter." else "Try another name, or clear the filter.", l.t.body, Modifier.padding(top = 6.dp, bottom = 18.dp), l.c.muted); Action("Show all apps", { q = ""; pick = Pick.ALL }, small = true) } }
        else {
            put { Section(Words.plural(list.size, "app"), end = { Link(sort.label, { val o = Sort.entries.filter { it != Sort.DATA || p.usage }; sort = o[(o.indexOf(sort) + 1) % o.size] }, icon = Icon.DATA) }); if (pick == Pick.PARTS) Txt("These came with the phone and have no icon to open.", l.t.small, Modifier.padding(start = 6.dp, bottom = 12.dp), l.c.muted) }
            many(list, { it.pkg }) { a, first, last -> Item(first, last, onClick = { nav.go(Page.OneApp(a.pkg)) }) { AppIcon(a.pkg, a.label, 50.dp)
                Lines(a.label, when { sort == Sort.DATA -> "${Words.size(use[a.pkg]?.total ?: 0)} in 7 days"; sort == Sort.RECENT -> if (a.system) "Came with the phone" else "Installed ${Words.date(a.installedAt)}"; pick == Pick.UNUSED -> Words.opened(a, p, s.now); !a.enabled -> "Turned off"; else -> Words.about(a, p, s.now) }); Holds(a) } }
        }
    }
}

// ---------- One app ----------
@Composable fun OneApp(pkg: String) {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return
    val a = p.apps[pkg] ?: return Stage(top = { TopBar({ nav.pop() }); Column(Modifier.padding(horizontal = LocalSide.current)) { Head("This app is no longer on your phone", l.t.h1) } }, bottom = { Action("Back", { nav.pop() }, Modifier.fillMaxWidth()) })
    LaunchedEffect(pkg, p.checkedAt) { s.host.loadApp(pkg) }
    val found = p.worth.firstOrNull { it.first.pkg == pkg }?.second; val has = Access.entries.filter { a.grant(it).isOn }; val no = Access.entries.filter { a.grant(it).level == Level.OFF }
    Scroller { put {
        val side = LocalSide.current
        Row(Modifier.fillMaxWidth().padding(top = LocalBars.current.top + 6.dp), Arrangement.SpaceBetween) { RoundIcon(Icon.BACK, "Back", { nav.pop() }, Modifier.offset(x = -(minOf(side, 8.dp)))); RoundIcon(Icon.MORE, "More options", { nav.sheet = Sheet.More(pkg) }, Modifier.offset(x = minOf(side, 8.dp))) }
        Row(Modifier.padding(top = 4.dp, bottom = 20.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { AppIcon(pkg, a.label, 80.dp); Column { Head(a.label, l.t.h1); Txt(listOf(Words.about(a, p, s.now), Words.opened(a, p, s.now).replaceFirstChar { it.lowercase() }).filter { it.isNotEmpty() }.joinToString(", "), l.t.body.at(15), Modifier.padding(top = 4.dp), l.c.muted) } }
        if (found != null) { val c = Words.case(a, found, p, s.now); val ink = l.c.onHotSoft
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 16.dp else 30.dp)).background(l.c.hotSoft).padding(20.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Glyph(Icon.EYE, 20.dp, ink); Txt("Worth a look", l.t.title.at(15), color = ink) }
                Head(c.title, l.t.h2.at(23), Modifier.padding(top = 12.dp, bottom = 14.dp), ink); Facts(c, ink, ink)
                Action(c.fix, { nav.sheet = Sheet.Fix(pkg) }, Modifier.fillMaxWidth().padding(top = 18.dp), Tone.HOT); Press({ s.host.keep(a, found); s.message = "${a.label} stays quiet until it gains something new" }, Modifier.fillMaxWidth().height(48.dp), 24.dp) { Txt("Keep it, I trust this", l.t.title, color = ink) } } }
        else if (pkg in p.kept) Note(Icon.VERIFIED, "You trust this app", "It stays quiet until it gains something new.")
        Section(if (has.isEmpty() && a.powers.isEmpty()) "Can’t use anything sensitive" else "Can use")
        if (has.isEmpty() && a.powers.isEmpty()) Card { Txt("It hasn’t been given camera, location or any of the others.", l.t.small, color = l.c.muted) }
        else Group(*(a.powers.sorted().map { x -> row({ Mark(48.dp, Access.SMS, powerIcon(x), if (x == Power.ACCESSIBILITY) Shade.HOT else Shade.ACCESS) }, Words.power(x), powerText(x), { s.host.open(powerPlace(x)) }) } +
            has.map { x -> row({ Mark(48.dp, x) }, Words.of(x).name, Words.level(x, a.grant(x)), { nav.sheet = Sheet.Holds(pkg, x) }) { if (found?.any { it.access == x } == true) HotPill(if (found.any { it.access == x && it.reason == tessera.core.Reason.ADDED_BY_UPDATE }) "New" else "Unusual") else Go() } }).toTypedArray())
        if (no.isNotEmpty()) Txt("Asked but not allowed: ${Words.join(no.map { Words.of(it).name.lowercase().replace("sms", "SMS") })}.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 12.dp), l.c.muted)
        val kind = p.kinds[pkg] ?: tessera.core.Kind.fromCategory(a.category)
        if (!a.system) { Spacer(Modifier.height(8.dp)); Group(row({ Mark(44.dp, icon = Icon.TUNE, shade = Shade.QUIET) }, if (kind == null) "What kind of app is it?" else "Kind of app: ${Words.kind(kind).lowercase()}", if (kind == null) "Tell Tessera, and it can say what’s unusual." else if (pkg in p.kinds) "You chose this" else "The app told Android this", { nav.sheet = Sheet.PickKind(pkg) })) }
        Section("Data, last 7 days")
        if (!p.usage) Card(onClick = { nav.go(Page.AskUsage) }) { Txt("Turn on usage access to see this.", l.t.body, color = l.c.muted) }
        else { val d = s.appData[pkg]; val u = d?.sum
            Card { if (u == null) Txt("Adding it up", l.t.body, color = l.c.muted) else { val shared = d.entries.singleOrNull()?.pkgs.orEmpty().size
                Txt(Words.size(u.total), l.t.number.at(42, 1.0), max = 1)
                if (shared > 1) Txt("Shared with ${Words.plural(shared - 1, "other app")} by the same maker. Android counts them together.", l.t.small, Modifier.padding(top = 6.dp), l.c.muted)
                if (u.total > 0) { Spacer(Modifier.height(16.dp)); Split(u.sent, u.received, l.c.primary, l.c.line2)
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) { Txt("${Words.size(u.sent)} sent", l.t.title.at(15)); Txt("${Words.size(u.received)} received", l.t.title.at(15)) }
                    Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(l.c.line))
                    Table("Wi-Fi" to Words.size(u.wifi), "Mobile" to Words.size(u.mobile), "While off screen" to "${Words.size(u.offScreen)}, ${(u.offScreen * 100.0 / u.total).roundToInt()}%") } } } }
        val ev = remember(p, pkg) { p.events.filter { it.pkg == pkg }.sortedByDescending { it.at }.take(12) }
        if (ev.isNotEmpty()) { Section("History"); Group(*ev.map { e -> row({ EventMark(e, 44) }, Words.title(e), "${Words.day(e.at, s.now)}, ${if (e.exact) "" else "seen "}${Words.time(e.at)}") }.toTypedArray()) }
        Section("About"); Card { Table(*listOfNotNull("From" to when (a.source) { Source.PLAY -> "Google Play"; Source.OTHER_STORE -> a.store.ifEmpty { "Another store" }; Source.FILE -> "A file, not a store"; Source.PREINSTALLED -> "Came with the phone"; Source.UNKNOWN -> "Not known" },
            if (a.system) null else "Installed" to Words.day(a.installedAt, s.now), "Last updated" to if (a.system && a.updatedAt <= a.installedAt) "With the phone" else Words.day(a.updatedAt, s.now), s.appSize[pkg]?.let { "Space used" to Words.size(it) }, "App ID" to a.pkg).toTypedArray()) }
        Spacer(Modifier.height(14.dp)); Action("Open in Android settings", { s.host.open(Place.APP_INFO, pkg) }, Modifier.fillMaxWidth(), icon = Icon.OPEN)
    } }
}
fun powerIcon(p: Power) = when (p) { Power.ACCESSIBILITY -> Icon.ACCESSIBILITY; Power.NOTIFICATIONS -> Icon.BELL; Power.KEYBOARD -> Icon.KEYBOARD; Power.DEVICE_ADMIN -> Icon.SECURITY }
fun powerText(p: Power) = when (p) { Power.ACCESSIBILITY -> "Can read and control the screen"; Power.NOTIFICATIONS -> "As they arrive"; Power.KEYBOARD -> "Sees what you type with it"; Power.DEVICE_ADMIN -> "Can lock or erase the phone" }
fun powerPlace(p: Power) = when (p) { Power.ACCESSIBILITY -> Place.ACCESSIBILITY; Power.NOTIFICATIONS -> Place.NOTIFICATION_READERS; Power.KEYBOARD -> Place.KEYBOARDS; Power.DEVICE_ADMIN -> Place.DEVICE_ADMIN }
@Composable fun Facts(c: Words.Case, ink: Color = look.c.ink, mark: Color = look.c.primary, muted: Color = ink) = Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { for ((i, t, b) in c.facts) Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) { Glyph(i, 24.dp, mark); Column(Modifier.weight(1f)) { Txt(t, look.t.title, color = ink); Txt(b, look.t.small, color = muted) } } }
@Composable fun Table(vararg r: Pair<String, String>) = Column(verticalArrangement = Arrangement.spacedBy(11.dp)) { for ((a, b) in r) Row(Modifier.fillMaxWidth().semantics(true) { }, Arrangement.spacedBy(16.dp)) { Txt(a, look.t.body.at(15), color = look.c.muted); Txt(b, look.t.title.at(15), Modifier.weight(1f), align = TextAlign.End) } }
@Composable fun EventMark(e: Event, z: Int, hot: Boolean = false) = when {
    e.power != null -> Mark(z.dp, Access.SMS, powerIcon(e.power!!), if (e.isGain) Shade.HOT else Shade.QUIET)
    e.access != null -> Mark(z.dp, e.access, shade = if (hot) Shade.HOT else if (e.isGain) Shade.ACCESS else Shade.QUIET)
    else -> Mark(z.dp, icon = when (e.what) { What.INSTALLED, What.REINSTALLED, What.RESTORED -> Icon.ADD; What.REMOVED, What.ARCHIVED -> Icon.REMOVE; What.UPDATED -> Icon.REFRESH; else -> Icon.POWER }, shade = Shade.QUIET)
}

// ---------- Data ----------
@Composable fun DataScreen() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return
    var range by rememberSaveable { mutableStateOf(Range.WEEK) }; var day by rememberSaveable { mutableStateOf(-1) }; var all by rememberSaveable { mutableStateOf(false) }
    if (!p.usage) return Scroller(tab = Tab.DATA) { put { Head("Data", l.t.display, Modifier.padding(top = LocalBars.current.top + 26.dp))
        Row(Modifier.fillMaxWidth().height(272.dp).padding(top = 34.dp, bottom = 28.dp).clearAndSetSemantics { }, Arrangement.spacedBy(10.dp), Alignment.Bottom) { listOf(.4f, .62f, .5f, .86f, .7f, 1f, .56f).forEachIndexed { i, h -> Box(Modifier.weight(1f).fillMaxHeight(h).clip(RoundedCornerShape(if (l.isGrid) 6.dp else 20.dp)).background(if (l.isMosaic) l.of(Access.entries[i]).copy(alpha = .55f) else l.c.soft)) } }
        Head("Turn on usage access to see this", l.t.h1, Modifier.padding(bottom = 10.dp)); Txt("You’ll get data sent and received by each app, on Wi-Fi and mobile. Access keeps working without it.", l.t.body, Modifier.padding(bottom = 22.dp), l.c.muted); Action("Show me how", { nav.go(Page.AskUsage) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true) } }
    LaunchedEffect(range, p.checkedAt) { s.host.loadData(range) }
    val d = s.data[range]; val one = d?.bars?.getOrNull(day)?.takeIf { range != Range.DAY }
    Scroller(tab = Tab.DATA) {
        put { Head("Data", l.t.display, Modifier.padding(top = LocalBars.current.top + 26.dp, bottom = 18.dp)); Choice(Range.entries.map { it.label }, range.ordinal) { range = Range.entries[it]; day = -1; all = false }; Spacer(Modifier.height(14.dp))
            if (d == null) { Card { Txt("Adding up ${if (range == Range.DAY) "today" else range.label}", l.t.body, color = l.c.muted); Spacer(Modifier.height(260.dp)) }; return@put }
            val wifi = one?.wifi ?: d.sum.wifi; val mob = one?.mobile ?: d.sum.mobile
            Card { Txt(if (one != null) Words.day(one.start, s.now) else if (range == Range.DAY) "Today so far" else "${Words.date(d.bars.first().start)} to today", l.t.body.at(15), color = l.c.muted); Txt(Words.size(wifi + mob), l.t.number.at(54, 1.1).held(), max = 1); Box(Modifier.padding(top = 8.dp, bottom = 20.dp)) { Key(wifi, mob) }; Bars(d, day, s.now) { day = if (day == it) -1 else it } }
            Row(Modifier.padding(top = 8.dp).height(IntrinsicSize.Max), Arrangement.spacedBy(8.dp)) { for ((t, i, v) in listOf(Triple("Sent", Icon.UP, d.sum.sent), Triple("Received", Icon.DOWN, d.sum.received))) Column(Modifier.weight(1f).fillMaxHeight().panel().padding(18.dp).semantics(true) { }) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { Glyph(i, 18.dp, l.c.muted); Txt(t, l.t.small, color = l.c.muted) }; Txt(Words.size(v), l.t.number.at(26, 1.2), max = 1) } }
            Section("By app", if (range == Range.DAY) "Today" else range.label)
        }
        if (d != null) { val top = d.entries.firstOrNull()?.use?.total?.coerceAtLeast(1) ?: 1; val rows = if (all) d.entries else d.entries.take(8)
            if (rows.isEmpty()) put { Card { Txt("No data used yet.", l.t.body, color = l.c.muted) } }
            many(rows, { "u${it.uid}" }) { e, first, last -> val app = e.pkgs.singleOrNull()?.let { p.apps[it] }; Item(first, last, onClick = app?.let { { nav.go(Page.OneApp(it.pkg)) } }) {
                if (e.pkgs.isEmpty()) Mark(46.dp, icon = if (e.uid == DataTotals.REMOVED_APPS) Icon.REMOVE else if (e.uid == DataTotals.HOTSPOT) Icon.WIFI else Icon.SETTINGS, shade = Shade.QUIET) else lead(e, p).let { AppIcon(it.pkg, it.label, 46.dp) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { Txt(name(e, p), l.t.title, Modifier.weight(1f), max = 2); Txt(Words.size(e.use.total), l.t.title) }; Meter(e.use.total.toFloat() / top) } } }
            put { if (!all && d.entries.size > 8) Action("Show all ${d.entries.size}", { all = true }, Modifier.fillMaxWidth().padding(top = 10.dp))
                Txt("Android adds these up in blocks of about two hours, so the last part of today can lag. Copying to devices on your own Wi-Fi counts too.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 18.dp), l.c.muted) } }
    }
}
/** The app that stands for a group sharing one Android ID: the one people know best. */
fun lead(e: DataEntry, p: Phone): App = e.pkgs.mapNotNull { p.apps[it] }.sortedWith(compareByDescending<App> { it.isShown }.thenByDescending { it.accessCount }.thenBy { it.label }).first()
fun name(e: DataEntry, p: Phone): String = when { e.uid == DataTotals.REMOVED_APPS -> "Apps you’ve removed"; e.uid == DataTotals.HOTSPOT -> "Hotspot and tethering"; e.pkgs.none { it in p.apps } || e.uid < 10_000 && e.uid % 100_000 < 10_000 -> "Android itself"; e.pkgs.size == 1 -> p.apps.getValue(e.pkgs[0]).label; else -> "${lead(e, p).label} and ${e.pkgs.size - 1} more" }

@Composable private fun Bars(d: DataPage, at: Int, now: Long, pick: (Int) -> Unit) {
    val l = look; val top = d.bars.maxOf { it.total }.coerceAtLeast(1); val small = d.bars.size > 14; val tap = d.range != Range.DAY
    Row(Modifier.fillMaxWidth().height(190.dp), Arrangement.spacedBy(if (small) 2.dp else if (l.isGrid) 12.dp else 8.dp)) { d.bars.forEachIndexed { i, b ->
        val label = when (d.range) { Range.DAY -> if (i % 3 == 0) Words.time(b.start).replace(":00", "").replace(" ", " ") else ""; Range.WEEK -> Words.weekday(b.start); Range.MONTH -> "" }
        Column(Modifier.weight(1f).fillMaxHeight().alpha(if (at >= 0 && at != i) .4f else 1f).then(if (tap) Modifier.clickable(remember { MutableInteractionSource() }, null) { pick(i) } else Modifier).semantics(true) { contentDescription = "${if (d.range == Range.DAY) Words.time(b.start) else Words.day(b.start, now)}, ${Words.size(b.total)}"; if (tap) selected = i == at }, horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.weight(1f).fillMaxWidth()) { val g = if (b.mobile * 100 > top && b.wifi > 0) 2.dp.toPx() else 0f; val room = size.height - g; var y = size.height; val r = CornerRadius(minOf(if (l.isGrid) 3.dp.toPx() else 6.dp.toPx(), size.width / 2))
                val w = room * b.wifi / top; val m = room * b.mobile / top; if (b.total == 0L) drawRoundRect(l.c.soft, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx()), r)
                if (b.wifi > 0) { val h = w.coerceAtLeast(2.dp.toPx()); y -= h; drawRoundRect(l.c.wifi, Offset(0f, y), Size(size.width, h), r); y -= g }; if (b.mobile > 0 && (m >= 1.dp.toPx() || b.wifi == 0L)) { val h = m.coerceAtLeast(2.dp.toPx()); drawRoundRect(l.c.mobile, Offset(0f, y - h), Size(size.width, h), r) } }
            if (d.range != Range.MONTH) Txt(label, l.t.title.at(12).held(), Modifier.padding(top = 8.dp).clearAndSetSemantics { }, if (at == i) l.c.ink else l.c.muted, 1)
        } } }
    if (d.range == Range.MONTH) Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics { }, Arrangement.SpaceBetween) { Txt(Words.date(d.bars.first().start), l.t.small.at(12), color = l.c.muted); Txt("Today", l.t.small.at(12), color = l.c.muted) }
}

// ---------- Timeline ----------
private enum class Show(val label: String) { ALL("Everything"), ACCESS("Access"), APPS("Installs and updates"), MORE("Gained something") }
@Composable fun TimelineScreen() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return; var show by rememberSaveable { mutableStateOf(Show.ALL) }
    if (p.events.isEmpty()) return Scroller(tab = Tab.TIMELINE) { put { Head("Timeline", l.t.display, Modifier.padding(top = LocalBars.current.top + 26.dp))
        Column(Modifier.fillMaxWidth().padding(top = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (l.isGrid) 8.dp else (-14).dp)) { Mark(88.dp, Access.CAMERA); Mark(116.dp, Access.LOCATION); Mark(88.dp, Access.MICROPHONE) }
            Head("Your history starts now", l.t.h1, Modifier.padding(top = 26.dp, bottom = 10.dp), align = TextAlign.Center); Txt("Install an app, update one or change its access, and it will show up here.", l.t.body, color = l.c.muted, align = TextAlign.Center) } } }
    val days = remember(p, show, s.now / 3_600_000) { p.events.filter { when (show) { Show.ALL -> true; Show.ACCESS -> it.access != null || it.power != null; Show.APPS -> it.access == null && it.power == null; Show.MORE -> it.isGain || it.isNewRequest } }.sortedByDescending { it.at }.groupBy { Words.day(it.at, s.now) } }
    Scroller(tab = Tab.TIMELINE) {
        put { Head("Timeline", l.t.display, Modifier.padding(top = LocalBars.current.top + 26.dp, bottom = 18.dp)) }
        wide { Chips { for (x in Show.entries) Chip(x.label, x == show, { show = x }) } }
        if (days.isEmpty()) put { Spacer(Modifier.height(22.dp)); Card { Txt("Nothing of this kind yet.", l.t.body, color = l.c.muted) } }
        for ((day, ev) in days) { put { Section(day) }
            many(ev) { e, _, last -> val line = l.c.line2
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).drawBehind { if (!last) { val x = 22.dp.toPx(); drawRoundRect(line, Offset(x - 1.dp.toPx(), 48.dp.toPx()), Size(2.dp.toPx(), size.height - 48.dp.toPx()), CornerRadius(2f)) } }.padding(bottom = 8.dp), Arrangement.spacedBy(14.dp)) {
                    EventMark(e, 44); val here = e.pkg in p.apps; val g = l.isGrid
                    val body: @Composable () -> Unit = { Column(Modifier.fillMaxWidth().padding(horizontal = if (g) 0.dp else 16.dp, vertical = if (g) 3.dp else 13.dp).padding(bottom = if (g) 12.dp else 0.dp), Arrangement.spacedBy(3.dp)) { Txt(Words.title(e), l.t.title); Txt(Words.detail(e, p.apps[e.pkg]), l.t.small, color = l.c.muted); Row(Modifier.padding(top = 3.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (here) AppIcon(e.pkg, e.label, 20.dp); Txt(if (e.exact) Words.time(e.at) else "Seen ${Words.time(e.at)}", l.t.small, color = l.c.muted) } } }
                    if (here) Press({ open(nav, e, p) }, Modifier.weight(1f), if (g) 0.dp else 24.dp, 14.dp, fill = if (g) Color.Transparent else l.c.panel, border = if (l.isDay) l.c.edge else Color.Transparent, align = Alignment.TopStart) { body() } else Box(Modifier.weight(1f).then(if (g) Modifier else Modifier.panel(RoundedCornerShape(24.dp)))) { body() } } } }
        put { Txt("“Seen” is when Tessera noticed. Android doesn’t say the exact minute access changed.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 16.dp), l.c.muted) }
    }
}
