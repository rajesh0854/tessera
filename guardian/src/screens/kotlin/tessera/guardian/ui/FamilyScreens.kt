package tessera.guardian.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tessera.core.Access
import tessera.guard.Note as Line
import tessera.guard.Parent
import tessera.guard.Say
import tessera.guard.Link as Tie
import tessera.guard.Role
import tessera.guard.Ward
import tessera.ui.*

@Composable fun FamilyStart() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; var name by rememberSaveable { mutableStateOf(s.setup.name) }; var phone by rememberSaveable { mutableStateOf(s.setup.phone) }
    Stage(typing = true, top = { TopBar({ nav.pop() }); Column(Modifier.padding(horizontal = LocalSide.current)) { Head("How will they know it’s you?", l.t.h1, Modifier.padding(bottom = 10.dp)); Lead("Your parent sees your name when they join. Your number is for the call button on their phone.")
        Field(name, "Your name", { name = it }, max = 30); Spacer(Modifier.height(10.dp)); Field(phone, "Your phone number, if you like", { phone = it }, phone = true, max = 20)
        Section("How it works"); Group(row({ Mark(46.dp, Access.CAMERA, Icon.KEY) }, "You make a code", "And give it to your parent."), row({ Mark(46.dp, Access.CONTACTS, Icon.HAND) }, "Your parent agrees", "They choose what you hear about, and can stop."), row({ Mark(46.dp, Access.MICROPHONE, Icon.BELL) }, "Your phone tells you", "When something needs you.")) } },
        bottom = { Action("Continue", { if (name.isBlank()) s.message = "Type your name first" else { s.change(s.setup.copy(name = name.trim(), phone = phone.trim())); nav.start(GPage.FamilyHome) } }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true) })
}

@Composable fun UnlockPage() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val m = l.isMosaic; val ink = if (m) l.c.onHero else l.c.ink; val mute = if (m) l.c.mutedHero else l.c.muted
    LaunchedEffect(s.unlock) { if (s.unlock == Unlock.UNLOCKED) { nav.pop(); nav.go(GPage.NewWard) } }
    Stage(Sky.WARM, if (m) l.c.hero else null, darkTop = if (m) true else null, top = { TopBar({ nav.pop() }, color = ink); Box(Modifier.fillMaxWidth().padding(vertical = 26.dp), Alignment.Center) { Pair(88.dp) }
        Column(Modifier.padding(horizontal = LocalSide.current)) { Head("Pay once, keep it", l.t.display, Modifier.padding(bottom = 12.dp), ink); Txt("One payment unlocks Guardian on your phone, for up to four parents. There is no subscription, and your parent’s phone is free.", l.t.body.at(17), Modifier.padding(bottom = 18.dp), mute)
            for (t in listOf("Call me button and scam call warnings", "Battery, quiet phone and new app alerts", "A widget with how they are")) Row(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp)) { Glyph(Icon.CHECK, 24.dp, ink); Txt(t, l.t.title, color = ink) } } },
        bottom = { when (s.unlock) { Unlock.PENDING -> Txt("Google Play is still waiting for your payment. This opens by itself once it arrives.", l.t.body, Modifier.padding(bottom = 14.dp), ink)
                else -> if (s.price == null) Txt("Google Play doesn’t offer the unlock on this phone yet.", l.t.small, Modifier.padding(bottom = 12.dp), mute) }
            if (s.price != null && s.unlock != Unlock.PENDING) Action("Unlock for ${s.price}", { s.host.buy() }, Modifier.fillMaxWidth(), if (m) Tone.ON_HERO else Tone.PRIMARY, big = true)
            if (s.testBuild) { Spacer(Modifier.height(8.dp)); Action("Test build: unlock without paying", { s.host.unlockForTest() }, Modifier.fillMaxWidth(), if (m) Tone.ON_HERO_SOFT else Tone.SOFT, big = true) }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(8.dp)) { Press({ s.host.restore() }, Modifier.weight(1f).height(52.dp), 26.dp) { Txt("I already paid", l.t.title, color = ink) }; Press({ nav.go(GPage.Example) }, Modifier.weight(1f).height(52.dp), 26.dp) { Txt("See an example", l.t.title, color = ink) } } })
}

