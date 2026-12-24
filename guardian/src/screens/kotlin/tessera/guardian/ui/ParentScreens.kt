package tessera.guardian.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tessera.core.Access
import tessera.guard.Link
import tessera.guard.Parent
import tessera.guard.Say
import tessera.guard.Sign
import tessera.guard.Role
import tessera.guard.Sent
import tessera.ui.*

// ---------- Which phone is this? ----------
@Composable fun Start() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val m = l.isMosaic; val ink = if (m) l.c.onHero else l.c.ink
    Stage(Sky.WARM, if (m) l.c.hero else null, darkTop = if (m) true else null, top = {
        Row(Modifier.padding(start = LocalSide.current, top = LocalBars.current.top + 26.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Logo(); Txt("Tessera Guardian", l.t.h2.at(19), color = ink) }
        Box(Modifier.fillMaxWidth().padding(top = 44.dp, bottom = 20.dp).clearAndSetSemantics { }, Alignment.Center) { Pair(118.dp) }
    }, bottom = {
        Head("Look out for each other", l.t.display, Modifier.padding(bottom = 12.dp), ink); Txt("A parent’s phone tells the family when something needs them. The parent decides what it tells.", l.t.body.at(17), Modifier.padding(bottom = 24.dp), if (m) l.c.mutedHero else l.c.muted)
        Action("I look out for someone", { s.change(s.setup.copy(role = Role.FAMILY)); nav.go(GPage.FamilyStart) }, Modifier.fillMaxWidth(), if (m) Tone.ON_HERO else Tone.PRIMARY, big = true); Spacer(Modifier.height(10.dp))
        Action("My family looks out for me", { s.change(s.setup.copy(role = Role.PARENT)); nav.go(GPage.Join) }, Modifier.fillMaxWidth(), if (m) Tone.ON_HERO_SOFT else Tone.SOFT, big = true)
    })
}
/** Two phones that stay in touch, drawn in each design's own way. */
@Composable fun Pair(z: Dp) { val l = look; Row(horizontalArrangement = Arrangement.spacedBy(if (l.isGrid) 14.dp else (-22).dp), verticalAlignment = Alignment.CenterVertically) { when (l.design) {
    Design.DAYLIGHT -> { Orb(z * 1.24f, Sun.WARM) { Glyph(Icon.HEART, z * .44f, Color(0xFF11161D)) }; Orb(z, Sun.BLUE) { Glyph(Icon.CALL, z * .38f, Color(0xFF11161D)) } }
    Design.GRID -> { Box(Modifier.size(z * 1.1f).clip(RoundedCornerShape(26.dp)).background(l.c.ink), Alignment.Center) { Glyph(Icon.HEART, z * .5f, l.c.bg) }; Box(Modifier.size(z * 1.1f).clip(RoundedCornerShape(26.dp)).background(l.c.soft), Alignment.Center) { Glyph(Icon.CALL, z * .5f, l.c.ink) } }
    Design.MOSAIC -> { Mark(z * 1.3f, Access.MICROPHONE, Icon.HEART, part = .4f); Mark(z * 1.06f, Access.CAMERA, Icon.CALL, part = .4f) } } } }

