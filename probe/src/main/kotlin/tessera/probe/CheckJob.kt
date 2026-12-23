package tessera.probe

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import java.io.File

/** Asks Android for a check every 15 minutes and writes down when one really ran. Nothing else happens in it. */
class CheckJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val bucket = getSystemService(UsageStatsManager::class.java).appStandbyBucket
        val screenOn = getSystemService(PowerManager::class.java).isInteractive
        log(this).appendText("${System.currentTimeMillis()},$bucket,$screenOn\n")
        return false
    }

    override fun onStopJob(params: JobParameters) = false

    data class Check(val at: Long, val bucket: Int, val screenOn: Boolean)

    companion object {
        const val ID = 1
        const val EVERY = 15 * 60_000L

        fun log(c: Context) = File(c.filesDir, "checks.csv")
        fun scheduler(c: Context): JobScheduler = c.getSystemService(JobScheduler::class.java)
        fun isOn(c: Context) = scheduler(c).getPendingJob(ID) != null

        /** Starting over clears the old log, so gaps are only measured within one test. */
        fun start(c: Context): Boolean {
            log(c).writeText("")
            return scheduler(c).schedule(JobInfo.Builder(ID, ComponentName(c, CheckJob::class.java)).setPeriodic(EVERY).setPersisted(true).build()) == JobScheduler.RESULT_SUCCESS
        }

        fun stop(c: Context) = scheduler(c).cancel(ID)

        fun read(c: Context): List<Check> = log(c).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull {
            val f = it.split(',')
            if (f.size == 3) Check(f[0].toLongOrNull() ?: return@mapNotNull null, f[1].toIntOrNull() ?: 0, f[2] == "true") else null
        }
    }
}
