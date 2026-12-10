package com.korakey.vendorassistant.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight 60fps Canvas particle overlay for key press animations
 * (floating money bills/coins, 4-point sparkle stars, hearts, and gems).
 * Sleeps with 0% CPU when no particles are active.
 */
class KoraKeyParticleOverlay(context: Context) : View(context) {
    private enum class Kind { STAR, HEART, COIN, BILL, SPARKLE }

    private data class Particle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var size: Float,
        var rot: Float,
        var vRot: Float,
        var color: Int,
        var kind: Kind,
        val bornMs: Long,
        val lifeMs: Long
    )

    private val particles = ArrayList<Particle>(64)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val path = Path()
    private val density = context.resources.displayMetrics.density

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(widthMeasureSpec)
        } else 0
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
            MeasureSpec.getSize(heightMeasureSpec)
        } else 0
        setMeasuredDimension(w, h)
    }

    fun burstAtKey(anchor: View, style: String) {
        if (style == "off" || width <= 0 || height <= 0) return
        val myLoc = IntArray(2)
        val aLoc = IntArray(2)
        getLocationInWindow(myLoc)
        anchor.getLocationInWindow(aLoc)
        val cx = (aLoc[0] - myLoc[0]) + anchor.width * 0.5f
        val cy = (aLoc[1] - myLoc[1]) + anchor.height * 0.35f
        burst(cx, cy, style)
    }

    fun burst(cx: Float, cy: Float, style: String) {
        if (style == "off") return
        val now = SystemClock.uptimeMillis()
        val count = 4
        if (particles.size > 60) {
            particles.subList(0, particles.size - 50).clear()
        }
        for (i in 0 until count) {
            val (kind, color) = pickKindAndColor(style)
            val angle = (-135f + Random.nextFloat() * 90f) * (Math.PI / 180.0)
            val speed = (1.6f + Random.nextFloat() * 2.2f) * density
            particles.add(
                Particle(
                    x = cx + (Random.nextFloat() - 0.5f) * 18f * density,
                    y = cy + (Random.nextFloat() - 0.5f) * 8f * density,
                    vx = (cos(angle) * speed).toFloat(),
                    vy = (sin(angle) * speed).toFloat() - 0.8f * density,
                    size = (7.5f + Random.nextFloat() * 5.5f) * density,
                    rot = (Random.nextFloat() - 0.5f) * 35f,
                    vRot = (Random.nextFloat() - 0.5f) * 4.5f,
                    color = color,
                    kind = kind,
                    bornMs = now,
                    lifeMs = 620L + Random.nextLong(220L)
                )
            )
        }
        postInvalidateOnAnimation()
    }

    private fun pickKindAndColor(style: String): Pair<Kind, Int> {
        return when (style) {
            "money" -> when (Random.nextInt(4)) {
                0 -> Kind.BILL to Color.parseColor("#22C55E")
                1 -> Kind.COIN to Color.parseColor("#FACC15")
                2 -> Kind.STAR to Color.parseColor("#4ADE80")
                else -> Kind.SPARKLE to Color.parseColor("#FDE047")
            }
            "hearts" -> when (Random.nextInt(3)) {
                0 -> Kind.HEART to Color.parseColor("#FF4D9D")
                1 -> Kind.HEART to Color.parseColor("#F472B6")
                else -> Kind.SPARKLE to Color.parseColor("#FFF1F2")
            }
            "stars" -> when (Random.nextInt(3)) {
                0 -> Kind.STAR to Color.parseColor("#FF66B2")
                1 -> Kind.SPARKLE to Color.WHITE
                else -> Kind.STAR to Color.parseColor("#FDE047")
            }
            else -> when (Random.nextInt(5)) {
                0 -> Kind.STAR to Color.parseColor("#FDE047")
                1 -> Kind.BILL to Color.parseColor("#22C55E")
                2 -> Kind.HEART to Color.parseColor("#FF4D9D")
                3 -> Kind.COIN to Color.parseColor("#FACC15")
                else -> Kind.SPARKLE to Color.parseColor("#38BDF8")
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (particles.isEmpty()) return
        val now = SystemClock.uptimeMillis()
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            val age = now - p.bornMs
            if (age >= p.lifeMs) {
                it.remove()
                continue
            }
            val t = age.toFloat() / p.lifeMs.toFloat()
            p.x += p.vx
            p.y += p.vy
            p.vy += 0.04f * density
            p.rot += p.vRot

            val alpha = ((1f - t * t) * 235f).toInt().coerceIn(0, 255)
            val scale = if (t < 0.2f) 0.6f + (t / 0.2f) * 0.55f else 1.15f - t * 0.35f
            val s = p.size * scale

            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.rot)
            paint.color = p.color
            paint.alpha = alpha

            when (p.kind) {
                Kind.SPARKLE -> {
                    path.reset()
                    path.moveTo(0f, -s)
                    path.quadTo(0f, 0f, s, 0f)
                    path.quadTo(0f, 0f, 0f, s)
                    path.quadTo(0f, 0f, -s, 0f)
                    path.quadTo(0f, 0f, 0f, -s)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                Kind.STAR -> {
                    path.reset()
                    val inner = s * 0.45f
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) s else inner
                        val a = (i * 36.0 - 90.0) * Math.PI / 180.0
                        val px = (cos(a) * r).toFloat()
                        val py = (sin(a) * r).toFloat()
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    canvas.drawPath(path, paint)
                }
                Kind.HEART -> {
                    path.reset()
                    path.moveTo(0f, s * 0.7f)
                    path.cubicTo(-s * 1.1f, s * 0.05f, -s * 0.75f, -s * 0.85f, 0f, -s * 0.28f)
                    path.cubicTo(s * 0.75f, -s * 0.85f, s * 1.1f, s * 0.05f, 0f, s * 0.7f)
                    path.close()
                    canvas.drawPath(path, paint)
                }
                Kind.COIN -> {
                    canvas.drawCircle(0f, 0f, s * 0.75f, paint)
                    textPaint.color = Color.parseColor("#78350F")
                    textPaint.alpha = alpha
                    textPaint.textSize = s * 0.9f
                    canvas.drawText("₦", 0f, s * 0.32f, textPaint)
                }
                Kind.BILL -> {
                    val bw = s * 1.15f
                    val bh = s * 0.65f
                    canvas.drawRoundRect(-bw, -bh, bw, bh, 3f * density, 3f * density, paint)
                    textPaint.color = Color.WHITE
                    textPaint.alpha = alpha
                    textPaint.textSize = s * 0.75f
                    canvas.drawText("₦", 0f, s * 0.26f, textPaint)
                }
            }
            canvas.restore()
        }
        if (particles.isNotEmpty()) {
            postInvalidateOnAnimation()
        }
    }
}
