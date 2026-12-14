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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlin.math.abs

object C {
    val Canvas = Color(0xFF000000); val Card = Color(0xFF0D1117); val Elev = Color(0xFF161B22)
    val Hair = Color(0x1AFFFFFF); val Control = Color(0x47FFFFFF)
    val Mint = Color(0xFF14F1B2); val Amber = Color(0xFFF59E0B); val Danger = Color(0xFFEF4444)
    val Sky = Color(0xFF38BDF8); val Violet = Color(0xFF8B5CF6)
    val T1 = Color(0xFFF8FAFC); val T2 = Color(0xFFCBD5E1); val Muted = Color(0xFF8B9BB4)
    val BarOff = Color(0xFF6B7C93); val OnMint = Color(0xFF05130E)
}

fun modeColor(mode: Mode, profile: String): Color =
    if (mode == Mode.FULL) C.Mint else if (profile == "Sleep Mode") C.Violet else C.Sky

@Composable
fun FocusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = C.Mint, onPrimary = C.OnMint, background = C.Canvas, surface = C.Card, onSurface = C.T1, onBackground = C.T1),
        content = content
    )
}

@Composable
fun Tx(text: String, size: Int = 14, color: Color = C.T1, weight: FontWeight = FontWeight.Medium, mono: Boolean = false,
       align: TextAlign? = null, modifier: Modifier = Modifier, spacing: Float = 0f, single: Boolean = false) {
    val lv = Store.langV
    val shown = if (lv >= 0 && Store.lang() == "bn") Bn.tr(text) else text
    Text(shown, color = color, fontSize = size.sp, fontWeight = weight, textAlign = align, modifier = modifier,
        fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default, letterSpacing = spacing.sp, maxLines = if (single) 1 else Int.MAX_VALUE, softWrap = !single, overflow = if (single) TextOverflow.Ellipsis else TextOverflow.Clip)
}

@Composable
fun FgCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xFF101B17), Color(0xFF0C1412))))
            .border(1.dp, C.Hair, shape).padding(14.dp),
        content = content
    )
}

@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, color: Color = C.Mint, height: Dp = 48.dp, textSize: Int = 14, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) color.copy(alpha = .20f) else Color(0xFF0E1714), label = "chip")
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.heightIn(min = height).clip(shape).background(bg)
            .border(1.dp, if (selected) color.copy(alpha = .6f) else C.Control, shape)
            .clickable(onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) { Tx(text, textSize, if (selected) color else C.T1, FontWeight.SemiBold, single = true) }
}

/** Chip that repeats while held: tap = once, hold = auto +/- faster */
@Composable
fun RepeatChip(text: String, modifier: Modifier = Modifier, color: Color = C.Mint, onStep: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val step by rememberUpdatedState(onStep)
    Box(
        modifier.heightIn(min = 54.dp).clip(shape).background(Color(0xFF0E1714))
            .border(1.dp, C.Hair, shape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    step()
                    val start = System.currentTimeMillis()
                    var delayMs = 400L
                    try {
                        while (true) {
                            val released = withTimeoutOrNull(delayMs) { tryAwaitRelease() }
                            if (released == true) break
                            step()
                            delayMs = maxOf(60L, delayMs - 60L)
                            if (System.currentTimeMillis() - start > 30000) break
                        }
                    } catch (_: Exception) {}
                })
            }.padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { Tx(text, 20, C.T1, FontWeight.SemiBold) }
}

@Composable
fun PrimaryButton(text: String, color: Color, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.fillMaxWidth().height(56.dp).clip(shape)
            .background(if (enabled) color else C.Elev)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) { Tx(text, 18, if (enabled) C.OnMint else C.Muted, FontWeight.Bold) }
}

@Composable
fun TextAction(text: String, color: Color = C.Mint, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Tx(text, 14, color, FontWeight.Bold)
    }
}

