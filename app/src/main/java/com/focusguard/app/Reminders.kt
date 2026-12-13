package com.focusguard.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.app.NotificationCompat

object Reminders {
    const val ACTION_EYE = "com.focusguard.app.EYE_REMINDER"
    const val ACTION_WATER = "com.focusguard.app.WATER_REMINDER"
    const val ACTION_WATER_DRANK = "com.focusguard.app.WATER_DRANK"
    const val ACTION_EYE_DONE = "com.focusguard.app.EYE_DONE"
    const val ACTION_PHONE_LOCK_END = "com.focusguard.app.PHONE_LOCK_END"
    const val ACTION_PHONE_LOCK_SCHEDULE = "com.focusguard.app.PHONE_LOCK_SCHEDULE"

    private const val CHANNEL_EYE = "eye_reminder"
    private const val CHANNEL_WATER = "water_reminder"
    private const val ID_EYE = 1001
    private const val ID_WATER = 1002
    private const val ID_PHONE_LOCK_END = 1003

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_EYE, "Eye reminder", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "20-20-20 eye rest reminders" }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_WATER, "Water reminder", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Drink water reminders" }
        )
    }

    fun scheduleAll(context: Context) {
        schedulePhoneLockSchedule(context)
        if (Prefs.eyeEnabled(context)) schedule(context, ACTION_EYE, 20)
        if (Prefs.waterEnabled(context)) {
            schedule(context, ACTION_WATER, Prefs.waterIntervalMinutes(context))
        }
    }

    fun scheduleEye(context: Context) = schedule(context, ACTION_EYE, 20)

    fun scheduleWater(context: Context) =
        schedule(context, ACTION_WATER, Prefs.waterIntervalMinutes(context))

    /**
     * Wakes the app at the phone-lock end time so the lock is cleared
     * and the user is told, even if the screen stayed off the whole
     * time. The lock also expires on its own in Prefs.phoneLockActive,
     * so this alarm is a notification, not the unlock mechanism.
     */
    fun schedulePhoneLockEnd(context: Context) {
        val end = Prefs.phoneLockEnd(context)
        if (end <= System.currentTimeMillis()) return
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, end, pendingIntent(context, ACTION_PHONE_LOCK_END)
        )
    }

    fun showPhoneLockEndedNotification(context: Context) {
        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_EYE)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Phone lock ended 🔓")
            .setContentText("Your FocusGuard phone lock is over. Welcome back.")
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)
            ?.notify(ID_PHONE_LOCK_END, notification)
    }


    /** Next daily phone-lock schedule trigger (epoch millis), or 0 if off. */
    fun nextPhoneLockScheduleAt(context: Context): Long {
        if (!Prefs.phoneLockScheduleEnabled(context)) return 0L
        val startMinute = Prefs.phoneLockScheduleStart(context)
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, startMinute / 60)
            set(java.util.Calendar.MINUTE, startMinute % 60)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= System.currentTimeMillis()) {
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun schedulePhoneLockSchedule(context: Context) {
        val triggerAt = nextPhoneLockScheduleAt(context)
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        if (triggerAt <= 0L) {
            alarm.cancel(pendingIntent(context, ACTION_PHONE_LOCK_SCHEDULE))
            return
        }
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, triggerAt,
            pendingIntent(context, ACTION_PHONE_LOCK_SCHEDULE)
        )
    }

    fun cancelEye(context: Context) = cancel(context, ACTION_EYE)
    fun cancelWater(context: Context) = cancel(context, ACTION_WATER)

    private fun pendingIntent(context: Context, action: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context, action.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun schedule(context: Context, action: String, minutes: Int) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
        // Inexact on purpose: no SCHEDULE_EXACT_ALARM permission needed,
        // a health reminder a few minutes late is fine and battery-friendly.
        alarm.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(context, action)
        )
    }

    private fun cancel(context: Context, action: String) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        alarm.cancel(pendingIntent(context, action))
    }

    fun showEyeNotification(context: Context) {
        ensureChannels(context)
        val done = PendingIntent.getBroadcast(
            context, 2001,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_EYE_DONE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_EYE)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Rest your eyes 👀")
            .setContentText("20-20-20: look at something about 20 feet away for 20 seconds.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("20-20-20 rule: look away from the screen at something about 20 feet (6 metres) away for 20 seconds.")
            )
            .setContentIntent(openAppIntent(context))
            .addAction(0, "Done", done)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(ID_EYE, notification)
    }

    fun showWaterNotification(context: Context) {
        ensureChannels(context)
        val drank = PendingIntent.getBroadcast(
            context, 2002,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_WATER_DRANK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val today = Prefs.waterToday(context)
        val goal = Prefs.waterGoal(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_WATER)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Drink some water 💧")
            .setContentText("You have had $today of $goal glasses today.")
            .setContentIntent(openAppIntent(context))
            .addAction(0, "I drank a glass", drank)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(ID_WATER, notification)
    }

    fun dismiss(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    fun eyeNotificationId() = ID_EYE
    fun waterNotificationId() = ID_WATER

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 3000, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Reminders.ACTION_EYE -> {
                // Only nag while the screen is actually on.
                val power = context.getSystemService(PowerManager::class.java)
                if (power?.isInteractive == true) {
                    Reminders.showEyeNotification(context)
                }
                if (Prefs.eyeEnabled(context)) Reminders.scheduleEye(context)
            }
            Reminders.ACTION_WATER -> {
                val power = context.getSystemService(PowerManager::class.java)
                if (power?.isInteractive == true) {
                    Reminders.showWaterNotification(context)
                }
                if (Prefs.waterEnabled(context)) Reminders.scheduleWater(context)
            }
            Reminders.ACTION_WATER_DRANK -> {
                Prefs.addWater(context, 1)
                Reminders.dismiss(context, Reminders.waterNotificationId())
            }
            Reminders.ACTION_EYE_DONE -> {
                Prefs.addEyeBreak(context)
                Reminders.dismiss(context, Reminders.eyeNotificationId())
            }
            Reminders.ACTION_PHONE_LOCK_SCHEDULE -> {
                if (Prefs.phoneLockScheduleEnabled(context) &&
                    !Prefs.phoneLockActive(context)
                ) {
                    // Hard 24h cap enforced inside startPhoneLock.
                    Prefs.startPhoneLock(
                        context, Prefs.phoneLockScheduleDuration(context)
                    )
                    Reminders.schedulePhoneLockEnd(context)
                }
                // Re-arm for tomorrow.
                Reminders.schedulePhoneLockSchedule(context)
            }
            Reminders.ACTION_PHONE_LOCK_END -> {
                // Only announce a lock that really expired; if a newer
                // lock is running, its own alarm will fire later.
                if (!Prefs.phoneLockActive(context)) {
                    Prefs.clearPhoneLock(context)
                    Reminders.showPhoneLockEndedNotification(context)
                }
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.scheduleAll(context)
        // Phone lock persists across reboot: re-arm its end alarm, or
        // clear it if it expired while the phone was off.
        if (Prefs.phoneLockActive(context)) {
            Reminders.schedulePhoneLockEnd(context)
        } else {
            Prefs.clearPhoneLock(context)
        }
    }
}
