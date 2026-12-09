package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val widgetX: Int = 100,
    val widgetY: Int = 300,
    val widgetSizePercent: Int = 50, // 0 to 100 manual scale
    val opacity: Float = 0.8f,
    val showTimerText: Boolean = true,
    val playSound: Boolean = true,
    val vibrate: Boolean = true,
    val eyeCareEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val systemActive: Boolean = true,
    val testModeActive: Boolean = false,
    
    // Professional/Advanced Settings:
    val soundUriString: String = "",       // Custom ringtone URI from phone
    val neonColor: String = "CYAN",         // "CYAN", "GREEN", "PINK", "GOLD", "RED"
    val dailyGoalMinutes: Int = 45,         // Screen limit target in minutes
    val vibratePattern: String = "NORMAL",  // "SHORT", "NORMAL", "LONG", "HEARTBEAT"
    val timerIntervalMs: Int = 1000,        // Widget update speed
    val autoStartOnBoot: Boolean = true,    // Boot autostart
    val dndActive: Boolean = false,         // Quiet/Do Not Disturb hours
    val dndStartHour: Int = 22,
    val dndStartMinute: Int = 0,
    val dndEndHour: Int = 7,
    val dndEndMinute: Int = 0,
    val showGlowEffect: Boolean = true,      // Neon outer glow toggle
    val insideColor: String = "BLACK_45",    // "TRANSPARENT", "BLACK_45", "DARK_GRAY", "MATCH_NEON_20"
    val widgetEffect: String = "NONE",       // "NONE", "PROGRESS_5M"
    val widgetShape: String = "CIRCLE",      // "CIRCLE", "HOURGLASS"
    val dynamicTextColor: Boolean = false,   // Dynamic text color matching the active neon accent
    val nudgeTone: String = "FRIENDLY",      // "FRIENDLY", "FORMAL", "CARTOON", "ANGRY"
    val intentGatekeeperEnabled: Boolean = false,
    val activeConsentEnabled: Boolean = false,
    val dopamineKillerEnabled: Boolean = false,
    val disruptiveSoundEnabled: Boolean = false,
    val penaltyAccumulationEnabled: Boolean = false,
    val doubleDragEnabled: Boolean = false,
    val scrollSpeedBrakeEnabled: Boolean = false,
    val hapticFrictionEnabled: Boolean = false,
    val internetCostPerGbThousandToman: Double = 10.0,
    val internetResetTimestamp: Long = 0L,
    val disruptiveSoundStyle: String = "CDMA_PIP", // "CDMA_PIP" (standard button), "SHORT_TICK", "LONG_CONTINUOUS", "HEARTBEAT"
    val dopamineEffectStyle: String = "PARTICLES", // "PARTICLES", "BLACK_SCREEN"
    val dopamineIntensity: Float = 0.35f,
    val speedBrakeIntensity: String = "MEDIUM" // "LOW", "MEDIUM", "HIGH"
)
