package com.example.service

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

object SettingsUtils {

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            powerManager.isIgnoringBatteryOptimizations(context.packageName)
        } else {
            true
        }
    }

    /**
     * Checks if MIUI / HyperOS AutoStart is granted via reflection on AppOpsManager.
     * OP_AUTO_START code in MIUI is 10008.
     * Returns true if allowed, false if denied/ignored, or null if not a Xiaomi device or reflection unavailable.
     */
    fun checkMiuiAutoStart(context: Context): Boolean? {
        val manufacturer = Build.MANUFACTURER.lowercase()
        if (!manufacturer.contains("xiaomi") && !manufacturer.contains("redmi") && !manufacturer.contains("poco")) {
            return null
        }
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val method = appOps.javaClass.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            val mode = method.invoke(appOps, 10008, Process.myUid(), context.packageName) as Int
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Returns true ONLY if the device actually has an OEM-level Auto-Start feature.
     * Devices without auto-start (like Google Pixel, Motorola, Nokia, Sony, standard AOSP) return false.
     */
    fun hasAutoStartFeature(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return manufacturer.contains("xiaomi") ||
                manufacturer.contains("redmi") ||
                manufacturer.contains("poco") ||
                manufacturer.contains("huawei") ||
                manufacturer.contains("honor") ||
                manufacturer.contains("oppo") ||
                manufacturer.contains("realme") ||
                manufacturer.contains("oneplus") ||
                manufacturer.contains("vivo") ||
                manufacturer.contains("iqoo") ||
                manufacturer.contains("asus")
    }

    /**
     * Real-time check to determine if the background stability dialog needs to be shown.
     * 1. If device is Xiaomi / Redmi / Poco:
     *    - Checks the real-time MIUI OP_AUTO_START system status.
     *    - If OP_AUTO_START is granted AND battery is ignoring optimizations (Unrestricted), returns false.
     *    - If either is missing, returns true.
     * 2. If device is an OEM with an Auto-Start manager (Huawei, Oppo, Vivo, etc.):
     *    - Since Android doesn't provide a public API for their proprietary autostart toggles,
     *      we verify if battery optimization is already Unrestricted. If battery is unrestricted, returns false.
     * 3. If device does NOT have an Auto-Start feature (Pixel, Moto, Samsung OneUI, Stock Android, etc.):
     *    - Only checks if battery optimization is ignored (isIgnoringBatteryOptimizations).
     *    - If ignored, returns false. If battery is still restricted, returns true (for battery optimization).
     */
    fun needsBackgroundProtectionSetup(context: Context): Boolean {
        val batteryIgnored = isIgnoringBatteryOptimizations(context)
        val miuiAutoStart = checkMiuiAutoStart(context)

        if (miuiAutoStart != null) {
            // Xiaomi device: accurate real-time check of both MIUI AutoStart and Battery Optimization
            return !(miuiAutoStart && batteryIgnored)
        }

        // For other OEMs: if battery optimization is already unrestricted/ignored, no need to bother user!
        return !batteryIgnored
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (e: Exception) {
                try {
                    val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(fallbackIntent)
                } catch (ex: Exception) {
                    ex.printStackTrace()
                    openAppDetailsSettings(context)
                }
            }
        }
    }

    fun requestDrawOverlays(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun requestUsageStats(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openAppDetailsSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getDeviceBrandName(): String {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> "شیائومی (Xiaomi / HyperOS / MIUI)"
            manufacturer.contains("samsung") -> "سامسونگ (Samsung OneUI)"
            manufacturer.contains("huawei") || manufacturer.contains("honor") -> "هواوی / آنر (Huawei / Honor)"
            manufacturer.contains("oppo") || manufacturer.contains("realme") || manufacturer.contains("oneplus") -> "اوپو / ریلمی / وان‌پلاس"
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> "ویوو (Vivo / iQOO)"
            else -> Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        }
    }

    fun isAutoStartBrand(): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return manufacturer.contains("xiaomi") ||
                manufacturer.contains("redmi") ||
                manufacturer.contains("poco") ||
                manufacturer.contains("huawei") ||
                manufacturer.contains("honor") ||
                manufacturer.contains("oppo") ||
                manufacturer.contains("realme") ||
                manufacturer.contains("oneplus") ||
                manufacturer.contains("vivo") ||
                manufacturer.contains("iqoo") ||
                manufacturer.contains("samsung") ||
                manufacturer.contains("asus")
    }

    fun getAutoStartInstructions(): List<String> {
        val manufacturer = Build.MANUFACTURER.lowercase()
        return when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> listOf(
                "۱. گزینه «شروع خودکار» (Autostart) را برای برنامه روشن کنید.",
                "۲. در بخش صرفه‌جویی باتری (Battery saver)، گزینه «بدون محدودیت» (No restrictions) را انتخاب کنید.",
                "۳. در بخش سایر مجوزها (Other permissions)، گزینه «نمایش پنجره‌های بازشو در پس‌زمینه» را فعال کنید."
            )
            manufacturer.contains("samsung") -> listOf(
                "۱. در تنظیمات باتری > محدودیت‌های پس‌زمینه، برنامه را به «برنامه‌هایی که هرگز به خواب نمی‌روند» (Never sleeping apps) اضافه کنید.",
                "۲. در صفحه اطلاعات برنامه (App Info)، باتری را روی «نامحدود» (Unrestricted) قرار دهید."
            )
            manufacturer.contains("huawei") || manufacturer.contains("honor") -> listOf(
                "۱. در بخش راه‌اندازی برنامه (App Launch)، مدیریت خودکار را خاموش کنید.",
                "۲. هر سه گزینه «راه‌اندازی خودکار»، «راه‌اندازی ثانویه» و «اجرا در پس‌زمینه» را فعال کنید."
            )
            manufacturer.contains("oppo") || manufacturer.contains("realme") || manufacturer.contains("oneplus") -> listOf(
                "۱. گزینه «اجازه شروع خودکار» (Allow Auto-launch) را روشن کنید.",
                "۲. اجازه فعالیت در پس‌زمینه (Allow background activity) را صادر کنید."
            )
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> listOf(
                "۱. در بخش مدیریت شروع خودکار (Autostart)، برنامه سلامت دیجیتال را فعال کنید.",
                "۲. مصرف باتری در پس‌زمینه را روی نامحدود قرار دهید."
            )
            else -> listOf(
                "۱. در بخش اطلاعات برنامه، مصرف باتری را روی حالت «نامحدود» (Unrestricted) قرار دهید.",
                "۲. گزینه شروع خودکار یا فعالیت در پس‌زمینه را روشن کنید."
            )
        }
    }

    fun openAutoStartSettings(context: Context): Boolean {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val intents = mutableListOf<Intent>()

        when {
            manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> {
                // MIUI / HyperOS AutoStart Activity
                intents.add(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
                // MIUI Action
                intents.add(Intent("miui.intent.action.OP_AUTO_START").addCategory(Intent.CATEGORY_DEFAULT))
                // MIUI Permissions Editor with package extra
                intents.add(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")).putExtra("extra_pkgname", context.packageName))
                intents.add(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity")).putExtra("extra_pkgname", context.packageName))
                // MIUI Power Settings
                intents.add(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.powercenter.PowerSettings")))
            }
            manufacturer.contains("samsung") -> {
                intents.add(Intent().setComponent(ComponentName("com.samsung.android.looper", "com.samsung.android.sm.ui.battery.BatteryActivity")))
                intents.add(Intent().setComponent(ComponentName("com.samsung.android.sm", "com.samsung.android.sm.ui.battery.BatteryActivity")))
                intents.add(Intent().setComponent(ComponentName("com.samsung.android.sm", "com.samsung.android.sm.ui.dashboard.SmartManagerDashBoardActivity")))
            }
            manufacturer.contains("huawei") || manufacturer.contains("honor") -> {
                intents.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")))
                intents.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")))
                intents.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity")))
            }
            manufacturer.contains("oppo") || manufacturer.contains("realme") || manufacturer.contains("oneplus") -> {
                intents.add(Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")))
                intents.add(Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")))
                intents.add(Intent().setComponent(ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")))
            }
            manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> {
                intents.add(Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")))
                intents.add(Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")))
                intents.add(Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")))
            }
        }

        // Generic app details settings is always the safest universal fallback where user can toggle Autostart
        intents.add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        })

        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (e: Exception) {
                // Try next candidate
            }
        }
        return false
    }
}
