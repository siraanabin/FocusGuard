package com.focusguard

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields

object Store {
    private lateinit var sp: SharedPreferences
    var rev by mutableIntStateOf(0)
        private set

    fun init(c: Context) { if (!::sp.isInitialized) sp = c.applicationContext.getSharedPreferences("fg", Context.MODE_PRIVATE) }
    fun touch() { rev++ }

    /** Whole-app backup as JSON: every preference with its type. */
    fun backupJson(): String {
        val root = JSONObject().put("app", "FocusGuard").put("backup", 1)
        val data = JSONObject()
        for ((k, v) in sp.all) {
            val e = JSONObject()
            when (v) {
                is String -> e.put("t", "s").put("v", v)
                is Boolean -> e.put("t", "b").put("v", v)
                is Int -> e.put("t", "i").put("v", v)
                is Long -> e.put("t", "l").put("v", v)
                is Float -> e.put("t", "f").put("v", v.toDouble())
                is Set<*> -> e.put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> continue
            }
            data.put(k, e)
        }
        return root.put("data", data).toString(2)
    }

    fun restoreJson(text: String): Boolean {
        return try {
            val root = JSONObject(text)
            if (root.optString("app") != "FocusGuard") return false
            val data = root.getJSONObject("data")
            val ed = sp.edit().clear()
            for (k in data.keys()) {
                val e = data.getJSONObject(k)
                when (e.getString("t")) {
                    "s" -> ed.putString(k, e.getString("v"))
                    "b" -> ed.putBoolean(k, e.getBoolean("v"))
                    "i" -> ed.putInt(k, e.getInt("v"))
                    "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                    "set" -> {
                        val arr = e.getJSONArray("v"); val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.getString(i))
                        ed.putStringSet(k, set)
                    }
                }
            }
            ed.apply(); touch(); true
        } catch (_: Exception) { false }
    }

    val DEFAULT_PROFILES = listOf("Deep Work", "Social Detox", "Sleep Mode")
    val PROFILES: List<String> get() = profiles()
    fun profiles(): List<String> {
        val raw = sp.getString("profiles", null)
        return if (raw.isNullOrBlank()) DEFAULT_PROFILES else raw.split("\n").filter { it.isNotBlank() }
    }
    fun addProfile(name: String): Boolean {
        val cur = profiles()
        if (cur.size >= 8 || name.isBlank() || name in cur) return false
        sp.edit().putString("profiles", (cur + name.trim()).joinToString("\n")).apply(); touch(); return true
    }
    fun removeProfile(name: String): Boolean {
        val cur = profiles()
        if (cur.size <= 1 || name !in cur) return false
        sp.edit().putString("profiles", (cur - name).joinToString("\n")).apply()
        if (profile() == name) setProfile((cur - name).first())
        touch(); return true
    }
    fun renameProfile(old: String, new: String): Boolean {
        val cur = profiles(); val n = new.trim()
        if (old !in cur || n.isBlank() || (n != old && n in cur)) return false
        if (n == old) return true
        val e = sp.edit()
        e.putString("profiles", cur.map { if (it == old) n else it }.joinToString("\n"))
        listOf("apps_", "blk_", "wl_").forEach { pre ->
            sp.getStringSet(pre + old, null)?.let { e.putStringSet(pre + n, it) }
            e.remove(pre + old)
        }
        if (profile() == old) e.putString("profile", n)
        if (sessionProfile() == old) e.putString("sProfile", n)
        e.apply(); touch(); return true
    }
    val DEFAULT_APPS = setOf(
        "com.instagram.android", "com.google.android.youtube", "com.zhiliaoapp.musically",
        "com.twitter.android", "com.reddit.frontpage"
    )
    const val CHARSET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    // ---------- session ----------
    fun endWall() = sp.getLong("endWall", 0L)
    fun startMs() = sp.getLong("sStart", 0L)
    fun mode() = Mode.valueOf(sp.getString("sMode", "FULL")!!)
    fun sessionProfile() = sp.getString("sProfile", "Deep Work")!!
    fun note() = sp.getString("sNote", "")!!
    fun undoUntil() = sp.getLong("undoUntil", 0L)

    /** Trust the larger remaining time of wall clock vs. monotonic clock, so changing system time cannot shorten a lock. */
    fun remainingMs(): Long {
        val ew = endWall()
        if (ew == 0L) return 0L
        val a = ew - System.currentTimeMillis()
        val b = sp.getLong("endEl", 0L) - SystemClock.elapsedRealtime()
        return maxOf(0L, maxOf(a, b))
    }
    fun isActive() = endWall() > 0L && remainingMs() > 0L

    fun startSession(mins: Int, mode: Mode, profile: String, note: String, undo: Boolean = true) {
        val now = System.currentTimeMillis(); val ms = mins * 60_000L
        sp.edit().putLong("endWall", now + ms).putLong("endEl", SystemClock.elapsedRealtime() + ms)
            .putLong("sStart", now).putString("sMode", mode.name).putString("sProfile", profile)
            .putString("sNote", note).putLong("undoUntil", if (undo) now + 5000 else 0L)
            .putLong("overrideAt", 0L).apply()
        touch()
    }

    /** upgrade running App Block to Full (phone) Lock, same end time */
    fun upgradeToFull() {
        if (!isActive()) return
        sp.edit().putString("sMode", Mode.FULL.name).apply()
        touch()
    }

    /** extend the running session, never beyond capMin minutes from its start */
    fun extendBy(mins: Int, capMin: Int) {
        val ew = endWall(); if (ew == 0L) return
        val newEw = minOf(ew + mins * 60_000L, startMs() + capMin * 60_000L)
        val d = newEw - ew; if (d <= 0) return
        sp.edit().putLong("endWall", newEw).putLong("endEl", sp.getLong("endEl", 0L) + d).apply()
        touch()
    }

    /** after reboot the monotonic clock restarts */
    fun rebase() {
        val rem = endWall() - System.currentTimeMillis()
        sp.edit().putLong("endEl", SystemClock.elapsedRealtime() + maxOf(0L, rem)).apply()
    }

    fun endSession(completed: Boolean, exitUsed: Boolean = false) {
        val ew = endWall(); if (ew == 0L) return
        val s = startMs()
        val mins = ((minOf(System.currentTimeMillis(), ew) - s) / 60000).toInt()
        if (mins >= 1) addStat(s, mins)
        sp.edit().putLong("endWall", 0L).putLong("endEl", 0L).putLong("overrideAt", 0L)
            .putString("summary", "$mins|$completed|$exitUsed").apply()
        touch()
    }

    fun undo() {
        sp.edit().putLong("endWall", 0L).putLong("endEl", 0L).putLong("undoUntil", 0L).apply(); touch()
    }

    fun summary(): Triple<Int, Boolean, Boolean>? {
        val s = sp.getString("summary", null) ?: return null
        val p = s.split("|"); if (p.size < 3) return null
        return Triple(p[0].toInt(), p[1].toBoolean(), p[2].toBoolean())
    }
    fun clearSummary() { sp.edit().remove("summary").apply(); touch() }

    // ---------- stats ----------
    fun stats(): List<Pair<Long, Int>> {
        val a = JSONArray(sp.getString("stats", "[]"))
        return (0 until a.length()).map { val o = a.getJSONArray(it); o.getLong(0) to o.getInt(1) }
    }
    private fun addStat(s: Long, m: Int) {
        val a = JSONArray(sp.getString("stats", "[]")); a.put(JSONArray().put(s).put(m))
        sp.edit().putString("stats", a.toString()).apply()
    }
    fun lockedLast24h(): Int {
        val cut = System.currentTimeMillis() - 86_400_000L
        return stats().sumOf { (s, m) ->
            val e = s + m * 60000L
            if (e <= cut) 0 else ((e - maxOf(s, cut)) / 60000).toInt()
        }
    }
    fun minutesByDay(): Map<LocalDate, Int> {
        val z = ZoneId.systemDefault(); val map = HashMap<LocalDate, Int>()
        for ((s, m) in stats()) { val d = java.time.Instant.ofEpochMilli(s).atZone(z).toLocalDate(); map[d] = (map[d] ?: 0) + m }
        return map
    }
    fun streak(): Int {
        val by = minutesByDay(); var d = LocalDate.now()
        if ((by[d] ?: 0) < 15) d = d.minusDays(1)
        var n = 0
        while ((by[d] ?: 0) >= 15) { n++; d = d.minusDays(1) }
        return n
    }

    // ---------- exits & override ----------
    private fun weekKey(): String { val d = LocalDate.now(); return "${d.get(IsoFields.WEEK_BASED_YEAR)}-${d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}" }
    fun exitsLeft(): Int {
        val k = weekKey()
        if (sp.getString("exWeek", "") != k) sp.edit().putString("exWeek", k).putInt("exLeft", 1).apply()
        return sp.getInt("exLeft", 1)
    }
    fun useExit() { exitsLeft(); sp.edit().putInt("exLeft", maxOf(0, sp.getInt("exLeft", 1) - 1)).apply(); touch() }
    fun overrideAt() = sp.getLong("overrideAt", 0L)
    fun overrideCode() = sp.getString("ovCode", "")!!
    fun requestOverride() {
        val r = java.security.SecureRandom()
        val code = (1..20).map { CHARSET[r.nextInt(CHARSET.length)] }.joinToString("")
        sp.edit().putLong("overrideAt", System.currentTimeMillis()).putString("ovCode", code).apply(); touch()
    }
    fun clearOverride() { sp.edit().putLong("overrideAt", 0L).apply(); touch() }

    // ---------- profiles / apps ----------
    fun profile() = sp.getString("profile", "Deep Work")!!
    fun setProfile(p: String) { sp.edit().putString("profile", p).apply(); touch() }
    fun apps(p: String): Set<String> = sp.getStringSet("apps_$p", DEFAULT_APPS)!!.toSet()
    fun blocked(p: String): Set<String> = sp.getStringSet("blk_$p", DEFAULT_APPS)!!.toSet()
    fun setApps(p: String, s: Set<String>) { sp.edit().putStringSet("apps_$p", s).apply(); touch() }
    fun setBlocked(p: String, s: Set<String>) { sp.edit().putStringSet("blk_$p", s).apply(); touch() }
    fun whitelist(p: String = profile()): Set<String> =
        (sp.getStringSet("wl_$p", null) ?: sp.getStringSet("wl", emptySet()))!!.toSet()
    fun setWhitelist(s: Set<String>, p: String = profile()) { sp.edit().putStringSet("wl_$p", s).apply(); touch() }
    fun initDefaults(c: Context) {
        if (sp.contains("wl")) return
        val s = HashSet<String>()
        try { (c.getSystemService(android.telecom.TelecomManager::class.java))?.defaultDialerPackage?.let { s.add(it) } } catch (_: Exception) {}
        try { android.provider.Telephony.Sms.getDefaultSmsPackage(c)?.let { s.add(it) } } catch (_: Exception) {}
        try { c.packageManager.getPackageInfo("com.google.android.apps.maps", 0); s.add("com.google.android.apps.maps") } catch (_: Exception) {}
        setWhitelist(s.take(3).toSet())
    }

    // ---------- flags ----------
    private fun delayed(key: String, def: Boolean): Boolean {
        val off = sp.getLong(key + "OffAt", 0L)
        if (off > 0L && System.currentTimeMillis() >= off) sp.edit().putBoolean(key, false).putLong(key + "OffAt", 0L).apply()
        return sp.getBoolean(key, def)
    }
    /** turning ON is instant; turning OFF takes 24h and is refused during a session */
    private fun setDelayed(key: String, b: Boolean, def: Boolean) {
        if (b) sp.edit().putBoolean(key, true).putLong(key + "OffAt", 0L).apply()
        else if (!isActive() && sp.getBoolean(key, def) && sp.getLong(key + "OffAt", 0L) == 0L)
            sp.edit().putLong(key + "OffAt", System.currentTimeMillis() + 86_400_000L).apply()
        touch()
    }
    fun pendingOff(key: String): Long = sp.getLong(key + "OffAt", 0L)
    fun protect() = delayed("protect", true)
    fun setProtect(b: Boolean) = setDelayed("protect", b, true)
    fun guard() = delayed("guard", false)
    fun setGuard(b: Boolean) = setDelayed("guard", b, false)
    fun eye() = sp.getBoolean("eye", true)
    fun setEye(b: Boolean) { sp.edit().putBoolean("eye", b).apply(); touch() }
    var langV by mutableIntStateOf(0)
        private set
    fun lang() = sp.getString("lang", "en")!!
    fun setLang(v: String) { sp.edit().putString("lang", v).apply(); langV++; touch() }
    fun lastTotal() = sp.getInt("lastTotal", 90)
    fun setLastTotal(i: Int) { sp.edit().putInt("lastTotal", i).apply() }
    fun snapMs(d: LocalDate) = sp.getLong("scr_$d", -1L)
    fun setSnap(d: LocalDate, ms: Long) { sp.edit().putLong("scr_$d", ms).apply() }
    fun baseline() = sp.getLong("baseAvg", -1L)
    fun baseFrom(): LocalDate? = sp.getString("baseFrom", null)?.let { LocalDate.parse(it) }
    fun setBaseline(avg: Long, from: LocalDate) { sp.edit().putLong("baseAvg", avg).putString("baseFrom", from.toString()).apply() }
    fun dnd() = sp.getBoolean("dnd", false)
    fun setDnd(b: Boolean) { sp.edit().putBoolean("dnd", b).apply(); touch() }
    fun onboarded() = sp.getBoolean("onboarded", false)
    fun setOnboarded() { sp.edit().putBoolean("onboarded", true).apply(); touch() }
    fun dndApplied() = sp.getBoolean("dndApplied", false)
    fun setDndApplied(b: Boolean) { sp.edit().putBoolean("dndApplied", b).apply() }
    fun prevFilter() = sp.getInt("prevFilter", 1)
    fun setPrevFilter(i: Int) { sp.edit().putInt("prevFilter", i).apply() }

    // ---------- schedules ----------
    private fun toJson(s: Schedule): JSONObject {
        val o = JSONObject().put("id", s.id).put("name", s.name).put("start", s.startMin).put("dur", s.durMin)
            .put("days", s.days.joinToString(",")).put("mode", s.mode.name).put("profile", s.profile)
            .put("note", s.note).put("on", s.enabled)
        val p = s.pend
        if (p != null) {
            val po = JSONObject().put("at", p.at).put("action", p.action)
            if (p.to != null) po.put("to", toJson(p.to))
            o.put("pend", po)
        }
        return o
    }
    private fun fromJson(o: JSONObject): Schedule {
        val po = o.optJSONObject("pend")
        val p = if (po == null) null else Pending(po.getLong("at"), po.getString("action"), po.optJSONObject("to")?.let { fromJson(it) })
        return Schedule(
            o.getString("id"), o.getString("name"), o.getInt("start"), o.getInt("dur"),
            o.getString("days").split(",").filter { x -> x.isNotEmpty() }.map { x -> x.toInt() }.toSet(),
            Mode.valueOf(o.getString("mode")), o.getString("profile"), o.getString("note"), o.getBoolean("on"), p
        )
    }
    private fun writeSchedules(l: List<Schedule>) {
        val a = JSONArray(); l.forEach { a.put(toJson(it)) }
        sp.edit().putString("schedules", a.toString()).apply()
    }
    /** schedules with due 24h-delayed changes applied (does not touch UI state) */
    fun schedules(): List<Schedule> {
        val a = JSONArray(sp.getString("schedules", "[]"))
        val raw = (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        val now = System.currentTimeMillis(); var changed = false
        val out = ArrayList<Schedule>()
        for (s in raw) {
            val p = s.pend
            if (p != null && now >= p.at) { changed = true; val t = p.to; if (p.action == "edit" && t != null) out.add(t.copy(pend = null)) }
            else out.add(s)
        }
        if (changed) writeSchedules(out)
        return out
    }
    fun saveSchedules(l: List<Schedule>) { writeSchedules(l); touch() }
}
