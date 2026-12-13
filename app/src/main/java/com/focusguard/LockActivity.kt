package com.focusguard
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

import android.view.WindowManager

class LockActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val dim = Runnable { setBright(0.03f) }
    private fun setBright(v: Float) { val a = window.attributes; a.screenBrightness = v; window.attributes = a }
    override fun onUserInteraction() {
        super.onUserInteraction()
        setBright(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
        handler.removeCallbacks(dim); handler.postDelayed(dim, 20_000)
    }
    override fun onResume() { super.onResume(); onUserInteraction() }
    override fun onPause() { handler.removeCallbacks(dim); super.onPause() }
    private var blocked by mutableStateOf<String?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        setShowWhenLocked(true); setTurnScreenOn(true)
        blocked = intent.getStringExtra("blocked")
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() {} })
        setContent { FocusTheme { LockRoot(blocked) { finish() } } }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        blocked = intent.getStringExtra("blocked")
    }
}
