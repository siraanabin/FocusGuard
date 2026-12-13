package com.focusguard

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Mode { FULL, APP }

/** days: 1 = Monday ... 7 = Sunday */
data class Schedule(
    val id: String,
    val name: String,
    val startMin: Int,
    val durMin: Int,
    val days: Set<Int>,
    val mode: Mode,
    val profile: String,
    val note: String,
    val enabled: Boolean,
    val pend: Pending? = null
)

/** A loosening change waits 24h before it takes effect. action = "edit" or "delete". */
data class Pending(val at: Long, val action: String, val to: Schedule?)

object Fmt {
    fun dur(m: Int) = "%02dh %02dm".format(m / 60, m % 60)
    fun durShort(m: Int) = if (m % 60 == 0) "${m / 60}h" else if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m"
    fun clock(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    fun minOfDay(m: Int): String = java.time.LocalTime.of(m / 60, m % 60).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))
    fun timer(ms: Long): String { val s = ms / 1000; return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) }
    val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")
}

/** The 24-hour free-time rule: in any rolling 24h window at least 2h must stay unlocked. */
object Rules {
    private const val WEEK = 10080
    const val MAX_LOCKED_24H = 1320

    fun grid(list: List<Schedule>): BooleanArray {
        val g = BooleanArray(WEEK)
        for (s in list) if (s.enabled) for (d in s.days) {
            val base = (d - 1) * 1440 + s.startMin
            for (i in 0 until s.durMin) g[(base + i) % WEEK] = true
        }
        return g
    }

    /** returns (max locked minutes in any rolling 24h window, window start minute-of-week) */
    fun worst(list: List<Schedule>): Pair<Int, Int> {
        val g = grid(list)
        val pre = IntArray(2 * WEEK + 1)
        for (i in 0 until 2 * WEEK) pre[i + 1] = pre[i] + (if (g[i % WEEK]) 1 else 0)
        var best = 0; var at = 0
        for (i in 0 until WEEK) { val c = pre[i + 1440] - pre[i]; if (c > best) { best = c; at = i } }
        return best to at
    }

    /** true if [new] locks less than [old] (shorter, fewer days, disabled, or Full -> App) */
    fun loosens(old: Schedule, new: Schedule): Boolean {
        if (!old.enabled) return false
        if (!new.enabled) return true
        if (old.mode == Mode.FULL && new.mode == Mode.APP) return true
        val a = grid(listOf(old)); val b = grid(listOf(new))
        for (i in a.indices) if (a[i] && !b[i]) return true
        return false
    }

    fun valid(list: List<Schedule>) = worst(list).first <= MAX_LOCKED_24H

    fun errorText(list: List<Schedule>): String {
        val (locked, at) = worst(list)
        val free = 1440 - locked
        val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        return "This would leave only ${Fmt.durShort(free)} unlocked in a 24h window starting ${dayNames[at / 1440]} ${Fmt.minOfDay(at % 1440)}. Keep at least 2h free."
    }

    /** shorten [target] in 5-minute steps until the whole set is valid; null if impossible */
    fun autoFix(others: List<Schedule>, target: Schedule): Schedule? {
        var d = target.durMin
        while (d >= 15) {
            val t = target.copy(durMin = d)
            if (valid(others + t)) return t
            d -= 5
        }
        return null
    }
}
