package tessera.guardian

import android.app.NotificationManager
import android.app.role.RoleManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import tessera.guard.Act
import tessera.guard.Seen
import tessera.guard.Used
import tessera.guardian.ui.Allowed
import tessera.guardian.ui.AppTile
import tessera.reader.PhoneReader

/** Everything that is ever read from the phone, in one place. None of it is a message, a place, a photo or a contact. */
class Facts(private val c: Context) {
    private val reader = PhoneReader(c); private val pm = c.packageManager
    private val roles get() = c.getSystemService(RoleManager::class.java)

    fun seen(lastKnown: Long, now: Long = System.currentTimeMillis()): Seen { val (battery, charging) = battery(); val s = runCatching { reader.snapshot(now) }.getOrNull(); return Seen(now, battery, charging, lastUsed(lastKnown, now), s?.takeIf { it.complete }?.apps) }
    /** The sticky broadcast is the battery page's own source. */
    fun battery(): Pair<Int?, Boolean> { val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null to false
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100); return (if (level < 0 || scale <= 0) null else level * 100 / scale) to (i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) }

    /** Null without usage access. Only times are kept, never which app it was. */
    private fun lastUsed(lastKnown: Long, now: Long): Long? {
        if (!reader.hasUsageAccess()) return null
        val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(now - 4 * PhoneReader.DAY, now) ?: return lastKnown.takeIf { it > 0 }
        val out = ArrayList<Act>(); val e = UsageEvents.Event()
        while (events.getNextEvent(e)) out += Act(e.timeStamp, when (e.eventType) { UsageEvents.Event.KEYGUARD_HIDDEN -> Act.What.UNLOCKED; UsageEvents.Event.KEYGUARD_SHOWN -> Act.What.LOCKED; UsageEvents.Event.USER_INTERACTION -> Act.What.TOUCHED; UsageEvents.Event.ACTIVITY_RESUMED -> Act.What.OPENED; UsageEvents.Event.ACTIVITY_PAUSED -> Act.What.CLOSED; UsageEvents.Event.SCREEN_INTERACTIVE -> Act.What.LIT; UsageEvents.Event.SCREEN_NON_INTERACTIVE -> Act.What.DARK; else -> continue }, e.packageName.orEmpty())
        // Android forgets single events after some days. What was known before still holds then, because nothing newer happened.
        return Used.last(out, now, phoneApps(), c.getSystemService(PowerManager::class.java).isInteractive, Settings.System.getLong(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 0).takeIf { it > 0 })?.coerceAtLeast(lastKnown.takeIf { it <= now } ?: 0) ?: lastKnown.takeIf { it in 1..now } ?: reader.lastOpened(now)?.values?.filter { it <= now }?.maxOrNull()
    }
    private fun phoneApps() = setOfNotNull(c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage, c.getSystemService(TelecomManager::class.java)?.systemDialerPackage, "com.android.incallui", "com.samsung.android.incallui")

    fun country(): String = c.getSystemService(TelephonyManager::class.java)?.let { t -> t.simCountryIso.orEmpty().ifEmpty { t.networkCountryIso.orEmpty() } }.orEmpty()

    fun allowed() = Allowed(
        notices = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled(), usage = reader.hasUsageAccess(),
        calls = roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING), overlay = Settings.canDrawOverlays(c), battery = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName),
        hasCalls = roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY), strangersOnly = STRANGERS_ONLY,
    )
    fun isHome() = roles.isRoleHeld(RoleManager.ROLE_HOME)

    fun launchable(): List<AppTile> { val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return (if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0)) else pm.queryIntentActivities(i, 0)).map { AppTile(it.activityInfo.packageName, it.loadLabel(pm).toString()) }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() } }
    /** A first choice for the simple home screen: calling, messages, camera, photos, and what most people here use. */
    fun everyday(): List<String> { fun by(i: Intent) = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" }
        return listOfNotNull(c.getSystemService(TelecomManager::class.java)?.defaultDialerPackage, runCatching { Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull(), "com.whatsapp", by(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)), by(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://media/external/images/media"), "vnd.android.cursor.dir/image")), "com.google.android.apps.photos", "com.google.android.youtube", "com.google.android.apps.maps").distinct() }
}
