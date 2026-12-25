package com.heyshreyas.tradegate

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Watches the broker apps the user picked. Wherever a Buy / Sell / Long / Short style button is on
 * screen, it places a transparent "shield" over it. Tapping the shield opens the rules checklist;
 * after every rule is ticked, the shield steps aside and the real button is tapped for the user.
 *
 * Android does not let an accessibility service cancel a tap, which is why the shield sits on top
 * of the button instead.
 */
class GateService : AccessibilityService() {

    companion object { const val PASS_MS = 45_000L }

    data class Target(val bounds: Rect, val label: String, val pkg: String)

    private lateinit var prefs: Prefs
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val shields = mutableListOf<View>()
    private var shown: List<Target> = emptyList()
    private var checklist: ChecklistOverlay? = null
    private var passUntil = 0L
    private var passPkg: String? = null
    private var noButtonsSince = 0L

    private fun endPass() { passPkg = null; passUntil = 0L; noButtonsSince = 0L }
    private var lastScan = 0L
    private var scanPending = false

    override fun onServiceConnected() {
        prefs = Prefs(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        requestScan()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!::prefs.isInitialized || event == null) return
        if (event.packageName?.toString() == packageName) return
        when (event.eventType) {
            // Screen switch, back, or scroll: the button may have moved or gone, so look again sooner.
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> requestScan(fast = true)
            else -> requestScan()
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        clearShields()
        checklist?.dismiss()
        super.onDestroy()
    }

    // ---------- scanning ----------

    private val scanRunnable = Runnable {
        scanPending = false
        lastScan = SystemClock.uptimeMillis()
        scan()
    }

    /**
     * Price ticks fire many events a second, so scans are throttled (max ~7 per second).
     * fast = a screen switch / back / scroll: scan within 50 ms instead.
     */
    private fun requestScan(fast: Boolean = false) {
        val throttle = maxOf(0L, 150L - (SystemClock.uptimeMillis() - lastScan))
        val wait = if (fast) minOf(throttle, 50L) else throttle
        if (scanPending) {
            if (!fast) return
            handler.removeCallbacks(scanRunnable)
        }
        scanPending = true
        handler.postDelayed(scanRunnable, wait)
    }

    private fun scan() {
        if (checklist != null) return
        val root = try { rootInActiveWindow } catch (e: Exception) { null }
        val pkg = root?.packageName?.toString()
        if (root == null || pkg == null || pkg !in prefs.packages) { clearShields(); return }
        val found = mutableListOf<Pair<Target, AccessibilityNodeInfo>>()
        walk(root, 0, prefs.triggers.map { it.lowercase() }, pkg, found)
        // One checklist covers one trade: after a confirm, the order screen's final button isn't gated
        // again. The pass ends after PASS_MS, or as soon as no order button has been on screen for
        // ~1 s (the user left the order screens), so the next stock asks again.
        if (pkg == passPkg && SystemClock.uptimeMillis() < passUntil) {
            val now = SystemClock.uptimeMillis()
            if (found.isEmpty()) {
                if (noButtonsSince == 0L) noButtonsSince = now
                if (now - noButtonsSince >= 1000) { endPass() } else {
                    handler.postDelayed({ requestScan() }, 1100)
                    clearShields(); return
                }
            } else {
                noButtonsSince = 0L
                clearShields(); return
            }
        } else if (passPkg != null) endPass()
        showShields(dropSideSwitches(found.map { it.first }))
    }

    private fun sideOf(label: String) = when {
        label.startsWith("buy") || label.startsWith("long") -> 1
        label.startsWith("sell") || label.startsWith("short") -> -1
        else -> 0
    }

    /**
     * A Buy|Sell (or Long|Short) pair side by side, with another order button further down the
     * screen, is a side switch (e.g. TradingView's order panel), not two order buttons.
     */
    private fun dropSideSwitches(targets: List<Target>): List<Target> {
        if (targets.size < 3) return targets
        val drop = mutableSetOf<Target>()
        for (a in targets) for (b in targets) {
            if (a === b || sideOf(a.label) == 0 || sideOf(a.label) != -sideOf(b.label)) continue
            val sameRow = kotlin.math.abs(a.bounds.centerY() - b.bounds.centerY()) < a.bounds.height() / 2
            if (!sameRow) continue
            val lowest = maxOf(a.bounds.bottom, b.bounds.bottom)
            if (targets.any { it !== a && it !== b && it.bounds.top >= lowest }) { drop.add(a); drop.add(b) }
        }
        return targets.filter { it !in drop }
    }

    private fun labelOf(n: AccessibilityNodeInfo): String? =
        (n.text ?: n.contentDescription)?.toString()?.trim()?.replace(Regex("\\s+"), " ")?.lowercase()

    private fun matches(label: String, triggers: List<String>) =
        label.length in 1..40 && triggers.any { label == it || label.startsWith("$it ") }

    /** Buy|Sell and Long|Short side-switch tabs and toggles are not order buttons. */
    private fun isToggle(n: AccessibilityNodeInfo): Boolean {
        if (n.isCheckable) return true
        val cls = n.className?.toString() ?: return false
        return listOf("Tab", "Switch", "Radio", "CheckBox", "Toggle", "Chip").any { cls.contains(it) }
    }

    private fun clickableSelfOrAncestor(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var c: AccessibilityNodeInfo? = n
        repeat(4) {
            val cur = c ?: return null
            if (cur.isClickable) return cur
            c = cur.parent
        }
        return null
    }

    private fun walk(
        n: AccessibilityNodeInfo?, depth: Int, triggers: List<String>, pkg: String,
        out: MutableList<Pair<Target, AccessibilityNodeInfo>>
    ) {
        if (n == null || depth > 60 || out.size >= 6 || !n.isVisibleToUser) return
        val label = labelOf(n)
        if (label != null && matches(label, triggers) && !isToggle(n)) {
            val btn = clickableSelfOrAncestor(n)
            if (btn != null && !isToggle(btn)) {
                val r = Rect()
                btn.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0 && out.none { it.first.bounds == r }) {
                    out.add(Target(r, label, pkg) to btn)
                }
                return
            }
        }
        for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1, triggers, pkg, out)
    }

    // ---------- shields ----------

    private fun overlayParams(w: Int, h: Int, x: Int, y: Int, focusable: Boolean) =
        WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

    /** Moves existing shields in place (no flicker); adds or removes only what changed. */
    private fun showShields(targets: List<Target>) {
        if (targets == shown) return
        while (shields.size > targets.size) {
            val v = shields.removeAt(shields.size - 1)
            try { wm.removeView(v) } catch (e: Exception) {}
        }
        targets.forEachIndexed { i, t ->
            val lp = overlayParams(t.bounds.width(), t.bounds.height(), t.bounds.left, t.bounds.top, false)
            val v = shields.getOrNull(i) as? ShieldView
            if (v != null) {
                v.label = t.label.uppercase()
                v.contentDescription = "Trade Gate: check your rules before ${t.label}"
                v.setOnClickListener { openChecklist(t) }
                v.invalidate()
                try { wm.updateViewLayout(v, lp) } catch (e: Exception) {}
            } else {
                val nv = ShieldView(this, t.label.uppercase())
                nv.contentDescription = "Trade Gate: check your rules before ${t.label}"
                nv.setOnClickListener { openChecklist(t) }
                try { wm.addView(nv, lp); shields.add(nv) } catch (e: Exception) { /* not allowed right now */ }
            }
        }
        shown = targets
    }

    private fun clearShields() {
        for (v in shields) try { wm.removeView(v) } catch (e: Exception) {}
        shields.clear()
        shown = emptyList()
    }

    // ---------- checklist + replay ----------

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) { pkg }

    private fun openChecklist(t: Target) {
        clearShields()
        val app = appLabel(t.pkg)
        val overlay = ChecklistOverlay(this, wm, prefs, t.label.uppercase(), app) { confirmed ->
            checklist = null
            if (confirmed) {
                prefs.addTrade(app, t.label.uppercase())
                passPkg = t.pkg
                noButtonsSince = 0L
                passUntil = SystemClock.uptimeMillis() + PASS_MS
                handler.postDelayed({ replay(t) }, 200)
                handler.postDelayed({ requestScan() }, PASS_MS + 200)
            } else {
                prefs.addSkip()
                requestScan()
            }
        }
        checklist = overlay
        overlay.show(overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, 0, 0, true
        ))
    }

    /** Taps (or swipes) the real button exactly where the user's finger would have. */
    private fun replay(t: Target) {
        val b = t.bounds
        val swipe = t.label.startsWith("swipe") || t.label.startsWith("slide")
        val path = Path()
        if (swipe) {
            path.moveTo(b.left + b.height() / 2f, b.exactCenterY())
            path.lineTo(b.right - b.height() / 2f, b.exactCenterY())
        } else {
            path.moveTo(b.exactCenterX(), b.exactCenterY())
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, if (swipe) 500L else 60L)
        val sent = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        if (!sent) {
            // Fallback: ask the button itself to click.
            val root = rootInActiveWindow ?: return
            val found = mutableListOf<Pair<Target, AccessibilityNodeInfo>>()
            walk(root, 0, prefs.triggers.map { it.lowercase() }, t.pkg, found)
            found.firstOrNull { it.first.bounds == t.bounds }?.second
                ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }
}

