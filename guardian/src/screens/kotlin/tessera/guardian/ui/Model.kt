package tessera.guardian.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import tessera.guard.Kin
import tessera.guard.Link
import tessera.guard.Note
import tessera.guard.Parent
import tessera.guard.Say
import tessera.guard.Sent
import tessera.guard.Setup
import tessera.guard.Sharing
import tessera.guard.Ward
import tessera.ui.Design

@Immutable data class AppTile(val pkg: String, val label: String)

/** Things Android has to allow on the parent's phone, and whether it does right now. */
@Immutable data class Allowed(val notices: Boolean = false, val usage: Boolean = false, val calls: Boolean = false, val overlay: Boolean = false, val battery: Boolean = false, val hasCalls: Boolean = true,
    /** Android 10 shows this app the calls of people in the contacts too, without saying so. Newer ones keep those to themselves. */
    val strangersOnly: Boolean = true)
enum class Ask { NOTICES, USAGE, CALLS, OVERLAY, BATTERY, HOME }

enum class Unlock { UNKNOWN, LOCKED, PENDING, UNLOCKED }

/** What the screens ask for. The app does it and puts the result into [GState]. */
interface GHost {
    fun save(s: Setup); fun save(s: Sharing)
    /** Parent: looks for the invitation behind a code. The answer goes into [GState.invite]. */
    fun lookUp(code: String); fun join(name: String); fun leave(k: Kin); fun pause(until: Long?)
    fun callMe(); fun ask(a: Ask); fun dial(phone: String)
    /** Family. */
    fun invite(name: String, phone: String); fun share(w: Ward); fun remove(w: Ward); fun seen(w: Ward); fun buy(); fun restore(); fun refresh()
    fun addWidget(); fun paste(): String?; fun unlockForTest()
}
sealed interface Invite { object None : Invite; object Looking : Invite; object NotFound : Invite; object Used : Invite; object NoNet : Invite; data class Found(val link: Link, val name: String, val phone: String) : Invite }

@Stable class GState(val host: GHost) {
    var setup by mutableStateOf(Setup())
    var now by mutableStateOf(0L)
    var sharing by mutableStateOf(Sharing())
    var kin by mutableStateOf<List<Kin>>(emptyList())
    var sent by mutableStateOf<List<Sent>>(emptyList())
    var pausedUntil by mutableStateOf<Long?>(null)
    var allowed by mutableStateOf(Allowed())
    var invite by mutableStateOf<Invite>(Invite.None)
    var apps by mutableStateOf<List<AppTile>>(emptyList())
    var wards by mutableStateOf<List<Ward>>(emptyList())
    var unlock by mutableStateOf(Unlock.UNKNOWN)
    /** As Google Play gives it, in the person's own money. Null while Play has no answer. */
    var price by mutableStateOf<String?>(null)
    /** A build for testing, where the unlock can be opened without paying. */
    var testBuild = false
    /** False until the alert service has an address. Then the app says so, and nothing pretends to be sent. */
    var hasService by mutableStateOf(true)
    /** Whether anybody can see this app right now. */
    var onScreen by mutableStateOf(true)
    var online by mutableStateOf(true)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var version = ""
    val design get() = Design.entries.firstOrNull { it.name == setup.design } ?: Design.DAYLIGHT
    fun change(s: Setup) { setup = s; host.save(s) }
    fun change(s: Sharing) { sharing = s; host.save(s) }
    fun isPaused() = pausedUntil?.let { it == Parent.FOREVER || it > now } == true
}

sealed interface GPage {
    data object Start : GPage
    data object Join : GPage; data object Agree : GPage; data object Allow : GPage; data object ParentHome : GPage; data object Shares : GPage; data object CallShares : GPage; data object SentLog : GPage; data object Pause : GPage; data object HomeSetup : GPage
    data object FamilyStart : GPage; data object UnlockPage : GPage; data object NewWard : GPage; data class Code(val box: String) : GPage; data object FamilyHome : GPage; data class OneWard(val box: String) : GPage; data object FamilySettings : GPage; data object Example : GPage
    data object Looks : GPage
}
@Stable class GNav(first: GPage) {
    val stack = mutableStateListOf(first); var back by mutableStateOf(false); private set
    val page get() = stack.last(); val canGoBack get() = stack.size > 1
    fun go(p: GPage) { back = false; if (stack.last() != p) stack.add(p) }
    fun start(p: GPage) { back = false; stack.clear(); stack.add(p) }
    fun pop() { if (stack.size > 1) { back = true; stack.removeAt(stack.lastIndex) } }
}
class GHere(val s: GState, val nav: GNav)
val LocalG = staticCompositionLocalOf<GHere> { error("Not inside the app") }

