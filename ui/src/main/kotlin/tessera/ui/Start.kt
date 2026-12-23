package tessera.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import tessera.core.Access
import tessera.core.App
import tessera.core.Grant
import tessera.core.Level
import tessera.core.Power

/** Made-up apps for the picture on the first screen, before anything has been read. */
private val example: Phone by lazy {
    val a = (0 until 24).map { i -> App("example$i", "Example", i, 1, 0, 0, Access.entries.filterIndexed { k, _ -> (i * 7 + k * 5 + i * k) % 11 < 9 - i * .3 }.associateWith { Grant(Level.ALLOWED) }, if (i in listOf(2, 6, 11, 17)) setOf(Power.KEYBOARD) else emptySet()) }
    Phone(0, a.associateBy { it.pkg }, emptyList(), emptyList(), null, emptyMap(), emptyMap())
}
private val exampleCounts = mapOf(Access.LOCATION to 11, Access.CAMERA to 9, Access.MICROPHONE to 8, Access.CONTACTS to 5, Access.SMS to 2, Access.PHOTOS to 12, Access.ACTIVITY to 3, Access.NEARBY to 6)

@Composable fun Welcome() {
    val l = look; val nav = LocalHere.current.nav; val hero = if (l.isMosaic) l.c.hero else null; val ink = if (l.isMosaic) l.c.onHero else l.c.ink
    Stage(Sky.WARM, hero, darkTop = if (l.isMosaic) true else null, top = {
        Row(Modifier.padding(start = LocalSide.current, top = LocalBars.current.top + 26.dp)) { Brand(ink) }
        Column(Modifier.fillMaxWidth().padding(horizontal = if (l.isMosaic) 12.dp else if (l.isDay) 0.dp else LocalSide.current).padding(top = if (l.isGrid) 54.dp else 34.dp).clearAndSetSemantics { }) {
            when (l.design) { Design.DAYLIGHT -> Orbit(exampleCounts, 360.dp, { Orb(150.dp) }, null); Design.GRID -> Matrix(example, 31.dp, false); Design.MOSAIC -> Mosaic(exampleCounts, 372.dp, true) }
        }
    }, bottom = {
        Head("See what your apps can reach", if (l.isGrid) l.t.display.at(50) else l.t.display, Modifier.padding(bottom = 14.dp), ink)
        Txt("Who can use your camera, location and data. What changed. Where to switch it off.", l.t.body.at(17), Modifier.padding(bottom = 26.dp), if (l.isMosaic) l.c.mutedHero else l.c.muted)
        Action("Get started", { nav.go(Page.Promise) }, Modifier.fillMaxWidth(), if (l.isMosaic) Tone.ON_HERO else Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null)
    })
}

@Composable fun Promise() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }
    Stage(top = {
        TopBar({ nav.pop() })
        Column(Modifier.padding(horizontal = LocalSide.current)) {
            Box(Modifier.padding(top = 6.dp, bottom = 22.dp)) { Mark(100.dp, icon = Icon.CLOUD_OFF, part = .46f, shade = if (l.isGrid) Shade.HOT else Shade.ACCESS) }
            Head("Everything stays on this phone", l.t.h1, Modifier.padding(bottom = 22.dp))
            Group(row({ Mark(46.dp, Access.NEARBY, Icon.APPS) }, "Reads your list of apps", "Only to show you what each one can use."),
                row({ Mark(46.dp, Access.CAMERA, Icon.CLOUD_OFF) }, "Has no internet permission", "Tessera can’t send your list anywhere. You can check this in Android’s settings."),
                row({ Mark(46.dp, Access.MICROPHONE, Icon.REMOVE) }, "Forgets when you say so", "Delete the history at any time."))
        }
    }, bottom = {
        Txt("Tessera needs to see all installed apps to work. It never sells or shares this list.", l.t.small, Modifier.padding(bottom = 16.dp), l.c.muted)
        Action("Allow my app list", { nav.go(Page.AskUsage) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null)
        Action("Not now", { s.message = "Tessera can’t show anything without your app list" }, Modifier.fillMaxWidth(), Tone.PLAIN)
    })
}

