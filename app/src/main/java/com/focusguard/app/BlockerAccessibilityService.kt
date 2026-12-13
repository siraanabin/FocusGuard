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
import android.view.accessibility.AccessibilityEvent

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
 *    screen on turns it straight back off via
 *    GLOBAL_ACTION_LOCK_SCREEN. Incoming/active calls are never
 *    locked over.
 */
class BlockerAccessibilityService : AccessibilityService() {

    private var lastBlockedPackage: String? = null
    private var lastBlockedAt: Long = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var screenReceiver: BroadcastReceiver? = null
    private var polling = false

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
                if (intent.action == Intent.ACTION_SCREEN_ON ||
                    intent.action == Intent.ACTION_USER_PRESENT
                ) {
                    // Screen just woke during a phone lock: off again.
                    maybeLockScreen()
                }
            }
        }
        registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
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

    /** Turns the screen off if a phone lock is active. No-op otherwise. */
    private fun maybeLockScreen(frontPackage: String? = null) {
        if (!Prefs.phoneLockActive(this)) return
        if (frontPackage != null && frontPackage in callPackages) return
        if (inCall()) return
        val power = getSystemService(PowerManager::class.java)
        if (power?.isInteractive != true) return // screen already off
        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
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
}
