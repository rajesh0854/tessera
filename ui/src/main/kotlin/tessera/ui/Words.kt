package tessera.ui

import tessera.core.Access
import tessera.core.Alert
import tessera.core.App
import tessera.core.Event
import tessera.core.Finding
import tessera.core.Findings
import tessera.core.Grant
import tessera.core.Kind
import tessera.core.Level
import tessera.core.Power
import tessera.core.Reason
import tessera.core.Source
import tessera.core.WatchRule
import tessera.core.What
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Every sentence in one place. "Can use" is as far as they go, because Android doesn't say when access was used. */
object Words {
    class Of(val name: String, val short: String, val can: String, val what: String, val example: String, val icon: Icon)
    private val access = mapOf(
        Access.LOCATION to Of("Location", "Location", "can use your location", "Shows where you are. “All the time” means even when the app is closed.", "A map needs it to guide you. A torch works without it.", Icon.LOCATION),
        Access.CAMERA to Of("Camera", "Camera", "can use your camera", "Lets the app take photos and record video while you use it.", "A scanner needs it. Since Android 12, a green dot shows while it is on.", Icon.CAMERA),
        Access.MICROPHONE to Of("Microphone", "Mic", "can use your microphone", "Lets the app record sound while you use it.", "A voice recorder needs it. A game rarely does.", Icon.MIC),
        Access.CONTACTS to Of("Contacts", "Contacts", "can read your contacts", "Shows every name, number and email you have saved.", "A messaging app uses it to find friends.", Icon.GROUP),
        Access.SMS to Of("SMS", "SMS", "can use your SMS", "Lets the app read or send text messages, including one-time codes.", "Your messaging app needs it. Very few others do.", Icon.SMS),
        Access.PHOTOS to Of("Photos", "Photos", "can see your photos", "Opens your photos and videos. Since Android 14, you can share only the ones you pick.", "A photo editor needs it. Picking single photos is safer.", Icon.IMAGE),
        Access.ACTIVITY to Of("Activity", "Activity", "can read your activity", "Shows steps and movement, such as walking or cycling.", "A fitness app needs it to count steps.", Icon.RUN),
        Access.NEARBY to Of("Nearby", "Nearby", "can find nearby devices", "Lets the app find and connect to devices around you, over Bluetooth or your own network.", "A music app needs it for some speakers.", Icon.BLUETOOTH),
    )
    fun of(a: Access) = access.getValue(a)

    fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"
    private val numbers = listOf("Nothing", "One thing", "Two things", "Three things", "Four things", "Five things", "Six things", "Seven things", "Eight things", "Nine things")
    fun worth(n: Int) = "${numbers.getOrNull(n) ?: "$n things"} worth a look"

    fun level(a: Access, g: Grant): String = when (g.level) {
        Level.ALL_THE_TIME -> "All the time"; Level.WHILE_IN_USE -> "While in use"; Level.PICKED_ONLY -> "Only photos you picked"
        Level.ALLOWED -> "Allowed"; Level.OFF -> "Asked, not allowed"; Level.NOT_ASKED -> "Never asks"
    } + if (a == Access.LOCATION && g.isOn) (if (g.precise) ", precise" else ", approximate") else ""

    fun size(bytes: Long): String {
        fun f(v: Double, unit: String) = (if (v >= 99.95) String.format(Locale.getDefault(), "%.0f", v) else String.format(Locale.getDefault(), "%.1f", v)) + " " + unit
        return when { bytes >= 999_500_000 -> f(bytes / 1e9, "GB"); bytes >= 999_500 -> f(bytes / 1e6, "MB"); bytes >= 1_000 -> "${(bytes + 500) / 1_000} KB"; bytes > 0 -> "Under 1 KB"; else -> "0 MB" }
    }

    fun source(a: App): String = when (a.source) {
        Source.PLAY -> "From Google Play"; Source.OTHER_STORE -> if (a.store.isEmpty()) "From another store" else "From ${a.store}"
        Source.FILE -> "From a file, not an app store"; Source.PREINSTALLED -> "Came with the phone"; Source.UNKNOWN -> "Android doesn’t say where it came from"
    }

