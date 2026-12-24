package tessera.app

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.graphics.drawable.toBitmap
import tessera.core.Alert
import tessera.core.App
import tessera.core.Checker
import tessera.core.CleanRules
import tessera.core.DataTotals
import tessera.core.Event
import tessera.core.Facts
import tessera.core.Finding
import tessera.core.Findings
import tessera.core.Kind
import tessera.core.Media
import tessera.core.Levels
import tessera.core.Prefs
import tessera.core.Requested
import tessera.core.SavedRule
import tessera.core.Snapshot
import tessera.core.DataUse
import tessera.core.Store
import tessera.reader.MediaReader
import tessera.reader.PhoneReader
import tessera.ui.DataPage
import tessera.ui.DayUse
import tessera.ui.Design
import tessera.ui.FileCheck
import tessera.ui.Fonts
import tessera.ui.Host
import tessera.ui.Look
import tessera.ui.Nav
import tessera.ui.Page
import tessera.ui.Phone
import tessera.ui.Photos
import tessera.ui.Place
import tessera.ui.Range
import tessera.ui.Search
import tessera.ui.Session
import tessera.ui.WidgetKind
import tessera.ui.Words
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class TesseraApplication : Application() { val graph by lazy { Graph(this) } }
val Context.graph get() = (applicationContext as TesseraApplication).graph

/**
 * Everything the app is made of, once for the whole process: the screens, the background check and the widgets all
 * use it, so they can never disagree. Reading happens on one thread of its own, in order.
 */
class Graph(private val context: Context) : Host {
    val store = Store(File(context.filesDir, "history"))
    val reader = PhoneReader(context)
    val media = MediaReader(context)
    private val checker = Checker(store)
    private val work = Executors.newSingleThreadExecutor { Thread(it, "reader") }
    private val main = Handler(Looper.getMainLooper())
    private val waiting = AtomicInteger()

    val session = Session(this).apply {
        prefs = store.prefs(); rules = store.rules(); now = System.currentTimeMillis(); version = BuildConfig.VERSION_NAME
        canMatch = Build.VERSION.SDK_INT >= 31; hasDashboard = Build.VERSION.SDK_INT >= 31
        hasPhotos = BuildConfig.PHOTOS; canBin = Build.VERSION.SDK_INT >= 30
    }
    val nav = Nav(if (session.prefs.started) Page.Main() else Page.Welcome)
    /** The window, while there is one. It opens other screens and asks Android's questions. */
    var window: MainActivity? = null
    var visible = false

    // What the last check read. Only the reader thread writes these.
    @Volatile private var last: Snapshot? = null
    @Volatile private var opened: Map<String, Long>? = null
    private var week: Map<String, DataUse>? = null
    /** Data since midnight, for the widget. Null while usage access is off. */
    @Volatile var today: DataUse? = null; private set

    private fun later(body: () -> Unit) = work.execute { try { body() } catch (e: Exception) { Log.e(TAG, "Reading failed", e) } }
    private fun show(body: () -> Unit) { main.post(body) }

    // ---- Checking ----
    override fun check() {
        // Several asks in a row, such as opening the app right after an alert, need one answer.
        if (waiting.getAndIncrement() > 0) { waiting.decrementAndGet(); return }
        session.checking = true
        later { try { read() } finally { waiting.decrementAndGet(); show { session.checking = false } } }
    }

    /** One check from start to end. [quiet] is false in the background, where a change is told by an alert. */
    fun read(quiet: Boolean = true) {
        val now = System.currentTimeMillis()
        val opened = reader.lastOpened(now)
        val outcome = checker.check(reader.snapshot(now), opened)
        last = outcome.snapshot; this.opened = opened
        week = reader.data(startOfDay(now, 6), now)?.let { DataTotals.byApp(DataTotals.of(it, outcome.snapshot.apps.values)) }
        today = reader.data(startOfDay(now, 0), now)?.fold(DataUse()) { a, row -> a + row }
        val phone = build(now); publish(phone)
        Log.i(TAG, "checked apps=${phone.apps.size} shown=${phone.shown.size} new=${outcome.events.size} worth=${phone.worth.size} first=${outcome.first} ms=${System.currentTimeMillis() - now}")
        if (!quiet) { outcome.alerts.forEach { Notices(context).alert(it, phone) }; weekly(now, phone) }
    }
    fun runInBackground(done: () -> Unit) = later { try { if (store.prefs().started) { read(quiet = visible); searchNowAndThen() } } finally { show(done) } }

