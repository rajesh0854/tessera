package tessera.reader

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.app.usage.StorageStatsManager
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.storage.StorageManager
import android.provider.Telephony
import android.telecom.TelecomManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import tessera.core.App
import tessera.core.DataRow
import tessera.core.Levels
import tessera.core.Power
import tessera.core.Requested
import tessera.core.Snapshot
import tessera.core.Source

/**
 * The only place that asks Android anything. Every call here is open to an ordinary Play Store app,
 * and none of them changes the phone. Call it away from the main thread.
 */
class PhoneReader(private val context: Context) {
    private val pm: PackageManager = context.packageManager
    private val ops = context.getSystemService(AppOpsManager::class.java)

    fun snapshot(now: Long = System.currentTimeMillis()): Snapshot {
        val packages = packages()
        val powers = powers(); val icons = withIcon()
        // Our own app is always installed. If it is missing, Android gave us only part of the list.
        val complete = packages.any { it.packageName == context.packageName }
        return Snapshot(now, packages.mapNotNull { app(it, powers, icons) }, complete)
    }

    private fun packages(): List<PackageInfo> {
        val flags = PackageManager.GET_PERMISSIONS
        return when {
            Build.VERSION.SDK_INT >= 35 ->
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong() or PackageManager.MATCH_ARCHIVED_PACKAGES))
            Build.VERSION.SDK_INT >= 33 -> pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
            else -> @Suppress("DEPRECATION") pm.getInstalledPackages(flags)
        }
    }

    /** Apps with an icon in the app drawer, and the home screen itself. */
    private fun withIcon(): Set<String> = listOf(Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_HOME).flatMap { c ->
        val i = Intent(Intent.ACTION_MAIN).addCategory(c)
        if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0)) else pm.queryIntentActivities(i, 0)
    }.mapNotNull { it.activityInfo?.packageName }.toSet()

    private fun app(p: PackageInfo, powers: Map<String, Set<Power>>, icons: Set<String>): App? {
        val info = p.applicationInfo ?: return null
        val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
        val (source, store) = if (system) Source.PREINSTALLED to "" else origin(p.packageName)
        return App(
            pkg = p.packageName,
            label = info.loadLabel(pm).toString(),
            uid = info.uid,
            version = p.longVersionCode,
            installedAt = p.firstInstallTime,
            updatedAt = p.lastUpdateTime,
            access = Levels.of(requested(p, info), Build.VERSION.SDK_INT, info.targetSdkVersion),
            powers = powers[p.packageName].orEmpty(),
            source = source,
            store = store,
            hasIcon = p.packageName in icons,
            system = system,
            enabled = info.enabled,
            archived = Build.VERSION.SDK_INT >= 35 && info.isArchived,
            category = info.category,
        )
    }

    fun requested(p: PackageInfo, info: ApplicationInfo): List<Requested> {
        val names = p.requestedPermissions ?: return emptyList()
        val flags = p.requestedPermissionsFlags
        return names.mapIndexed { i, name ->
            val granted = flags != null && i < flags.size && flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
            // Only apps built for Android 5.1 or older need this second look.
            val off = granted && info.targetSdkVersion < 23 && AppOpsManager.permissionToOp(name)?.let { opAllowed(it, info.uid, p.packageName) } == false
            Requested(name, granted, off)
        }
    }

    /** Null when Android won't say. */
    fun opAllowed(op: String, uid: Int, pkg: String): Boolean? = when (opMode(op, uid, pkg)) {
        AppOpsManager.MODE_ALLOWED, AppOpsManager.MODE_FOREGROUND -> true
        AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> false
        else -> null
    }

    @Suppress("DEPRECATION")
    fun opMode(op: String, uid: Int, pkg: String): Int? = runCatching { ops.checkOpNoThrow(op, uid, pkg) }.getOrNull()

    fun source(pkg: String) = origin(pkg).first

    /** Where an app came from, and the store's own name when it is another store. */
    private fun origin(pkg: String): Pair<Source, String> {
        val installer: String?
        if (Build.VERSION.SDK_INT >= 30) {
            val s = runCatching { pm.getInstallSourceInfo(pkg) }.getOrNull() ?: return Source.UNKNOWN to ""
            installer = s.installingPackageName
            if (Build.VERSION.SDK_INT >= 33) when (s.packageSource) {
                PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE, PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE -> return Source.FILE to ""
            }
        } else installer = @Suppress("DEPRECATION") runCatching { pm.getInstallerPackageName(pkg) }.getOrNull()
        return when (installer) {
            null -> Source.UNKNOWN to ""
            PLAY -> Source.PLAY to ""
            // Before Android 13 a file opened by hand names Android's own installer screen.
            in FILE_INSTALLERS -> Source.FILE to ""
            else -> if (isSystem(installer)) Source.OTHER_STORE to label(installer) else Source.UNKNOWN to ""
        }
    }
    private fun label(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString() }.getOrDefault("")

    private fun isSystem(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(false)

    fun powers(): Map<String, Set<Power>> {
        val out = HashMap<String, MutableSet<Power>>()
        fun add(pkg: String?, p: Power) { if (pkg != null) out.getOrPut(pkg) { HashSet() } += p }
        context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .forEach { add(it.resolveInfo?.serviceInfo?.packageName, Power.ACCESSIBILITY) }
        // The same setting that NotificationManagerCompat.getEnabledListenerPackages reads.
        Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            .split(':').forEach { add(ComponentName.unflattenFromString(it)?.packageName, Power.NOTIFICATIONS) }
        context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.forEach { add(it.packageName, Power.KEYBOARD) }
        context.getSystemService(DevicePolicyManager::class.java).activeAdmins.orEmpty().forEach { add(it.packageName, Power.DEVICE_ADMIN) }
        return out
    }

    // ---- Facts that need usage access ----

    fun hasUsageAccess(): Boolean = when (opMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)) {
        AppOpsManager.MODE_ALLOWED -> true
        AppOpsManager.MODE_DEFAULT -> context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        else -> false
    }

    /**
     * The last time each app was on screen. Null without usage access. An app that isn't in the map has no record of being opened.
     * Android keeps days for about a week, weeks for a month, months for half a year and years for two, and one
     * long question is answered from the days alone. So each is asked for, and the latest moment wins.
     */
    fun lastOpened(now: Long = System.currentTimeMillis()): Map<String, Long>? {
        if (!hasUsageAccess()) return null
        val manager = context.getSystemService(UsageStatsManager::class.java); val out = HashMap<String, Long>()
        for ((interval, days) in listOf(UsageStatsManager.INTERVAL_YEARLY to 730, UsageStatsManager.INTERVAL_MONTHLY to 190, UsageStatsManager.INTERVAL_WEEKLY to 35, UsageStatsManager.INTERVAL_DAILY to 10))
            for (s in manager.queryUsageStats(interval, now - days * DAY, now).orEmpty()) {
                val at = maxOf(s.lastTimeUsed, s.lastTimeVisible)
                // Android fills an empty record with 1970 or a day either side of it.
                if (at in OLDEST..now + DAY && at > (out[s.packageName] ?: 0)) out[s.packageName] = at
            }
        return out
    }

    /** Raw data counters between two moments. Null without usage access. */
    fun data(from: Long, to: Long): List<DataRow>? {
        if (!hasUsageAccess()) return null
        val manager = context.getSystemService(NetworkStatsManager::class.java)
        return data(manager, false, from, to) + data(manager, true, from, to)
    }

    private fun data(manager: NetworkStatsManager, mobile: Boolean, from: Long, to: Long): List<DataRow> {
        @Suppress("DEPRECATION") val type = if (mobile) ConnectivityManager.TYPE_MOBILE else ConnectivityManager.TYPE_WIFI
        // From Android 10 a null subscriber means every SIM together, with no phone permission needed.
        val stats = manager.querySummary(type, null, from, to) ?: return emptyList()
        return stats.use {
            val out = ArrayList<DataRow>()
            val b = NetworkStats.Bucket()
            while (it.hasNextBucket()) if (it.getNextBucket(b))
                out += DataRow(b.uid, mobile, b.state == NetworkStats.Bucket.STATE_FOREGROUND, b.rxBytes, b.txBytes)
            out
        }
    }

    /** Data for the whole phone between two moments: Wi-Fi, then mobile. */
    fun total(from: Long, to: Long): Pair<Long, Long> {
        val m = context.getSystemService(NetworkStatsManager::class.java)
        @Suppress("DEPRECATION") fun one(type: Int) = runCatching { m.querySummaryForDevice(type, null, from, to)?.let { it.rxBytes + it.txBytes } }.getOrNull() ?: 0L
        @Suppress("DEPRECATION") return one(ConnectivityManager.TYPE_WIFI) to one(ConnectivityManager.TYPE_MOBILE)
    }

    /** The app and everything it stored, in bytes. Null without usage access. */
    fun size(pkg: String): Long? = runCatching {
        context.getSystemService(StorageStatsManager::class.java).queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle()).let { it.appBytes + it.dataBytes }
    }.getOrNull()

    /** What an app file says about itself. Android reads it; nothing in it runs and nothing is installed. */
    class Archive(val label: String, val pkg: String, val version: String, val targetSdk: Int, val minSdk: Int, val requested: List<String>, val icon: Drawable?, val accessibility: Boolean, val listener: Boolean, val admin: Boolean, val keyboard: Boolean)
    fun archive(path: String): Archive? = runCatching {
        val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS
        val p = (if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong())) else pm.getPackageArchiveInfo(path, flags)) ?: return null
        val info = p.applicationInfo ?: return null
        info.sourceDir = path; info.publicSourceDir = path
        val guards = (p.services.orEmpty().map { it.permission } + p.receivers.orEmpty().map { it.permission }).toSet()
        Archive(info.loadLabel(pm).toString(), p.packageName, p.versionName.orEmpty().ifEmpty { "${p.longVersionCode}" }, info.targetSdkVersion, info.minSdkVersion, p.requestedPermissions.orEmpty().toList(), runCatching { info.loadIcon(pm) }.getOrNull(),
            Manifest.permission.BIND_ACCESSIBILITY_SERVICE in guards, Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE in guards, Manifest.permission.BIND_DEVICE_ADMIN in guards, Manifest.permission.BIND_INPUT_METHOD in guards)
    }.getOrNull()

    /** The apps Android uses by default, with what for. */
    fun defaults(): List<Pair<String, String>> {
        fun by(i: Intent) = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" }
        return listOf("Text messages" to runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(), "Phone calls" to context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
            "Web browser" to by(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)), "Home screen" to by(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)))
            .mapNotNull { (role, pkg) -> pkg?.let { role to it } }
    }

    // ---- The phone itself ----

    data class PhoneState(val screenLock: Boolean, val securityUpdate: String, val usbDebugging: Boolean)

    fun phone() = PhoneState(
        screenLock = context.getSystemService(KeyguardManager::class.java).isDeviceSecure,
        securityUpdate = Build.VERSION.SECURITY_PATCH,
        usbDebugging = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1,
    )

    companion object {
        const val DAY = 86_400_000L
        /** 1 January 2015. Nothing on a phone this app runs on was opened before that. */
        private const val OLDEST = 1_420_070_400_000L
        const val PLAY = "com.android.vending"
        val FILE_INSTALLERS = setOf("com.android.packageinstaller", "com.google.android.packageinstaller")
    }
}
