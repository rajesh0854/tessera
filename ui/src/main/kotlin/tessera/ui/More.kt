package tessera.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tessera.core.Access
import tessera.core.App
import tessera.core.DataTotals
import tessera.core.Findings
import tessera.core.Level
import tessera.core.Power
import tessera.core.SavedRule
import tessera.core.WatchRule
import tessera.core.Weekly

// ---------- Guided review ----------
@Composable fun Review(r: Page.Review) {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return
    val pkg = r.pkgs.getOrNull(r.at) ?: return Done(r); val a = p.apps[pkg]; val found = p.worth.firstOrNull { it.first.pkg == pkg }?.second
    // The fix is made on Android's own screen. When a check no longer finds the reason, it worked.
    LaunchedEffect(p.checkedAt, pkg) { if (found == null) { if (pkg !in p.kept) s.message = if (a == null) "Removed" else "Done. ${a.label} can do less now."; nav.swap(r.copy(at = r.at + 1, fixed = r.fixed + if (pkg in p.kept) 0 else 1)) } }
    if (a == null || found == null) return Box(Modifier.fillMaxWidth())
    val c = Words.case(a, found, p, s.now); val m = l.isMosaic; val color = if (m) listOf(Color(0xFFFF7E62), l.of(Access.LOCATION), l.of(Access.CAMERA), l.of(Access.CONTACTS), l.of(Access.SMS))[r.at % 5] else l.c.hot; val ink = if (l.isDay) l.c.ink else Color(0xFF0A0A0A).let { if (m) Look.DEEP else it }
    val leave = { nav.start(Page.Main()) }; val count = "${r.at + 1} of ${r.pkgs.size}"
    val slab = when (l.design) { Design.DAYLIGHT -> RoundedCornerShape(40.dp, 40.dp); Design.GRID -> RoundedCornerShape(0.dp); Design.MOSAIC -> RoundedCornerShape(44.dp, 44.dp) }
    val tile = Tile.of(found.first().access ?: Access.CAMERA)
    SideEffect { nav.darkTop = if (l.isDay) null else false }
    Column(Modifier.fillMaxSize().then(if (l.isDay) Modifier.sky(l, Sky.WARM) else Modifier.background(color))) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = LocalBars.current.top + 6.dp), verticalAlignment = Alignment.CenterVertically) { RoundIcon(Icon.CLOSE, "Close", leave, color = ink)
                if (l.isGrid || r.pkgs.size > 12) Txt(if (l.isGrid) "" else count, l.t.title, Modifier.weight(1f), ink, align = TextAlign.Center)
                else Row(Modifier.weight(1f).padding(horizontal = 6.dp).semantics { contentDescription = count }, Arrangement.spacedBy(if (m) 5.dp else 8.dp, Alignment.CenterHorizontally)) { for (i in r.pkgs.indices) Box((if (m) Modifier.weight(if (i == r.at) 2.4f else 1f) else Modifier.width(if (i == r.at) 28.dp else 8.dp)).height(8.dp).clip(RoundedCornerShape(5.dp)).background(ink.copy(alpha = if (m && i <= r.at || i == r.at) 1f else .22f))) }
                Txt(if (m) "${r.at + 1}/${r.pkgs.size}" else "", l.t.title, Modifier.width(52.dp), ink, align = TextAlign.Center) }
            when (l.design) {
                Design.DAYLIGHT -> Box(Modifier.fillMaxWidth().height(230.dp), Alignment.Center) { Orb(196.dp, Sun.WARM) { AppIcon(pkg, a.label, 96.dp) } }
                Design.GRID -> Row(Modifier.fillMaxWidth().padding(start = LocalSide.current, end = LocalSide.current, top = 10.dp, bottom = 24.dp).semantics { contentDescription = count }, Arrangement.SpaceBetween, Alignment.Bottom) { Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.Bottom) { Txt("${r.at + 1}", l.t.number.at(140, .85).held(1f), Modifier.offset(x = (-8).dp), ink); Txt("/${r.pkgs.size}", l.t.h1.at(44), color = ink) }; AppIcon(pkg, a.label, 88.dp) }
                Design.MOSAIC -> Box(Modifier.fillMaxWidth().height(222.dp), Alignment.Center) { Box(Modifier.size(252.dp).drawBehind { drawPath(tile.path(size), Color.White.copy(alpha = .4f)) }); AppIcon(pkg, a.label, 108.dp) }
            }
        Column(Modifier.weight(1f).fillMaxWidth().clip(slab).background(if (l.isDay) l.c.sheet.copy(alpha = .92f) else l.c.bg)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = LocalSide.current, end = LocalSide.current, top = 26.dp, bottom = 12.dp)) { Head(c.title, l.t.h1, Modifier.padding(bottom = 18.dp)); Facts(c, muted = l.c.muted, mark = if (l.isGrid) l.c.ink else l.c.primary) }
            Column(Modifier.padding(start = LocalSide.current, end = LocalSide.current, bottom = LocalBars.current.bottom + 12.dp)) {
                Action(c.fix, { nav.sheet = Sheet.Fix(pkg) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null)
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) { Action("Keep it", { s.host.keep(a, found); nav.swap(r.copy(at = r.at + 1, kept = r.kept + 1)) }, Modifier.weight(1f), Tone.PLAIN); Action("Later", { nav.swap(r.copy(at = r.at + 1)) }, Modifier.weight(1f), Tone.PLAIN) } }
        }
    }
}