@Composable fun AskUsage() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val first = !s.prefs.started
    fun on() { if (first) nav.go(Page.AskAlerts) else nav.pop() }
    var asked by remember { mutableStateOf(false) }
    // Coming back from Android's page with it switched on is the answer, so no button has to be pressed twice.
    LaunchedEffect(s.usage) { if (s.usage && asked) on() }
    Stage(top = {
        TopBar({ nav.pop() })
        Column(Modifier.padding(horizontal = LocalSide.current)) {
            Head("Add data use and last-opened dates", l.t.h1, Modifier.padding(top = 6.dp, bottom = 12.dp)); Txt("Android asks you to switch this on yourself. It’s one tap on the next screen.", l.t.body, color = l.c.muted)
            Column(Modifier.padding(vertical = 22.dp).fillMaxWidth().clip(RoundedCornerShape(l.round)).background(if (l.isMosaic) l.c.tint else l.c.soft).padding(18.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 12.dp else 20.dp)).background(l.c.sheet).padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Logo(34.dp); Txt("Tessera", l.t.title, Modifier.weight(1f)); Demo() }
                Txt("Find Tessera in the list and turn it on.", l.t.title, Modifier.padding(start = 4.dp, top = 16.dp), if (l.isMosaic) l.c.onTint else l.c.ink)
            }
            Group(row({ Mark(46.dp, Access.PHOTOS, Icon.DATA) }, "Data sent and received by each app"), row({ Mark(46.dp, Access.CONTACTS, Icon.SCHEDULE) }, "Apps you no longer open"), row({ Mark(46.dp, Access.SMS, Icon.EYE_OFF) }, "Never what you do inside them", "No messages, pages or typing."))
        }
    }, bottom = {
        Action(if (s.usage) "Continue" else "Open Android settings", { if (s.usage) on() else { asked = true; s.host.open(Place.USAGE) } }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null)
        if (!s.usage) Action(if (first) "Skip, show permissions only" else "Not now", { on() }, Modifier.fillMaxWidth(), Tone.PLAIN)
        // Android 13 and newer hold this back for apps that didn't come from a store, and the way round is hard to guess.
        if (asked && !s.usage) Txt("If Android says the setting is restricted, open Tessera’s page in Android settings, tap the three dots at the top, choose “Allow restricted settings”, then try again.", l.t.small, Modifier.padding(top = 8.dp), l.c.muted)
        if (asked && !s.usage) Link("Open Tessera’s page", { s.host.open(Place.APP_INFO) }, icon = Icon.OPEN)
    })
}
@Composable private fun Demo() { var on by remember { mutableStateOf(false) }; val calm = look.calm; LaunchedEffect(Unit) { if (calm) on = true else while (true) { delay(900); on = true; delay(1900); on = false } }; Switch(on) }

