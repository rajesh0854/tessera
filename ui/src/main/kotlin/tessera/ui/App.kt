package tessera.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tessera.core.Access

/** Every place in the app. */
sealed interface Page {
    data object Welcome : Page; data object Promise : Page; data object AskUsage : Page; data object AskAlerts : Page; data object Scan : Page; data object Baseline : Page
    data class Main(val tab: Tab = Tab.TODAY) : Page
    data class Reach(val access: Access) : Page
    data class OneApp(val pkg: String) : Page
    data class NewApp(val pkg: String) : Page
    /** One pass through what was worth a look when it began. */
    data class Review(val pkgs: List<String>, val at: Int = 0, val kept: Int = 0, val fixed: Int = 0) : Page
    data object Unused : Page; data object HighPower : Page; data object Health : Page; data object File : Page
    data object Rules : Page; data object NewRule : Page; data object Weekly : Page; data object Settings : Page; data object Trusted : Page; data object Checks : Page; data object Licences : Page
    data object Optimize : Page; data class Pile(val kind: tessera.core.Clutter) : Page; data object CleanRules : Page; data object Widgets : Page
}
sealed interface Sheet {
    data class Why(val access: Access) : Sheet
    data class Holds(val pkg: String, val access: Access) : Sheet
    data class Fix(val pkg: String) : Sheet
    data class More(val pkg: String) : Sheet
    data class PickKind(val pkg: String) : Sheet
    data object Report : Sheet; data object Wipe : Sheet; data object Delete : Sheet
}

/** Where the person is. It outlives a turn of the phone. */
@Stable class Nav(first: Page) {
    val stack = mutableStateListOf(first)
    var sheet by mutableStateOf<Sheet?>(null)
    /** True while the last move went back, so the screen slides the other way. */
    var back by mutableStateOf(false); private set
    /** The top of this screen is dark, whatever the theme, so the clock needs light letters. */
    var darkTop by mutableStateOf<Boolean?>(null)
    val page get() = stack.last()
    val canGoBack get() = sheet != null || stack.size > 1 || (page as? Page.Main)?.let { it.tab != Tab.TODAY } == true
    fun go(p: Page) { sheet = null; back = false; if (stack.last() != p) stack.add(p) }
    fun swap(p: Page) { sheet = null; back = false; stack[stack.lastIndex] = p }
    fun tab(t: Tab) { val keep = Page.Main(t); back = t < ((stack.first() as? Page.Main)?.tab ?: Tab.TODAY); sheet = null; stack.clear(); stack.add(keep) }
    fun start(p: Page) { sheet = null; back = false; stack.clear(); stack.add(p) }
    fun pop(): Boolean { if (sheet != null) { sheet = null; return true }; if (stack.size > 1) { back = true; stack.removeAt(stack.lastIndex); return true }; if (canGoBack) { tab(Tab.TODAY); return true }; return false }
}

class Here(val s: Session, val nav: Nav)
/** Told whenever a screen changes what lies under the clock: true for dark, false for light, null for the theme's own. */
val LocalUnderClock = staticCompositionLocalOf<(Boolean?) -> Unit> { { } }
val LocalHere = staticCompositionLocalOf<Here> { error("Not inside the app") }
/** Space at each side. It grows on a wide screen, so lines never get too long to read. */
val LocalSide = staticCompositionLocalOf { 20.dp }

@Composable fun TesseraApp(s: Session, nav: Nav, look: Look, bars: Bars, icons: Icons, thumbs: Thumbs = Thumbs { null }) {
    CompositionLocalProvider(LocalLook provides look, LocalBars provides bars, LocalIcons provides icons, LocalThumbs provides thumbs, LocalHere provides Here(s, nav), LocalUnderClock provides { nav.darkTop = it }) {
        BoxWithConstraints(Modifier.fillMaxSize().background(look.c.bg)) {
            val side = ((maxWidth - 600.dp) / 2).coerceAtLeast(20.dp); val saved = rememberSaveableStateHolder()
            CompositionLocalProvider(LocalSide provides side) {
                AnimatedContent(nav.page, Modifier.fillMaxSize(), transitionSpec = { move(look, nav.back, initialState, targetState) }) { p -> saved.SaveableStateProvider(p.toString()) { Screen(p) } }
                Below(nav)
                Message(s)
            }
        }
    }
}