@Composable private fun Done(r: Page.Review) {
    val l = look; val nav = LocalHere.current.nav; val left = r.pkgs.size - r.kept - r.fixed; val m = l.isMosaic; val z = remember { Animatable(if (l.calm) 1f else .4f) }
    LaunchedEffect(Unit) { z.animateTo(1f, spring(if (l.isGrid) 1f else .5f, Spring.StiffnessLow)) }
    Stage(Sky.CLEAR, if (m) l.c.hero else null, darkTop = if (m) true else null, top = {
        Box(Modifier.fillMaxWidth().padding(horizontal = LocalSide.current).padding(top = LocalBars.current.top + 40.dp).height(400.dp).clearAndSetSemantics { }, Alignment.Center) { when (l.design) {
            Design.DAYLIGHT -> Box(Modifier.scale(z.value)) { Orb(248.dp, Sun.CALM) { Glyph(Icon.CHECK, 104.dp, Color(0xFF11161D)) } }
            Design.GRID -> Cells((24 * z.value).toInt(), true)
            Design.MOSAIC -> { for ((a, x, y, d) in listOf(listOf(0, -132, -96, 74), listOf(1, 118, -128, 92), listOf(2, -118, 96, 86), listOf(3, 134, 74, 78), listOf(4, 8, -166, 60), listOf(5, 14, 160, 62), listOf(6, -150, 6, 54), listOf(7, 150, -28, 50))) Box(Modifier.offset((x * z.value).dp, (y * z.value).dp)) { Mark(d.dp, Access.entries[a]) }
                Box(Modifier.scale(z.value).size(176.dp).drawBehind { drawPath(Tile.of(Access.CONTACTS).path(size), Color(0xFFF0FAF9)) }, Alignment.Center) { Glyph(Icon.CHECK, 84.dp, Color(0xFF0B4047)) } }
        } }
    }, bottom = { val al = if (l.isDay) TextAlign.Center else TextAlign.Start
        Head(if (left > 0) "That’s all for now" else "You’re up to date", l.t.display, Modifier.fillMaxWidth().padding(bottom = 12.dp), if (m) l.c.onHero else l.c.ink, al)
        Txt(listOfNotNull(if (r.fixed > 0) "${Words.plural(r.fixed, "app")} can now do less." else null, if (r.kept > 0) "You kept ${if (r.kept == 1) "one" else "${r.kept}"} as it is." else null, if (left > 0) "$left left for later." else null, "Tessera tells you when something changes.").joinToString(" "), l.t.body.at(17), Modifier.fillMaxWidth().padding(bottom = 26.dp), if (m) l.c.mutedHero else l.c.muted, align = al)
        Action("Done", { nav.start(Page.Main()) }, Modifier.fillMaxWidth(), if (m) Tone.ON_HERO else Tone.PRIMARY, big = true) })
}