    fun kind(k: Kind): String = when (k) {
        Kind.BACKUP -> "Backup"; Kind.BANKING -> "Banking or payments"; Kind.BOOKS -> "Books"; Kind.CLEANER -> "Cleaner"; Kind.FITNESS -> "Fitness"; Kind.GAME -> "Game"; Kind.KEYBOARD -> "Keyboard"
        Kind.MAPS -> "Maps"; Kind.MESSAGING -> "Messages"; Kind.MUSIC -> "Music"; Kind.NEWS -> "News"; Kind.NOTES -> "Notes"; Kind.PHOTO -> "Photos or camera"; Kind.RECIPES -> "Recipes"; Kind.RECORDER -> "Recorder"
        Kind.RIDES -> "Rides"; Kind.SCANNER -> "Scanner"; Kind.SHOPPING -> "Shopping"; Kind.SMART_HOME -> "Smart home"; Kind.SOCIAL -> "Social"; Kind.TORCH -> "Torch"; Kind.TRAVEL -> "Travel"; Kind.VIDEO -> "Video"; Kind.WEATHER -> "Weather"
    }
    private fun article(k: Kind) = kind(k).lowercase().let { when (k) { Kind.BOOKS, Kind.MAPS, Kind.MUSIC, Kind.NEWS, Kind.NOTES, Kind.RECIPES, Kind.RIDES, Kind.MESSAGING, Kind.PHOTO, Kind.SHOPPING, Kind.SMART_HOME, Kind.SOCIAL, Kind.TRAVEL, Kind.VIDEO, Kind.WEATHER, Kind.FITNESS, Kind.BANKING, Kind.BACKUP -> "a $it app"; else -> "a $it" } }

    fun power(p: Power) = when (p) { Power.ACCESSIBILITY -> "Accessibility"; Power.NOTIFICATIONS -> "Reads your notifications"; Power.KEYBOARD -> "Keyboard"; Power.DEVICE_ADMIN -> "Device admin" }

    // ---- Worth a look ----
    class Case(val title: String, val facts: List<Triple<Icon, String, String>>, val fix: String, val steps: List<String>, val place: Place)

    fun case(app: App, found: List<Finding>, phone: Phone, now: Long): Case {
        val n = app.label
        val facts = found.map { f ->
            val a = f.access?.let { of(it) }
            when (f.reason) {
                Reason.FILE_WITH_ACCESSIBILITY -> Triple(Icon.ACCESSIBILITY, "Accessibility is on, and it came from a file", "Accessibility lets an app read what is on screen and tap for you. No app store has reviewed this one.")
                Reason.ADDED_BY_UPDATE -> Triple(Icon.NEW, "${a!!.name} access is new", "An update started asking for it, and it is allowed now.")
                Reason.UNUSUAL_FOR_KIND -> Triple(a!!.icon, "${a.name} access is unusual here", "${article(phone.kinds[app.pkg] ?: Kind.fromCategory(app.category) ?: Kind.GAME).replaceFirstChar { it.uppercase() }} doesn’t usually need it. This ${a.what.substringBefore(". ").trimEnd('.').replaceFirstChar { it.lowercase() }}.")
                Reason.ALL_THE_TIME_UNUSUAL -> Triple(Icon.LOCATION, "Location all the time", "It can check where you are even when it’s closed. Few apps of its kind need that.")
                Reason.UNUSED_STILL_ACTIVE -> Triple(Icon.HOURGLASS, "Not opened for ${days(phone.opened?.get(app.pkg) ?: now, now)} days", "It has still used data in the background, or can check your location all the time.")
                Reason.SENDS_MUCH -> Triple(Icon.UPLOAD, "Sent far more than it received", "While you weren’t using it, in the last 7 days. Android can’t say whether that went to the internet or stayed on your own network.")
            }
        }
        val first = found.first(); val a = first.access
        val title = when (first.reason) {
            Reason.FILE_WITH_ACCESSIBILITY -> "$n can read and control your screen"; Reason.ADDED_BY_UPDATE, Reason.UNUSUAL_FOR_KIND -> "$n ${of(a!!).can}"
            Reason.ALL_THE_TIME_UNUSUAL -> "$n can use your location all the time"; Reason.UNUSED_STILL_ACTIVE -> "You haven’t opened $n lately"; Reason.SENDS_MUCH -> "$n sends data while you don’t use it"
        }
        return when {
            first.reason == Reason.FILE_WITH_ACCESSIBILITY -> Case(title, facts, "Turn off Accessibility", listOf("Installed apps", n, "Off"), Place.ACCESSIBILITY)
            a != null -> Case(title, facts, "Turn off ${if (a == Access.NEARBY) "nearby devices" else of(a).name.lowercase().replace("sms", "SMS")}", listOf("Permissions", of(a).let { if (it.name == "Nearby") "Nearby devices" else if (it.name == "Activity") "Physical activity" else if (it.name == "Photos") "Photos and videos" else it.name }, "Don’t allow"), Place.APP_INFO)
            else -> Case(title, facts, "Open its settings", listOf("App info", "Permissions or Uninstall"), Place.APP_INFO)
        }
    }

