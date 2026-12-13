package com.focusguard.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

/**
 * Watches only which app window comes to the front
 * (TYPE_WINDOW_STATE_CHANGED, canRetrieveWindowContent=false).
 * It never reads screen content, typed text or passwords.
 */
class BlockerAccessibilityService : AccessibilityService() {

    private var lastBlockedPackage: String? = null
    private var lastBlockedAt: Long = 0L
    private val handler = Handler(Looper.getMainLooper())

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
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
