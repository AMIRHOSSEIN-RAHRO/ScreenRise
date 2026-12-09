package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Target Apps
    @Query("SELECT * FROM target_apps ORDER BY appName ASC")
    fun getTargetAppsFlow(): Flow<List<TargetApp>>

    @Query("SELECT * FROM target_apps ORDER BY appName ASC")
    suspend fun getTargetAppsList(): List<TargetApp>

    @Query("SELECT * FROM target_apps WHERE isSelected = 1")
    suspend fun getSelectedTargetApps(): List<TargetApp>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTargetApps(apps: List<TargetApp>)

    @Query("UPDATE target_apps SET isSelected = :isSelected WHERE packageName = :packageName")
    suspend fun updateTargetAppSelection(packageName: String, isSelected: Boolean)

    // Settings
    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun getSettingsFlow(): Flow<AppSettings?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSettings(): AppSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: AppSettings)

    // Daily Usage
    @Query("SELECT * FROM daily_usage ORDER BY date DESC LIMIT 7")
    fun getWeeklyUsageFlow(): Flow<List<DailyUsage>>

    @Query("SELECT * FROM daily_usage WHERE date = :date")
    suspend fun getDailyUsage(date: String): DailyUsage?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyUsage(usage: DailyUsage)

    // Per-App Daily Usage
    @Query("SELECT * FROM app_daily_usage WHERE date = :date AND packageName = :packageName")
    suspend fun getAppDailyUsage(date: String, packageName: String): AppDailyUsage?

    @Query("SELECT * FROM app_daily_usage WHERE date = :date")
    fun getAppDailyUsageForDateFlow(date: String): Flow<List<AppDailyUsage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppDailyUsage(usage: AppDailyUsage)
}