// ---------- A new app ----------
@Composable fun NewApp(pkg: String) {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return; val a = p.apps[pkg] ?: return OneApp(pkg); val from = "${Words.day(a.installedAt, s.now)} at ${Words.time(a.installedAt)}. ${Words.source(a)}."
    val asks = Access.entries.filter { a.grant(it).level != Level.NOT_ASKED }; val kind = p.kinds[pkg] ?: tessera.core.Kind.fromCategory(a.category)
    Scroller(tint = if (l.isDay) Color(0xFF2E9DB8) else null) {
        wide { TopBar({ nav.pop() }, if (l.isMosaic) "New app" else "") }
        put { val tile = Tile.of(Access.CAMERA)
            when (l.design) {
                Design.DAYLIGHT -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Orb(166.dp) { AppIcon(pkg, a.label, 80.dp) }; Head("${a.label} installed", l.t.h1, Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp), align = TextAlign.Center); Txt(from, l.t.body, Modifier.fillMaxWidth(), l.c.muted, align = TextAlign.Center) }
                Design.GRID -> Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(16.dp)) { Column(Modifier.weight(1f)) { Head("${a.label} installed", l.t.display.at(42)); Txt(from, l.t.body, Modifier.padding(top = 10.dp), l.c.muted) }; AppIcon(pkg, a.label, 80.dp) }
                Design.MOSAIC -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(l.of(Access.NEARBY)).drawBehind { val z = 230.dp.toPx(); drawContext.transform.translate(size.width - z + 60.dp.toPx(), -50.dp.toPx()); drawPath(tile.path(androidx.compose.ui.geometry.Size(z, z)), Color.White.copy(alpha = .35f)); drawContext.transform.translate(-(size.width - z + 60.dp.toPx()), 50.dp.toPx()) }.padding(22.dp)) { AppIcon(pkg, a.label, 72.dp); Head("${a.label} installed", l.t.h1, Modifier.padding(top = 40.dp, bottom = 4.dp), Look.DEEP); Txt(from, l.t.title.at(15), color = Look.DEEP) }
            }
            Section(if (asks.isEmpty()) "It asks for nothing sensitive" else "It can ask for")
            if (asks.isEmpty()) Card { Txt("No camera, location, contacts or any of the others.", l.t.body, color = l.c.muted) }
            else Group(*asks.map { x -> row({ Mark(48.dp, x) }, Words.of(x).name, if (a.grant(x).isOn) Words.level(x, a.grant(x)) else "Not allowed so far", { nav.sheet = Sheet.Why(x) }) { if (kind != null && !kind.expects(x)) HotPill("Unusual") else Glyph(Icon.INFO, 22.dp, l.c.muted) } }.toTypedArray())
            if (!a.system) { Section("What do you use it for?"); Txt(if (kind != null && pkg !in p.kinds) "The app told Android it is for ${Words.kind(kind).lowercase()}. Change it if that’s wrong." else if (kind == null) "${a.label} didn’t tell Android what kind of app it is. Tell Tessera, and it can say what’s unusual." else "You chose ${Words.kind(kind).lowercase()}.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp).padding(bottom = 12.dp), l.c.muted); Action(if (kind == null) "Choose" else "Change", { nav.sheet = Sheet.PickKind(pkg) }, small = true) }
            Row(Modifier.padding(top = 26.dp), Arrangement.spacedBy(8.dp)) { Action("See details", { nav.go(Page.OneApp(pkg)) }, Modifier.weight(1f)); Action("Looks right", { nav.pop() }, Modifier.weight(1f), Tone.PRIMARY) }
        }
    }
}

// ---------- Checks ----------
@Composable private fun Title(title: String, sub: String? = null) { val nav = LocalHere.current.nav; Box(Modifier.padding(top = LocalBars.current.top + 6.dp, bottom = 6.dp).offset(x = (-8).dp)) { RoundIcon(Icon.BACK, "Back", { nav.pop() }) }; Head(title, look.t.h1, Modifier.padding(bottom = if (sub == null) 20.dp else 8.dp)); if (sub != null) Txt(sub, look.t.body, Modifier.padding(bottom = 20.dp), look.c.muted) }

@Composable fun Unused() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return; val list = p.unused(s.now)
    LaunchedEffect(p.checkedAt) { list.forEach { s.host.loadApp(it.pkg) } }
    Scroller { put { Title(if (list.isEmpty()) "No unused apps" else "Unused apps", if (list.isEmpty()) "You’ve opened everything Android has a record of in the last ${p.unusedDays} days." else "You haven’t opened these for ${p.unusedDays} days or more${list.sumOf { s.appSize[it.pkg] ?: 0 }.let { if (it > 0) ". Together they take up ${Words.size(it)}" else "" }}. Android asks before one is removed.") }
        put { val days = listOf(30, 60, 90, 180); Choice(days.map { if (it == 30) "30 days" else "$it" }, days.indexOf(p.unusedDays)) { s.change(s.prefs.copy(unusedDays = days[it])); s.host.judgeAgain() }; Spacer(Modifier.height(14.dp)) }
        many(list, { it.pkg }) { a, _, _ -> Card(Modifier.padding(bottom = 12.dp).fillMaxWidth()) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { AppIcon(a.pkg, a.label, 54.dp); Column(Modifier.weight(1f)) { Txt(a.label, l.t.h2, max = 2); Txt(listOfNotNull(Words.plural(Words.daysApart(p.opened!!.getValue(a.pkg), s.now), "day"), s.appSize[a.pkg]?.let { "${Words.size(it)} of space" }).joinToString(", "), l.t.small, color = l.c.muted) }; Holds(a) }
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { Action("Review", { nav.go(Page.OneApp(a.pkg)) }, Modifier.weight(1f), small = true); Action("Uninstall", { s.host.open(Place.UNINSTALL, a.pkg) }, Modifier.weight(1f), small = true) } } }
        put { val none = p.shown.count { !it.system && it.pkg !in p.opened.orEmpty() }; if (none > 0) Txt("Android has no record of ${Words.plural(none, "other app")} being opened. It forgets after a while, so Tessera doesn’t call them unused.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp), l.c.muted) } }
}

@Composable fun HighPower() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return
    fun app(a: App, t: String): @Composable (Boolean, Boolean) -> Unit = row({ AppIcon(a.pkg, a.label) }, a.label, t, { nav.go(Page.OneApp(a.pkg)) }) { if (p.findings.any { it.pkg == a.pkg && it.reason == tessera.core.Reason.FILE_WITH_ACCESSIBILITY }) HotPill() else Go() }
    Scroller { put { Title("High-power access", "These go further than normal permissions. Android keeps them on separate screens.")
        for ((x, title, none) in listOf(Triple(Power.ACCESSIBILITY, "Reads and controls the screen", "No app has Accessibility"), Triple(Power.NOTIFICATIONS, "Reads your notifications", "No app reads notifications"), Triple(Power.KEYBOARD, "Sees what you type", "No keyboard found"), Triple(Power.DEVICE_ADMIN, "Can lock or erase the phone", "No device admin apps"))) { val a = p.with(x)
            Section(title, end = { Link("Change", { s.host.open(powerPlace(x)) }) }); if (a.isEmpty()) Group(row({ Mark(46.dp, icon = Icon.CHECK, shade = Shade.GOOD) }, none)) else Group(*a.map { app(it, Words.source(it)) }.toTypedArray()) }
        if (p.defaults.isNotEmpty()) { Section("Default apps"); Group(*p.defaults.mapNotNull { (role, pkg) -> p.apps[pkg]?.let { app(it, role) } }.toTypedArray()) } } }
}

