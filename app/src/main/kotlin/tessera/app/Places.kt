package tessera.app

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import tessera.ui.Place
import tessera.ui.WidgetKind

/** Android's own pages. Phone makers leave some out, so each has a page above it to fall back on. */
object Places {
    fun intents(place: Place, pkg: String, own: String): List<Intent> {
        val app = Uri.parse("package:${pkg.ifEmpty { own }}"); val me = Uri.parse("package:$own")
        fun page(action: String, data: Uri? = null) = Intent(action, data)
        val details = page(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
        return when (place) {
            Place.APP_INFO -> listOf(details)
            Place.ACCESSIBILITY -> listOf(page(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Place.NOTIFICATION_READERS -> listOf(page(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            Place.KEYBOARDS -> listOf(page(Settings.ACTION_INPUT_METHOD_SETTINGS))
            Place.DEVICE_ADMIN -> listOf(Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.Settings\$DeviceAdminSettingsActivity")), page(Settings.ACTION_SECURITY_SETTINGS))
            Place.USAGE -> listOf(page(Settings.ACTION_USAGE_ACCESS_SETTINGS, me), page(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            Place.PRIVACY_DASHBOARD -> listOf(page(Settings.ACTION_PRIVACY_SETTINGS))
            Place.BATTERY -> listOf(page(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me))
            Place.LOCK -> listOf(page(DevicePolicyManager.ACTION_SET_NEW_PASSWORD), page(Settings.ACTION_SECURITY_SETTINGS))
            Place.UPDATE -> listOf(page("android.settings.SYSTEM_UPDATE_SETTINGS"), page(Settings.ACTION_DEVICE_INFO_SETTINGS))
            Place.DEVELOPER -> listOf(page(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            Place.OWN_NOTIFICATIONS -> listOf(page(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, own))
            Place.UNINSTALL -> listOf(page(Intent.ACTION_DELETE, app), details)
            Place.ADD_WIDGET -> emptyList()
        } + page(Settings.ACTION_SETTINGS)
    }

    fun addWidget(from: Activity, k: WidgetKind) {
        val m = from.getSystemService(AppWidgetManager::class.java)
        if (!m.isRequestPinAppWidgetSupported || !m.requestPinAppWidget(ComponentName(from, Widgets.of(k)), null, null)) from.graph.session.message = "Hold your home screen, tap Widgets and look for Tessera"
    }

    fun open(from: Activity, place: Place, pkg: String) {
        if (place == Place.ADD_WIDGET) {
            addWidget(from, WidgetKind.WIDE); return
        }
        for (i in intents(place, pkg, from.packageName)) try { from.startActivity(i); return } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
        from.graph.session.message = "This phone hides that page"
    }
}
