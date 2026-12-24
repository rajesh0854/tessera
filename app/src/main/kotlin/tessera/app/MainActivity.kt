package tessera.app

import android.Manifest
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.util.LruCache
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tessera.ui.Bars
import tessera.ui.Icons
import tessera.ui.Page
import tessera.ui.TesseraApp
import tessera.ui.Thumbs
import tessera.core.Media
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val icons = AppIcons()
    private val thumbs = PhotoThumbs()
    private var askedAt = 0L
    private val notify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { yes ->
        val took = SystemClock.elapsedRealtime() - askedAt; Log.i(Graph.TAG, "alerts allowed=$yes after ms=$took"); graph.refresh()
        // A "no" faster than anyone can tap means Android didn't ask: it stops after two refusals. Its settings page is the only way left.
        if (!yes && took < 600) { graph.session.message = "Android didn’t ask, so its settings opened instead."; Places.open(this, tessera.ui.Place.OWN_NOTIFICATIONS, "") }
    }
    private val file = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(graph::checkFile) }
    private val photos = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> val took = SystemClock.elapsedRealtime() - askedAt; graph.photosAnswered(refused = r.values.none { it } && took < 600) }
    private val confirm = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { graph.confirmed(it.resultCode == RESULT_OK) }
    private val pdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { it?.let { u -> graph.writeReport(u, true) } }
    private val csv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { u -> graph.writeReport(u, false) } }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state); enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        graph.window = this; if (state == null) follow(intent)
        setContent {
            val g = graph; val s = g.session; val config = LocalConfiguration.current; val context = LocalContext.current
            val still = remember { Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            val look = remember(s.prefs, config) { g.look(s.prefs, context, s.prefs.calm || still) }
            BackHandler(g.nav.canGoBack) { g.nav.pop() }
            val light = !(g.nav.darkTop ?: look.dark); LaunchedEffect(light, look.dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = !look.dark } }
            LaunchedEffect(Unit) { while (true) { delay(20_000); s.now = System.currentTimeMillis() } }
            val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
            TesseraApp(s, g.nav, look, Bars(bars.calculateTopPadding(), bars.calculateBottomPadding()), icons, thumbs)
        }
    }

    override fun onStart() { super.onStart(); graph.window = this; graph.visible = true }
    override fun onResume() { super.onResume(); graph.refresh() }
    override fun onStop() { super.onStop(); graph.visible = false }
    override fun onDestroy() { if (graph.window === this) graph.window = null; super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); follow(intent) }

    /** Alerts and widgets say where to go, and another app can share a file here. */
    private fun follow(i: Intent) {
        if (i.action == Intent.ACTION_SEND) { IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, Uri::class.java)?.let(graph::checkFile); return }
        val nav = graph.nav; if (!graph.session.prefs.started) return
        when (i.getStringExtra(GO)) {
            "app" -> { nav.start(Page.Main()); nav.go(Page.OneApp(i.getStringExtra(PKG)!!)) }
            "new" -> { nav.start(Page.Main()); nav.go(Page.NewApp(i.getStringExtra(PKG)!!)) }
            "week" -> { nav.start(Page.Main()); nav.go(Page.Weekly) }
            "home" -> nav.start(Page.Main())
            "data" -> nav.start(Page.Main(tessera.ui.Tab.DATA))
            "space" -> { nav.start(Page.Main()); nav.go(Page.Optimize); graph.look() }
        }
    }

    fun askForNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) { askedAt = SystemClock.elapsedRealtime(); notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
        else Places.open(this, tessera.ui.Place.OWN_NOTIFICATIONS, "")
    }
    fun askForPhotos() { askedAt = SystemClock.elapsedRealtime()
        photos.launch(when { Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED); Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            Build.VERSION.SDK_INT >= 30 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE); else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE) }) }
    fun confirm(question: PendingIntent) = confirm.launch(IntentSenderRequest.Builder(question.intentSender).build())
    fun view(uri: Uri, type: String) { try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: ActivityNotFoundException) { graph.session.message = "This phone has no app to open it" } }
    // Phones disagree about the type of an app file, so every file can be picked and the reader says when it isn't one.
    fun pickFile() = safely { file.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "application/zip")) }
    fun saveReport(asPdf: Boolean) = safely { val name = "Tessera report ${SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())}"; if (asPdf) pdf.launch("$name.pdf") else csv.launch("$name.csv") }
    private fun safely(body: () -> Unit) { try { body() } catch (_: ActivityNotFoundException) { graph.session.message = "This phone has no app for files" } }

    companion object { const val GO = "go"; const val PKG = "pkg" }
}

/** App icons, read once each away from the main thread and dropped when memory is short. */
class AppIcons : Icons {
    private val cache = object : LruCache<String, ImageBitmap>(28 * 1024 * 1024) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 }
    @Composable override fun of(pkg: String): ImageBitmap? {
        val context = LocalContext.current; val side = (72 * context.resources.displayMetrics.density).toInt()
        // Kept apart for each app: a row that is used again for another app must never show the last one's icon.
        var b by remember(pkg) { mutableStateOf(cache.get(pkg)) }
        LaunchedEffect(pkg) { if (b == null) b = withContext(Dispatchers.IO) { runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(side, side).asImageBitmap() }.getOrNull()?.also { cache.put(pkg, it) } } }
        return b
    }
}

/** Small pictures of photos and videos, made by Android and kept while there is room. */
class PhotoThumbs : Thumbs {
    private val cache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 }
    @Composable override fun of(m: Media): ImageBitmap? {
        val context = LocalContext.current; var b by remember(m.key) { mutableStateOf(cache.get(m.key)) }
        LaunchedEffect(m.key) { if (b == null) b = withContext(Dispatchers.IO) { runCatching { context.contentResolver.loadThumbnail(context.graph.media.uri(m), Size(320, 320), null).asImageBitmap() }.getOrNull()?.also { cache.put(m.key, it) } } }
        return b
    }
}
