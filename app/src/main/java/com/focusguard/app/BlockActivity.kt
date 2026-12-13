package com.focusguard.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

class BlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val blockedPackage = intent?.getStringExtra(EXTRA_BLOCKED_PACKAGE)
        setContent {
            FocusGuardTheme {
                BlockScreen(
                    blockedPackage = blockedPackage,
                    onGoHome = { goHome() },
                    onOpenFocusGuard = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        )
                        finish()
                    }
                )
            }
        }
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "blocked_package"
    }
}

@Composable
private fun BlockScreen(
    blockedPackage: String?,
    onGoHome: () -> Unit,
    onOpenFocusGuard: () -> Unit
) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }

    // Back goes home, never back into the blocked app.
    BackHandler { onGoHome() }

    val appLabel = remember(blockedPackage) {
        if (blockedPackage == null) "This app" else try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(blockedPackage, 0)).toString()
        } catch (e: Exception) {
            blockedPackage
        }
    }

    val sessionEnd = Prefs.sessionEnd(context)
    val remainingSeconds = ((sessionEnd - now) / 1000L).coerceAtLeast(0L)
    val timerText = if (sessionEnd > now) {
        "%02d:%02d:%02d".format(
            remainingSeconds / 3600, (remainingSeconds % 3600) / 60,
            remainingSeconds % 60
        )
    } else null
    val remainingText = when {
        sessionEnd > now -> "Focus session running"
        Prefs.scheduleActiveNow(context) -> "Blocked by your daily schedule"
        else -> "Focus time"
    }
    val bg = Color(0xFF070B0A)
    val card = Color(0xFF121816)
    val card2 = Color(0xFF0D1211)
    val accent = Color(0xFF3ED6B5)
    val muted = Color(0xFF9AA5A1)
    val border = Color(0xFF212B29)

    Column(
        modifier = Modifier.fillMaxSize().background(bg).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth()) {
            Box(
                Modifier.background(accent.copy(alpha = 0.14f), RoundedCornerShape(50))
                    .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(50))
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text("● Focus on", color = accent, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.background(card2, RoundedCornerShape(50))
                    .border(1.dp, border, RoundedCornerShape(50))
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text(
                    "${Prefs.blockedApps(context).size} apps blocked",
                    color = muted, fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Text(remainingText, color = muted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        // Prototype tick ring around the countdown / lock mark.
        Box(Modifier.size(264.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outer = size.minDimension / 2f
                for (i in 0 until 72) {
                    val angle = Math.toRadians((i * 5 - 90).toDouble())
                    val major = i % 6 == 0
                    val inner = outer - (if (major) 22.dp.toPx() else 13.dp.toPx())
                    drawLine(
                        color = if (major) accent else muted.copy(alpha = 0.45f),
                        start = Offset(
                            center.x + (inner * cos(angle)).toFloat(),
                            center.y + (inner * sin(angle)).toFloat()
                        ),
                        end = Offset(
                            center.x + (outer * cos(angle)).toFloat(),
                            center.y + (outer * sin(angle)).toFloat()
                        ),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (timerText != null) {
                    Text(timerText, fontSize = 42.sp, fontWeight = FontWeight.Bold,
                        color = Color.White)
                    Text("hrs   min   sec", color = muted, fontSize = 11.sp)
                } else {
                    Box(
                        Modifier.size(72.dp)
                            .background(card, CircleShape)
                            .border(1.dp, border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null,
                            tint = accent, modifier = Modifier.size(32.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(26.dp))
        Text(
            "$appLabel is blocked", fontSize = 24.sp,
            fontWeight = FontWeight.Bold, color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Take a breath. Your future self says thanks.",
            color = muted, fontSize = 14.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onGoHome,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accent, contentColor = Color(0xFF04241C)
            )
        ) { Text("Go to Home screen", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(52.dp)
                .background(card2, RoundedCornerShape(14.dp))
                .border(1.dp, border, RoundedCornerShape(14.dp))
                .clickable { onOpenFocusGuard() },
            contentAlignment = Alignment.Center
        ) {
            Text("Open FocusGuard", color = Color.White,
                fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
    }
}