// ---------- Joining ----------
@Composable fun Join() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; var text by rememberSaveable { mutableStateOf("") }; val link = Link.find(text); val i = s.invite
    LaunchedEffect(i) { if (i is Invite.Found) nav.go(GPage.Agree) }
    Stage(typing = true, top = { TopBar({ nav.pop() }); Column(Modifier.padding(horizontal = LocalSide.current)) { Head("Type the code you were given", l.t.h1, Modifier.padding(bottom = 10.dp)); Lead("Someone in your family made it in this app on their phone. You can paste their whole message.")
        Field(text, "Code", { text = it }, code = true, max = 600); Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Action("Paste", { s.host.paste()?.let { text = it; s.invite = Invite.None } }, small = true, icon = Icon.PASTE); if (text.isNotEmpty()) Action("Clear", { text = ""; s.invite = Invite.None }, small = true) }
        when { i is Invite.NotFound -> { Spacer(Modifier.height(16.dp)); Note(Icon.WARN, "No invitation has this code", "Check it with the person who gave it to you.", hot = true) }; i is Invite.Used -> { Spacer(Modifier.height(16.dp)); Note(Icon.WARN, "This code was already used", "A code works for one phone. Ask for a new one.", hot = true) }; i is Invite.NoNet -> { Spacer(Modifier.height(16.dp)); Note(Icon.CLOUD_OFF, if (s.hasService) "No connection" else "The alert service isn’t running yet", if (s.hasService) "Check the internet on this phone and try again." else "Two phones can’t be joined until it is.", hot = true) }
            text.filter { it.isLetterOrDigit() }.length >= Link.LENGTH && link == null -> Small("That isn’t a whole code yet. It has 16 letters and numbers.") } } },
        bottom = { Action(if (i is Invite.Looking) "Looking" else "Continue", { if (link != null) s.host.lookUp(text) }, Modifier.fillMaxWidth(), if (link == null) Tone.SOFT else Tone.PRIMARY, big = true) })
}

@Composable fun Agree() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val i = s.invite as? Invite.Found; var name by rememberSaveable { mutableStateOf(s.setup.name) }; val who = i?.name ?: ""
    Scroller { wide { TopBar({ s.invite = Invite.None; nav.pop() }) }; put { Head("$who wants to look out for you", l.t.h1, Modifier.padding(bottom = 10.dp)); Lead("You choose what $who hears about. You can change it, pause it or stop at any time.")
        Txt("What does $who call you?", l.t.title, Modifier.padding(bottom = 8.dp)); Field(name, "Your name", { name = it }, max = 30)
        Section("$who is told when"); ShareRows(s)
        Section("$who never sees"); Card { Txt("Where you are, your messages, your photos, your contacts, or what you do on your phone.", l.t.body) }
        Small("Your phone will show a small notice for as long as this is on. The notes are locked on your phone, and only $who’s phone can open them.")
        Action("I agree, start", { if (name.isBlank()) s.message = "Type your name first" else { s.host.join(name.trim()); nav.start(GPage.ParentHome); nav.go(GPage.Allow) } }, Modifier.fillMaxWidth().padding(top = 6.dp), Tone.PRIMARY, big = true); Action("No, thank you", { s.invite = Invite.None; nav.start(GPage.Start) }, Modifier.fillMaxWidth(), Tone.PLAIN) } }
}

/** One switch for each thing that is ever told. */
@Composable private fun ShareRows(s: GState) { val x = s.sharing
    Group(switchRow("My battery runs low", "At ${x.batteryAt}%", x.battery, { Mark(46.dp, Access.CAMERA, Icon.LOW) }) { s.change(x.copy(battery = it)) },
        switchRow("I haven’t used my phone", "For ${GWords.hours(x.unusedHours)}", x.unused, { Mark(46.dp, Access.LOCATION, Icon.HOURGLASS) }) { s.change(x.copy(unused = it)) },
        switchRow("An unknown number calls", signs(x.callRules.on), x.calls, { Mark(46.dp, Access.MICROPHONE, Icon.CALL) }) { s.change(x.copy(calls = it)) },
        switchRow("I install an app from a file", "Not from an app store", x.fileApps, { Mark(46.dp, Access.PHOTOS, Icon.INSTALL) }) { s.change(x.copy(fileApps = it)) },
        switchRow("An app can read my screen", "Scammers ask for this", x.screenApps, { Mark(46.dp, Access.SMS, Icon.ACCESSIBILITY) }) { s.change(x.copy(screenApps = it)) },
        switchRow("How my phone is", "Battery, last used, and that it’s on", x.status, { Mark(46.dp, Access.CONTACTS, Icon.HEART) }) { s.change(x.copy(status = it)) }) }
private fun signs(on: Set<Sign>) = if (Sign.UNKNOWN in on) "Anyone not in your contacts" else Words.join(listOfNotNull("other countries".takeIf { Sign.ABROAD in on }, "hidden numbers".takeIf { Sign.HIDDEN in on }, "unconfirmed ones".takeIf { Sign.FAILED in on })).replaceFirstChar { it.uppercase() }.ifEmpty { "Nothing picked" }