@Composable fun Health() {
    val l = look; val s = LocalHere.current.s; val p = s.phone ?: return; val months = if (p.securityAt > 0) ((s.now - p.securityAt) / (30.44 * 86_400_000)).toInt() else 0
    @Composable fun one(ok: Boolean, a: Access, i: Icon, t: String, b: String, act: String?, place: Place) = Card(Modifier.fillMaxWidth()) { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Mark(54.dp, a, i, if (ok) Shade.GOOD else Shade.HOT); Column(Modifier.weight(1f)) { Txt(t, l.t.title.at(18)); Txt(b, l.t.body.at(15), Modifier.padding(top = 2.dp), l.c.muted); if (act != null) Action(act, { s.host.open(place) }, Modifier.padding(top = 14.dp), small = true) } } }
    Scroller { put { Title("Your phone’s own settings"); Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (p.screenLock) one(true, Access.CONTACTS, Icon.LOCK, "Screen lock is on", "Your phone asks for a PIN, pattern or password.", null, Place.LOCK) else one(false, Access.CONTACTS, Icon.LOCK, "Screen lock is off", "Anyone who picks up this phone can open it.", "Set a screen lock", Place.LOCK)
        val last = if (p.securityAt > 0) "Last one: ${java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(p.securityAt))}." else "Android doesn’t give a date."
        one(months < 3, Access.CONTACTS, Icon.SECURITY, if (p.securityAt == 0L) "Security update" else if (months < 1) "Security update is recent" else "Security update is ${Words.plural(months, "month")} old", if (months < 3) last else "$last Newer fixes may be waiting.", if (months < 1) null else "Check for an update", Place.UPDATE)
        if (p.usbDebugging) one(false, Access.CONTACTS, Icon.USB, "USB debugging is on", "A computer you approve can control this phone over a cable. Most people don’t need it.", "Open developer options", Place.DEVELOPER) else one(true, Access.CONTACTS, Icon.USB, "USB debugging is off", "Computers can’t control this phone over a cable.", null, Place.DEVELOPER) }
        Txt("Tessera reads these three settings from Android${if (p.android.isEmpty()) "" else " ${p.android}"}. It doesn’t scan for viruses.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 18.dp), l.c.muted) } }
}

@Composable fun FileScreen() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }
    when (val f = s.file) {
        null, FileCheck.Reading -> Stage(top = { TopBar({ nav.pop() }); Column(Modifier.padding(horizontal = LocalSide.current)) { Head("Check a file before you install it", l.t.h1, Modifier.padding(bottom = 10.dp)); Txt("Got an app as a file from a chat or website? See what it would ask for first.", l.t.body, color = l.c.muted)
                Box(Modifier.fillMaxWidth().padding(vertical = 44.dp).clearAndSetSemantics { }, Alignment.Center) { Box { Mark(230.dp, Access.NEARBY, Icon.FILE, part = .36f); Box(Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp)) { Mark(88.dp, Access.CAMERA, Icon.SEARCH, if (l.isGrid) Shade.HOT else Shade.ACCESS) } } } } },
            bottom = { Txt("You can also share an app file to Tessera. The file is read here and not installed.", l.t.small, Modifier.padding(bottom = 16.dp), l.c.muted); Action(if (f == null) "Choose a file" else "Reading the file", { if (f == null) s.host.pickFile() }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, after = if (l.isGrid) Icon.FORWARD else null) })
        FileCheck.Unreadable -> Stage(top = { TopBar({ s.file = null; nav.pop() }, "File check"); Column(Modifier.fillMaxWidth().padding(horizontal = LocalSide.current).padding(top = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) { Mark(140.dp, icon = Icon.ZIP, shade = Shade.QUIET, part = .4f); Head("Tessera can’t read this file", l.t.h1, Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp), align = TextAlign.Center); Txt("It may be a bundle of several parts, damaged, or not an app at all. Only single APK files can be checked accurately.", l.t.body, Modifier.fillMaxWidth(), l.c.muted, align = TextAlign.Center) } },
            bottom = { Action("Choose another file", { s.host.pickFile() }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true) })
        is FileCheck.Read -> Scroller { wide { TopBar({ s.file = null; nav.pop() }, "File check") }; put {
            Card(Modifier.fillMaxWidth()) { Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { if (f.icon != null) androidx.compose.foundation.Image(f.icon, null, Modifier.size(62.dp)) else Mark(62.dp, Access.NEARBY, Icon.INSTALL); Column(Modifier.weight(1f)) { Head(f.label, l.t.h2); Txt(listOf(f.name, if (f.size > 0) Words.size(f.size) else "").filter { it.isNotEmpty() }.joinToString(", "), l.t.small, color = l.c.muted); Txt(if (f.installed) "An app with this ID is already installed" else "Not installed yet", l.t.small, color = l.c.muted) } } }
            Section(if (f.asks.isEmpty()) "It asks for nothing sensitive" else "It would be able to ask for")
            if (f.asks.isEmpty()) Card(Modifier.fillMaxWidth()) { Txt("No camera, location, contacts or any of the others.", l.t.body, color = l.c.muted) } else Group(*f.asks.map { a -> row({ Mark(48.dp, a) }, Words.of(a).name, Words.of(a).what.substringBefore(". ").trimEnd('.'), { nav.sheet = Sheet.Why(a) }) { Glyph(Icon.INFO, 22.dp, l.c.muted) } }.toTypedArray())
            if (f.others.isNotEmpty()) { Section("It also declares"); Group(*f.others.map { row({ Mark(44.dp, icon = Icon.KEY, shade = Shade.HOT) }, it) }.toTypedArray()) }
            android(f.targetSdk)?.let { Spacer(Modifier.height(14.dp)); Note(Icon.NEW, "Built for Android $it", "Newer privacy limits won’t fully apply to it.", hot = true) }
            Spacer(Modifier.height(14.dp)); Card(Modifier.fillMaxWidth()) { Table("Version" to f.version, "App ID" to f.pkg) }
            Txt("This is what the file declares. It doesn’t prove the file is safe or unsafe.", l.t.small, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 16.dp), l.c.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Action("Done", { s.file = null; nav.pop() }, Modifier.weight(1f)); Action("Check another", { s.host.pickFile() }, Modifier.weight(1f), Tone.PRIMARY) } } }
    }
}
/** The Android version an old app was built for. Null for one that is recent enough. */
private fun android(sdk: Int): String? = when { sdk <= 0 || sdk >= 33 -> null; sdk >= 31 -> "12"; sdk == 30 -> "11"; sdk == 29 -> "10"; sdk == 28 -> "9"; sdk >= 26 -> "8"; sdk >= 24 -> "7"; sdk == 23 -> "6"; else -> "5 or older" }