@Composable fun AskAlerts() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }
    var asked by remember { mutableStateOf(false) }; LaunchedEffect(s.notifications) { if (asked && s.notifications) nav.go(Page.Scan) }
    @Composable fun card(m: Modifier, a: Access, i: Icon?, t: String, b: String) = Row(m.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 16.dp else 26.dp)).background(if (l.dark) Color(0xFF20262D) else Color.White).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Mark(42.dp, a, i); Column(Modifier.weight(1f)) { Txt(t, l.t.title); Txt(b, l.t.small, color = l.c.muted) } }
    Stage(top = {
        TopBar({ nav.pop() })
        Column(Modifier.padding(horizontal = LocalSide.current)) {
            Head("Hear about it when something changes", l.t.h1, Modifier.padding(top = 6.dp, bottom = 20.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 20.dp else 36.dp)).background(if (l.isMosaic) l.c.hero else if (l.isGrid) l.c.soft else Color(if (l.dark) 0xFF1D3247 else 0xFFBCD6EF)).padding(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 26.dp).clearAndSetSemantics { }, Arrangement.spacedBy(8.dp)) {
                card(Modifier, Access.LOCATION, null, "Torch can use your location", "New since yesterday’s update. Tap to review."); card(Modifier.padding(horizontal = 12.dp).alpha(.6f), Access.CAMERA, Icon.ADD, "Scanner installed", "It can ask for camera and photos.") }
            Spacer(Modifier.height(20.dp)); AlertSwitches(s)
        }
    }, bottom = {
        Action(if (s.notifications) "Continue" else "Turn on alerts", { if (s.notifications) nav.go(Page.Scan) else { asked = true; s.host.askForNotifications() } }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null)
        if (!s.notifications) Action("Not now", { nav.go(Page.Scan) }, Modifier.fillMaxWidth(), Tone.PLAIN)
    })
}
@Composable fun AlertSwitches(s: Session) { val p = s.prefs; Group(switchRow("New apps", "What they can ask for", p.alertNewApps) { s.change(p.copy(alertNewApps = it)) }, switchRow("New access", "After an update or a tap you forgot", p.alertAccess) { s.change(p.copy(alertAccess = it)) }, switchRow("Weekly summary", "Sunday morning", p.weekly) { s.change(p.copy(weekly = it)) }) }

@Composable fun Scan() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val n = s.phone?.shown?.size ?: 0; val up = remember { Animatable(0f) }; var turn by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) { s.host.check() }
    LaunchedEffect(l.calm) { if (!l.calm) { val t0 = withFrameNanos { it }; while (true) withFrameNanos { turn = (it - t0) / 1e9f } } }
    LaunchedEffect(s.phone != null) { if (s.phone != null) { up.animateTo(1f, tween(if (l.calm) 300 else 1500, easing = FastOutSlowInEasing)); delay(500); nav.start(Page.Baseline) } }
    val part = if (s.phone == null) .12f else .12f + .88f * up.value; val count = (n * up.value).toInt()
    val hero = if (l.isMosaic) l.c.hero else null
    Stage(fill = hero, darkTop = if (l.isMosaic) true else null, top = {
        Column(Modifier.fillMaxWidth().padding(start = LocalSide.current, end = LocalSide.current, top = LocalBars.current.top + 90.dp), horizontalAlignment = if (l.isGrid) Alignment.Start else Alignment.CenterHorizontally) {
            when (l.design) {
                Design.DAYLIGHT -> Box(contentAlignment = Alignment.Center) { Canvas(Modifier.size(286.dp)) { val w = Stroke(5.dp.toPx(), cap = StrokeCap.Round); drawArc(l.c.line2, 0f, 360f, false, style = w); drawArc(l.of(Access.LOCATION), -90f, 360 * part, false, style = w) }
                    Orb(226.dp) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Txt("$count", l.t.number.at(92).held(1.05f), color = Color(0xFF11161D)); Txt("apps", l.t.body, color = Color(0xFF11161D)) } } }
                Design.GRID -> { Txt("$count", l.t.number.at(if (n > 99) 170 else 210, .9).held(1.05f)); Txt("apps", l.t.h1, Modifier.padding(top = 10.dp, bottom = 36.dp)); Cells((24 * part).toInt()) }
                Design.MOSAIC -> { val order = Access.entries; val k = turn / 1.1f; val a = Tile.of(order[k.toInt() % 8]); val b = Tile.of(order[(k.toInt() + 1) % 8]); val t = FastOutSlowInEasing.transform((k % 1f)); val color = l.of(order[k.toInt() % 8]).mix(l.of(order[(k.toInt() + 1) % 8]), t)
                    Box(Modifier.size(250.dp), Alignment.Center) { Canvas(Modifier.fillMaxSize()) { drawPath(a.morph(b, t).path(size, turn * .25f), color) }; Column(horizontalAlignment = Alignment.CenterHorizontally) { Txt("$count", l.t.number.at(84).held(1.05f), color = Look.DEEP); Txt("apps", l.t.title, color = Look.DEEP) } } }
            }
        }
    }, bottom = {
        val al = if (l.isGrid) TextAlign.Start else TextAlign.Center; val ink = if (l.isMosaic) l.c.onHero else l.c.ink
        Head(if (part < .5f) "Reading permissions" else if (part < .85f) "Reading where apps came from" else "Almost there", l.t.h1, Modifier.fillMaxWidth(), ink, al)
        Txt("This happens on your phone and takes a few seconds.", l.t.body, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 40.dp), if (l.isMosaic) l.c.mutedHero else l.c.muted, align = al)
    })
}
@Composable fun Cells(on: Int, tick: Boolean = false) { val l = look; Canvas(Modifier.fillMaxWidth().aspectRatio(1.52f).clearAndSetSemantics { }) { val g = 8.dp.toPx(); val w = (size.width - 5 * g) / 6
    for (i in 0 until 24) { val hot = tick && i == 23; val at = Offset(i % 6 * (w + g), i / 6 * (w + g)); drawRoundRect(if (hot) l.c.hot else if (i < on) l.c.ink else l.c.soft, at, Size(w, w), CornerRadius(12.dp.toPx())); if (hot) icon(Icon.CHECK, l.c.onHot, w * .7f, at + Offset(w * .15f, w * .15f)) } } }

