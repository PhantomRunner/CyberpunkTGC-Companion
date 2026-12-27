package com.example.cyberpunktcg.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.example.cyberpunktcg.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

// Check for a release once a day, and when the app opens after a long pause.
class UpdateJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val work = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        work[params.jobId] = scope.launch {
            val again = UpdatePreferences(applicationContext).automatic &&
                AppUpdater.get(applicationContext).update(UpdateRequest.BACKGROUND)
            jobFinished(params, again)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work.remove(params.jobId)?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    internal companion object {
        private const val DAILY = 41
        private const val NOW = 42

        fun sync(context: Context) {
            // Debug builds use another application ID and key, so a release can never replace them.
            if (BuildConfig.DEBUG) return
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (!UpdatePreferences(context).automatic) {
                scheduler.cancel(DAILY)
                scheduler.cancel(NOW)
                return
            }
            // Scheduling again would restart the 24 hours, so a player who opens the app often would never get a check.
            if (scheduler.getPendingJob(DAILY) == null) {
                scheduler.schedule(job(context, DAILY).setPeriodic(TimeUnit.DAYS.toMillis(1)).build())
            }
            if (AppUpdater.get(context).checkOverdue && scheduler.getPendingJob(NOW) == null) {
                scheduler.schedule(job(context, NOW).build())
            }
        }

        // The APK is about 60 MB, so automatic downloads wait for an unmetered network.
        private fun job(context: Context, id: Int) =
            JobInfo.Builder(id, ComponentName(context, UpdateJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setBackoffCriteria(TimeUnit.MINUTES.toMillis(30), JobInfo.BACKOFF_POLICY_LINEAR)
                .setPersisted(true)
    }
}
