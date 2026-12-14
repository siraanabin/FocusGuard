package com.focusguard
import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlin.math.abs
import androidx.compose.foundation.shape.CircleShape

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this); Store.initDefaults(this)
        handleQuick(intent)
        setContent { FocusTheme { AppRoot() } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleQuick(intent) }

    private fun handleQuick(i: Intent?) {
        if (i?.getBooleanExtra("quick", false) == true) {
            i.removeExtra("quick")
            if (!Store.isActive() && Perm.accessibilityOn(this)) {
                Store.startSession(Store.lastTotal(), Mode.FULL, Store.profile(), "")
                Perm.startService(this)
                startActivity(Intent(this, LockActivity::class.java))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Store.touch()
        if (Store.isActive()) {
            Perm.startService(this)
            if (Store.mode() == Mode.FULL) startActivity(Intent(this, LockActivity::class.java))
        }
    }
}

@Composable
fun AppRoot() {
    Store.rev
    val ctx = LocalContext.current
    var upd by remember { mutableStateOf<Updater.UpdateInfo?>(null) }
    var updPct by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { upd = try { Updater.check(ctx) } catch (e: Exception) { null } }
    upd?.let { info ->
        AlertDialog(
            onDismissRequest = { if (updPct < 0) upd = null },
            title = { Text("Update available") },
            text = { Text(if (updPct >= 0) "Downloading… $updPct%" else "FocusGuard v${info.version} is ready.") },
            confirmButton = {
                TextButton(enabled = updPct < 0, onClick = {
                    if (!Updater.canInstall(ctx)) Updater.openInstallPermissionSettings(ctx)
                    else scope.launch {
                        updPct = 0
                        try {
                            val apk = Updater.download(ctx, info) { updPct = it }
                            Updater.openInstaller(ctx, apk)
                        } catch (e: Exception) { updPct = -1 }
                    }
                }) { Text("Update") }
            },
            dismissButton = { TextButton(enabled = updPct < 0, onClick = { upd = null }) { Text("Later") } }
        )
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSched by rememberSaveable { mutableStateOf(false) }
    var schedMode by rememberSaveable { mutableIntStateOf(-1) }
    var onboard by remember { mutableStateOf(!Store.onboarded()) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Store.touch() }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) }
    if (onboard) { Onboarding { Store.setOnboarded(); onboard = false }; return }

    var lastBack by remember { mutableLongStateOf(0L) }
    BackHandler {
        when {
            showSched -> showSched = false
            tab != 0 -> tab = 0
            System.currentTimeMillis() - lastBack < 2000 -> (ctx as? ComponentActivity)?.finish()
            else -> {
                lastBack = System.currentTimeMillis()
                Toast.makeText(ctx, "Press back again to exit", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(C.Canvas)) {
        Box(Modifier.weight(1f)) {
            if (showSched) SchedulesScreen({ showSched = false }, if (schedMode >= 0) Mode.entries[schedMode] else null)
            else when (tab) {
                0 -> HomeScreen { schedMode = -1; showSched = true }
                1 -> BlockScreen { m -> schedMode = m?.ordinal ?: -1; showSched = true }
                2 -> StatsScreen()
                else -> SettingsScreen { schedMode = -1; showSched = true }
            }
        }
        Row(Modifier.fillMaxWidth().background(C.Card).border(1.dp, C.Hair)) {
            listOf("Home", "Block", "Stats", "Settings").forEachIndexed { i, t ->
                val on = tab == i && !showSched
                Column(
                    Modifier.weight(1f).height(62.dp).clickable { tab = i; showSched = false },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) C.Mint.copy(alpha = .18f) else Color.Transparent).padding(horizontal = 18.dp, vertical = 4.dp)) {
                    when (i) {
                        0 -> Icon(Icons.Filled.Home, t, tint = if (on) C.Mint else C.Muted, modifier = Modifier.size(20.dp))
                        1 -> Icon(Icons.Filled.Lock, t, tint = if (on) C.Mint else C.Muted, modifier = Modifier.size(20.dp))
                        2 -> Icon(Icons.Filled.DateRange, t, tint = if (on) C.Mint else C.Muted, modifier = Modifier.size(20.dp))
                        else -> Icon(Icons.Filled.Settings, t, tint = if (on) C.Mint else C.Muted, modifier = Modifier.size(20.dp))
                    }
                    }
                    Tx(t, 11, if (on) C.Mint else C.Muted, FontWeight.SemiBold)
                }
            }
        }
    }

    val sum = Store.summary()
    if (sum != null) AlertDialog(
        onDismissRequest = { Store.clearSummary() }, containerColor = C.Elev,
        title = { Tx(if (sum.second) "Session complete" else "Session ended", 20, C.T1, FontWeight.Bold) },
        text = {
            Column {
                Tx("Focused for ${Fmt.durShort(sum.first)}", 16, C.Mint, FontWeight.SemiBold)
                if (sum.third) Tx("An emergency exit or override was used.", 13, C.Amber)
                Tx("Streak: ${Store.streak()} days", 13, C.T2)
            }
        },
        confirmButton = { TextAction("Done") { Store.clearSummary() } }
    )
}
