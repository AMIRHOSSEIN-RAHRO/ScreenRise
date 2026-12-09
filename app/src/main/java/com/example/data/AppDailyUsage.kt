package com.example.data

import androidx.room.Entity

@Entity(tableName = "app_daily_usage", primaryKeys = ["date", "packageName"])
data class AppDailyUsage(
    val date: String, // format YYYY-MM-DD
    val packageName: String,
    val secondsTracked: Int
)
