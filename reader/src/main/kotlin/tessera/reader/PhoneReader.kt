package tessera.reader

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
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
        val powers = powers()
        // Our own app is always installed. If it is missing, Android gave us only part of the list.
        val complete = packages.any { it.packageName == context.packageName }
        return Snapshot(now, packages.mapNotNull { app(it, powers) }, complete)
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

    private fun app(p: PackageInfo, powers: Map<String, Set<Power>>): App? {
        val info = p.applicationInfo ?: return null
        val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0
        return App(
            pkg = p.packageName,
            label = info.loadLabel(pm).toString(),
            uid = info.uid,
            version = p.longVersionCode,
            installedAt = p.firstInstallTime,
            updatedAt = p.lastUpdateTime,
            access = Levels.of(requested(p, info), Build.VERSION.SDK_INT, info.targetSdkVersion),
            powers = powers[p.packageName].orEmpty(),
            source = if (system) Source.PREINSTALLED else source(p.packageName),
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

    fun source(pkg: String): Source {
        val installer: String?
        if (Build.VERSION.SDK_INT >= 30) {
            val s = runCatching { pm.getInstallSourceInfo(pkg) }.getOrNull() ?: return Source.UNKNOWN
            installer = s.installingPackageName
            if (Build.VERSION.SDK_INT >= 33) when (s.packageSource) {
                PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE, PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE -> return Source.FILE
            }
        } else installer = @Suppress("DEPRECATION") runCatching { pm.getInstallerPackageName(pkg) }.getOrNull()
        return when (installer) {
            null -> Source.UNKNOWN
            PLAY -> Source.PLAY
            // Before Android 13 a file opened by hand names Android's own installer screen.
            in FILE_INSTALLERS -> Source.FILE
            else -> if (isSystem(installer)) Source.OTHER_STORE else Source.UNKNOWN
        }
    }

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

    /** The last time each app was on screen. Null without usage access. An app that isn't in the map has no record of being opened. */
    fun lastOpened(now: Long = System.currentTimeMillis()): Map<String, Long>? {
        if (!hasUsageAccess()) return null
        val stats = context.getSystemService(UsageStatsManager::class.java).queryAndAggregateUsageStats(now - 2 * 365 * DAY, now)
        return stats.mapNotNull { (pkg, s) -> maxOf(s.lastTimeUsed, s.lastTimeVisible).takeIf { it > 0 }?.let { pkg to it } }.toMap()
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

    // ---- The phone itself ----

    data class PhoneState(val screenLock: Boolean, val securityUpdate: String, val usbDebugging: Boolean)

    fun phone() = PhoneState(
        screenLock = context.getSystemService(KeyguardManager::class.java).isDeviceSecure,
        securityUpdate = Build.VERSION.SECURITY_PATCH,
        usbDebugging = Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1,
    )

    companion object {
        const val DAY = 86_400_000L
        const val PLAY = "com.android.vending"
        val FILE_INSTALLERS = setOf("com.android.packageinstaller", "com.google.android.packageinstaller")
    }
}
