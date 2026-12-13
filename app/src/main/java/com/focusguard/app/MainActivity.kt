package com.focusguard.app

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// Dark teal prototype palette.
private val Bg = Color(0xFF070B0A)
private val CardBg = Color(0xFF121816)
private val CardBg2 = Color(0xFF0D1211)
private val Accent = Color(0xFF3ED6B5)
private val AccentDim = Color(0xFF1E5B4D)
private val Muted = Color(0xFF9AA5A1)
private val BorderColor = Color(0xFF212B29)
private val OnAccent = Color(0xFF04241C)
private val ScreenPadding = 20.dp
private val SectionGap = 16.dp
private val InnerGap = 12.dp
private val SmallGap = 8.dp
private val CardRadius = 18.dp

@Composable
fun FocusGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg,
            surface = CardBg,
            onBackground = Color.White,
            onSurface = Color.White,
            onPrimary = OnAccent,
            surfaceVariant = CardBg2,
            onSurfaceVariant = Muted,
            outline = BorderColor,
            outlineVariant = BorderColor,
            secondaryContainer = AccentDim,
            onSecondaryContainer = Accent
        ),
        content = content
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Reminders.ensureChannels(this)
        Reminders.scheduleAll(this)
        setContent { FocusGuardTheme { FocusGuardApp() } }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Block("Block", Icons.Filled.Lock),
    Stats("Stats", Icons.Filled.DateRange),
    Health("Health", Icons.Filled.Favorite),
    Setup("Setup", Icons.Filled.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusGuardApp() {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.Home) }
    var launchUpdate by remember { mutableStateOf<Updater.UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        launchUpdate = try { Updater.check(context) } catch (e: Exception) { null }
    }
    launchUpdate?.let { info ->
        UpdateDialog(info = info, onDismiss = { launchUpdate = null })
    }
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            Column(Modifier.background(Color(0xFF0A0F0E))) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(BorderColor))
                Row(
                    Modifier.fillMaxWidth().height(66.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Tab.values().forEach { item ->
                        val selected = tab == item
                        Column(
                            Modifier.weight(1f).fillMaxSize()
                                .clickable { tab = item },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                Modifier.width(46.dp).height(28.dp).background(
                                    if (selected) Accent.copy(alpha = 0.16f)
                                    else Color.Transparent,
                                    RoundedCornerShape(50)
                                ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    item.icon, contentDescription = item.label,
                                    tint = if (selected) Accent else Muted,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                item.label, fontSize = 11.sp,
                                color = if (selected) Accent else Muted,
                                fontWeight = if (selected) FontWeight.SemiBold
                                else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().background(Bg).padding(padding)
        ) {
            when (tab) {
                Tab.Home -> HomeScreen()
                Tab.Block -> BlockScreenTab()
                Tab.Stats -> StatsScreen()
                Tab.Health -> HealthScreen()
                Tab.Setup -> SetupScreen()
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
            .border(1.dp, BorderColor, RoundedCornerShape(CardRadius)),
        shape = RoundedCornerShape(CardRadius),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(
                    title, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                    color = Color.White
                )
                Spacer(Modifier.height(12.dp))
            }
            content()
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color = Accent) {
    Box(
        Modifier.size(36.dp)
            .background(Accent.copy(alpha = 0.13f), RoundedCornerShape(11.dp))
            .border(1.dp, Accent.copy(alpha = 0.22f), RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun ScreenTitle(kicker: String, title: String) {
    Column {
        Text(kicker, color = Muted, fontSize = 13.sp)
        Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** Small accent status pill (streak / selected / granted). */
@Composable
private fun StatusPill(text: String) {
    Box(
        Modifier.background(Accent.copy(alpha = 0.14f), RoundedCornerShape(50))
            .border(1.dp, Accent.copy(alpha = 0.30f), RoundedCornerShape(50))
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(text, color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Prototype preset chip: dark inset, accent when selected. */
@Composable
private fun PresetChip(
    label: String, selected: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Box(
        modifier.height(36.dp)
            .background(
                if (selected) Accent.copy(alpha = 0.16f) else CardBg2,
                RoundedCornerShape(10.dp)
            )
            .border(
                1.dp, if (selected) Accent else BorderColor,
                RoundedCornerShape(10.dp)
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 13.sp,
            color = if (selected) Accent else Muted,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

/** Segmented progress like the prototype (screen time / breaks / ready). */
@Composable
private fun SegmentedProgress(fraction: Float, segments: Int = 12) {
    val filled = (fraction.coerceIn(0f, 1f) * segments).roundToInt()
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(segments) { index ->
            Box(
                Modifier.weight(1f).height(6.dp).background(
                    if (index < filled) Accent else BorderColor,
                    RoundedCornerShape(3.dp)
                )
            )
        }
    }
}

/** Thin rounded progress track. */
@Composable
private fun SlimProgress(fraction: Float) {
    Box(
        Modifier.fillMaxWidth().height(6.dp)
            .background(BorderColor, RoundedCornerShape(3.dp))
    ) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp)
                .background(Accent, RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun accentSwitchColors() = androidx.compose.material3.SwitchDefaults.colors(
    checkedThumbColor = OnAccent,
    checkedTrackColor = Accent,
    checkedBorderColor = Accent,
    uncheckedThumbColor = Muted,
    uncheckedTrackColor = CardBg2,
    uncheckedBorderColor = BorderColor
)

/** Live step count for today, or last stored value if sensor is quiet. */
@Composable
private fun rememberStepsToday(): Int {
    val context = LocalContext.current
    var steps by remember { mutableIntStateOf(Prefs.stepsTodayLast(context)) }
    val granted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACTIVITY_RECOGNITION
    ) == PackageManager.PERMISSION_GRANTED
    DisposableEffect(granted) {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val cumulative = event.values.firstOrNull()?.toLong() ?: return
                steps = Prefs.todaySteps(context, cumulative)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null && granted) {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        onDispose { sensorManager?.unregisterListener(listener) }
    }
    return steps
}

private fun hasUsageAccess(context: Context): Boolean {
    val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
    val mode = appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
    )
    return mode == AppOpsManager.MODE_ALLOWED
}

/** Foreground time per package today. Empty without Usage Access. */
private fun usageTodayByPackage(context: Context): Map<String, Long> {
    if (!hasUsageAccess(context)) return emptyMap()
    val manager = context.getSystemService(UsageStatsManager::class.java)
        ?: return emptyMap()
    val zone = ZoneId.systemDefault()
    val start = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
    val stats = try {
        manager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY, start, System.currentTimeMillis()
        )
    } catch (e: Exception) { emptyList() }
    return stats.groupBy { it.packageName }
        .mapValues { (_, list) -> list.sumOf { it.totalTimeInForeground } }
        .filterValues { it > 0L }
}

private fun screenTimeMillis(context: Context, daysAgo: Long): Long? {
    if (!hasUsageAccess(context)) return null
    val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
    val zone = ZoneId.systemDefault()
    val date = LocalDate.now().minusDays(daysAgo)
    val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val end = minOf(
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        System.currentTimeMillis()
    )
    val stats = try {
        manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
    } catch (e: Exception) { return null }
    if (stats.isEmpty()) return null
    return stats.sumOf { it.totalTimeInForeground }
}

@Composable
private fun DashboardCard(
    icon: ImageVector, value: String, label: String,
    fraction: Float = 0f, modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(86.dp)
            .border(1.dp, BorderColor, RoundedCornerShape(CardRadius)),
        shape = RoundedCornerShape(CardRadius),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = Accent,
                    modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(label, fontSize = 12.sp, color = Muted, maxLines = 1)
            }
            Spacer(Modifier.height(5.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = Color.White, maxLines = 1)
            Spacer(Modifier.height(7.dp))
            // Prototype sparkline, scaled by today's real fraction.
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val f = fraction.coerceIn(0.05f, 1f)
                val points = listOf(0.15f, 0.30f, 0.25f, 0.45f, 0.55f, 0.75f, 1f)
                var prev: Offset? = null
                points.forEachIndexed { i, v ->
                    val point = Offset(
                        size.width * i / (points.size - 1),
                        size.height * (1f - v * f)
                    )
                    prev?.let {
                        drawLine(Accent, it, point, strokeWidth = 3f,
                            cap = StrokeCap.Round)
                    }
                    prev = point
                }
            }
        }
    }
}

/**
 * Ruler time picker (prototype): drag left/right on the ruler to
 * change lock minutes. Step size grows with the value so 1 minute
 * and 24 hours are both reachable. No dial/knob toggle.
 */
@Composable
private fun RulerPicker(minutes: Int, onChange: (Int) -> Unit) {
    var dragAccum by remember { mutableStateOf(0f) }
    val currentMinutes by androidx.compose.runtime.rememberUpdatedState(minutes)
    val currentOnChange by androidx.compose.runtime.rememberUpdatedState(onChange)
    Column {
        Box(
            Modifier.fillMaxWidth().height(56.dp)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragAccum = 0f },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragAccum += dragAmount.x
                            val stepPx = 14f
                            while (dragAccum >= stepPx || dragAccum <= -stepPx) {
                                val dir = if (dragAccum > 0) 1 else -1
                                dragAccum -= dir * stepPx
                                val current = currentMinutes
                                val step = when {
                                    current < 60 -> 1
                                    current < 240 -> 5
                                    current < 720 -> 10
                                    else -> 15
                                }
                                currentOnChange(
                                    (current + dir * step)
                                        .coerceIn(1, Prefs.MAX_PHONE_LOCK_MINUTES)
                                )
                            }
                        }
                    )
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val tickGap = 11.dp.toPx()
                val count = (size.width / tickGap).toInt()
                for (i in -count / 2..count / 2) {
                    val x = centerX + i * tickGap
                    val major = i % 6 == 0
                    val h = when {
                        i == 0 -> 40.dp.toPx()
                        major -> 26.dp.toPx()
                        else -> 16.dp.toPx()
                    }
                    drawLine(
                        color = if (i == 0) Accent
                        else Muted.copy(alpha = if (major) 0.75f else 0.45f),
                        start = Offset(x, size.height / 2f - h / 2f),
                        end = Offset(x, size.height / 2f + h / 2f),
                        strokeWidth = if (i == 0) 3.dp.toPx() else 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDurationShort((minutes - 60).coerceAtLeast(1)), color = Muted, fontSize = 12.sp)
            Text(formatDurationShort(minutes), color = Accent, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold)
            Text(
                formatDurationShort(
                    (minutes + 60).coerceAtMost(Prefs.MAX_PHONE_LOCK_MINUTES)
                ),
                color = Muted, fontSize = 12.sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(1000L); now = System.currentTimeMillis() }
    }
    var lockMinutes by remember { mutableIntStateOf(90) }
    var customMinutes by remember { mutableStateOf("") }
    var showLockWarning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var sessionMinutes by remember { mutableIntStateOf(60) }
    var strict by remember { mutableStateOf(Prefs.strictMode(context)) }
    var showPinStop by remember { mutableStateOf(false) }

    val steps = rememberStepsToday()
    val phoneLockEnd = Prefs.phoneLockEnd(context)
    val phoneLockActive = Prefs.phoneLockActive(context) && phoneLockEnd > now
    val sessionEnd = Prefs.sessionEnd(context)
    val sessionActive = sessionEnd > now
    val accessibilityOn = isAccessibilityEnabled(context)
    val streak = remember(now / 60000L) { Prefs.lockStreakDays(context) }
    val nextSchedule = Reminders.nextPhoneLockScheduleAt(context)

    fun startLock(instant: Boolean) {
        when {
            !accessibilityOn -> message =
                "Phone lock needs the Accessibility service — turn it on in Setup first."
            instant -> {
                Prefs.startPhoneLock(context, lockMinutes)
                Reminders.schedulePhoneLockEnd(context)
            }
            else -> showLockWarning = true
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greetingBengali(), color = Muted, fontSize = 13.sp)
                Text(
                    "FocusGuard", fontSize = 28.sp,
                    fontWeight = FontWeight.Bold, color = Color.White
                )
            }
            if (streak > 0) {
                StatusPill("🔥 $streak-day streak")
                Spacer(Modifier.width(8.dp))
            }
            IconBadge(Icons.Filled.Notifications)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DashboardCard(
                Icons.Filled.Favorite,
                "${Prefs.waterToday(context)}/${Prefs.waterGoal(context)}",
                "Water",
                Prefs.waterToday(context).toFloat() / Prefs.waterGoal(context),
                Modifier.weight(1f)
            )
            DashboardCard(
                Icons.Filled.Star, "%,d".format(steps), "Steps",
                steps.toFloat() / Prefs.stepGoal(context), Modifier.weight(1f)
            )
            DashboardCard(
                Icons.Filled.Lock,
                formatDurationShort(
                    (Prefs.todayLockMillis(context) / 60000L).toInt()
                ),
                "Lock today",
                Prefs.todayLockMillis(context).toFloat() / (2f * 3600000f),
                Modifier.weight(1f)
            )
        }

        if (!accessibilityOn) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Filled.Warning, Color(0xFFFBBF24))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Blocker is off — turn on the Accessibility service in Setup.",
                        color = Color.White, modifier = Modifier.weight(1f), lineHeight = 20.sp
                    )
                }
            }
        }

        SectionCard {
            if (phoneLockActive) {
                val remaining = ((phoneLockEnd - now) / 1000L).coerceAtLeast(0L)
                Text("Phone locked", color = Muted, fontSize = 13.sp)
                Text(
                    "%d:%02d:%02d".format(
                        remaining / 3600, (remaining % 3600) / 60, remaining % 60
                    ),
                    fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White
                )
                Text(
                    "Unlocks ${formatClock(phoneLockEnd)} · calls still come through",
                    color = Muted
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (Prefs.emergencyExitAvailable(context))
                        "Emergency exit: hold the button on the lock screen (1 left this week)"
                    else "Emergency exit already used this week",
                    color = Accent, fontSize = 13.sp, lineHeight = 19.sp
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Lock for", color = Muted, fontSize = 13.sp,
                        modifier = Modifier.weight(1f))
                    StatusPill("Ruler")
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    formatDurationBig(lockMinutes),
                    fontSize = 52.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
                Text(
                    "Unlocks ${formatClock(now + lockMinutes * 60000L)}",
                    color = Muted, modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                RulerPicker(lockMinutes) { value ->
                    lockMinutes = value
                    customMinutes = ""
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120, 240).forEach { preset ->
                        PresetChip(
                            formatDurationShort(preset), lockMinutes == preset,
                            Modifier.weight(1f)
                        ) { lockMinutes = preset; customMinutes = "" }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PresetChip("−5m", false, Modifier.width(56.dp)) {
                        lockMinutes = (lockMinutes - 5).coerceAtLeast(1)
                    }
                    OutlinedTextField(
                        value = customMinutes,
                        onValueChange = { input ->
                            val digits = input.filter { it.isDigit() }.take(4)
                            customMinutes = digits
                            digits.toIntOrNull()?.let { parsed ->
                                if (parsed in 1..Prefs.MAX_PHONE_LOCK_MINUTES) {
                                    lockMinutes = parsed
                                }
                            }
                        },
                        placeholder = { Text("Custom minutes · 1–1440", color = Muted) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CardBg2,
                            unfocusedContainerColor = CardBg2,
                            focusedBorderColor = Accent,
                            unfocusedBorderColor = BorderColor,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Accent
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f).height(52.dp)
                    )
                    PresetChip("+5m", false, Modifier.width(56.dp)) {
                        lockMinutes = (lockMinutes + 5)
                            .coerceAtMost(Prefs.MAX_PHONE_LOCK_MINUTES)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { startLock(instant = false) },
                        modifier = Modifier.weight(1.35f).height(56.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent, contentColor = OnAccent
                        )
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Phone lock", fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        Modifier.weight(1f).height(56.dp)
                            .background(CardBg2, RoundedCornerShape(14.dp))
                            .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                            .clickable { startLock(instant = true) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("⚡ Instant lock", color = Color.White,
                            fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
                Text(
                    "No PIN exit · 1 emergency exit/week · max 24h",
                    color = Muted, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    textAlign = TextAlign.Center
                )
            }
            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Accent, lineHeight = 20.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(
                modifier = Modifier.weight(1f).height(76.dp)
                    .border(1.dp, BorderColor, RoundedCornerShape(CardRadius)),
                shape = RoundedCornerShape(CardRadius),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DateRange, contentDescription = null,
                            tint = Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("পরবর্তী লক", color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        if (nextSchedule > 0L) formatClock(nextSchedule) +
                            " · ${formatDurationShort(Prefs.phoneLockScheduleDuration(context))}"
                        else "Off",
                        color = Color.White, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Card(
                modifier = Modifier.weight(1f).height(76.dp)
                    .border(1.dp, BorderColor, RoundedCornerShape(CardRadius)),
                shape = RoundedCornerShape(CardRadius),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ExitToApp, contentDescription = null,
                            tint = Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("ইমার্জেন্সি এক্সিট", color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        if (Prefs.emergencyExitAvailable(context)) "1 of 1 left"
                        else "0 of 1 · used",
                        color = Color.White, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        SectionCard(if (sessionActive) "Focus session running" else "App focus session") {
            if (sessionActive) {
                val remaining = ((sessionEnd - now) / 1000L).coerceAtLeast(0L)
                Text(
                    "%d:%02d:%02d left".format(
                        remaining / 3600, (remaining % 3600) / 60, remaining % 60
                    ),
                    fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Accent
                )
                Text(
                    "${Prefs.blockedApps(context).size} app(s) blocked" +
                        if (Prefs.strictMode(context)) " · Strict (PIN to stop)" else "",
                    color = Muted
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = {
                    if (Prefs.strictMode(context) && Prefs.hasPin(context)) {
                        showPinStop = true
                    } else {
                        Prefs.setSessionEnd(context, 0L)
                        message = "Session stopped."
                    }
                }) { Text("Stop session") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { preset ->
                        PresetChip(
                            formatDurationShort(preset), sessionMinutes == preset,
                            Modifier.weight(1f)
                        ) { sessionMinutes = preset }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Strict mode", color = Color.White,
                            fontWeight = FontWeight.SemiBold)
                        Text("PIN needed to stop early", color = Muted, fontSize = 12.sp)
                    }
                    Switch(checked = strict, onCheckedChange = { strict = it },
                        colors = accentSwitchColors())
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        when {
                            !accessibilityOn -> message =
                                "Turn on the Accessibility service in Setup first."
                            Prefs.blockedApps(context).isEmpty() -> message =
                                "Pick at least one app in the Block tab first."
                            strict && !Prefs.hasPin(context) -> message =
                                "Set a PIN in the Block tab before Strict mode."
                            else -> {
                                Prefs.setStrictMode(context, strict)
                                Prefs.setSessionEnd(
                                    context,
                                    System.currentTimeMillis() + sessionMinutes * 60000L
                                )
                                message = "Focus session started."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent, contentColor = OnAccent
                    )
                ) { Text("Start blocking", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    if (showLockWarning) {
        val endAt = System.currentTimeMillis() + lockMinutes * 60000L
        AlertDialog(
            containerColor = CardBg,
            onDismissRequest = { showLockWarning = false },
            title = { Text("Lock your phone?") },
            text = {
                Text(
                    "Duration: ${formatDurationBig(lockMinutes)} ($lockMinutes minutes)\n" +
                        "Ends: ${formatEndTime(endAt)}\n\n" +
                        "No PIN exit. Turning the screen on shows the remaining " +
                        "time for ${Prefs.phoneLockDelaySeconds(context)} seconds, " +
                        "then turns it back off. Calls still work. " +
                        "Emergency exit (1/week) is press-and-hold on the lock screen. " +
                        "Never longer than 24 hours; always ends by itself.",
                    lineHeight = 21.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.startPhoneLock(context, lockMinutes)
                    Reminders.schedulePhoneLockEnd(context)
                    showLockWarning = false
                }) { Text("I understand, lock it") }
            },
            dismissButton = {
                TextButton(onClick = { showLockWarning = false }) { Text("Cancel") }
            }
        )
    }
    if (showPinStop) {
        PinDialog(
            title = "Enter PIN to stop",
            onDismiss = { showPinStop = false },
            onConfirm = { pin ->
                if (Prefs.checkPin(context, pin)) {
                    Prefs.setSessionEnd(context, 0L)
                    showPinStop = false
                    message = "Session stopped."
                    true
                } else false
            }
        )
    }
}

private fun greetingBengali(): String = when (LocalTime.now().hour) {
    in 5..11 -> "শুভ সকাল"
    in 12..16 -> "শুভ দুপুর"
    in 17..20 -> "শুভ সন্ধ্যা"
    else -> "শুভ রাত্রি"
}

private data class AppEntry(val label: String, val packageName: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlockScreenTab() {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var blocked by remember { mutableStateOf(Prefs.blockedApps(context)) }
    var scheduleEnabled by remember { mutableStateOf(Prefs.scheduleEnabled(context)) }
    var scheduleStart by remember { mutableIntStateOf(Prefs.scheduleStart(context)) }
    var scheduleEnd by remember { mutableIntStateOf(Prefs.scheduleEnd(context)) }
    var showSetPin by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val locked = Prefs.sessionActive(context) && Prefs.strictMode(context)
    val usage = remember { usageTodayByPackage(context) }

    val apps = remember {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { pkg ->
                val label = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (e: Exception) { pkg }
                AppEntry(label, pkg)
            }
            .sortedWith(
                compareByDescending<AppEntry> { usage[it.packageName] ?: 0L }
                    .thenBy { it.label.lowercase() }
            )
    }
    val visible = apps.filter {
        query.isBlank() || it.label.contains(query, ignoreCase = true) ||
            it.packageName.contains(query, ignoreCase = true)
    }

    // One scrolling list for the whole screen: the app list can never
    // be squeezed/cut off by the schedule and PIN cards below it.
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            top = ScreenPadding, bottom = ScreenPadding
        )
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    ScreenTitle("Apps to lock", "Block")
                }
                StatusPill("${blocked.size} selected")
            }
        }
        if (locked) {
            item {
                Text(
                    "Strict session running — blocked list is locked until it ends.",
                    color = Accent
                )
            }
        }
        if (usage.isNotEmpty()) {
            item {
                val blockedMs = blocked.sumOf { usage[it] ?: 0L }
                val totalMs = usage.values.sum()
                SectionCard {
                    Row {
                        Text("Screen time today", color = Muted, fontSize = 12.sp,
                            modifier = Modifier.weight(1f))
                        Text("Blocked share", color = Muted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${formatDurationShort((blockedMs / 60000L).toInt())} of " +
                            formatDurationShort((totalMs / 60000L).toInt()),
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    SegmentedProgress(
                        if (totalMs > 0) blockedMs.toFloat() / totalMs else 0f, 14
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps", color = Muted) },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = Muted)
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardBg2,
                    unfocusedContainerColor = CardBg2,
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = BorderColor,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Accent
                ),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            )
        }
        items(visible, key = { it.packageName }) { app ->
            val checked = app.packageName in blocked
            val appUsage = usage[app.packageName] ?: 0L
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg),
                modifier = Modifier.fillMaxWidth()
                    .border(1.dp, BorderColor, RoundedCornerShape(14.dp))
                    .clickable(enabled = !locked) {
                        blocked = if (checked) blocked - app.packageName
                        else blocked + app.packageName
                        Prefs.setBlockedApps(context, blocked)
                    }
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(36.dp)
                            .background(Accent.copy(alpha = 0.13f), RoundedCornerShape(11.dp))
                            .border(1.dp, Accent.copy(alpha = 0.22f),
                                RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            app.label.firstOrNull()?.uppercase() ?: "?",
                            color = Accent, fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        app.label, color = Color.White, fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    if (appUsage > 0L) {
                        Text(
                            formatDurationShort((appUsage / 60000L).toInt()),
                            color = Muted, fontSize = 12.sp
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    if (checked) {
                        Box(
                            Modifier.size(26.dp).background(Accent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = "Selected",
                                tint = OnAccent, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        Box(
                            Modifier.size(26.dp)
                                .border(1.5.dp, Muted.copy(alpha = 0.55f), CircleShape)
                        )
                    }
                }
            }
        }
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Filled.DateRange)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Daily schedule", color = Color.White,
                            fontWeight = FontWeight.SemiBold)
                        Text("Tap a time to shift 30 min", color = Muted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = scheduleEnabled,
                        onCheckedChange = {
                            scheduleEnabled = it
                            Prefs.setScheduleEnabled(context, it)
                        },
                        colors = accentSwitchColors()
                    )
                }
                Spacer(Modifier.height(14.dp))
                SegmentedProgress(if (scheduleEnabled) 0.72f else 0f, 16)
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TimeStepper("From", scheduleStart, Modifier.weight(1f)) {
                        scheduleStart = it
                        Prefs.setSchedule(context, scheduleStart, scheduleEnd)
                    }
                    Text("→", color = Muted)
                    TimeStepper("Until", scheduleEnd, Modifier.weight(1f)) {
                        scheduleEnd = it
                        Prefs.setSchedule(context, scheduleStart, scheduleEnd)
                    }
                }
            }
        }
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Filled.Lock)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("PIN strict mode", color = Color.White,
                            fontWeight = FontWeight.SemiBold)
                        Text(
                            if (Prefs.hasPin(context)) "PIN set · stops Strict early"
                            else "No PIN yet · Strict needs one",
                            color = Muted, fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = { showSetPin = true },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent, contentColor = OnAccent
                        )
                    ) { Text(if (Prefs.hasPin(context)) "Change" else "Set PIN") }
                }
                message?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = Accent)
                }
            }
        }
    }

    if (showSetPin) {
        PinDialog(
            title = "Set a 4–8 digit PIN",
            onDismiss = { showSetPin = false },
            onConfirm = { pin ->
                if (pin.length in 4..8 && pin.all { it.isDigit() }) {
                    Prefs.setPin(context, pin)
                    showSetPin = false
                    message = "PIN saved."
                    true
                } else false
            }
        )
    }
}

@Composable
private fun TimeStepper(
    label: String, minutes: Int,
    modifier: Modifier = Modifier, onChange: (Int) -> Unit
) {
    Column(
        modifier.background(CardBg2, RoundedCornerShape(12.dp))
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
            .clickable { onChange((minutes + 30) % 1440) }
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(
                "−30m", color = Muted, fontSize = 11.sp,
                modifier = Modifier.clickable {
                    onChange((minutes - 30 + 1440) % 1440)
                }.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
        Text(
            formatMinutes(minutes), color = Color.White,
            fontWeight = FontWeight.Bold, fontSize = 18.sp
        )
    }
}

@Composable
private fun StatsScreen() {
    val context = LocalContext.current
    val today = LocalDate.now()
    val month = YearMonth.now()
    val history = remember { Prefs.lockHistory(context) }
    val todayMs = Prefs.todayLockMillis(context)
    val totalMs = Prefs.totalLockMillis(context)
    val daysWithLock = remember {
        (0 until month.lengthOfMonth()).count { offset ->
            Prefs.lockMillisForDate(context, month.atDay(offset + 1)) > 0L
        }
    }
    val goalDays = remember {
        (0 until month.lengthOfMonth()).count { offset ->
            Prefs.lockMillisForDate(context, month.atDay(offset + 1)) >= 2L * 3600000L
        }
    }
    val screenToday = remember { screenTimeMillis(context, 0L) }
    val screenWeekAgo = remember {
        val values = (7L..13L).mapNotNull { screenTimeMillis(context, it) }
        if (values.isEmpty()) null else values.average().toLong()
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        ScreenTitle("Your progress", "Stats")

        SectionCard {
            if (screenToday != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Screen time", color = Muted, fontSize = 12.sp,
                        modifier = Modifier.weight(1f))
                    if (screenWeekAgo != null && screenWeekAgo > 0L &&
                        screenToday < screenWeekAgo
                    ) {
                        StatusPill(
                            "↓ ${formatDurationShort(((screenWeekAgo - screenToday) / 60000L).toInt())} saved"
                        )
                    }
                }
                if (screenWeekAgo != null && screenWeekAgo > 0L) {
                    val diffPct = ((screenToday - screenWeekAgo) * 100L / screenWeekAgo)
                    Text(
                        if (diffPct <= 0) "${diffPct}%" else "+$diffPct%",
                        fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Accent
                    )
                    Text(
                        "${formatDurationShort((screenToday / 60000L).toInt())} today · " +
                            "was ${formatDurationShort((screenWeekAgo / 60000L).toInt())}/day last week",
                        color = Muted, fontSize = 13.sp
                    )
                } else {
                    Text(
                        formatDurationBig((screenToday / 60000L).toInt()),
                        fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Accent
                    )
                    Text("today (approx.)", color = Muted, fontSize = 13.sp)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Filled.Info)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Screen time", color = Color.White,
                            fontWeight = FontWeight.SemiBold)
                        Text(
                            "Needs Usage Access to show real screen time. " +
                                "No fake numbers without it.",
                            color = Muted, fontSize = 13.sp, lineHeight = 18.sp
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                            )
                        } catch (e: Exception) { /* settings unavailable */ }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Allow Usage Access") }
            }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Lock time", color = Muted, fontSize = 12.sp)
                    Text(
                        "Today · ${formatDurationShort((todayMs / 60000L).toInt())}",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp
                    )
                }
                StatusPill("7d")
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.background(CardBg2, RoundedCornerShape(50))
                        .border(1.dp, BorderColor, RoundedCornerShape(50))
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) { Text("35d", color = Muted, fontSize = 12.sp) }
            }
            Spacer(Modifier.height(14.dp))
            val last7 = (6 downTo 0).map { offset ->
                val date = today.minusDays(offset.toLong())
                date to Prefs.lockMillisForDate(context, date)
            }
            val maxMs = last7.maxOf { it.second }.coerceAtLeast(3600000L)
            Row(
                Modifier.fillMaxWidth().height(96.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                last7.forEach { (date, ms) ->
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.fillMaxWidth()
                                .height((64f * ms / maxMs).dp.coerceAtLeast(4.dp))
                                .background(
                                    if (date == today) Accent else AccentDim,
                                    RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)
                                )
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            date.dayOfWeek.name.take(1), color = Muted, fontSize = 11.sp
                        )
                    }
                }
            }
        }

        SectionCard {
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)),
                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMini("Total off", formatDurationShort((totalMs / 60000L).toInt()),
                    Modifier.weight(1f))
                StatMini(
                    "Daily avg",
                    if (daysWithLock > 0)
                        formatDurationShort((totalMs / daysWithLock / 60000L).toInt())
                    else "0m",
                    Modifier.weight(1f)
                )
                StatMini("Goal days 2h+", "$goalDays/${today.dayOfMonth}",
                    Modifier.weight(1f))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { day ->
                    Text(day, color = Muted, fontSize = 11.sp,
                        modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.height(6.dp))
            val firstOffset = month.atDay(1).dayOfWeek.value - 1 // Monday = 0
            val cells = firstOffset + month.lengthOfMonth()
            val rows = (cells + 6) / 7
            for (row in 0 until rows) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until 7) {
                        val dayNumber = row * 7 + col - firstOffset + 1
                        if (dayNumber !in 1..month.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val date = month.atDay(dayNumber)
                            val ms = if (date.isAfter(today)) 0L
                            else Prefs.lockMillisForDate(context, date)
                            val isToday = date == today
                            Box(
                                Modifier.weight(1f).height(44.dp)
                                    .background(
                                        when {
                                            ms >= 2L * 3600000L -> AccentDim
                                            ms > 0L -> AccentDim.copy(alpha = 0.45f)
                                            else -> CardBg2
                                        },
                                        RoundedCornerShape(10.dp)
                                    )
                                    .then(
                                        if (isToday) Modifier.border(
                                            1.5.dp, Accent, RoundedCornerShape(10.dp)
                                        ) else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "$dayNumber", fontSize = 12.sp,
                                        color = if (date.isAfter(today)) Muted else Color.White,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (ms > 0L) {
                                        Text(
                                            formatDurationShort((ms / 60000L).toInt()),
                                            fontSize = 9.sp, color = Accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (history.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "No lock sessions recorded yet — stats fill in from your real locks.",
                    color = Muted, fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
private fun StatMini(label: String, value: String, modifier: Modifier = Modifier) {
    Box(
        modifier.background(CardBg2, RoundedCornerShape(12.dp))
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp)).padding(12.dp)
    ) {
        Column {
            Text(label, color = Muted, fontSize = 11.sp)
            Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HealthScreen() {
    val context = LocalContext.current
    var eyeEnabled by remember { mutableStateOf(Prefs.eyeEnabled(context)) }
    var waterEnabled by remember { mutableStateOf(Prefs.waterEnabled(context)) }
    var waterInterval by remember { mutableIntStateOf(Prefs.waterIntervalMinutes(context)) }
    var waterCount by remember { mutableIntStateOf(Prefs.waterToday(context)) }
    var waterGoal by remember { mutableIntStateOf(Prefs.waterGoal(context)) }
    var stepGoal by remember { mutableIntStateOf(Prefs.stepGoal(context)) }
    var eyeBreaks by remember { mutableIntStateOf(Prefs.eyeBreaksToday(context)) }
    val steps = rememberStepsToday()
    var activityGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> activityGranted = granted }
    val sensorAvailable = remember {
        context.getSystemService(SensorManager::class.java)
            ?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }
    val waterPct = (waterCount.toFloat() / waterGoal).coerceIn(0f, 1f)
    val stepPct = (steps.toFloat() / stepGoal).coerceIn(0f, 1f)
    val eyePct = (eyeBreaks.toFloat() / 9f).coerceIn(0f, 1f)
    val score = ((waterPct + stepPct + eyePct) / 3f * 100f).roundToInt()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        ScreenTitle("Daily care", "Health")

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(122.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val outer = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                        val inset = 16.dp.toPx()
                        drawArc(BorderColor, -90f, 360f, false, style = outer)
                        drawArc(Accent, -90f, 360f * score / 100f, false, style = outer)
                        drawArc(
                            AccentDim.copy(alpha = 0.55f), -90f,
                            360f * waterPct, false,
                            topLeft = Offset(inset, inset),
                            size = androidx.compose.ui.geometry.Size(
                                size.width - inset * 2, size.height - inset * 2
                            ),
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$score", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                            color = Color.White)
                        Text("Score", color = Muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    HealthSummaryRow(Icons.Filled.Favorite, "Water",
                        "$waterCount / $waterGoal glasses")
                    HealthSummaryRow(Icons.Filled.Star, "Steps",
                        "%,d / %,d".format(steps, stepGoal))
                    HealthSummaryRow(Icons.Filled.Info, "Eye breaks",
                        "$eyeBreaks / 9 breaks")
                }
            }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Favorite)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Eye reminder", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("20-20-20 · every 20 minutes", color = Muted, fontSize = 12.sp)
                }
                Switch(
                    checked = eyeEnabled,
                    onCheckedChange = {
                        eyeEnabled = it
                        Prefs.setEyeEnabled(context, it)
                        if (it) Reminders.scheduleEye(context)
                        else Reminders.cancelEye(context)
                    },
                    colors = accentSwitchColors()
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Breaks today", color = Muted, fontSize = 12.sp)
                    Text("$eyeBreaks / 9", fontSize = 26.sp,
                        fontWeight = FontWeight.Bold, color = Color.White)
                }
                Box(
                    Modifier.background(CardBg2, RoundedCornerShape(50))
                        .border(1.dp, BorderColor, RoundedCornerShape(50))
                        .clickable { eyeBreaks = Prefs.addEyeBreak(context) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("✓ Break done", color = Color.White, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(12.dp))
            SegmentedProgress(eyePct, 9)
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Favorite)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Water", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Reminder interval", color = Muted, fontSize = 12.sp)
                }
                Text("$waterCount/$waterGoal", color = Color.White,
                    fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = waterEnabled,
                    onCheckedChange = {
                        waterEnabled = it
                        Prefs.setWaterEnabled(context, it)
                        if (it) Reminders.scheduleWater(context)
                        else Reminders.cancelWater(context)
                    },
                    colors = accentSwitchColors()
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 45, 60, 90).forEach { preset ->
                    PresetChip(
                        formatDurationShort(preset), waterInterval == preset,
                        Modifier.weight(1f)
                    ) {
                        waterInterval = preset
                        Prefs.setWaterIntervalMinutes(context, preset)
                        if (waterEnabled) Reminders.scheduleWater(context)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                repeat(waterGoal.coerceAtMost(12)) { index ->
                    val filled = index < waterCount
                    Box(
                        Modifier.size(30.dp).background(
                            if (filled) Accent.copy(alpha = 0.16f) else CardBg2,
                            RoundedCornerShape(9.dp)
                        ).border(
                            1.dp, if (filled) Accent.copy(alpha = 0.5f) else BorderColor,
                            RoundedCornerShape(9.dp)
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Favorite, contentDescription = null,
                            tint = if (filled) Accent else Muted.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { waterCount = Prefs.addWater(context, 1) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent, contentColor = OnAccent
                    )
                ) { Text("+ Add a glass", fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.height(48.dp)
                        .background(CardBg2, RoundedCornerShape(12.dp))
                        .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
                        .clickable { waterCount = Prefs.addWater(context, -1) }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) { Text("Undo", color = Muted, fontWeight = FontWeight.SemiBold) }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily goal: $waterGoal", color = Muted, modifier = Modifier.weight(1f))
                PresetChip("−", false, Modifier.width(46.dp)) {
                    waterGoal = (waterGoal - 1).coerceAtLeast(1)
                    Prefs.setWaterGoal(context, waterGoal)
                }
                Spacer(Modifier.width(8.dp))
                PresetChip("+", false, Modifier.width(46.dp)) {
                    waterGoal = (waterGoal + 1).coerceAtMost(30)
                    Prefs.setWaterGoal(context, waterGoal)
                }
            }
        }

        SectionCard {
            Text("Steps today", color = Muted, fontSize = 12.sp)
            when {
                !sensorAvailable -> Text(
                    "This phone has no step-counter sensor.",
                    color = Color.White
                )
                !activityGranted -> {
                    Text("Step counting needs Physical activity permission.",
                        color = Color.White)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = {
                        permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    }, shape = RoundedCornerShape(12.dp)) {
                        Text("Allow physical activity")
                    }
                }
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "%,d".format(steps), fontSize = 32.sp,
                            fontWeight = FontWeight.Bold, color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            "${(stepPct * 100).roundToInt()}% of %,d".format(stepGoal)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SlimProgress(stepPct)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Step goal: %,d".format(stepGoal), color = Muted,
                    modifier = Modifier.weight(1f))
                PresetChip("−1000", false, Modifier.width(72.dp)) {
                    stepGoal = (stepGoal - 1000).coerceAtLeast(1000)
                    Prefs.setStepGoal(context, stepGoal)
                }
                Spacer(Modifier.width(8.dp))
                PresetChip("+1000", false, Modifier.width(72.dp)) {
                    stepGoal = (stepGoal + 1000).coerceAtMost(50000)
                    Prefs.setStepGoal(context, stepGoal)
                }
            }
        }
    }
}

@Composable
private fun HealthSummaryRow(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Accent,
            modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(9.dp))
        Column {
            Text(label, color = Muted, fontSize = 12.sp)
            Text(value, color = Color.White, fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen() {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) { delay(2000L); refreshTick++ }
    }
    @Suppress("UNUSED_EXPRESSION")
    refreshTick
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }
    val activityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }

    val accessibilityOn = isAccessibilityEnabled(context)
    val overlayOn = Settings.canDrawOverlays(context)
    val notificationsOn = if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else true
    val activityOn = ContextCompat.checkSelfPermission(
        context, Manifest.permission.ACTIVITY_RECOGNITION
    ) == PackageManager.PERMISSION_GRANTED
    val batteryUnrestricted = context.getSystemService(PowerManager::class.java)
        ?.isIgnoringBatteryOptimizations(context.packageName) == true
    val readyCount = listOf(
        accessibilityOn, overlayOn, notificationsOn, activityOn, batteryUnrestricted
    ).count { it }

    var delaySeconds by remember {
        mutableIntStateOf(Prefs.phoneLockDelaySeconds(context))
    }
    var lockScheduleEnabled by remember {
        mutableStateOf(Prefs.phoneLockScheduleEnabled(context))
    }
    var lockScheduleStart by remember {
        mutableIntStateOf(Prefs.phoneLockScheduleStart(context))
    }
    var lockScheduleDuration by remember {
        mutableIntStateOf(Prefs.phoneLockScheduleDuration(context))
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        ScreenTitle("Keep the lock working", "Setup")

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$readyCount of 5 ready", color = Color.White,
                    fontWeight = FontWeight.Bold, fontSize = 18.sp,
                    modifier = Modifier.weight(1f)
                )
                Text("Permissions", color = Muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            SegmentedProgress(readyCount / 5f, 5)
        }

        SectionCard {
            PermissionRow(
                Icons.Filled.Info, "Accessibility", accessibilityOn
            ) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            PermissionRow(
                Icons.Filled.Star, "Display over other apps", overlayOn
            ) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
            PermissionRow(
                Icons.Filled.Notifications, "Notifications", notificationsOn
            ) {
                if (Build.VERSION.SDK_INT >= 33) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            PermissionRow(
                Icons.Filled.Favorite, "Physical activity (steps)", activityOn
            ) { activityLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
            PermissionRow(
                Icons.Filled.Warning, "Battery — no restrictions", batteryUnrestricted,
                last = true
            ) {
                context.startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
            Text(
                "Accessibility sees only which app opens — never content or passwords. " +
                    "MIUI/HyperOS: Autostart ON · Battery → No restrictions · " +
                    "pop-up windows → Allow.",
                color = Muted, fontSize = 12.sp, lineHeight = 18.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Lock)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Screen-on delay", color = Color.White,
                        fontWeight = FontWeight.SemiBold)
                    Text(
                        "Screen stays on for ${delaySeconds}s during lock, " +
                            "showing remaining time",
                        color = Muted, fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Prefs.PHONE_LOCK_DELAY_OPTIONS.forEach { seconds ->
                    PresetChip(
                        "${seconds}s", delaySeconds == seconds, Modifier.weight(1f)
                    ) {
                        delaySeconds = seconds
                        Prefs.setPhoneLockDelaySeconds(context, seconds)
                    }
                }
            }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.DateRange)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Phone-lock schedule", color = Color.White,
                        fontWeight = FontWeight.SemiBold)
                    Text(
                        "Daily ${formatMinutes(lockScheduleStart)} · " +
                            formatDurationShort(lockScheduleDuration),
                        color = Muted, fontSize = 12.sp
                    )
                }
                Switch(
                    checked = lockScheduleEnabled,
                    onCheckedChange = {
                        lockScheduleEnabled = it
                        Prefs.setPhoneLockScheduleEnabled(context, it)
                        Reminders.schedulePhoneLockSchedule(context)
                    },
                    colors = accentSwitchColors()
                )
            }
            Spacer(Modifier.height(8.dp))
            TimeStepper("Start", lockScheduleStart) {
                lockScheduleStart = it
                Prefs.setPhoneLockSchedule(context, lockScheduleStart, lockScheduleDuration)
                Reminders.schedulePhoneLockSchedule(context)
            }
            Spacer(Modifier.height(6.dp))
            Text("Lock duration", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 90, 120, 480).forEach { preset ->
                    PresetChip(
                        formatDurationShort(preset),
                        lockScheduleDuration == preset, Modifier.weight(1f)
                    ) {
                        lockScheduleDuration = preset
                        Prefs.setPhoneLockSchedule(
                            context, lockScheduleStart, lockScheduleDuration
                        )
                    }
                }
            }
        }

        UpdateCard()
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector, title: String, granted: Boolean,
    last: Boolean = false, onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(12.dp))
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        if (granted) {
            StatusPill("Granted")
        } else {
            Box(
                Modifier.background(CardBg2, RoundedCornerShape(50))
                    .border(1.dp, BorderColor, RoundedCornerShape(50))
                    .clickable { onClick() }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Allow", color = Color.White, fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (!last) {
        Box(
            Modifier.fillMaxWidth().height(1.dp).background(BorderColor)
        )
    }
}
@Composable
private fun UpdateDownloadButton(info: Updater.UpdateInfo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<Int?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    Column {
        progress?.let { percent ->
            LinearProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(SmallGap))
            Text("Downloading… $percent%", color = Color.White.copy(alpha = 0.85f))
            Spacer(Modifier.height(SmallGap))
        }
        status?.let {
            Text(it, color = Accent, lineHeight = 22.sp)
            Spacer(Modifier.height(SmallGap))
        }
        Button(
            enabled = progress == null,
            onClick = {
                if (!Updater.canInstall(context)) {
                    status = "Allow FocusGuard to install apps, then tap again."
                    Updater.openInstallPermissionSettings(context)
                } else {
                    progress = 0
                    status = null
                    scope.launch {
                        try {
                            val apk = Updater.download(context, info) { progress = it }
                            status = "Download verified. Opening installer…"
                            Updater.openInstaller(context, apk)
                        } catch (e: Exception) {
                            status = e.message ?: "Update failed. Try again."
                        } finally {
                            progress = null
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Download & install v${info.version}", fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun UpdateDialog(info: Updater.UpdateInfo, onDismiss: () -> Unit) {
    AlertDialog(
        containerColor = CardBg,
        onDismissRequest = onDismiss,
        title = { Text("Update available — v${info.version}") },
        text = {
            Column {
                Text(
                    "A new FocusGuard version is on GitHub Releases." +
                        if (info.sizeBytes > 0)
                            " Size: ${"%.1f".format(info.sizeBytes / 1024.0 / 1024.0)} MB."
                        else "",
                    lineHeight = 22.sp
                )
                Spacer(Modifier.height(InnerGap))
                UpdateDownloadButton(info)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Later") }
        }
    )
}

@Composable
private fun UpdateCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<Updater.UpdateInfo?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Filled.Refresh)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("App update", color = Color.White,
                    fontWeight = FontWeight.SemiBold)
                Text(
                    "Version ${Updater.currentVersion(context)} · GitHub Releases",
                    color = Muted, fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(InnerGap))
        info?.let {
            Text(
                "v${it.version} is available.",
                color = Accent, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(SmallGap))
            UpdateDownloadButton(it)
            Spacer(Modifier.height(SmallGap))
        }
        status?.let {
            Text(it, color = Color.White.copy(alpha = 0.85f), lineHeight = 22.sp)
            Spacer(Modifier.height(SmallGap))
        }
        Box(
            Modifier.fillMaxWidth().height(48.dp)
                .background(CardBg2, RoundedCornerShape(12.dp))
                .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
                .clickable(enabled = !checking) {
                checking = true
                status = null
                scope.launch {
                    try {
                        info = Updater.check(context)
                        if (info == null) status = "You are on the latest version."
                    } catch (e: Exception) {
                        status = "Could not check for updates: ${e.message}"
                    } finally {
                        checking = false
                    }
                }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (checking) "Checking…" else "Check",
                color = Color.White, fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Boolean
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        containerColor = CardBg,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value ->
                        pin = value.filter { it.isDigit() }.take(8)
                    },
                    label = { Text("PIN") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CardBg2,
                        unfocusedContainerColor = CardBg2,
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = BorderColor,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Accent
                    ),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                error?.let {
                    Spacer(Modifier.height(SmallGap))
                    Text(it, color = Color(0xFFF87171))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (!onConfirm(pin)) error = "Wrong or invalid PIN. Try again."
            }) { Text("Confirm") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    return enabled.split(':').any { it.startsWith(context.packageName) }
}

private fun formatEndTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("EEE d MMM, h:mm:ss a", Locale.ENGLISH))

private fun formatMinutes(minutes: Int): String =
    "%02d:%02d".format(minutes / 60, minutes % 60)

private fun formatDurationBig(minutes: Int): String = when {
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h ${minutes % 60}m"
}

private fun formatDurationShort(minutes: Int): String = when {
    minutes <= 0 -> "0m"
    minutes < 60 -> "${minutes}m"
    minutes % 60 == 0 -> "${minutes / 60}h"
    else -> "${minutes / 60}h${"%02d".format(minutes % 60)}m"
}

private fun formatClock(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
