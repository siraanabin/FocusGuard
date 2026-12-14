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

object NoToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden
    override fun hide() {}
    override fun showMenu(rect: Rect, onCopyRequested: (() -> Unit)?, onPasteRequested: (() -> Unit)?, onCutRequested: (() -> Unit)?, onSelectAllRequested: (() -> Unit)?) {}
}

@Composable
fun SafetyZone(allowUndo: Boolean, compact: Boolean = false) {
    Store.rev
    val now by rememberNow(200)
    val exits = Store.exitsLeft()
    var confirm by remember { mutableStateOf(false) }
    val undoLeftMs = Store.undoUntil() - now
    when {
        allowUndo && undoLeftMs > 0 && compact -> {
            val shape = RoundedCornerShape(14.dp)
            Box(Modifier.width(118.dp).height(44.dp).clip(shape).border(1.dp, C.Mint, shape).clickable { Store.undo() }, contentAlignment = Alignment.Center) {
                Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth((undoLeftMs / 5000f).coerceIn(0f, 1f)).background(C.Mint.copy(alpha = .22f)))
                Tx("Undo (${(undoLeftMs + 999) / 1000}s)", 13, C.Mint, FontWeight.Bold)
            }
        }
        allowUndo && undoLeftMs > 0 -> {
            FgCard {
                Tx("Accidental lock?", 14, C.T1, FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.fillMaxWidth().height(54.dp).clip(shape).border(1.dp, C.Mint, shape).clickable { Store.undo() }, contentAlignment = Alignment.Center) {
                    Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth((undoLeftMs / 5000f).coerceIn(0f, 1f)).background(C.Mint.copy(alpha = .22f)))
                    Tx("Undo Lock (${(undoLeftMs + 999) / 1000}s)", 15, C.Mint, FontWeight.Bold)
                }
            }
        }
        exits > 0 && compact -> HoldButton("Emergency Exit", C.Amber, 2000, Modifier.width(118.dp), height = 44.dp, textSize = 12) { confirm = true }
        exits > 0 -> Column {
            HoldButton("Hold 2s for Emergency Exit", C.Amber, 2000) { confirm = true }
            Spacer(Modifier.height(6.dp))
            Tx("$exits exit left this week · Resets Mon", 12, C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        else -> OverrideFlow(now, compact)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, containerColor = C.Elev,
        title = { Tx("End lock now?", 18, C.T1, FontWeight.Bold) },
        text = {
            Tx(if (Store.note().isBlank()) "This uses your weekly emergency exit." else "You wrote: “${Store.note()}”\nThis uses your weekly emergency exit.", 14, C.T2)
        },
        confirmButton = { TextAction("End lock now", C.Amber) { Store.useExit(); Store.endSession(false, true); confirm = false } },
        dismissButton = { TextAction("Keep going", C.Mint) { confirm = false } }
    )
}