@Composable
fun FgField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, mono: Boolean = false, caps: Boolean = false) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(C.Elev).border(1.dp, C.Control, shape).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) Tx(hint, 14, C.Muted)
        BasicTextField(
            value, onChange, singleLine = true,
            textStyle = TextStyle(color = C.T1, fontSize = 15.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default),
            cursorBrush = SolidColor(C.Mint),
            keyboardOptions = KeyboardOptions(capitalization = if (caps) KeyboardCapitalization.Characters else KeyboardCapitalization.None),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun rememberNow(period: Long = 1000): State<Long> {
    val s = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(period); s.longValue = System.currentTimeMillis() } }
    return s
}

@Composable
fun Padlock(locked: Boolean, color: Color) {
    Canvas(Modifier.size(22.dp)) {
        val sw = 1.5.dp.toPx(); val w = size.width; val h = size.height
        drawRoundRect(color, Offset(w * .15f, h * .45f), Size(w * .7f, h * .45f), CornerRadius(4.dp.toPx()), style = Stroke(sw))
        if (locked) drawArc(color, 180f, 180f, false, Offset(w * .3f, h * .1f), Size(w * .4f, h * .7f), style = Stroke(sw))
        else drawArc(color, 180f, 150f, false, Offset(w * .3f, h * .02f), Size(w * .4f, h * .7f), style = Stroke(sw))
    }
}

@Composable
fun HoldButton(label: String, color: Color, holdMs: Int, modifier: Modifier = Modifier.fillMaxWidth(), height: Dp = 54.dp, textSize: Int = 15, onDone: () -> Unit) {
    val prog = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val cb by rememberUpdatedState(onDone)
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.height(height).clip(shape).border(1.dp, color, shape)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch { prog.animateTo(1f, tween(holdMs, easing = LinearEasing)); cb(); prog.snapTo(0f) }
                    tryAwaitRelease()
                    if (job.isActive) { job.cancel(); prog.snapTo(0f) }
                })
            },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(prog.value).background(color.copy(alpha = .3f)))
        Tx(label, textSize, color, FontWeight.Bold, align = TextAlign.Center)
    }
}

