package com.korakey.vendorassistant.ime

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue

data class KoraPalette(
    val keyboardBg: Int,
    val toolbarBg: Int,
    val cardBg: Int,
    val inputBg: Int,
    val keyBg: Int,
    val keyModifierBg: Int,
    val keyPressedBg: Int,
    val keyBorder: Int,
    val keyText: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accent: Int,
    val accentSoft: Int,
    val accentText: Int,
    val border: Int,
    val danger: Int
)

object KoraKeyTheme {
    val DARK = KoraPalette(
        keyboardBg = Color.parseColor("#14171B"),
        toolbarBg = Color.parseColor("#191D22"),
        cardBg = Color.parseColor("#1C2127"),
        inputBg = Color.parseColor("#1B2026"),
        keyBg = Color.parseColor("#262B32"),
        keyModifierBg = Color.parseColor("#1D2127"),
        keyPressedBg = Color.parseColor("#343B44"),
        keyBorder = Color.parseColor("#14FFFFFF"),
        keyText = Color.parseColor("#F8FAFC"),
        textSecondary = Color.parseColor("#B4BCC6"),
        textMuted = Color.parseColor("#7A8491"),
        accent = Color.parseColor("#25C16F"),
        accentSoft = Color.parseColor("#2925C16F"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#1FFFFFFF"),
        danger = Color.parseColor("#EF4444")
    )

    val LIGHT = KoraPalette(
        keyboardBg = Color.parseColor("#EAEEF3"),
        toolbarBg = Color.parseColor("#F4F6F9"),
        cardBg = Color.parseColor("#FFFFFF"),
        inputBg = Color.parseColor("#F7F9FB"),
        keyBg = Color.parseColor("#FFFFFF"),
        keyModifierBg = Color.parseColor("#D8DFE8"),
        keyPressedBg = Color.parseColor("#DCE3EC"),
        keyBorder = Color.parseColor("#D2D9E2"),
        keyText = Color.parseColor("#181D23"),
        textSecondary = Color.parseColor("#58626E"),
        textMuted = Color.parseColor("#8B95A1"),
        accent = Color.parseColor("#25C16F"),
        accentSoft = Color.parseColor("#E7F9EF"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#E1E6EC"),
        danger = Color.parseColor("#DC2626")
    )

    val EMERALD_FX = KoraPalette(
        keyboardBg = Color.parseColor("#06140F"),
        toolbarBg = Color.parseColor("#091B14"),
        cardBg = Color.parseColor("#0D241B"),
        inputBg = Color.parseColor("#0A1E16"),
        keyBg = Color.parseColor("#0F2A20"),
        keyModifierBg = Color.parseColor("#0A1E17"),
        keyPressedBg = Color.parseColor("#174232"),
        keyBorder = Color.parseColor("#5234D399"),
        keyText = Color.parseColor("#ECFDF5"),
        textSecondary = Color.parseColor("#A7F3D0"),
        textMuted = Color.parseColor("#6EE7B7"),
        accent = Color.parseColor("#10B981"),
        accentSoft = Color.parseColor("#3810B981"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#3834D399"),
        danger = Color.parseColor("#F87171")
    )

    val CYBER_RGB = KoraPalette(
        keyboardBg = Color.parseColor("#030305"),
        toolbarBg = Color.parseColor("#050508"),
        cardBg = Color.parseColor("#09090F"),
        inputBg = Color.parseColor("#07070C"),
        keyBg = Color.parseColor("#090A0F"),
        keyModifierBg = Color.parseColor("#0C0C14"),
        keyPressedBg = Color.parseColor("#24263D"),
        keyBorder = Color.parseColor("#8C00F0FF"),
        keyText = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#D4D8E8"),
        textMuted = Color.parseColor("#8B92A8"),
        accent = Color.parseColor("#00F0FF"),
        accentSoft = Color.parseColor("#2800F0FF"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#26FFFFFF"),
        danger = Color.parseColor("#FF2E93")
    )

    val NEON_LOVE = KoraPalette(
        keyboardBg = Color.parseColor("#05020B"),
        toolbarBg = Color.parseColor("#E6070310"),
        cardBg = Color.parseColor("#120924"),
        inputBg = Color.parseColor("#0E071B"),
        keyBg = Color.parseColor("#540E0920"),
        keyModifierBg = Color.parseColor("#6B120A28"),
        keyPressedBg = Color.parseColor("#70A855F7"),
        keyBorder = Color.parseColor("#B8C084FC"),
        keyText = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#E9D5FF"),
        textMuted = Color.parseColor("#A78BFA"),
        accent = Color.parseColor("#D946EF"),
        accentSoft = Color.parseColor("#3ED946EF"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#44C084FC"),
        danger = Color.parseColor("#FB7185")
    )

    val PINK_GLASS = KoraPalette(
        keyboardBg = Color.parseColor("#FFDCEB"),
        toolbarBg = Color.parseColor("#E0FFEEF5"),
        cardBg = Color.parseColor("#FFFFFF"),
        inputBg = Color.parseColor("#FFF0F6"),
        keyBg = Color.parseColor("#8AFFF6FA"),
        keyModifierBg = Color.parseColor("#9EFFD6E8"),
        keyPressedBg = Color.parseColor("#DCFFFFFF"),
        keyBorder = Color.parseColor("#E0FFFFFF"),
        keyText = Color.parseColor("#4A153B"),
        textSecondary = Color.parseColor("#7C2D5F"),
        textMuted = Color.parseColor("#B06A96"),
        accent = Color.parseColor("#EC4899"),
        accentSoft = Color.parseColor("#29EC4899"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#C7FFFFFF"),
        danger = Color.parseColor("#E11D48")
    )

    val SPARKLE_PINK = KoraPalette(
        keyboardBg = Color.parseColor("#FF99CE"),
        toolbarBg = Color.parseColor("#E6FF7EC0"),
        cardBg = Color.parseColor("#FFF0F7"),
        inputBg = Color.parseColor("#FFE4F2"),
        keyBg = Color.parseColor("#FFF5FA"),
        keyModifierBg = Color.parseColor("#FF5CA8"),
        keyPressedBg = Color.parseColor("#FFE0F0"),
        keyBorder = Color.parseColor("#FF66B2"),
        keyText = Color.parseColor("#B81466"),
        textSecondary = Color.parseColor("#FFFFFF"),
        textMuted = Color.parseColor("#FFE4F2"),
        accent = Color.parseColor("#FF2E93"),
        accentSoft = Color.parseColor("#3DFF2E93"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#88FFFFFF"),
        danger = Color.parseColor("#E11D48")
    )

    val BIBLE_LIGHTNING = KoraPalette(
        keyboardBg = Color.parseColor("#030712"),
        toolbarBg = Color.parseColor("#E6040916"),
        cardBg = Color.parseColor("#0B142B"),
        inputBg = Color.parseColor("#081022"),
        keyBg = Color.parseColor("#5C070F24"),
        keyModifierBg = Color.parseColor("#7A0A1430"),
        keyPressedBg = Color.parseColor("#6038BDF8"),
        keyBorder = Color.parseColor("#B838BDF8"),
        keyText = Color.parseColor("#FFFFFF"),
        textSecondary = Color.parseColor("#BAE6FD"),
        textMuted = Color.parseColor("#7DD3FC"),
        accent = Color.parseColor("#38BDF8"),
        accentSoft = Color.parseColor("#3838BDF8"),
        accentText = Color.parseColor("#FFFFFF"),
        border = Color.parseColor("#4838BDF8"),
        danger = Color.parseColor("#F87171")
    )

    val CYBER_RGB_SPECTRUM = intArrayOf(
        Color.parseColor("#22FF66"),
        Color.parseColor("#84FF2E"),
        Color.parseColor("#00F5FF"),
        Color.parseColor("#0088FF"),
        Color.parseColor("#6366F1"),
        Color.parseColor("#8B5CF6"),
        Color.parseColor("#B026FF"),
        Color.parseColor("#FF2EF5"),
        Color.parseColor("#FF1E8A"),
        Color.parseColor("#FF5E1A")
    )

    fun cyberRgbColor(colIndex: Int, totalCols: Int): Int {
        if (totalCols <= 1) return CYBER_RGB_SPECTRUM[0]
        val ratio = (colIndex.toFloat() / (totalCols - 1).toFloat()).coerceIn(0f, 1f)
        val idx = kotlin.math.round(ratio * (CYBER_RGB_SPECTRUM.size - 1)).toInt()
        return CYBER_RGB_SPECTRUM[idx]
    }

    fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }

    fun neonLoveColor(colIndex: Int, totalCols: Int): Int {
        val ratio = if (totalCols <= 1) 0.5f else colIndex.toFloat() / (totalCols - 1).toFloat()
        return when {
            ratio < 0.34f -> Color.parseColor("#60A5FA")
            ratio > 0.68f -> Color.parseColor("#E879F9")
            else -> Color.parseColor("#C084FC")
        }
    }

    fun paletteFor(theme: String): KoraPalette = when (theme) {
        "light" -> LIGHT
        "emerald_fx" -> EMERALD_FX
        "cyber_rgb" -> CYBER_RGB
        "neon_love" -> NEON_LOVE
        "pink_glass" -> PINK_GLASS
        "sparkle_pink" -> SPARKLE_PINK
        "bible_lightning" -> BIBLE_LIGHTNING
        else -> DARK
    }

    fun dp(context: Context, value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()
    }

    fun roundedBox(
        context: Context,
        bgColor: Int,
        borderColor: Int = Color.TRANSPARENT,
        borderWidthDp: Float = 1f,
        radiusDp: Float = 8f,
        rippleColor: Int? = null
    ): android.graphics.drawable.Drawable {
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(bgColor)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (borderColor != Color.TRANSPARENT) {
                setStroke(dp(context, borderWidthDp), borderColor)
            }
        }
        return if (rippleColor != null) {
            RippleDrawable(ColorStateList.valueOf(rippleColor), shape, null)
        } else {
            shape
        }
    }

    fun makeModalHeader(
        context: Context,
        title: String,
        palette: KoraPalette,
        onKeysClick: () -> Unit,
        onToolsClick: () -> Unit,
        onCloseClick: () -> Unit
    ): android.widget.LinearLayout {
        val btnSize = dp(context, 34f)
        fun iconBtn(drawFn: (android.graphics.Canvas, Float, Float, android.graphics.Paint) -> Unit, onClick: () -> Unit): android.view.View {
            return object : android.view.View(context) {
                private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.keyText
                }
                override fun onDraw(canvas: android.graphics.Canvas) {
                    drawFn(canvas, width.toFloat(), height.toFloat(), paint)
                }
            }.apply {
                background = roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 9f, rippleColor = palette.keyPressedBg)
                layoutParams = android.widget.LinearLayout.LayoutParams(btnSize, btnSize)
                setOnClickListener { onClick() }
            }
        }

        return android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.toolbarBg)
            setPadding(dp(context, 10f), dp(context, 8f), dp(context, 10f), dp(context, 8f))

            // 1. Keys icon (keyboard outline + keycaps + spacebar)
            val keysBtn = iconBtn({ c, w, h, p ->
                val padX = w * 0.18f
                val padY = h * 0.26f
                p.style = android.graphics.Paint.Style.STROKE
                p.strokeWidth = dp(context, 1.6f).toFloat()
                c.drawRoundRect(padX, padY, w - padX, h - padY, dp(context, 3f).toFloat(), dp(context, 3f).toFloat(), p)
                p.style = android.graphics.Paint.Style.FILL
                val r1y = padY + (h - 2 * padY) * 0.28f
                val r2y = padY + (h - 2 * padY) * 0.52f
                val dotR = dp(context, 1.3f).toFloat()
                for (i in 0..3) {
                    val cx = padX + (w - 2 * padX) * (0.22f + i * 0.186f)
                    c.drawCircle(cx, r1y, dotR, p)
                    c.drawCircle(cx, r2y, dotR, p)
                }
                val sbY = padY + (h - 2 * padY) * 0.78f
                c.drawRoundRect(w * 0.32f, sbY - dotR * 0.8f, w * 0.68f, sbY + dotR * 0.8f, dotR, dotR, p)
            }, onKeysClick)
            (keysBtn.layoutParams as android.widget.LinearLayout.LayoutParams).marginEnd = dp(context, 6f)
            addView(keysBtn)

            // 2. Tools icon (2x2 rounded grid)
            val toolsBtn = iconBtn({ c, w, h, p ->
                p.style = android.graphics.Paint.Style.FILL
                val gap = w * 0.08f
                val box = w * 0.22f
                val startX = (w - (2 * box + gap)) / 2f
                val startY = (h - (2 * box + gap)) / 2f
                val rad = dp(context, 2f).toFloat()
                for (r in 0..1) {
                    for (col in 0..1) {
                        val l = startX + col * (box + gap)
                        val t = startY + r * (box + gap)
                        c.drawRoundRect(l, t, l + box, t + box, rad, rad, p)
                    }
                }
            }, onToolsClick)
            addView(toolsBtn)

            // 3. Title
            addView(android.widget.TextView(context).apply {
                this.text = title
                textSize = 14.5f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                gravity = android.view.Gravity.CENTER
                setTextColor(palette.keyText)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })

            // 4. Close (X) button
            addView(iconBtn({ c, w, h, p ->
                p.style = android.graphics.Paint.Style.STROKE
                p.strokeWidth = dp(context, 1.9f).toFloat()
                p.strokeCap = android.graphics.Paint.Cap.ROUND
                val m = w * 0.32f
                c.drawLine(m, m, w - m, h - m, p)
                c.drawLine(w - m, m, m, h - m, p)
            }, onCloseClick))
        }
    }

    fun makeToolbarIcon(context: Context, id: String, color: Int, sizeDp: Float = 17f): android.view.View {
        val sz = dp(context, sizeDp)
        return object : android.view.View(context) {
            private val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
            }
            private val sw = dp(context, 1.6f).toFloat()
            override fun onDraw(c: android.graphics.Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                p.strokeWidth = sw
                when (id) {
                    "tools" -> {
                        p.style = android.graphics.Paint.Style.FILL
                        val g = w * 0.1f; val b = w * 0.28f; val sx = (w - (2 * b + g)) / 2f; val sy = (h - (2 * b + g)) / 2f; val r = dp(context, 2f).toFloat()
                        for (row in 0..1) for (col in 0..1) c.drawRoundRect(sx + col * (b + g), sy + row * (b + g), sx + col * (b + g) + b, sy + row * (b + g) + b, r, r, p)
                    }
                    "voice" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.34f, h * 0.14f, w * 0.66f, h * 0.56f, w * 0.16f, w * 0.16f, p)
                        c.drawArc(w * 0.22f, h * 0.30f, w * 0.78f, h * 0.70f, 0f, 180f, false, p)
                        c.drawLine(w * 0.5f, h * 0.70f, w * 0.5f, h * 0.86f, p)
                        c.drawLine(w * 0.34f, h * 0.86f, w * 0.66f, h * 0.86f, p)
                    }
                    "chat" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.14f, h * 0.18f, w * 0.86f, h * 0.74f, dp(context, 4f).toFloat(), dp(context, 4f).toFloat(), p)
                        c.drawLine(w * 0.30f, h * 0.74f, w * 0.22f, h * 0.88f, p)
                        c.drawLine(w * 0.22f, h * 0.88f, w * 0.46f, h * 0.74f, p)
                        p.style = android.graphics.Paint.Style.FILL
                        val dr = dp(context, 1.2f).toFloat()
                        c.drawCircle(w * 0.35f, h * 0.46f, dr, p); c.drawCircle(w * 0.50f, h * 0.46f, dr, p); c.drawCircle(w * 0.65f, h * 0.46f, dr, p)
                    }
                    "ai" -> {
                        p.style = android.graphics.Paint.Style.FILL
                        val path = android.graphics.Path().apply {
                            moveTo(w * 0.5f, h * 0.12f); lineTo(w * 0.60f, h * 0.40f); lineTo(w * 0.88f, h * 0.5f)
                            lineTo(w * 0.60f, h * 0.60f); lineTo(w * 0.5f, h * 0.88f); lineTo(w * 0.40f, h * 0.60f)
                            lineTo(w * 0.12f, h * 0.5f); lineTo(w * 0.40f, h * 0.40f); close()
                        }
                        c.drawPath(path, p)
                    }
                    "catalogue" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.18f, h * 0.34f, w * 0.82f, h * 0.86f, dp(context, 3f).toFloat(), dp(context, 3f).toFloat(), p)
                        c.drawArc(w * 0.32f, h * 0.14f, w * 0.68f, h * 0.46f, 180f, 180f, false, p)
                    }
                    "stock" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.18f, h * 0.22f, w * 0.82f, h * 0.84f, dp(context, 2.5f).toFloat(), dp(context, 2.5f).toFloat(), p)
                        c.drawLine(w * 0.18f, h * 0.42f, w * 0.82f, h * 0.42f, p)
                        c.drawLine(w * 0.42f, h * 0.58f, w * 0.58f, h * 0.58f, p)
                    }
                    "debt" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.14f, h * 0.22f, w * 0.86f, h * 0.78f, dp(context, 3f).toFloat(), dp(context, 3f).toFloat(), p)
                        c.drawLine(w * 0.14f, h * 0.42f, w * 0.86f, h * 0.42f, p)
                        c.drawCircle(w * 0.68f, h * 0.60f, dp(context, 1.5f).toFloat(), p)
                    }
                    "receipt" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.22f, h * 0.14f, w * 0.78f, h * 0.86f, dp(context, 2.5f).toFloat(), dp(context, 2.5f).toFloat(), p)
                        c.drawLine(w * 0.34f, h * 0.36f, w * 0.66f, h * 0.36f, p)
                        c.drawLine(w * 0.34f, h * 0.52f, w * 0.66f, h * 0.52f, p)
                        c.drawLine(w * 0.34f, h * 0.68f, w * 0.56f, h * 0.68f, p)
                    }
                    "flyer" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.18f, h * 0.14f, w * 0.82f, h * 0.86f, dp(context, 3f).toFloat(), dp(context, 3f).toFloat(), p)
                        c.drawCircle(w * 0.38f, h * 0.36f, dp(context, 2f).toFloat(), p)
                        c.drawLine(w * 0.24f, h * 0.68f, w * 0.46f, h * 0.48f, p)
                        c.drawLine(w * 0.46f, h * 0.48f, w * 0.62f, h * 0.60f, p)
                        c.drawLine(w * 0.62f, h * 0.60f, w * 0.76f, h * 0.44f, p)
                    }
                    "search" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        p.strokeCap = android.graphics.Paint.Cap.ROUND
                        c.drawCircle(w * 0.43f, h * 0.43f, w * 0.27f, p)
                        c.drawLine(w * 0.63f, h * 0.63f, w * 0.84f, h * 0.84f, p)
                    }
                    "pay" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        p.strokeCap = android.graphics.Paint.Cap.ROUND
                        p.strokeJoin = android.graphics.Paint.Join.ROUND
                        c.drawCircle(w * 0.5f, h * 0.5f, w * 0.38f, p)
                        // Crisp vector Naira symbol (N + double horizontal bars)
                        val oldW = p.strokeWidth
                        p.strokeWidth = dp(context, 1.5f).toFloat()
                        c.drawLine(w * 0.36f, h * 0.68f, w * 0.36f, h * 0.32f, p)
                        c.drawLine(w * 0.36f, h * 0.32f, w * 0.64f, h * 0.68f, p)
                        c.drawLine(w * 0.64f, h * 0.68f, w * 0.64f, h * 0.32f, p)
                        p.strokeWidth = dp(context, 1.2f).toFloat()
                        c.drawLine(w * 0.29f, h * 0.46f, w * 0.71f, h * 0.46f, p)
                        c.drawLine(w * 0.29f, h * 0.56f, w * 0.71f, h * 0.56f, p)
                        p.strokeWidth = oldW
                    }
                    "airtime" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.28f, h * 0.14f, w * 0.72f, h * 0.86f, dp(context, 3f).toFloat(), dp(context, 3f).toFloat(), p)
                        c.drawCircle(w * 0.5f, h * 0.74f, dp(context, 1.2f).toFloat(), p)
                    }
                    "replies" -> {
                        p.style = android.graphics.Paint.Style.FILL
                        val path = android.graphics.Path().apply {
                            moveTo(w * 0.56f, h * 0.12f); lineTo(w * 0.24f, h * 0.54f); lineTo(w * 0.48f, h * 0.54f)
                            lineTo(w * 0.42f, h * 0.88f); lineTo(w * 0.76f, h * 0.44f); lineTo(w * 0.52f, h * 0.44f); close()
                        }
                        c.drawPath(path, p)
                    }
                    "clipboard" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawRoundRect(w * 0.22f, h * 0.22f, w * 0.78f, h * 0.86f, dp(context, 2.5f).toFloat(), dp(context, 2.5f).toFloat(), p)
                        c.drawRoundRect(w * 0.36f, h * 0.12f, w * 0.64f, h * 0.26f, dp(context, 2f).toFloat(), dp(context, 2f).toFloat(), p)
                    }
                    "emoji" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawCircle(w * 0.5f, h * 0.5f, w * 0.36f, p)
                        p.style = android.graphics.Paint.Style.FILL
                        c.drawCircle(w * 0.38f, h * 0.42f, dp(context, 1.3f).toFloat(), p)
                        c.drawCircle(w * 0.62f, h * 0.42f, dp(context, 1.3f).toFloat(), p)
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawArc(w * 0.34f, h * 0.42f, w * 0.66f, h * 0.70f, 15f, 150f, false, p)
                    }
                    "qr" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        val q = w * 0.20f
                        val e = w * 0.12f
                        // top-left finder
                        c.drawRoundRect(e, e, e + q, e + q, dp(context, 1.5f).toFloat(), dp(context, 1.5f).toFloat(), p)
                        // top-right finder
                        c.drawRoundRect(w - e - q, e, w - e, e + q, dp(context, 1.5f).toFloat(), dp(context, 1.5f).toFloat(), p)
                        // bottom-left finder
                        c.drawRoundRect(e, h - e - q, e + q, h - e, dp(context, 1.5f).toFloat(), dp(context, 1.5f).toFloat(), p)
                        p.style = android.graphics.Paint.Style.FILL
                        val d = dp(context, 1.4f).toFloat()
                        c.drawCircle(e + q * 0.5f, e + q * 0.5f, d, p)
                        c.drawCircle(w - e - q * 0.5f, e + q * 0.5f, d, p)
                        c.drawCircle(e + q * 0.5f, h - e - q * 0.5f, d, p)
                        c.drawCircle(w * 0.55f, h * 0.55f, d, p)
                        c.drawCircle(w * 0.75f, h * 0.75f, d, p)
                        c.drawCircle(w * 0.55f, h * 0.78f, d, p)
                        c.drawCircle(w * 0.78f, h * 0.55f, d, p)
                    }
                    "stop" -> {
                        p.style = android.graphics.Paint.Style.FILL
                        c.drawRoundRect(w * 0.26f, h * 0.26f, w * 0.74f, h * 0.74f, dp(context, 2.5f).toFloat(), dp(context, 2.5f).toFloat(), p)
                    }
                    "bank" -> {
                        p.style = android.graphics.Paint.Style.STROKE
                        // roof
                        c.drawLine(w * 0.5f, h * 0.14f, w * 0.14f, h * 0.38f, p)
                        c.drawLine(w * 0.5f, h * 0.14f, w * 0.86f, h * 0.38f, p)
                        // base + top bar
                        c.drawLine(w * 0.14f, h * 0.86f, w * 0.86f, h * 0.86f, p)
                        c.drawLine(w * 0.16f, h * 0.44f, w * 0.84f, h * 0.44f, p)
                        // columns
                        val cw = dp(context, 1.6f).toFloat()
                        val old = p.strokeWidth
                        p.strokeWidth = cw
                        for (i in 0..3) {
                            val x = w * (0.26f + i * 0.16f)
                            c.drawLine(x, h * 0.48f, x, h * 0.82f, p)
                        }
                        p.strokeWidth = old
                    }
                    else -> { // settings
                        p.style = android.graphics.Paint.Style.STROKE
                        c.drawCircle(w * 0.5f, h * 0.5f, w * 0.18f, p)
                        c.drawCircle(w * 0.5f, h * 0.5f, w * 0.34f, p)
                    }
                }
            }
        }.apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(sz, sz)
        }
    }
}