    fun line(app: App, f: Finding) = when (f.reason) {
        Reason.FILE_WITH_ACCESSIBILITY -> "Accessibility, installed from a file"; Reason.ADDED_BY_UPDATE -> "${of(f.access!!).name} came with an update"; Reason.UNUSUAL_FOR_KIND -> "${of(f.access!!).name} is unusual for its kind"
        Reason.ALL_THE_TIME_UNUSUAL -> "Location all the time"; Reason.UNUSED_STILL_ACTIVE -> "Not opened, still active"; Reason.SENDS_MUCH -> "Sends data while not in use"
    }

    // ---- Timeline ----
    fun title(e: Event): String = when (e.what) {
        What.INSTALLED -> "${e.label} installed"; What.REINSTALLED -> "${e.label} installed again"; What.UPDATED -> "${e.label} updated"; What.REMOVED -> "${e.label} removed"
        What.ARCHIVED -> "${e.label} archived"; What.RESTORED -> "${e.label} restored"; What.TURNED_OFF -> "${e.label} turned off"; What.TURNED_ON -> "${e.label} turned on"
        What.POWER_ON -> "${e.label} got ${powerThing(e.power!!)}"; What.POWER_OFF -> "${e.label} lost ${powerThing(e.power!!)}"
        What.ACCESS -> { val a = of(e.access!!); when {
            e.isGain && !e.from!!.isOn -> "${e.label} ${a.can}"
            e.isGain -> "${e.label} got more ${a.name.lowercase().replace("sms", "SMS")} access"
            e.isLoss && !e.to!!.isOn -> "${e.label} lost ${a.name.lowercase().replace("sms", "SMS")}"
            e.isLoss -> "${e.label} has less ${a.name.lowercase().replace("sms", "SMS")} access"
            e.isNewRequest -> "${e.label} now asks for ${a.name.lowercase().replace("sms", "SMS")}"
            else -> "${e.label} no longer asks for ${a.name.lowercase().replace("sms", "SMS")}" } }
    }
    private fun powerThing(p: Power) = when (p) { Power.ACCESSIBILITY -> "Accessibility"; Power.NOTIFICATIONS -> "access to notifications"; Power.KEYBOARD -> "keyboard access"; Power.DEVICE_ADMIN -> "device admin" }

