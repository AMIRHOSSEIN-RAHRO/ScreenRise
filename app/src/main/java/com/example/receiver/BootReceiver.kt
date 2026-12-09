package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.AppDatabase
import com.example.service.FloatingWellbeingService
import com.example.service.WellbeingJobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext

        // Ensure JobScheduler watchdog is active
        WellbeingJobService.schedulePeriodicKeepAlive(appContext)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = AppDatabase.getDatabase(appContext)
                val settings = database.appDao().getSettings()

                if (settings != null && settings.onboardingCompleted && settings.systemActive) {
                    val serviceIntent = Intent(appContext, FloatingWellbeingService::class.java)
                    try {
                        appContext.startService(serviceIntent)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        // On Android 12+, background start may be blocked: fallback to native JobService rescue
                        WellbeingJobService.scheduleImmediateRescue(appContext)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                WellbeingJobService.scheduleImmediateRescue(appContext)
            }
        }
    }
}
