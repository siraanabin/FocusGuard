package com.focusguard.app

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Watches only which app window comes to the front
 * (TYPE_WINDOW_STATE_CHANGED, canRetrieveWindowContent=false).
 * It never reads screen content, typed text or passwords.
 *
 * Two jobs:
 * 1. App blocker — a blocked app opening during a session/schedule is
 *    sent Home first (always works), then the block screen is shown.
 * 2. Phone lock — while a phone-lock session is active (hard-capped
 *    at 24h in [Prefs], no PIN exit, always expires), turning the
 *    screen on first shows the remaining lock time on a full-screen
 *    countdown overlay for a short delay (2/3/4/5s, default 3s),
 *    then turns it back off via GLOBAL_ACTION_LOCK_SCREEN. The
 *    overlay consumes touches and offers no exit. Incoming/active
 *    calls are never locked over.
 */
class BlockerAccessibilityService : AccessibilityService() {

    private var lastBlockedPackage: String? = null
    private var lastBlockedAt: Long = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var screenReceiver: BroadcastReceiver? = null
    private var polling = false

    // Phone-lock countdown overlay state. graceDeadlineElapsed is in
    // SystemClock.elapsedRealtime() time so clock changes cannot
    // stretch or skip the delay.
    private var countdownOverlay: View? = null
    private var countdownRemainingText: TextView? = null
    private var countdownOffInText: TextView? = null
    private var countdownUnlocksText: TextView? = null
    private var graceDeadlineElapsed: Long = 0L
    private var emergencyHolding = false
    private var emergencyHoldStartElapsed: Long = 0L
    private var emergencyText: TextView? = null
    private var graceFrontPackage: String? = null

    // Packages that show the call UI. While one of these is in front,
    // or audio is in a call/ringing mode, the phone lock must not
    // turn the screen off — calls always get through.
    private val callPackages = setOf(
        "com.android.incallui",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.miui.incallui",
        "com.samsung.android.incallui"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        registerScreenReceiver()
        startLockPolling()
        // If a phone lock survived a reboot/process death and the
        // screen is already on, re-apply it immediately.
        maybeLockScreen()
    }

