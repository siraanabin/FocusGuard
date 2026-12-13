package com.focusguard

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.*
import android.provider.Settings
import android.net.Uri
import android.view.accessibility.AccessibilityEvent
import android.accessibilityservice.AccessibilityService
import android.view.inputmethod.InputMethodManager
import android.app.NotificationManager
import androidx.core.app.ServiceCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class FocusApp : Application() {
    override fun onCreate() { super.onCreate(); Store.init(this); ScheduleEngine.reschedule(this) }
}

object Perm {
    fun accessibilityOn(c: Context): Boolean {
        val s = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.contains(c.packageName + "/") && s.contains("FocusAccessibilityService")
    }
    fun notifOn(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled()
    fun exactOn(c: Context) = Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    fun batteryOn(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
    fun dndOn(c: Context) = c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
    fun usageOn(c: Context) = Usage.granted(c)
    fun adminOn(c: Context) = c.getSystemService(android.app.admin.DevicePolicyManager::class.java).isAdminActive(ComponentName(c, FocusAdmin::class.java))
    fun missing(c: Context): Int {
        var n = 0
        if (!accessibilityOn(c)) n++
        if (!notifOn(c)) n++
        if (!exactOn(c)) n++
        if (!batteryOn(c)) n++
        if (Store.dnd() && !dndOn(c)) n++
        if (!usageOn(c)) n++
        if (Store.guard() && !adminOn(c)) n++
        return n
    }
    fun emergencyNumber(): String = when (Locale.getDefault().country) {
        "BD", "GB" -> "999"; "US", "CA" -> "911"; "AU" -> "000"; "NZ" -> "111"; else -> "112"
    }
    fun goHome(c: Context) {
        c.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun label(c: Context, pkg: String): String = try {
        c.packageManager.getApplicationInfo(pkg, 0).loadLabel(c.packageManager).toString()
    } catch (_: Exception) { pkg.substringAfterLast('.') }
    fun startService(c: Context) {
        try { ContextCompat.startForegroundService(c, Intent(c, LockService::class.java)) } catch (_: Exception) {}
    }
}

object ScheduleEngine {
    fun next(list: List<Schedule>, now: Long = System.currentTimeMillis()): Pair<Schedule, Long>? {
        var best: Pair<Schedule, Long>? = null
        val zone = ZoneId.systemDefault(); val today = LocalDate.now(zone)
        for (s in list) if (s.enabled) for (off in 0..7) {
            val d = today.plusDays(off.toLong())
            if (d.dayOfWeek.value !in s.days) continue
            val t = d.atTime(s.startMin / 60, s.startMin % 60).atZone(zone).toInstant().toEpochMilli()
            if (t > now) { val b = best; if (b == null || t < b.second) best = s to t; break }
        }
        return best
    }

    private fun pi(c: Context, id: String?, flags: Int): PendingIntent? {
        val i = Intent(c, AlarmReceiver::class.java); if (id != null) i.putExtra("id", id)
        return PendingIntent.getBroadcast(c, 1, i, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun warnPi(c: Context, s: Schedule?, flags: Int): PendingIntent? {
        val i = Intent(c, AlarmReceiver::class.java).putExtra("warn", true)
        if (s != null) i.putExtra("name", s.name)
        return PendingIntent.getBroadcast(c, 2, i, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Only the NEXT trigger is registered, so the number of schedules never hits alarm limits. */
    fun reschedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        pi(c, null, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it) }
        warnPi(c, null, PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it) }
        val n = next(Store.schedules()) ?: return
        val warnAt = n.second - 5 * 60_000L
        if (warnAt > System.currentTimeMillis()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, warnAt, warnPi(c, n.first, PendingIntent.FLAG_UPDATE_CURRENT)!!)
        val p = pi(c, n.first.id, PendingIntent.FLAG_UPDATE_CURRENT)!!
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.second, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.second, p)
    }

    fun fire(c: Context, id: String) {
        val s = Store.schedules().firstOrNull { it.id == id && it.enabled }
        if (s != null) {
            // runtime guard: never let manual + scheduled locks break the 2h-free rule
            val allowed = Rules.MAX_LOCKED_24H - Store.lockedLast24h()
            val dur = minOf(s.durMin, allowed)
            if (dur >= 5) {
                if (Store.isActive()) Store.extendBy(dur, 1320) else Store.startSession(dur, s.mode, s.profile, s.note, undo = false)
                Perm.startService(c)
                if (s.mode == Mode.FULL) try {
                    c.startActivity(Intent(c, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
            }
        }
        reschedule(c)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        if (i.getBooleanExtra("warn", false)) {
            Notify.post(c, 3, "warning", "Focus lock starts in 5 minutes", i.getStringExtra("name") ?: "")
            return
        }
        ScheduleEngine.fire(c, i.getStringExtra("id") ?: "")
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        if (Store.endWall() > 0L) {
            if (Store.remainingMs() <= 0L) Store.endSession(true) else { Store.rebase(); Perm.startService(c) }
        }
        ScheduleEngine.reschedule(c); Eye.apply(c)
    }
}

class LockService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var lostPosted = false
    private val tick = object : Runnable {
        override fun run() {
            if (Store.endWall() > 0L && Store.remainingMs() <= 0L) Store.endSession(true)
            if (!Store.isActive()) { finishSession(); return }
            // tamper check: Accessibility switched off during a session
            if (!Perm.accessibilityOn(this@LockService)) {
                if (!lostPosted) {
                    lostPosted = true
                    val pi = PendingIntent.getActivity(this@LockService, 5, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
                    Notify.post(this@LockService, 2, "alert", "Accessibility was turned off", "Tap to turn it back on. FocusGuard cannot block apps without it.", pi)
                }
            } else lostPosted = false
            h.postDelayed(this, 1000)
        }
    }
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        Store.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("focus", "Focus session", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "focus").setContentTitle("FocusGuard session active")
            .setContentText("Unlocks at " + Fmt.clock(Store.endWall()))
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock).setOngoing(true).build()
        ServiceCompat.startForeground(this, 1, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        if (Store.endWall() > 0L && Store.remainingMs() <= 0L) Store.endSession(true)
        if (!Store.isActive()) { finishSession(); return START_NOT_STICKY }
        applyDnd()
        h.removeCallbacks(tick); h.post(tick)
        return START_STICKY
    }

    private fun applyDnd() {
        if (!Store.dnd()) return
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) return
        if (!Store.dndApplied()) { Store.setPrevFilter(nm.currentInterruptionFilter); Store.setDndApplied(true) }
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
    }
    private fun restoreDnd() {
        if (!Store.dndApplied()) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.isNotificationPolicyAccessGranted) nm.setInterruptionFilter(Store.prevFilter())
        Store.setDndApplied(false)
    }
    private fun finishSession() {
        restoreDnd(); h.removeCallbacks(tick)
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() { h.removeCallbacks(tick); super.onDestroy() }
}

class FocusAccessibilityService : AccessibilityService() {
    private var last = 0L
    private val settingsPkgs = setOf("com.android.settings", "com.google.android.packageinstaller", "com.android.packageinstaller", "com.google.android.permissioncontroller")
    private val systemAllowed = setOf("com.android.systemui", "android", "com.android.incallui", "com.google.android.deskclock", "com.android.deskclock")

    override fun onInterrupt() {}
    override fun onServiceConnected() { Store.init(this) }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        Store.init(this)
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName || !Store.isActive()) return
        if (Store.mode() == Mode.FULL) {
            if (pkg in systemAllowed || pkg in Store.whitelist() || pkg in imePackages()) return
            launchLock(null)
        } else {
            val blocked = Store.blocked(Store.sessionProfile())
            if (pkg in blocked || (Store.protect() && pkg in settingsPkgs)) launchLock(pkg)
        }
    }

    private fun imePackages(): Set<String> = try {
        getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()
    } catch (_: Exception) { emptySet() }

    private fun launchLock(blockedPkg: String?) {
        val now = System.currentTimeMillis()
        if (now - last < 600) return
        last = now
        val i = Intent(this, LockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (blockedPkg != null) i.putExtra("blocked", blockedPkg)
        // MIUI/HyperOS blocks background activity launches; go Home first.
        performGlobalAction(GLOBAL_ACTION_HOME)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            try { startActivity(i) } catch (_: Exception) {}
        }, 350)
    }
}