private fun move(l: Look, back: Boolean, from: Page, to: Page): ContentTransform {
    if (l.calm) return fadeIn(tween(120)) togetherWith fadeOut(tween(120))
    val k = if (back) -1 else 1
    if (from is Page.Main && to is Page.Main) return if (l.isDay) (fadeIn(tween(260)) + scaleIn(tween(300), .985f)) togetherWith fadeOut(tween(160)) else (fadeIn(tween(180)) + slideInHorizontally(tween(240)) { it / 14 * k }) togetherWith fadeOut(tween(110))
    return when (l.design) {
        Design.DAYLIGHT -> (fadeIn(tween(320)) + scaleIn(tween(380, easing = FastOutSlowInEasing), if (back) 1.03f else .95f)) togetherWith (fadeOut(tween(200)) + scaleOut(tween(300), if (back) .95f else 1.03f))
        Design.GRID -> slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it * k } togetherWith (slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { -it / 4 * k } + fadeOut(tween(260)))
        Design.MOSAIC -> (slideInHorizontally(spring(.82f, 420f)) { it / 3 * k } + fadeIn(tween(200))) togetherWith (fadeOut(tween(140)) + scaleOut(tween(260), .96f))
    }
}

@Composable private fun Screen(p: Page) = when (p) {
    Page.Welcome -> Welcome(); Page.Promise -> Promise(); Page.AskUsage -> AskUsage(); Page.AskAlerts -> AskAlerts(); Page.Scan -> Scan(); Page.Baseline -> Baseline()
    is Page.Main -> when (p.tab) { Tab.TODAY -> Today(); Tab.APPS -> AppList(); Tab.DATA -> DataScreen(); Tab.TIMELINE -> TimelineScreen() }
    is Page.Reach -> Reach(p.access); is Page.OneApp -> OneApp(p.pkg); is Page.NewApp -> NewApp(p.pkg); is Page.Review -> Review(p)
    Page.Unused -> Unused(); Page.HighPower -> HighPower(); Page.Health -> Health(); Page.File -> FileScreen(); Page.Rules -> Rules(); Page.NewRule -> NewRule(); Page.Weekly -> WeeklyScreen()
    Page.Settings -> Settings(); Page.Trusted -> Trusted(); Page.Checks -> Checks(); Page.Licences -> Licences()
    Page.Optimize -> Optimize(); is Page.Pile -> PilePage(p.kind); Page.CleanRules -> CleanSettings(); Page.Widgets -> WidgetsPage()
}

// ---------- The frame of a screen ----------
class Body(private val list: LazyListScope, val side: Dp) {
    /** Something as wide as the screen. */
    fun wide(content: @Composable ColumnScope.() -> Unit) = list.item { Column(Modifier.fillMaxWidth(), content = content) }
    fun put(content: @Composable ColumnScope.() -> Unit) = list.item { Column(Modifier.fillMaxWidth().padding(horizontal = side), content = content) }
    /** A long list, built only as far as it is seen. */
    fun <T> many(rows: List<T>, key: ((T) -> Any)? = null, one: @Composable (T, Boolean, Boolean) -> Unit) = list.items(rows.size, if (key == null) null else { i -> key(rows[i]) }) { i -> Box(Modifier.padding(horizontal = side)) { one(rows[i], i == 0, i == rows.lastIndex) } }
}