// ---------- Rules ----------
@Composable fun Rules() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }
    Scroller { put { Title("Your watch rules", if (s.rules.isEmpty()) "Make a rule for something you care about, and Tessera tells you when it comes true." else "Tessera tells you when one comes true.")
        if (s.rules.isNotEmpty()) Group(*s.rules.mapIndexed { i, r -> val f: @Composable (Boolean, Boolean) -> Unit = { a, b -> Item(a, b) { Mark(46.dp, r.rule.access); Lines(Words.rule(r.rule), if (r.on) "On since ${Words.date(r.addedAt)}" else "Off"); RoundIcon(Icon.REMOVE, "Delete this rule", { s.rules = s.rules - r; s.host.save(s.rules) }, color = l.c.muted)
            Press({ s.rules = s.rules.toMutableList().also { it[i] = r.copy(on = !r.on) }; s.host.save(s.rules) }, Modifier.size(56.dp, 48.dp).semantics { contentDescription = Words.rule(r.rule); toggleableState = if (r.on) ToggleableState.On else ToggleableState.Off }, 0.dp, role = androidx.compose.ui.semantics.Role.Switch) { Switch(r.on) } } }; f }.toTypedArray())
        Action("New rule", { nav.go(Page.NewRule) }, Modifier.fillMaxWidth().padding(top = 18.dp), Tone.PRIMARY, big = true, icon = Icon.ADD) } }
}
@Composable fun NewRule() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; var who by rememberSaveable { mutableStateOf(0) }; var gets by rememberSaveable { mutableStateOf(true) }; var at by rememberSaveable { mutableStateOf(2) }
    val whos = WatchRule.Who.entries.filter { it != WatchRule.Who.UNUSED_APP || s.phone?.usage == true }; val a = Access.entries[at]; val rule = WatchRule(whos[who % whos.size], gets, a); val t = l.t.h1
    @Composable fun word(x: String, fill: Color, ink: Color, label: String, next: () -> Unit) = Press(next, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$x. Tap to change $label" }, if (l.isGrid) 8.dp else if (l.isDay) 24.dp else 14.dp, 24.dp, fill = fill, border = if (l.isDay) l.c.edge else Color.Transparent) { Txt(x, t, Modifier.padding(horizontal = 14.dp, vertical = 4.dp), ink) }
    val fill = if (l.isMosaic) l.c.tint else if (l.isDay) l.c.panel else l.c.soft; val ink = if (l.isMosaic) l.c.onTint else l.c.ink
    Stage(top = { TopBar({ nav.pop() }, "New rule"); Column(Modifier.padding(horizontal = LocalSide.current)) {
        Flow(Modifier.padding(top = 20.dp)) { Txt("Tell me when", t, Modifier.padding(vertical = 8.dp)); word(Words.who(rule.who).lowercase(), fill, ink, "which app") { who = (who + 1) % whos.size }; word(if (gets) "gets" else "loses", fill, ink, "gets or loses") { gets = !gets }; word(Words.of(a).name.lowercase().replace("sms", "SMS"), if (l.isMosaic) l.of(a) else fill, if (l.isMosaic) Look.DEEP else ink, "the kind of access") { at = (at + 1) % 8 } }
        Txt("Tap a word to change it.", l.t.small, Modifier.padding(top = 14.dp), l.c.muted); Box(Modifier.fillMaxWidth().padding(vertical = 34.dp), Alignment.Center) { Mark(200.dp, a, part = .38f) } } },
        bottom = { Note(Icon.SCHEDULE, "Not instant", "Android lets Tessera check about every 15 minutes while you use your phone, and less often when it rests."); Spacer(Modifier.height(16.dp)); val twin = s.rules.any { it.rule == rule }
            Action(if (twin) "You already have this rule" else "Save rule", { if (!twin) { s.rules = s.rules + SavedRule(rule, s.now); s.host.save(s.rules); nav.pop(); if (!s.notifications) s.host.askForNotifications() } }, Modifier.fillMaxWidth(), if (twin) Tone.SOFT else Tone.PRIMARY, big = true) })
}

