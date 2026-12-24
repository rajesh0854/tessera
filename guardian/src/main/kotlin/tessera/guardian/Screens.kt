package tessera.guardian

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tessera.guard.Role
import tessera.guardian.ui.AllApps
import tessera.guardian.ui.Ask
import tessera.guardian.ui.GPage
import tessera.guardian.ui.GuardianApp
import tessera.guardian.ui.SimpleHome
import tessera.ui.Bars
import tessera.ui.Icons
import tessera.ui.LocalBars
import tessera.ui.LocalIcons
import tessera.ui.LocalLook
import tessera.ui.LocalSide

@Composable private fun bars(): Bars { val b = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues(); return Bars(b.calculateTopPadding(), b.calculateBottomPadding()) }

class MainActivity : ComponentActivity() {
    private val icons = AppIcons(); private var askedAt = 0L; private var on by mutableStateOf(false)
    private val notify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> guard.refresh()
        // A "no" faster than anyone can tap means Android didn't ask: it stops after two refusals. Its settings page is the only way left.
        if (!yes && SystemClock.elapsedRealtime() - askedAt < 600) open(ownNotices()) }
    private val role = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val g = guard; if (askedHome) { askedHome = false; if (!g.facts.isHome()) g.homeScreen(false) } else if (r.resultCode != RESULT_OK && SystemClock.elapsedRealtime() - askedAt < 600) open(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); g.refresh() }
    private var askedHome = false
    private fun ownNotices() = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state); enableEdgeToEdge(); window.isNavigationBarContrastEnforced = false; guard.window = this; if (state == null) follow(intent)
        setContent {
            val g = guard; val s = g.state; val config = LocalConfiguration.current; val context = LocalContext.current; var under by remember { mutableStateOf<Boolean?>(null) }
            val still = remember { Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }; val look = remember(s.setup, config) { g.look(s.setup, context, s.setup.calm || still) }
            BackHandler(g.nav.canGoBack) { g.nav.pop() }
            val light = !(under ?: look.dark); LaunchedEffect(light, look.dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = !look.dark } }
            // While someone looks at the app, it asks for news often. In the background Firebase does that, or the round every 15 minutes.
            LaunchedEffect(on) { while (on) { s.now = System.currentTimeMillis(); g.post(); delay(8_000) } }
            // The screen ends where the keyboard begins, so that a button at the bottom stays in sight.
            Box(Modifier.background(look.c.bg).imePadding()) { GuardianApp(s, g.nav, look, bars(), icons) { under = it } }
        }
    }
    override fun onStart() { super.onStart(); guard.window = this; guard.visible = true; guard.state.onScreen = true; on = true }
    override fun onResume() { super.onResume(); guard.refresh(); guard.loadApps() }
    override fun onStop() { super.onStop(); guard.visible = false; guard.state.onScreen = false; on = false }
    override fun onDestroy() { if (guard.window === this) guard.window = null; super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); follow(intent) }

    /** Alerts and widgets say where to go. */
    private fun follow(i: Intent) { val go = i.getStringExtra(GO) ?: return; val g = guard; val b = g.book
        if (go.startsWith("ward:") && b.wards.any { it.link.box == go.drop(5) }) { g.nav.start(GPage.FamilyHome); g.nav.go(GPage.OneWard(go.drop(5))) }
        else if (go == "sent" && b.setup.role == Role.PARENT) { g.nav.start(GPage.ParentHome); g.nav.go(GPage.SentLog) } else if (go == "home" && b.kin.isNotEmpty()) g.nav.start(GPage.ParentHome) else if (go == "home" && b.setup.role == Role.FAMILY && b.setup.name.isNotEmpty()) g.nav.start(GPage.FamilyHome) }

    private fun open(vararg i: Intent) { for (x in i.toList() + Intent(Settings.ACTION_SETTINGS)) try { startActivity(x); return } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { } }
    fun ask(a: Ask) { val me = Uri.parse("package:$packageName"); val roles = getSystemService(RoleManager::class.java); askedAt = SystemClock.elapsedRealtime()
        when (a) {
            Ask.NOTICES -> if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) notify.launch(Manifest.permission.POST_NOTIFICATIONS) else open(ownNotices())
            Ask.USAGE -> open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, me), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            Ask.CALLS -> if (roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) role.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            Ask.OVERLAY -> open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            Ask.BATTERY -> open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me))
            Ask.HOME -> if (guard.facts.isHome()) { guard.homeScreen(false); guard.refresh(); open(Intent(Settings.ACTION_HOME_SETTINGS)) } else { guard.homeScreen(true); askedHome = true; role.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
        } }
    companion object { const val GO = "go" }
}

/** The simple home screen: a few large buttons, and nothing that can be moved or lost by accident. */
class HomeActivity : ComponentActivity() {
    private val icons = AppIcons(); private var battery by mutableStateOf<Int?>(null); private var all by mutableStateOf(false); private var on by mutableStateOf(false)
    override fun onCreate(state: Bundle?) {
        super.onCreate(state); enableEdgeToEdge(); window.isNavigationBarContrastEnforced = false
        setContent {
            val g = guard; val s = g.state; val config = LocalConfiguration.current; val context = LocalContext.current; val look = remember(s.setup, config) { g.look(s.setup, context) }
            LaunchedEffect(look.dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !look.dark; isAppearanceLightNavigationBars = !look.dark } }
            LaunchedEffect(on) { while (on) { s.now = System.currentTimeMillis(); battery = g.facts.battery().first; delay(1000 - s.now % 1000 + 1000) } }
            BackHandler(true) { all = false }
            CompositionLocalProvider(LocalLook provides look, LocalBars provides bars(), LocalIcons provides icons, LocalSide provides 20.dp) { if (all) AllApps(s, ::go) { all = false } else SimpleHome(s, battery, ::go) { all = true } }
        }
    }
    private fun go(pkg: String) { val i = packageManager.getLaunchIntentForPackage(pkg); if (i == null) guard.say("This app isn’t on the phone any more") else guard.open(i) }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); all = false }
    override fun onStart() { super.onStart(); on = true; guard.loadApps() }
    override fun onStop() { super.onStop(); on = false }
}

/** App icons, read once each away from the main thread and dropped when memory is short. */
class AppIcons : Icons {
    private val cache = object : LruCache<String, ImageBitmap>(20 * 1024 * 1024) { override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4 }
    @Composable override fun of(pkg: String): ImageBitmap? {
        val context = LocalContext.current; val side = (72 * context.resources.displayMetrics.density).toInt(); var b by remember(pkg) { mutableStateOf(cache.get(pkg)) }
        LaunchedEffect(pkg) { if (b == null) b = withContext(Dispatchers.IO) { runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(side, side).asImageBitmap() }.getOrNull()?.also { cache.put(pkg, it) } } }
        return b
    }
}
