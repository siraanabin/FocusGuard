package com.focusguard
import android.widget.Toast
import android.app.admin.DevicePolicyManager
import android.Manifest
import android.content.*
import android.net.Uri
import android.os.*
import android.provider.Settings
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

@Composable
private fun PermRow(title: String, ok: Boolean, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Tx(title, 14, C.T1, FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (ok) Box(Modifier.clip(RoundedCornerShape(20.dp)).background(C.Mint.copy(alpha = .14f)).padding(horizontal = 12.dp, vertical = 6.dp)) { Tx("Granted", 12, C.Mint, FontWeight.SemiBold) }
        else Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Box(Modifier.clip(RoundedCornerShape(20.dp)).background(C.Amber.copy(alpha = .14f)).padding(horizontal = 12.dp, vertical = 6.dp)) { Tx(action, 12, C.Amber, FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Tx(title, 14, C.T1, FontWeight.SemiBold)
            if (sub != null) Tx(sub, 12, C.T2)
        }
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.Mint, checkedThumbColor = C.OnMint))
    }
}

@Composable
fun SettingsScreen(onSchedules: () -> Unit) {
    val ctx = LocalContext.current
    Store.rev
    var disclosure by remember { mutableStateOf(false) }
    val miss = Perm.missing(ctx)
    fun open(i: Intent) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    fun hoursLeft(key: String) = (Store.pendingOff(key) - System.currentTimeMillis() + 3599999) / 3600000
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tx("Settings", 20, C.T1, FontWeight.Bold); Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(20.dp)).background((if (miss > 0) C.Amber else C.Mint).copy(alpha = .14f)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Tx(if (miss > 0) "$miss action needed" else "All set", 12, if (miss > 0) C.Amber else C.Mint, FontWeight.SemiBold)
            }
        }
        FgCard {
            Tx("PERMISSION HEALTH", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            PermRow("Accessibility Service", Perm.accessibilityOn(ctx), "Allow") { disclosure = true }
            PermRow("Usage Access", Perm.usageOn(ctx), "Allow") { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            PermRow("Notifications", Perm.notifOn(ctx), "Allow") { open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
            PermRow("Exact alarms", Perm.exactOn(ctx), "Allow") { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))) }
            PermRow("Battery & OEM autostart", Perm.batteryOn(ctx), "Allow") { open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
            if (Store.dnd()) PermRow("Do Not Disturb access", Perm.dndOn(ctx), "Allow") { open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
            if (Store.guard()) PermRow("Device admin", Perm.adminOn(ctx), "Allow") {
                open(Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(ctx, FocusAdmin::class.java))
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Prevents FocusGuard from being uninstalled during locks."))
            }
            Tx("Xiaomi, Oppo, Realme, Infinix, Tecno: also enable Autostart for FocusGuard in the phone's own settings.", 12, C.Muted)
        }
        FgCard {
            Tx("APP UPDATE", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            var updMsg by remember { mutableStateOf("Version " + Updater.currentVersion(ctx)) }
            var updInfo by remember { mutableStateOf<Updater.UpdateInfo?>(null) }
            var updPct by remember { mutableIntStateOf(-1) }
            val scope = rememberCoroutineScope()
            Tx(updMsg, 13, C.T2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Check for update", false) {
                    updMsg = "Checking…"
                    scope.launch {
                        try {
                            val info = Updater.check(ctx)
                            updInfo = info
                            updMsg = if (info != null) "v${info.version} available" else "Up to date"
                        } catch (e: Exception) { updMsg = "Check failed: ${e.message}" }
                    }
                }
                updInfo?.let { info ->
                    Chip(if (updPct >= 0) "Downloading $updPct%" else "Update now", true) {
                        if (!Updater.canInstall(ctx)) Updater.openInstallPermissionSettings(ctx)
                        else scope.launch {
                            updPct = 0
                            try {
                                val apk = Updater.download(ctx, info) { updPct = it }
                                Updater.openInstaller(ctx, apk)
                            } catch (e: Exception) { updPct = -1; updMsg = "Download failed: ${e.message}" }
                        }
                    }
                }
            }
        }
        FgCard {
            Tx("BACKUP", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            Tx("Categories, schedules, stats and settings in one file. Keep it in Drive or anywhere safe.", 12, C.T2)
            var bkMsg by remember { mutableStateOf<String?>(null) }
            val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
                if (uri != null) bkMsg = try {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(Store.backupJson().toByteArray()) }
                    "Backup saved"
                } catch (e: Exception) { "Export failed: ${e.message}" }
            }
            val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) bkMsg = try {
                    if (Store.isActive()) "Stop the running lock first"
                    else {
                        val text = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText() ?: ""
                        if (Store.restoreJson(text)) { Eye.apply(ctx); "Backup restored" } else "Not a FocusGuard backup file"
                    }
                } catch (e: Exception) { "Import failed: ${e.message}" }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Export backup", true) { exportLauncher.launch("focusguard-backup.json") }
                Chip("Import backup", false) { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
            }
            bkMsg?.let { Tx(it, 12, C.Mint) }
        }
        FgCard {
            Tx("LOCK BEHAVIOR", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            SwitchRow("Do Not Disturb during lock", null, Store.dnd()) { Store.setDnd(it) }
            SwitchRow("Prevent uninstall during lock", if (Store.pendingOff("guard") > 0) "Turning off in ${hoursLeft("guard")}h" else "Device admin. Turning off takes 24h.", Store.guard()) { on ->
                if (!on && Store.isActive()) Toast.makeText(ctx, "Not allowed during a session", Toast.LENGTH_SHORT).show()
                else {
                    Store.setGuard(on)
                    if (on && !Perm.adminOn(ctx)) open(Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(ctx, FocusAdmin::class.java))
                        .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Prevents FocusGuard from being uninstalled during locks."))
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onSchedules() }, verticalAlignment = Alignment.CenterVertically) {
                Tx("Schedules (${Store.schedules().size})", 14, C.T1, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Tx("›", 22, C.Muted)
            }
        }
        FgCard {
            Tx("WELLNESS & LANGUAGE", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            SwitchRow("20-20-20 Eye reminder", "Every 20 minutes: look 20 ft away for 20 seconds", Store.eye()) { Store.setEye(it); Eye.apply(ctx) }
            Spacer(Modifier.height(6.dp))
            Tx("Language", 12, C.Muted)
            Segmented(listOf("English", "বাংলা"), if (Store.lang() == "en") 0 else 1, listOf(C.Mint, C.Mint),
                height = 52.dp, textSize = 14) { Store.setLang(if (it == 0) "en" else "bn") }
        }
        FgCard {
            Tx("The screen turns off with your normal phone timeout. FocusGuard is a commitment device: ADB and Android Safe Mode cannot be fully blocked without root.", 12, C.Muted)
        }
    }
    if (disclosure) AlertDialog(
        onDismissRequest = { disclosure = false }, containerColor = C.Elev,
        title = { Tx("Accessibility access", 18, C.T1, FontWeight.Bold) },
        text = { Tx("FocusGuard uses the Accessibility service only to detect which app is in the foreground, on this device, so it can block apps during a focus session. It does not read screen content, and no data leaves your phone.", 14, C.T2) },
        confirmButton = { TextAction("Agree & open settings") { disclosure = false; open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } },
        dismissButton = { TextAction("Cancel", C.Muted) { disclosure = false } }
    )
}

@Composable
fun SchedulesScreen(onBack: () -> Unit, filter: Mode? = null) {
    val ctx = LocalContext.current
    Store.rev
    val list = Store.schedules()
    val shownList = if (filter == null) list else list.filter { it.mode == filter }
    var editing by remember { mutableStateOf<Schedule?>(null) }
    fun save(l: List<Schedule>) { Store.saveSchedules(l); ScheduleEngine.reschedule(ctx) }
    fun locked(): Boolean { if (Store.isActive()) { Toast.makeText(ctx, "Schedules are locked during a session", Toast.LENGTH_SHORT).show(); return true }; return false }
    fun applyEdit(old: Schedule, new: Schedule): Boolean {
        val others = list.filter { it.id != old.id }
        if (new.enabled && !Rules.valid(others + new)) { Toast.makeText(ctx, Rules.errorText(others + new), Toast.LENGTH_LONG).show(); return false }
        save(list.map { if (it.id == old.id) new.copy(pend = null) else it })
        return true
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("‹ Back", C.T2) { onBack() }; Tx(if (filter == Mode.FULL) "Full Lock Schedules" else if (filter == Mode.APP) "App Block Schedules" else "Schedules", 20, C.T1, FontWeight.Bold)
        }
        if (shownList.isEmpty()) {
            FgCard {
                Tx("No schedules yet", 15, C.T1, FontWeight.SemiBold)
                Tx("Rule: in any 24 hours, at least 2 hours stay unlocked.", 12, C.Muted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Sleep", false) { editing = Schedule("", "Sleep", 22 * 60 + 30, 120, setOf(1, 2, 3, 4, 5, 6, 7), Mode.FULL, "Sleep Mode", "", true) }
                    Chip("Work", false) { editing = Schedule("", "Work", 9 * 60, 240, setOf(1, 2, 3, 4, 5), Mode.APP, "Deep Work", "", true) }
                    Chip("Study", false) { editing = Schedule("", "Study", 18 * 60, 120, setOf(1, 2, 3, 4, 5), Mode.APP, "Deep Work", "", true) }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shownList, key = { it.id }) { s ->
                FgCard(Modifier.clickable { if (!locked()) editing = s }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Tx(s.name, 15, C.T1, FontWeight.Bold)
                            Tx("${Fmt.minOfDay(s.startMin)} – ${Fmt.minOfDay((s.startMin + s.durMin) % 1440)} · ${Fmt.dur(s.durMin)} · ${if (s.mode == Mode.FULL) "Full" else s.profile}", 12, C.T2)
                            Tx((1..7).joinToString(" ") { if (it in s.days) Fmt.DAY_LETTERS[it - 1] else "·" }, 12, C.Mint, mono = true)
                        }
                        Switch(s.enabled, { on -> if (!locked()) applyEdit(s, s.copy(enabled = on)) },
                            colors = SwitchDefaults.colors(checkedTrackColor = C.Mint, checkedThumbColor = C.OnMint))
                    }
                    s.pend?.let { p ->
                        Tx("Change in ${(p.at - System.currentTimeMillis() + 3599999) / 3600000}h", 12, C.Amber)
                    }
                    Row {
                        TextAction("Duplicate", C.T2) { if (!locked()) { val c = s.copy(id = java.util.UUID.randomUUID().toString(), name = s.name + " copy", enabled = false, pend = null); save(list + c) } }
                        if (s.pend != null) TextAction("Cancel change", C.Mint) { save(list.map { if (it.id == s.id) s.copy(pend = null) else it }) }
                        TextAction("Delete", C.Danger) {
                            if (!locked()) save(list.filter { it.id != s.id })
                        }
                    }
                }
            }
        }
        PrimaryButton("+ Add schedule", C.Mint) {
            if (!locked()) editing = Schedule("", "New schedule", 22 * 60, 60, setOf(1, 2, 3, 4, 5), filter ?: Mode.FULL, "Deep Work", "", true)
        }
    }
    editing?.let { e ->
        ScheduleEditor(e, list, onDismiss = { editing = null }) { s ->
            val old = list.find { it.id == s.id }
            if (old == null) save(list + s.copy(id = java.util.UUID.randomUUID().toString())) else applyEdit(old, s)
            editing = null
        }
    }
}