    private fun build(now: Long): Phone {
        val s = last!!; val events = store.events(); val kinds = store.kinds(); val kept = store.kept(); val state = reader.phone()
        val found = Findings.all(s, Facts(now, opened, week, kinds, events, kept, store.prefs().unusedDays))
        val patch = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(state.securityUpdate)!!.time }.getOrDefault(0)
        return Phone(s.takenAt, s.apps, found, events, opened, kinds, kept, reader.defaults(), state.screenLock, state.securityUpdate, patch, state.usbDebugging, Build.VERSION.RELEASE, store.prefs().unusedDays)
    }
    private fun publish(p: Phone) { show { session.phone = p; session.now = System.currentTimeMillis(); session.usage = p.usage }; Widgets.update(context, p, topData(p)) }
    /** The same facts judged again, after the person changed what they trust or what an app is for. */
    private fun again() = later { if (last == null) read() else publish(build(System.currentTimeMillis())) }

    fun topData(p: Phone): String? = week?.filterKeys { it in p.apps }?.maxByOrNull { it.value.total }?.takeIf { it.value.total > 0 }?.let { "Most data in 7 days: ${tessera.ui.Words.size(it.value.total)}, ${p.apps.getValue(it.key).label}" }

    private fun weekly(now: Long, phone: Phone) {
        val p = store.prefs(); val c = Calendar.getInstance().apply { timeInMillis = now }
        if (!p.weekly || c[Calendar.DAY_OF_WEEK] != Calendar.SUNDAY || c[Calendar.HOUR_OF_DAY] < 9 || now - p.lastWeekly < 2 * PhoneReader.DAY) return
        Notices(context).weekly(phone, now)
        p.copy(lastWeekly = now).let { n -> store.save(n); show { session.prefs = session.prefs.copy(lastWeekly = now) } }
    }

    /** What may have changed while the person was in Android's settings. */
    fun refresh() {
        session.now = System.currentTimeMillis(); session.usage = reader.hasUsageAccess(); session.photos = photos(); if (session.photos != Photos.NONE) session.photosRefused = false; session.notifications = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        // Stopping an app by hand also cancels its checks, so opening it again starts them again.
        if (session.prefs.started) CheckJob.start(context)
        if (session.prefs.started || session.phone != null) check()
    }

    // ---- Photo and video clutter ----
    // A search can take minutes the first time, so it has a thread of its own and the app list never waits for it.
    private val tidy = Executors.newSingleThreadExecutor { Thread(it, "tidy") }
    private var stop = AtomicBoolean()
    private fun photos() = if (!BuildConfig.PHOTOS) Photos.NONE else if (media.seesAll()) Photos.ALL else if (media.seesPicked()) Photos.PICKED else Photos.NONE
    override fun look() {
        session.photos = photos(); if (session.photos == Photos.NONE) return
        stop.set(true); val mine = AtomicBoolean(); stop = mine; session.search = Search(true); val rules = session.prefs.clean
        tidy.execute { if (!mine.get()) try { search(mine, rules) { d, n -> show { if (stop === mine) session.search = Search(true, d, n) } } } catch (e: Exception) { Log.e(TAG, "Search failed", e) } finally { show { if (stop === mine) session.search = Search() } } }
    }
    private fun search(mine: AtomicBoolean, rules: CleanRules, progress: (Int, Int) -> Unit) {
        val at = System.currentTimeMillis(); val found = media.search(store, rules, at, mine, progress) ?: return
        val apps = last?.let { s -> build(at).unused(at).sumOf { reader.size(it.pkg) ?: 0 } } ?: 0
        Log.i(TAG, "looked files=${found.piles.values.sumOf { p -> p.sumOf { it.items.size } }} bytes=${found.total} ms=${System.currentTimeMillis() - at}")
        show { session.clean = found; keepFound(found.total + apps, at) }
    }
    private fun keepFound(bytes: Long, at: Long) { session.change(session.prefs.copy(canFree = bytes, lookedAt = at)) }
    /** Once a day while charging, so that the widget doesn't show an old number. */
    private fun searchNowAndThen() {
        val p = store.prefs(); if (p.lookedAt == 0L || System.currentTimeMillis() - p.lookedAt < 20 * HOUR || photos() != Photos.ALL || session.search.running) return
        if (context.getSystemService(BatteryManager::class.java).isCharging) show { if (!visible) look() }
    }
    fun stopSearch() { stop.set(true) }

    // Android takes a limited number of files in one question, so a long list becomes several.
    private var waitingFiles: List<Media> = emptyList(); private var asked: List<Media> = emptyList(); private var removed = 0; private var freed = 0L
    override fun remove(files: List<Media>) {
        if (files.isEmpty()) return
        if (Build.VERSION.SDK_INT < 30) { later { val n = media.delete(files); show { gone(files); session.message = if (n == files.size) "${Words.plural(n, "file")} deleted" else "$n of ${files.size} files could be deleted" } }; return }
        waitingFiles = files; removed = 0; freed = 0; next()
    }
    private fun next() {
        val w = window; if (waitingFiles.isEmpty() || w == null) { if (removed > 0) session.message = if (session.prefs.bin) "${Words.plural(removed, "file")} moved to the bin. The space comes back when the bin is emptied." else "${Words.plural(removed, "file")} deleted, ${Words.size(freed)} freed"; return }
        if (Build.VERSION.SDK_INT < 30) return
        asked = waitingFiles.take(500); waitingFiles = waitingFiles.drop(500); val uris = asked.map(media::uri); val r = context.contentResolver
        w.confirm(if (session.prefs.bin) MediaStore.createTrashRequest(r, uris, true) else MediaStore.createDeleteRequest(r, uris))
    }
    fun confirmed(yes: Boolean) { if (yes) { removed += asked.size; freed += asked.sumOf { it.size }; gone(asked) } else waitingFiles = emptyList(); asked = emptyList(); next() }
    /** Takes files out of what was found at once, then looks again, because a group may have changed. */
    private fun gone(files: List<Media>) { val k = files.map { it.key }.toSet(); val c = session.clean ?: return
        val left = tessera.core.Clean(c.piles.mapValues { (_, p) -> p.mapNotNull { x -> val items = x.items.filter { it.key !in k }; if (items.isEmpty() || (x.keep != null && items.size < 2)) null else tessera.core.Pile(items, x.keep?.takeIf { it.key !in k } ?: if (x.keep != null) items.first() else null) } })
        keepFound((session.prefs.canFree - c.total + left.total).coerceAtLeast(0), System.currentTimeMillis()); session.clean = left; session.choice = tessera.core.Choice(); look() }
    override fun askPhotos() { window?.askForPhotos() }
    fun photosAnswered(refused: Boolean) { session.photos = photos(); session.photosRefused = refused && session.photos == Photos.NONE; if (session.photos != Photos.NONE) look() }
    override fun view(m: Media) { window?.view(media.uri(m), if (m.video) "video/*" else "image/*") }
    override fun addWidget(k: WidgetKind) { window?.let { Places.addWidget(it, k) } }
    override fun judgeAgain() = again()

    // ---- What the person decides ----
    override fun save(prefs: Prefs) { later { store.save(prefs); last?.let { Widgets.update(context, build(System.currentTimeMillis())) } }; if (prefs.started) CheckJob.start(context) }
    override fun save(rules: List<SavedRule>) = later { store.save(rules) }
    override fun keep(app: App, reasons: List<Finding>) { later { store.keep(app, reasons.toSet()) }; again() }
    fun keep(pkg: String) = later { if (last == null) read(); last?.apps?.get(pkg)?.let { a -> val p = build(System.currentTimeMillis()); store.keep(a, p.findings.filter { it.pkg == pkg }.toSet()) }; publish(build(System.currentTimeMillis())) }
    override fun unkeep(pkg: String) { later { store.unkeep(pkg) }; again() }
    override fun setKind(pkg: String, kind: Kind?) { later { store.setKind(pkg, kind) }; again() }
    override fun forget() = later { store.forget(); read(); show { session.clean = null; session.change(session.prefs.copy(canFree = -1, lookedAt = 0)); session.message = "History deleted" } }

    // ---- Data ----
    private val asOf = HashMap<Range, Long>()
    override fun loadData(range: Range) = later {
        val now = System.currentTimeMillis(); val apps = last?.apps?.values ?: return@later
        if (now - (asOf[range] ?: 0) < 60_000 && session.data[range] != null) return@later
        val from = startOfDay(now, range.days - 1)
        val rows = reader.data(from, now) ?: return@later show { session.data = emptyMap() }
        val bars = if (range == Range.DAY) (0 until 12).map { i -> val a = from + i * 2 * HOUR; if (a > now) DayUse(a, 0, 0) else reader.total(a, minOf(a + 2 * HOUR, now)).let { DayUse(a, it.first, it.second) } }
            else (range.days - 1 downTo 0).map { d -> val a = startOfDay(now, d); reader.total(a, if (d == 0) now else startOfDay(now, d - 1)).let { DayUse(a, it.first, it.second) } }
        val page = DataPage(range, bars, DataTotals.of(rows, apps)); asOf[range] = now
        show { session.data = session.data + (range to page) }
    }
    override fun loadApp(pkg: String) {
        loadData(Range.WEEK)
        later {
            val size = if (session.appSize[pkg] == null) reader.size(pkg) else null
            show { session.data[Range.WEEK]?.let { w -> session.appData = session.appData + (pkg to DataPage(Range.WEEK, emptyList(), w.entries.filter { pkg in it.pkgs })) }; if (size != null) session.appSize = session.appSize + (pkg to size) }
        }
    }

    // ---- An app file ----
    override fun pickFile() { window?.pickFile() }
    fun checkFile(uri: Uri) {
        session.file = FileCheck.Reading; if (nav.page != Page.File) nav.go(Page.File)
        later {
            val copy = File(context.cacheDir, "check.apk")
            val result = try {
                var name = ""; var size = 0L
                runCatching { context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) { name = c.getString(0).orEmpty(); size = c.getLong(1) } } }
                context.contentResolver.openInputStream(uri)!!.use { i -> copy.outputStream().use { i.copyTo(it) } }
                val a = reader.archive(copy.path)
                if (a == null) FileCheck.Unreadable else {
                    val asks = Levels.of(a.requested.map { Requested(it, true) }, Build.VERSION.SDK_INT, a.targetSdk).filterValues { it.isOn }.keys.sorted()
                    val more = listOfNotNull("Reading and controlling the screen".takeIf { a.accessibility }, "Reading your notifications".takeIf { a.listener }, "Being your keyboard".takeIf { a.keyboard }, "Locking or erasing the phone".takeIf { a.admin }, "Installing other apps".takeIf { "android.permission.REQUEST_INSTALL_PACKAGES" in a.requested }, "Drawing over other apps".takeIf { "android.permission.SYSTEM_ALERT_WINDOW" in a.requested })
                    FileCheck.Read(name.ifEmpty { "App file" }, a.label, if (size > 0) size else copy.length(), a.pkg, a.version, a.targetSdk, a.minSdk, asks, more, runCatching { a.icon?.toBitmap(186, 186)?.asImageBitmap() }.getOrNull(), last?.apps?.containsKey(a.pkg) == true)
                }
            } catch (e: Exception) { Log.i(TAG, "Unreadable file: ${e.javaClass.simpleName}"); FileCheck.Unreadable } finally { copy.delete() }
            show { session.file = result }
        }
    }

    // ---- Android's own screens ----
    override fun open(place: Place, pkg: String) { window?.let { Places.open(it, place, pkg) } }
    override fun askForNotifications() { window?.askForNotifications() }
    override fun saveReport(pdf: Boolean) { window?.saveReport(pdf) }
    fun writeReport(uri: Uri, pdf: Boolean) = later {
        val ok = runCatching {
            val p = build(System.currentTimeMillis())
            context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> if (pdf) Report.pdf(p, session.prefs, week, out) else out.write(Report.csv(p, week).toByteArray()) }
        }.onFailure { Log.e(TAG, "Report failed", it) }.isSuccess
        val said = if (ok) "Report saved" else "The report couldn’t be saved there"
        show { session.message = said }
    }

    // ---- Looks ----
    val fonts by lazy {
        fun f(id: Int, w: Int) = Font(id, FontWeight(w))
        Fonts(FontFamily(f(tessera.ui.R.font.daylight_300, 300), f(tessera.ui.R.font.daylight_400, 400), f(tessera.ui.R.font.daylight_600, 600)),
            FontFamily(f(tessera.ui.R.font.grid_400, 400), f(tessera.ui.R.font.grid_560, 560), f(tessera.ui.R.font.grid_600, 600)),
            FontFamily(f(tessera.ui.R.font.mosaic_400, 400), f(tessera.ui.R.font.mosaic_640, 640), f(tessera.ui.R.font.mosaic_780, 780)))
    }
    fun isDark(p: Prefs, c: Context) = when (p.theme) { "LIGHT" -> false; "DARK" -> true; else -> c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
    fun look(p: Prefs, c: Context, calm: Boolean = p.calm): Look {
        val dark = isDark(p, c)
        val accent = if (!p.wallpaper || Build.VERSION.SDK_INT < 31) null
            else if (dark) Color(c.getColor(android.R.color.system_accent1_200)) to Color(c.getColor(android.R.color.system_accent1_800))
            else Color(c.getColor(android.R.color.system_accent1_600)) to Color.White
        return Look.of(Design.entries.firstOrNull { it.name == p.design } ?: Design.DAYLIGHT, dark, calm, fonts, accent)
    }

    companion object {
        const val TAG = "tessera"
        const val HOUR = 3_600_000L
        /** Midnight [ago] days back, right even when the clocks change in between. */
        fun startOfDay(now: Long, ago: Int): Long = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.DAY_OF_YEAR, -ago) }.timeInMillis
    }
}
