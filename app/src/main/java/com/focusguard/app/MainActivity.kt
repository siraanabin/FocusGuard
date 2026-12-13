package com.focusguard.app

import android.Manifest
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
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// One spacing scale used on every screen, so padding, card gaps and
// alignment stay consistent instead of drifting screen by screen.
private val ScreenPadding = 20.dp   // screen edge -> content
private val CardPadding = 18.dp     // card edge -> card content
private val SectionGap = 16.dp      // between cards / sections
private val InnerGap = 12.dp        // between elements inside a card
private val SmallGap = 8.dp         // tight pairs (label + control)

private val Bg = Color(0xFF0B1220)
private val CardBg = Color(0xFF16213A)
private val Accent = Color(0xFF2DD4BF)

@Composable
fun FocusGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg,
            surface = CardBg,
            onBackground = Color.White,
            onSurface = Color.White
        ),
        content = content
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Reminders.ensureChannels(this)
        Reminders.scheduleAll(this)
        setContent {
            FocusGuardTheme { FocusGuardApp() }
        }
    }
}

private enum class Tab(val label: String) { Home("Home"), Block("Block"), Health("Health"), Setup("Setup") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusGuardApp() {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.Home) }
    var launchUpdate by remember { mutableStateOf<Updater.UpdateInfo?>(null) }
    // Check GitHub Releases once on launch, like JET. Silent on failure
    // (offline, no release yet) — manual check lives in the Setup tab.
    LaunchedEffect(Unit) {
        launchUpdate = try {
            Updater.check(context)
        } catch (e: Exception) {
            null
        }
    }
    launchUpdate?.let { info ->
        UpdateDialog(info = info, onDismiss = { launchUpdate = null })
    }
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = CardBg) {
                NavigationBarItem(
                    selected = tab == Tab.Home, onClick = { tab = Tab.Home },
                    icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                    label = { Text("Home") }
                )
                NavigationBarItem(
                    selected = tab == Tab.Block, onClick = { tab = Tab.Block },
                    icon = { Icon(Icons.Filled.Block, contentDescription = "Block") },
                    label = { Text("Block") }
                )
                NavigationBarItem(
                    selected = tab == Tab.Health, onClick = { tab = Tab.Health },
                    icon = { Icon(Icons.Filled.Favorite, contentDescription = "Health") },
                    label = { Text("Health") }
                )
                NavigationBarItem(
                    selected = tab == Tab.Setup, onClick = { tab = Tab.Setup },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "Setup") },
                    label = { Text("Setup") }
                )
            }
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .background(Bg)
                .padding(padding)
        ) {
            when (tab) {
                Tab.Home -> HomeScreen()
                Tab.Block -> BlockScreenTab()
                Tab.Health -> HealthScreen()
                Tab.Setup -> SetupScreen()
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg)
    ) {
        Column(Modifier.padding(CardPadding)) {
            Text(
                title, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                lineHeight = 24.sp, color = Color.White
            )
            Spacer(Modifier.height(InnerGap))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen() {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }
    var durationMinutes by remember { mutableIntStateOf(60) }
    var strict by remember { mutableStateOf(Prefs.strictMode(context)) }
    var showPinStop by remember { mutableStateOf(false) }
    var lockDurationMinutes by remember { mutableIntStateOf(60) }
    var customLockMinutes by remember { mutableStateOf("") }
    var lockInputError by remember { mutableStateOf<String?>(null) }
    var showLockWarning by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val sessionEnd = Prefs.sessionEnd(context)
    val sessionActive = sessionEnd > now
    val blockedCount = Prefs.blockedApps(context).size
    val phoneLockEnd = Prefs.phoneLockEnd(context)
    val phoneLockActive = phoneLockEnd > now
    val accessibilityOn = isAccessibilityEnabled(context)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        Text("🛡️ FocusGuard", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            "Block distracting apps, rest your eyes, drink water, keep moving.",
            color = Color.White.copy(alpha = 0.7f), lineHeight = 22.sp
        )

        if (!accessibilityOn) {
            SectionCard("⚠️ Blocker is not switched on") {
                Text(
                    "App blocking needs the FocusGuard Accessibility service. " +
                        "Open the Setup tab and turn it on — it only sees which app opens, " +
                        "never your screen content or passwords.",
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        SectionCard(if (sessionActive) "Focus session running" else "Start a focus session") {
            if (sessionActive) {
                val remaining = ((sessionEnd - now) / 1000).coerceAtLeast(0)
                Text(
                    "%d:%02d:%02d left".format(remaining / 3600, (remaining % 3600) / 60, remaining % 60),
                    fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Accent
                )
                Text(
                    "$blockedCount app(s) blocked" +
                        if (Prefs.strictMode(context)) " • Strict mode (PIN needed to stop)" else "",
                    color = Color.White.copy(alpha = 0.8f)
                )
                Spacer(Modifier.height(InnerGap))
                OutlinedButton(onClick = {
                    if (Prefs.strictMode(context) && Prefs.hasPin(context)) {
                        showPinStop = true
                    } else {
                        Prefs.setSessionEnd(context, 0L)
                        message = "Session stopped."
                    }
                }) { Text("Stop session") }
            } else {
                Text("Duration", color = Color.White.copy(alpha = 0.8f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { minutes ->
                        FilterChip(
                            selected = durationMinutes == minutes,
                            onClick = { durationMinutes = minutes },
                            label = { Text(if (minutes < 60) "${minutes}m" else "${minutes / 60}h") }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = strict, onCheckedChange = { strict = it })
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Strict mode", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Stopping early needs your PIN.",
                            color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp
                        )
                    }
                }
                Spacer(Modifier.height(InnerGap))
                Button(
                    onClick = {
                        when {
                            !accessibilityOn ->
                                message = "Blocker is off — turn on the Accessibility service in the Setup tab first, otherwise nothing will be blocked."
                            blockedCount == 0 ->
                                message = "Pick at least one app in the Block tab first."
                            strict && !Prefs.hasPin(context) ->
                                message = "Set a PIN in the Block tab before using Strict mode."
                            else -> {
                                Prefs.setStrictMode(context, strict)
                                Prefs.setSessionEnd(
                                    context,
                                    System.currentTimeMillis() + durationMinutes * 60_000L
                                )
                                message = "Focus session started. You got this 💪"
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) { Text("Start blocking", fontWeight = FontWeight.SemiBold) }
            }
            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = Accent)
            }
        }


        SectionCard(if (phoneLockActive) "📵 Phone lock running" else "📵 Phone lock") {
            if (phoneLockActive) {
                val remaining = ((phoneLockEnd - now) / 1000).coerceAtLeast(0)
                Text(
                    "%d:%02d:%02d left".format(remaining / 3600, (remaining % 3600) / 60, remaining % 60),
                    fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Accent
                )
                Spacer(Modifier.height(SmallGap))
                Text(
                    "Ends automatically at ${formatEndTime(phoneLockEnd)}. " +
                        "There is no PIN exit — turning the screen on turns it " +
                        "straight back off until then. Calls still come through.",
                    color = Color.White.copy(alpha = 0.8f), lineHeight = 22.sp
                )
            } else {
                Text(
                    "Turn the screen on and it turns straight back off, until " +
                        "the timer ends. No PIN exit. Calls still come through. " +
                        "Maximum 24 hours.",
                    color = Color.White.copy(alpha = 0.8f), lineHeight = 22.sp
                )
                Spacer(Modifier.height(InnerGap))
                Text("Duration", color = Color.White.copy(alpha = 0.8f))
                Spacer(Modifier.height(SmallGap))
                listOf(
                    listOf(15, 30, 60, 120),
                    listOf(240, 480, 720, 1440)
                ).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(SmallGap)) {
                        row.forEach { minutes ->
                            FilterChip(
                                selected = customLockMinutes.isEmpty() &&
                                    lockDurationMinutes == minutes,
                                onClick = {
                                    lockDurationMinutes = minutes
                                    customLockMinutes = ""
                                    lockInputError = null
                                },
                                label = {
                                    Text(
                                        if (minutes < 60) "${minutes}m"
                                        else "${minutes / 60}h"
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(SmallGap))
                }
                Spacer(Modifier.height(SmallGap))
                OutlinedTextField(
                    value = customLockMinutes,
                    onValueChange = { input ->
                        // Digits only, max 4 (1440). Any value 1..1440.
                        val digits = input.filter { it.isDigit() }.take(4)
                        customLockMinutes = digits
                        val parsed = digits.toIntOrNull()
                        when {
                            digits.isEmpty() -> lockInputError = null
                            parsed == null || parsed < 1 ->
                                lockInputError = "Enter at least 1 minute."
                            parsed > Prefs.MAX_PHONE_LOCK_MINUTES ->
                                lockInputError =
                                    "Maximum is 1440 minutes (24 hours)."
                            else -> {
                                lockDurationMinutes = parsed
                                lockInputError = null
                            }
                        }
                    },
                    label = { Text("Custom time (minutes)") },
                    placeholder = { Text("e.g. 1, 2, 45, 90") },
                    singleLine = true,
                    isError = lockInputError != null,
                    supportingText = {
                        Text(
                            lockInputError
                                ?: "1 to 1440 minutes (max 24 hours). " +
                                "Leave empty to use a preset above."
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(SmallGap))
                Button(
                    onClick = {
                        when {
                            !accessibilityOn ->
                                message = "Phone lock needs the Accessibility service — " +
                                    "turn it on in the Setup tab first."
                            lockInputError != null ->
                                message = lockInputError
                            customLockMinutes.isNotEmpty() &&
                                (customLockMinutes.toIntOrNull() ?: 0) !in
                                1..Prefs.MAX_PHONE_LOCK_MINUTES ->
                                message = "Enter 1 to 1440 minutes (max 24 hours)."
                            else -> showLockWarning = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) { Text("Lock my phone", fontWeight = FontWeight.SemiBold) }
            }
        }

        SectionCard("Today") {
            Text(
                "💧 Water: ${Prefs.waterToday(context)} / ${Prefs.waterGoal(context)} glasses",
                color = Color.White
            )
            Spacer(Modifier.height(SmallGap))
            Text(
                "👀 Eye reminder: " + if (Prefs.eyeEnabled(context)) "every 20 minutes" else "off",
                color = Color.White
            )
            Spacer(Modifier.height(SmallGap))
            Text(
                "🗓️ Daily schedule: " + if (Prefs.scheduleEnabled(context)) {
                    "${formatMinutes(Prefs.scheduleStart(context))} – ${formatMinutes(Prefs.scheduleEnd(context))}"
                } else "off",
                color = Color.White
            )
        }
    }

    if (showLockWarning) {
        val endAt = System.currentTimeMillis() + lockDurationMinutes * 60_000L
        AlertDialog(
            onDismissRequest = { showLockWarning = false },
            title = { Text("Lock your phone?") },
            text = {
                Text(
                    "Duration: " +
                        when {
                            lockDurationMinutes < 60 ->
                                "$lockDurationMinutes minute(s)"
                            lockDurationMinutes % 60 == 0 ->
                                "${lockDurationMinutes / 60} hour(s) " +
                                    "($lockDurationMinutes minutes)"
                            else ->
                                "${lockDurationMinutes / 60}h " +
                                    "${lockDurationMinutes % 60}m " +
                                    "($lockDurationMinutes minutes)"
                        } +
                        "\nEnds: ${formatEndTime(endAt)}" +
                        "\n\nThere is NO PIN exit. Turning the screen on will " +
                        "turn it straight back off until the timer ends. " +
                        "Incoming and active calls still work. " +
                        "The lock can never be longer than 24 hours and " +
                        "always ends by itself.",
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    // Hard 24h cap is enforced again inside startPhoneLock.
                    Prefs.startPhoneLock(context, lockDurationMinutes)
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

private data class AppEntry(val label: String, val packageName: String)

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
                } catch (e: Exception) {
                    pkg
                }
                AppEntry(label, pkg)
            }
            .sortedBy { it.label.lowercase() }
    }
    val visible = apps.filter {
        query.isBlank() || it.label.contains(query, ignoreCase = true) ||
            it.packageName.contains(query, ignoreCase = true)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        Text("Block apps", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
        if (locked) {
            Text(
                "🔒 Strict session running — the blocked list is locked until it ends.",
                color = Accent
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search apps") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("${blocked.size} app(s) selected", color = Color.White.copy(alpha = 0.7f))

        LazyColumn(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(SmallGap)
        ) {
            items(visible, key = { it.packageName }) { app ->
                val checked = app.packageName in blocked
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(Accent.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                app.label.firstOrNull()?.uppercase() ?: "?",
                                color = Accent, fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(app.label, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(
                                app.packageName,
                                color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp
                            )
                        }
                        Checkbox(
                            checked = checked,
                            enabled = !locked,
                            onCheckedChange = { isChecked ->
                                blocked = if (isChecked) blocked + app.packageName
                                else blocked - app.packageName
                                Prefs.setBlockedApps(context, blocked)
                            }
                        )
                    }
                }
            }
        }

        SectionCard("Daily schedule") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = scheduleEnabled,
                    onCheckedChange = {
                        scheduleEnabled = it
                        Prefs.setScheduleEnabled(context, it)
                    }
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Block selected apps every day in this window",
                    color = Color.White, modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            TimeStepper("From", scheduleStart) {
                scheduleStart = it
                Prefs.setSchedule(context, scheduleStart, scheduleEnd)
            }
            TimeStepper("Until", scheduleEnd) {
                scheduleEnd = it
                Prefs.setSchedule(context, scheduleStart, scheduleEnd)
            }
            Text(
                "Overnight windows work too, e.g. 22:00 – 07:00.",
                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp
            )
        }

        SectionCard("PIN") {
            Text(
                if (Prefs.hasPin(context)) "PIN is set. It is needed to stop a Strict session early."
                else "No PIN yet. Strict mode needs one.",
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { showSetPin = true }) {
                Text(if (Prefs.hasPin(context)) "Change PIN" else "Set PIN")
            }
            message?.let {
                Spacer(Modifier.height(SmallGap))
                Text(it, color = Accent)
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
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { onChange((minutes - 30 + 1440) % 1440) }) { Text("−30m") }
            Spacer(Modifier.width(8.dp))
            Text(
                formatMinutes(minutes),
                color = Accent, fontWeight = FontWeight.Bold, fontSize = 17.sp
            )
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { onChange((minutes + 30) % 1440) }) { Text("+30m") }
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
    var steps by remember { mutableIntStateOf(-1) }
    var sensorAvailable by remember { mutableStateOf(true) }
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

    DisposableEffect(activityGranted) {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        sensorAvailable = sensor != null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val cumulative = event.values.firstOrNull()?.toLong() ?: return
                steps = Prefs.todaySteps(context, cumulative)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (sensor != null && activityGranted) {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        onDispose { sensorManager?.unregisterListener(listener) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        Text("Health", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)

        SectionCard("👀 Eye reminder — 20-20-20") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = eyeEnabled,
                    onCheckedChange = {
                        eyeEnabled = it
                        Prefs.setEyeEnabled(context, it)
                        if (it) Reminders.scheduleEye(context) else Reminders.cancelEye(context)
                    }
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Every 20 minutes, look 20 feet away for 20 seconds.",
                    color = Color.White, modifier = Modifier.weight(1f)
                )
            }
        }

        SectionCard("💧 Water reminder") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = waterEnabled,
                    onCheckedChange = {
                        waterEnabled = it
                        Prefs.setWaterEnabled(context, it)
                        if (it) Reminders.scheduleWater(context) else Reminders.cancelWater(context)
                    }
                )
                Spacer(Modifier.width(10.dp))
                Text("Remind me to drink water", color = Color.White)
            }
            Spacer(Modifier.height(8.dp))
            Text("Every", color = Color.White.copy(alpha = 0.8f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 45, 60, 90, 120).forEach { minutes ->
                    FilterChip(
                        selected = waterInterval == minutes,
                        onClick = {
                            waterInterval = minutes
                            Prefs.setWaterIntervalMinutes(context, minutes)
                            if (waterEnabled) Reminders.scheduleWater(context)
                        },
                        label = { Text("${minutes}m") }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Today: $waterCount / $waterGoal glasses",
                color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp
            )
            Spacer(Modifier.height(SmallGap))
            LinearProgressIndicator(
                progress = (waterCount.toFloat() / waterGoal).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
                color = Accent
            )
            Spacer(Modifier.height(InnerGap))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { waterCount = Prefs.addWater(context, 1) }) {
                    Text("+1 glass")
                }
                OutlinedButton(onClick = { waterCount = Prefs.addWater(context, -1) }) {
                    Text("Undo")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily goal: $waterGoal", color = Color.White, modifier = Modifier.weight(1f))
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

        SectionCard("👣 Step counter") {
            when {
                !sensorAvailable -> Text(
                    "This phone has no step-counter sensor, so steps cannot be counted.",
                    color = Color.White.copy(alpha = 0.85f)
                )
                !activityGranted -> {
                    Text(
                        "Step counting needs the Physical activity permission.",
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    }) { Text("Allow physical activity") }
                }
                steps < 0 -> Text("Reading sensor… walk a few steps.", color = Color.White)
                else -> {
                    Text(
                        "$steps steps today",
                        fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Accent
                    )
                    Spacer(Modifier.height(SmallGap))
                    LinearProgressIndicator(
                        progress = (steps.toFloat() / stepGoal).coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth(),
                        color = Accent
                    )
                    Text(
                        "Goal: $stepGoal steps" +
                            if (steps >= stepGoal) " — done, well done! 🎉" else "",
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Step goal: $stepGoal", color = Color.White, modifier = Modifier.weight(1f))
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

/** Download + verify + install flow shared by launch dialog and Setup. */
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

@Composable
private fun SetupScreen() {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000L)
            refreshTick++
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    refreshTick // re-read permission states every 2 seconds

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

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(SectionGap)
    ) {
        Text("Setup & permissions", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            "FocusGuard works offline; internet is used only to check GitHub for updates.",
            color = Color.White.copy(alpha = 0.7f)
        )

        PermissionCard(
            title = "1. Accessibility service (app blocker)",
            granted = accessibilityOn,
            explanation = "Required for blocking. It only detects which app comes to the front " +
                "so it can show the block screen. It cannot read your screen, messages or passwords " +
                "(window-content access is off in its configuration).",
            buttonText = "Open Accessibility settings"
        ) {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        PermissionCard(
            title = "2. Display over other apps",
            granted = overlayOn,
            explanation = "Helps the block screen appear reliably on some phones (especially MIUI/HyperOS).",
            buttonText = "Allow overlay"
        ) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }

        PermissionCard(
            title = "3. Notifications",
            granted = notificationsOn,
            explanation = "Needed for the eye and water reminders.",
            buttonText = "Allow notifications"
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        PermissionCard(
            title = "4. Physical activity (steps)",
            granted = activityOn,
            explanation = "Needed to read the step-counter sensor.",
            buttonText = "Allow physical activity"
        ) {
            activityLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
        }

        PermissionCard(
            title = "5. Battery — no restrictions",
            granted = batteryUnrestricted,
            explanation = "Stops the system from delaying reminders. On Xiaomi/Redmi (MIUI/HyperOS) " +
                "also set FocusGuard to Autostart ON and Battery saver → No restrictions in App info.",
            buttonText = "Request battery exemption"
        ) {
            context.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }

        UpdateCard()

        SectionCard("MIUI / HyperOS notes (Xiaomi, Redmi, POCO)") {
            Text(
                "• Settings → Apps → FocusGuard → Autostart: ON\n" +
                    "• Battery saver: No restrictions\n" +
                    "• Other permissions: Display pop-up windows while running in background: Allow\n" +
                    "• Lock FocusGuard in Recents so the system does not kill it.\n" +
                    "Without these, MIUI may stop the blocker or delay reminders.",
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    granted: Boolean,
    explanation: String,
    buttonText: String,
    onClick: () -> Unit
) {
    SectionCard(title) {
        Text(
            if (granted) "✅ On" else "❌ Off",
            color = if (granted) Accent else Color(0xFFF87171),
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(SmallGap))
        Text(explanation, color = Color.White.copy(alpha = 0.85f))
        if (!granted) {
            Spacer(Modifier.height(InnerGap))
            Button(onClick = onClick) { Text(buttonText) }
        }
    }
}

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
