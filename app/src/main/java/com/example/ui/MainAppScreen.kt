package com.example.ui

import android.graphics.Bitmap
import android.media.RingtoneManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.data.AppSettings
import com.example.data.TargetApp
import com.example.data.AppInternetUsage
import com.example.data.InternetStatsSummary
import androidx.compose.ui.focus.onFocusChanged
import com.example.service.SettingsUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(
    viewModel: WellbeingViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settingsState.collectAsState()
    val targetApps by viewModel.targetAppsState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    var activeTab by remember { mutableStateOf(0) } // 0 = Target Apps, 1 = Settings

    // Check permissions
    var hasOverlay by remember { mutableStateOf(SettingsUtils.canDrawOverlays(context)) }
    var hasUsage by remember { mutableStateOf(SettingsUtils.hasUsageStatsPermission(context)) }
    var hasBattery by remember { mutableStateOf(SettingsUtils.isIgnoringBatteryOptimizations(context)) }
    var showAutoStartDialog by remember { mutableStateOf(false) }

    // Dynamic checks on resume
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasOverlay = SettingsUtils.canDrawOverlays(context)
                hasUsage = SettingsUtils.hasUsageStatsPermission(context)
                hasBattery = SettingsUtils.isIgnoringBatteryOptimizations(context)
                if (showAutoStartDialog && !SettingsUtils.needsBackgroundProtectionSetup(context)) {
                    showAutoStartDialog = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A)) // Slate 900
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
            // Header Dashboard
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(20.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Master activation switch
                        Switch(
                            checked = settings.systemActive,
                            onCheckedChange = { active ->
                                viewModel.updateSettings(settings.copy(systemActive = active))
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF38BDF8),
                                checkedTrackColor = Color(0xFF0EA5E9).copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.testTag("master_switch")
                        )

                        Text(
                            text = "سیستم هوشمند حفاظ",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Right
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (settings.systemActive) "درحال ردیابی و محافظت خودکار" else "غیرفعال است",
                        color = if (settings.systemActive) Color(0xFF34D399) else Color(0xFFEF4444),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val selectedCount = targetApps.count { it.isSelected }
                    Text(
                        text = "تعداد برنامه‌های تحت پایش: $selectedCount برنامه",
                        color = Color.LightGray,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (showAutoStartDialog) {
                val brandName = remember { SettingsUtils.getDeviceBrandName() }
                val hasAutoStart = remember { SettingsUtils.hasAutoStartFeature() }
                val instructions = remember { SettingsUtils.getAutoStartInstructions() }
                AlertDialog(
                    onDismissRequest = {
                        showAutoStartDialog = false
                    },
                    title = {
                        Text(
                            text = if (hasAutoStart) "پایداری پایش و شروع خودکار" else "پایداری پایش در پس‌زمینه",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    text = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "دستگاه شما: $brandName",
                                color = Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Right,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (hasAutoStart) {
                                    "سیستم‌عامل گوشی شما برای مدیریت باتری ممکن است سرویس پایش را متوقف کند. جهت کارکرد همیشگی، لطفاً دسترسی‌های زیر را فعال کنید:"
                                } else {
                                    "برای جلوگیری از توقف پایش سلامت توسط سیستم‌عامل، لطفاً مصرف باتری برنامه را روی حالت «نامحدود» (Unrestricted) قرار دهید:"
                                },
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Right,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                instructions.forEach { stepText ->
                                    Text(
                                        text = stepText,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        lineHeight = 18.sp,
                                        textAlign = TextAlign.Right,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (hasAutoStart) {
                                Button(
                                    onClick = {
                                        SettingsUtils.openAutoStartSettings(context)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "تنظیم شروع خودکار (Auto-Start)",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showAutoStartDialog = false
                        }) {
                            Text(
                                text = "بستن",
                                color = Color(0xFF38BDF8),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    },
                    containerColor = Color(0xFF1E293B)
                )
            }

            // Warnings Card if permissions missing
            if (!hasOverlay || !hasUsage || !hasBattery) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF7F1D1D)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "نیاز به اعطای مجوزهای سیستمی ⚠️",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "برای اجرای بدون توقف سرویس پایش و عدم بسته‌شدن برنامه توسط مدیریت باتری، مجوزهای زیر را فعال کنید.",
                            color = Color(0xFFFECACA),
                            fontSize = 12.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Right,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.Start,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (!hasUsage) {
                                Button(
                                    onClick = { SettingsUtils.requestUsageStats(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text("دسترسی کاربری", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            if (!hasOverlay) {
                                Button(
                                    onClick = { SettingsUtils.requestDrawOverlays(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text("نمایش روی برنامه‌ها", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            if (!hasBattery) {
                                Button(
                                    onClick = { SettingsUtils.requestIgnoreBatteryOptimizations(context) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text("رفع محدودیت باتری", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Button(
                                onClick = { SettingsUtils.openAutoStartSettings(context) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("شروع خودکار (Auto-Start)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Tab bar layout
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = Color(0xFF0F172A),
                contentColor = Color(0xFF38BDF8),
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                        color = Color(0xFF38BDF8)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("انتخاب برنامه‌ها", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    selectedContentColor = Color(0xFF38BDF8),
                    unselectedContentColor = Color.Gray
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("تنظیمات ابزارک", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    selectedContentColor = Color(0xFF38BDF8),
                    unselectedContentColor = Color.Gray
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("نمودار و آمار", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    selectedContentColor = Color(0xFF38BDF8),
                    unselectedContentColor = Color.Gray
                )
                Tab(
                    selected = activeTab == 3,
                    onClick = { activeTab = 3 },
                    text = { Text("مصرف اینترنت", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    selectedContentColor = Color(0xFF38BDF8),
                    unselectedContentColor = Color.Gray
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    0 -> {
                        AppsSelectorTab(
                            targetApps = targetApps,
                            searchQuery = searchQuery,
                            onSearchChange = { viewModel.setSearchQuery(it) },
                            onToggle = { pkg, selected ->
                                if (selected) {
                                    if (SettingsUtils.needsBackgroundProtectionSetup(context)) {
                                        showAutoStartDialog = true
                                    }
                                }
                                viewModel.toggleTargetApp(pkg, selected)
                            }
                        )
                    }
                    1 -> {
                        WidgetSettingsTab(
                            settings = settings,
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onResetOnboarding = { viewModel.resetOnboarding() }
                        )
                    }
                    2 -> {
                        val weeklyUsage by viewModel.weeklyUsageState.collectAsState()
                        WeeklyStatsTab(
                            weeklyUsage = weeklyUsage,
                            targetApps = targetApps,
                            dailyGoalMinutes = settings.dailyGoalMinutes,
                            onRefresh = { viewModel.syncRealUsage() }
                        )
                    }
                    3 -> {
                        val internetRange by viewModel.internetRange.collectAsState()
                        val internetStats by viewModel.internetStatsState.collectAsState()
                        InternetStatsTab(
                            stats = internetStats,
                            range = internetRange,
                            costPerGb = settings.internetCostPerGbThousandToman,
                            onRangeChange = { viewModel.setInternetRange(it) },
                            onCostChange = { viewModel.updateSettings(settings.copy(internetCostPerGbThousandToman = it)) },
                            onReset = { viewModel.resetInternetStats() },
                            onRefresh = { viewModel.loadInternetStats() }
                        )
                    }
                }
            }
        }
    }
    }
}

@Composable
fun AppsSelectorTab(
    targetApps: List<TargetApp>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Search TextField
        TextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("جستجوی برنامه...", color = Color.Gray, fontSize = 14.sp) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.Gray) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF1E293B),
                unfocusedContainerColor = Color(0xFF1E293B),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .testTag("app_search_field")
        )

        if (targetApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "هیچ برنامه‌ای یافت نشد.",
                    color = Color.Gray,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                items(targetApps, key = { it.packageName }) { app ->
                    AppSelectorRow(app = app, onToggle = { onToggle(app.packageName, it) })
                }
            }
        }
    }
}

@Composable
fun AppSelectorRow(
    app: TargetApp,
    onToggle: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!app.isSelected) }
            .testTag("app_item_${app.packageName}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Checkbox on the left (RTL style layout)
            Checkbox(
                checked = app.isSelected,
                onCheckedChange = onToggle,
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFF38BDF8),
                    checkmarkColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.testTag("checkbox_${app.packageName}")
            )

            // Icon + Name on the right
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = app.appName,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Right,
                    modifier = Modifier.padding(end = 12.dp)
                )

                AppIconImage(
                    packageName = app.packageName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        }
    }
}

@Composable
fun AppIconImage(packageName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }

    LaunchedEffect(packageName) {
        withContext(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val icon = pm.getApplicationIcon(packageName)
                val width = icon.intrinsicWidth.coerceAtLeast(1)
                val height = icon.intrinsicHeight.coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                icon.setBounds(0, 0, canvas.width, canvas.height)
                icon.draw(canvas)
                bitmap = bmp.asImageBitmap()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(Color.White.copy(alpha = 0.05f), CircleShape)
        )
    }
}

@Composable
fun WidgetSettingsTab(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onResetOnboarding: () -> Unit
) {
    val context = LocalContext.current

    // Launcher for Android native ringtone/notification sound picker
    val ringtoneLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == android.app.Activity.RESULT_OK) {
                val uri = result.data?.getParcelableExtra<android.net.Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                if (uri != null) {
                    try {
                        context.contentResolver.takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    onUpdateSettings(settings.copy(soundUriString = uri.toString()))
                }
            }
        }
    )

    // Helper to get friendly name of current ringtone
    val currentRingtoneName = remember(settings.soundUriString) {
        if (settings.soundUriString.isEmpty()) {
            "صدای پیش‌فرض سیستم"
        } else {
            try {
                val uri = android.net.Uri.parse(settings.soundUriString)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                ringtone?.getTitle(context) ?: "صدای سفارشی"
            } catch (e: Exception) {
                "صدای سفارشی"
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        // --- 1. PREVIEW & SANDBOX ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A).copy(alpha = 0.5f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Switch(
                        checked = settings.testModeActive,
                        onCheckedChange = { active ->
                            onUpdateSettings(settings.copy(testModeActive = active))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF)),
                        modifier = Modifier.testTag("toggle_test_mode")
                    )
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(
                            text = "حالت تست و پیش‌نمایش دایره",
                            color = Color(0xFF00E5FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "دایره تایمر را فوراً روی صفحه ظاهر کنید تا ابعاد و رنگ آن را آزمایش کنید.",
                            color = Color.LightGray,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Right,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // --- 2. BASIC SLIDERS ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${settings.widgetSizePercent}%",
                            color = Color(0xFF00E5FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "اندازه دایره شناور (تنظیم دستی)",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    Slider(
                        value = settings.widgetSizePercent.toFloat(),
                        onValueChange = { onUpdateSettings(settings.copy(widgetSizePercent = it.toInt())) },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF00E5FF),
                            activeTrackColor = Color(0xFF0EA5E9)
                        ),
                        modifier = Modifier.testTag("size_slider")
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${(settings.opacity * 100).toInt()}%",
                            color = Color(0xFF00E5FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "میزان شفافیت دایره تایمر",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    Slider(
                        value = settings.opacity,
                        onValueChange = { onUpdateSettings(settings.copy(opacity = it)) },
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF00E5FF),
                            activeTrackColor = Color(0xFF0EA5E9)
                        ),
                        modifier = Modifier.testTag("opacity_slider")
                    )
                }
            }
        }

        // --- 3. NEON THEME & CUSTOM COLOR ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "طرح رنگ نئونی ابزارک",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right
                    )
                    Text(
                        text = "یک رنگ ثابت انتخاب کنید یا اجازه دهید به صورت پویا براساس گذشت زمان تغییر کند",
                        color = Color.Gray,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    val colorOptions = listOf(
                        Triple("DYNAMIC", Color.White, "پویا"),
                        Triple("CYAN", Color(0xFF00E5FF), "آبی نئون"),
                        Triple("GREEN", Color(0xFF39FF14), "سبز نئون"),
                        Triple("PINK", Color(0xFFDF00FF), "صورتی"),
                        Triple("GOLD", Color(0xFFFFD700), "طلایی"),
                        Triple("RED", Color(0xFFFF3131), "قرمز نئون")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        colorOptions.forEach { (code, col, name) ->
                            val isSelected = settings.neonColor == code
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) Color(0xFF0F172A) else Color(0xFF334155).copy(
                                            alpha = 0.5f
                                        )
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) col else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        onUpdateSettings(settings.copy(neonColor = code))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = name,
                                    color = if (isSelected) col else Color.LightGray,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 3.5 CIRCLE INNER BACKGROUND COLOR ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "رنگ داخل دایره تایمر",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right
                    )
                    Text(
                        text = "رنگ پس‌زمینه بخش داخلی دایره را تغییر دهید یا آن را کاملاً شفاف کنید",
                        color = Color.Gray,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    val bgOptions1 = listOf(
                        Triple("TRANSPARENT", Color.Transparent, "کاملاً شفاف"),
                        Triple("BLACK_45", Color.Black.copy(alpha = 0.45f), "شیشه‌ای تیره"),
                        Triple("DARK_GRAY", Color(0xFF0F172A), "تیره کلاسیک")
                    )
                    val bgOptions2 = listOf(
                        Triple("MATCH_NEON_20", Color(0xFF00E5FF).copy(alpha = 0.3f), "هاله نئونی کم‌رنگ"),
                        Triple("MATCH_NEON_SOLID", Color(0xFF00E5FF), "رنگ نئون خالص (توپر)")
                    )

                    // Row 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bgOptions1.forEach { (code, col, name) ->
                            val isSelected = settings.insideColor == code
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) Color(0xFF0F172A) else Color(0xFF334155).copy(
                                            alpha = 0.5f
                                        )
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) Color(0xFF00E5FF) else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        onUpdateSettings(settings.copy(insideColor = code))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = name,
                                    color = if (isSelected) Color(0xFF00E5FF) else Color.LightGray,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Row 2
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bgOptions2.forEach { (code, col, name) ->
                            val isSelected = settings.insideColor == code
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) Color(0xFF0F172A) else Color(0xFF334155).copy(
                                            alpha = 0.5f
                                        )
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) Color(0xFF00E5FF) else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        onUpdateSettings(settings.copy(insideColor = code))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = name,
                                    color = if (isSelected) Color(0xFF00E5FF) else Color.LightGray,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 4. VISUAL TOGGLES ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    // Show Timer Text
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.showTimerText,
                            onCheckedChange = { onUpdateSettings(settings.copy(showTimerText = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF)),
                            modifier = Modifier.testTag("toggle_timer_text")
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text("نمایش زمان داخل دایره", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("زمان سپری شده به شکل دقیق MM:SS", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Glow Effect
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.showGlowEffect,
                            onCheckedChange = { onUpdateSettings(settings.copy(showGlowEffect = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF))
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text("افکت درخشش نئونی", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("روشنایی مضاعف لبه‌های ابزارک", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Timer Refresh Interval
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("سرعت به‌روزرسانی ابزارک", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("تعیین سرعت رفرش (سرعت بالا یا ذخیره باتری فوق‌العاده)", color = Color.Gray, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(8.dp))

                        val intervals = listOf(
                            500 to "سریع (نیم‌ثانیه‌ای)",
                            1000 to "عادی (۱ ثانیه)",
                            2000 to "اقتصادی (۲ ثانیه)"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            intervals.forEach { (ms, label) ->
                                val isSelected = settings.timerIntervalMs == ms
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) Color(0xFF0EA5E9).copy(alpha = 0.2f) else Color(0xFF334155).copy(alpha = 0.3f))
                                        .border(width = 1.dp, color = if (isSelected) Color(0xFF00E5FF) else Color.Transparent, shape = RoundedCornerShape(8.dp))
                                        .clickable { onUpdateSettings(settings.copy(timerIntervalMs = ms)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) Color(0xFF00E5FF) else Color.LightGray,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0F172A).copy(alpha = 0.5f))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "💡 تعیین سرعت رفرش مشخص می‌کند که ثانیه‌شمار دایره‌ی شناور چند وقت یک‌بار روی صفحه به‌روزرسانی شود. بازه‌ی نیم‌ثانیه‌ای (سریع) انیمیشن روان‌تری دارد اما انتخاب حالت عادی (۱ ثانیه) یا اقتصادی (۲ ثانیه) مصرف باتری گوشی شما را به حداقل ممکن می‌رساند.",
                                color = Color.Gray,
                                fontSize = 11.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.Right,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))

                        // Shape selection
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text("شکل ظاهری ابزارک شناور", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("انتخاب کنید ابزارک به صورت دایره نئونی کلاسیک باشد یا ساعت شنی متحرک", color = Color.Gray, fontSize = 11.sp, textAlign = TextAlign.Right)
                            Spacer(modifier = Modifier.height(8.dp))

                            val shapes = listOf(
                                "CIRCLE" to "دایره کلاسیک 🔴",
                                "HOURGLASS" to "ساعت شنی متحرک ⏳",
                                "TEXT_ONLY" to "فقط متن 📝"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                shapes.forEach { (sh, label) ->
                                    val isSelected = settings.widgetShape == sh
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) Color(0xFF0EA5E9).copy(alpha = 0.2f) else Color(0xFF334155).copy(alpha = 0.3f))
                                            .border(width = 1.dp, color = if (isSelected) Color(0xFF00E5FF) else Color.Transparent, shape = RoundedCornerShape(8.dp))
                                            .clickable { onUpdateSettings(settings.copy(widgetShape = sh)) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) Color(0xFF00E5FF) else Color.LightGray,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))

                        // Widget Effect selection
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text("افکت پیشرفت ابزارک (۵ دقیقه‌ای)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("پر شدن تدریجی لبه دایره یا ریزش شن‌های ساعت به مدت ۵ دقیقه و سپس رفرش مجدد", color = Color.Gray, fontSize = 11.sp, textAlign = TextAlign.Right)
                            Spacer(modifier = Modifier.height(8.dp))

                            val effects = listOf(
                                "NONE" to "بدون انیمیشن پیشرفت",
                                "PROGRESS_5M" to "چرخه پیشرفت ۵ دقیقه‌ای 🔄"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                effects.forEach { (eff, label) ->
                                    val isSelected = settings.widgetEffect == eff
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) Color(0xFF0EA5E9).copy(alpha = 0.2f) else Color(0xFF334155).copy(alpha = 0.3f))
                                            .border(width = 1.dp, color = if (isSelected) Color(0xFF00E5FF) else Color.Transparent, shape = RoundedCornerShape(8.dp))
                                            .clickable { onUpdateSettings(settings.copy(widgetEffect = eff)) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) Color(0xFF00E5FF) else Color.LightGray,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))

                        // Dynamic text color toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Switch(
                                checked = settings.dynamicTextColor,
                                onCheckedChange = { onUpdateSettings(settings.copy(dynamicTextColor = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF))
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text("رنگ متن داینامیک و پویا", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text("تغییر هوشمندانه رنگ ساعت بر اساس رنگ نئون فعال ابزارک", color = Color.Gray, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // --- 5. ADVANCED ALERTS & VIBRATIONS ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    // Title
                    Text(
                        text = "هشدارهای چندرسانه‌ای و ویبره",
                        color = Color(0xFF00E5FF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    )

                    // Vibrate toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.vibrate,
                            onCheckedChange = { onUpdateSettings(settings.copy(vibrate = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF)),
                            modifier = Modifier.testTag("toggle_vibration")
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text("هشدار لرزشی (ویبره)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("لرزش هوشمند با گذشت هر ۵ دقیقه", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    if (settings.vibrate) {
                        Spacer(modifier = Modifier.height(8.dp))
                        // Vibration Pattern Choices
                        Text("الگوی لرزش زنگ هشدار:", color = Color.LightGray, fontSize = 11.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Right)
                        Spacer(modifier = Modifier.height(6.dp))
                        val patterns = listOf(
                            "NORMAL" to "معمولی",
                            "SHORT" to "ضربه کوتاه",
                            "LONG" to "ممتد طولانی",
                            "HEARTBEAT" to "ضربان قلب"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            patterns.forEach { (code, label) ->
                                val isSelected = settings.vibratePattern == code
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) Color(0xFF0F172A) else Color(0xFF334155).copy(alpha = 0.4f))
                                        .border(width = 1.dp, color = if (isSelected) Color(0xFF00E5FF) else Color.Transparent, shape = RoundedCornerShape(8.dp))
                                        .clickable { onUpdateSettings(settings.copy(vibratePattern = code)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) Color(0xFF00E5FF) else Color.LightGray,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))

                    // Sound switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.playSound,
                            onCheckedChange = { onUpdateSettings(settings.copy(playSound = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF)),
                            modifier = Modifier.testTag("toggle_sound")
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text("هشدار صوتی (اعلان گوشی)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("پخش صدا با سپری شدن بازه‌های ۵ دقیقه‌ای", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    if (settings.playSound) {
                        Spacer(modifier = Modifier.height(10.dp))
                        // Sound URI selector button
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A).copy(alpha = 0.6f)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    try {
                                        val intent = android.content.Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "انتخاب صدای هشدار پایش")
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                            if (settings.soundUriString.isNotEmpty()) {
                                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, android.net.Uri.parse(settings.soundUriString))
                                            }
                                        }
                                        ringtoneLauncher.launch(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "خطا در باز کردن انتخابگر صدا", Toast.LENGTH_SHORT).show()
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color(0xFF00E5FF)
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("صدای اعلان فعال فعلی:", color = Color.Gray, fontSize = 10.sp)
                                    Text(
                                        text = currentRingtoneName,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Right
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))

                    // Nudge Tone selection
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("لحن و سبک پیام‌های تلنگر 🗣️", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("انتخاب کنید متون تلنگرها و انیمیشن‌های ظاهر شده با چه لحنی شما را متوجه کنند", color = Color.Gray, fontSize = 11.sp, textAlign = TextAlign.Right)
                        Spacer(modifier = Modifier.height(8.dp))

                        val tones = listOf(
                            "FRIENDLY" to "دوستانه 💙",
                            "FORMAL" to "رسمی 💼",
                            "CARTOON" to "کارتونی 👾",
                            "ANGRY" to "خشمگین 😡"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            tones.forEach { (tn, label) ->
                                val isSelected = settings.nudgeTone == tn
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isSelected) {
                                                when (tn) {
                                                    "ANGRY" -> Color(0xFFEF4444).copy(alpha = 0.2f)
                                                    "CARTOON" -> Color(0xFFD946EF).copy(alpha = 0.2f)
                                                    "FORMAL" -> Color(0xFF64748B).copy(alpha = 0.2f)
                                                    else -> Color(0xFF0EA5E9).copy(alpha = 0.2f)
                                                }
                                            } else {
                                                Color(0xFF334155).copy(alpha = 0.3f)
                                            }
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) {
                                                when (tn) {
                                                    "ANGRY" -> Color(0xFFEF4444)
                                                    "CARTOON" -> Color(0xFFD946EF)
                                                    "FORMAL" -> Color(0xFFE2E8F0)
                                                    else -> Color(0xFF00E5FF)
                                                }
                                            } else {
                                                Color.Transparent
                                            },
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onUpdateSettings(settings.copy(nudgeTone = tn)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) {
                                            when (tn) {
                                                "ANGRY" -> Color(0xFFFCA5A5)
                                                "CARTOON" -> Color(0xFFF0ABFC)
                                                "FORMAL" -> Color.White
                                                else -> Color(0xFF22D3EE)
                                            }
                                        } else {
                                            Color.LightGray
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 6. EYE CARE & SCHEDULING & GOALS ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = "تنظیمات زمان‌بندی و سلامت چشم",
                        color = Color(0xFF00E5FF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    )

                    // 20-20-20 Eye Care
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.eyeCareEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(eyeCareEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF)),
                            modifier = Modifier.testTag("toggle_eyecare")
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text("قانون سلامت چشم ۲۰-۲۰-۲۰", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("دعوت به ۲۰ ثانیه استراحت چشم پس از ۲۰ دقیقه استفاده مداوم", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))

                    // Daily goal slider
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${settings.dailyGoalMinutes} دقیقه", color = Color(0xFF00E5FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("هدف مجاز استفاده روزانه شبکه‌های اجتماعی", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("هدف‌گذاری روزانه شما جهت نمایش پیشرفت در نمودار گزارشات", color = Color.Gray, fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Slider(
                            value = settings.dailyGoalMinutes.toFloat(),
                            onValueChange = { onUpdateSettings(settings.copy(dailyGoalMinutes = it.toInt())) },
                            valueRange = 15f..120f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF0EA5E9))
                        )
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 12.dp))

                    // Do Not Disturb switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.dndActive,
                            onCheckedChange = { onUpdateSettings(settings.copy(dndActive = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF))
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text("ساعات سکوت (عدم مزاحمت شبانه)", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("غیرفعالسازی خودکار پایش و زنگ در بازه معین", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    if (settings.dndActive) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // End Hour
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text("تا ساعت (پایان)", color = Color.Gray, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            val newHour = (settings.dndEndHour + 1) % 24
                                            onUpdateSettings(settings.copy(dndEndHour = newHour))
                                        }
                                    ) {
                                        Text("+", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = String.format("%02d:00", settings.dndEndHour),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    IconButton(
                                        onClick = {
                                            val newHour = if (settings.dndEndHour - 1 < 0) 23 else settings.dndEndHour - 1
                                            onUpdateSettings(settings.copy(dndEndHour = newHour))
                                        }
                                    ) {
                                        Text("-", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Start Hour
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text("از ساعت (شروع)", color = Color.Gray, fontSize = 11.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            val newHour = (settings.dndStartHour + 1) % 24
                                            onUpdateSettings(settings.copy(dndStartHour = newHour))
                                        }
                                    ) {
                                        Text("+", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = String.format("%02d:00", settings.dndStartHour),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    IconButton(
                                        onClick = {
                                            val newHour = if (settings.dndStartHour - 1 < 0) 23 else settings.dndStartHour - 1
                                            onUpdateSettings(settings.copy(dndStartHour = newHour))
                                        }
                                    ) {
                                        Text("-", color = Color(0xFF00E5FF), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 7. SIGNAL TEST TRIGGER ---
        item {
            Button(
                onClick = {
                    try {
                        val uri = if (settings.soundUriString.isNotEmpty()) {
                            android.net.Uri.parse(settings.soundUriString)
                        } else {
                            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                        }
                        val r = RingtoneManager.getRingtone(context, uri)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                            r.audioAttributes = android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        } else {
                            @Suppress("DEPRECATION")
                            r.streamType = android.media.AudioManager.STREAM_ALARM
                        }
                        r.play()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    try {
                        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
                        val pattern = when (settings.vibratePattern) {
                            "SHORT" -> longArrayOf(0, 100)
                            "LONG" -> longArrayOf(0, 800)
                            "HEARTBEAT" -> longArrayOf(0, 150, 100, 150)
                            else -> longArrayOf(0, 300)
                        }
                        val audioAttributes = android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            vibrator.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1), audioAttributes)
                        } else {
                            @Suppress("DEPRECATION")
                            vibrator.vibrate(pattern, -1)
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                    Toast.makeText(context, "سیگنال آزمایشی با مشخصات جدید ارسال شد.", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF).copy(alpha = 0.2f)),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E5FF)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("test_alarm_volume_btn")
            ) {
                Text("تست سیگنال صوتی و لرزشی زنگ هشدار سفارشی", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // --- 6. SUPER DETERRENTS PANEL (۶ بازدارنده فوق العاده) ---
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E2E)),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFF3131).copy(alpha = 0.4f)),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⚡ ۶ بازدارنده قدرتمند و فوق‌العاده",
                            color = Color(0xFFFF3131),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Right
                        )
                    }
                    Text(
                        text = "با فعال‌سازی این سیستم‌های بازدارندگی، مقاومت و تنش فیزیکی/ذهنی را در استفاده افراطی از گوشی افزایش دهید تا وسوسه کار با شبکه‌های اجتماعی قطع شود.",
                        color = Color.Gray,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.padding(bottom = 16.dp).fillMaxWidth()
                    )

                    // 1. Intent Gatekeeper
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.intentGatekeeperEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(intentGatekeeperEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF3131)),
                            modifier = Modifier.testTag("toggle_intent_gatekeeper")
                        )
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("دروازه‌بان نیت (The Intent Gatekeeper)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("پرسش هدف ورود (کار ضروری/سرگرمی با تاخیر ورود) قبل از باز شدن برنامه‌ها", color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Right)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    // 2. Active Consent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.activeConsentEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(activeConsentEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF3131)),
                            modifier = Modifier.testTag("toggle_active_consent")
                        )
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("رضایت فعال و اصطکاک فیزیکی (Active Consent)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("مجبور کردن کاربر به لمس طولانی و ۳ ثانیه‌ای دکمه بستن برای ناپدید کردن پیام‌ها", color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Right)
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    // 3. Dopamine Killer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.dopamineKillerEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(dopamineKillerEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF3131)),
                            modifier = Modifier.testTag("toggle_dopamine_killer")
                        )
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("قاتل دوپامین (The Dopamine Killer)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("تیره و بی‌رنگ کردن صفحه (افکت خاکستری) در وضعیت قرمز برای خسته‌کننده شدن محیط برنامه", color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Right)
                        }
                    }

                    AnimatedVisibility(
                        visible = settings.dopamineKillerEnabled,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 12.dp)
                                .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(12.dp))
                                .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                "سبک جلوه قاتل دوپامین:",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val styles = listOf(
                                    Pair("PARTICLES", "ذرات متحرک"),
                                    Pair("BLACK_SCREEN", "صفحه سیاه ساده")
                                )
                                styles.forEach { (id, label) ->
                                    val isSelected = settings.dopamineEffectStyle == id
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .background(
                                                if (isSelected) Color(0x3300E5FF) else Color.Transparent,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.1f),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                onUpdateSettings(settings.copy(dopamineEffectStyle = id))
                                            }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.9f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${(settings.dopamineIntensity * 100).toInt()}%",
                                    color = Color(0xFF00E5FF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "شدت و غلظت جلوه:",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Slider(
                                value = settings.dopamineIntensity,
                                onValueChange = { onUpdateSettings(settings.copy(dopamineIntensity = it)) },
                                valueRange = 0.1f..0.9f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF00E5FF),
                                    activeTrackColor = Color(0xFF00E5FF),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.1f)
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("slider_dopamine_intensity")
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    // 4. Disruptive Sound
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.disruptiveSoundEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(disruptiveSoundEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF3131)),
                            modifier = Modifier.testTag("toggle_disruptive_sound")
                        )
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("صداهای آزاردهنده و تنش‌زا (Disruptive Sound)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("پخش متناوب بوق‌های استرس‌زا در وضعیت قرمز برای از بین بردن تمرکز حین پرسه زدن", color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Right)
                        }
                    }

                    AnimatedVisibility(
                        visible = settings.disruptiveSoundEnabled,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 12.dp)
                                .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(12.dp))
                                .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                "انتخاب سبک صدای تنش‌زا:",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val styles = listOf(
                                    Triple("CDMA_PIP", "دکمه معمولی", "طنین دکمه"),
                                    Triple("SHORT_TICK", "ضربه کوتاه", "تیک‌تاک استرسی"),
                                    Triple("LONG_CONTINUOUS", "ممتد طولانی", "آژیر هشدار"),
                                    Triple("HEARTBEAT", "ضربان قلب", "تپش تند")
                                )
                                styles.forEach { (id, label, desc) ->
                                    val isSelected = settings.disruptiveSoundStyle == id
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .background(
                                                if (isSelected) Color(0x33FF3131) else Color.Transparent,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) Color(0xFFFF3131) else Color.White.copy(alpha = 0.1f),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                onUpdateSettings(settings.copy(disruptiveSoundStyle = id))
                                            }
                                            .padding(vertical = 8.dp, horizontal = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) Color(0xFFFF8A8A) else Color.White.copy(alpha = 0.9f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            )
                                            Text(
                                                text = desc,
                                                color = if (isSelected) Color.White.copy(alpha = 0.7f) else Color.Gray.copy(alpha = 0.7f),
                                                fontSize = 7.5.sp,
                                                textAlign = TextAlign.Center,
                                                lineHeight = 9.sp,
                                                modifier = Modifier.padding(top = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    // 5. Penalty Accumulation
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.penaltyAccumulationEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(penaltyAccumulationEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF3131)),
                            modifier = Modifier.testTag("toggle_penalty_accumulation")
                        )
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("انباشت جریمه سرعت (Penalty Accumulation)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("شتاب‌دهی سه برابری به جریمه و انباشت سریع‌تر زمان وضعیت قرمز با عبور از حد مجاز روزانه", color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Right)
                        }
                    }



                    HorizontalDivider(color = Color.White.copy(alpha = 0.05f))

                    // 8. Haptic Friction
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = settings.hapticFrictionEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(hapticFrictionEnabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF3131)),
                            modifier = Modifier.testTag("toggle_haptic_friction")
                        )
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("اصطکاک لرزشی ممتد (Haptic Friction)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("ایجاد لرزش ریز و مداوم شبیه به حرکت روی سطح زبر به محض لمس صفحه در وضعیت قرمز", color = Color.Gray, fontSize = 10.sp, textAlign = TextAlign.Right)
                        }
                    }
                }
            }
        }

        // --- 9. CREATOR SECTION ---
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "طراحی و توسعه توسط amirhossein rahro",
                        color = Color.Gray.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "نسخه ۵.۰ • با افتخار برای ارتقای سلامت دیجیتال شما",
                        color = Color.Gray.copy(alpha = 0.5f),
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
fun WeeklyStatsTab(
    weeklyUsage: List<com.example.data.DailyUsage>,
    targetApps: List<com.example.data.TargetApp>,
    dailyGoalMinutes: Int,
    onRefresh: () -> Unit
) {
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val last7DaysList = remember(weeklyUsage) {
        val list = mutableListOf<com.example.data.DailyUsage>()
        for (i in 6 downTo 0) {
            val loopCal = java.util.Calendar.getInstance()
            loopCal.add(java.util.Calendar.DAY_OF_YEAR, -i)
            val dateStr = sdf.format(loopCal.time)
            val existing = weeklyUsage.find { it.date == dateStr }
            list.add(existing ?: com.example.data.DailyUsage(dateStr, 0))
        }
        list
    }

    val context = LocalContext.current
    var selectedPeriod by remember { mutableStateOf("TODAY") }
    val appUsageList = remember(weeklyUsage, targetApps, selectedPeriod) {
        val selected = targetApps.filter { it.isSelected }
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? android.app.usage.UsageStatsManager
        
        if (usageStatsManager != null && selected.isNotEmpty()) {
            val cal = java.util.Calendar.getInstance()
            when (selectedPeriod) {
                "WEEK" -> cal.add(java.util.Calendar.DAY_OF_YEAR, -6)
                "MONTH" -> cal.add(java.util.Calendar.DAY_OF_YEAR, -29)
            }
            // Start of period
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            val startMillis = cal.timeInMillis
            val endMillis = System.currentTimeMillis()
            
            val stats = usageStatsManager.queryAndAggregateUsageStats(startMillis, endMillis)
            selected.map { app ->
                val stat = stats[app.packageName]
                val seconds = if (stat != null) (stat.totalTimeInForeground / 1000).toInt() else 0
                app to seconds
            }.sortedByDescending { it.second }
        } else {
            selected.map { it to 0 }
        }
    }

    val totalSeconds = last7DaysList.sumOf { it.secondsTracked }
    val avgSeconds = if (last7DaysList.isNotEmpty()) totalSeconds / last7DaysList.size else 0
    val maxSeconds = last7DaysList.maxOfOrNull { it.secondsTracked }?.coerceAtLeast(1) ?: 1

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        // Summary Cards Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Avg card
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("میانگین روزانه", color = Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatTimeCompact(avgSeconds),
                            color = Color(0xFF34D399),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right
                        )
                    }
                }

                // Total card
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("کل زمان پایش شده", color = Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatTimeCompact(totalSeconds),
                            color = Color(0xFF38BDF8),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right
                        )
                    }
                }
            }
        }

        // Bar Chart Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "به‌روزرسانی آمار",
                                tint = Color(0xFF00E5FF)
                            )
                        }

                        Text(
                            text = "نمودار مصرف در هفت روز گذشته",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Right
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))

                    val goalSeconds = dailyGoalMinutes * 60
                    val maxScale = maxOf(maxSeconds, goalSeconds, 60)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        // 1. Grid Background Canvas
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val h = size.height - 30.dp.toPx() // leave space for bottom labels
                            
                            // 50% line
                            drawLine(
                                color = Color.White.copy(alpha = 0.05f),
                                start = androidx.compose.ui.geometry.Offset(0f, h * 0.5f),
                                end = androidx.compose.ui.geometry.Offset(size.width, h * 0.5f),
                                strokeWidth = 1.dp.toPx()
                            )
                            // 100% line
                            drawLine(
                                color = Color.White.copy(alpha = 0.05f),
                                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                                end = androidx.compose.ui.geometry.Offset(size.width, 0f),
                                strokeWidth = 1.dp.toPx()
                            )
                        }

                        // 2. Daily Goal Line
                        if (dailyGoalMinutes > 0) {
                            val goalPercentage = goalSeconds.toFloat() / maxScale
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp) // height of bars area
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 18.dp)
                            ) {
                                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                    val h = size.height
                                    val y = h - (h * goalPercentage)
                                    drawLine(
                                        color = Color(0xFFFF3131).copy(alpha = 0.7f), // Neon Red goal line
                                        start = androidx.compose.ui.geometry.Offset(0f, y),
                                        end = androidx.compose.ui.geometry.Offset(size.width, y),
                                        strokeWidth = 1.5.dp.toPx(),
                                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(15f, 10f), 0f)
                                    )
                                }

                                Text(
                                    text = "هدف: ${dailyGoalMinutes}دقیقه",
                                    color = Color(0xFFFF3131),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 4.dp)
                                        .offset(y = (-14).dp)
                                )
                            }
                        }

                        // 3. Bars Row
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            last7DaysList.forEach { day ->
                                val fraction = day.secondsTracked.toFloat() / maxScale
                                val barHeightDp = if (day.secondsTracked == 0) 0f else (fraction * 110f).coerceAtLeast(6f)
                                val isExceeded = day.secondsTracked > goalSeconds && dailyGoalMinutes > 0

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    // Time label above bar
                                    Text(
                                        text = formatTimeBar(day.secondsTracked),
                                        color = if (isExceeded) Color(0xFFFF3131) else Color.LightGray,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))

                                    // Colored bar
                                    Box(
                                        modifier = Modifier
                                            .width(14.dp)
                                            .height(barHeightDp.dp)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(
                                                if (isExceeded) Color(0xFFFF3131) // Neon Red if exceeded
                                                else Color(0xFF00E5FF) // Neon Cyan
                                            )
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Day abbreviation
                                    Text(
                                        text = getPersianDayAbbreviation(day.date),
                                        color = Color.Gray,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tips Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "توصیه روز برای محافظت از چشم",
                            color = Color(0xFF38BDF8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "استفاده روزانه کمتر از ۲ ساعت از شبکه‌های اجتماعی به طور مستقیم، تمرکز ذهنی را تا ۴۰٪ ارتقا می‌دهد.",
                            color = Color.LightGray,
                            fontSize = 11.sp,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Right
                        )
                    }
                }
            }
        }

        // App-by-app usage report
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    val periodLabel = when (selectedPeriod) {
                        "WEEK" -> "این هفته"
                        "MONTH" -> "این ماه"
                        else -> "امروز"
                    }
                    val periodSubLabel = when (selectedPeriod) {
                        "WEEK" -> "لیست برنامه‌های تحت پایش به همراه دقیق‌ترین مدت استفاده ثبت‌شده در ۷ روز اخیر از سیستم"
                        "MONTH" -> "لیست برنامه‌های تحت پایش به همراه دقیق‌ترین مدت استفاده ثبت‌شده در ۳۰ روز اخیر از سیستم"
                        else -> "لیست برنامه‌های تحت پایش به همراه دقیق‌ترین مدت استفاده ثبت‌شده امروز از سیستم"
                    }

                    Text(
                        text = "میزان مصرف برنامه‌های هدف ($periodLabel) 📱",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = periodSubLabel,
                        color = Color.Gray,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    )

                    // Period Selection Tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val periods = listOf(
                            "MONTH" to "این ماه 🗓️",
                            "WEEK" to "این هفته 📅",
                            "TODAY" to "امروز 📱"
                        )
                        periods.forEach { (per, label) ->
                            val isSelected = selectedPeriod == per
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) Color(0xFF00E5FF).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.04f))
                                    .border(width = 1.dp, color = if (isSelected) Color(0xFF00E5FF) else Color.Transparent, shape = RoundedCornerShape(8.dp))
                                    .clickable { selectedPeriod = per },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Color(0xFF00E5FF) else Color.LightGray,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    if (appUsageList.isEmpty()) {
                        Text(
                            text = "هنوز برنامه‌ای برای پایش انتخاب نکرده‌اید یا مجوزی فعال نیست.",
                            color = Color.Gray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        )
                    } else {
                        val periodDays = when (selectedPeriod) {
                            "WEEK" -> 7
                            "MONTH" -> 30
                            else -> 1
                        }
                        appUsageList.forEachIndexed { index, (app, seconds) ->
                            val goalSec = dailyGoalMinutes * 60 * periodDays
                            val fraction = if (goalSec > 0) (seconds.toFloat() / goalSec).coerceIn(0f, 1f) else 0f
                            val isExceeded = seconds > goalSec && dailyGoalMinutes > 0

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Duration text
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(
                                        text = formatTimeDetailed(seconds),
                                        color = if (isExceeded) Color(0xFFFF3131) else Color(0xFF00E5FF),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (isExceeded) {
                                        Text(
                                            text = "⚠️ حد مجاز رد شد!",
                                            color = Color(0xFFFF3131),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                // App Name & Package
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = app.appName,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = app.packageName,
                                        color = Color.Gray,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            // Progress bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color.White.copy(alpha = 0.05f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .background(
                                            if (isExceeded) Color(0xFFFF3131) else Color(0xFF00E5FF)
                                        )
                                )
                            }
                            if (index < appUsageList.size - 1) {
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatTimeDetailed(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return when {
        h > 0 -> "$h ساعت و $m دقیقه"
        m > 0 -> "$m دقیقه و $s ثانیه"
        else -> "$s ثانیه"
    }
}

fun getPersianDayAbbreviation(dateStr: String): String {
    try {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val date = sdf.parse(dateStr) ?: return ""
        val cal = java.util.Calendar.getInstance()
        cal.time = date
        return when (cal.get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.SATURDAY -> "شنبه"
            java.util.Calendar.SUNDAY -> "۱شنبه"
            java.util.Calendar.MONDAY -> "۲شنبه"
            java.util.Calendar.TUESDAY -> "۳شنبه"
            java.util.Calendar.WEDNESDAY -> "۴شنبه"
            java.util.Calendar.THURSDAY -> "۵شنبه"
            java.util.Calendar.FRIDAY -> "جمعه"
            else -> ""
        }
    } catch (e: Exception) {
        return ""
    }
}

fun formatTimeCompact(seconds: Int): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return if (hours > 0) {
        "$hours ساعت و $minutes دقیقه"
    } else {
        "$minutes دقیقه"
    }
}

fun formatTimeBar(seconds: Int): String {
    val minutes = seconds / 60
    return "${minutes}د"
}

@Composable
fun InternetStatsTab(
    stats: InternetStatsSummary?,
    range: String,
    costPerGb: Double,
    onRangeChange: (String) -> Unit,
    onCostChange: (Double) -> Unit,
    onReset: () -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    var showResetDialog by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    var costInputText by remember { mutableStateOf(if (costPerGb == 0.0) "" else costPerGb.toString()) }

    LaunchedEffect(costPerGb) {
        if (!isFocused) {
            costInputText = if (costPerGb == 0.0) "" else costPerGb.toString()
        }
    }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("بازنشانی آمار مصرف اینترنت", fontWeight = FontWeight.Bold, color = Color.White) },
            text = { Text("آیا مطمئن هستید که می‌خواهید تمام آمار مصرف اینترنت را بازنشانی کنید؟ پس از بازنشانی، مصرف جدید از این لحظه محاسبه خواهد شد.", color = Color.LightGray) },
            confirmButton = {
                Button(
                    onClick = {
                        onReset()
                        showResetDialog = false
                        Toast.makeText(context, "آمار مصرف اینترنت بازنشانی شد", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("بله، بازنشانی شود", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("انصراف", color = Color.Gray)
                }
            },
            containerColor = Color(0xFF1E293B)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Selector Ranges Header
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val ranges = listOf(
                        "TODAY" to "امروز",
                        "WEEK" to "هفته",
                        "MONTH" to "ماه",
                        "ALL" to "همه"
                    )
                    ranges.forEach { (key, label) ->
                        val isSelected = range == key
                        Button(
                            onClick = { onRangeChange(key) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) Color(0xFF0284C7) else Color.Transparent,
                                contentColor = if (isSelected) Color.White else Color.Gray
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 2. Summary stats cards
        item {
            if (stats == null) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                }
            } else {
                val activeBytes = when (range) {
                    "TODAY" -> stats.todayBytes
                    "WEEK" -> stats.thisWeekBytes
                    "MONTH" -> stats.thisMonthBytes
                    else -> stats.allTimeBytes
                }
                
                // Estimate Cost
                val activeGb = activeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                val totalCostThousandToman = activeGb * costPerGb
                val totalCostToman = totalCostThousandToman * 1000.0

                val costText = if (totalCostThousandToman >= 1.0) {
                    String.format("%,.1f هزار تومان", totalCostThousandToman)
                } else {
                    String.format("%,.0f تومان", totalCostToman)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Usage card
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("کل مصرف اینترنت", color = Color.Gray, fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = formatBytes(activeBytes),
                                color = Color(0xFF38BDF8),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Cost card
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.3f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("هزینه تقریبی هدر رفته", color = Color.Gray, fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = costText,
                                color = Color(0xFF10B981),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 3. Price per GB Input & Reset Button card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "تنظیمات قیمت اینترنت",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = costInputText,
                            onValueChange = { newValue ->
                                if (newValue.all { it.isDigit() || it == '.' }) {
                                    costInputText = newValue
                                    val parsed = newValue.toDoubleOrNull()
                                    if (parsed != null && parsed >= 0.0) {
                                        onCostChange(parsed)
                                    } else if (newValue.isEmpty()) {
                                        onCostChange(0.0)
                                    }
                                }
                            },
                            label = { Text("هزینه هر گیگ (هزار تومان)", color = Color.Gray) },
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isFocused = it.isFocused }
                                .testTag("input_internet_cost_per_gb"),
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                                imeAction = androidx.compose.ui.text.input.ImeAction.Done
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color.Gray.copy(alpha = 0.5f)
                            )
                        )

                        Button(
                            onClick = { showResetDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444).copy(alpha = 0.15f), contentColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444)),
                            modifier = Modifier.height(56.dp).testTag("btn_reset_internet_stats")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("بازنشانی آمار", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 4. List header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "مصرف برنامه‌ها در این بازه",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "تعداد: ${stats?.appUsages?.size ?: 0}",
                    color = Color.Gray,
                    fontSize = 11.sp
                )
            }
        }

        // 5. Apps list
        if (stats == null || stats.appUsages.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.5f))
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (stats == null) "در حال بارگذاری..." else "داده‌ای برای نمایش وجود ندارد.\nابتدا برنامه‌ای را انتخاب کنید یا مصرف اینترنت داشته باشید.",
                            color = Color.Gray,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            val totalBytes = stats.appUsages.sumOf { it.bytes }.coerceAtLeast(1L)
            items(stats.appUsages) { appUsage ->
                val appGb = appUsage.bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                val appCostThousandToman = appGb * costPerGb
                val appCostToman = appCostThousandToman * 1000.0

                val appCostText = if (appCostThousandToman >= 1.0) {
                    String.format("%,.1f هزار تومان", appCostThousandToman)
                } else if (appCostToman >= 1.0) {
                    String.format("%,.0f تومان", appCostToman)
                } else {
                    "رایگان"
                }

                val ratio = appUsage.bytes.toFloat() / totalBytes

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp).fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Simple colored icon placeholder
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF38BDF8).copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = appUsage.appName.take(1),
                                        color = Color(0xFF38BDF8),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }

                                Column {
                                    Text(
                                        text = appUsage.appName,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = appUsage.packageName,
                                        color = Color.Gray,
                                        fontSize = 9.sp
                                    )
                                }
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatBytes(appUsage.bytes),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "هزینه: $appCostText",
                                    color = Color(0xFF10B981),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Visual progress bar of usage ratio
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.Gray.copy(alpha = 0.1f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(0xFF38BDF8))
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

fun formatBytes(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.2f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        else -> String.format("%.1f KB", kb)
    }
}
