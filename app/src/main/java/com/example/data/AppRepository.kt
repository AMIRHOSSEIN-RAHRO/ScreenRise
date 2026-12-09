package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.usage.NetworkStatsManager
import android.app.usage.NetworkStats
import android.net.ConnectivityManager
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context, private val appDao: AppDao) {

    val targetAppsFlow: Flow<List<TargetApp>> = appDao.getTargetAppsFlow()
    val settingsFlow: Flow<AppSettings?> = appDao.getSettingsFlow()
    val weeklyUsageFlow: Flow<List<DailyUsage>> = appDao.getWeeklyUsageFlow()

    suspend fun getSettings(): AppSettings {
        return appDao.getSettings() ?: AppSettings().also {
            appDao.saveSettings(it)
        }
    }

    suspend fun saveSettings(settings: AppSettings) {
        appDao.saveSettings(settings)
    }

    suspend fun incrementDailyUsage(date: String, seconds: Int) = withContext(Dispatchers.IO) {
        val current = appDao.getDailyUsage(date) ?: DailyUsage(date, 0)
        appDao.insertDailyUsage(current.copy(secondsTracked = current.secondsTracked + seconds))
    }

    suspend fun saveDailyUsage(date: String, seconds: Int) = withContext(Dispatchers.IO) {
        appDao.insertDailyUsage(DailyUsage(date, seconds))
    }

    suspend fun saveAppDailyUsage(date: String, packageName: String, seconds: Int) = withContext(Dispatchers.IO) {
        appDao.insertAppDailyUsage(AppDailyUsage(date, packageName, seconds))
    }

    suspend fun getAppDailyUsage(date: String, packageName: String): Int = withContext(Dispatchers.IO) {
        appDao.getAppDailyUsage(date, packageName)?.secondsTracked ?: 0
    }

    suspend fun syncRealUsageFromSystem() = withContext(Dispatchers.IO) {
        try {
            val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager ?: return@withContext
            val selectedApps = appDao.getSelectedTargetApps().map { it.packageName }.toSet()
            if (selectedApps.isEmpty()) return@withContext

            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            
            // Query a broad range of last 8 days to now
            val cal = java.util.Calendar.getInstance()
            cal.add(java.util.Calendar.DAY_OF_YEAR, -8)
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            val startMillis = cal.timeInMillis
            val endMillis = System.currentTimeMillis()

            val statsList = usageStatsManager.queryUsageStats(
                android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                startMillis,
                endMillis
            )

            // Map of dateStr -> (packageName -> maxForegroundSeconds)
            val aggregated = mutableMapOf<String, MutableMap<String, Int>>()

            if (statsList != null) {
                for (stat in statsList) {
                    val pkg = stat.packageName
                    if (selectedApps.contains(pkg)) {
                        val midPoint = (stat.firstTimeStamp + stat.lastTimeStamp) / 2
                        val dateStr = sdf.format(java.util.Date(midPoint))
                        val seconds = (stat.totalTimeInForeground / 1000).toInt()
                        if (seconds > 0) {
                            val dayMap = aggregated.getOrPut(dateStr) { mutableMapOf() }
                            val currentVal = dayMap[pkg] ?: 0
                            dayMap[pkg] = Math.max(currentVal, seconds)
                        }
                    }
                }
            }

            // Sync database values for the last 7 days
            for (i in 0..6) {
                val loopCal = java.util.Calendar.getInstance()
                loopCal.add(java.util.Calendar.DAY_OF_YEAR, -i)
                val dateStr = sdf.format(loopCal.time)

                val dayMap = aggregated[dateStr]
                val totalDurationSecondsForDay = dayMap?.values?.sum() ?: 0

                val current = appDao.getDailyUsage(dateStr)
                val mergedSeconds = if (current != null) {
                    Math.max(current.secondsTracked, totalDurationSecondsForDay)
                } else {
                    totalDurationSecondsForDay
                }
                appDao.insertDailyUsage(DailyUsage(dateStr, mergedSeconds))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun updateTargetAppSelection(packageName: String, isSelected: Boolean) {
        appDao.updateTargetAppSelection(packageName, isSelected)
    }

    suspend fun getSelectedTargetApps(): List<TargetApp> {
        return appDao.getSelectedTargetApps()
    }

    /**
     * Syncs installed launcher apps on the device with the database.
     * Preserves the selection state of previously existing apps.
     */
    suspend fun syncInstalledApps() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
        val ownPackage = context.packageName

        val installedApps = resolveInfos.mapNotNull { info ->
            val packageName = info.activityInfo.packageName
            if (packageName == ownPackage) return@mapNotNull null
            val label = info.loadLabel(pm).toString()
            packageName to label
        }.toMap()

        val existingApps = appDao.getTargetAppsList().associateBy { it.packageName }

        val appsToInsert = installedApps.map { (packageName, appName) ->
            val existing = existingApps[packageName]
            TargetApp(
                packageName = packageName,
                appName = appName,
                isSelected = existing?.isSelected ?: false
            )
        }

        // Clean up uninstalled apps from DB
        // (Optional: if we want to remove apps from DB that are no longer installed)
        if (appsToInsert.isNotEmpty()) {
            appDao.insertTargetApps(appsToInsert)
        }
    }

    private fun getDeviceBytes(networkStatsManager: NetworkStatsManager, startTime: Long, endTime: Long): Long {
        var totalBytes = 0L
        if (startTime >= endTime) return 0L
        try {
            // WiFi
            val bucketWifi = networkStatsManager.querySummaryForDevice(
                ConnectivityManager.TYPE_WIFI,
                null,
                startTime,
                endTime
            )
            totalBytes += bucketWifi.rxBytes + bucketWifi.txBytes
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            // Mobile
            val bucketMobile = networkStatsManager.querySummaryForDevice(
                ConnectivityManager.TYPE_MOBILE,
                null,
                startTime,
                endTime
            )
            totalBytes += bucketMobile.rxBytes + bucketMobile.txBytes
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return totalBytes
    }

    private fun getUidBytes(networkStatsManager: NetworkStatsManager, uid: Int, startTime: Long, endTime: Long): Long {
        var totalBytes = 0L
        if (startTime >= endTime) return 0L
        val bucket = NetworkStats.Bucket()
        
        // WIFI
        try {
            val wifiStats = networkStatsManager.queryDetailsForUid(
                ConnectivityManager.TYPE_WIFI,
                null,
                startTime,
                endTime,
                uid
            )
            while (wifiStats.hasNextBucket()) {
                wifiStats.getNextBucket(bucket)
                totalBytes += bucket.rxBytes + bucket.txBytes
            }
            wifiStats.close()
        } catch (e: Exception) {
            // Ignored or logged
        }
        
        // MOBILE
        try {
            val mobileStats = networkStatsManager.queryDetailsForUid(
                ConnectivityManager.TYPE_MOBILE,
                null,
                startTime,
                endTime,
                uid
            )
            while (mobileStats.hasNextBucket()) {
                mobileStats.getNextBucket(bucket)
                totalBytes += bucket.rxBytes + bucket.txBytes
            }
            mobileStats.close()
        } catch (e: Exception) {
            // Ignored or logged
        }
        
        return totalBytes
    }

    suspend fun getInternetStatsSummary(rangeType: String): InternetStatsSummary = withContext(Dispatchers.IO) {
        val networkStatsManager = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
        val settings = appDao.getSettings() ?: AppSettings()
        val resetTime = settings.internetResetTimestamp
        
        val now = System.currentTimeMillis()
        
        // 1. Calculate boundaries
        val calendar = Calendar.getInstance()
        
        // Today
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val todayStart = maxOf(calendar.timeInMillis, resetTime)
        
        // This Week
        calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
        val weekStart = maxOf(calendar.timeInMillis, resetTime)
        
        // This Month
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        val monthStart = maxOf(calendar.timeInMillis, resetTime)
        
        // All Time
        val allTimeStart = maxOf(0L, resetTime)
        
        var todayTotal = 0L
        var weekTotal = 0L
        var monthTotal = 0L
        var allTimeTotal = 0L
        
        if (networkStatsManager != null) {
            todayTotal = getDeviceBytes(networkStatsManager, todayStart, now)
            weekTotal = getDeviceBytes(networkStatsManager, weekStart, now)
            monthTotal = getDeviceBytes(networkStatsManager, monthStart, now)
            allTimeTotal = getDeviceBytes(networkStatsManager, allTimeStart, now)
        }
        
        // 2. Query individual apps for the selected rangeType
        val listRangeStart = when (rangeType) {
            "TODAY" -> todayStart
            "WEEK" -> weekStart
            "MONTH" -> monthStart
            else -> allTimeStart
        }
        
        val appList = appDao.getTargetAppsList()
        val pm = context.packageManager
        val usages = mutableListOf<AppInternetUsage>()
        
        if (networkStatsManager != null) {
            for (app in appList) {
                try {
                    val appInfo = pm.getApplicationInfo(app.packageName, 0)
                    val uid = appInfo.uid
                    val bytes = getUidBytes(networkStatsManager, uid, listRangeStart, now)
                    if (bytes > 0) {
                        usages.add(AppInternetUsage(app.packageName, app.appName, bytes))
                    }
                } catch (e: Exception) {
                    // package not found or other issue
                }
            }
        }
        
        // Sort usages descending by bytes
        usages.sortByDescending { it.bytes }
        
        InternetStatsSummary(
            todayBytes = todayTotal,
            thisWeekBytes = weekTotal,
            thisMonthBytes = monthTotal,
            allTimeBytes = allTimeTotal,
            appUsages = usages
        )
    }
}
