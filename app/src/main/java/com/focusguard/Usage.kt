package com.focusguard

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Reclaim(val minutes: Long, val pct: Int, val days: Int, val baseMin: Int, val curMin: Int)

object Usage {
    fun granted(c: Context): Boolean {
        val ao = c.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        else @Suppress("DEPRECATION") ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** average minutes per day over the last 7 days, per package */
    fun todayMinPerApp(c: Context): Map<String, Int> {
        if (!granted(c)) return emptyMap()
        return try {
            val usm = c.getSystemService(UsageStatsManager::class.java); val now = System.currentTimeMillis()
            val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            usm.queryAndAggregateUsageStats(start, now).mapValues { (it.value.totalTimeInForeground / 60000).toInt() }
        } catch (_: Exception) { emptyMap() }
    }

    fun avgMinPerApp(c: Context): Map<String, Int> {
        if (!granted(c)) return emptyMap()
        return try {
            val usm = c.getSystemService(UsageStatsManager::class.java); val now = System.currentTimeMillis()
            usm.queryAndAggregateUsageStats(now - 7 * 86_400_000L, now).mapValues { (it.value.totalTimeInForeground / 60000 / 7).toInt() }
        } catch (_: Exception) { emptyMap() }
    }

    fun screenByDay(c: Context): Map<LocalDate, Long> {
        val map = HashMap<LocalDate, Long>()
        try {
            val usm = c.getSystemService(UsageStatsManager::class.java); val now = System.currentTimeMillis(); val z = ZoneId.systemDefault()
            val list = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 7 * 86_400_000L, now) ?: emptyList()
            for (u in list) {
                val d = Instant.ofEpochMilli(u.firstTimeStamp).atZone(z).toLocalDate()
                map[d] = (map[d] ?: 0L) + u.totalTimeInForeground
            }
        } catch (_: Exception) {}
        return map
    }

    fun pickups(c: Context, day: LocalDate): Int {
        return try {
            val usm = c.getSystemService(UsageStatsManager::class.java)
            val s = day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val e = minOf(s + 86_400_000L, System.currentTimeMillis())
            val ev = usm.queryEvents(s, e); val ee = UsageEvents.Event(); var n = 0
            while (ev.hasNextEvent()) { ev.getNextEvent(ee); if (ee.eventType == UsageEvents.Event.SCREEN_INTERACTIVE) n++ }
            n
        } catch (_: Exception) { 0 }
    }

    /** store daily screen time; the first captured days (before today) become the baseline */
    fun capture(c: Context) {
        if (!granted(c)) return
        val m = screenByDay(c); val today = LocalDate.now()
        m.forEach { (d, ms) -> if (ms > 0) Store.setSnap(d, maxOf(ms, Store.snapMs(d))) }
        if (Store.baseline() < 0) {
            val past = m.filterKeys { it < today }.values.filter { it > 0 }
            if (past.size >= 3) Store.setBaseline(past.average().toLong(), today)
        }
    }

    fun reclaimed(): Reclaim? {
        val b = Store.baseline(); if (b <= 0) return null
        val from = Store.baseFrom() ?: return null
        val today = LocalDate.now()
        val vals = (0..6).map { today.minusDays(it.toLong()) }.filter { !it.isBefore(from) }.map { Store.snapMs(it) }.filter { it > 0 }
        if (vals.size < 2) return null
        val avg = vals.average().toLong()
        val per = (b - avg).coerceAtLeast(0L)
        return Reclaim(per * vals.size / 60000, ((b - avg) * 100 / b).toInt().coerceAtLeast(0), vals.size, (b / 60000).toInt(), (avg / 60000).toInt())
    }
}