@Composable fun NewWard() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; var name by rememberSaveable { mutableStateOf("") }; var phone by rememberSaveable { mutableStateOf("") }; val n = s.wards.size; var had by rememberSaveable { mutableStateOf(n) }
    LaunchedEffect(n) { if (n > had) { nav.pop(); nav.go(GPage.Code(s.wards.last().link.box)) }; had = n }
    Stage(typing = true, top = { TopBar({ nav.pop() }); Column(Modifier.padding(horizontal = LocalSide.current)) { Head("Who do you look out for?", l.t.h1, Modifier.padding(bottom = 10.dp)); Lead("Use the name you call them. It only shows on your phone.")
        Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) { for (x in listOf("Amma", "Mom", "Dad")) Chip(x, name == x, { name = x }) }
        Field(name, "Name", { name = it }, max = 30); Spacer(Modifier.height(10.dp)); Field(phone, "Their phone number", { phone = it }, phone = true, max = 20); Small("So you can call them straight from an alert. It stays on your phone.")
        if (!s.hasService) Note(Icon.CLOUD_OFF, "The alert service isn’t running yet", "You can make a code, but the two phones can’t reach each other until it is.", hot = true) } },
        bottom = { Action(if (s.busy) "Making the code" else "Make a code", { if (name.isBlank()) s.message = "Type a name first" else if (!s.busy) s.host.invite(name.trim(), phone.trim()) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true) })
}

