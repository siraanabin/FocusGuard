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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
private val ScreenPadding = 18.dp
private val SectionGap = 14.dp
private val InnerGap = 12.dp
private val SmallGap = 8.dp

@Composable
fun FocusGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg,
            surface = CardBg,
            onBackground = Color.White,
            onSurface = Color.White,
            onPrimary = Color(0xFF04241C)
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
            NavigationBar(containerColor = Color(0xFF0B100F)) {
                Tab.values().forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Accent,
                            selectedTextColor = Accent,
                            indicatorColor = AccentDim.copy(alpha = 0.45f),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted
                        )
                    )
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
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(Modifier.padding(18.dp)) {
            if (title != null) {
                Text(
                    title, fontWeight = FontWeight.Bold, fontSize = 17.sp,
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
        Modifier.size(38.dp)
            .background(Accent.copy(alpha = 0.13f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ScreenTitle(kicker: String, title: String) {
    Column {
        Text(kicker, color = Muted, fontSize = 13.sp)
        Text(title, fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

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
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(Modifier.padding(14.dp)) {
            Icon(icon, contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(8.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(label, fontSize = 12.sp, color = Muted)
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
            Modifier.fillMaxWidth().height(64.dp)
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
                val tickGap = 22f
                val count = (size.width / tickGap).toInt()
                for (i in -count / 2..count / 2) {
                    val x = centerX + i * tickGap
                    val major = i % 5 == 0
                    val h = if (major) 34f else 18f
                    drawLine(
                        color = if (i == 0) Accent else Muted.copy(alpha = 0.55f),
                        start = Offset(x, size.height / 2f - h / 2f),
                        end = Offset(x, size.height / 2f + h / 2f),
                        strokeWidth = if (i == 0) 5f else 2.5f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDurationShort((minutes - 60).coerceAtLeast(1)), color = Muted, fontSize = 12.sp)
            Text("← drag →", color = Muted, fontSize = 12.sp)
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
                Box(
                    Modifier.background(AccentDim.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text("$streak-day streak", color = Accent, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
            }
            IconBadge(Icons.Filled.Notifications)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardCard(
                Icons.Filled.Favorite,
                "${Prefs.waterToday(context)}/${Prefs.waterGoal(context)}",
                "পানি · গ্লাস", Modifier.weight(1f)
            )
            DashboardCard(
                Icons.Filled.Star, "%,d".format(steps), "Steps", Modifier.weight(1f)
            )
            DashboardCard(
                Icons.Filled.Lock,
                formatDurationShort(
                    (Prefs.todayLockMillis(context) / 60000L).toInt()
                ),
                "Lock today", Modifier.weight(1f)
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
                Text(
                    "কতক্ষণ লক করবেন", color = Muted, fontSize = 13.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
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
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120, 240).forEach { preset ->
                        FilterChip(
                            selected = lockMinutes == preset,
                            onClick = { lockMinutes = preset; customMinutes = "" },
                            label = { Text(formatDurationShort(preset)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = {
                        lockMinutes = (lockMinutes - 5).coerceAtLeast(1)
                    }) { Text("−5m") }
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
                        label = { Text("Custom minutes") },
                        placeholder = { Text("1–1440") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = {
                        lockMinutes = (lockMinutes + 5)
                            .coerceAtMost(Prefs.MAX_PHONE_LOCK_MINUTES)
                    }) { Text("+5m") }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { startLock(instant = false) },
                        modifier = Modifier.weight(1.35f).height(54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Phone lock", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = { startLock(instant = true) },
                        modifier = Modifier.weight(1f).height(54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("⚡ Instant lock", fontWeight = FontWeight.SemiBold) }
                }
                Text(
                    "Max 24 hours · no PIN exit · 1 emergency exit/week on the lock screen",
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
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Icon(Icons.Filled.DateRange, contentDescription = null,
                        tint = Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("পরবর্তী লক", color = Muted, fontSize = 12.sp)
                    Text(
                        if (nextSchedule > 0L) formatClock(nextSchedule) +
                            " · ${formatDurationShort(Prefs.phoneLockScheduleDuration(context))}"
                        else "Schedule off",
                        color = Color.White, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Icon(Icons.Filled.ExitToApp, contentDescription = null,
                        tint = Accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("ইমার্জেন্সি এক্সিট", color = Muted, fontSize = 12.sp)
                    Text(
                        if (Prefs.emergencyExitAvailable(context)) "1/1 বাকি"
                        else "0/1 · used this week",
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
                        FilterChip(
                            selected = sessionMinutes == preset,
                            onClick = { sessionMinutes = preset },
                            label = { Text(formatDurationShort(preset)) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = strict, onCheckedChange = { strict = it })
                    Spacer(Modifier.width(10.dp))
                    Text("Strict mode (PIN needed to stop)", color = Color.White)
                }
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
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Start blocking", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    if (showLockWarning) {
        val endAt = System.currentTimeMillis() + lockMinutes * 60000L
        AlertDialog(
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
    val maxUsage = usage.values.maxOrNull() ?: 0L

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
                Box(
                    Modifier.background(AccentDim.copy(alpha = 0.55f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text("${blocked.size} selected", color = Accent, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold)
                }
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
                    Text("Screen time today", color = Muted, fontSize = 12.sp)
                    Text(
                        "${formatDurationShort((blockedMs / 60000L).toInt())} of " +
                            formatDurationShort((totalMs / 60000L).toInt()) +
                            " in blocked apps",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            if (totalMs > 0) (blockedMs.toFloat() / totalMs)
                                .coerceIn(0f, 1f) else 0f
                        },
                        modifier = Modifier.fillMaxWidth(), color = Accent
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search apps") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            )
        }
        items(visible, key = { it.packageName }) { app ->
            val checked = app.packageName in blocked
            val appUsage = usage[app.packageName] ?: 0L
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardBg),
                modifier = Modifier.fillMaxWidth()
                    .clickable(enabled = !locked) {
                        blocked = if (checked) blocked - app.packageName
                        else blocked + app.packageName
                        Prefs.setBlockedApps(context, blocked)
                    }
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(40.dp)
                            .background(Accent.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            app.label.firstOrNull()?.uppercase() ?: "?",
                            color = Accent, fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(
                                app.label, color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            if (appUsage > 0L) {
                                Text(
                                    formatDurationShort((appUsage / 60000L).toInt()),
                                    color = Muted, fontSize = 12.sp
                                )
                            }
                        }
                        if (maxUsage > 0L && appUsage > 0L) {
                            Spacer(Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { (appUsage.toFloat() / maxUsage).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = AccentDim
                            )
                        } else {
                            Text(
                                app.packageName, color = Muted, fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    if (checked) {
                        Box(
                            Modifier.size(28.dp).background(Accent, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = "Selected",
                                tint = Color(0xFF04241C), modifier = Modifier.size(17.dp))
                        }
                    } else {
                        Box(
                            Modifier.size(28.dp)
                                .border(1.5.dp, Muted.copy(alpha = 0.6f), CircleShape)
                        )
                    }
                }
            }
        }
        item {
            SectionCard("Daily schedule") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Filled.DateRange)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Block selected apps daily", color = Color.White,
                            fontWeight = FontWeight.SemiBold)
                        Text("Tap a time to shift 30 min", color = Muted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = scheduleEnabled,
                        onCheckedChange = {
                            scheduleEnabled = it
                            Prefs.setScheduleEnabled(context, it)
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
                TimeStepper("From", scheduleStart) {
                    scheduleStart = it
                    Prefs.setSchedule(context, scheduleStart, scheduleEnd)
                }
                TimeStepper("Until", scheduleEnd) {
                    scheduleEnd = it
                    Prefs.setSchedule(context, scheduleStart, scheduleEnd)
                }
                Text(
                    "Overnight windows work too, e.g. 23:00 – 06:00.",
                    color = Muted, fontSize = 12.sp
                )
            }
        }
        item {
            SectionCard("PIN strict mode") {
                Text(
                    if (Prefs.hasPin(context))
                        "PIN is set. Needed to stop a Strict session early."
                    else "No PIN yet. Strict mode needs one.",
                    color = Muted
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showSetPin = true },
                    shape = RoundedCornerShape(12.dp)
                ) { Text(if (Prefs.hasPin(context)) "Change PIN" else "Set PIN") }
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
private fun TimeStepper(label: String, minutes: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Muted, modifier = Modifier.width(52.dp))
        OutlinedButton(
            onClick = { onChange((minutes - 30 + 1440) % 1440) },
            shape = RoundedCornerShape(12.dp)
        ) { Text("−30m") }
        Text(
            formatMinutes(minutes), color = Accent, fontWeight = FontWeight.Bold,
            fontSize = 17.sp, modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center
        )
        OutlinedButton(
            onClick = { onChange((minutes + 30) % 1440) },
            shape = RoundedCornerShape(12.dp)
        ) { Text("+30m") }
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
                Text("Screen time today (approx.)", color = Muted, fontSize = 12.sp)
                Text(
                    formatDurationBig((screenToday / 60000L).toInt()),
                    fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Accent
                )
                if (screenWeekAgo != null && screenWeekAgo > 0L) {
                    val diffPct = ((screenToday - screenWeekAgo) * 100L / screenWeekAgo)
                    Text(
                        "Last week daily avg ${formatDurationShort((screenWeekAgo / 60000L).toInt())} · " +
                            if (diffPct <= 0) "${-diffPct}% কমেছে" else "$diffPct% বেড়েছে",
                        color = Muted
                    )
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
            Text("Lock time · last 7 days", color = Muted, fontSize = 12.sp)
            Text(
                "Today · ${formatDurationShort((todayMs / 60000L).toInt())}",
                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp
            )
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
                                Modifier.weight(1f).height(46.dp)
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
        modifier.background(CardBg2, RoundedCornerShape(14.dp)).padding(12.dp)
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
                Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 13f, cap = StrokeCap.Round)
                        drawArc(Muted.copy(alpha = 0.18f), -90f, 360f, false, style = stroke)
                        drawArc(Accent, -90f, 360f * score / 100f, false, style = stroke)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$score", fontSize = 34.sp, fontWeight = FontWeight.Bold,
                            color = Color.White)
                        Text("Score", color = Muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.width(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HealthSummaryRow("Water", "$waterCount / $waterGoal glasses")
                    HealthSummaryRow("Steps", "%,d / %,d".format(steps, stepGoal))
                    HealthSummaryRow("Eye breaks", "$eyeBreaks / 9 breaks")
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
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Breaks done today", color = Muted, fontSize = 12.sp)
                    Text("$eyeBreaks", fontSize = 26.sp, fontWeight = FontWeight.Bold,
                        color = Color.White)
                }
                OutlinedButton(
                    onClick = { eyeBreaks = Prefs.addEyeBreak(context) },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("✓ Break done") }
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { eyePct }, modifier = Modifier.fillMaxWidth(), color = Accent
            )
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Favorite)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Water", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("পানি খাওয়ার reminder", color = Muted, fontSize = 12.sp)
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
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 45, 60, 90).forEach { preset ->
                    FilterChip(
                        selected = waterInterval == preset,
                        onClick = {
                            waterInterval = preset
                            Prefs.setWaterIntervalMinutes(context, preset)
                            if (waterEnabled) Reminders.scheduleWater(context)
                        },
                        label = { Text(formatDurationShort(preset)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(waterGoal.coerceAtMost(12)) { index ->
                    Text(
                        "🥛", fontSize = 19.sp,
                        color = if (index < waterCount) Accent else Muted.copy(alpha = 0.35f)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { waterCount = Prefs.addWater(context, 1) },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("+ Add a glass") }
                OutlinedButton(
                    onClick = { waterCount = Prefs.addWater(context, -1) },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Undo") }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily goal: $waterGoal", color = Muted, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    waterGoal = (waterGoal - 1).coerceAtLeast(1)
                    Prefs.setWaterGoal(context, waterGoal)
                }) { Text("−") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    waterGoal = (waterGoal + 1).coerceAtMost(30)
                    Prefs.setWaterGoal(context, waterGoal)
                }) { Text("+") }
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
                        Box(
                            Modifier.background(AccentDim.copy(alpha = 0.55f),
                                RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                "${(stepPct * 100).roundToInt()}% of %,d".format(stepGoal),
                                color = Accent, fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { stepPct },
                        modifier = Modifier.fillMaxWidth().height(8.dp), color = Accent
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Step goal: %,d".format(stepGoal), color = Muted,
                    modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    stepGoal = (stepGoal - 1000).coerceAtLeast(1000)
                    Prefs.setStepGoal(context, stepGoal)
                }) { Text("−1000") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    stepGoal = (stepGoal + 1000).coerceAtMost(50000)
                    Prefs.setStepGoal(context, stepGoal)
                }) { Text("+1000") }
            }
        }
    }
}

@Composable
private fun HealthSummaryRow(label: String, value: String) {
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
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
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { readyCount / 5f },
                modifier = Modifier.fillMaxWidth().height(7.dp), color = Accent
            )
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
                "Accessibility only sees which app opens — never screen content or passwords. " +
                    "On MIUI/HyperOS also set Autostart ON, Battery saver → No restrictions, " +
                    "and Display pop-up windows in background → Allow.",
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
                    FilterChip(
                        selected = delaySeconds == seconds,
                        onClick = {
                            delaySeconds = seconds
                            Prefs.setPhoneLockDelaySeconds(context, seconds)
                        },
                        label = { Text("${seconds}s") },
                        modifier = Modifier.weight(1f)
                    )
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
                    }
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
                    FilterChip(
                        selected = lockScheduleDuration == preset,
                        onClick = {
                            lockScheduleDuration = preset
                            Prefs.setPhoneLockSchedule(
                                context, lockScheduleStart, lockScheduleDuration
                            )
                        },
                        label = { Text(formatDurationShort(preset)) },
                        modifier = Modifier.weight(1f)
                    )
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
        Modifier.fillMaxWidth().padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(12.dp))
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        if (granted) {
            Box(
                Modifier.background(AccentDim.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Granted", color = Accent, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold)
            }
        } else {
            OutlinedButton(
                onClick = onClick, shape = RoundedCornerShape(50)
            ) { Text("Allow") }
        }
    }
    if (!last) {
        Box(
            Modifier.fillMaxWidth().height(1.dp)
                .background(Muted.copy(alpha = 0.14f))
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

    SectionCard("App update") {
        Text(
            "Installed version: v${Updater.currentVersion(context)}. " +
                "Updates come from GitHub Releases (siraanabin/FocusGuard).",
            color = Color.White.copy(alpha = 0.85f), lineHeight = 22.sp
        )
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
        OutlinedButton(
            enabled = !checking,
            onClick = {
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
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text(if (checking) "Checking…" else "Check for updates") }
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