// ---------- Weekly ----------
@Composable fun WeeklyScreen() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return; val w = remember(p, s.now / 3_600_000) { Weekly.of(p.events, s.now - 7 * Findings.DAY, s.now + 1) }
    LaunchedEffect(p.checkedAt) { if (p.usage) s.host.loadData(Range.WEEK) }
    val m = l.isMosaic; val inv = l.isGrid; val bg = if (m) Color(0xFFF7CB4D) else if (inv) (if (l.dark) Color(0xFFFAFAFA) else Color(0xFF0A0A0A)) else null; val ink = if (m) Look.DEEP else if (inv) (if (l.dark) Color(0xFF0A0A0A) else Color.White) else l.c.ink; val mute = if (m) Look.DEEP else if (inv) ink.copy(alpha = .66f) else l.c.muted; val line = ink.copy(alpha = .18f)
    val top = DataTotals.byApp(s.data[Range.WEEK]?.entries.orEmpty()).entries.filter { it.key in p.apps }.sortedByDescending { it.value.total }.take(3)
    val facts = listOf(w.canDoLess.size to "${if (w.canDoLess.size == 1) "app" else "apps"} can do less", w.canDoMore.size to "${if (w.canDoMore.size == 1) "app" else "apps"} can do more", w.newApps.size to if (w.newApps.size == 1) "new app" else "new apps", w.removed.size to if (w.removed.size == 1) "app removed" else "apps removed")
    Stage(Sky.CLEAR, bg, darkTop = if (m) false else if (inv) !l.dark else null, top = {
        TopBar({ nav.pop() }, back = Icon.CLOSE, color = ink) { RoundIcon(Icon.SHARE, "Save a report", { nav.sheet = Sheet.Report }, color = ink) }
        Column(Modifier.padding(horizontal = LocalSide.current)) { Txt("${Words.date(s.now - 6 * Findings.DAY)} to ${Words.date(s.now)}", l.t.title, color = mute); Head("Your week in apps", l.t.display.at(if (m) 48 else 44), Modifier.padding(top = 6.dp, bottom = 22.dp), ink)
            if (inv) for ((n, t) in facts) { Box(Modifier.fillMaxWidth().height(1.dp).background(line)); Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(true) { }, verticalAlignment = Alignment.CenterVertically) { Txt("$n", l.t.number.at(58, 1.0).held(1.1f), Modifier.width(96.dp), ink, 1); Txt(t, l.t.title.at(18), color = ink) } }
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { facts.chunked(2).forEachIndexed { i, r -> Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEachIndexed { j, (n, t) -> Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 118.dp).panel(RoundedCornerShape(if (m) 30.dp else 26.dp), if (m) Look.DEEP else l.c.panel).padding(18.dp).semantics(true) { }, Arrangement.SpaceBetween) { Txt("$n", l.t.number.at(46, 1.1), color = if (m) l.of(listOf(Access.CONTACTS, Access.CAMERA, Access.MICROPHONE, Access.LOCATION)[i * 2 + j]) else l.c.ink); Txt(t, l.t.title.at(15), color = if (m) Color(0xFFF0FAF9) else l.c.ink) } } } } }
            if (top.isNotEmpty()) { val box = if (m) Modifier.padding(top = 8.dp).clip(RoundedCornerShape(30.dp)).background(Color.White).padding(20.dp) else if (inv) Modifier.padding(top = 18.dp) else Modifier.padding(top = 10.dp).panel().padding(20.dp); val on = if (m) Look.DEEP else ink
                Column(box.fillMaxWidth()) { Txt("Most data", l.t.title, color = on); for ((pkg, u) in top) Row(Modifier.padding(top = 13.dp).semantics(true) { }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { val a = p.apps.getValue(pkg); AppIcon(pkg, a.label, 38.dp); Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { Row { Txt(a.label, l.t.title.at(15), Modifier.weight(1f), on, 1); Txt(Words.size(u.total), l.t.title.at(15), color = on) }
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(8.dp)) { val r = androidx.compose.ui.geometry.CornerRadius(if (inv) 3.dp.toPx() else 4.dp.toPx()); drawRoundRect(if (m) Color(0x1408262A) else if (inv) line else l.c.soft, cornerRadius = r); drawRoundRect(if (m) Color(0xFF0083A8) else if (inv) ink else l.c.wifi, size = size.copy(width = size.width * u.total / top[0].value.total), cornerRadius = r) } } } } }
            val e = p.events.filter { s.now - it.at < 7 * Findings.DAY && (it.isLoss || it.isGain) }.maxByOrNull { it.at }; Txt(if (e != null) "${Words.title(e)}. Tessera saw the change on ${java.text.SimpleDateFormat("EEEE", java.util.Locale.getDefault()).format(java.util.Date(e.at))}." else "No app gained or lost access in the last 7 days.", l.t.body, Modifier.padding(vertical = 18.dp), mute)
        } }, bottom = { Press({ nav.sheet = Sheet.Report }, Modifier.fillMaxWidth().heightIn(min = 64.dp), if (inv) 16.dp else 34.dp, 20.dp, fill = if (m) Look.DEEP else if (inv) ink else l.c.primary) { Txt("Save a report", l.t.title.at(18), color = if (m) Color(0xFFF0FAF9) else if (inv) bg!! else l.c.onPrimary) } })
}