@Composable fun Scroller(sky: Sky = Sky.PLAIN, tint: Color? = null, tab: Tab? = null, darkTop: Boolean? = null, content: Body.() -> Unit) {
    val l = look; val under = LocalUnderClock.current; val side = LocalSide.current; val state = rememberLazyListState(); val bars = LocalBars.current
    val moved by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 24 } }
    val offHero by remember { derivedStateOf { state.firstVisibleItemIndex > 0 } }
    SideEffect { under(if (darkTop != null && offHero) null else darkTop) }
    Box(Modifier.fillMaxSize().sky(l, sky, tint)) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = bars.bottom + if (tab != null) 118.dp else 32.dp)) { Body(this, side).content() }
        // Words that scroll under the clock fade into the sky behind them.
        if (moved && (darkTop == null || offHero)) { val top = skyTop(l, sky, tint); Box(Modifier.fillMaxWidth().height(bars.top + 12.dp).background(Brush.verticalGradient(0f to top.copy(alpha = .97f), .7f to top.copy(alpha = .9f), 1f to top.copy(alpha = 0f)))) }
        if (tab != null) { val here = LocalHere.current; NavBar(tab, Modifier.align(Alignment.BottomCenter)) { here.nav.tab(it) } }
    }
}

/**
 * A screen that fits without scrolling when it can: one thing above, its buttons at the bottom. With [typing] the buttons
 * always stay in sight, because an open keyboard leaves little room.
 */
@Composable fun Stage(sky: Sky = Sky.PLAIN, fill: Color? = null, tint: Color? = null, darkTop: Boolean? = null, typing: Boolean = false, top: @Composable ColumnScope.() -> Unit, bottom: @Composable ColumnScope.() -> Unit) {
    val under = LocalUnderClock.current; val bars = LocalBars.current; SideEffect { under(darkTop) }
    BoxWithConstraints(Modifier.fillMaxSize().then(if (fill != null) Modifier.background(fill) else Modifier.sky(look, sky, tint))) {
        val low = Modifier.fillMaxWidth().padding(start = LocalSide.current, end = LocalSide.current, top = if (typing) 12.dp else 20.dp, bottom = bars.bottom.coerceAtLeast(12.dp) + 12.dp)
        if (typing) Column(Modifier.fillMaxSize()) { Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), content = top); Column(low, content = bottom) }
        else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight), Arrangement.SpaceBetween) { Column(Modifier.fillMaxWidth(), content = top); Column(low, content = bottom) }
    }
}

@Composable private fun Message(s: Session) {
    val text = s.message; var shown by remember { mutableStateOf("") }; if (text != null) shown = text
    LaunchedEffect(text) { if (text != null) { delay(3200L + text.length * 25L); s.message = null } }
    Box(Modifier.fillMaxSize().padding(start = LocalSide.current, end = LocalSide.current, bottom = LocalBars.current.bottom + 104.dp), Alignment.BottomCenter) {
        AnimatedVisibility(text != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
            Txt(shown, look.t.title.at(15), Modifier.semantics { liveRegion = LiveRegionMode.Polite }.clip(RoundedCornerShape(if (look.isGrid) 14.dp else 24.dp)).background(if (look.dark) Color(0xFFF2F5F8) else Color(0xFF11161D)).padding(horizontal = 20.dp, vertical = 14.dp), if (look.dark) Color(0xFF11161D) else Color.White) }
    }
}