@Composable fun CodePage(box: String) {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val w = s.wards.firstOrNull { it.link.box == box } ?: return; val who = w.p.name
    LaunchedEffect(w.p.joined) { if (w.p.joined) { nav.start(GPage.FamilyHome); s.message = "$who joined" } }
    Stage(Sky.CLEAR, top = { TopBar({ nav.start(GPage.FamilyHome) }, back = Icon.CLOSE); Column(Modifier.padding(horizontal = LocalSide.current)) { Head("Give $who this code", l.t.h1, Modifier.padding(bottom = 18.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(l.round)).background(if (l.isDay) l.c.panel else l.c.hero).padding(vertical = 26.dp).semantics(true) { contentDescription = w.link.code.toList().joinToString(" ") }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { for (r in w.link.code.chunked(8)) Txt(r.chunked(4).joinToString("  "), l.t.number.at(38, 1.15).held(1.1f), color = if (l.isDay) l.c.ink else l.c.onHero, max = 1) }
        Section("On $who’s phone"); Group(row({ Mark(44.dp, Access.CAMERA, Icon.INSTALL) }, "Install Tessera Guardian"), row({ Mark(44.dp, Access.CONTACTS, Icon.TOUCH) }, "Tap “My family looks out for me”"), row({ Mark(44.dp, Access.SMS, Icon.KEYBOARD) }, "Type or paste this code"))
        Small("Anyone with this code could join instead of $who, so give it only to them. It works once.") } },
        bottom = { Action("Send it to $who", { s.host.share(w) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, icon = Icon.SHARE); Txt("Waiting for $who to join", l.t.body.at(15), Modifier.fillMaxWidth().padding(top = 14.dp), l.c.muted, align = TextAlign.Center) })
}

@Composable fun FamilyHome() { val (s, nav) = LocalG.current.let { it.s to it.nav }; Home(s, s.wards, false, { nav.go(GPage.OneWard(it.link.box)) }) }
/** Made-up phones, to see what it is like before paying or before a parent joins. */
@Composable fun Example() { val (s, nav) = LocalG.current.let { it.s to it.nav }; Home(s, examples(s.now), true, { nav.pop() }) }
fun examples(now: Long): List<Ward> { val h = 3_600_000L; fun n(x: Say, ago: Long, vararg w: Pair<String, String>) = Line(x, now - ago, "$x$ago", mapOf(*w))
    return listOf(Ward(Tie.find("EXAM-P1E0-0000-0001")!!, Parent("Amma", "+910000000000", joined = true, battery = 64, used = now - 12 * 60_000, heard = now - 6 * 60_000, alerts = listOf(n(Say.CALL_ME, 9 * 60_000), n(Say.CALL, 3 * h, "sign" to "ABROAD", "region" to "KH", "end" to "418"), n(Say.APP, 26 * h, "app" to "Quick Loan", "why" to "file")), seen = setOf("CALL${3 * h}", "APP${26 * h}"))),
        Ward(Tie.find("EXAM-P1E0-0000-0002")!!, Parent("Dad", "+910000000001", joined = true, battery = 14, used = now - 13 * h, heard = now - 22 * 60_000, alerts = listOf(n(Say.UNUSED, h, "hours" to "12", "used" to "${now - 13 * h}"), n(Say.LOW, 5 * h, "battery" to "14")), seen = setOf("LOW${5 * h}")))) }

@Composable private fun Home(s: GState, wards: List<Ward>, example: Boolean, open: (Ward) -> Unit) {
    val l = look; val nav = LocalG.current.nav; val news = wards.sumOf { w -> w.p.alerts.count { it.id !in w.p.seen } + if (w.p.isSilent(s.now, s.setup.silentHours)) 1 else 0 }; val m = l.isMosaic
    Scroller(if (news > 0) Sky.WARM else Sky.CLEAR) { wide { Column(Modifier.fillMaxWidth().then(if (m) Modifier.clip(RoundedCornerShape(0.dp, 0.dp, 44.dp, 44.dp)).background(l.c.hero) else Modifier).padding(horizontal = LocalSide.current).padding(top = LocalBars.current.top + 14.dp, bottom = 22.dp)) { val ink = if (m) l.c.onHero else l.c.ink
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { if (example) RoundIcon(Icon.BACK, "Back", { nav.pop() }, color = ink) else Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Logo(); Txt("Guardian", l.t.h2.at(19), color = ink) }; if (example) Txt("Example", l.t.title, color = ink) else RoundIcon(Icon.SETTINGS, "Settings", { nav.go(GPage.FamilySettings) }, color = ink, filled = !m) }
            Head(if (wards.isEmpty()) "Who do you look out for?" else if (news == 0) "All is well" else if (news == 1) "One thing to look at" else "$news things to look at", l.t.display, Modifier.padding(top = 26.dp), ink)
            if (wards.isNotEmpty()) Txt(if (news == 0) "Nothing needs you right now." else "The newest is on top.", l.t.body, Modifier.padding(top = 8.dp), if (m) l.c.mutedHero else l.c.muted) } }
        put { Spacer(Modifier.height(if (m) 16.dp else 0.dp))
            if (!example && !s.hasService) { Note(Icon.CLOUD_OFF, "The alert service isn’t running yet", "This is a test build. Phones can’t reach each other until the service is set up.", hot = true); Spacer(Modifier.height(12.dp)) } else if (!example && !s.online && wards.isNotEmpty()) { Note(Icon.CLOUD_OFF, "No connection", "This is how things were when your phone was last online."); Spacer(Modifier.height(12.dp)) }
            // Without this the app would be of no use, so it is asked where nobody can miss it.
            if (!example && wards.isNotEmpty() && !s.allowed.notices) { Note(Icon.BELL, "Alerts are off", "Android isn’t letting this app notify you.", hot = true) { Link("Turn on alerts", { s.host.ask(Ask.NOTICES) }) }; Spacer(Modifier.height(12.dp)) }
            if (wards.isEmpty()) { Txt("Add a parent, and their phone can tell you when something needs you.", l.t.body.at(17), Modifier.padding(bottom = 20.dp), l.c.muted) }
            for (w in wards) { WardCard(s, w, open); Spacer(Modifier.height(12.dp)) }
            if (!example) { if (s.wards.size < 4) Action(if (wards.isEmpty()) "Add a parent" else "Add another", { nav.go(if (s.unlock == Unlock.UNLOCKED) GPage.NewWard else GPage.UnlockPage) }, Modifier.fillMaxWidth(), if (wards.isEmpty()) Tone.PRIMARY else Tone.SOFT, big = wards.isEmpty(), icon = Icon.ADD); if (wards.isEmpty()) Action("See an example", { nav.go(GPage.Example) }, Modifier.fillMaxWidth().padding(top = 8.dp), Tone.PLAIN) }
            else Small("These phones are made up.") } }
}

@Composable private fun WardCard(s: GState, w: Ward, open: (Ward) -> Unit) { val l = look; val p = w.p; val new = p.alerts.firstOrNull { it.id !in p.seen }; val silent = p.isSilent(s.now, s.setup.silentHours)
    Card(onClick = { open(w) }) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Mark(54.dp, if (new != null || silent) null else Access.CONTACTS, if (silent) Icon.CLOUD_OFF else if (new != null) icon(new.say) else Icon.HEART, if (new != null || silent) Shade.HOT else Shade.ACCESS); Column(Modifier.weight(1f)) { Txt(p.name, l.t.h2.at(23), max = 1); Txt(state(p, s), l.t.small, color = l.c.muted) }; Go() }
        val hot: Pair<String, String>? = if (silent) "No word for ${GWords.hours(((s.now - p.heard) / 3_600_000).toInt())}" to "The phone may be off or without internet." else new?.let { GWords.title(it, p.name) to GWords.text(it, p.name, s.now) }
        if (hot != null) Column(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(if (l.isGrid) 14.dp else 22.dp)).background(l.c.hotSoft).padding(18.dp)) { Txt(hot.first, l.t.title.at(18), color = l.c.onHotSoft); if (hot.second.isNotEmpty()) Txt(hot.second, l.t.small, Modifier.padding(top = 2.dp), l.c.onHotSoft); if (p.phone.isNotEmpty()) Action("Call ${p.name}", { s.host.dial(p.phone) }, Modifier.fillMaxWidth().padding(top = 14.dp), Tone.HOT, icon = Icon.CALL) }
        if (p.joined && !p.isPaused(s.now)) { Spacer(Modifier.height(18.dp)); Glance(p, s.now) } } }
