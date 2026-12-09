package com.example.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.data.AppDatabase
import com.example.data.AppRepository
import com.example.data.AppSettings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.draw.clip
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.runtime.collectAsState
import kotlin.random.Random

class FloatingWellbeingService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var repository: AppRepository

    private lateinit var windowManager: WindowManager
    private lateinit var vibrator: Vibrator
    
    // Floating views
    private var widgetView: ComposeView? = null
    private var nudgeView: ComposeView? = null
    private var eyeCareView: ComposeView? = null

    // Layout params
    private lateinit var widgetParams: WindowManager.LayoutParams
    private lateinit var nudgeParams: WindowManager.LayoutParams
    private lateinit var eyeCareParams: WindowManager.LayoutParams

    // State counters
    private var activeElapsedSeconds = 0
    private var lastEyeCareTriggerSeconds = 0
    private var outOfTargetSeconds = 0
    private var lastActiveTimeMillis = 0L
    private var isWidgetShowing = false
    private var isNudgeShowing = false
    private var isEyeCareShowing = false
    private var currentForegroundPackage = ""
    private var lastDetectedApp: String? = null
    private var lastQueryTime = 0L
    private var lastTickTimestamp = 0L

    private fun isDopamineKillerActive(): Boolean {
        return appSettings.dopamineKillerEnabled && (activeElapsedSeconds >= 1200 || appSettings.testModeActive)
    }

    private fun isHapticFrictionActive(): Boolean {
        return appSettings.hapticFrictionEnabled && (activeElapsedSeconds >= 1200 || appSettings.testModeActive)
    }

    private fun isDisruptiveSoundActive(): Boolean {
        return appSettings.disruptiveSoundEnabled && (activeElapsedSeconds >= 1200 || appSettings.testModeActive)
    }

    private fun isDoubleDragActive(): Boolean {
        return false // Double-drag rule removed per user request
    }

    private fun isScrollSpeedBrakeActive(): Boolean {
        return false // Scroll speed brake removed per user request
    }

    private class DopamineParticle(
        var x: Float,
        var y: Float,
        val speed: Float,
        val size: Int
    )

    // Loaded settings
    private val appSettingsFlow = MutableStateFlow(AppSettings())
    private var appSettings: AppSettings
        get() = appSettingsFlow.value
        set(value) {
            appSettingsFlow.value = value
        }
    private var targetPackages = setOf<String>()
    private var activeAppPackage: String = ""
    private val perAppSessionSeconds = mutableMapOf<String, Int>()
    private val perAppTodaySeconds = mutableMapOf<String, Int>()

    private var trackingJob: Job? = null

    // 8 Deterrence Features States
    private var gatekeeperView: ComposeView? = null
    private var isGatekeeperShowing = false
    private lateinit var gatekeeperParams: WindowManager.LayoutParams
    private var lastAskedPackage: String? = null

    private var redOverlayView: ComposeView? = null
    private var isRedOverlayShowing = false
    private lateinit var redOverlayParams: WindowManager.LayoutParams

    private var todaySecondsTracked = 0
    private var isTodaySecondsLoaded = false
    private var disruptiveSoundJob: Job? = null
    private var speedBrakeJob: Job? = null
    private val isDoubleDragUnblockedFlow = MutableStateFlow(false)
    private var isDoubleDragUnblocked: Boolean
        get() = isDoubleDragUnblockedFlow.value
        set(value) {
            isDoubleDragUnblockedFlow.value = value
        }
    private var doubleDragResetJob: Job? = null

    private var nudgeCountInSession = 0

    private fun getEscalatingNudgeMessage(tone: String, round: Int): String {
        val totalMinutes = round * 5
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        val timeString = if (hours > 0) {
            if (mins > 0) "$hours ساعت و $mins دقیقه" else "$hours ساعت کامل"
        } else {
            "$totalMinutes دقیقه"
        }

        return when (tone) {
            "FORMAL" -> {
                when (round) {
                    1 -> "کاربر گرامی، طبق پایش انجام‌شده، ۵ دقیقه از حضور شما در این نرم‌افزار سپری شد. ⏱️"
                    2 -> "هشدار سطح ۲: ۱۰ دقیقه از حضور مستمر شما سپری شد. مدیریت بهینه زمان، کلید بهره‌وری شماست."
                    3 -> "گزارش عدم تعادل: ۱۵ دقیقه مداوم! توصیه می‌شود جهت حفظ بهداشت فردی و روانی، برای دقایقی از صفحه نمایش فاصله بگیرید. ⚖️"
                    4 -> "گزارش سطح ۴: ۲۰ دقیقه استفاده مداوم! این میزان استفاده مستمر می‌تواند موجب ایجاد خستگی شدید چشمی و کاهش بازدهی ذهنی شما گردد. 🛑"
                    5 -> "هشدار حیاتی: ۲۵ دقیقه حضور پیوسته! بر اساس اصول سلامت دیجیتال، شما هم‌اکنون وارد محدوده قرمز اتلاف وقت و آسیب فیزیکی شده‌اید."
                    6 -> "گزارش اضطراری: ۳۰ دقیقه استفاده ممتد! ادامه این روند اکیداً توصیه نمی‌شود. لطفاً جهت بازیابی توان فکری خود، کار با دستگاه را متوقف کنید."
                    7 -> "گزارش بحرانی سطح ۷: ۳۵ دقیقه حضور مستمر! تمرکز و اراده شما با اسکرول ممتد در حال تحلیل است. خروج فوری توصیه می‌گردد."
                    8 -> "هشدار فوق‌العاده سطح ۸: ۴۰ دقیقه استفاده بی‌وقفه! بازدهی ذهنی شما به حد بحرانی افت کرده است. بستن برنامه الزامی است. ⛔"
                    9 -> "گزارش عدم تعادل حاد: ۴۵ دقیقه حضور مداوم! فشار چشمی و مغزی به حداکثر رسیده است. لطفاً فوراً دستگاه را کنار بگذارید."
                    10 -> "وضعیت قرمز سطح ۱۰: ۵۰ دقیقه اسکرول پیوسته! شما در آستانه ۱ ساعت هدررفت کامل زمان هستید. اراده خود را بازپس گیرید! 🚨"
                    11 -> "گزارش خطای تمرکز: ۵۵ دقیقه بی‌وقفه! سیستم سلامت دیجیتال، ادامه فعالیت شما را آسیب‌زا ارزیابی می‌کند."
                    12 -> "🛑 ۱ ساعت کامل حضور بی‌وقفه! بیش از ۶۰ دقیقه استفاده مداوم از یک برنامه، زنگ خطری جدی برای سلامتی و اهداف روزانه شماست."
                    13 -> "گزارش فوق اضطراری: ۶۵ دقیقه حضور مداوم! ساختار تمرکز ذهنی شما کاملاً متلاشی شده است. خروج اجباری!"
                    14 -> "هشدار سطح ۱۴: ۷۰ دقیقه اتلاف وقت مستمر! ارزش زمان شما بیش از این اسکرول‌های بی‌هدف است. دستگاه را خاموش کنید."
                    15 -> "گزارش بحران کامل: ۷۵ دقیقه حضور بی‌وقفه! اراده انسانی شما نباید تسلیم الگوریتم‌های شبکه‌های مجازی شود."
                    16 -> "هشدار قرمز حداکثری: ۸۰ دقیقه اسکرول پیوسته! سیستم هوشمند سلامت تقاضای قطع فوری فعالیت دارد. ⛔"
                    else -> "گزارش وضعیت بحرانی سطح نهایی ($timeString استفاده بی‌وقفه!): اراده و اهداف زندگی شما در خطر است. سیستم سلامت تقاضای خروج فوری و کامل دارد!"
                }
            }
            "CARTOON" -> {
                when (round) {
                    1 -> "ای وای! غول زمان اومد ۵ دقیقه دیگه از سکه‌هات رو دزدید! 👾"
                    2 -> "دینگ دینگ! ۱۰ دقیقه شد! هیولای اینترنت داره چاق‌تر می‌شه و شارژ باتری مغزت داره خالی می‌شه! 🔋"
                    3 -> "۱۵ دقیقه شد! چشمات دارن مثل زامبی‌ها خسته می‌شن! 🧟‍♂️ سریع از دنیای مجازی فرار کن قهرمان!"
                    4 -> "۲۰ دقیقه پرواز در فضا! 🚀 سوخت سفینه‌ات تموم شده و داری وارد سیاهچاله اتلاف وقت می‌شی! سریع برگرد زمین!"
                    5 -> "وای وای وای! ۲۵ دقیقه شد! 🎮 بازی رو باختی دوست من! غول تنبلی تمام ستاره‌های امروزت رو بلعید! بپر بیرون!"
                    6 -> "هشدار قرمز در قلعه زمان! 🏰 ۳۰ دقیقه است که جادوگر تیک‌تاک ذهن زیبای تو رو طلسم کرده! طلسم رو بشکن و فرار کن!"
                    7 -> "۳۵ دقیقه گذشت! 🦖 دایناسورهای باستانی هم انقدر یه جا ثابت نمی‌نشستند! پاشو یه تکونی به خودت بده قهرمان!"
                    8 -> "۴۰ دقیقه شد! 🌋 آتش‌فشان اتلاف وقت فوران کرد! اگه الان فرار نکنی، کلاً تو مواد مذابش ذوب می‌شی قهرمان! 🌋"
                    9 -> "۴۵ دقیقه اسکرول فضایی! 👾 هیولای فضای مجازی داره شامش رو از وقت تو درست می‌کنه! سریع دکمه خروج رو بزن!"
                    10 -> "۵۰ دقیقه غرق شدن! 🐉 اژدهای تنبلی تو رو بلعیده! تنها راه نجاتت اینه که گوشی رو بگذاری زمین و فرار کنی!"
                    11 -> "۵۵ دقیقه طلسم سیاه! 🧙‍♂️ جادوگر وقت‌کش داره قهرمان قصه ما رو نابود می‌کنه! با یک کلیک خودت رو نجات بده!"
                    12 -> "🏆 ۱ ساعت تمام! رکورد اتلاف وقت شکست! غول بازی مرحله آخر رو برد! پاشو قهرمان، وقت انتقام توی دنیای واقعیِ! 🥊"
                    13 -> "۶۵ دقیقه توی سرزمین طلسم‌شده! 🏰 قهرمان داستان ما خوابش برده! پاشو چشماتو باز کن و از بازی بیا بیرون!"
                    14 -> "۷۰ دقیقه شلیک به وقت! 🎯 هیولای مجازی تمام امتیازهای امروزت رو پودر کرد! فرار کن تا کلاً بازنده نشدی!"
                    15 -> "۷۵ دقیقه توی چاه جادویی! 🔮 طناب نجات رو فرستادیم بالا، سریع بگیرش و از این برنامه بیا بیرون!"
                    16 -> "۸۰ دقیقه حماسه‌ی اتلاف وقت! 🦸‍♂️ قهرمان نبرد زمان در حال انقراضه! همین الان دکمه خروج رو فشار بده!"
                    else -> "سطح نهایی خطر غول‌ها! 🚨 بیش از $timeString است که تو سیاهچاله اینترنت غرق شدی! پاشو تا کلاً نابود نشدی قهرمان، سریع برو بیرون!"
                }
            }
            "ANGRY" -> {
                when (round) {
                    1 -> "بسه دیگه آت‌آشغال تماشا کردن! ۵ دقیقه علاف شدی رفت! 😡"
                    2 -> "۱۰ دقیقه موندنت تو این برنامه یعنی رسماً داری به برنامه‌هات گند می‌زنی! مگه زندگی نداری؟ 🗑️"
                    3 -> "۱۵ دقیقه تمام چسبیدی به این برنامه کثافت مثل کنه! مغزت پوسید، گمشو بیرون برو به یه دردی بخور! 😤"
                    4 -> "۲۰ دقیقه گرانبها رو ریختی توی چاه خلاء! واقعاً خجالت نمی‌کشی اینجوری وقتت رو نابود می‌کنی؟! 🛑"
                    5 -> "۲۵ دقیقه لجن‌زار مجازی! داری با دستای خودت آینده‌تو تباه می‌کنی! پاشو گمشو بیرون تا عصبی‌تر نشدم! 🤬"
                    6 -> "نیم ساعت تمام مثل مجسمه زل زدی به این صفحه! بدبخت، کارهای مهمت دارن خاک می‌خورن و تو داری اینجا ول می‌چرخی!"
                    7 -> "۳۵ دقیقه حماقت محض! اراده‌ات کجاست؟ چرا انقدر ضعیف و بی‌انگیزه‌ای؟ مگه تو برده این گوشی هستی؟! 😤"
                    8 -> "۴۰ دقیقه نابودی مطلق! آخه چقدر تو بی‌اراده‌ای؟ زندگیت داره می‌پوسه و تو زل زدی به این صفحه چرت! 🤬"
                    9 -> "۴۵ دقیقه اتلاف وقت! انگار هیچ هدف و آینده‌ای نداری! پاشو گمشو بیرون این برنامه آشغال رو ببند! 💣"
                    10 -> "۵۰ دقیقه حماقت بی‌وقفه! تو رسماً اراده‌تو فروختی به این اپلیکیشن! خجالت بکش و فوراً برو بیرون! 😡"
                    11 -> "۵۵ دقیقه تباهی! دیگه حالم از این همه بی‌ارادگی به هم می‌خوره! پاشو کارهای واقعیت رو بکن بی‌استعداد!"
                    12 -> "☠️ ۱ ساعت تمام زل زدی به هیچی! تو رسماً یک ساعت از عمرت رو ریختی تو سطل زباله! گمشو بیرون بی عرضه! 👿"
                    13 -> "۶۵ دقیقه افتضاح بار آوردن! تا کی می‌خوای برده بی‌اراده این برنامه باقی بمونی؟ پرت شو بیرون! 💣"
                    14 -> "۷۰ دقیقه حماقت بی‌انتها! هیچ عذری پذیرفته نیست. خودتو نابود کردی بی‌عرضه! فوراً ببندش!"
                    15 -> "۷۵ دقیقه تباهی خالص! تو رسماً زندگیت رو دادی دست الگوریتم‌های مسخره! پاشو برو بیرون!"
                    16 -> "۸۰ دقیقه فاجعه! دیگه هیچ امیدی به اراده تو نیست مگه اینکه همین الان گمشی بیرون! 🤬"
                    17 -> "۹۰ دقیقه (یک ساعت و نیم) لجن‌زار! رسماً داری عمرت رو آتیش می‌زنی! بس کن مایه سرشکستگی!"
                    else -> "بیش از $timeString تباهی کامل! تو رسماً معتاد شدی و داری خودتو فریب می‌دی! گمشو بیرون کار مفید بکن، مایه سرشکستگی! 👿"
                }
            }
            else -> { // FRIENDLY
                when (round) {
                    1 -> "دوست من، ۵ دقیقه گذشت! مواظب زمان ارزشمندت باش 💙"
                    2 -> "۱۰ دقیقه شد دوست خوبم! زمان داره خیلی سریع می‌گذره، کارهای قشنگ امروزت منتظر تو هستن! 😊"
                    3 -> "۱۵ دقیقه گذشت! می‌دونم برنامه جذابه، اما حیفِ اراده و انگیزه زیبات نیست که اینجا هدر بره؟ بیا بیرون یه استراحت بکن ☕"
                    4 -> "۲۰ دقیقه شد مهربون! چشمای خوشگلت خسته می‌شن. لطفاً یه لیوان آب بنوش و کمی به چشمات استراحت بده 💧"
                    5 -> "۲۵ دقیقه شد رفیق! زمان مثل باد می‌گذره. کارهای بزرگی توی دنیا منتظر اثر انگشت قشنگ تو هستن. بیا بیرون 🌟"
                    6 -> "۳۰ دقیقه یعنی نیم ساعت کامل دوست خوبم! مغز نازنینت نیاز به اکسیژن تازه داره. یک قدم کوتاه توی هوای آزاد بزن 🌸"
                    7 -> "۳۵ دقیقه شد همسفر موفقیت! خودت بهتر می‌دونی که کنترل زمان دست خودته. بیا با هم تمرین اراده کنیم و خارج شیم 🤝"
                    8 -> "۴۰ دقیقه گذشت عزیز دلم! 🌿 بدن و ذهن ارزشمندت نیاز به تنفس داره. بیا این صفحه رو ببندیم و بریم سراغ یک کار قشنگ ☕"
                    9 -> "۴۵ دقیقه همراهی! تو قدرتمندتر از اون هستی که وابسته‌ی یک برنامه بشی. یک لیوان آب خنک بنوش و استراحت کن 💧"
                    10 -> "۵۰ دقیقه گذشت مهربونم! چیزی تا یک ساعت نمونده. بیا قبل از اینکه روزت تمام بشه، روی هدف‌های واقعیت تمرکز کنیم 🎯"
                    11 -> "۵۵ دقیقه گذشت رفیق! اراده تو مثل الماس می‌درخشه. بیا این تمرین اراده رو برنده بشیم و از برنامه بیایم بیرون 💎"
                    12 -> "🌿 ۱ ساعت کامل گذشت دوست خوب من! سلامت چشم‌ها و آرامش ذهنت مهم‌ترین دارایی توست. بیا با لبخند این صفحه رو ببندیم 🌸"
                    13 -> "۶۵ دقیقه همراهی صمیمی! میدونم چقدر کار داری، چشمای نازنینت هم خسته شدن. بیا به خودت مرخصی بده ☕"
                    14 -> "۷۰ دقیقه گذشت عزیز! تو سزاوار بهترین اهداف هستی. بیایم کنترل زمان رو دوباره دست بگیریم 🌟"
                    15 -> "۷۵ دقیقه گذشت رفیق جان! یک پیاده‌روی کوتاه یا یک لیوان چای گرم حالتو خیلی بهتر میکنه 🍵"
                    16 -> "۸۰ دقیقه همراهی! تو توانایی‌های فوق‌العاده‌ای داری. بیا با بستن این برنامه قدم بعدی رو برداری ✨"
                    else -> "همسفر خوبم، $timeString است که در این برنامه‌ای! ☘️ سلامتیت و آرامش روحت از هر چیزی مهم‌تره. بیا با قدرت تمام صفحه رو ببندیم و بریم سراغ زندگی واقعی ☘️"
                }
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    stopCheckingLoop()
                    hideFloatingWidget()
                    hideRedOverlay()
                    hideFarsiNudge()
                    hideEyeCareOverlay()
                    hideIntentGatekeeper()
                    lastDetectedApp = null
                    lastQueryTime = 0L
                    resetTracking()
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    scheduleWatchdogAlarm()
                    WellbeingJobService.schedulePeriodicKeepAlive(this@FloatingWellbeingService)
                    startCheckingLoop()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
        val database = AppDatabase.getDatabase(this)
        repository = AppRepository(this, database.appDao())

        // Clear any old notification if present
        try {
            val notificationManager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.cancel(NOTIFICATION_ID)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Monitor settings and package updates
        serviceScope.launch {
            repository.settingsFlow.collect { settings ->
                if (settings != null) {
                    appSettings = settings
                    updateWidgetProperties()
                    checkRedOverlay()
                    updateRedOverlayFlags()
                    if (isScrollSpeedBrakeActive()) {
                        startSpeedBrakeLoop()
                    } else {
                        stopSpeedBrakeLoop()
                    }
                    if (isDisruptiveSoundActive()) {
                        startDisruptiveSound()
                    } else {
                        stopDisruptiveSound()
                    }
                }
            }
        }

        serviceScope.launch {
            repository.targetAppsFlow.collect { apps ->
                targetPackages = apps.filter { it.isSelected }.map { it.packageName }.toSet()
            }
        }

        // Screen state listener
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)

        // Schedule initial watchdog
        scheduleWatchdogAlarm()
        WellbeingJobService.schedulePeriodicKeepAlive(this)

        // Initialize Window Layout Params
        initWindowParams()

        // Start checking loop
        startCheckingLoop()
    }

    private fun initWindowParams() {
        // 1. Widget Params
        widgetParams = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.TOP or Gravity.START
            
            // Initial restored position
            x = appSettings.widgetX
            y = appSettings.widgetY
        }

        // 2. Nudge Params
        nudgeParams = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            y = 120 // Top margin
        }

        // 3. Eye Care Params (Focusable so we block interactions with underlying app, but can touch SKIP)
        eyeCareParams = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.FILL
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
        }

        // 4. Gatekeeper Params
        gatekeeperParams = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_FULLSCREEN
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.FILL
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
        }

        // 5. Red Overlay Params
        redOverlayParams = WindowManager.LayoutParams().apply {
            type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.FILL
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
        }
    }

    private fun startCheckingLoop() {
        trackingJob?.cancel()
        val powerManager = getSystemService(POWER_SERVICE) as? PowerManager
        if (powerManager?.isInteractive == false) {
            // Screen is off: save battery and do not run background loop
            return
        }
        lastTickTimestamp = SystemClock.elapsedRealtime()
        trackingJob = serviceScope.launch {
            while (isActive) {
                val isInsideTarget = checkTick()
                // Inside target app: tick every 1000ms for smooth timer & UI response.
                // Outside target app: tick every 2500ms to save 60%+ CPU cycles & keep device cool.
                val delayMs = if (isInsideTarget) 1000L else 2500L
                delay(delayMs)
            }
        }
    }

    private fun stopCheckingLoop() {
        trackingJob?.cancel()
        trackingJob = null
        lastTickTimestamp = 0L
    }

    private fun flushUsageToDb() {
        if (todaySecondsTracked > 0) {
            val currentFg = activeAppPackage
            val appToday = perAppTodaySeconds[currentFg] ?: 0
            val totalToday = todaySecondsTracked
            serviceScope.launch {
                try {
                    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                    val today = sdf.format(java.util.Date())
                    repository.saveDailyUsage(today, totalToday)
                    if (currentFg.isNotEmpty()) {
                        repository.saveAppDailyUsage(today, currentFg, appToday)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun isDndActiveNow(): Boolean {
        if (!appSettings.dndActive) return false
        try {
            val cal = java.util.Calendar.getInstance()
            val currentHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
            val currentMin = cal.get(java.util.Calendar.MINUTE)
            
            val currentMinutes = currentHour * 60 + currentMin
            val startMinutes = appSettings.dndStartHour * 60 + appSettings.dndStartMinute
            val endMinutes = appSettings.dndEndHour * 60 + appSettings.dndEndMinute
            
            return if (startMinutes < endMinutes) {
                currentMinutes in startMinutes..endMinutes
            } else {
                currentMinutes >= startMinutes || currentMinutes <= endMinutes
            }
        } catch (e: Exception) {
            return false
        }
    }

    private fun isDailyLimitExceeded(): Boolean {
        return todaySecondsTracked >= (appSettings.dailyGoalMinutes * 60)
    }

    private var lastWatchdogScheduledMillis = 0L

    private fun scheduleWatchdogAlarm() {
        val now = System.currentTimeMillis()
        if (now - lastWatchdogScheduledMillis < 5 * 60 * 1000) return
        lastWatchdogScheduledMillis = now

        try {
            val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
            val intent = Intent(this, com.example.receiver.BootReceiver::class.java).apply {
                action = "com.example.ACTION_RESTART_MONITORING_SERVICE"
            }
            val pendingIntent = PendingIntent.getBroadcast(
                this,
                999,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = now + (10 * 60 * 1000)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun checkTick(): Boolean {
        scheduleWatchdogAlarm()
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        val isInteractive = powerManager.isInteractive

        if (!isInteractive) {
            stopCheckingLoop()
            resetTracking()
            return false
        }

        // Do Not Disturb check (skip tracking and overlays if active)
        if (isDndActiveNow() && !appSettings.testModeActive) {
            resetTracking()
            return false
        }

        val fgApp = getForegroundApp() ?: ""
        currentForegroundPackage = fgApp

        val isTargetActive = targetPackages.contains(fgApp) && isInteractive
        val isTestActive = appSettings.testModeActive && isInteractive
        val isInside = isTargetActive || isTestActive

        val nowTime = SystemClock.elapsedRealtime()
        val elapsedSecondsDelta = if (lastTickTimestamp > 0L) {
            val delta = ((nowTime - lastTickTimestamp) / 1000L).toInt()
            delta.coerceIn(1, 4)
        } else {
            1
        }
        lastTickTimestamp = nowTime

        if (isInside) {
            // Handle per-app session separation
            if (fgApp.isNotEmpty() && fgApp != activeAppPackage && !isTestActive) {
                if (activeAppPackage.isNotEmpty()) {
                    perAppSessionSeconds[activeAppPackage] = activeElapsedSeconds
                    flushUsageToDb()
                }
                activeAppPackage = fgApp
                activeElapsedSeconds = perAppSessionSeconds[fgApp] ?: 0
                nudgeCountInSession = activeElapsedSeconds / 300
                lastEyeCareTriggerSeconds = 0
            } else if (activeAppPackage.isEmpty() && fgApp.isNotEmpty()) {
                activeAppPackage = fgApp
                activeElapsedSeconds = perAppSessionSeconds[fgApp] ?: 0
                nudgeCountInSession = activeElapsedSeconds / 300
            }

            // Update last active timestamp
            lastActiveTimeMillis = System.currentTimeMillis()
            outOfTargetSeconds = 0 // Reset out of app grace period counter immediately

            // Sync today's seconds tracked from DB asynchronously ONCE per session
            if (isTargetActive && !isTestActive && !isTodaySecondsLoaded) {
                isTodaySecondsLoaded = true
                serviceScope.launch {
                    try {
                        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                        val today = sdf.format(java.util.Date())
                        val db = AppDatabase.getDatabase(this@FloatingWellbeingService)
                        val usage = db.appDao().getDailyUsage(today)
                        todaySecondsTracked = usage?.secondsTracked ?: 0

                        if (fgApp.isNotEmpty()) {
                            val appUsage = db.appDao().getAppDailyUsage(today, fgApp)
                            perAppTodaySeconds[fgApp] = appUsage?.secondsTracked ?: 0
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }

            // Feature 1: The Intent Gatekeeper check
            if (appSettings.intentGatekeeperEnabled && fgApp.isNotEmpty() && fgApp != lastAskedPackage && !isGatekeeperShowing) {
                showIntentGatekeeper(fgApp)
            }

            if (isGatekeeperShowing) {
                // Pause tracking and widgets while gatekeeper is active
                return true
            }

            // Feature 5: Penalty Accumulation
            val isLimitExceeded = isDailyLimitExceeded()
            val multiplier = if (isLimitExceeded && appSettings.penaltyAccumulationEnabled) 3 else 1
            val increment = elapsedSecondsDelta * multiplier
            activeElapsedSeconds += increment

            // Synchronously update today's memory tracker and write absolute total to DB periodically to reduce CPU and disk heat
            if (isTargetActive && !isTestActive) {
                todaySecondsTracked += increment
                if (fgApp.isNotEmpty()) {
                    perAppSessionSeconds[fgApp] = activeElapsedSeconds
                    val currentAppToday = (perAppTodaySeconds[fgApp] ?: 0) + increment
                    perAppTodaySeconds[fgApp] = currentAppToday

                    if (activeElapsedSeconds % 10 < increment) {
                        flushUsageToDb()
                    }
                }
            }
            
            // Check nudges (every 5 minutes -> 300 seconds)
            if (activeElapsedSeconds > 0 && activeElapsedSeconds % 300 < increment) {
                triggerFarsiNudge()
            }

            // Check eye care overlay (every 20 minutes -> 1200 seconds of usage since last trigger)
            if (appSettings.eyeCareEnabled && (activeElapsedSeconds - lastEyeCareTriggerSeconds) >= 1200 && !isEyeCareShowing) {
                lastEyeCareTriggerSeconds = activeElapsedSeconds
                triggerEyeCareOverlay()
            }

            // Show or update the floating timer widget
            showFloatingWidget()

            // Check and update Red state overlay (Feature 3, 6, 7, 8)
            checkRedOverlay()
            return true
        } else {
            // Exit or different app (or screen off)
            // DEACTIVATE Dopamine killer, Red overlay, sounds, vibrations, and nudges IMMEDIATELY upon exiting target app!
            hideRedOverlay()
            hideFarsiNudge()
            hideEyeCareOverlay()
            hideIntentGatekeeper()

            if (!isInteractive) {
                // Screen is off, hide floating widget immediately
                hideFloatingWidget()
                lastAskedPackage = null
                resetTracking()
            } else {
                // Screen is on, but user is not in a target app
                outOfTargetSeconds += elapsedSecondsDelta
                
                // Hide floating widget after 3 seconds away from target app
                if (outOfTargetSeconds >= 3) {
                    hideFloatingWidget()
                }

                if (fgApp.isNotEmpty() && !targetPackages.contains(fgApp) && fgApp != packageName) {
                    lastAskedPackage = null
                }

                if (lastActiveTimeMillis == 0L) {
                    lastActiveTimeMillis = System.currentTimeMillis()
                }

                val timeAwayMs = System.currentTimeMillis() - lastActiveTimeMillis
                if (timeAwayMs >= 300_000L) { // 5 minutes away
                    if (activeAppPackage.isNotEmpty()) {
                        perAppSessionSeconds.remove(activeAppPackage)
                    }
                    activeAppPackage = ""
                    resetTracking()
                }
            }
            return false
        }
    }

    private fun resetTracking() {
        flushUsageToDb()
        if (activeAppPackage.isNotEmpty()) {
            perAppSessionSeconds[activeAppPackage] = activeElapsedSeconds
        }
        activeElapsedSeconds = 0
        lastEyeCareTriggerSeconds = 0
        outOfTargetSeconds = 0
        lastActiveTimeMillis = 0L
        isTodaySecondsLoaded = false
        lastAskedPackage = null
        activeAppPackage = ""
        hideFloatingWidget()
        hideFarsiNudge()
        hideEyeCareOverlay()
        hideIntentGatekeeper()
        hideRedOverlay()
    }

    private fun showFloatingWidget() {
        if (isWidgetShowing) {
            // Already showing, updates happen inside Compose due to reading state
            return
        }

        // Make sure we have draw-over-other-apps permission before adding
        if (!SettingsUtils.canDrawOverlays(this)) {
            return
        }

        val sizePx = getWidgetSizePx()
        widgetParams.width = sizePx
        widgetParams.height = sizePx
        widgetParams.x = appSettings.widgetX
        widgetParams.y = appSettings.widgetY

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingWellbeingService)
            setViewTreeViewModelStoreOwner(this@FloatingWellbeingService)
            setViewTreeSavedStateRegistryOwner(this@FloatingWellbeingService)
        }

        view.setContent {
            var widgetX by remember { mutableStateOf(widgetParams.x) }
            var widgetY by remember { mutableStateOf(widgetParams.y) }
            var elapsedSecondsState by remember { mutableStateOf(0) }

            // Tick updates
            LaunchedEffect(Unit) {
                while (true) {
                    elapsedSecondsState = activeElapsedSeconds
                    delay(500)
                }
            }

            // Color based on timing and settings (neon & hollow)
            val neonColor = when (appSettings.neonColor) {
                "CYAN" -> Color(0xFF00E5FF)
                "GREEN" -> Color(0xFF39FF14)
                "PINK" -> Color(0xFFDF00FF)
                "GOLD" -> Color(0xFFFFD700)
                "RED" -> Color(0xFFFF3131)
                else -> { // DYNAMIC
                    when {
                        elapsedSecondsState < 300 -> Color(0xFF00E5FF) // Blue/Cyan
                        elapsedSecondsState < 600 -> Color(0xFF39FF14) // Green
                        elapsedSecondsState < 900 -> Color(0xFFFFD700) // Gold
                        else -> Color(0xFFFF3131) // Red
                    }
                }
            }

            val sizeDp = (18f + appSettings.widgetSizePercent * 0.82f).dp

            val insideColorVal = when (appSettings.insideColor) {
                "TRANSPARENT" -> Color.Transparent
                "BLACK_45" -> Color.Black.copy(alpha = 0.45f)
                "DARK_GRAY" -> Color(0xFF1E293B).copy(alpha = 0.8f)
                "MATCH_NEON_20" -> neonColor.copy(alpha = 0.2f)
                "MATCH_NEON_SOLID" -> neonColor
                else -> Color.Black.copy(alpha = 0.45f)
            }

            val minutes = elapsedSecondsState / 60
            val seconds = elapsedSecondsState % 60
            val timerText = String.format("%02d:%02d", minutes, seconds)

            val isHourglass = appSettings.widgetShape == "HOURGLASS"
            val isTextOnly = appSettings.widgetShape == "TEXT_ONLY"
            val textInsideColor = if (appSettings.dynamicTextColor) neonColor else Color.White

            Box(
                modifier = Modifier
                    .size(sizeDp)
                    .alpha(appSettings.opacity)
                    .then(
                        when {
                            isHourglass -> Modifier
                            isTextOnly -> Modifier
                            else -> {
                                val hasProgressEffect = appSettings.widgetEffect == "PROGRESS_5M"
                                if (hasProgressEffect) {
                                    Modifier.background(insideColorVal, CircleShape)
                                } else {
                                    Modifier
                                        .background(insideColorVal, CircleShape)
                                        .border(width = 3.dp, color = neonColor, shape = CircleShape)
                                }
                            }
                        }
                    )
                    .pointerInput(Unit) {
                        var lastWidgetVibrateTime = 0L
                        detectDragGestures(
                            onDrag = { change, dragAmount ->
                                change.consume()
                                widgetX += dragAmount.x.toInt()
                                widgetY += dragAmount.y.toInt()

                                // Clamp coordinates within screen bounds roughly
                                val dm = resources.displayMetrics
                                widgetX = widgetX.coerceIn(0, dm.widthPixels - sizePx)
                                widgetY = widgetY.coerceIn(0, dm.heightPixels - sizePx)

                                widgetParams.x = widgetX
                                widgetParams.y = widgetY
                                try {
                                    windowManager.updateViewLayout(view, widgetParams)
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }

                                if (isHapticFrictionActive()) {
                                    val now = System.currentTimeMillis()
                                    if (now - lastWidgetVibrateTime >= 75L) {
                                        lastWidgetVibrateTime = now
                                        try {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                vibrator.vibrate(VibrationEffect.createOneShot(20, 180))
                                            } else {
                                                @Suppress("DEPRECATION")
                                                vibrator.vibrate(20)
                                            }
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        }
                                    }
                                }
                            },
                            onDragEnd = {
                                // Save coordinates permanently
                                serviceScope.launch {
                                    val current = repository.getSettings()
                                    repository.saveSettings(current.copy(widgetX = widgetX, widgetY = widgetY))
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isHourglass) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        // Hourglass path
                        val hourglassPath = Path().apply {
                            moveTo(w * 0.22f, h * 0.15f)
                            lineTo(w * 0.78f, h * 0.15f)
                            lineTo(w * 0.53f, h * 0.5f)
                            lineTo(w * 0.78f, h * 0.85f)
                            lineTo(w * 0.22f, h * 0.85f)
                            lineTo(w * 0.47f, h * 0.5f)
                            close()
                        }

                        // Draw inside background color
                        drawPath(
                            path = hourglassPath,
                            color = insideColorVal
                        )

                        // Calculate progress fraction
                        val fraction = if (appSettings.widgetEffect == "PROGRESS_5M") {
                            (elapsedSecondsState % 300) / 300f
                        } else {
                            // Gentle default animation so it feels alive
                            ((elapsedSecondsState % 60) / 60f)
                        }

                        val topRemaining = 1f - fraction

                        // Top sand
                        if (topRemaining > 0f) {
                            val topSandPath = Path().apply {
                                val sandTopY = h * (0.5f - 0.35f * topRemaining)
                                moveTo(w * (0.5f - 0.28f * topRemaining), sandTopY)
                                lineTo(w * (0.5f + 0.28f * topRemaining), sandTopY)
                                lineTo(w * 0.53f, h * 0.5f)
                                lineTo(w * 0.47f, h * 0.5f)
                                close()
                            }
                            drawPath(
                                path = topSandPath,
                                color = neonColor.copy(alpha = 0.55f)
                            )
                        }

                        // Bottom sand
                        if (fraction > 0f) {
                            val bottomSandPath = Path().apply {
                                val sandBottomY = h * (0.85f - 0.35f * fraction)
                                moveTo(w * (0.5f - 0.28f * fraction), sandBottomY)
                                lineTo(w * (0.5f + 0.28f * fraction), sandBottomY)
                                lineTo(w * 0.78f, h * 0.85f)
                                lineTo(w * 0.22f, h * 0.85f)
                                close()
                            }
                            drawPath(
                                path = bottomSandPath,
                                color = neonColor.copy(alpha = 0.55f)
                            )
                        }

                        // Falling sand line
                        if (fraction in 0.01f..0.99f) {
                            drawLine(
                                color = neonColor.copy(alpha = 0.8f),
                                start = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.5f),
                                end = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.85f),
                                strokeWidth = 2.dp.toPx()
                            )
                        }

                        // Draw hourglass border
                        drawPath(
                            path = hourglassPath,
                            color = neonColor,
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                } else if (appSettings.widgetEffect == "PROGRESS_5M" && !isTextOnly) {
                    // Draw nice circular progress sweep border
                    Canvas(modifier = Modifier.fillMaxSize().padding(1.5.dp)) {
                        val progressVal = (elapsedSecondsState % 300) / 300f
                        // Active progress arc
                        drawArc(
                            color = neonColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progressVal,
                            useCenter = false,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }

                if (appSettings.showTimerText || isTextOnly) {
                    val fontSizeVal = when {
                        appSettings.widgetSizePercent < 30 -> 10.sp
                        appSettings.widgetSizePercent > 75 -> 17.sp
                        else -> 13.sp
                    }
                    if (isHourglass) {
                        // Left: minutes text
                        Text(
                            text = String.format("%02d", minutes),
                            color = textInsideColor,
                            style = androidx.compose.ui.text.TextStyle(
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    offset = androidx.compose.ui.geometry.Offset(1.5f, 1.5f),
                                    blurRadius = 4f
                                )
                            ),
                            fontSize = fontSizeVal,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 4.dp)
                        )

                        // Right: seconds text
                        Text(
                            text = String.format("%02d", seconds),
                            color = textInsideColor,
                            style = androidx.compose.ui.text.TextStyle(
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    offset = androidx.compose.ui.geometry.Offset(1.5f, 1.5f),
                                    blurRadius = 4f
                                )
                            ),
                            fontSize = fontSizeVal,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 4.dp)
                        )
                    } else {
                        // Standard centered "MM:SS" text for circular shape
                        Text(
                            text = timerText,
                            color = textInsideColor,
                            style = androidx.compose.ui.text.TextStyle(
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    offset = androidx.compose.ui.geometry.Offset(1.5f, 1.5f),
                                    blurRadius = 4f
                                )
                            ),
                            fontSize = fontSizeVal,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        try {
            windowManager.addView(view, widgetParams)
            widgetView = view
            isWidgetShowing = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun hideFloatingWidget() {
        if (isWidgetShowing && widgetView != null) {
            try {
                windowManager.removeView(widgetView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            widgetView = null
            isWidgetShowing = false
        }
    }

    private fun updateWidgetProperties() {
        val view = widgetView ?: return
        if (isWidgetShowing) {
            val sizePx = getWidgetSizePx()
            widgetParams.width = sizePx
            widgetParams.height = sizePx
            widgetParams.x = appSettings.widgetX
            widgetParams.y = appSettings.widgetY
            try {
                windowManager.updateViewLayout(view, widgetParams)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun getWidgetSizePx(): Int {
        val density = resources.displayMetrics.density
        val dp = 18f + appSettings.widgetSizePercent * 0.82f
        return (dp * density).toInt()
    }

    private fun triggerFarsiNudge() {
        if (!SettingsUtils.canDrawOverlays(this)) return

        // Increment the session nudge round count to escalate message intensity
        nudgeCountInSession++

        // 1. Play feedback (Vibrate/Sound with custom styles)
        if (appSettings.vibrate) {
            val vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
            val pattern = when (appSettings.vibratePattern) {
                "SHORT" -> longArrayOf(0, 100)
                "LONG" -> longArrayOf(0, 800)
                "HEARTBEAT" -> longArrayOf(0, 150, 100, 150)
                else -> longArrayOf(0, 300) // NORMAL
            }
            val audioAttributes = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), audioAttributes)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }

        if (appSettings.playSound) {
            var played = false
            if (appSettings.soundUriString.isNotEmpty()) {
                try {
                    val uri = android.net.Uri.parse(appSettings.soundUriString)
                    val r = RingtoneManager.getRingtone(applicationContext, uri)
                    if (r != null) {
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
                        played = true
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            
            if (!played) {
                try {
                    val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    val r = RingtoneManager.getRingtone(applicationContext, defaultUri)
                    if (r != null) {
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
                    }
                } catch (e2: Exception) {
                    e2.printStackTrace()
                }
            }
        }

        // 2. Add or refresh Nudge overlay
        hideFarsiNudge()

        val tone = appSettings.nudgeTone
        val randomMessage = getEscalatingNudgeMessage(tone, nudgeCountInSession)

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingWellbeingService)
            setViewTreeViewModelStoreOwner(this@FloatingWellbeingService)
            setViewTreeSavedStateRegistryOwner(this@FloatingWellbeingService)
        }

        view.setContent {
            var visible by remember { mutableStateOf(false) }
            var internetMessage by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                visible = true
                if (!appSettings.activeConsentEnabled) {
                    delay(4000) // Keep visible for 4 seconds if Active Consent is disabled
                    visible = false
                    delay(400)
                    hideFarsiNudge()
                } else {
                    // Auto-disappear after 20 seconds of physical friction if Active Consent is enabled
                    delay(20000)
                    visible = false
                    delay(400)
                    hideFarsiNudge()
                }
            }

            LaunchedEffect(Unit) {
                try {
                    val networkStatsManager = getSystemService(Context.NETWORK_STATS_SERVICE) as? android.app.usage.NetworkStatsManager
                    if (networkStatsManager != null && appSettings.internetCostPerGbThousandToman > 0.0) {
                        val calendar = java.util.Calendar.getInstance()
                        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
                        calendar.set(java.util.Calendar.MINUTE, 0)
                        calendar.set(java.util.Calendar.SECOND, 0)
                        calendar.set(java.util.Calendar.MILLISECOND, 0)
                        val todayStart = maxOf(calendar.timeInMillis, appSettings.internetResetTimestamp)
                        val now = System.currentTimeMillis()
                        
                        var activeAppBytes = 0L
                        val fgPackageName = currentForegroundPackage
                        if (fgPackageName.isNotEmpty()) {
                            try {
                                val appInfo = packageManager.getApplicationInfo(fgPackageName, 0)
                                val uid = appInfo.uid
                                activeAppBytes = getUidBytesForService(networkStatsManager, uid, todayStart, now)
                            } catch (e: Exception) {
                                // ignore
                            }
                        }
                        
                        if (activeAppBytes > 0) {
                            val gb = activeAppBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
                            val costThousandToman = gb * appSettings.internetCostPerGbThousandToman
                            val costToman = costThousandToman * 1000.0
                            val costText = if (costThousandToman >= 1.0) {
                                String.format("%.1f هزار تومان", costThousandToman)
                            } else {
                                String.format("%.0f تومان", costToman)
                            }
                            
                            val formattedBytes = formatBytesForService(activeAppBytes)
                            val customPrompt = when (tone) {
                                "ANGRY" -> "تا الان ${formattedBytes} مصرف کردی؛ یعنی ${costText} پول زبون‌بسته رو ریختی دور و صرف هیچ و پوچ کردی! 🤬"
                                "CARTOON" -> "هیولای اینترنت ${formattedBytes} معادل ${costText} از سکه‌هات رو بابت هیچ بالا کشید! 🦖"
                                "FORMAL" -> "یادآوری: تا این لحظه، معادل ${formattedBytes} داده و هزینه تقریبی ${costText} صرف امور غیرضروری (هیچ) شده است. ⏱️"
                                else -> "می‌دونستی امروز تا الان ${formattedBytes} داده مصرف کردی که یعنی ${costText} هزینه بیهوده صرف هیچ شد؟ 😊"
                            }
                            internetMessage = customPrompt
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            val enterAnim = remember(tone) {
                when (tone) {
                    "FORMAL" -> fadeIn(animationSpec = tween(350)) + slideInVertically(initialOffsetY = { it / 3 }, animationSpec = tween(350))
                    "CARTOON" -> fadeIn(animationSpec = tween(250)) + scaleIn(initialScale = 0.4f, animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow))
                    "ANGRY" -> fadeIn(animationSpec = tween(120)) + slideInVertically(initialOffsetY = { -it / 2 }, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh))
                    else -> fadeIn(animationSpec = tween(450)) + scaleIn(initialScale = 0.85f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
                }
            }

            val exitAnim = remember(tone) {
                when (tone) {
                    "FORMAL" -> fadeOut(animationSpec = tween(300)) + slideOutVertically(targetOffsetY = { it / 3 }, animationSpec = tween(300))
                    "CARTOON" -> fadeOut(animationSpec = tween(150)) + scaleOut(targetScale = 0.4f, animationSpec = tween(150))
                    "ANGRY" -> fadeOut(animationSpec = tween(120)) + slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = tween(120))
                    else -> fadeOut(animationSpec = tween(350)) + scaleOut(targetScale = 0.85f, animationSpec = tween(350))
                }
            }

            AnimatedVisibility(
                visible = visible,
                enter = enterAnim,
                exit = exitAnim
            ) {
                val containerColor = when (tone) {
                    "FORMAL" -> Color(0xFF1E293B)
                    "CARTOON" -> Color(0xFF4C1D95) // Playful bubble purple
                    "ANGRY" -> Color(0xFF450A0A)   // Angry deep crimson
                    else -> Color(0xFF0F172A)      // Friendly deep slate
                }

                val cardShape = when (tone) {
                    "FORMAL" -> RoundedCornerShape(12.dp)
                    "CARTOON" -> RoundedCornerShape(24.dp) // Extra round cartoon bubble
                    "ANGRY" -> RoundedCornerShape(8.dp)    // Sharp, aggressive corners
                    else -> RoundedCornerShape(16.dp)
                }

                val cardModifier = Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth(0.85f)
                    .then(
                        when (tone) {
                            "FORMAL" -> Modifier.border(width = 1.dp, color = Color(0xFFE2E8F0).copy(alpha = 0.4f), shape = cardShape)
                            "CARTOON" -> Modifier.border(width = 3.dp, color = Color(0xFFFFD600), shape = cardShape) // Bouncy yellow outline
                            "ANGRY" -> Modifier.border(width = 3.dp, color = Color(0xFFEF4444), shape = cardShape)    // Violent red alert outline
                            else -> Modifier.border(width = 1.5.dp, color = Color(0xFF06B6D4), shape = cardShape)      // Soft friendly cyan
                        }
                    )

                Card(
                    modifier = cardModifier,
                    shape = cardShape,
                    colors = CardDefaults.cardColors(containerColor = containerColor),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = randomMessage,
                            color = if (tone == "CARTOON") Color(0xFFFFE082) else Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (internetMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = internetMessage!!,
                                color = if (tone == "ANGRY") Color(0xFFFCA5A5) else Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (appSettings.activeConsentEnabled) {
                            Spacer(modifier = Modifier.height(12.dp))
                            ActiveConsentButton(
                                onDismiss = {
                                    hideFarsiNudge()
                                }
                            )
                        }
                    }
                }
            }
        }

        try {
            windowManager.addView(view, nudgeParams)
            nudgeView = view
            isNudgeShowing = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun getUidBytesForService(networkStatsManager: android.app.usage.NetworkStatsManager, uid: Int, startTime: Long, endTime: Long): Long {
        var totalBytes = 0L
        if (startTime >= endTime) return 0L
        val bucket = android.app.usage.NetworkStats.Bucket()
        try {
            val wifiStats = networkStatsManager.queryDetailsForUid(
                android.net.ConnectivityManager.TYPE_WIFI,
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
        } catch (e: Exception) {}
        try {
            val mobileStats = networkStatsManager.queryDetailsForUid(
                android.net.ConnectivityManager.TYPE_MOBILE,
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
        } catch (e: Exception) {}
        return totalBytes
    }

    private fun formatBytesForService(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.2f GB", gb)
            mb >= 1.0 -> String.format("%.1f MB", mb)
            else -> String.format("%.1f KB", kb)
        }
    }

    private fun hideFarsiNudge() {
        if (isNudgeShowing && nudgeView != null) {
            try {
                windowManager.removeView(nudgeView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            nudgeView = null
            isNudgeShowing = false
        }
    }

    private fun triggerEyeCareOverlay() {
        if (!SettingsUtils.canDrawOverlays(this)) return

        hideEyeCareOverlay()

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingWellbeingService)
            setViewTreeViewModelStoreOwner(this@FloatingWellbeingService)
            setViewTreeSavedStateRegistryOwner(this@FloatingWellbeingService)
        }

        view.setContent {
            var countdown by remember { mutableStateOf(20) }

            LaunchedEffect(Unit) {
                while (countdown > 0) {
                    delay(1000)
                    countdown--
                }
                // Eye care session finished, do NOT reset activeElapsedSeconds (behave intelligently!)
                hideEyeCareOverlay()
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black.copy(alpha = 0.92f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "👀 وقت استراحت چشم!",
                        color = Color(0xFF4CAF50),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Text(
                        text = "لطفاً ۲۰ ثانیه به فاصله‌ای دور (حدود ۶ متر) نگاه کن.",
                        color = Color.LightGray,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 32.dp)
                    )

                    // Large circular countdown progress
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(140.dp)
                            .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    ) {
                        Text(
                            text = countdown.toString(),
                            color = Color.White,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Spacer(modifier = Modifier.height(48.dp))

                    if (appSettings.activeConsentEnabled) {
                        ActiveConsentButton(
                            onDismiss = {
                                hideEyeCareOverlay()
                            }
                        )
                    } else {
                        Button(
                            onClick = {
                                // Emergency skip
                                hideEyeCareOverlay()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.15f)),
                            modifier = Modifier.widthIn(min = 150.dp)
                        ) {
                            Text(
                                text = "رد کردن موقت",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        try {
            windowManager.addView(view, eyeCareParams)
            eyeCareView = view
            isEyeCareShowing = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun hideEyeCareOverlay() {
        if (isEyeCareShowing && eyeCareView != null) {
            try {
                windowManager.removeView(eyeCareView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            eyeCareView = null
            isEyeCareShowing = false
        }
    }

    private fun isNeutralPackage(pkg: String): Boolean {
        if (pkg.isEmpty() || pkg == packageName) return true
        val lower = pkg.lowercase()
        return lower.contains("systemui") || 
               lower.contains("inputmethod") || 
               lower.contains("keyboard") || 
               lower.contains("launcher") || 
               lower.contains("android.gms") ||
               pkg == "android"
    }

    /**
     * Obtains the foreground app using UsageStatsManager with optimal CPU and battery usage.
     * Uses micro-differential query window (last 10s) when steady-state, eliminating CPU load.
     * Guarantees instantaneous target app detection without the 7-8 minute lag.
     */
    private fun getForegroundApp(): String? {
        val usageStatsManager = getSystemService(USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val endTime = System.currentTimeMillis()

        // Helper to query usage events in a given time window
        fun queryEventsInWindow(startTime: Long): String? {
            var usageEvents: UsageEvents? = null
            try {
                usageEvents = usageStatsManager.queryEvents(startTime, endTime)
            } catch (e: Exception) {
                e.printStackTrace()
                return null
            }

            var latestApp: String? = null
            var maxTime: Long = 0
            if (usageEvents != null) {
                val event = UsageEvents.Event()
                try {
                    while (usageEvents.hasNextEvent()) {
                        usageEvents.getNextEvent(event)
                        if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                            event.eventType == UsageEvents.Event.USER_INTERACTION) {
                            if (event.timeStamp >= maxTime) {
                                latestApp = event.packageName
                                maxTime = event.timeStamp
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            return latestApp
        }

        // 1. Fast micro-window: If we already have a detected app and checked recently,
        // query only the delta (past 10 seconds). This processes 0-2 events in <0.01ms!
        if (lastDetectedApp != null && lastQueryTime > 0L) {
            val deltaStart = maxOf(lastQueryTime - 1500L, endTime - 10_000L)
            val newApp = queryEventsInWindow(deltaStart)
            lastQueryTime = endTime
            if (newApp != null) {
                lastDetectedApp = newApp
                return newApp
            } else {
                // No app switch event occurred in last 10s -> current app is STILL in foreground!
                return lastDetectedApp
            }
        }

        // 2. Cold start / screen turned on: Query past 2 minutes
        lastQueryTime = endTime
        var detectedApp = queryEventsInWindow(endTime - (2 * 60 * 1000L))
        if (detectedApp != null) {
            lastDetectedApp = detectedApp
            return detectedApp
        }

        // 3. Medium window: Query past 15 minutes
        detectedApp = queryEventsInWindow(endTime - (15 * 60 * 1000L))
        if (detectedApp != null) {
            lastDetectedApp = detectedApp
            return detectedApp
        }

        // 4. Fallback: Query UsageStats for recent 30 minutes
        try {
            val startTimeStats = endTime - (30 * 60 * 1000L)
            val statsList = usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_BEST,
                startTimeStats,
                endTime
            )
            if (!statsList.isNullOrEmpty()) {
                val mostRecentStats = statsList.maxByOrNull { it.lastTimeUsed }
                if (mostRecentStats != null && mostRecentStats.packageName != null) {
                    lastDetectedApp = mostRecentStats.packageName
                    return mostRecentStats.packageName
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return lastDetectedApp
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        if (intent?.action == ACTION_STOP_SERVICE) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (targetPackages.isEmpty()) {
            serviceScope.launch {
                try {
                    val db = AppDatabase.getDatabase(this@FloatingWellbeingService)
                    val apps = db.appDao().getSelectedTargetApps()
                    targetPackages = apps.map { it.packageName }.toSet()
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        if (trackingJob == null || trackingJob?.isActive != true) {
            startCheckingLoop()
        }

        scheduleWatchdogAlarm()
        WellbeingJobService.schedulePeriodicKeepAlive(this)
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        WellbeingJobService.scheduleImmediateRescue(applicationContext)
        try {
            val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
            val restartIntent = Intent(applicationContext, com.example.receiver.BootReceiver::class.java).apply {
                action = "com.example.ACTION_RESTART_MONITORING_SERVICE"
            }
            val pendingIntent = PendingIntent.getBroadcast(
                applicationContext,
                999,
                restartIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 1000,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 1000,
                    pendingIntent
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        stopCheckingLoop()
        resetTracking()
        if (appSettings.systemActive) {
            WellbeingJobService.scheduleImmediateRescue(applicationContext)
        }
        serviceScope.cancel()
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            // Already unregistered
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @Composable
    private fun ActiveConsentButton(
        onDismiss: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        var holdProgress by remember { mutableStateOf(0f) }
        var isHolding by remember { mutableStateOf(false) }

        LaunchedEffect(isHolding) {
            if (isHolding) {
                val startTime = System.currentTimeMillis()
                while (holdProgress < 1f && isHolding) {
                    val elapsed = System.currentTimeMillis() - startTime
                    holdProgress = (elapsed / 3000f).coerceIn(0f, 1f)
                    if (holdProgress >= 1f) {
                        onDismiss()
                    }
                    delay(30)
                }
            } else {
                while (holdProgress > 0f && !isHolding) {
                    holdProgress = (holdProgress - 0.08f).coerceAtLeast(0f)
                    delay(16)
                }
            }
        }

        Box(
            modifier = modifier
                .width(220.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitFirstDown()
                            isHolding = true
                            waitForUpOrCancellation()
                            isHolding = false
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(holdProgress)
                    .align(Alignment.CenterStart)
                    .background(Color(0xFF00E5FF).copy(alpha = 0.35f))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(20.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { holdProgress },
                        color = Color(0xFF00E5FF),
                        trackColor = Color.White.copy(alpha = 0.2f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = if (isHolding) "۳ ثانیه نگه دارید..." else "۳ ثانیه لمس طولانی برای بستن",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    private fun showIntentGatekeeper(pkg: String) {
        if (!SettingsUtils.canDrawOverlays(this)) return
        if (isGatekeeperShowing) return

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingWellbeingService)
            setViewTreeViewModelStoreOwner(this@FloatingWellbeingService)
            setViewTreeSavedStateRegistryOwner(this@FloatingWellbeingService)
        }

        view.setContent {
            var delayCountdown by remember { mutableStateOf(-1) }
            var isCountingDown by remember { mutableStateOf(false) }

            LaunchedEffect(isCountingDown) {
                if (isCountingDown) {
                    delayCountdown = 10
                    while (delayCountdown > 0) {
                        delay(1000)
                        delayCountdown--
                    }
                    lastAskedPackage = pkg
                    hideIntentGatekeeper()
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF070A13).copy(alpha = 0.98f)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Futuristic glowing background aura
                    Box(
                        modifier = Modifier
                            .size(320.dp)
                            .background(
                                color = if (isCountingDown) Color(0x15FF3131) else Color(0x1500E5FF),
                                shape = CircleShape
                            )
                    )

                    Card(
                        modifier = Modifier
                            .padding(24.dp)
                            .fillMaxWidth(0.92f)
                            .border(
                                width = 1.5.dp,
                                color = if (isCountingDown) Color(0xFFFF3131).copy(alpha = 0.5f) else Color(0xFF00E5FF).copy(alpha = 0.4f),
                                shape = RoundedCornerShape(28.dp)
                            ),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A).copy(alpha = 0.94f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            if (!isCountingDown) {
                                // Locked state header
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .background(Color(0xFF00E5FF).copy(alpha = 0.12f), CircleShape)
                                        .border(2.dp, Color(0xFF00E5FF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(24.dp))

                                Text(
                                    text = "دروازه‌بان هوشیاری نیت",
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Text(
                                    text = "قبل از غرق شدن در دنیای مجازی، هدف خود را انتخاب کنید. آیا باز کردن این برنامه واقعاً ضروری است؟",
                                    color = Color.LightGray,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 20.sp
                                )

                                Spacer(modifier = Modifier.height(32.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            lastAskedPackage = pkg
                                            hideIntentGatekeeper()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                                        shape = RoundedCornerShape(16.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                    ) {
                                        Text(
                                            text = "کار ضروری",
                                            color = Color(0xFF00E5FF),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            isCountingDown = true
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                        shape = RoundedCornerShape(16.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(54.dp)
                                    ) {
                                        Text(
                                            text = "سرگرمی",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else {
                                // Countdown/Friction state
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(120.dp)
                                ) {
                                    CircularProgressIndicator(
                                        progress = { delayCountdown / 10f },
                                        color = Color(0xFFFF3131),
                                        trackColor = Color.White.copy(alpha = 0.08f),
                                        strokeWidth = 6.dp,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Text(
                                        text = "$delayCountdown",
                                        color = Color(0xFFFF3131),
                                        fontSize = 38.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                Spacer(modifier = Modifier.height(28.dp))

                                Text(
                                    text = "اصطکاک ذهنی سرگرمی",
                                    color = Color(0xFFFF3131),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Text(
                                    text = "۱۰ ثانیه زمان برای تامل فعال... بگذارید هوس استفاده بی‌هدف فروکش کند.",
                                    color = Color.LightGray,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 20.sp
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "لطفاً صبور باشید... ورود تا $delayCountdown ثانیه دیگر",
                                    color = Color(0xFFFF3131).copy(alpha = 0.85f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        try {
            windowManager.addView(view, gatekeeperParams)
            gatekeeperView = view
            isGatekeeperShowing = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun hideIntentGatekeeper() {
        if (isGatekeeperShowing && gatekeeperView != null) {
            try {
                windowManager.removeView(gatekeeperView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            gatekeeperView = null
            isGatekeeperShowing = false
        }
    }

    private fun checkRedOverlay() {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        val isInteractive = powerManager.isInteractive
        val isTargetActive = targetPackages.contains(currentForegroundPackage) && isInteractive
        val isTestActive = appSettings.testModeActive
        val isInside = isTargetActive || isTestActive

        val isAnyFeatureEnabled = isDopamineKillerActive() ||
                isDoubleDragActive() ||
                isScrollSpeedBrakeActive() ||
                isHapticFrictionActive()

        val needsRedOverlay = isInside && isAnyFeatureEnabled

        if (needsRedOverlay) {
            if (!isRedOverlayShowing) {
                showRedOverlay()
            } else {
                updateRedOverlayFlags()
            }

            // Dynamically manage disruptive sound
            if (isDisruptiveSoundActive()) {
                if (disruptiveSoundJob == null) {
                    startDisruptiveSound()
                }
            } else {
                stopDisruptiveSound()
            }

            // Dynamically manage speed brake loop
            if (isScrollSpeedBrakeActive()) {
                if (speedBrakeJob == null) {
                    startSpeedBrakeLoop()
                }
            } else {
                stopSpeedBrakeLoop()
            }
        } else {
            hideRedOverlay()
        }
    }

    private fun updateRedOverlayFlags() {
        if (!isRedOverlayShowing || redOverlayView == null) return
        val needsTouchBlocking = isScrollSpeedBrakeActive()
        val targetFlags = if (needsTouchBlocking) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        if (redOverlayParams.flags != targetFlags) {
            redOverlayParams.flags = targetFlags
            try {
                windowManager.updateViewLayout(redOverlayView, redOverlayParams)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun showRedOverlay() {
        if (!SettingsUtils.canDrawOverlays(this)) return
        if (isRedOverlayShowing) return

        val needsTouchBlocking = isScrollSpeedBrakeActive()
        val initialFlags = if (needsTouchBlocking) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        redOverlayParams.flags = initialFlags

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingWellbeingService)
            setViewTreeViewModelStoreOwner(this@FloatingWellbeingService)
            setViewTreeSavedStateRegistryOwner(this@FloatingWellbeingService)
        }

        view.setContent {
            var pointerCount by remember { mutableStateOf(0) }
            var showWarning by remember { mutableStateOf(false) }
            val vibrator = remember { getSystemService(VIBRATOR_SERVICE) as Vibrator }
            val isUnblocked by isDoubleDragUnblockedFlow.collectAsState()
            val scope = rememberCoroutineScope()
            var warningJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
            var lastVibrateTime by remember { mutableStateOf(0L) }

            // High Quality Dopamine Killer interactive particle system state
            val particles = remember { mutableStateListOf<DopamineParticle>() }
            var tapX by remember { mutableStateOf(-1f) }
            var tapY by remember { mutableStateOf(-1f) }
            var rippleRadius by remember { mutableStateOf(0f) }

            // Infinite background gradient animation
            val infiniteTransition = rememberInfiniteTransition(label = "DopamineBackground")
            val animatedOffset by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 1000f,
                animationSpec = infiniteRepeatable(
                    animation = tween(15000, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "Offset"
            )

            // Dynamic particle simulation tick
            LaunchedEffect(Unit) {
                // Initialize background particles
                for (i in 1..25) {
                    particles.add(
                        DopamineParticle(
                            x = Random.nextFloat() * 1080f,
                            y = Random.nextFloat() * 2000f,
                            speed = 1.5f + Random.nextFloat() * 3.5f,
                            size = 8 + Random.nextInt(16)
                        )
                    )
                }
                while (isActive) {
                    // Update ascending particles
                    for (p in particles) {
                        p.y -= p.speed
                        if (p.y < -50) {
                            p.y = 2100f
                            p.x = Random.nextFloat() * 1080f
                        }
                    }
                    if (rippleRadius > 0f) {
                        rippleRadius += 12f
                        if (rippleRadius > 500f) {
                            rippleRadius = 0f
                        }
                    }
                    delay(16) // ~60fps tick
                }
            }

            val currentSettings by appSettingsFlow.collectAsState()
            val intensity = currentSettings.dopamineIntensity.coerceIn(0f, 1f)
            val isDopamineActive = isDopamineKillerActive()
            val backgroundModifier = if (isDopamineActive) {
                if (currentSettings.dopamineEffectStyle == "BLACK_SCREEN") {
                    Modifier.background(Color.Black.copy(alpha = intensity))
                } else {
                    val brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0x1E293B).copy(alpha = intensity),
                            Color(0x0F172A).copy(alpha = intensity),
                            Color(0x334155).copy(alpha = intensity)
                        ),
                        start = androidx.compose.ui.geometry.Offset(animatedOffset, 0f),
                        end = androidx.compose.ui.geometry.Offset(0f, animatedOffset)
                    )
                    Modifier.background(brush)
                }
            } else {
                Modifier
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(backgroundModifier)
                    .pointerInput(Unit) {
                        if (needsTouchBlocking || isHapticFrictionActive()) {
                            awaitPointerEventScope {
                                while (true) {
                                    // Intercept touch on Initial pass before children to guarantee instant reactivity
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val count = event.changes.size
                                    pointerCount = count

                                    val anyPressed = event.changes.any { it.pressed }
                                    if (anyPressed) {
                                        // Spawn touch particles on tap coordinates
                                        event.changes.firstOrNull()?.position?.let { pos ->
                                            tapX = pos.x
                                            tapY = pos.y
                                            rippleRadius = 1f
                                            for (k in 1..6) {
                                                particles.add(
                                                    DopamineParticle(
                                                        x = pos.x + Random.nextInt(-30, 30),
                                                        y = pos.y + Random.nextInt(-30, 30),
                                                        speed = 4f + Random.nextFloat() * 5f,
                                                        size = 10 + Random.nextInt(12)
                                                    )
                                                )
                                            }
                                            if (particles.size > 80) {
                                                particles.removeRange(0, 20)
                                            }
                                        }

                                        if (count >= 2 && isDoubleDragActive() && !isDoubleDragUnblocked) {
                                            warningJob?.cancel()
                                            warningJob = null
                                            showWarning = false
                                            try {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                    vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 25, 30, 25), -1))
                                                } else {
                                                    @Suppress("DEPRECATION")
                                                    vibrator.vibrate(50)
                                                }
                                            } catch (e: Exception) {
                                                e.printStackTrace()
                                            }
                                            triggerDoubleDragUnblock()
                                        } else if (count == 1 && !isDoubleDragUnblocked) {
                                            if (!showWarning && warningJob == null) {
                                                warningJob = scope.launch {
                                                    delay(200)
                                                    if (pointerCount == 1 && !isDoubleDragUnblocked) {
                                                        showWarning = true
                                                        try {
                                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 25, 30, 25), -1))
                                                            } else {
                                                                 @Suppress("DEPRECATION")
                                                                 vibrator.vibrate(40)
                                                            }
                                                        } catch (e: Exception) {
                                                            e.printStackTrace()
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            warningJob?.cancel()
                                            warningJob = null
                                            showWarning = false
                                        }
                                    } else {
                                        if (showWarning && warningJob == null) {
                                            warningJob = scope.launch {
                                                kotlinx.coroutines.delay(2500)
                                                showWarning = false
                                                warningJob = null
                                            }
                                        }
                                    }

                                    val now = System.currentTimeMillis()
                                    val isMoving = event.changes.any { change ->
                                        val dist = (change.position - change.previousPosition).getDistance()
                                        dist > 2f
                                    }
                                    if (isHapticFrictionActive() && isMoving && now - lastVibrateTime >= 85L) {
                                        lastVibrateTime = now
                                        try {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                vibrator.vibrate(VibrationEffect.createOneShot(30, 235))
                                            } else {
                                                @Suppress("DEPRECATION")
                                                vibrator.vibrate(30)
                                            }
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        }
                                    }

                                    if (isDoubleDragActive() && count >= 2 && !isDoubleDragUnblocked) {
                                        warningJob?.cancel()
                                        warningJob = null
                                        showWarning = false
                                        triggerDoubleDragUnblock()
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                // High-quality interactive particle canvas background (for Dopamine Killer)
                if (isDopamineKillerActive() && appSettings.dopamineEffectStyle == "PARTICLES") {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Draw ascending sparkling particles
                        for (p in particles) {
                            drawCircle(
                                color = Color(0xFF00E5FF).copy(alpha = 0.25f * intensity),
                                radius = p.size.toFloat(),
                                center = androidx.compose.ui.geometry.Offset(p.x, p.y)
                            )
                        }
                        // Draw tap feedback ripples
                        if (rippleRadius > 0f && tapX >= 0f) {
                            drawCircle(
                                color = Color(0xFFFF3131).copy(alpha = (1f - rippleRadius / 500f).coerceIn(0f, 1f) * intensity),
                                radius = rippleRadius,
                                center = androidx.compose.ui.geometry.Offset(tapX, tapY),
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }
                    }
                }

                // Soft elegant status badge for dopamine killer (since the window is non-touchable, this is transparent to touches)
                if (isDopamineKillerActive() && !isDoubleDragActive() && !isScrollSpeedBrakeActive()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 45.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Surface(
                            color = Color(0xAA0F172A),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x33FFFFFF))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(Color(0xFF00E5FF), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "حالت فوکوس (قاتل دوپامین فعال است)",
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isDoubleDragActive() && !isUnblocked && showWarning,
                    enter = fadeIn(animationSpec = tween(80)) + slideInVertically(animationSpec = tween(80), initialOffsetY = { -it / 3 }),
                    exit = fadeOut(animationSpec = tween(80)) + slideOutVertically(animationSpec = tween(80), targetOffsetY = { it / 3 })
                ) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .background(Color.Black.copy(alpha = 0.88f), RoundedCornerShape(18.dp))
                            .border(1.5.dp, Color(0xFFFF3131), RoundedCornerShape(18.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFFF3131),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "قانون دو انگشتی فعال است!",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "برای اسکرول صفحه باید از دو انگشت همزمان استفاده کنید تا صفحه موقتاً باز شود.",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        try {
            windowManager.addView(view, redOverlayParams)
            redOverlayView = view
            isRedOverlayShowing = true
            
            startDisruptiveSound()
            startSpeedBrakeLoop()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun hideRedOverlay() {
        stopDisruptiveSound()
        stopSpeedBrakeLoop()
        isDoubleDragUnblocked = false
        doubleDragResetJob?.cancel()

        if (isRedOverlayShowing && redOverlayView != null) {
            try {
                windowManager.removeView(redOverlayView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            redOverlayView = null
            isRedOverlayShowing = false
        }
    }

    private fun startDisruptiveSound() {
        disruptiveSoundJob?.cancel()
        if (!isDisruptiveSoundActive()) return
        disruptiveSoundJob = serviceScope.launch {
            val toneGen = try {
                android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM, 85)
            } catch (e: Exception) {
                null
            }
            while (isActive) {
                if (!isDisruptiveSoundActive()) break
                when (appSettings.disruptiveSoundStyle) {
                    "CDMA_PIP" -> { // Standard buttons (دکمه معمولی)
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_PIP, 65)
                        delay(250)
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_PIP, 65)
                        delay(1200)
                    }
                    "SHORT_TICK" -> { // Short tap/tick (ضربه کوتاه)
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_KEYPAD_VOLUME_KEY_LITE, 55)
                        delay(300)
                    }
                    "LONG_CONTINUOUS" -> { // Continuous long (ممتد طولانی)
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_HIGH_L, 1000)
                        delay(1400)
                    }
                    "HEARTBEAT" -> { // Heartbeat (ضربان قلب)
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_INCALL_LITE, 80)
                        delay(180)
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_ALERT_INCALL_LITE, 80)
                        delay(900)
                    }
                    else -> { // Default fallback
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_HIGH_L, 85)
                        delay(180)
                        toneGen?.startTone(android.media.ToneGenerator.TONE_CDMA_HIGH_L, 85)
                        delay(3500)
                    }
                }
            }
        }
    }

    private fun stopDisruptiveSound() {
        disruptiveSoundJob?.cancel()
        disruptiveSoundJob = null
    }

    private data class BrakeConfig(val brakeDuration: Long, val relaxDuration: Long)

    private fun startSpeedBrakeLoop() {
        speedBrakeJob?.cancel()
        if (!isScrollSpeedBrakeActive()) {
            updateOverlayTouchability(false)
            return
        }
        speedBrakeJob = serviceScope.launch {
            while (isActive) {
                val config = when (appSettings.speedBrakeIntensity) {
                    "LOW" -> BrakeConfig(1000L, 5000L)   // Lock for 1.0s, Relax for 5.0s
                    "HIGH" -> BrakeConfig(3000L, 5000L)  // Lock for 3.0s, Relax for 5.0s
                    else -> BrakeConfig(2000L, 5000L)    // MEDIUM: Lock for 2.0s, Relax for 5.0s
                }
                if (isScrollSpeedBrakeActive()) {
                    // Phase 1: Lock phase
                    updateOverlayTouchability(true)
                    delay(config.brakeDuration)
                    
                    // Phase 2: Relaxed free scrolling
                    updateOverlayTouchability(false)
                    delay(config.relaxDuration)
                } else {
                    updateOverlayTouchability(false)
                    delay(500)
                }
            }
        }
    }

    private fun stopSpeedBrakeLoop() {
        speedBrakeJob?.cancel()
        speedBrakeJob = null
    }

    private fun updateOverlayTouchability(touchable: Boolean) {
        if (!isRedOverlayShowing || redOverlayView == null) return
        try {
            val currentFlags = redOverlayParams.flags
            val targetFlags = if (touchable) {
                currentFlags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            } else {
                currentFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
            if (targetFlags != currentFlags) {
                redOverlayParams.flags = targetFlags
                windowManager.updateViewLayout(redOverlayView, redOverlayParams)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun triggerDoubleDragUnblock() {
        isDoubleDragUnblocked = true
        updateOverlayTouchability(false)
        
        doubleDragResetJob?.cancel()
        doubleDragResetJob = serviceScope.launch {
            delay(10000) // 10 seconds of unblocked interaction
            isDoubleDragUnblocked = false
            if (appSettings.scrollSpeedBrakeEnabled) {
                // let speed brake handle touchability
            } else if (isDoubleDragActive()) {
                updateOverlayTouchability(true)
            } else {
                updateOverlayTouchability(false)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "wellbeing_channel"
        const val NOTIFICATION_ID = 8812
        const val ACTION_STOP_SERVICE = "com.example.ACTION_STOP_SERVICE"
    }
}