/** Every sentence about a note, once, so a notification and a screen never say it differently. */
object GWords {
    fun country(region: String?): String? = region?.let { java.util.Locale("", it).getDisplayCountry(java.util.Locale.getDefault()) }?.takeIf { it.isNotEmpty() }
    fun caller(sign: String?, region: String?) = when (sign) { "HIDDEN" -> "Call from a hidden number"; "FAILED" -> "The network couldn’t confirm this number"; "ABROAD" -> "Call from ${country(region) ?: "another country"}"; else -> "Call from an unknown number" }
    fun title(n: Note, who: String): String = when (n.say) {
        Say.CALL_ME -> "$who wants you to call"
        Say.CALL -> caller(n["sign"], n["region"])
        Say.LOW -> "$who’s battery is at ${n["battery"]}%"
        Say.UNUSED -> "$who’s phone hasn’t been used for ${hours(n["hours"]?.toIntOrNull() ?: 0)}"
        Say.APP -> when (n["why"]) { "screen" -> "${n["app"]} can now read $who’s screen"; "file" -> "$who installed ${n["app"]} from a file"; else -> "$who has a new app: ${n["app"]}" }
        Say.STATUS -> "Battery, last used and that the phone is on"; Say.JOINED -> "$who joined"; Say.PAUSED -> "$who paused sharing"; Say.RESUMED -> "$who is sharing again"; Say.LEFT -> "$who stopped sharing"; Say.HELLO -> "Invitation"; Say.SEEN -> "Seen"
    }
    /** The same in a few words, for a place that already names the person. */
    fun short(n: Note): String = when (n.say) { Say.CALL_ME -> "Wants you to call"; Say.LOW -> "Battery at ${n["battery"]}%"; Say.UNUSED -> "Not used for ${hours(n["hours"]?.toIntOrNull() ?: 0)}"; Say.APP -> when (n["why"]) { "screen" -> "${n["app"]} can read the screen"; "file" -> "Installed ${n["app"]} from a file"; else -> "New app: ${n["app"]}" }; else -> title(n, "") }
    fun text(n: Note, who: String, now: Long): String = when (n.say) {
        Say.CALL_ME -> "Pressed the button ${at(n.at, now)}."
        Say.CALL -> "$who’s phone rang ${at(n.at, now)}.${n["end"]?.let { " The number ends in $it." } ?: ""} It may be nothing."
        Say.LOW -> "Seen ${at(n.at, now)}, and not charging."
        Say.UNUSED -> n["used"]?.toLongOrNull()?.let { "Last used ${at(it, now)}. It may be nothing." } ?: ""
        Say.APP -> when (n["why"]) { "screen" -> "Seen ${at(n.at, now)}. Apps with this access can see and press everything."; "file" -> "Seen ${at(n.at, now)}. It didn’t come from an app store."; else -> "Seen ${at(n.at, now)}." }
        else -> at(n.at, now).replaceFirstChar { it.uppercase() }
    }
    /** What the parent sees while an unknown number rings. */
    fun advice(told: List<String>) = "Never share a code, a PIN or money on a call you didn’t expect.${if (told.isEmpty()) "" else " ${tessera.ui.Words.join(told)} ${if (told.size == 1) "has" else "have"} been told."}"
    fun today(t: Long): String = java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault()).format(java.util.Date(t))
    fun hours(n: Int) = tessera.ui.Words.plural(n, "hour")
    fun at(t: Long, now: Long): String = when (tessera.ui.Words.daysApart(t, now)) { 0 -> "at ${tessera.ui.Words.time(t)}"; 1 -> "yesterday at ${tessera.ui.Words.time(t)}"; else -> "on ${tessera.ui.Words.date(t)} at ${tessera.ui.Words.time(t)}" }
}
