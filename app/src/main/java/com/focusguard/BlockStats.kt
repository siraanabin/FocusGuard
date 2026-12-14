package com.focusguard
import androidx.compose.foundation.shape.CircleShape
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

@Composable
fun BlockScreen(onSchedules: (Mode?) -> Unit = {}) {
    val ctx = LocalContext.current
    Store.rev
    val profile = Store.profile()
    val shown = Store.apps(profile).toList()
    val blocked = Store.blocked(profile)
    val wl = Store.whitelist()
    var picker by remember { mutableStateOf<Int?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var addOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var delConfirm by remember { mutableStateOf(false) }
    var newCat by remember { mutableStateOf("") }
    val avg = remember { Usage.avgMinPerApp(ctx) }
    val col = modeColor(Mode.APP, profile)
    val locked = Store.isActive()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tx("Block Rules", 20, C.T1, FontWeight.Bold); Spacer(Modifier.weight(1f))
            Box {
                TextAction("⋮", C.T1) { if (!locked) menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = C.Elev) {
                    DropdownMenuItem(text = { Tx("Add category", 14, C.T1) }, onClick = { menuOpen = false; addOpen = true })
                    DropdownMenuItem(text = { Tx("Rename category", 14, C.T1) }, onClick = { menuOpen = false; renameText = profile; renameOpen = true })
                    DropdownMenuItem(text = { Tx("Delete category", 14, C.Danger) }, onClick = { menuOpen = false; if (Store.PROFILES.size > 1) delConfirm = true })
                }
            }
        }
        if (locked) Tx("Locked during session — changes unlock when it ends.", 12, C.Amber)
        // Categories: always two lines, 4 per line (max 8)
        val rows = Store.PROFILES.chunked(4)
        repeat(2) { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0..3) {
                    val p = rows.getOrNull(r)?.getOrNull(i)
                    if (p != null) Chip(p, p == profile, Modifier.weight(1f), modeColor(Mode.APP, p), height = 42.dp, textSize = 11) { if (!locked) Store.setProfile(p) }
                    else Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(16.dp)).border(1.dp, C.Hair, RoundedCornerShape(16.dp)))
                }
            }
        }
        // Blocked / Whitelist bars
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF0E1714))
            .border(1.dp, C.Hair, RoundedCornerShape(18.dp)).padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(0 to "Blocked (${blocked.size})", 1 to "Whitelist (${wl.size}/3)").forEach { (idx, label) ->
                val sel = tab == idx
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) col.copy(alpha = .24f) else Color.Transparent)
                    .clickable { tab = idx }, contentAlignment = Alignment.Center) {
                    Tx(label, 14, if (sel) col else C.T1, FontWeight.SemiBold, single = true)
                }
            }
        }
        FgCard {
            if (tab == 0) {
                if (shown.isEmpty()) Tx("No apps yet. Tap View All.", 14, C.Muted)
                shown.take(4).forEach { p ->
                    val on = p in blocked
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Padlock(on, if (on) col else C.Muted)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Tx(Perm.label(ctx, p), 15, C.T1, FontWeight.SemiBold, single = true)
                            avg[p]?.let { Tx("${Fmt.durShort(it)}/day", 12, C.T2) }
                        }
                        Switch(checked = on, enabled = !locked, onCheckedChange = { Store.setBlocked(profile, if (it) blocked + p else blocked - p) },
                            colors = SwitchDefaults.colors(checkedTrackColor = col, checkedThumbColor = C.OnMint))
                    }
                }
            } else {
                if (wl.isEmpty()) Tx("No whitelist apps. Tap View All.", 14, C.Muted)
                wl.take(4).forEach { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Padlock(false, C.Mint)
                        Spacer(Modifier.width(12.dp))
                        Tx(Perm.label(ctx, p), 15, C.T1, FontWeight.SemiBold, modifier = Modifier.weight(1f), single = true)
                        Switch(checked = true, enabled = !locked, onCheckedChange = { if (!it) Store.setWhitelist(wl - p) },
                            colors = SwitchDefaults.colors(checkedTrackColor = C.Mint, checkedThumbColor = C.OnMint))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0E1714)).border(1.dp, C.Hair, RoundedCornerShape(14.dp))
            .clickable { picker = tab }, contentAlignment = Alignment.Center) {
            Tx("View All  ›", 14, C.T1, FontWeight.SemiBold)
        }
        FgCard {
            Tx("SCHEDULE", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Full Lock", false, Modifier.weight(1f), C.Mint, height = 44.dp, textSize = 14) { onSchedules(Mode.FULL) }
                Chip("App Block", false, Modifier.weight(1f), C.Sky, height = 44.dp, textSize = 14) { onSchedules(Mode.APP) }
            }
        }
        FgCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Tx("Lock settings during session", 14, C.T1, FontWeight.SemiBold)
                    Tx(if (Store.pendingOff("protect") > 0) "Turning off in ${(Store.pendingOff("protect") - System.currentTimeMillis() + 3599999) / 3600000}h" else "Blocks Settings and installer while a session runs", 12, C.T2)
                }
                Switch(Store.protect(), { Store.setProtect(it) }, colors = SwitchDefaults.colors(checkedTrackColor = C.Mint, checkedThumbColor = C.OnMint))
            }
        }
    }
    if (addOpen) AlertDialog(
        onDismissRequest = { addOpen = false }, containerColor = C.Elev,
        title = { Tx("New category", 18, C.T1, FontWeight.Bold) },
        text = {
            Column {
                FgField(newCat, { newCat = it.take(20) }, "Category name (max 8)")
                if (Store.PROFILES.size >= 8) Tx("Maximum 8 categories.", 12, C.Amber)
            }
        },
        confirmButton = {
            TextAction("Add", C.Mint) {
                if (Store.addProfile(newCat)) { Store.setProfile(newCat.trim()); newCat = ""; addOpen = false }
            }
        },
        dismissButton = { TextAction("Cancel", C.T2) { addOpen = false } }
    )
    if (renameOpen) AlertDialog(
        onDismissRequest = { renameOpen = false }, containerColor = C.Elev,
        title = { Tx("Rename category", 18, C.T1, FontWeight.Bold) },
        text = { FgField(renameText, { renameText = it.take(20) }, "Category name") },
        confirmButton = { TextAction("Rename", C.Mint) { if (Store.renameProfile(profile, renameText)) renameOpen = false } },
        dismissButton = { TextAction("Cancel", C.T2) { renameOpen = false } }
    )
    if (delConfirm) AlertDialog(
        onDismissRequest = { delConfirm = false }, containerColor = C.Elev,
        title = { Tx("Delete \"$profile\"?", 18, C.T1, FontWeight.Bold) },
        text = { Tx("Its blocked and whitelist lists will be removed.", 14, C.T2) },
        confirmButton = { TextAction("Delete", C.Danger) { Store.removeProfile(profile); delConfirm = false } },
        dismissButton = { TextAction("Cancel", C.T2) { delConfirm = false } }
    )
    picker?.let { AppPicker(it, profile, locked) { picker = null } }
}

