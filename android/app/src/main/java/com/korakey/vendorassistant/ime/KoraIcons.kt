package com.korakey.vendorassistant.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.util.TypedValue

/**
 * Bootstrap Icons (https://icons.getbootstrap.com) — MIT.
 * Glyphs are addressed by their CSS class name (without the `bi-` prefix).
 */
object KoraIcons {

    private const val ASSET = "fonts/bootstrap-icons.ttf"

    val codepoints: Map<String, Int> = mapOf(
        "camera-fill" to 0xF219,
        "camera" to 0xF220,
        "image-fill" to 0xF429,
        "image" to 0xF42A,
        "x-lg" to 0xF659,
        "cash-stack" to 0xF246,
        "cash-coin" to 0xF632,
        "wallet-fill" to 0xF613,
        "wallet2" to 0xF615,
        "chat-dots-fill" to 0xF249,
        "send-fill" to 0xF6B9,
        "send" to 0xF6C0,
        "person-fill" to 0xF4DA,
        "check-circle-fill" to 0xF26A,
        "check-circle" to 0xF26B,
        "lightning-charge-fill" to 0xF46C,
        "search" to 0xF52A,
        "qr-code" to 0xF6AE,
        "qr-code-scan" to 0xF6AD,
        "clipboard" to 0xF290,
        "clipboard-check" to 0xF28B,
        "x-circle" to 0xF623,
        "x-circle-fill" to 0xF622,
        "trash3" to 0xF78B,
        "arrow-repeat" to 0xF130,
        "share-fill" to 0xF52D,
        "share" to 0xF52E,
        "credit-card-fill" to 0xF2DB,
        "credit-card" to 0xF2DC,
        "bank" to 0xF62E,
        "bank2" to 0xF62F,
        "plus-circle-fill" to 0xF4F9,
        "arrow-right-circle-fill" to 0xF133,
        "pencil-fill" to 0xF4C9,
        "phone-fill" to 0xF4E2,
        "shield-check" to 0xF52F,
        "eye-fill" to 0xF33E,
        "gear-fill" to 0xF3E2,
        "camera-video" to 0xF21F,
        "chat" to 0xF268,
        "chat-dots" to 0xF24A
    )

    private var cached: Typeface? = null

    fun typeface(context: Context): Typeface {
        cached?.let { return it }
        val tf = runCatching { Typeface.createFromAsset(context.assets, ASSET) }
            .getOrDefault(Typeface.DEFAULT)
        cached = tf
        return tf
    }

    fun glyph(name: String): String {
        val cp = codepoints[name] ?: return ""
        return String(Character.toChars(cp))
    }

    fun span(context: Context, sizeSp: Float): GlyphSpan {
        val px = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            sizeSp,
            context.resources.displayMetrics
        )
        return GlyphSpan(typeface(context), px)
    }

    /**
     * Builds "icon label" where [iconName] renders in Bootstrap Icons and the
     * rest of the string keeps the caller's normal typeface.
     */
    fun spanned(context: Context, iconName: String, label: String, iconSizeSp: Float): SpannableString {
        val icon = glyph(iconName)
        val full = if (icon.isEmpty()) label else "$icon $label"
        val spanned = SpannableString(full)
        if (icon.isNotEmpty()) {
            spanned.setSpan(
                span(context, iconSizeSp),
                0,
                icon.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return spanned
    }
}

class GlyphSpan(
    private val typeface: Typeface,
    private val sizePx: Float
) : ReplacementSpan() {

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        val prevTypeface = paint.typeface
        val prevSize = paint.textSize
        paint.typeface = typeface
        paint.textSize = sizePx
        val width = paint.measureText(text, start, end)
        if (fm != null) {
            val m = paint.fontMetricsInt
            fm.ascent = m.ascent
            fm.descent = m.descent
            fm.top = m.top
            fm.bottom = m.bottom
        }
        paint.typeface = prevTypeface
        paint.textSize = prevSize
        return width.toInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        if (text == null) return
        val prevTypeface = paint.typeface
        val prevSize = paint.textSize
        paint.typeface = typeface
        paint.textSize = sizePx
        canvas.drawText(text, start, end, x, y.toFloat(), paint)
        paint.typeface = prevTypeface
        paint.textSize = prevSize
    }
}