// ---------- What Android has to allow ----------
@Composable fun Allow() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val a = s.allowed; val x = s.sharing
    @Composable fun one(ok: Boolean, i: Icon, c: Access, t: String, b: String, ask: Ask) = Card(Modifier.padding(bottom = 10.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Mark(52.dp, c, if (ok) Icon.CHECK else i, if (ok) Shade.GOOD else Shade.ACCESS); Column(Modifier.weight(1f)) { Txt(t, l.t.title.at(18)); Txt(b, l.t.body.at(15), Modifier.padding(top = 2.dp), l.c.muted); if (!ok) Action("Allow", { s.host.ask(ask) }, Modifier.padding(top = 12.dp), Tone.PRIMARY, small = true) } } }
    val ready = a.notices && (a.usage || !(x.unused || x.status)) && (a.calls || !x.calls || !a.hasCalls)
    Scroller { wide { TopBar({ if (nav.canGoBack) nav.pop() else nav.start(GPage.ParentHome) }) }; put { Head(if (ready) "Your phone is ready" else "Let your phone help", l.t.h1, Modifier.padding(bottom = 10.dp)); Lead(if (ready) "Everything you switched on works." else "Android asks you about each of these.")
        one(a.notices, Icon.BELL, Access.CAMERA, "Show notices", "So a warning can appear, and you always see that this is on.", Ask.NOTICES)
        if (x.calls && a.hasCalls) { one(a.calls, Icon.CALL, Access.MICROPHONE, "Check unknown calls", "Pick Tessera Guardian as the caller ID and spam app.${if (a.strangersOnly) " It sees unknown numbers only, never your calls with people in your contacts." else " It sees the number of each call that comes in, and nothing else."}", Ask.CALLS)
            if (a.calls) one(a.overlay, Icon.WARN, Access.PHOTOS, "Warn on top of the call", "Shows the warning over the ringing screen, where you can’t miss it.", Ask.OVERLAY) }
        if (x.unused || x.status) one(a.usage, Icon.SCHEDULE, Access.LOCATION, "See when the phone was last used", "Find Tessera Guardian in the list and turn it on. It reads the time, not what you did.", Ask.USAGE)
        one(a.battery, Icon.BATTERY, Access.CONTACTS, "Keep working in the background", "Tap Battery, then Unrestricted. Some phones stop helpful apps to save power.", Ask.BATTERY)
        Action(if (ready) "Done" else "Do the rest later", { nav.start(GPage.ParentHome) }, Modifier.fillMaxWidth().padding(top = 8.dp), if (ready) Tone.PRIMARY else Tone.SOFT, big = true) } }
}