// ---------- Settings ----------
@Composable fun Settings() {
    val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.prefs
    Scroller { put {
        val nudge = Modifier.offset(x = (-8).dp); Box(Modifier.padding(top = LocalBars.current.top + 6.dp)) { RoundIcon(Icon.BACK, "Back", { nav.pop() }, nudge) }; Head("Settings", l.t.display, Modifier.padding(top = 4.dp, bottom = 22.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 16.dp else 30.dp)).background(if (l.isDay) l.c.panel else l.c.hero).then(if (l.isDay) Modifier.border(1.dp, l.c.edge, RoundedCornerShape(30.dp)) else Modifier).padding(18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { if (l.isGrid) Glyph(Icon.CLOUD_OFF, 36.dp, l.c.onHero) else Mark(56.dp, Access.CAMERA, Icon.CLOUD_OFF); Column { Txt("Nothing leaves this phone", l.t.title.at(18), color = l.c.onHero); Txt("Tessera has no internet permission.", l.t.small, color = l.c.mutedHero) } }
        Section("Design")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { for (d in Design.entries) { val on = s.design == d
            // The name under the picture picks the design too.
            Column(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { s.change(p.copy(design = d.name)) }.semantics(true) { selected = on; contentDescription = "${d.title} design" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().border(3.dp, if (on) l.c.ink else Color.Transparent, RoundedCornerShape(25.dp)).padding(6.dp).clip(RoundedCornerShape(20.dp))) { Thumb(d, l.dark, Modifier.fillMaxWidth().aspectRatio(112f / 158f)) }
                Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { if (on) Glyph(Icon.CHECK_CIRCLE, 18.dp); Txt(d.title, l.t.title.at(15), max = 1) } } } }
        Txt("Changes the whole app at once, widgets included.", l.t.small, Modifier.padding(horizontal = 6.dp, vertical = 14.dp), l.c.muted)
        Choice(listOf("System", "Light", "Dark"), listOf("SYSTEM", "LIGHT", "DARK").indexOf(p.theme).coerceAtLeast(0)) { s.change(p.copy(theme = listOf("SYSTEM", "LIGHT", "DARK")[it])) }; Spacer(Modifier.height(10.dp))
        Group(if (s.canMatch) switchRow("Wallpaper colours", "Buttons and highlights match your phone", p.wallpaper) { s.change(p.copy(wallpaper = it)) } else null, switchRow("Calmer motion", "Less bounce and movement", p.calm) { s.change(p.copy(calm = it)) })
        Section("Clean-up and widgets"); Group(row({ Mark(44.dp, Access.CONTACTS, Icon.CLEAN) }, "Clean-up settings", "What Optimize looks for, and the bin", { nav.go(Page.CleanRules) }), row({ Mark(44.dp, Access.NEARBY, Icon.WIDGETS) }, "Widgets", "Four to choose from", { nav.go(Page.Widgets) }))
        Section("Alerts"); if (!s.notifications) { Note(Icon.BELL, "Alerts are off", "Android isn’t letting Tessera notify you.", hot = true) { Link("Turn on alerts", { s.host.askForNotifications() }) }; Spacer(Modifier.height(10.dp)) }
        AlertSwitches(s); Spacer(Modifier.height(10.dp))
        Group(row({ Mark(44.dp, Access.MICROPHONE, Icon.BELL) }, "Watch rules", s.rules.count { it.on }.let { if (it == 0) "None on" else Words.plural(it, "rule") + " on" }, { nav.go(Page.Rules) }), row({ Mark(44.dp, Access.CONTACTS, Icon.SCHEDULE) }, "How often Tessera checks", s.phone?.let { "Last check ${Words.ago(it.checkedAt, s.now)}" }, { nav.go(Page.Checks) }), row({ Mark(44.dp, Access.CAMERA, Icon.CALENDAR) }, "Your week in apps", "The last 7 days", { nav.go(Page.Weekly) }))
        Section("Your data")
        Group(row({ Mark(44.dp, Access.PHOTOS, Icon.VERIFIED) }, "Trusted apps", s.phone?.kept?.size?.let { if (it == 0) "None yet" else Words.plural(it, "app") }, { nav.go(Page.Trusted) }), row({ Mark(44.dp, Access.NEARBY, Icon.SHARE) }, "Save a report", "PDF or spreadsheet", { nav.sheet = Sheet.Report }), row({ Mark(44.dp, Access.SMS, Icon.REMOVE) }, "Delete history", "Start again from today", { nav.sheet = Sheet.Wipe }))
        Section("About"); Group(row({ Mark(44.dp, icon = Icon.INFO, shade = Shade.QUIET) }, "Tessera ${s.version}", "Fonts and icons used, and their licences", { nav.go(Page.Licences) }))
    } }
}
@Composable fun Trusted() { val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return; val k = p.kept.keys.mapNotNull { p.apps[it] }.sortedBy { it.label.lowercase() }
    Scroller { put { Title("Trusted apps", "These stay quiet until they gain something new."); if (k.isEmpty()) Card(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) { Mark(92.dp, icon = Icon.VERIFIED, shade = Shade.GOOD); Txt("None yet", l.t.title, Modifier.padding(top = 18.dp)); Txt("When you choose “Keep it” on an app, it appears here.", l.t.small, color = l.c.muted, align = TextAlign.Center) } }
        else Group(*k.map { a -> row({ AppIcon(a.pkg, a.label) }, a.label, "You chose to keep it", { nav.go(Page.OneApp(a.pkg)) }) }.toTypedArray()) } } }
