package com.example.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WellbeingJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val appContext = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(appContext)
                val settings = db.appDao().getSettings()
                if (settings != null && settings.systemActive && settings.onboardingCompleted) {
                    val serviceIntent = Intent(appContext, FloatingWellbeingService::class.java)
                    try {
                        appContext.startService(serviceIntent)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        return false
    }

    companion object {
        private const val PERIODIC_JOB_ID = 9001
        private const val RESCUE_JOB_ID = 9002

        fun schedulePeriodicKeepAlive(context: Context) {
            try {
                val jobScheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                val component = ComponentName(context, WellbeingJobService::class.java)
                val builder = JobInfo.Builder(PERIODIC_JOB_ID, component)
                    .setPeriodic(15 * 60 * 1000L) // 15 minutes periodic keep-alive
                    .setPersisted(true) // Survives phone reboot
                jobScheduler.schedule(builder.build())
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        fun scheduleImmediateRescue(context: Context) {
            try {
                val jobScheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                val component = ComponentName(context, WellbeingJobService::class.java)
                val builder = JobInfo.Builder(RESCUE_JOB_ID, component)
                    .setMinimumLatency(1000L) // Execute in ~1-3 seconds
                    .setOverrideDeadline(4000L)
                jobScheduler.schedule(builder.build())
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        fun cancelAll(context: Context) {
            try {
                val jobScheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                jobScheduler.cancel(PERIODIC_JOB_ID)
                jobScheduler.cancel(RESCUE_JOB_ID)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