// ---------- The parent's own screen ----------
@Composable fun ParentHome() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val names = Words.join(s.kin.map { it.name }); val last = s.sent.firstOrNull { it.note.say == Say.CALL_ME && s.now - it.note.at < 3_600_000 }; val a = s.allowed; val x = s.sharing
    val missing = !a.notices || (!a.usage && (x.unused || x.status)) || (!a.calls && x.calls && a.hasCalls)
    Scroller(Sky.CLEAR) { put {
        Row(Modifier.fillMaxWidth().padding(top = LocalBars.current.top + 14.dp, bottom = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Logo(); Txt("Guardian", l.t.h2.at(19)) }; RoundIcon(Icon.SETTINGS, "Settings", { nav.go(GPage.Looks) }, filled = true) }
        if (s.kin.isEmpty()) { Head("Nobody is connected", l.t.h1, Modifier.padding(top = 20.dp, bottom = 10.dp)); Lead("Ask someone in your family for a code."); Action("I have a code", { nav.go(GPage.Join) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true); return@put }
        BigButton(s.setup.button, "Tells $names to call you") { s.host.callMe() }
        if (last != null) { val k = s.kin.firstOrNull { it.phone.isNotEmpty() }
            Note(when (last.state) { Sent.State.WAITING -> Icon.CLOUD_OFF; else -> Icon.CHECK_CIRCLE }, when (last.state) { Sent.State.WAITING -> "Not sent yet"; Sent.State.SENT -> "Sent ${GWords.at(last.note.at, s.now)}"; Sent.State.SEEN -> "$names has seen it" }, when (last.state) { Sent.State.WAITING -> if (s.hasService) "There is no internet. It goes as soon as there is." else "The alert service isn’t running yet."; Sent.State.SENT -> "$names will get it on their phone."; Sent.State.SEEN -> "Sent ${GWords.at(last.note.at, s.now)}" }, hot = last.state == Sent.State.WAITING) { if (k != null) Link("Call ${k.name} now", { s.host.dial(k.phone) }, icon = Icon.CALL) } }
        else Txt("One tap, and $names ${if (s.kin.size == 1) "gets" else "get"} a message to call you.", l.t.body, Modifier.fillMaxWidth().padding(horizontal = 12.dp), l.c.muted, align = TextAlign.Center)
        if (s.isPaused()) { Spacer(Modifier.height(18.dp)); Note(Icon.PAUSE, "Paused", if (s.pausedUntil == Parent.FOREVER) "$names ${if (s.kin.size == 1) "hears" else "hear"} nothing until you turn it on." else "Until ${s.pausedUntil?.let { GWords.at(it, s.now).removePrefix("at ") }}.") { Link("Turn it on now", { s.host.pause(null) }, icon = Icon.PLAY) } }
        if (missing) { Spacer(Modifier.height(18.dp)); Note(Icon.WARN, "Something still needs you", "Your phone hasn’t allowed everything you switched on.", hot = true) { Link("Show me", { nav.go(GPage.Allow) }) } }
        Section("$names ${if (s.kin.size == 1) "is" else "are"} told when"); ShareRows(s)
        Action("Change the details", { nav.go(GPage.Shares) }, Modifier.fillMaxWidth().padding(top = 12.dp), icon = Icon.TUNE)
        Section("You’re in charge")
        Group(row({ Mark(46.dp, Access.CONTACTS, Icon.HISTORY) }, "What was sent", s.sent.firstOrNull()?.let { "Last ${GWords.at(it.note.at, s.now)}" } ?: "Nothing yet", { nav.go(GPage.SentLog) }),
            if (s.isPaused()) null else row({ Mark(46.dp, Access.CAMERA, Icon.PAUSE) }, "Pause", "For an hour, a day or longer", { nav.go(GPage.Pause) }),
            row({ Mark(46.dp, Access.LOCATION, Icon.HOME) }, "Simple home screen", if (s.setup.homeOn) "On" else "Big buttons for the few apps you use", { nav.go(GPage.HomeSetup) }),
            row({ Mark(46.dp, Access.NEARBY, Icon.WIDGETS) }, "Put the button on my home screen", null, { s.host.addWidget() }),
            row({ Mark(46.dp, Access.PHOTOS, Icon.ADD) }, "Add another person", "With a code from their phone", { nav.go(GPage.Join) }))
        Section("Connected to"); Group(*s.kin.map { k -> row({ Mark(46.dp, Access.MICROPHONE, Icon.PERSON) }, k.name, "Tap Stop to end this for good", null) { Action("Stop", { s.host.leave(k) }, small = true) } }.toTypedArray())
    } }
}
/** The one thing on this screen that has to work without thinking. */
@Composable fun BigButton(text: String, says: String, z: Dp = 232.dp, press: () -> Unit) { val l = look; val shape = if (l.isGrid) RoundedCornerShape(40.dp) else CircleShape; val tile = Tile.of(Access.CONTACTS); val c = l.of(Access.CONTACTS)
    Box(Modifier.fillMaxWidth().padding(vertical = 22.dp), Alignment.Center) { Press(press, Modifier.size(z).semantics { contentDescription = "$text. $says" }.then(if (l.isMosaic) Modifier.drawBehind { drawPath(tile.path(size), c) } else Modifier), if (l.isGrid) 40.dp else z / 2, if (l.isGrid) 40.dp else z / 2, fill = when (l.design) { Design.DAYLIGHT -> Color.Transparent; Design.GRID -> l.c.ink; Design.MOSAIC -> Color.Transparent }) {
        if (l.isDay) Orb(z, Sun.CALM) { }
        val ink = if (l.isGrid) l.c.bg else if (l.isMosaic) Look.DEEP else Color(0xFF11161D); Column(Modifier.padding(horizontal = 22.dp).clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) { Glyph(Icon.CALL, z * .27f, ink); Txt(text, l.t.h1.at(if (text.length > 9) 24 else 31), Modifier.padding(top = 8.dp), ink, 2, TextAlign.Center) } } } }

