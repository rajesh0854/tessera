package tessera.guardian

import android.app.AlarmManager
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
import android.net.Uri
import android.os.Build
import tessera.guard.Book
import tessera.guard.Caller
import tessera.guard.Note
import tessera.guard.Parent
import tessera.guard.Say
import tessera.guard.Setup
import tessera.guard.Ward
import tessera.guardian.ui.GWords
import tessera.ui.Words

/** Android runs a round about every 15 minutes, and one more as soon as there is internet when something waits. */
class Rounds : JobService() {
    override fun onStartJob(p: JobParameters): Boolean { if (p.jobId == EVERY) guard.round { jobFinished(p, false) } else guard.post { ok -> jobFinished(p, !ok && guard.address.isNotEmpty()) }; return true }
    override fun onStopJob(p: JobParameters) = p.jobId == SOON

    companion object {
        private const val EVERY = 1; private const val SOON = 2; private const val HOUR = 3_600_000L
        private fun jobs(c: Context) = c.getSystemService(JobScheduler::class.java); private fun job(c: Context, id: Int) = JobInfo.Builder(id, ComponentName(c, Rounds::class.java))
        fun start(c: Context) { if (jobs(c).getPendingJob(EVERY) == null) jobs(c).schedule(job(c, EVERY).setPeriodic(15 * 60_000L).setPersisted(true).build()); alarm(c, null) }
        fun soon(c: Context) { jobs(c).schedule(job(c, SOON).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_LINEAR).setPersisted(true).build()) }
        fun stop(c: Context) { jobs(c).cancel(EVERY); c.getSystemService(AlarmManager::class.java).cancel(tick(c)) }
        private fun tick(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(c, Taps::class.java).setAction(Taps.TICK), PendingIntent.FLAG_IMMUTABLE)
        /** A phone that lies still puts jobs off for hours. This alarm still comes, so the quiet rule is on time and the family's screen stays fresh. */
        fun alarm(c: Context, at: Long?) { val hour = System.currentTimeMillis() + HOUR; c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, if (at == null) hour else at.coerceIn(System.currentTimeMillis() + 60_000, hour), tick(c)) }
    }
}

/** The alarm, and buttons outside the app: the widget and those on a notification. */
class Taps : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { when (i.action) { TICK -> { val done = goAsync(); c.guard.round { done.finish() } }; CALL_ME -> c.guard.callMe() } }
    companion object { const val TICK = "tick"; const val CALL_ME = "call me" }
}

class Notices(private val c: Context) {
    private val m = c.getSystemService(NotificationManager::class.java)
    init {
        fun make(id: String, name: String, level: Int, f: NotificationChannel.() -> Unit = {}) = m.createNotificationChannel(NotificationChannel(id, name, level).apply(f))
        make("on", "Guardian is on", NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) }; make("calls", "Warnings about calls", NotificationManager.IMPORTANCE_HIGH)
        make("callme", "Someone wants you to call", NotificationManager.IMPORTANCE_HIGH) { enableVibration(true); vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500) }
        make("loud", "Alerts with a sound", NotificationManager.IMPORTANCE_HIGH); make("quiet", "Alerts without a sound", NotificationManager.IMPORTANCE_LOW)
    }
    private fun go(to: String) = PendingIntent.getActivity(c, to.hashCode(), Intent(c, MainActivity::class.java).setAction(to).putExtra(MainActivity.GO, to), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun base(channel: String, title: String, text: String) = Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_note).setColor(c.getColor(R.color.icon_ground)).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
        // On a locked screen Android shows only that something came.
        .setVisibility(Notification.VISIBILITY_PRIVATE).setShowWhen(true).setAutoCancel(true)

    // ---- The parent's phone ----
    /** Always there while anything is shared, so that nobody is watched without seeing it. */
    fun on(b: Book) { if (b.kin.isEmpty()) return off(); val now = System.currentTimeMillis(); val names = Words.join(b.kin.map { it.name }); val one = b.kin.size == 1
        val (t, x) = if (b.isPaused(now)) "Paused" to (if (b.pausedUntil == Parent.FOREVER) "$names ${if (one) "hears" else "hear"} nothing until you turn it on." else "$names ${if (one) "hears" else "hear"} nothing until ${GWords.at(b.pausedUntil!!, now).removePrefix("at ")}.") else "$names ${if (one) "looks" else "look"} out for you" to "Tap to see what is shared, or to change it."
        m.notify(1, base("on", t, x).setOngoing(true).setAutoCancel(false).setShowWhen(false).setContentIntent(go("home")).addAction(Notification.Action.Builder(null, b.setup.button, PendingIntent.getBroadcast(c, 2, Intent(c, Taps::class.java).setAction(Taps.CALL_ME), PendingIntent.FLAG_IMMUTABLE)).build()).build()) }
    fun off() = m.cancel(1)
    fun call(x: Caller, told: List<String>) = m.notify(2, base("calls", GWords.caller(x.sign.name, x.region), GWords.advice(told)).setCategory(Notification.CATEGORY_CALL).setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(go("sent")).setTimeoutAfter(6 * 3_600_000L).build())
    fun gone() = m.notify(3, base("quiet", "Nobody is told any more", "The other phone ended the connection. You can start again with a new code.").setContentIntent(go("home")).build())

    // ---- The family's phone ----
    fun alert(w: Ward, n: Note, s: Setup, now: Long) {
        val b = base(if (n.say == Say.CALL_ME && Say.CALL_ME in s.loud) "callme" else if (n.say in s.loud) "loud" else "quiet", GWords.title(n, w.p.name), GWords.text(n, w.p.name, now)).setContentIntent(go("ward:${w.link.box}")).setWhen(n.at)
        if (n.say.isAlert && w.p.phone.isNotEmpty()) b.addAction(Notification.Action.Builder(null, "Call ${w.p.name}", PendingIntent.getActivity(c, w.link.box.hashCode() + 1, Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", w.p.phone, null)), PendingIntent.FLAG_IMMUTABLE)).build())
        // One line for each kind: a second low battery replaces the first instead of piling up.
        m.notify(w.link.box, 10 + n.say.ordinal, b.build())
    }
    fun silent(w: Ward, now: Long) = m.notify(w.link.box, 9, base("loud", "No word from ${w.p.name}’s phone", "Last heard ${GWords.at(w.p.heard, now)}. It may be off or without internet.").setContentIntent(go("ward:${w.link.box}")).build())
    fun clear(box: String) { for (n in m.activeNotifications) if (n.tag == box) m.cancel(box, n.id) }
}
