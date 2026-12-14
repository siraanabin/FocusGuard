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
        if (Store.eye() && c.getSystemService(PowerManager::class.java).isInteractive)
            Notify.post(c, 4, "eye", "20-20-20 break", "Look 20 feet away for 20 seconds.")
        Eye.apply(c)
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
