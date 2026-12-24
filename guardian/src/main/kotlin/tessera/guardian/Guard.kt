package tessera.guardian

import android.app.Application
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.AtomicFile
import android.util.Log
import android.widget.Toast
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import tessera.guard.Book
import tessera.guard.Caller
import tessera.guard.Kin
import tessera.guard.Link
import tessera.guard.Note
import tessera.guard.Parent
import tessera.guard.Postman
import tessera.guard.Role
import tessera.guard.Say
import tessera.guard.Setup
import tessera.guard.Sharing
import tessera.guard.Ward
import tessera.guard.Watch
import tessera.guard.Wire
import tessera.guardian.ui.Ask
import tessera.guardian.ui.GHost
import tessera.guardian.ui.GNav
import tessera.guardian.ui.GPage
import tessera.guardian.ui.GState
import tessera.guardian.ui.Invite
import tessera.guardian.ui.Unlock
import tessera.ui.Design
import tessera.ui.Fonts
import tessera.ui.Look
import tessera.ui.Words
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors

class GuardianApplication : Application() { val guard by lazy { Guard(this) }; override fun onCreate() { super.onCreate(); guard.start() } }
val Context.guard get() = (applicationContext as GuardianApplication).guard

/** Holds the book, and does what the screens, the widgets and Android's own events ask for. */
class Guard(val app: GuardianApplication) : GHost {
    private val main = Handler(Looper.getMainLooper())
    /** One line for reading the phone and one for the post, so that a slow connection never holds up a check. */
    private val work = Executors.newSingleThreadExecutor(); private val net = Executors.newSingleThreadExecutor(); private val disk = Executors.newSingleThreadExecutor()
    private val file = AtomicFile(File(app.filesDir, "book")); private val lock = Any(); private val writing = Any()
    @Volatile var book: Book = runCatching { Book.read(file.readFully().decodeToString()) }.getOrDefault(Book()); private set
    val state = GState(this); val nav: GNav; val facts = Facts(app); val notices = Notices(app); private val shop = Shop(this)
    var window: MainActivity? = null; @Volatile var visible = false; private var found: Kin? = null; @Volatile private var pressedAt = 0L

    init {
        state.testBuild = BuildConfig.FOR_TESTS; state.version = BuildConfig.VERSION_NAME; state.now = System.currentTimeMillis()
        val b = book; nav = GNav(when { b.kin.isNotEmpty() || (b.setup.role == Role.PARENT && b.sent.isNotEmpty()) -> GPage.ParentHome; b.setup.role == Role.FAMILY && b.setup.name.isNotEmpty() -> GPage.FamilyHome; else -> GPage.Start }); show()
    }
    val address get() = book.setup.server.takeIf { BuildConfig.FOR_TESTS && (it.startsWith("https://") || it.startsWith("http://127.0.0.1")) } ?: BuildConfig.SERVER
    private val postman get() = Postman(Wire(address), { book }, { change(it) })

    /** The only way the book changes. */
    fun change(f: (Book) -> Book) {
        val same = synchronized(lock) { val b = f(book); val same = b == book; book = b; same }; if (same) return
        if (Looper.myLooper() == Looper.getMainLooper()) disk.execute(::write) else write(); show()
    }
    private fun write() = synchronized(writing) { val b = book.write().toByteArray(); try { val o = file.startWrite(); try { o.write(b); file.finishWrite(o) } catch (e: IOException) { file.failWrite(o); throw e } } catch (e: IOException) { Log.e(TAG, "Could not save", e) } }
    private fun show() { if (Looper.myLooper() == Looper.getMainLooper()) showNow() else main.post(::showNow) }
    private fun showNow() { val b = book; val s = state; s.setup = b.setup.copy(homeOn = facts.isHome()); s.sharing = b.sharing; s.kin = b.kin; s.sent = b.sent; s.pausedUntil = b.pausedUntil; s.wards = b.wards; s.hasService = address.isNotEmpty(); if (s.unlock != Unlock.PENDING || b.unlocked) s.unlock = if (b.unlocked) Unlock.UNLOCKED else Unlock.LOCKED }
    fun onMain(f: () -> Unit) { main.post(f) }

    fun start() {
        val b = book; if (b.kin.isNotEmpty() || b.wards.isNotEmpty()) Rounds.start(app); if (b.setup.role == Role.FAMILY) shop.connect()
        Push.start(this); if (b.kin.isNotEmpty()) notices.on(b)
    }

    // ---- Rounds ----

