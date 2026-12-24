package tessera.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import tessera.core.Access
import tessera.core.Clean
import tessera.core.Media
import tessera.core.App
import tessera.core.DataEntry
import tessera.core.DataUse
import tessera.core.Event
import tessera.core.Finding
import tessera.core.Findings
import tessera.core.Kept
import tessera.core.Kind
import tessera.core.Power
import tessera.core.Prefs
import tessera.core.SavedRule

/** What the last check found, ready for the screens. */
@Immutable class Phone(
    val checkedAt: Long, val apps: Map<String, App>, val findings: List<Finding>, val events: List<Event>,
    /** Null while usage access is off. An app that isn't in it has no record of being opened. */
    val opened: Map<String, Long>?,
    val kinds: Map<String, Kind>, val kept: Map<String, Kept>,
    /** What Android opens by default, such as "Text messages", and the app that does it. */
    val defaults: List<Pair<String, String>> = emptyList(),
    val screenLock: Boolean = true,
    /** The day of the last security update, as Android gives it: "2026-08-05". */
    val securityUpdate: String = "", val securityAt: Long = 0, val usbDebugging: Boolean = false,
    /** Android version, such as "17". */
    val android: String = "",
    val unusedDays: Int = Findings.UNUSED_DAYS,
) {
    /** Apps people can recognise: the ones they installed, and built-in ones with an icon. */
    val shown: List<App> = apps.values.filter { it.isShown && !it.archived }.sortedBy { it.label.lowercase() }
    val usage get() = opened != null
    /** One card for each app, however many facts it has, with the most telling fact first. */
    val worth: List<Pair<App, List<Finding>>> = findings.groupBy { it.pkg }.mapNotNull { (p, f) -> apps[p]?.let { it to f.sortedBy { x -> x.reason } } }
        .sortedWith(compareBy({ it.second.minOf { f -> f.reason } }, { it.first.label.lowercase() }))
    fun holding(a: Access) = shown.filter { it.grant(a).isOn }
    fun isHot(pkg: String) = worth.any { it.first.pkg == pkg }
    fun unused(now: Long) = shown.filter { !it.system && it.powers.isEmpty() && Findings.isUnused(it, opened, now, unusedDays) }.sortedBy { opened?.get(it.pkg) }
    fun with(p: Power) = apps.values.filter { p in it.powers }.sortedBy { it.label.lowercase() }
}

enum class Range(val label: String, val days: Int) { DAY("Today", 1), WEEK("7 days", 7), MONTH("30 days", 30) }

@Immutable class DayUse(val start: Long, val wifi: Long, val mobile: Long) { val total get() = wifi + mobile }
/** Data for one range. [bars] are days, or blocks of two hours for today. */
@Immutable class DataPage(val range: Range, val bars: List<DayUse>, val entries: List<DataEntry>) {
    val sum: DataUse = entries.fold(DataUse()) { a, e -> DataUse(a.wifiReceived + e.use.wifiReceived, a.wifiSent + e.use.wifiSent, a.mobileReceived + e.use.mobileReceived, a.mobileSent + e.use.mobileSent, a.offScreenReceived + e.use.offScreenReceived, a.offScreenSent + e.use.offScreenSent) }
}

/** An app file someone chose to look at before installing it. */
@Immutable sealed interface FileCheck {
    object Reading : FileCheck
    object Unreadable : FileCheck
    class Read(val name: String, val label: String, val size: Long, val pkg: String, val version: String, val targetSdk: Int, val minSdk: Int, val asks: List<Access>, val others: List<String>, val icon: ImageBitmap?, val installed: Boolean) : FileCheck
}

/** Pages of Android's own settings, and other things only Android can do. */
enum class Place { APP_INFO, ACCESSIBILITY, NOTIFICATION_READERS, KEYBOARDS, DEVICE_ADMIN, USAGE, PRIVACY_DASHBOARD, BATTERY, LOCK, UPDATE, DEVELOPER, OWN_NOTIFICATIONS, UNINSTALL, ADD_WIDGET }

/** What the screens ask of the phone. The app does it, and puts the result back into [Session]. */
interface Host {
    fun check()
    fun open(place: Place, pkg: String = "")
    fun save(prefs: Prefs)
    fun keep(app: App, reasons: List<Finding>)
    fun unkeep(pkg: String)
    fun setKind(pkg: String, kind: Kind?)
    fun save(rules: List<SavedRule>)
    fun loadData(range: Range)
    fun loadApp(pkg: String)
    fun pickFile()
    fun saveReport(pdf: Boolean)
    fun askForNotifications()
    fun forget()
    /** Judges the apps again after the person changed what counts as unused. */
    fun judgeAgain()
    /** Asks Android for photos and videos. */
    fun askPhotos()
    /** Looks for photo and video clutter. What it finds goes into [Session.clean]. */
    fun look()
    /** Android asks its own question first, from Android 11. */
    fun remove(files: List<Media>)
    /** Opens one photo or video in the person's gallery app. */
    fun view(m: Media)
    fun addWidget(k: WidgetKind)
}

/** Everything the screens show. It lives longer than any one screen. */
@Stable class Session(val host: Host) {
    var phone by mutableStateOf<Phone?>(null)
    var prefs by mutableStateOf(Prefs())
    var rules by mutableStateOf<List<SavedRule>>(emptyList())
    var data by mutableStateOf<Map<Range, DataPage>>(emptyMap())
    /** One app's last 7 days, for its own page. */
    var appData by mutableStateOf<Map<String, DataPage>>(emptyMap())
    var appSize by mutableStateOf<Map<String, Long>>(emptyMap())
    var file by mutableStateOf<FileCheck?>(null)
    var checking by mutableStateOf(false)
    /** Whether usage access is on right now, read each time the app comes back to the front. */
    var usage by mutableStateOf(false)
    /** False in a build that leaves photo cleanup out. */
    var hasPhotos = true
    var photos by mutableStateOf(Photos.NONE)
    /** Android no longer shows its question once someone has said no twice. */
    var photosRefused by mutableStateOf(false)
    var search by mutableStateOf(Search())
    var clean by mutableStateOf<Clean?>(null)
    var choice by mutableStateOf(tessera.core.Choice())
    /** Android 11 and newer have a bin for photos and videos. */
    var canBin = true
    var notifications by mutableStateOf(false)
    /** Android 12 and newer can give the wallpaper's colours. */
    var canMatch = false
    /** Android 12 and newer have a privacy dashboard. */
    var hasDashboard = true
    var version = ""
    var message by mutableStateOf<String?>(null)
    var now by mutableStateOf(0L)
    val design get() = Design.entries.firstOrNull { it.name == prefs.design } ?: Design.DAYLIGHT
    fun change(p: Prefs) { prefs = p; host.save(p) }
}