// ---------- Sheets ----------
@Composable private fun Below(nav: Nav) {
    val l = look; val open = nav.sheet; var last by remember { mutableStateOf<Sheet?>(null) }; if (open != null) last = open
    AnimatedVisibility(open != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(Modifier.fillMaxSize().background(Color(if (l.isDay) 0x73172433 else 0x99000000)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close") { nav.sheet = null }) }
    Box(Modifier.fillMaxSize(), Alignment.BottomCenter) {
        AnimatedVisibility(open != null, enter = if (l.calm) fadeIn() else slideInVertically(spring(.86f, 380f)) { it }, exit = if (l.calm) fadeOut() else slideOutVertically(tween(200)) { it }) {
            BoxWithConstraints {
                val r = when (l.design) { Design.GRID -> 24.dp; Design.DAYLIGHT -> 36.dp; Design.MOSAIC -> 40.dp }; var pull by remember { mutableStateOf(0f) }
                Column(Modifier.offset { IntOffset(0, pull.toInt()) }.widthIn(max = 640.dp).fillMaxWidth().heightIn(max = maxHeight * .9f).clip(RoundedCornerShape(r, r)).background(l.c.sheet).semantics { paneTitle = "More" }
                    .clickable(remember { MutableInteractionSource() }, null, enabled = false) { }
                    .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { if (pull > 90.dp.toPx()) nav.sheet = null else pull = 0f }) { p, d -> p.consume(); pull = (pull + d).coerceAtLeast(0f) } }) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), Alignment.Center) { Box(Modifier.size(38.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(l.c.line2)) }
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = LocalBars.current.bottom + 20.dp)) { last?.let { SheetBody(it) } }
                }
            }
        }
    }
}

