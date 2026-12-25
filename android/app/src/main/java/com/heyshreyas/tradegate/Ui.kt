package com.heyshreyas.tradegate

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView

/** Colours shared with the browser extension. Follows the phone's dark/light setting. */
class Palette(ctx: Context) {
    val dark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val bg = if (dark) 0xFF111115.toInt() else 0xFFF6F6F9.toInt()
    val panel = if (dark) 0xFF17171C.toInt() else 0xFFFFFFFF.toInt()
    val card = if (dark) 0xFF202027.toInt() else 0xFFF4F4F7.toInt()
    val cardHi = if (dark) 0xFF2A2A33.toInt() else 0xFFECECF1.toInt()
    val text = if (dark) 0xFFEDEDF2.toInt() else 0xFF15151A.toInt()
    val muted = if (dark) 0xFF9B9BA8.toInt() else 0xFF6B6B78.toInt()
    val line = if (dark) 0xFF2C2C35.toInt() else 0xFFE3E3EA.toInt()
    val accent = 0xFF8B6FD6.toInt()
    val ok = 0xFF22C55E.toInt()
    val okBg = if (dark) 0x2622C55E else 0x1A22C55E
    val danger = 0xFFEF4444.toInt()
    val dangerBg = 0x24EF4444
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.rounded(color: Int, radiusDp: Int, strokeColor: Int? = null, strokeDp: Int = 1) =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dpf(radiusDp.toFloat())
        if (strokeColor != null) setStroke(dp(strokeDp), strokeColor)
    }

fun Context.label(text: String, sizeSp: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    gravity = Gravity.CENTER_VERTICAL
}