private fun state(p: Parent, s: GState) = when { p.left -> "Stopped sharing"; !p.joined -> "Hasn’t joined yet"; p.isPaused(s.now) -> if (p.pausedUntil == Parent.FOREVER) "Paused" else "Paused until ${GWords.at(p.pausedUntil!!, s.now).removePrefix("at ")}"; else -> "Heard from ${Words.ago(p.heard, s.now)}" }
@Composable fun Glance(p: Parent, now: Long) = Facts2(Triple(if (p.charging) Icon.CHARGE else Icon.BATTERY, if (p.charging) "Charging" else "Battery", p.battery?.let { "$it%" } ?: "Not shared"), Triple(Icon.TOUCH, "Last used", p.used?.let { Words.ago(it, now) } ?: "Not shared"))

@Composable fun OneWard(box: String) {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val w = s.wards.firstOrNull { it.link.box == box } ?: return; val p = w.p; var sure by rememberSaveable { mutableStateOf(false) }; val new = rememberSaveable(box) { p.alerts.filter { it.id !in p.seen }.map { it.id }.joinToString(",") }.split(',').toSet()
    // Left open behind another app, this page has shown nothing to anybody.
    LaunchedEffect(p.alerts, s.onScreen) { if (s.onScreen) s.host.seen(w) }
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head(p.name, l.t.display); Txt(state(p, s), l.t.body, Modifier.padding(top = 4.dp, bottom = 18.dp), l.c.muted)
        if (!p.joined && !p.left) Action("Show the code", { nav.go(GPage.Code(box)) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, icon = Icon.KEY) else { if (p.phone.isNotEmpty()) Action("Call ${p.name}", { s.host.dial(p.phone) }, Modifier.fillMaxWidth(), Tone.PRIMARY, big = true, icon = Icon.CALL); if (p.joined && !p.isPaused(s.now)) { Spacer(Modifier.height(12.dp)); Card { Glance(p, s.now) } } }
        Section("Alerts"); if (p.alerts.isEmpty()) Card { Txt("None yet.", l.t.body, color = l.c.muted) } }
        many(p.alerts, { it.id }) { n, a, b -> Item(a, b) { Mark(46.dp, tint(n.say), icon(n.say), if (n.id in new) Shade.HOT else Shade.ACCESS); Lines(GWords.title(n, p.name), "${GWords.text(n, p.name, s.now)}${if (Words.daysApart(n.at, s.now) > 1) "" else ""}", 3); if (n.id in new) HotPill("New") } }
        put { Section("More"); if (p.joined) Small("${p.name} chooses what you hear about, on their own phone."); if (sure) { Card { Txt("Remove ${p.name}?", l.t.h2); Txt("Their phone stops sending, and these alerts are deleted here.", l.t.body, Modifier.padding(top = 4.dp, bottom = 16.dp), l.c.muted); Action("Remove", { nav.pop(); s.host.remove(w) }, Modifier.fillMaxWidth(), Tone.HOT); Action("Cancel", { sure = false }, Modifier.fillMaxWidth(), Tone.PLAIN) } } else Action("Remove ${p.name}", { sure = true }, Modifier.fillMaxWidth()) } }
}