@Composable
fun ScheduleEditor(initial: Schedule, all: List<Schedule>, onDismiss: () -> Unit, onSave: (Schedule) -> Unit) {
    var s by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var fix by remember { mutableStateOf<Schedule?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(C.Canvas).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Tx(if (initial.id.isEmpty()) "New schedule" else "Edit schedule", 20, C.T1, FontWeight.Bold)
            FgField(s.name, { s = s.copy(name = it.take(24)) }, "Name")
            Segmented(listOf("Full Lock", "App Block"), if (s.mode == Mode.FULL) 0 else 1, listOf(C.Mint, C.Sky),
                height = 52.dp, textSize = 14) { s = s.copy(mode = if (it == 0) Mode.FULL else Mode.APP) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Store.profiles().forEach { p -> Chip(p, p == s.profile, Modifier.width(118.dp), C.Sky) { s = s.copy(profile = p) } }
            }
            FgCard {
                Tx("START TIME", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
                TimeWheel(s.startMin, C.Mint) { s = s.copy(startMin = it) }
            }
            FgCard {
                Tx("END TIME", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
                val endMin = (s.startMin + s.durMin) % 1440
                TimeWheel(endMin, C.Mint) { newEnd ->
                    var d = newEnd - s.startMin; if (d <= 0) d += 1440
                    s = s.copy(durMin = d.coerceIn(1, 1320))
                }
                Tx("Duration ${Fmt.dur(s.durMin)} · Ends ${Fmt.minOfDay(endMin)}", 14, C.Mint, FontWeight.SemiBold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (1..7).forEach { d -> Chip(Fmt.DAY_LETTERS[d - 1], d in s.days, Modifier.weight(1f)) { s = s.copy(days = if (d in s.days) s.days - d else s.days + d) } }
            }
            FgField(s.note, { s = s.copy(note = it.take(60)) }, "Reason (optional)")
            error?.let {
                Tx(it, 13, C.Amber)
                fix?.let { f -> TextAction("Auto-fix: shorten to ${Fmt.durShort(f.durMin)}", C.Mint) { s = f; error = null; fix = null } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Chip("Cancel", false, Modifier.fillMaxWidth(), C.Muted) { onDismiss() } }
                Box(Modifier.weight(1f)) {
                    PrimaryButton("Save", C.Mint, s.days.isNotEmpty()) {
                        val others = all.filter { it.id != s.id }
                        if (Rules.valid(others + s)) onSave(s)
                        else { error = Rules.errorText(others + s); fix = Rules.autoFix(others, s) }
                    }
                }
            }
        }
    }
}

@Composable
fun Onboarding(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    fun open(i: Intent) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    Column(Modifier.fillMaxSize().background(C.Canvas).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Tx("STEP ${step + 1} OF 3", 12, C.Mint, FontWeight.Bold, spacing = 1.5f)
        when (step) {
            0 -> {
                Tx("How FocusGuard works", 26, C.T1, FontWeight.Bold)
                Tx("Full Lock blocks your whole phone except a short whitelist. App Block blocks only the apps in your profile.", 15, C.T2)
                Tx("There is no PIN exit on purpose. If you really must stop, use the weekly Emergency Exit, or the slow Override.", 15, C.T2)
                Tx("Honest limit: ADB and Android Safe Mode cannot be fully blocked on a non-rooted phone. FocusGuard adds friction; it is not a security wall.", 13, C.Amber)
            }
            1 -> {
                Tx("Permissions", 26, C.T1, FontWeight.Bold)
                Tx("The Accessibility service is used only to see which app is in the foreground, on this device. It does not read your screen, and nothing leaves your phone.", 15, C.T2)
                PrimaryButton("Allow Accessibility", C.Mint) { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                Chip("Allow battery exemption", false, Modifier.fillMaxWidth()) { open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                Tx("Xiaomi, Oppo, Realme, Infinix, Tecno: also turn on Autostart for FocusGuard.", 12, C.Muted)
            }
            else -> {
                Tx("Safety check", 26, C.T1, FontWeight.Bold)
                Tx("Whitelist during lock: " + Store.whitelist().joinToString(", ") { Perm.label(ctx, it) }.ifBlank { "none yet (set in Block tab)" }, 15, C.T2)
                Tx("Emergency calling (${Perm.emergencyNumber()}) is always available on the lock screen.", 15, C.T2)
            }
        }
        Spacer(Modifier.weight(1f, fill = false))
        PrimaryButton(if (step == 2) "Start using FocusGuard" else "Next", C.Mint) { if (step == 2) onDone() else step++ }
    }
}
