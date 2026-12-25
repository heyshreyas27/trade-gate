package com.heyshreyas.tradegate

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Full-screen rules checklist shown over the broker app. done(true) = place the order. */
class ChecklistOverlay(
    private val ctx: Context,
    private val wm: WindowManager,
    private val prefs: Prefs,
    private val button: String,
    private val app: String,
    private val done: (Boolean) -> Unit
) {
    private val p = Palette(ctx)
    private val handler = Handler(Looper.getMainLooper())
    private var root: FrameLayout? = null
    private var finished = false

    private val quick = prefs.quickMode
    private val rules = if (quick) prefs.quickRules else prefs.rules
    private val ticked = BooleanArray(rules.size)
    private var secs = maxOf(0, if (quick) prefs.quickDelaySeconds else prefs.delaySeconds)

    private lateinit var go: TextView
    private lateinit var progressFill: View
    private lateinit var progressRest: View

    fun show(params: WindowManager.LayoutParams) {
        val frame = object : FrameLayout(ctx) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    finish(false); return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        frame.setBackgroundColor(0xA6000000.toInt())
        frame.isClickable = true
        frame.isFocusableInTouchMode = true

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = ctx.rounded(p.panel, 20, p.line)
            setPadding(ctx.dp(20), ctx.dp(18), ctx.dp(20), ctx.dp(16))
        }
        val scroll = ScrollView(ctx).apply { isFillViewport = false; addView(card) }
        frame.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER).apply {
            setMargins(ctx.dp(16), ctx.dp(40), ctx.dp(16), ctx.dp(40))
        })

        val max = prefs.maxTradesPerDay
        val taken = prefs.takenToday()
        if (taken >= max) buildLimit(card, taken, max) else buildChecklist(card, taken, max)

        root = frame
        wm.addView(frame, params)
        frame.requestFocus()
    }

    fun dismiss() = finish(false, record = false)

    private fun finish(confirmed: Boolean, record: Boolean = true) {
        if (finished) return
        finished = true
        handler.removeCallbacksAndMessages(null)
        root?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        root = null
        if (record) done(confirmed)
    }

    // ---------- daily limit ----------

    private fun buildLimit(card: LinearLayout, taken: Int, max: Int) {
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.addView(ctx.label("✋", 40f, p.text).apply { gravity = Gravity.CENTER })
        card.addView(ctx.label("Daily limit reached", 18f, p.text, true).apply {
            gravity = Gravity.CENTER; setPadding(0, ctx.dp(10), 0, 0)
        })
        val more = if (prefs.raisedToday || max >= Prefs.MAX_LIMIT) " You've used today's limit change."
            else " If you really need to, you can raise your limit once today in the Trade Gate app."
        card.addView(ctx.label("You've taken $taken of $max trades today. The best trade now is no trade.$more", 14f, p.muted).apply {
            gravity = Gravity.CENTER; setPadding(0, ctx.dp(8), 0, ctx.dp(18))
        })
        card.addView(primaryButton("Close").apply { setOnClickListener { finish(false) } }, fullWidth())

        // A failed order shouldn't lock the user out: any of today's trades can be removed (3 a day).
        val trades = prefs.todayTrades()
        if (prefs.removalsLeftToday > 0 && trades.isNotEmpty()) {
            card.addView(ctx.label("A trade didn't go through? Remove it:", 13f, p.muted).apply {
                gravity = Gravity.CENTER; setPadding(0, ctx.dp(18), 0, ctx.dp(6))
            }, fullWidth())
            trades.reversed().take(6).forEach { (idx, t) ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ctx.rounded(p.card, 10)
                    setPadding(ctx.dp(12), ctx.dp(8), ctx.dp(8), ctx.dp(8))
                }
                row.addView(ctx.label(prefs.describe(t), 13f, p.text), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                row.addView(ctx.label("Remove", 13f, p.accent, true).apply {
                    setPadding(ctx.dp(10), ctx.dp(6), ctx.dp(6), ctx.dp(6))
                    setOnClickListener {
                        if (prefs.removeTradeAt(idx)) {
                            card.removeAllViews()
                            card.gravity = Gravity.NO_GRAVITY
                            val taken = prefs.takenToday(); val max = prefs.maxTradesPerDay
                            if (taken >= max) buildLimit(card, taken, max) else buildChecklist(card, taken, max)
                        }
                    }
                })
                card.addView(row, fullWidth().apply { bottomMargin = ctx.dp(6) })
            }
            card.addView(ctx.label("${prefs.removalsLeftToday} removal(s) left today", 12f, p.muted).apply {
                gravity = Gravity.CENTER
            }, fullWidth())
        }
    }

    // ---------- checklist ----------

    private fun buildChecklist(card: LinearLayout, taken: Int, max: Int) {
        val side = when {
            button.startsWith("BUY") || button.startsWith("LONG") -> Triple(p.ok, p.okBg, "buy")
            button.startsWith("SELL") || button.startsWith("SHORT") -> Triple(p.danger, p.dangerBg, "sell")
            else -> Triple(p.muted, p.cardHi, "other")
        }

        // Title row
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(ctx.label(if (quick) "Quick check" else "Pre-trade check", 18f, p.text, true),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        head.addView(ctx.label(button.take(24), 12f, side.first, true).apply {
            background = ctx.rounded(side.second, 99)
            setPadding(ctx.dp(10), ctx.dp(3), ctx.dp(10), ctx.dp(3))
        })
        card.addView(head)
        card.addView(ctx.label("Confirm every rule before this order goes to $app.", 13f, p.muted).apply {
            setPadding(0, ctx.dp(4), 0, ctx.dp(12))
        })

        // Progress bar
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ctx.rounded(p.cardHi, 99)
        }
        progressFill = View(ctx).apply { background = ctx.rounded(p.accent, 99) }
        progressRest = View(ctx)
        bar.addView(progressFill, LinearLayout.LayoutParams(0, MATCH_PARENT, 0f))
        bar.addView(progressRest, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        card.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, ctx.dp(4)).apply { bottomMargin = ctx.dp(14) })

        // Rules
        rules.forEachIndexed { i, text -> card.addView(ruleRow(i, text), fullWidth().apply { bottomMargin = ctx.dp(6) }) }

        // Confirm + skip
        go = primaryButton("")
        go.setOnClickListener { if (ready()) finish(true) }
        card.addView(go, fullWidth().apply { topMargin = ctx.dp(10) })
        card.addView(ctx.label("Skip this trade", 14f, p.muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ctx.dp(12), 0, ctx.dp(8))
            setOnClickListener { finish(false) }
        }, fullWidth())

        // Stats
        val meta = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        meta.addView(ctx.label("Trades today: $taken / $max", 12f, p.muted),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        meta.addView(ctx.label("Skipped today: ${prefs.skippedToday()}", 12f, p.muted))
        card.addView(meta, fullWidth().apply { topMargin = ctx.dp(4) })

        update()
        if (secs > 0) handler.postDelayed(object : Runnable {
            override fun run() {
                secs--
                update()
                if (secs > 0) handler.postDelayed(this, 1000)
            }
        }, 1000)
    }

    private fun ruleRow(i: Int, text: String): View {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), ctx.dp(12), ctx.dp(12), ctx.dp(12))
            minimumHeight = ctx.dp(52)
        }
        val tick = ctx.label("", 13f, 0xFFFFFFFF.toInt(), true).apply { gravity = Gravity.CENTER }
        row.addView(tick, LinearLayout.LayoutParams(ctx.dp(22), ctx.dp(22)).apply { rightMargin = ctx.dp(12) })
        row.addView(ctx.label(text, 15f, p.text), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        fun paint() {
            row.background = ctx.rounded(if (ticked[i]) p.okBg else p.card, 12)
            tick.background = if (ticked[i]) ctx.rounded(p.ok, 6) else ctx.rounded(0, 6, p.muted, 2)
            tick.text = if (ticked[i]) "✓" else ""
            row.contentDescription = (if (ticked[i]) "Confirmed: " else "Not confirmed: ") + text
        }
        paint()
        row.setOnClickListener {
            ticked[i] = !ticked[i]
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            paint()
            update()
        }
        return row
    }

    private fun ready() = ticked.all { it } && secs <= 0

    private fun update() {
        val doneCount = ticked.count { it }
        val left = rules.size - doneCount
        (progressFill.layoutParams as LinearLayout.LayoutParams).weight = doneCount.toFloat()
        (progressRest.layoutParams as LinearLayout.LayoutParams).weight = left.toFloat()
        progressFill.background = ctx.rounded(if (left == 0) p.ok else p.accent, 99)
        progressFill.requestLayout()

        val ok = ready()
        go.isEnabled = ok
        go.background = ctx.rounded(if (ok) p.accent else p.cardHi, 12)
        go.setTextColor(if (ok) 0xFFFFFFFF.toInt() else p.muted)
        go.text = when {
            left > 0 -> "Confirm $left more rule" + (if (left == 1) "" else "s")
            secs > 0 -> "Take a breath… ${secs}s"
            else -> "Confirm & place order"
        }
    }

    private fun primaryButton(text: String) = ctx.label(text, 16f, 0xFFFFFFFF.toInt(), true).apply {
        gravity = Gravity.CENTER
        background = ctx.rounded(p.accent, 12)
        setPadding(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14))
        minimumHeight = ctx.dp(50)
    }

    private fun fullWidth() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
}
