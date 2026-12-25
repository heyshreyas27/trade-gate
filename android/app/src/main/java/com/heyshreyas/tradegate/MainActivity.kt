package com.heyshreyas.tradegate

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var p: Palette
    private lateinit var content: LinearLayout
    private var showAllApps = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        p = Palette(this)
        if (!prefs.packagesChosen) prefs.packages = detectBrokerApps()

        val scroll = ScrollView(this).apply { setBackgroundColor(p.bg); isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        scroll.addView(content)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                top = i.top; bottom = i.bottom
            } else {
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            v.setPadding(0, top, 0, bottom)
            insets
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        content.removeAllViews()
        header()
        statusCard()
        statsCard()
        appsCard()
        modeCard()
        rulesCard("Full checklist rules", "Every rule must be ticked before the order is placed.",
            { prefs.rules }, { prefs.rules = it })
        rulesCard("Quick checklist rules", "Keep it to 2–4 rules you can tick in a second.",
            { prefs.quickRules }, { prefs.quickRules = it })
        advancedCard()
        if (BuildConfig.DEBUG) developerCard()
        content.addView(label(
            "Trade Gate reads only button labels in the apps you choose. Your rules and log stay on this phone. Nothing is sent anywhere.",
            12f, p.muted
        ).apply { setPadding(dp(4), dp(8), dp(4), 0) })
    }

    // ---------- building blocks ----------

    private fun panel(title: String, desc: String? = null): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(p.panel, 16, p.line)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        box.addView(label(title, 16f, p.text, true))
        if (desc != null) box.addView(label(desc, 13f, p.muted).apply { setPadding(0, dp(2), 0, dp(12)) })
        content.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) })
        return box
    }

    private fun input(text: String, numeric: Boolean = false, multiline: Boolean = false) = EditText(this).apply {
        setText(text)
        setTextColor(p.text)
        setHintTextColor(p.muted)
        textSize = 15f
        background = rounded(p.card, 10, p.line)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        inputType = when {
            numeric -> InputType.TYPE_CLASS_NUMBER
            multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        if (multiline) { minLines = 4; gravity = Gravity.TOP }
    }

    private fun onChange(e: EditText, f: (String) -> Unit) = e.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) = f(s?.toString() ?: "")
    })

    private fun button(text: String, primary: Boolean) = label(text, 14f, if (primary) 0xFFFFFFFF.toInt() else p.text, true).apply {
        gravity = Gravity.CENTER
        background = if (primary) rounded(p.accent, 10) else rounded(p.card, 10, p.line)
        setPadding(dp(14), dp(10), dp(14), dp(10))
    }

    // ---------- sections ----------

    private fun header() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(ImageView(this).apply { setImageResource(R.mipmap.ic_launcher) },
            LinearLayout.LayoutParams(dp(44), dp(44)).apply { rightMargin = dp(12) })
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label("Trade Gate", 22f, p.text, true))
        col.addView(label("Your rules, before every order.", 13f, p.muted))
        row.addView(col)
        content.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(16) })
    }

    private fun isServiceOn(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(this, GateService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    private fun statusCard() {
        val on = isServiceOn()
        val box = panel(if (on) "● Gate is on" else "● Gate is off")
        (box.getChildAt(0) as TextView).setTextColor(if (on) p.ok else p.danger)
        box.addView(label(
            if (on) "Order buttons in your broker apps are covered. Tap a covered button to see your checklist."
            else "Turn on Trade Gate in Accessibility settings so it can cover Buy/Sell buttons in your broker apps.",
            13f, p.muted
        ).apply { setPadding(0, dp(4), 0, if (on) 0 else dp(12)) })
        if (!on) box.addView(button("Turn on", true).apply { setOnClickListener { showDisclosure() } },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun showDisclosure() {
        AlertDialog.Builder(this)
            .setTitle("Allow Trade Gate to see broker screens")
            .setMessage(
                "Trade Gate uses Android's Accessibility service to find the Buy, Sell, Long and Short buttons in the broker apps you selected, cover them, and tap them for you after you tick your rules.\n\n" +
                    "It reads only button labels in those apps. It never reads your order details, balances or logins, and nothing leaves your phone.\n\n" +
                    "Next: tap Installed apps (or Downloaded apps) → Trade Gate → turn it on.\n\n" +
                    "If Android says it's a restricted setting: open App info for Trade Gate, tap ⋮ (top right) → Allow restricted settings, then try again."
            )
            .setPositiveButton("Open settings") { _, _ -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            .setNeutralButton("App info") { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(android.net.Uri.parse("package:$packageName")))
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun statsCard() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun tile(n: Int, text: String, end: Boolean) {
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(p.panel, 14, p.line)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }
            t.addView(label("$n", 24f, p.text, true))
            t.addView(label(text, 12f, p.muted))
            row.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (!end) rightMargin = dp(10) })
        }
        val max = prefs.maxTradesPerDay
        tile(prefs.takenToday(), "Taken today (limit $max)", false)
        tile(prefs.skippedToday(), "Skipped today", true)
        content.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) })

        // Today's trades: any of them can be removed if the order didn't go through (3 a day).
        val trades = prefs.todayTrades()
        if (trades.isNotEmpty()) {
            val left = prefs.removalsLeftToday
            val box = panel("Today's trades",
                if (left > 0) "If an order failed or was rejected, remove it so it doesn't count. $left removal(s) left today."
                else "You've used today's ${Prefs.REMOVALS_PER_DAY} removals. They reset tomorrow.")
            trades.reversed().forEach { (idx, t) ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(4), 0, dp(4))
                }
                row.addView(label(prefs.describe(t), 14f, p.text), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                if (left > 0) row.addView(button("Didn't go through", false).apply {
                    setOnClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setTitle("Remove this trade?")
                            .setMessage("${prefs.describe(t)} will no longer count toward today's limit. ${left - 1} removal(s) will be left today.")
                            .setPositiveButton("Remove") { _, _ -> prefs.removeTradeAt(idx); render() }
                            .setNegativeButton("Keep", null)
                            .show()
                    }
                })
                box.addView(row)
            }
        }
    }

    private fun launcherApps(): List<ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName }
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase() }
    }

    private fun isKnownBroker(label: String) = Defaults.knownApps.any { label.lowercase().contains(it) }

    private fun detectBrokerApps(): Set<String> =
        launcherApps().filter { isKnownBroker(it.loadLabel(packageManager).toString()) }
            .map { it.activityInfo.packageName }.toSet()

    private fun appsCard() {
        val box = panel("Broker apps", "The gate covers order buttons only in the apps ticked here.")
        val chosen = prefs.packages.toMutableSet()
        val all = launcherApps()
        val list = if (showAllApps) all else all.filter {
            it.activityInfo.packageName in chosen || isKnownBroker(it.loadLabel(packageManager).toString())
        }
        if (list.isEmpty()) box.addView(label("No broker apps found. Tap “Show all apps” to pick yours.", 13f, p.muted))
        for (ri in list) {
            val pkg = ri.activityInfo.packageName
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }
            row.addView(ImageView(this).apply { setImageDrawable(ri.loadIcon(packageManager)) },
                LinearLayout.LayoutParams(dp(32), dp(32)).apply { rightMargin = dp(12) })
            row.addView(label(ri.loadLabel(packageManager).toString(), 15f, p.text), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            val cb = CheckBox(this).apply {
                isChecked = pkg in chosen
                buttonTintList = android.content.res.ColorStateList.valueOf(p.accent)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) chosen.add(pkg) else chosen.remove(pkg)
                    prefs.packages = chosen
                }
            }
            row.addView(cb)
            row.setOnClickListener { cb.isChecked = !cb.isChecked }
            box.addView(row)
        }
        box.addView(button(if (showAllApps) "Show broker apps only" else "Show all apps (${all.size})", false).apply {
            setOnClickListener { showAllApps = !showAllApps; render() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
    }

    private fun modeCard() {
        val box = panel("Checklist mode", "Full for normal trading. Quick for scalping when seconds matter.")
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(p.card, 10, p.line)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        fun option(text: String, quick: Boolean) {
            val on = prefs.quickMode == quick
            seg.addView(label(text, 14f, if (on) p.text else p.muted, true).apply {
                gravity = Gravity.CENTER
                background = if (on) rounded(p.panel, 8) else null
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { prefs.quickMode = quick; render() }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        option("Full", false)
        option("Quick", true)
        box.addView(seg, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(14) })

        fun number(title: String, value: Int, set: (Int) -> Unit) {
            box.addView(label(title, 12f, p.muted).apply { setPadding(0, 0, 0, dp(4)) })
            val e = input("$value", numeric = true)
            onChange(e) { set((it.toIntOrNull() ?: 0).coerceIn(0, 500)) }
            box.addView(e, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(10) })
        }
        number("Full mode wait (seconds)", prefs.delaySeconds) { prefs.delaySeconds = it }
        number("Quick mode wait (seconds)", prefs.quickDelaySeconds) { prefs.quickDelaySeconds = it }
        limitRow(box)
    }

    /** Daily limit: 1..10. Lower any time; raise once a day, via a dialog (not a live text box). */
    private fun limitRow(box: LinearLayout) {
        box.addView(label("Max trades per day", 12f, p.muted).apply { setPadding(0, 0, 0, dp(4)) })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(p.card, 10, p.line)
            setPadding(dp(12), dp(8), dp(8), dp(8))
        }
        val note = if (prefs.raisedToday) "Raised today · lower any time" else "Raise once a day · lower any time"
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(label("${prefs.maxTradesPerDay} trades", 15f, p.text, true))
        col.addView(label(note, 12f, p.muted))
        row.addView(col, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(button("Change", false).apply { setOnClickListener { showLimitDialog() } })
        box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun showLimitDialog() {
        val cur = prefs.maxTradesPerDay
        val canRaise = !prefs.raisedToday && cur < Prefs.MAX_LIMIT
        val options = (1..Prefs.MAX_LIMIT).filter { canRaise || it <= cur }
        val labels = options.map { n ->
            when {
                n == cur -> "$n trades (current)"
                n > cur -> "$n trades  ↑ uses today's raise"
                else -> "$n trades"
            }
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(if (prefs.raisedToday) "Max trades per day (raised today: lower only)" else "Max trades per day")
            .setSingleChoiceItems(labels, options.indexOf(cur)) { dialog, which ->
                val n = options[which]
                dialog.dismiss()
                if (n > cur) {
                    AlertDialog.Builder(this)
                        .setTitle("Raise to $n trades today?")
                        .setMessage("You can raise your limit only once a day. After this, it's locked until tomorrow. Lowering it is always allowed.")
                        .setPositiveButton("Raise to $n") { _, _ -> applyLimit(n) }
                        .setNegativeButton("Keep $cur", null)
                        .show()
                } else applyLimit(n)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun applyLimit(n: Int) {
        val err = prefs.changeLimit(n)
        if (err != null) AlertDialog.Builder(this).setMessage(err).setPositiveButton("OK", null).show()
        render()
    }

    private fun rulesCard(title: String, desc: String, get: () -> List<String>, set: (List<String>) -> Unit) {
        val box = panel(title, desc)
        val fields = mutableListOf<EditText>()
        val rules = get()
        rules.forEachIndexed { i, rule ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(label("${i + 1}", 12f, p.muted).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(22), WRAP_CONTENT))
            val e = input(rule)
            fields.add(e)
            onChange(e) { set(fields.map { it.text.toString() }) }
            row.addView(e, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            row.addView(label("✕", 16f, p.muted).apply {
                gravity = Gravity.CENTER
                contentDescription = "Remove rule ${i + 1}"
                setOnClickListener {
                    if (rules.size <= 1) return@setOnClickListener
                    set(rules.filterIndexed { j, _ -> j != i }); render()
                }
            }, LinearLayout.LayoutParams(dp(40), dp(44)))
            box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6) })
        }
        box.addView(button("+ Add rule", false).apply {
            setOnClickListener {
                set(get() + "New rule")
                render()
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(4) })
    }

    /** Shown only in debug builds (installed from the laptop). Release builds don't include it. */
    private fun developerCard() {
        val box = panel("Developer tools", "Only in builds installed from your laptop. Normal users never see this.")
        box.addView(button("Reset today's trades, skips and limit lock", false).apply {
            setTextColor(p.danger)
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Reset today?")
                    .setMessage("Clears today's trades, skipped count, removals and the once-a-day limit raise. Rules, apps and settings are kept.")
                    .setPositiveButton("Reset") { _, _ -> prefs.resetToday(); render() }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun advancedCard() {
        val box = panel("Button words", "Buttons whose text is exactly one of these, or starts with it, get covered. Keep exit / square-off buttons out so you can always exit fast.")
        val e = input(prefs.triggers.joinToString("\n"), multiline = true)
        onChange(e) { txt -> prefs.triggers = txt.split("\n") }
        box.addView(e, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        box.addView(View(this), LinearLayout.LayoutParams(MATCH_PARENT, dp(1)))
    }
}