@Composable fun FamilySettings() {
    val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; val x = s.setup
    fun flip(k: Say) = s.change(x.copy(loud = if (k in x.loud) x.loud - k else x.loud + k))
    Scroller { wide { TopBar({ nav.pop() }) }; put { Head("Settings", l.t.display, Modifier.padding(bottom = 10.dp))
        if (!s.allowed.notices) { Note(Icon.BELL, "Alerts are off", "Android isn’t letting this app notify you.", hot = true) { Link("Turn on alerts", { s.host.ask(Ask.NOTICES) }) } }
        Section("Make a sound for"); Group(switchRow("“Call me”", null, Say.CALL_ME in x.loud, { Mark(44.dp, Access.CONTACTS, Icon.CALL) }) { flip(Say.CALL_ME) }, switchRow("Unknown calls", null, Say.CALL in x.loud, { Mark(44.dp, Access.MICROPHONE, Icon.WARN) }) { flip(Say.CALL) }, switchRow("Phone not used", null, Say.UNUSED in x.loud, { Mark(44.dp, Access.LOCATION, Icon.HOURGLASS) }) { flip(Say.UNUSED) }, switchRow("Low battery", null, Say.LOW in x.loud, { Mark(44.dp, Access.CAMERA, Icon.LOW) }) { flip(Say.LOW) }, switchRow("New apps", null, Say.APP in x.loud, { Mark(44.dp, Access.PHOTOS, Icon.INSTALL) }) { flip(Say.APP) }); Small("The others still arrive, without a sound.")
        Section("When their phone goes silent"); Group(switchRow("Tell me", "The phone may be off or without internet", x.tellSilent, { Mark(44.dp, Access.SMS, Icon.CLOUD_OFF) }) { s.change(x.copy(tellSilent = it)) }); if (x.tellSilent) { val h = listOf(3, 6, 12, 24); Spacer(Modifier.height(10.dp)); Choice(h.map { "$it h" }, h.indexOf(x.silentHours)) { s.change(x.copy(silentHours = h[it])) } }
        Section("You"); Group(row({ Mark(44.dp, Access.MICROPHONE, Icon.PERSON) }, x.name.ifEmpty { "Your name" }, x.phone.ifEmpty { "No phone number" }, { nav.go(GPage.FamilyStart) }), row({ Mark(44.dp, Access.NEARBY, Icon.WIDGETS) }, "Add the widget", "How they are, on your home screen", { s.host.addWidget() }), if (s.unlock == Unlock.UNLOCKED) null else row({ Mark(44.dp, Access.CAMERA, Icon.KEY) }, "Unlock Guardian", "One payment, no subscription", { nav.go(GPage.UnlockPage) }))
        Appearance(s) } }
}
@Composable fun Looks() { val l = look; val (s, nav) = LocalG.current.let { it.s to it.nav }; Scroller { wide { TopBar({ nav.pop() }) }; put { Head("Settings", l.t.display, Modifier.padding(bottom = 10.dp)); Section("Your name"); Field(s.setup.name, "Your name", { s.change(s.setup.copy(name = it)) }, max = 30); Appearance(s) } } }
@Composable private fun Appearance(s: GState) { val l = look; val x = s.setup
    Section("Design"); Choice(Design.entries.map { it.title }, s.design.ordinal) { s.change(x.copy(design = Design.entries[it].name)) }; Spacer(Modifier.height(10.dp)); Choice(listOf("System", "Light", "Dark"), listOf("SYSTEM", "LIGHT", "DARK").indexOf(x.theme).coerceAtLeast(0)) { s.change(x.copy(theme = listOf("SYSTEM", "LIGHT", "DARK")[it])) }; Spacer(Modifier.height(10.dp))
    Group(if (x.role == Role.PARENT) switchRow("Bigger text", null, x.big) { s.change(x.copy(big = it)) } else null, switchRow("Calmer motion", "Less movement", x.calm) { s.change(x.copy(calm = it)) })
    if (s.testBuild) { Section("Test build"); Field(x.server, "Address of the alert service", { s.change(x.copy(server = it.trim())) }, max = 120); Small("Only in builds for testing. Starts with https://") }
    Small("Tessera Guardian ${s.version}. Notes are locked on one phone and opened on the other. The service in between can’t read them.") }
