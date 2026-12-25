package com.heyshreyas.tradegate

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Defaults {
    val rules = listOf(
        "This setup is in my written playbook",
        "Higher timeframe trend agrees with this trade",
        "Stop loss is decided before entry",
        "Position size is within my risk limit",
        "I'm not chasing a move that already ran (no FOMO)",
        "I'm not revenge trading after a loss"
    )
    val quickRules = listOf(
        "Stop loss is decided",
        "Not chasing (no FOMO)",
        "Not revenge trading"
    )
    val triggers = listOf(
        "buy", "sell", "long", "short",
        "buy / long", "sell / short",
        "place order", "place buy order", "place sell order",
        "submit order", "confirm order", "buy now", "sell now",
        "swipe to buy", "swipe to sell", "slide to buy", "slide to sell"
    )

    /** Words in an app's name that mark it as a likely broker / exchange app (pre-selected on first run). */
    val knownApps = listOf(
        "dhan", "kite", "zerodha", "groww", "upstox", "angel", "delta", "tradingview", "fyers",
        "5paisa", "icici", "sharekhan", "motilal", "kotak", "paytm money", "binance", "coindcx",
        "wazirx", "mudrex", "bybit", "kucoin", "sensibull", "dhan"
    )
}

/** All settings and the activity log, stored only on this phone. */
class Prefs(ctx: Context) {
    val sp: SharedPreferences = ctx.getSharedPreferences("tradegate", Context.MODE_PRIVATE)

    var rules: List<String>
        get() = list("rules", Defaults.rules)
        set(v) = putList("rules", v)
    var quickRules: List<String>
        get() = list("quickRules", Defaults.quickRules)
        set(v) = putList("quickRules", v)
    var triggers: List<String>
        get() = list("triggers", Defaults.triggers)
        set(v) = putList("triggers", v)

    var quickMode: Boolean
        get() = sp.getBoolean("quickMode", false)
        set(v) = sp.edit().putBoolean("quickMode", v).apply()
    var delaySeconds: Int
        get() = sp.getInt("delaySeconds", 5)
        set(v) = sp.edit().putInt("delaySeconds", v).apply()
    var quickDelaySeconds: Int
        get() = sp.getInt("quickDelaySeconds", 2)
        set(v) = sp.edit().putInt("quickDelaySeconds", v).apply()
    /** Always 1..MAX_LIMIT. Use changeLimit() to change it, so the once-a-day raise rule applies. */
    val maxTradesPerDay: Int
        get() = sp.getInt("maxTradesPerDay", 5).coerceIn(1, MAX_LIMIT)

    val raisedToday: Boolean get() = sp.getBoolean("limitRaised_" + today(), false)

    /**
     * Lowering the daily limit is always allowed. Raising it is allowed once per day, never above
     * MAX_LIMIT. Returns null on success, or a message saying why not.
     */
    fun changeLimit(newLimit: Int): String? {
        if (newLimit < 1) return "The limit must be at least 1 trade a day."
        if (newLimit > MAX_LIMIT) return "The limit can't be more than $MAX_LIMIT trades a day."
        val cur = maxTradesPerDay
        if (newLimit == cur) return null
        if (newLimit > cur) {
            if (raisedToday) return "You've already raised your limit today. You can raise it again tomorrow."
            sp.edit().putInt("maxTradesPerDay", newLimit).putBoolean("limitRaised_" + today(), true).apply()
        } else {
            sp.edit().putInt("maxTradesPerDay", newLimit).apply()
        }
        return null
    }

    companion object {
        const val MAX_LIMIT = 10
        const val REMOVALS_PER_DAY = 3
    }

    var packages: Set<String>
        get() = sp.getStringSet("packages", null)?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("packages", HashSet(v)).putBoolean("packagesChosen", true).apply()
    val packagesChosen: Boolean get() = sp.getBoolean("packagesChosen", false)

    private fun list(key: String, def: List<String>): List<String> =
        sp.getString(key, null)?.split("\n")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: def

    private fun putList(key: String, v: List<String>) =
        sp.edit().putString(key, v.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")).apply()

    // ---------- activity ----------
    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun log(): JSONArray = try { JSONArray(sp.getString("log", "[]")) } catch (e: Exception) { JSONArray() }

    fun takenToday(): Int {
        val l = log(); val d = today(); var n = 0
        for (i in 0 until l.length()) if (l.optJSONObject(i)?.optString("date") == d) n++
        return n
    }

    fun addTrade(app: String, button: String) {
        val l = log()
        l.put(JSONObject()
            .put("date", today())
            .put("time", SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()))
            .put("app", app)
            .put("button", button)
            .put("mode", if (quickMode) "quick" else "full")
            .put("ts", System.currentTimeMillis()))
        val keep = JSONArray()
        for (i in maxOf(0, l.length() - 3000) until l.length()) keep.put(l.get(i))
        sp.edit().putString("log", keep.toString()).apply()
    }

    // ---------- removing trades that didn't go through ----------
    // Trade Gate can't see whether the broker accepted an order, so any of today's trades can be
    // removed: at most REMOVALS_PER_DAY times a day. Past days are never changed.

    val removalsLeftToday: Int get() = REMOVALS_PER_DAY - sp.getInt("removed_" + today(), 0)

    /** Today's trades with their position in the log, oldest first. */
    fun todayTrades(): List<Pair<Int, JSONObject>> {
        val l = log(); val d = today()
        return (0 until l.length()).mapNotNull { i ->
            l.optJSONObject(i)?.takeIf { it.optString("date") == d }?.let { i to it }
        }
    }

    fun removeTradeAt(index: Int): Boolean {
        if (removalsLeftToday <= 0) return false
        val l = log()
        val t = l.optJSONObject(index) ?: return false
        if (t.optString("date") != today()) return false
        val keep = JSONArray()
        for (i in 0 until l.length()) if (i != index) keep.put(l.get(i))
        sp.edit().putString("log", keep.toString())
            .putInt("removed_" + today(), sp.getInt("removed_" + today(), 0) + 1).apply()
        return true
    }

    fun describe(t: JSONObject): String =
        "${t.optString("button")} in ${t.optString("app")} at ${t.optString("time").take(5)}"

    /** Developer builds only: wipe today's trades, skips, removals and the limit-raise lock. */
    fun resetToday() {
        val d = today()
        val l = log()
        val keep = JSONArray()
        for (i in 0 until l.length()) l.optJSONObject(i)?.let { if (it.optString("date") != d) keep.put(it) }
        sp.edit().putString("log", keep.toString())
            .remove("skip_$d").remove("removed_$d").remove("limitRaised_$d").apply()
    }

    fun skippedToday(): Int = sp.getInt("skip_" + today(), 0)
    fun addSkip() = sp.edit().putInt("skip_" + today(), skippedToday() + 1).apply()
}