    /** Looks at this phone, on the parent's side only, and writes down what the family should know. Call it away from the main thread. */
    private fun look() {
        val b = book; if (b.kin.isEmpty()) { if (b.wards.isNotEmpty()) Rounds.alarm(app, null); return }; val seen = facts.seen(b.memory.lastUsed); change { it.checked(seen) }
        Log.i(TAG, "looked battery=${seen.battery} charging=${seen.charging} apps=${seen.apps?.size} idle=${seen.lastUsed?.let { (seen.at - it) / 60_000 }} waiting=${book.out.size}")
        Rounds.alarm(app, Watch.nextLook(seen.lastUsed, book.sharing, book.memory)); notices.on(book)
    }
    /** Carries the post both ways. True when nothing is left waiting. Call it away from the main thread. */
    private fun carry(): Boolean {
        if (address.isEmpty()) return book.out.isEmpty(); if (book.kin.isEmpty() && book.wards.isEmpty() && book.out.isEmpty()) return true
        val p = postman; val sent = p.send(); val news = p.fetch { System.currentTimeMillis() }; if (news != null) p.register(if (book.setup.tellSilent) book.setup.silentHours else 0)
        main.post { state.online = news != null }; if (news != null) { tell(news); silent() }; Widgets.update(app); return sent
    }
    private fun tell(news: List<Postman.News>) {
        val now = System.currentTimeMillis()
        for (n in news) { val w = book.wards.firstOrNull { it.link == n.link }; if (w != null) { if (n.note.say != Say.STATUS) Log.i(TAG, "got ${n.note.say} after ms=${now - n.note.at}"); if (now - n.note.at < DAY && n.note.say != Say.STATUS) notices.alert(w, n.note, book.setup, now) } else if (n.note.say == Say.LEFT) { notices.gone(); if (book.kin.isEmpty()) stopWatching() else notices.on(book) } }
    }
    /** A parent's phone that nobody has heard from, told once for each silence. */
    private fun silent() { val s = book.setup; val now = System.currentTimeMillis(); if (!s.tellSilent) return
        for (w in book.wards) if (w.p.isSilent(now, s.silentHours) && w.p.toldSilent != w.p.heard) { notices.silent(w, now); change { it.ward(w.link.box) { p -> p.copy(toldSilent = p.heard) } } } }
    /** A whole round, from Android's schedule. [done] says whether everything went out. */
    fun round(done: (Boolean) -> Unit = {}) = work.execute { try { look() } catch (e: RuntimeException) { Log.e(TAG, "Check failed", e) }; post(done) }
    fun post(done: (Boolean) -> Unit = {}) { net.execute { val ok = try { carry() } catch (e: RuntimeException) { Log.e(TAG, "Post failed", e); false }; done(ok) } }
    /** From a push: Android gives it a few seconds, so it waits for the answer. */
    fun postNow() { val l = java.util.concurrent.CountDownLatch(1); post { l.countDown() }; l.await(18, java.util.concurrent.TimeUnit.SECONDS) }
    /** Something has to go out now, and again later if it can't. */
    private fun urgent(then: (Boolean) -> Unit = {}) { Rounds.soon(app); post(then) }
    private fun stopWatching() { Rounds.stop(app); notices.off(); Widgets.update(app) }

    fun call(c: Caller, warn: Boolean) { val at = System.currentTimeMillis(); val before = book.out.size; change { it.called(c, at) }; val told = if (book.out.size > before) book.kin.map { it.name } else emptyList()
        if (warn) main.post { Warning.show(app, c, told); notices.call(c, told) }; urgent() }
    fun push(token: String) { change { if (it.push == token) it else it.copy(push = token, pushTold = emptySet()) }; post() }

    // ---- What the screens ask for ----

    override fun save(s: Setup) { val b = book; change { it.copy(setup = s, pushTold = if (s.silentHours != it.setup.silentHours || s.tellSilent != it.setup.tellSilent || s.server != it.setup.server) emptySet() else it.pushTold) }
        if (s.role != b.setup.role && s.role == Role.FAMILY) shop.connect(); if (s.homeOn != b.setup.homeOn || s.design != b.setup.design || s.theme != b.setup.theme || s.button != b.setup.button) work.execute { Widgets.update(app) } }
    override fun save(s: Sharing) { change { it.copy(sharing = s) }; work.execute { look() } }