@Composable fun Shares() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val x = s.sharing
    @Composable fun pick(label: String, o: List<Pair<String, Int>>, at: Int, on: (Int) -> Unit) { Txt(label, l.t.title, Modifier.padding(start = if (l.isGrid) 0.dp else 6.dp, top = 18.dp, bottom = 10.dp)); Choice(o.map { it.first }, o.indexOfFirst { it.second == at }) { on(o[it].second) } }
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("The details", l.t.h1, Modifier.padding(bottom = 4.dp))
        pick("Battery counts as low at", listOf("10%" to 10, "15%" to 15, "20%" to 20, "30%" to 30), x.batteryAt) { s.change(x.copy(batteryAt = it)) }
        pick("Tell them when I haven’t used my phone for", listOf("6 h" to 6, "8 h" to 8, "12 h" to 12, "18 h" to 18, "24 h" to 24), x.unusedHours) { s.change(x.copy(unusedHours = it)) }; Small("Pick more hours than you sleep, or a long night will count.")
        Section("Unknown calls"); Group(row({ Mark(46.dp, Access.MICROPHONE, Icon.CALL) }, "Which calls count", signs(x.callRules.on), { nav.go(GPage.CallShares) }))
        Section("Apps"); Group(switchRow("Every new app", "Also from an app store", x.everyApp, { Mark(46.dp, Access.PHOTOS, Icon.APPS) }) { s.change(x.copy(everyApp = it)) })
        Section("The big button"); val words = listOf("Call me", "Help", "Please call"); Choice(words, words.indexOf(s.setup.button)) { s.change(s.setup.copy(button = words[it])) }; Spacer(Modifier.height(10.dp)); Field(s.setup.button, "Your own words", { s.change(s.setup.copy(button = it)) }, max = 18); Small("These words are on the button here, on the widget and on the simple home screen.") } }
}
@Composable fun CallShares() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val x = s.sharing; val r = x.callRules
    fun set(q: tessera.guard.CallRules) = s.change(x.copy(callRules = q))
    fun flip(k: Sign) = set(r.copy(on = if (k in r.on) r.on - k else r.on + k))
    val only = s.allowed.strangersOnly; val all = only && Sign.UNKNOWN in r.on
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("Unknown calls", l.t.h1, Modifier.padding(bottom = 8.dp))
        Lead(if (only) "People in your contacts never count, and Android doesn’t show their calls to this app." else "On this version of Android, calls from people in your contacts count too.")
        Group(switchRow("From another country", null, all || Sign.ABROAD in r.on, { Mark(46.dp, Access.LOCATION, Icon.GLOBE) }) { if (!all) flip(Sign.ABROAD) }, switchRow("With a hidden number", null, all || Sign.HIDDEN in r.on, { Mark(46.dp, Access.SMS, Icon.HIDDEN) }) { if (!all) flip(Sign.HIDDEN) },
            switchRow("The network couldn’t confirm", "Not every network checks", all || Sign.FAILED in r.on, { Mark(46.dp, Access.PHOTOS, Icon.WARN) }) { if (!all) flip(Sign.FAILED) }, if (only) switchRow("Anyone not in my contacts", "Every unknown number", all, { Mark(46.dp, Access.MICROPHONE, Icon.PERSON) }) { flip(Sign.UNKNOWN) } else null)
        Section("While it rings"); Group(switchRow("Warn me on the screen", "So you think twice before you answer", r.warn, { Mark(46.dp, Access.CAMERA, Icon.WARN) }) { set(r.copy(warn = it)) }, switchRow("Don’t ring for these calls", "They still show up as missed calls", r.silence, { Mark(46.dp, Access.NEARBY, Icon.SILENT) }) { set(r.copy(silence = it)) })
        Small("Nobody can tell for certain that a call is a scam. This shows what is known about the number. Calls inside WhatsApp can’t be seen by any other app.") } }
}
@Composable fun SentLog() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("What was sent", l.t.h1, Modifier.padding(bottom = 8.dp)); Lead("Everything that left this phone."); if (s.sent.isEmpty()) Card { Txt("Nothing yet.", l.t.body, color = l.c.muted) } }
        val days = s.sent.groupBy { Words.day(it.note.at, s.now) }; for ((d, list) in days) { put { Section(d) }; many(list, { it.note.id + it.to }) { x, a, b -> Item(a, b) { Mark(44.dp, tint(x.note.say), icon(x.note.say)); Lines(GWords.title(x.note, "You").let { t -> when (x.note.say) { Say.STATUS -> "${x.note["battery"]?.let { "Battery $it%" } ?: "Battery unknown"}${x.note["used"]?.toLongOrNull()?.let { ", last used ${GWords.at(it, s.now)}" } ?: ""}"; Say.CALL_ME -> "You asked for a call"; Say.LOW -> "Your battery was at ${x.note["battery"]}%"; Say.UNUSED -> "You hadn’t used your phone for ${GWords.hours(x.note["hours"]?.toIntOrNull() ?: 0)}"; Say.APP -> if (x.note["why"] == "screen") "${x.note["app"]} can read your screen" else "You installed ${x.note["app"]}"; else -> t } },
            "To ${x.to}, ${Words.time(x.note.at)}, ${when (x.state) { Sent.State.WAITING -> "waiting for internet"; Sent.State.SENT -> "sent"; Sent.State.SEEN -> "seen" }}") } } } }
}
fun icon(s: Say) = when (s) { Say.CALL_ME -> Icon.CALL; Say.CALL -> Icon.WARN; Say.LOW -> Icon.LOW; Say.UNUSED -> Icon.HOURGLASS; Say.APP -> Icon.INSTALL; Say.STATUS -> Icon.HEART; Say.PAUSED -> Icon.PAUSE; Say.RESUMED -> Icon.PLAY; Say.LEFT -> Icon.CLOSE; else -> Icon.PERSON }
fun tint(s: Say) = when (s) { Say.CALL_ME -> Access.CONTACTS; Say.CALL -> Access.MICROPHONE; Say.LOW -> Access.CAMERA; Say.UNUSED -> Access.LOCATION; Say.APP -> Access.PHOTOS; Say.STATUS -> Access.CONTACTS; else -> Access.SMS }