@Composable
fun OverrideFlow(now: Long, compact: Boolean = false) {
    val at = Store.overrideAt()
    var typed by remember { mutableStateOf("") }
    if (at == 0L && compact) {
        HoldButton("Override", C.Amber, 2000, Modifier.width(118.dp), height = 44.dp, textSize = 13) { Store.requestOverride() }
        return
    }
    if (at == 0L) {
        Column {
            HoldButton("Hold 2s to Request Override", C.Amber, 2000) { Store.requestOverride() }
            Spacer(Modifier.height(6.dp))
            Tx("Override only · Resets Mon", 12, C.Muted, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        return
    }
    val wait = 30_000 - (now - at)
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            window?.let {
                it.setDimAmount(0.75f)
                if (Build.VERSION.SDK_INT >= 31) {
                    it.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    it.attributes = it.attributes.apply { blurBehindRadius = 48 }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(C.Elev)
                .border(1.dp, C.Amber.copy(alpha = .6f), RoundedCornerShape(24.dp)).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (wait > 0) {
                Tx("Remember why you locked", 13, C.Muted)
                Spacer(Modifier.height(6.dp))
                Tx(Store.note().ifBlank { "Stay focused." }, 18, C.T1, FontWeight.SemiBold, align = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                Tx("${(wait + 999) / 1000}s", 44, C.Amber, FontWeight.Bold, mono = true)
            } else {
                Tx("Type this code to unlock", 13, C.Muted)
                Spacer(Modifier.height(6.dp))
                Tx(Store.overrideCode().chunked(5).joinToString("-"), 18, C.Amber, FontWeight.Bold, mono = true)
                Spacer(Modifier.height(10.dp))
                CompositionLocalProvider(LocalTextToolbar provides NoToolbar) {
                    FgField(typed, { v ->
                        typed = v.uppercase().filter { it in Store.CHARSET || it == '-' }.take(24)
                        if (typed.replace("-", "") == Store.overrideCode()) { Store.endSession(false, true); Store.clearOverride() }
                    }, "XXXXX-XXXXX-XXXXX-XXXXX", mono = true, caps = true)
                }
            }
            Spacer(Modifier.height(8.dp))
            TextAction("Keep locked", C.Mint) { Store.clearOverride() }
        }
    }
}

@Composable
fun LockScreen() {
    val ctx = LocalContext.current
    Store.rev
    val now by rememberNow(1000)
    val rem = remember(now) { Store.remainingMs() }
    val total = (Store.endWall() - Store.startMs()).coerceAtLeast(1L)
    val progress = (rem / total.toFloat()).coerceIn(0f, 1f)
    val base = modeColor(Mode.FULL, Store.sessionProfile())
    val ringColor = if (rem < 10 * 60_000L) C.Amber else base
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.clip(RoundedCornerShape(20.dp)).border(1.dp, base, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Tx("FULL LOCK · ${Store.sessionProfile().uppercase()}", 12, base, FontWeight.Bold, spacing = 1f)
        }
        if (Store.note().isNotBlank()) FgCard { Tx(Store.note(), 15, C.T1, align = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        if (!Perm.accessibilityOn(ctx)) FgCard(Modifier.border(1.dp, C.Amber.copy(alpha = .6f), RoundedCornerShape(18.dp))) {
            Tx("Accessibility is off. Turn it back on or blocking stops.", 13, C.Amber, FontWeight.SemiBold)
            TextAction("Turn on", C.Amber) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        Box(Modifier.offset(listOf(0, 3, 0, -3)[((now / 60000) % 4).toInt()].dp, listOf(3, 0, -3, 0)[((now / 60000) % 4).toInt()].dp)) { Ring(progress, ringColor, 230.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Tx("REMAINING", 12, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
                Tx(Fmt.timer(rem), 34, C.T1, FontWeight.Bold, mono = true)
                Tx("Unlocks at ${Fmt.clock(Store.endWall())}", 13, C.T2)
            }
        } }
        Tx("Incoming calls allowed", 12, C.Muted)
        SafetyZone(allowUndo = true)
        Spacer(Modifier.weight(1f, fill = false))
        val shape = RoundedCornerShape(16.dp)
        Box(
            Modifier.fillMaxWidth().height(52.dp).clip(shape).border(1.dp, C.Danger, shape).clickable {
                ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Perm.emergencyNumber())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }, contentAlignment = Alignment.Center
        ) { Tx("Emergency Call (${Perm.emergencyNumber()})", 15, C.Danger, FontWeight.Bold) }
        Tx("ALLOWED DURING LOCK", 11, C.Muted, FontWeight.SemiBold, spacing = 1.2f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Store.whitelist().forEach { p ->
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(C.Elev).border(1.dp, C.Control, RoundedCornerShape(12.dp))
                        .clickable { ctx.packageManager.getLaunchIntentForPackage(p)?.let { ctx.startActivity(it) } }.padding(6.dp),
                    contentAlignment = Alignment.Center
                ) { Tx(Perm.label(ctx, p), 12, C.T1, FontWeight.SemiBold, align = TextAlign.Center) }
            }
        }
    }
}

@Composable
fun Interstitial(pkg: String, onHome: () -> Unit) {
    val ctx = LocalContext.current
    val now by rememberNow(1000)
    val rem = remember(now) { Store.remainingMs() }
    val col = modeColor(Mode.APP, Store.sessionProfile())
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Tx("${Perm.label(ctx, pkg)} is blocked", 26, C.T1, FontWeight.Bold, align = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Tx("until ${Fmt.clock(Store.endWall())}", 15, C.T2)
        Spacer(Modifier.height(18.dp))
        Tx(Fmt.timer(rem), 40, col, FontWeight.Bold, mono = true)
        if (Store.note().isNotBlank()) { Spacer(Modifier.height(14.dp)); Tx("“${Store.note()}”", 15, C.T2, align = TextAlign.Center) }
        Spacer(Modifier.height(28.dp))
        PrimaryButton("Back to Home", col) { onHome() }
    }
}

@Composable
fun LockRoot(blocked: String?, finish: () -> Unit) {
    val ctx = LocalContext.current
    Store.rev
    val active = Store.isActive()
    val show = active && (Store.mode() == Mode.FULL || blocked != null)
    LaunchedEffect(show) { if (!show) finish() }
    if (!show) return
    Box(Modifier.fillMaxSize().background(C.Canvas)) {
        if (Store.mode() == Mode.APP && blocked != null) Interstitial(blocked) { Perm.goHome(ctx); finish() }
        else LockScreen()
    }
}