    fun detail(e: Event, app: App?): String = when (e.what) {
        What.INSTALLED, What.REINSTALLED -> app?.let { a -> source(a) + (a.access.filterValues { it.level != Level.NOT_ASKED }.keys.takeIf { it.isNotEmpty() }?.let { ". It can ask for ${join(it.map { x -> of(x).name.lowercase().replace("sms", "SMS") })}." } ?: "") } ?: "No longer on this phone"
        What.UPDATED -> "Android’s own record of the update"; What.REMOVED -> "No longer on this phone"; What.ARCHIVED -> "Its icon and data stay"; What.RESTORED -> "Back in full"
        What.TURNED_OFF -> "It can’t run"; What.TURNED_ON -> "It can run again"
        What.POWER_ON -> when (e.power!!) { Power.ACCESSIBILITY -> "It can read and control your screen"; Power.NOTIFICATIONS -> "It can read notifications as they arrive"; Power.KEYBOARD -> "It sees what you type with it"; Power.DEVICE_ADMIN -> "It can lock or erase the phone" }
        What.POWER_OFF -> "It had it before"
        What.ACCESS -> if (e.to!!.isOn) level(e.access!!, e.to!!).replace("Allowed", "Allowed now") + if (e.withUpdate) ". Came with an update" else "" else if (e.isNewRequest) "Not allowed so far" + if (e.withUpdate) ". Came with an update" else "" else if (e.from!!.isOn) "It was allowed before" else "It was never allowed"
    }

    fun join(x: List<String>) = when (x.size) { 0 -> ""; 1 -> x[0]; else -> x.dropLast(1).joinToString(", ") + " and " + x.last() }

    fun rule(r: WatchRule) = "${who(r.who)} ${if (r.gets) "gets" else "loses"} ${of(r.access).name.lowercase().replace("sms", "SMS")}"
    fun who(w: WatchRule.Who) = when (w) { WatchRule.Who.ANY_APP -> "Any app"; WatchRule.Who.NEW_APP -> "A new app"; WatchRule.Who.UNUSED_APP -> "An unused app" }

    fun alertTitle(a: Alert): String = title(a.events.firstOrNull { it.isGain } ?: a.events.first())
    fun alertText(a: Alert, app: App?): String {
        val extra = a.events.size - 1
        val base = a.events.firstOrNull { it.isGain } ?: a.events.first()
        return listOfNotNull(detail(base, app).trimEnd('.') + ".", if (extra > 0) "${plural(extra, "more change")}." else null, if (app != null && a.rule == null) "Tap to see all it can use." else null, a.rule?.let { "Your rule: ${rule(it).replaceFirstChar { c -> c.lowercase() }}." }).joinToString(" ")
    }

    // ---- Time ----
    fun days(at: Long, now: Long) = ((now - at) / Findings.DAY).toInt()
    private fun day0(t: Long) = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    /** Whole calendar days between two moments, right even when the clocks change. */
    fun daysApart(at: Long, now: Long) = Math.round((day0(now) - day0(at)) / 86_400_000.0).toInt()
    fun time(t: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(t)).replace('\u202F', '\u00A0')
    fun date(t: Long): String = SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(t))
    fun weekday(t: Long): String = SimpleDateFormat("EEE", Locale.getDefault()).format(Date(t))
    fun day(t: Long, now: Long) = when (daysApart(t, now)) { 0 -> "Today"; 1 -> "Yesterday, ${date(t)}"; in 2..6 -> SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(t)); else -> SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(t)) }
    fun shortDay(t: Long, now: Long) = when (daysApart(t, now)) { 0 -> time(t); in 1..6 -> weekday(t); else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(t)) }
    fun ago(t: Long, now: Long): String { val m = ((now - t) / 60_000).coerceAtLeast(0); return when { m < 1 -> "just now"; m < 60 -> "$m min ago"; m < 24 * 60 -> "${plural((m / 60).toInt(), "hour")} ago"; else -> "${plural((m / 1440).toInt(), "day")} ago" } }
    fun opened(app: App, phone: Phone, now: Long): String {
        val o = phone.opened ?: return ""
        val at = o[app.pkg] ?: return "No record of being opened"
        return when (val d = daysApart(at, now)) { 0 -> "Opened today"; 1 -> "Opened yesterday"; in 2..29 -> "Opened $d days ago"; else -> "Not opened for $d days" }
    }
    fun about(app: App, phone: Phone, now: Long) = (phone.kinds[app.pkg] ?: Kind.fromCategory(app.category))?.let(::kind) ?: if (app.system) "Built in" else source(app)
}