@Composable fun PausePage() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val names = Words.join(s.kin.map { it.name }); fun go(until: Long) { s.host.pause(until); nav.pop() }
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("Pause for how long?", l.t.h1, Modifier.padding(bottom = 8.dp)); Lead("$names sees that you paused, and nothing else until it ends. The big button still works.")
        for ((t, h) in listOf("1 hour" to 1, "8 hours" to 8, "1 day" to 24, "1 week" to 168)) { Action(t, { go(s.now + h * 3_600_000L) }, Modifier.fillMaxWidth(), big = true); Spacer(Modifier.height(10.dp)) }
        Action("Until I turn it on", { go(Parent.FOREVER) }, Modifier.fillMaxWidth(), big = true) } }
}

// ---------- The simple home screen ----------
@Composable fun HomeSetup() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val on = s.setup.homeApps; val map = s.apps.associateBy { it.pkg }
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("Simple home screen", l.t.h1, Modifier.padding(bottom = 8.dp)); Lead("Big buttons for the apps you use, the time, and the ${s.setup.button} button. Your old home screen stays on the phone.")
        Action(if (s.setup.homeOn) "Go back to my old home screen" else "Use it", { s.host.ask(Ask.HOME) }, Modifier.fillMaxWidth(), if (s.setup.homeOn) Tone.SOFT else Tone.PRIMARY, big = true)
        Section("Apps on it", "${on.size} of 8"); if (on.isNotEmpty()) Group(*on.mapNotNull { map[it] }.map { a -> row({ AppIcon(a.pkg, a.label) }, a.label, null, null) { RoundIcon(Icon.UP, "Move ${a.label} up", { val i = on.indexOf(a.pkg); if (i > 0) s.change(s.setup.copy(homeApps = on.toMutableList().also { it.removeAt(i); it.add(i - 1, a.pkg) })) }); RoundIcon(Icon.REMOVE, "Take ${a.label} off", { s.change(s.setup.copy(homeApps = on - a.pkg)) }) } }.toTypedArray())
        Section("Add an app") }
        many(s.apps.filter { it.pkg !in on }, { it.pkg }) { a, f, z -> Item(f, z, onClick = { if (on.size < 8) s.change(s.setup.copy(homeApps = on + a.pkg)) else s.message = "Eight is the most. Take one off first." }) { AppIcon(a.pkg, a.label); Lines(a.label); Glyph(Icon.ADD, 24.dp, l.c.muted) } } }
}
/** The home screen itself: the time, the big button, and up to eight apps. */
@Composable fun SimpleHome(s: GState, battery: Int?, open: (String) -> Unit, more: () -> Unit) { val l = look
    Box(Modifier.fillMaxSize().sky(l, Sky.WARM)) { val side = LocalSide.current; val bars = LocalBars.current
        Column(Modifier.fillMaxSize().padding(start = side, end = side, top = bars.top + 14.dp, bottom = bars.bottom + 10.dp), Arrangement.SpaceBetween) {
            Column { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) { Column { Txt(Words.time(s.now), l.t.number.at(56, 1.0), max = 1); Txt(GWords.today(s.now), l.t.title.at(19), color = l.c.muted) }; if (battery != null) Column(horizontalAlignment = Alignment.End) { Glyph(if (battery <= 20) Icon.LOW else Icon.BATTERY, 28.dp, if (battery <= 20) l.c.hot else l.c.ink); Txt("$battery%", l.t.title.at(17), color = if (battery <= 20) l.c.hot else l.c.ink) } } }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { for (r in s.setup.homeApps.mapNotNull { p -> s.apps.firstOrNull { it.pkg == p } }.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { for (a in r) Press({ open(a.pkg) }, Modifier.weight(1f).height(if (s.setup.homeApps.size > 6) 92.dp else 116.dp), l.round, fill = if (l.isGrid) l.c.soft else l.c.panel, border = if (l.isDay) l.c.edge else Color.Transparent) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { AppIcon(a.pkg, a.label, if (s.setup.homeApps.size > 6) 42.dp else 54.dp); Txt(a.label, l.t.title.at(17), max = 1) } }; if (r.size == 1) Spacer(Modifier.weight(1f)) } }
            Column { Press({ s.host.callMe() }, Modifier.fillMaxWidth().height(96.dp), if (l.isGrid) 20.dp else 48.dp, 26.dp, fill = if (l.isMosaic) l.of(Access.CONTACTS) else l.c.primary) { val ink = if (l.isMosaic) Look.DEEP else l.c.onPrimary; Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Glyph(Icon.CALL, 38.dp, ink); Txt(s.setup.button, l.t.h1.at(28), color = ink, max = 1) } }
                Box(Modifier.fillMaxWidth().padding(top = 6.dp), Alignment.Center) { Link("All apps", more) } } } } }

/** Every app, by name, behind "All apps". */
@Composable fun AllApps(s: GState, open: (String) -> Unit, back: () -> Unit) { Scroller { wide { TopBar(back) }; put { Head("All apps", look.t.h1, Modifier.padding(bottom = 12.dp)) }; many(s.apps, { it.pkg }) { a, f, z -> Item(f, z, onClick = { open(a.pkg) }) { AppIcon(a.pkg, a.label); Lines(a.label) } } } }
