package com.focusguard
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.foundation.lazy.LazyRow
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
fun HomeScreen(onSchedules: () -> Unit) {
    val ctx = LocalContext.current
    Store.rev
    val now by rememberNow(1000)
    var total by rememberSaveable { mutableIntStateOf(90) }
    var modeIdx by rememberSaveable { mutableIntStateOf(0) }
    var note by rememberSaveable { mutableStateOf("") }
    var noteOpen by rememberSaveable { mutableStateOf(false) }
    val mode = Mode.entries[modeIdx]
    val profile = Store.profile()
    val col = modeColor(mode, profile)
    val h = total / 60; val m = total % 60
    fun setTotal(v: Int) { total = v.coerceIn(1, 1320) }
    val running = Store.isActive() && Store.mode() == Mode.APP
    val noApps = mode == Mode.APP && Store.blocked(profile).isEmpty()
    val a11y = Perm.accessibilityOn(ctx)
    val canStart = a11y && !noApps && (!Store.isActive() || (running && mode == Mode.FULL))

    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tx("FocusGuard", 20, C.T1, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            val miss = Perm.missing(ctx)
            if (miss > 0) {
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(C.Amber.copy(alpha = .14f)).border(1.dp, C.Amber.copy(.5f), RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Tx("$miss action needed", 12, C.Amber, FontWeight.SemiBold)
                }
                Spacer(Modifier.width(6.dp))
            }
            Box(Modifier.clip(RoundedCornerShape(20.dp)).background(C.Mint.copy(alpha = .12f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Tx("${Store.streak()}d streak", 12, C.Mint, FontWeight.SemiBold)
            }
        }

        FgCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Tx(if (running) "${Store.sessionProfile()} · ON ${Fmt.timer(Store.remainingMs())}" else "App Block: $profile · OFF",
                        13, if (running) C.Mint else C.T1, FontWeight.SemiBold, single = true)
                    Tx(if (running) "Unlocks ${Fmt.clock(Store.endWall())} · Exit: ${Store.exitsLeft()}" else "Emergency exit: ${Store.exitsLeft()}", 12, C.Amber, single = true)
                    val nx = ScheduleEngine.next(Store.schedules())
                    Tx(if (nx == null) "Schedule: none" else "Schedule: ${nx.first.name} · ${Fmt.clock(nx.second)}", 12, C.T2, single = true)
                }
                if (running) {
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("+15m", false, Modifier.width(118.dp), col, height = 36.dp, textSize = 13) { Store.extendBy(15, 1320) }
                        SafetyZone(allowUndo = true, compact = true)
                    }
                }
            }
        }
        run {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF0E1714))
                .border(1.dp, C.Hair, RoundedCornerShape(22.dp)).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Full Lock", 1 to "App Block").forEach { (idx, label) ->
                    val sel = modeIdx == idx
                    val segCol = if (idx == 0) C.Mint else modeColor(Mode.APP, profile)
                    Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(17.dp))
                        .background(if (sel) segCol.copy(alpha = .24f) else Color.Transparent)
                        .clickable { modeIdx = idx }, contentAlignment = Alignment.Center) {
                        Tx(label, 17, if (sel) segCol else C.T1, FontWeight.SemiBold)
                    }
                }
            }

            FgCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        WheelPicker((0..22).map { it.toString() }, h, { setTotal(it * 60 + m) }, rows = 3, rowH = 50.dp, textSize = 38, accent = col)
                        Tx("hours", 14, C.Muted)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        WheelPicker((0..59).map { "%02d".format(it) }, m, { setTotal(h * 60 + it) }, rows = 3, rowH = 50.dp, textSize = 38, accent = col)
                        Tx("minutes", 14, C.Muted)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RepeatChip("−", Modifier.width(58.dp), col) { setTotal(total - 1) }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Tx("Unlocks at ", 16, C.T1)
                        Tx(Fmt.clock(now + total * 60000L), 16, col, FontWeight.Bold)
                    }
                    RepeatChip("+", Modifier.width(58.dp), col) { setTotal(total + 1) }
                }
            }


            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15 to "15m", 30 to "30m", 60 to "1h", 120 to "2h", 240 to "4h").forEach { (v, t) ->
                    Chip(t, total == v, Modifier.weight(1f), col, height = 48.dp, textSize = 15) { setTotal(v) }
                }
            }

            val allowedMin = (1320 - Store.lockedLast24h()).coerceAtLeast(0)
            PrimaryButton(if (mode == Mode.FULL) "Start Full Lock" else "Start App Block", col, canStart && allowedMin > 0) {
                val dur = minOf(total, allowedMin)
                Store.setLastTotal(dur)
                if (running && mode == Mode.FULL) Store.endSession(completed = false)
                Store.startSession(dur, mode, profile, note)
                Perm.startService(ctx)
                if (mode == Mode.FULL) ctx.startActivity(Intent(ctx, LockActivity::class.java))
            }
            run {
                val cats = Store.PROFILES
                val selIdx = cats.indexOf(profile).coerceAtLeast(0)
                val centerOff = with(LocalDensity.current) { ((358 - 138) / 2).dp.roundToPx() }
                val catState = rememberLazyListState(initialFirstVisibleItemIndex = cats.size * 500 + selIdx, initialFirstVisibleItemScrollOffset = -centerOff)
                LaunchedEffect(profile, cats.size) {
                    val info = catState.layoutInfo
                    if (info.totalItemsCount > 0) {
                        val center = catState.firstVisibleItemIndex + 1
                        val base = center - (center % cats.size) + selIdx
                        val target = listOf(base - cats.size, base, base + cats.size).minByOrNull { kotlin.math.abs(it - center) } ?: base
                        val off = -((info.viewportSize.width - with(LocalDensity.current) { 138.dp.roundToPx() }) / 2)
                        catState.animateScrollToItem(target, off)
                    }
                }
                LazyRow(state = catState, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    items(cats.size * 1000) { i ->
                        val p = cats[i % cats.size]
                        Box(Modifier.width(138.dp).height(44.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (p == profile) col.copy(alpha = .22f) else Color(0xFF0E1714))
                            .border(1.dp, if (p == profile) col.copy(alpha = .7f) else C.Hair, RoundedCornerShape(16.dp))
                            .clickable { Store.setProfile(p) }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Tx(p, 15, if (p == profile) col else C.T1, FontWeight.SemiBold, single = true)
                        }
                    }
                }
            }
            if (allowedMin <= 0) Tx("2h free time must stay in every 24h — no more lock today.", 12, C.Amber)
            else if (total > allowedMin) Tx("Only ${Fmt.durShort(allowedMin)} left — 2h must stay free in 24h.", 12, C.Amber)
            if (!a11y) Tx("Enable the Accessibility service in Settings to start.", 12, C.Amber)
            else if (noApps) Tx("Pick at least one app to block in the Block tab.", 12, C.Amber)
        }

    }
}