@Composable fun Checks() { val l = look; val (s, nav) = LocalHere.current.let { it.s to it.nav }; val p = s.phone ?: return
    Scroller { put { Title("How often Tessera checks"); val hero = if (l.isDay) l.c.panel else l.c.hero
        Column(Modifier.fillMaxWidth().panel(RoundedCornerShape(if (l.isGrid) 16.dp else 34.dp), hero).padding(22.dp)) { Txt("Last check", l.t.body, color = l.c.mutedHero); Txt(if (s.checking) "Checking now" else Words.ago(p.checkedAt, s.now).replaceFirstChar { it.uppercase() }, l.t.number.at(40, 1.2), color = l.c.onHero); Txt("Every 15 minutes at best, when Android allows it", l.t.small, Modifier.padding(top = 4.dp, bottom = 16.dp), l.c.mutedHero); Action("Check now", { s.host.check() }, Modifier.fillMaxWidth(), if (l.isDay) Tone.PRIMARY else Tone.ON_HERO, icon = Icon.REFRESH) }
        Txt("To save battery, Android decides when apps may run. An alert can come minutes after a change, or hours later if you rarely open Tessera.", l.t.body, Modifier.padding(horizontal = if (l.isGrid) 0.dp else 6.dp, vertical = 20.dp)); Section("Keep checks regular")
        Group(row({ Mark(46.dp, Access.NEARBY, Icon.WIDGETS) }, "Add a widget", "Android rests apps with a widget less", { nav.go(Page.Widgets) }), row({ Mark(46.dp, Access.ACTIVITY, Icon.BATTERY) }, "Allow unrestricted battery", "Choose it on Android’s own screen", { s.host.open(Place.BATTERY) })) } } }
@Composable fun Licences() { val l = look; Scroller { put { Title("Made with"); Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { for ((t, b) in listOf("Hanken Grotesk, Geist and Mona Sans" to "Three typefaces under the SIL Open Font License 1.1. Tessera’s copy of Mona Sans is trimmed and renamed, as that licence asks. The full texts are inside the app.", "Material Symbols by Google" to "Icons under the Apache License 2.0.", "Jetpack Compose and Kotlin" to "By Google and JetBrains, under the Apache License 2.0.")) Card(Modifier.fillMaxWidth()) { Txt(t, l.t.title); Txt(b, l.t.small, Modifier.padding(top = 4.dp), l.c.muted) } } } } }
