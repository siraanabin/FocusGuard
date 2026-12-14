package com.focusguard

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews

object Notify {
    fun post(c: Context, id: Int, channel: String, title: String, text: String, pi: PendingIntent? = null) {
        try {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(channel, channel.replaceFirstChar { it.uppercase() }, NotificationManager.IMPORTANCE_HIGH))
            val b = Notification.Builder(c, channel).setContentTitle(title).setContentText(text)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock).setAutoCancel(true)
            if (pi != null) b.setContentIntent(pi)
            nm.notify(id, b.build())
        } catch (_: Exception) {}
    }
}

/** 20-20-20 eye care reminder: every 20 minutes, only while the screen is on */
object Eye {
    fun apply(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(c, 3, Intent(c, EyeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (Store.eye()) {
            val at = SystemClock.elapsedRealtime() + 20 * 60_000L
            try { am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi) }
            catch (_: Exception) { am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi) }
        } else am.cancel(pi)
    }
}

class EyeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        if (Store.eye() && c.getSystemService(PowerManager::class.java).isInteractive) {
            val fullLock = Store.isActive() && Store.mode() == Mode.FULL
            if (fullLock || !EyeOverlay.show(c))
                Notify.post(c, 4, "eye", "20-20-20 break", "Look 20 feet away for 20 seconds.")
        }
        Eye.apply(c)
    }
}

/** Small eye break card near the top quarter: shows over other apps, counts down 20s, then disappears. */
object EyeOverlay {
    private var view: android.view.View? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    fun show(c: Context): Boolean {
        if (!android.provider.Settings.canDrawOverlays(c)) return false
        return try {
            dismiss(c)
            val density = c.resources.displayMetrics.density
            fun dp(v: Int) = (v * density).toInt()
            val card = android.widget.LinearLayout(c).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(dp(18), dp(12), dp(18), dp(10))
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(24).toFloat()
                    setColor(0xF20E1714.toInt())
                    setStroke(dp(1), 0x6614F1B2)
                }
            }
            fun text(t: String, size: Float, color: Int, bold: Boolean = false) =
                android.widget.TextView(c).apply {
                    text = t; textSize = size; setTextColor(color)
                    gravity = android.view.Gravity.CENTER
                    if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
            val count = text("20", 26f, 0xFF14F1B2.toInt(), bold = true)
            val done = android.widget.TextView(c).apply {
                text = "Done"; textSize = 15f; setTextColor(0xFF14F1B2.toInt())
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = android.view.Gravity.CENTER
                setPadding(dp(28), dp(10), dp(28), dp(10))
                setOnClickListener { dismiss(c) }
            }
            card.addView(text("Rest your eyes", 16f, 0xFFF8FAFC.toInt(), bold = true))
            card.addView(text("Look 20 feet away", 12f, 0xFFCBD5E1.toInt()))
            card.addView(count)
            card.addView(done)
            val type = if (Build.VERSION.SDK_INT >= 26)
                android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") android.view.WindowManager.LayoutParams.TYPE_PHONE
            val params = android.view.WindowManager.LayoutParams(
                dp(230), android.view.WindowManager.LayoutParams.WRAP_CONTENT, type,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                android.graphics.PixelFormat.TRANSLUCENT
            ).apply { gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL; y = c.resources.displayMetrics.heightPixels / 4 }
            val wm = c.getSystemService(android.view.WindowManager::class.java)
            wm.addView(card, params)
            view = card
            var left = 20
            val tick = object : Runnable {
                override fun run() {
                    left--
                    if (left <= 0) { dismiss(c); return }
                    count.text = left.toString()
                    handler.postDelayed(this, 1000)
                }
            }
            handler.postDelayed(tick, 1000)
            true
        } catch (_: Exception) { false }
    }

    fun dismiss(c: Context) {
        handler.removeCallbacksAndMessages(null)
        view?.let {
            try { c.getSystemService(android.view.WindowManager::class.java).removeView(it) } catch (_: Exception) {}
        }
        view = null
    }
}

/** Device admin: while active, Android refuses to uninstall FocusGuard. Deactivation lives in Settings, which is blocked during a session. */
class FocusAdmin : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Turning this off lets FocusGuard be uninstalled during your locks."
}

class QuickLockTile : TileService() {
    override fun onStartListening() {
        Store.init(this)
        qsTile?.let { it.state = if (Store.isActive()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE; it.label = "Phone lock"; it.updateTile() }
    }
    override fun onClick() {
        Store.init(this)
        if (!Store.isActive() && Perm.accessibilityOn(this)) {
            Store.startSession(Store.lastTotal(), Mode.FULL, Store.profile(), "")
            Perm.startService(this)
        }
        val i = Intent(this, LockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}

class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val rv = RemoteViews(c.packageName, R.layout.widget_quick)
            val i = Intent(c, MainActivity::class.java).putExtra("quick", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            rv.setOnClickPendingIntent(R.id.w_btn, PendingIntent.getActivity(c, 7, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            m.updateAppWidget(id, rv)
        }
    }
}