@Composable private fun SheetBody(x: Sheet) {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val phone = s.phone
    fun close() { nav.sheet = null }
    @Composable fun para(t: String, bottom: Dp = 20.dp) = Txt(t, l.t.body, Modifier.padding(top = 8.dp, bottom = bottom), l.c.muted)
    when (x) {
        is Sheet.Why -> { val w = Words.of(x.access)
            Row(Modifier.padding(top = 6.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Mark(72.dp, x.access); Head(w.name, l.t.h1) }
            Txt(w.what, l.t.body.at(18)); para(w.example); Action("Got it", ::close, Modifier.fillMaxWidth()) }
        is Sheet.Holds -> phone?.apps?.get(x.pkg)?.let { a -> val w = Words.of(x.access)
            Row(Modifier.padding(top = 6.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Mark(72.dp, x.access); Column { Head(w.name, l.t.h1); Txt("${a.label}: ${Words.level(x.access, a.grant(x.access)).lowercase()}", l.t.body.at(15), color = l.c.muted) } }
            Txt(w.what, l.t.body.at(18)); para(w.example)
            if (s.hasDashboard && (x.access == Access.LOCATION || x.access == Access.CAMERA || x.access == Access.MICROPHONE)) Link("See when it was last used", { close(); s.host.open(Place.PRIVACY_DASHBOARD) }, icon = Icon.OPEN)
            Action("Change it in Android settings", { close(); s.host.open(Place.APP_INFO, a.pkg) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true); Action("Leave it", ::close, Modifier.fillMaxWidth(), Tone.PLAIN) }
        is Sheet.Fix -> phone?.apps?.get(x.pkg)?.let { a -> val c = Words.case(a, phone.worth.firstOrNull { it.first.pkg == x.pkg }?.second ?: return@let, phone, s.now)
            Head("Android will take you there", l.t.h1, Modifier.padding(top = 4.dp)); para("Only you can change this, on Android’s own screen. Tap these in order:")
            Column(verticalArrangement = Arrangement.spacedBy(if (l.isMosaic) 3.dp else 0.dp)) { c.steps.forEachIndexed { i, t -> Item(i == 0, i == c.steps.lastIndex) { Box(Modifier.size(34.dp).clip(RoundedCornerShape(if (l.isGrid) 8.dp else 17.dp)).background(l.c.primary), Alignment.Center) { Txt("${i + 1}", l.t.title, color = l.c.onPrimary) }; Txt(t, l.t.title.at(17), Modifier.weight(1f)) } } }
            Spacer(Modifier.height(22.dp)); Action("Open settings", { close(); s.host.open(c.place, a.pkg) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null)
            Txt("Names can differ a little between phones. When you come back, Tessera checks that it worked.", l.t.small, Modifier.fillMaxWidth().padding(top = 14.dp), l.c.muted) }
        is Sheet.More -> phone?.apps?.get(x.pkg)?.let { a -> val kept = a.pkg in phone.kept
            Row(Modifier.padding(top = 4.dp, bottom = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { AppIcon(a.pkg, a.label, 52.dp); Head(a.label, l.t.h2) }
            Group(row({ Glyph(Icon.VERIFIED) }, if (kept) "Stop trusting this app" else "Trust this app", if (kept) "Tessera points it out again" else "It stays quiet until it gains something new", { close(); if (kept) s.host.unkeep(a.pkg) else s.host.keep(a, phone.findings.filter { it.pkg == a.pkg }) }, {}),
                row({ Glyph(Icon.TUNE) }, "Set what kind of app it is", null, { nav.sheet = Sheet.PickKind(a.pkg) }, {}),
                row({ Glyph(Icon.OPEN) }, "Open in Android settings", null, { close(); s.host.open(Place.APP_INFO, a.pkg) }, {}),
                if (a.system) null else row({ Glyph(Icon.REMOVE) }, "Uninstall", "Android asks you to confirm", { close(); s.host.open(Place.UNINSTALL, a.pkg) }, {})) }
        is Sheet.PickKind -> phone?.apps?.get(x.pkg)?.let { a -> val now = phone.kinds[a.pkg]
            Head("What is ${a.label} for?", l.t.h1, Modifier.padding(top = 4.dp)); para("Tessera uses this to say when access is unusual. It stays on this phone.")
            Flow { Chip("Not sure", now == null, { s.host.setKind(a.pkg, null); close() }); for (k in tessera.core.Kind.entries.sortedBy { Words.kind(it) }) Chip(Words.kind(k), now == k, { s.host.setKind(a.pkg, k); close() }) } }
        Sheet.Report -> { Head("Save a report", l.t.h1, Modifier.padding(top = 4.dp)); para("It lists your apps and what they can use. You choose where it goes.")
            Group(row({ Mark(48.dp, Access.MICROPHONE, Icon.FILE) }, "PDF", "Easy to read or print", { close(); s.host.saveReport(true) }), row({ Mark(48.dp, Access.CONTACTS, Icon.APPS) }, "Spreadsheet", "Every app and its access, in rows", { close(); s.host.saveReport(false) })) }
        Sheet.Delete -> { val go = s.clean?.let { s.choice.files(it) }.orEmpty(); Head("Delete ${Words.plural(go.size, "file")}?", l.t.h1, Modifier.padding(top = 4.dp)); para("They can’t be brought back. This frees ${Words.size(go.sumOf { it.size })}.")
            Action("Delete", { close(); s.host.remove(go) }, Modifier.fillMaxWidth(), Tone.HOT); Action("Cancel", ::close, Modifier.fillMaxWidth(), Tone.PLAIN) }
        Sheet.Wipe -> { Head("Delete your history?", l.t.h1, Modifier.padding(top = 4.dp)); para("The timeline, trusted apps and weekly summaries go for good. Your apps and their access don’t change.")
            Action("Delete history", { close(); s.host.forget() }, Modifier.fillMaxWidth(), Tone.HOT); Action("Cancel", ::close, Modifier.fillMaxWidth(), Tone.PLAIN) }
    }
}

/** Puts things in lines, starting a new one when the next doesn't fit. */
@Composable fun Flow(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) = androidx.compose.ui.layout.Layout(content, modifier) { all, c ->
    val g = gap.roundToPx(); val p = all.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }; val at = ArrayList<IntOffset>(); var x = 0; var y = 0; var h = 0
    for (q in p) { if (x > 0 && x + q.width > c.maxWidth) { x = 0; y += h + g; h = 0 }; at += IntOffset(x, y); x += q.width + g; h = maxOf(h, q.height) }
    layout(c.maxWidth, y + h) { p.forEachIndexed { i, q -> q.placeRelative(at[i]) } }
}