    override fun onDestroy() {
        polling = false
        hideCountdown()
        handler.removeCallbacksAndMessages(null)
        screenReceiver?.let {
            try { unregisterReceiver(it) } catch (e: Exception) { /* already gone */ }
        }
        screenReceiver = null
        super.onDestroy()
    }

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON,
                    Intent.ACTION_USER_PRESENT -> {
                        // Screen just woke during a phone lock: show the
                        // remaining time briefly, then off again.
                        maybeLockScreen()
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        // User pressed power during the countdown: cancel
                        // it so the next wake gets a fresh full delay.
                        hideCountdown()
                    }
                }
            }
        }
        registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        })
        screenReceiver = receiver
    }

    /**
     * Safety net poll (2x/second): covers the moment a lock starts
     * while the screen is already on, a call ending mid-lock, and
     * expiry. Cheap: two preference reads when no lock is active.
     */
    private fun startLockPolling() {
        if (polling) return
        polling = true
        handler.post(object : Runnable {
            override fun run() {
                if (!polling) return
                maybeLockScreen()
                handler.postDelayed(this, 500L)
            }
        })
    }

    private fun inCall(): Boolean {
        val audio = getSystemService(AudioManager::class.java) ?: return false
        return audio.mode == AudioManager.MODE_IN_CALL ||
            audio.mode == AudioManager.MODE_IN_COMMUNICATION ||
            audio.mode == AudioManager.MODE_RINGTONE
    }

    /**
     * Phone-lock enforcement. When the screen is on during a lock,
     * show the remaining-time countdown overlay for the configured
     * delay (default 3s), then turn the screen off. Repeated events
     * during the countdown never extend it. Calls are exempt: any
     * call UI / call audio cancels the countdown and no lock happens
     * until the call ends (the poll then starts a fresh countdown).
     */
    private fun maybeLockScreen(frontPackage: String? = null) {
        if (!Prefs.phoneLockActive(this)) {
            hideCountdown()
            return
        }
        if (frontPackage != null) graceFrontPackage = frontPackage
        if (graceFrontPackage in callPackages || inCall()) {
            hideCountdown()
            return
        }
        val power = getSystemService(PowerManager::class.java)
        if (power?.isInteractive != true) {
            // Screen already off; next wake starts a fresh countdown.
            hideCountdown()
            return
        }
        if (countdownOverlay != null) return // countdown already running
        startCountdown()
    }

    private fun startCountdown() {
        val delayMs = Prefs.phoneLockDelaySeconds(this) * 1000L
        graceDeadlineElapsed = SystemClock.elapsedRealtime() + delayMs
        showCountdownOverlay()
        handler.post(countdownTick)
    }

    private val countdownTick = object : Runnable {
        override fun run() {
            if (countdownOverlay == null) return
            // Lock expired, a call started, or screen went off during
            // the delay: drop the overlay and do not lock.
            if (!Prefs.phoneLockActive(this@BlockerAccessibilityService) ||
                graceFrontPackage in callPackages || inCall()
            ) {
                hideCountdown()
                return
            }
            val power = getSystemService(PowerManager::class.java)
            if (power?.isInteractive != true) {
                hideCountdown()
                return
            }
            if (emergencyHolding) {
                val heldMs = SystemClock.elapsedRealtime() - emergencyHoldStartElapsed
                if (heldMs >= EMERGENCY_HOLD_MS) {
                    emergencyHolding = false
                    if (Prefs.useEmergencyExit(this@BlockerAccessibilityService)) {
                        hideCountdown()
                        return
                    }
                    emergencyText?.text =
                        "Emergency exit already used this week"
                } else {
                    val remain = ((EMERGENCY_HOLD_MS - heldMs + 999L) / 1000L)
                    emergencyText?.text = "Keep holding… ${remain}s"
                }
                // Screen-off countdown is paused while holding, so the
                // hold can finish even with a 2s screen-on delay.
                updateCountdownText(Prefs.phoneLockDelaySeconds(this@BlockerAccessibilityService) * 1000L)
                handler.postDelayed(this, 100L)
                return
            }
            val msLeft = graceDeadlineElapsed - SystemClock.elapsedRealtime()
            if (msLeft <= 0L) {
                hideCountdown()
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                return
            }
            updateCountdownText(msLeft)
            handler.postDelayed(this, 100L)
        }
    }

    private fun updateCountdownText(msUntilOff: Long) {
        val lockMsLeft = (Prefs.phoneLockEnd(this) - System.currentTimeMillis())
            .coerceAtLeast(0L)
        val totalSeconds = lockMsLeft / 1000L
        countdownRemainingText?.text =
            "%d:%02d:%02d".format(totalSeconds / 3600, (totalSeconds % 3600) / 60, totalSeconds % 60)
        val offIn = ((msUntilOff + 999L) / 1000L).coerceAtLeast(1L)
        countdownOffInText?.text = "▢  Screen off in ${offIn}s  ● ● ●"
        val unlocks = Instant.ofEpochMilli(Prefs.phoneLockEnd(this))
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
        countdownUnlocksText?.text = "Unlocks $unlocks"
    }

    private fun showCountdownOverlay() {
        if (countdownOverlay != null) return
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val accent = Color.rgb(62, 214, 181)
        val muted = Color.rgb(154, 165, 161)
        val card2 = Color.rgb(13, 18, 17)
        val border = Color.rgb(33, 43, 41)

        fun pill(text: String, textColor: Int, fill: Int, stroke: Int): TextView =
            TextView(this).apply {
                this.text = text
                textSize = 12f
                setTextColor(textColor)
                gravity = Gravity.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(dp(14), dp(7), dp(14), dp(7))
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = dp(50).toFloat()
                    setColor(fill)
                    setStroke(dp(1), stroke)
                }
            }

        val remaining = TextView(this).apply {
            textSize = 46f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            includeFontPadding = false
        }
        val unlocks = TextView(this).apply {
            textSize = 13f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        val offIn = TextView(this).apply {
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
        }
        val ring = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(292), dp(292))
            addView(TickRingView(this@BlockerAccessibilityService).apply {
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            })
            addView(LinearLayout(this@BlockerAccessibilityService).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER
                )
                addView(remaining)
                addView(TextView(this@BlockerAccessibilityService).apply {
                    text = "hrs        min        sec"
                    textSize = 11f
                    setTextColor(muted)
                    gravity = Gravity.CENTER
                })
                addView(unlocks.apply { setPadding(0, dp(8), 0, 0) })
            })
        }
        // Emergency exit lives ON the lock screen (the app cannot
        // be opened during a lock): press-and-hold 2.5s, 1/week.
        val exitAvailable = Prefs.emergencyExitAvailable(
            this@BlockerAccessibilityService
        )
        val exitButton = TextView(this).apply {
            text = "↩"
            textSize = 26f
            setTextColor(accent)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(76))
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Color.rgb(18, 24, 22))
                setStroke(dp(1), border)
            }
        }
        val exitLabel = TextView(this).apply {
            text = if (exitAvailable) {
                "Hold to emergency exit\n1 exit left this week"
            } else {
                "Emergency exit used this week"
            }
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        }
        val holdListener = View.OnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (Prefs.emergencyExitAvailable(
                            this@BlockerAccessibilityService
                        )
                    ) {
                        emergencyHolding = true
                        emergencyHoldStartElapsed =
                            SystemClock.elapsedRealtime()
                    }
                    true
                }
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    if (emergencyHolding) {
                        emergencyHolding = false
                        // Fresh full delay after a released hold.
                        graceDeadlineElapsed = SystemClock.elapsedRealtime() +
                            Prefs.phoneLockDelaySeconds(
                                this@BlockerAccessibilityService
                            ) * 1000L
                        exitLabel.text =
                            "Hold to emergency exit\n1 exit left this week"
                    }
                    true
                }
                else -> true
            }
        }
        exitButton.setOnTouchListener(holdListener)
        exitLabel.setOnTouchListener(holdListener)
        emergencyText = exitLabel

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.rgb(7, 11, 10))
            setPadding(dp(20), dp(28), dp(20), dp(28))
            // Consume every touch: nothing underneath can be tapped
            // during the delay.
            setOnTouchListener { _, _ -> true }
            addView(LinearLayout(this@BlockerAccessibilityService).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                addView(pill("● Calls allowed", accent,
                    Color.argb(36, 62, 214, 181), Color.argb(77, 62, 214, 181)))
                addView(View(this@BlockerAccessibilityService).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                })
                addView(pill(
                    "${Prefs.blockedApps(this@BlockerAccessibilityService).size} apps blocked",
                    muted, card2, border
                ))
            })
            addView(TextView(this@BlockerAccessibilityService).apply {
                text = "Phone locked"
                textSize = 13f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(0, dp(36), 0, dp(14))
            })
            addView(ring)
            addView(offIn.apply { setPadding(0, dp(26), 0, 0) })
            addView(View(this@BlockerAccessibilityService).apply {
                layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
            })
            addView(exitButton)
            addView(exitLabel)
        }
        countdownRemainingText = remaining
        countdownOffInText = offIn
        countdownUnlocksText = unlocks
        updateCountdownText(
            graceDeadlineElapsed - SystemClock.elapsedRealtime()
        )

        // TYPE_ACCESSIBILITY_OVERLAY needs no overlay permission and
        // draws above other apps (including the lock screen keyguard
        // area the service can reach). Full-screen + touch-consuming
        // means no bypass taps during the delay.
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.OPAQUE
        )
        try {
            getSystemService(WindowManager::class.java)?.addView(root, params)
            countdownOverlay = root
        } catch (e: Exception) {
            // Overlay could not be shown: fall back to the old
            // behaviour after the same delay, never instant-off.
            countdownOverlay = root
        }
    }

    private fun hideCountdown() {
        handler.removeCallbacks(countdownTick)
        countdownOverlay?.let { view ->
            try {
                getSystemService(WindowManager::class.java)?.removeView(view)
            } catch (e: Exception) { /* not attached */ }
        }
        countdownOverlay = null
        countdownRemainingText = null
        countdownOffInText = null
        emergencyText = null
        emergencyHolding = false
        graceDeadlineElapsed = 0L
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Phone lock first, before any blocker logic — including our
        // own screens: there is no PIN exit from a phone lock, it
        // simply expires (max 24h, enforced in Prefs).
        if (Prefs.phoneLockActive(this)) {
            maybeLockScreen(pkg)
            return
        }

        if (pkg == packageName) {
            // Our own block/main screen is in front; the next time the user
            // opens a blocked app it must be blocked again immediately,
            // even within the debounce window.
            lastBlockedPackage = null
            return
        }
        if (!Prefs.blockingActive(this) || pkg !in Prefs.blockedApps(this)) {
            // A non-blocked app (e.g. the launcher) came to the front, so
            // re-entering a blocked app is a fresh attempt, not a repeat.
            lastBlockedPackage = null
            return
        }

        // Debounce only the burst of window events from one app launch.
        val now = System.currentTimeMillis()
        if (pkg == lastBlockedPackage && now - lastBlockedAt < 600L) return
        lastBlockedPackage = pkg
        lastBlockedAt = now

        // Leave the blocked app FIRST. On MIUI/HyperOS (and Android 10+
        // background-activity limits) startActivity() from a background
        // service can be silently dropped unless "Display pop-up windows
        // while running in background" / overlay is allowed — in that case
        // the old code did nothing visible and the blocked app stayed open.
        // Going Home always works from an accessibility service, so the
        // block holds even if the block screen cannot be shown.
        performGlobalAction(GLOBAL_ACTION_HOME)

        // Then show the block screen on top of Home (slight delay so the
        // Home transition does not swallow the launch).
        handler.postDelayed({
            try {
                startActivity(
                    Intent(this, BlockActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                        putExtra(BlockActivity.EXTRA_BLOCKED_PACKAGE, pkg)
                    }
                )
            } catch (e: Exception) {
                // Block screen could not be shown; user is already on Home,
                // which is the actual block. Nothing else to do.
            }
        }, 250L)
    }

    override fun onInterrupt() = Unit

    companion object {
        private const val EMERGENCY_HOLD_MS = 2500L
    }
}

/** Prototype tick ring drawn around the phone-lock countdown. */
private class TickRingView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outer = minOf(width, height) / 2f
        val density = resources.displayMetrics.density
        for (i in 0 until 72) {
            val angle = Math.toRadians((i * 5 - 90).toDouble())
            val major = i % 6 == 0
            val inner = outer - (if (major) 24f else 14f) * density
            paint.color = if (major) Color.rgb(62, 214, 181)
            else Color.argb(115, 154, 165, 161)
            paint.strokeWidth = 2f * density
            canvas.drawLine(
                cx + (inner * cos(angle)).toFloat(),
                cy + (inner * sin(angle)).toFloat(),
                cx + (outer * cos(angle)).toFloat(),
                cy + (outer * sin(angle)).toFloat(),
                paint
            )
        }
    }
}
