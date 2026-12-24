package tessera.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import tessera.core.Alert
import tessera.core.Findings
import tessera.core.Weekly
import tessera.ui.Phone
import tessera.ui.Words

/** Asks Android for a check every 15 minutes. Android decides when one really runs. */
class CheckJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean { graph.runInBackground { jobFinished(params, false) }; return true }
    // The next run finds whatever this one didn't, because nothing is saved until a check is whole.
    override fun onStopJob(params: JobParameters): Boolean { graph.stopSearch(); return false }

    companion object {
        private const val ID = 1
        private const val EVERY = 15 * 60_000L
        fun start(c: Context) {
            val s = c.getSystemService(JobScheduler::class.java)
            if (s.getPendingJob(ID) == null) s.schedule(JobInfo.Builder(ID, ComponentName(c, CheckJob::class.java)).setPeriodic(EVERY).setPersisted(true).build())
        }
    }
}

class Notices(private val c: Context) {
    private val m = c.getSystemService(NotificationManager::class.java)
    init {
        m.createNotificationChannel(NotificationChannel("changes", "New apps and access", NotificationManager.IMPORTANCE_DEFAULT))
        m.createNotificationChannel(NotificationChannel("weekly", "Weekly summary", NotificationManager.IMPORTANCE_LOW))
    }
    private fun go(to: String, pkg: String = "") = PendingIntent.getActivity(c, (to + pkg).hashCode(), Intent(c, MainActivity::class.java).setAction("$to:$pkg").putExtra(MainActivity.GO, to).putExtra(MainActivity.PKG, pkg), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun base(channel: String, title: String, text: String) = Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_note).setColor(c.getColor(R.color.icon_ground)).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true)
        // On a locked screen Android shows only that something came, not which app it is about.
        .setVisibility(Notification.VISIBILITY_PRIVATE)

    fun alert(a: Alert, p: Phone) {
        val here = a.pkg in p.apps; val open = go(if (!here) "home" else if (a.isNewApp) "new" else "app", a.pkg)
        val n = base("changes", Words.alertTitle(a), Words.alertText(a, p.apps[a.pkg])).setContentIntent(open)
        if (here) { n.addAction(Notification.Action.Builder(null, "Review", open).build())
            if (!a.isNewApp) n.addAction(Notification.Action.Builder(null, "Keep it", PendingIntent.getBroadcast(c, a.pkg.hashCode(), Intent(c, KeepReceiver::class.java).setAction(a.pkg), PendingIntent.FLAG_IMMUTABLE)).build()) }
        m.notify(a.pkg, 1, n.build())
    }
    fun weekly(p: Phone, now: Long) {
        val w = Weekly.of(p.events, now - 7 * Findings.DAY, now)
        fun n(x: List<String>, one: String, many: String) = if (x.isEmpty()) null else "${x.size} ${if (x.size == 1) one else many}"
        val parts = listOfNotNull(n(w.newApps, "new app", "new apps"), n(w.canDoMore, "app can do more", "apps can do more"), n(w.canDoLess, "app can do less", "apps can do less"), n(w.removed, "app removed", "apps removed"))
        m.notify("weekly", 2, base("weekly", "Your week in apps", if (parts.isEmpty()) "No app gained or lost access this week." else Words.join(parts).replaceFirstChar { it.uppercase() } + ".").setContentIntent(go("week")).build())
    }
    fun clear(pkg: String) = m.cancel(pkg, 1)
}

/** "Keep it" on an alert. The app stays quiet until it gains something new. */
class KeepReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val pkg = i.action ?: return; Notices(c).clear(pkg); val done = goAsync(); c.graph.keep(pkg); c.graph.runInBackground { done.finish() } }
}