@Composable
fun AppPicker(startTab: Int, profile: String, locked: Boolean = false, onClose: () -> Unit) {
    val ctx = LocalContext.current
    Store.rev
    var tab by remember { mutableIntStateOf(startTab) }
    var query by remember { mutableStateOf("") }
    var all by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        all = withContext(Dispatchers.Default) {
            val pm = ctx.packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(i, 0).map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .filter { it.first != ctx.packageName }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        }
    }
    val apps = Store.apps(profile); val blocked = Store.blocked(profile); val wl = Store.whitelist()
    val list = all.filter { it.second.contains(query, true) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(C.Canvas).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tx("Apps", 20, C.T1, FontWeight.Bold); Spacer(Modifier.weight(1f)); TextAction("Done") { onClose() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Blocked (${blocked.size})", tab == 0, Modifier.weight(1f)) { tab = 0 }
                Chip("Whitelist (${wl.size}/3)", tab == 1, Modifier.weight(1f)) { tab = 1 }
            }
            Spacer(Modifier.height(8.dp))
            FgField(query, { query = it }, "Search apps...")
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f)) {
                items(list, key = { it.first }) { (pkg, label) ->
                    val checked = if (tab == 0) pkg in blocked else pkg in wl
                    val wlFull = tab == 1 && !checked && wl.size >= 3
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = !locked && !wlFull) {
                        if (tab == 0) {
                            if (checked) { Store.setBlocked(profile, blocked - pkg) }
                            else { Store.setApps(profile, apps + pkg); Store.setBlocked(profile, blocked + pkg) }
                        } else Store.setWhitelist(if (checked) wl - pkg else wl + pkg)
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Tx(label, 15, if (wlFull) C.Muted else C.T1, modifier = Modifier.weight(1f))
                        Checkbox(checked, null, colors = CheckboxDefaults.colors(checkedColor = C.Mint, checkmarkColor = C.OnMint))
                    }
                }
            }
        }
    }
}

