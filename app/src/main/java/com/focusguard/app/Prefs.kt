package com.focusguard.app

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime

object Prefs {
    private fun sp(context: Context): SharedPreferences =
        context.getSharedPreferences("focusguard", Context.MODE_PRIVATE)

    // ---- Blocked apps ----
    fun blockedApps(context: Context): Set<String> =
        sp(context).getStringSet("blocked_apps", emptySet()) ?: emptySet()

    fun setBlockedApps(context: Context, apps: Set<String>) {
        sp(context).edit().putStringSet("blocked_apps", apps).commit()
    }

    // ---- Focus session ----
    fun sessionEnd(context: Context): Long = sp(context).getLong("session_end", 0L)
    fun setSessionEnd(context: Context, end: Long) =
        sp(context).edit().putLong("session_end", end).commit()

    fun sessionActive(context: Context): Boolean =
        sessionEnd(context) > System.currentTimeMillis()

    fun strictMode(context: Context): Boolean =
        sp(context).getBoolean("strict_mode", false)

    fun setStrictMode(context: Context, value: Boolean) =
        sp(context).edit().putBoolean("strict_mode", value).apply()

    // ---- Daily schedule ----
    fun scheduleEnabled(context: Context): Boolean =
        sp(context).getBoolean("schedule_enabled", false)

    fun setScheduleEnabled(context: Context, value: Boolean) =
        sp(context).edit().putBoolean("schedule_enabled", value).commit()

    /** Minutes from midnight. */
    fun scheduleStart(context: Context): Int = sp(context).getInt("schedule_start", 22 * 60)
    fun scheduleEnd(context: Context): Int = sp(context).getInt("schedule_end", 7 * 60)

    fun setSchedule(context: Context, startMinute: Int, endMinute: Int) {
        sp(context).edit()
            .putInt("schedule_start", startMinute)
            .putInt("schedule_end", endMinute)
            .apply()
    }

    fun scheduleActiveNow(context: Context): Boolean {
        if (!scheduleEnabled(context)) return false
        val start = scheduleStart(context)
        val end = scheduleEnd(context)
        if (start == end) return false
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        return if (start < end) now in start until end
        else now >= start || now < end // overnight window, e.g. 22:00-07:00
    }

    fun blockingActive(context: Context): Boolean =
        sessionActive(context) || scheduleActiveNow(context)

    // ---- Phone lock (no PIN exit, hard 24h cap, always expires) ----
    /** Absolute maximum phone-lock duration: 24 hours. Never raise this. */
    const val MAX_PHONE_LOCK_MINUTES = 24 * 60

    fun phoneLockStart(context: Context): Long =
        sp(context).getLong("phone_lock_start", 0L)

    fun phoneLockEnd(context: Context): Long =
        sp(context).getLong("phone_lock_end", 0L)

    /**
     * Starts a phone lock. Duration is hard-clamped to
     * [1, MAX_PHONE_LOCK_MINUTES] in code, so no UI value, restored
     * preference or future caller can ever lock the phone for more
     * than 24 hours. Returns the persisted end time (epoch millis).
     */
    fun startPhoneLock(context: Context, durationMinutes: Int): Long {
        val minutes = durationMinutes.coerceIn(1, MAX_PHONE_LOCK_MINUTES)
        val start = System.currentTimeMillis()
        val end = start + minutes * 60_000L
        sp(context).edit()
            .putLong("phone_lock_start", start)
            .putLong("phone_lock_end", end)
            .commit()
        return end
    }

    fun clearPhoneLock(context: Context) {
        sp(context).edit()
            .remove("phone_lock_start")
            .remove("phone_lock_end")
            .commit()
    }

    /**
     * True only while a phone lock is running. An expired lock is
     * cleared here, so the session always auto-unlocks at its end
     * time even if the process died or the phone rebooted meanwhile
     * (start/end are persisted in SharedPreferences). A tampered or
     * restored end time more than 24h after the start is clamped
     * back to start + 24h.
     */
    fun phoneLockActive(context: Context): Boolean {
        val start = phoneLockStart(context)
        var end = phoneLockEnd(context)
        if (start <= 0L || end <= 0L) return false
        val maxEnd = start + MAX_PHONE_LOCK_MINUTES * 60_000L
        if (end > maxEnd) {
            end = maxEnd
            sp(context).edit().putLong("phone_lock_end", end).commit()
        }
        if (System.currentTimeMillis() >= end) {
            clearPhoneLock(context)
            return false
        }
        return true
    }

    // ---- PIN (stored only as a salted SHA-256 hash) ----
    fun hasPin(context: Context): Boolean =
        sp(context).getString("pin_hash", null) != null

    fun setPin(context: Context, pin: String) {
        sp(context).edit().putString("pin_hash", hash(pin)).apply()
    }

    fun checkPin(context: Context, pin: String): Boolean =
        sp(context).getString("pin_hash", null) == hash(pin)

    private fun hash(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("focusguard:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    // ---- Eye reminder (20-20-20) ----
    fun eyeEnabled(context: Context): Boolean =
        sp(context).getBoolean("eye_enabled", false)

    fun setEyeEnabled(context: Context, value: Boolean) =
        sp(context).edit().putBoolean("eye_enabled", value).apply()

    // ---- Water reminder ----
    fun waterEnabled(context: Context): Boolean =
        sp(context).getBoolean("water_enabled", false)

    fun setWaterEnabled(context: Context, value: Boolean) =
        sp(context).edit().putBoolean("water_enabled", value).apply()

    fun waterIntervalMinutes(context: Context): Int =
        sp(context).getInt("water_interval", 60)

    fun setWaterIntervalMinutes(context: Context, value: Int) =
        sp(context).edit().putInt("water_interval", value).apply()

    fun waterGoal(context: Context): Int = sp(context).getInt("water_goal", 8)
    fun setWaterGoal(context: Context, value: Int) =
        sp(context).edit().putInt("water_goal", value.coerceIn(1, 30)).apply()

    fun waterToday(context: Context): Int {
        val prefs = sp(context)
        return if (prefs.getString("water_date", "") == LocalDate.now().toString()) {
            prefs.getInt("water_count", 0)
        } else 0
    }

    fun addWater(context: Context, delta: Int = 1): Int {
        val next = (waterToday(context) + delta).coerceAtLeast(0)
        sp(context).edit()
            .putString("water_date", LocalDate.now().toString())
            .putInt("water_count", next)
            .apply()
        return next
    }

    // ---- Steps ----
    fun stepGoal(context: Context): Int = sp(context).getInt("step_goal", 8000)
    fun setStepGoal(context: Context, value: Int) =
        sp(context).edit().putInt("step_goal", value.coerceIn(1000, 50000)).apply()

    /**
     * TYPE_STEP_COUNTER is cumulative since boot. We keep a baseline for
     * today; if the sensor value drops below the baseline the phone was
     * rebooted, so the baseline resets to the new value.
     */
    fun todaySteps(context: Context, cumulative: Long): Int {
        val prefs = sp(context)
        val today = LocalDate.now().toString()
        var baseline = prefs.getLong("step_baseline", -1L)
        if (prefs.getString("step_date", "") != today || baseline < 0L || cumulative < baseline) {
            baseline = cumulative
            prefs.edit()
                .putString("step_date", today)
                .putLong("step_baseline", baseline)
                .apply()
        }
        return (cumulative - baseline).toInt().coerceAtLeast(0)
    }
}