@Composable fun Baseline() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return
    val mine = p.shown.count { !it.system }; val loc = p.holding(Access.LOCATION).size; val un = if (p.usage) p.unused(s.now).size else null; val worth = p.worth.size
    class F(val n: Int, val t: String, val a: Access, val i: Icon, val hot: Boolean = false)
    val f = listOfNotNull(F(mine, "${if (mine == 1) "app" else "apps"} you installed", Access.NEARBY, Icon.APPS), F(loc, "can use your location", Access.LOCATION, Icon.LOCATION), if (un != null) F(un, "not opened for a month", Access.PHOTOS, Icon.HOURGLASS) else F(p.holding(Access.CAMERA).size, "can use your camera", Access.CAMERA, Icon.CAMERA), F(worth, "worth a look", Access.SMS, Icon.EYE, worth > 0))
    Stage(Sky.WARM, top = {
        Column(Modifier.padding(start = LocalSide.current, end = LocalSide.current, top = LocalBars.current.top + 34.dp)) {
            Head("Here’s your phone today", l.t.display, Modifier.padding(bottom = 24.dp))
            if (l.isGrid) Column { val whole = p.shown.size; for (x in f) { Box(Modifier.fillMaxWidth().height(1.dp).background(l.c.line)); Row(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Txt("${x.n}", l.t.number.at(62, 1.0).held(1.05f), Modifier.width(118.dp), if (x.hot) l.c.hot else l.c.ink, 1); Column(Modifier.weight(1f), Arrangement.spacedBy(9.dp)) { Txt(x.t, l.t.title); Strip(x.n, whole, if (x.hot) x.n else 0, 16.dp) } } } }
            else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for (r in f.chunked(2)) Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) { for (x in r) { val m = l.isMosaic; val fill = if (!m) l.c.panel else if (x.hot) l.c.hot else l.of(x.a); val ink = if (m) Look.DEEP else l.c.ink
                Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 172.dp).panel(RoundedCornerShape(if (m) 32.dp else 26.dp), fill).padding(18.dp), Arrangement.SpaceBetween) { if (m) Glyph(x.i, 28.dp, ink) else Mark(44.dp, x.a, x.i, if (x.hot) Shade.HOT else Shade.ACCESS); Column(Modifier.padding(top = 14.dp)) { Txt("${x.n}", l.t.number.at(58, 1.05), color = ink, max = 1); Txt(x.t, l.t.title, color = ink) } } } } }
            Txt("Android keeps no record of permission changes. From now on, Tessera does.", l.t.body.at(17), Modifier.padding(top = 22.dp), l.c.muted)
        }
    }, bottom = { Action("Open Tessera", { s.change(s.prefs.copy(started = true)); nav.start(Page.Main()) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null) })
}