@Composable
fun StatsScreen() {
    val ctx = LocalContext.current
    Store.rev
    var pickups by remember { mutableIntStateOf(-1) }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { Usage.capture(ctx); pickups = if (Usage.granted(ctx)) Usage.pickups(ctx, java.time.LocalDate.now()) else -1 } }
    val todayMap = remember { Usage.todayMinPerApp(ctx) }
    val top = todayMap.filterKeys { it != ctx.packageName }.maxByOrNull { it.value }?.let { "${Perm.label(ctx, it.key)} (${Fmt.durShort(it.value)} today)" } ?: "–"
    val rc = remember(Store.rev) { Usage.reclaimed() }
    val by = Store.minutesByDay()
    val today = java.time.LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val mins = days.map { by[it] ?: 0 }
    var sel by remember { mutableIntStateOf(6) }
    val week = mins.sum()
    val monthTotal = by.filterKeys { it.month == today.month && it.year == today.year }.values.sum()
    var started by remember { mutableStateOf(false) }
    var monthOff by remember { mutableIntStateOf(0) }
    val shownMonth = today.plusMonths(monthOff.toLong())
    LaunchedEffect(Unit) { started = true }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tx("Focus Stats", 20, C.T1, FontWeight.Bold); Spacer(Modifier.weight(1f))
            Tx("Last 7 days", 12, C.T2, FontWeight.SemiBold)
        }
        FgCard {
            Tx("TIME RECLAIMED", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            if (!Usage.granted(ctx)) {
                Tx("Allow Usage Access to see screen time, pickups and reclaimed time.", 13, C.T2)
                TextAction("Open Usage Access settings") { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            } else if (rc == null) {
                Tx("Collecting your baseline…", 16, C.T1, FontWeight.SemiBold)
                Tx("Comes after a couple of days of use.", 12, C.Muted)
            } else {
                Tx(Fmt.dur(rc.minutes.toInt()), 28, C.T1, FontWeight.Bold, mono = true)
                Tx("−${rc.pct}% screen time vs baseline (${Fmt.durShort(rc.baseMin)}/day → ${Fmt.durShort(rc.curMin)}/day)", 13, C.Mint)
            }
        }
        FgCard {
            Tx("LOCKED THIS WEEK", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
            Tx(Fmt.dur(week), 28, C.T1, FontWeight.Bold, mono = true)
            Tx("Streak: ${Store.streak()} days", 13, C.Mint)
        }
        FgCard {
            Row { Tx("Daily focus", 14, C.T1, FontWeight.SemiBold); Spacer(Modifier.weight(1f))
                Tx("${days[sel].dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${days[sel].dayOfMonth} · ${Fmt.durShort(mins[sel])}", 12, C.Mint, mono = true) }
            Spacer(Modifier.height(10.dp))
            val maxM = maxOf(60, mins.max())
            Row(Modifier.fillMaxWidth().height(84.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { i, d ->
                    val f by animateFloatAsState(if (started) mins[i] / maxM.toFloat() else 0f, tween(500 + i * 40), label = "bar")
                    Column(Modifier.weight(1f).fillMaxHeight().clickable { sel = i }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(f.coerceIn(0.02f, 1f) * 0.82f).clip(RoundedCornerShape(6.dp)).background(if (i == sel) C.Mint else C.BarOff))
                        Spacer(Modifier.height(4.dp))
                        Tx(d.dayOfWeek.name.take(1), 12, C.Muted)
                    }
                }
            }
        }
        FgCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextAction("‹") { monthOff-- }
                Spacer(Modifier.weight(1f))
                Tx("${shownMonth.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${shownMonth.year}", 14, C.T1, FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                if (monthOff < 0) TextAction("›") { monthOff++ } else Tx("›", 14, C.Muted)
            }
            Spacer(Modifier.height(6.dp))
            val first = shownMonth.withDayOfMonth(1); val len = shownMonth.lengthOfMonth()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (day in 1..len) {
                    val dt = first.withDayOfMonth(day); val done = (by[dt] ?: 0) > 0
                    val isToday = dt == today
                    Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(6.dp))
                        .background(if (done) C.Mint else C.BarOff)
                        .border(if (isToday) 1.dp else 0.dp, if (isToday) C.Mint else Color.Transparent, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center) {
                        Tx("$day", 8, if (done) C.OnMint else C.Muted, mono = true)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FgCard(Modifier.weight(1f)) { Tx("Pickups today", 12, C.Muted); Tx(if (pickups >= 0) "$pickups" else "–", 18, C.T1, FontWeight.Bold, mono = true) }
            FgCard(Modifier.weight(1f)) { Tx("Top distraction", 12, C.Muted); Tx(top, 14, C.T1, FontWeight.Bold) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FgCard(Modifier.weight(1f)) { Tx("This month", 12, C.Muted); Tx(Fmt.dur(monthTotal), 18, C.T1, FontWeight.Bold, mono = true) }
            FgCard(Modifier.weight(1f)) { Tx("Daily average (7d)", 12, C.Muted); Tx(Fmt.dur(week / 7), 18, C.T1, FontWeight.Bold, mono = true) }
        }
    }
}