    override fun lookUp(code: String) {
        val l = Link.find(code) ?: return; state.invite = Invite.Looking
        net.execute { val f = if (address.isEmpty()) Postman.Found.NoNet else postman.lookUp(l); main.post { state.invite = when (f) { is Postman.Found.Yes -> { found = f.kin; Invite.Found(l, f.kin.name, f.kin.phone) }; Postman.Found.No -> Invite.NotFound; Postman.Found.Used -> Invite.Used; Postman.Found.NoNet -> Invite.NoNet } } }
    }
    override fun join(name: String) { val k = found ?: return; found = null; state.invite = Invite.None; change { it.join(k, name, System.currentTimeMillis()) }; Rounds.start(app); round(); urgent() }
    override fun leave(k: Kin) { change { it.leave(k, System.currentTimeMillis()) }; if (book.kin.isEmpty()) stopWatching() else notices.on(book); urgent() }
    override fun pause(until: Long?) { change { it.pause(until, System.currentTimeMillis()) }; notices.on(book); round(); urgent() }
    override fun callMe() {
        val now = System.currentTimeMillis(); val names = book.kin.map { it.name }; if (names.isEmpty()) { say("Connect someone in Tessera Guardian first"); return }
        // A shaking hand taps twice. That is one call for help.
        if (now - pressedAt < 8000) { say("${Words.join(names)} ${if (names.size == 1) "has" else "have"} been asked already"); return }; pressedAt = now
        Log.i(TAG, "pressed"); work.execute { change { it.tell(listOf(Note(Say.CALL_ME, now))) }; urgent { ok -> say(if (ok) "${Words.join(names)} will be asked to call you" else if (address.isEmpty()) "The alert service isn’t running yet" else "No internet. It goes as soon as there is.") } }
    }
    fun say(text: String) { main.post { if (visible) state.message = text else Toast.makeText(app, text, Toast.LENGTH_LONG).show() } }
    override fun ask(a: Ask) { window?.ask(a) }
    override fun dial(phone: String) = open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))
    override fun invite(name: String, phone: String) { change { it.invite(name, phone, System.currentTimeMillis()) }; Rounds.start(app); urgent() }
    override fun share(w: Ward) = open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Please install Tessera Guardian on your phone. Open it, tap “My family looks out for me” and enter this code: ${w.link.shown}"), null))
    override fun remove(w: Ward) { change { it.remove(w, System.currentTimeMillis()) }; notices.clear(w.link.box); urgent() }
    override fun seen(w: Ward) { notices.clear(w.link.box); val b = book; change { it.looked(w.link.box, System.currentTimeMillis()) }; if (book !== b) urgent() }
    override fun buy() { window?.let(shop::buy) }
    override fun restore() = shop.restore()
    override fun unlockForTest() { if (BuildConfig.FOR_TESTS) change { it.copy(unlocked = true) } }
    override fun refresh() { state.now = System.currentTimeMillis(); state.allowed = facts.allowed(); show(); round() }
    override fun addWidget() { window?.let { Widgets.add(it, if (book.setup.role == Role.PARENT) ButtonWidget::class.java else GlanceWidget::class.java) } }
    override fun paste(): String? = app.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(app)?.toString()
    fun open(i: Intent) { try { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { say("This phone has no app for that") } }

    fun loadApps() = work.execute { val a = facts.launchable(); main.post { state.apps = a }; if (book.setup.homeApps.isEmpty() && book.setup.role == Role.PARENT) { val first = facts.everyday().filter { p -> a.any { it.pkg == p } }.take(6); if (first.isNotEmpty()) change { it.copy(setup = it.setup.copy(homeApps = first)) } } }
    fun homeScreen(on: Boolean) = app.packageManager.setComponentEnabledSetting(ComponentName(app, HomeActivity::class.java), if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)

    // ---- Looks ----

    private val fonts by lazy { fun f(id: Int, w: Int) = Font(id, FontWeight(w))
        Fonts(FontFamily(f(tessera.ui.R.font.daylight_300, 300), f(tessera.ui.R.font.daylight_400, 400), f(tessera.ui.R.font.daylight_600, 600)), FontFamily(f(tessera.ui.R.font.grid_400, 400), f(tessera.ui.R.font.grid_560, 560), f(tessera.ui.R.font.grid_600, 600)), FontFamily(f(tessera.ui.R.font.mosaic_400, 400), f(tessera.ui.R.font.mosaic_640, 640), f(tessera.ui.R.font.mosaic_780, 780))) }
    fun look(s: Setup, c: Context, calm: Boolean = s.calm): Look { val dark = when (s.theme) { "LIGHT" -> false; "DARK" -> true; else -> c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }; return Look.of(Design.entries.firstOrNull { it.name == s.design } ?: Design.DAYLIGHT, dark, calm, fonts) }

    companion object { const val TAG = "guardian"; const val DAY = 86_400_000L }
}