@Composable
fun Ring(progress: Float, color: Color, ringSize: Dp, content: @Composable BoxScope.() -> Unit) {
    val anim = remember { Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(progress) {
        if (first) { first = false; anim.animateTo(progress, tween(1200, easing = FastOutSlowInEasing)) }
        else anim.animateTo(progress, tween(950, easing = LinearEasing))
    }
    val tr = rememberInfiniteTransition(label = "breath")
    val glow by tr.animateFloat(0.10f, 0.28f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val c by animateColorAsState(color, tween(800), label = "ringColor")
    Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 12.dp.toPx(); val pad = sw * 1.4f
            val d = size.minDimension - pad * 2
            val tl = Offset(pad, pad)
            drawCircle(C.Elev, radius = d / 2, style = Stroke(sw))
            drawArc(c.copy(alpha = glow), -90f, 360f * anim.value, false, tl, Size(d, d), style = Stroke(sw * 2.2f, cap = StrokeCap.Round))
            drawArc(c, -90f, 360f * anim.value, false, tl, Size(d, d), style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun WheelPicker(items: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, rows: Int = 3, rowH: Dp = 48.dp, textSize: Int = 32, accent: Color = C.Mint, pill: Boolean = true) {
    val n = items.size
    val half = rows / 2
    val state = rememberLazyListState(initialFirstVisibleItemIndex = n * 500 + selected - half)
    val fling = rememberSnapFlingBehavior(state, snapPosition = SnapPosition.Start)
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    val cur by remember { derivedStateOf { (state.firstVisibleItemIndex + (if (state.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0) + half) % n } }
    val haptic = LocalHapticFeedback.current
    val sel by rememberUpdatedState(selected)
    val cb by rememberUpdatedState(onSelect)
    LaunchedEffect(Unit) {
        var last = cur
        snapshotFlow { cur }.collect {
            if (it != last) { last = it; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); if (it != sel) cb(it) }
        }
    }
    LaunchedEffect(selected) {
        if (!state.isScrollInProgress && cur != selected) {
            var d = selected - cur
            if (d > n / 2) d -= n else if (d < -n / 2) d += n
            val f = state.firstVisibleItemIndex + (if (state.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0)
            state.scrollToItem(f + d)
        }
    }
    Box(modifier.height(rowH * rows)) {
        if (pill) Box(Modifier.align(Alignment.Center).fillMaxWidth().height(rowH).clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF122019)).border(1.dp, accent.copy(alpha = .55f), RoundedCornerShape(16.dp)))
        LazyColumn(state = state, flingBehavior = fling, modifier = Modifier.fillMaxSize()) {
            items(n * 1000) { i ->
                Box(Modifier.fillMaxWidth().height(rowH).graphicsLayer {
                    val pos = state.firstVisibleItemIndex + state.firstVisibleItemScrollOffset / rowPx
                    val dist = abs(i - (pos + half))
                    alpha = (1f - 0.38f * dist).coerceAtLeast(0.12f)
                    val s = (1f - 0.18f * dist).coerceAtLeast(0.55f)
                    scaleX = s; scaleY = s
                }, contentAlignment = Alignment.Center) { Tx(items[i % n], textSize, C.T1, FontWeight.Bold, mono = true) }
            }
        }
    }
}

/** Segmented control with a pill that slides between options. */
@Composable
fun Segmented(labels: List<String>, selected: Int, colors: List<Color>, modifier: Modifier = Modifier,
              height: Dp = 54.dp, textSize: Int = 15, onSelect: (Int) -> Unit) {
    val n = labels.size
    BoxWithConstraints(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF0E1714))
            .border(1.dp, C.Hair, RoundedCornerShape(20.dp)).padding(5.dp)
    ) {
        val pillW = (maxWidth - 6.dp * (n - 1)) / n
        val animX by animateDpAsState((pillW + 6.dp) * selected, tween(320, easing = FastOutSlowInEasing), label = "segX")
        val pillCol by animateColorAsState(colors[selected.coerceIn(0, n - 1)].copy(alpha = .24f), tween(320), label = "segCol")
        Box(Modifier.offset(x = animX).width(pillW).height(height - 10.dp)
            .clip(RoundedCornerShape(15.dp)).background(pillCol))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.forEachIndexed { i, label ->
                Box(Modifier.weight(1f).height(height - 10.dp).clip(RoundedCornerShape(15.dp))
                    .clickable { onSelect(i) }, contentAlignment = Alignment.Center) {
                    Tx(label, textSize, if (i == selected) colors[i] else C.T1, FontWeight.SemiBold, single = true)
                }
            }
        }
    }
}

/** iOS-style time-of-day wheel: hour, minute, AM/PM with one pill across. */
@Composable
fun TimeWheel(minOfDay: Int, accent: Color = C.Mint, onChange: (Int) -> Unit) {
    val h24 = (minOfDay / 60) % 24
    val h12 = (h24 + 11) % 12 + 1
    val min = minOfDay % 60
    val ampm = if (h24 < 12) 0 else 1
    fun emit(h12v: Int, minv: Int, ampmv: Int) = onChange(((h12v % 12) + ampmv * 12) * 60 + minv)
    Box {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(36.dp).clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1C2A26)).border(1.dp, accent.copy(alpha = .35f), RoundedCornerShape(14.dp)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WheelPicker((1..12).map { it.toString() }, h12 - 1, { emit(it + 1, min, ampm) },
                Modifier.weight(1f), rows = 5, rowH = 36.dp, textSize = 28, accent = accent, pill = false)
            WheelPicker((0..59).map { "%02d".format(it) }, min, { emit(h12, it, ampm) },
                Modifier.weight(1f), rows = 5, rowH = 36.dp, textSize = 28, accent = accent, pill = false)
            WheelPicker(listOf("AM", "PM"), ampm, { emit(h12, min, it) },
                Modifier.weight(1f), rows = 5, rowH = 36.dp, textSize = 24, accent = accent, pill = false)
        }
    }
}