/** Purple tint with a small lock badge, drawn over a broker's order button. */
class ShieldView(ctx: Context, var label: String) : View(ctx) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x598B6FD6 }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF8B6FD6.toInt(); style = Paint.Style.STROKE; strokeWidth = ctx.dpf(2f)
    }
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF8B6FD6.toInt() }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textSize = ctx.dpf(11f); textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    }
    private val r = RectF()

    init { isClickable = true }

    override fun onDraw(c: Canvas) {
        val inset = context.dpf(1f)
        r.set(inset, inset, width - inset, height - inset)
        val radius = minOf(context.dpf(10f), height / 2f)
        c.drawRoundRect(r, radius, radius, fill)
        c.drawRoundRect(r, radius, radius, stroke)
        val name = label.take(14)
        val text = when {
            textPaint.measureText("🔒 $name") + context.dpf(24f) < width -> "🔒 $name"
            else -> "🔒"
        }
        val tw = textPaint.measureText(text) + context.dpf(14f)
        val th = context.dpf(20f)
        if (height >= th) {
            val cx = width / 2f; val cy = height / 2f
            r.set(cx - tw / 2, cy - th / 2, cx + tw / 2, cy + th / 2)
            c.drawRoundRect(r, th / 2, th / 2, badge)
            c.drawText(text, cx, cy - (textPaint.descent() + textPaint.ascent()) / 2, textPaint)
        }
    }
}
