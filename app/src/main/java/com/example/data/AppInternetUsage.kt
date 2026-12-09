package com.example.data

data class AppInternetUsage(
    val packageName: String,
    val appName: String,
    val bytes: Long
)

data class InternetStatsSummary(
    val todayBytes: Long,
    val thisWeekBytes: Long,
    val thisMonthBytes: Long,
    val allTimeBytes: Long,
    val appUsages: List<AppInternetUsage>
)
