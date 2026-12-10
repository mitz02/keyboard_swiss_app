package com.korakey.vendorassistant.ime

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream

class ReceiptLogoPickerActivity : Activity() {
    private var sourceBitmap: Bitmap? = null
    private var targetType: String = "receipt"
    private var productId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        targetType = intent.getStringExtra("target") ?: "receipt"
        productId = intent.getStringExtra("productId") ?: ""
        val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        val title = when (targetType) {
            "flyer" -> "Select Flyer Photo"
            "product" -> "Select Product Photo"
            else -> "Select Receipt Logo"
        }
        startActivityForResult(Intent.createChooser(pick, title), 4001)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 4001 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                try {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        val orig = BitmapFactory.decodeStream(stream)
                        if (orig != null) {
                            sourceBitmap = orig
                            showCropperUi(orig)
                            return
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
        finish()
    }

    private fun showCropperUi(bmp: Bitmap) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0F19"))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(40, 84, 40, 28)
            setBackgroundColor(Color.parseColor("#111827"))
        }
        topBar.addView(TextView(this).apply {
            text = "Crop Logo (1:1)"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(this).apply {
            text = "Drag & Pinch to Crop"
            textSize = 12f
            setTextColor(Color.parseColor("#9CA3AF"))
        })
        root.addView(topBar)

        val cropView = SquareCropView(this, bmp).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(cropView)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(36, 28, 36, 56)
            setBackgroundColor(Color.parseColor("#111827"))
        }
        bottomBar.addView(TextView(this).apply {
            text = "Cancel"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 28, 0, 28)
            background = KoraKeyTheme.roundedBox(this@ReceiptLogoPickerActivity, Color.parseColor("#374151"), radiusDp = 10f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 20 }
            setOnClickListener { finish() }
        })
        bottomBar.addView(TextView(this).apply {
            text = "Crop & Use Logo"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 28, 0, 28)
            background = KoraKeyTheme.roundedBox(this@ReceiptLogoPickerActivity, Color.parseColor("#25C16F"), radiusDp = 10f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                try {
                    val outSize = if (targetType == "flyer" || targetType == "product") 512 else 256
                    val cropped = cropView.renderCroppedSquare(outSize)
                    val fileName = when (targetType) {
                        "flyer" -> "flyer_photo.png"
                        "product" -> "product_${productId.ifBlank { System.currentTimeMillis().toString() }}.png"
                        else -> "receipt_logo.png"
                    }
                    val outFile = File(filesDir, fileName)
                    FileOutputStream(outFile).use { fos ->
                        cropped.compress(Bitmap.CompressFormat.PNG, 95, fos)
                    }
                    when (targetType) {
                        "flyer" -> {
                            val flyer = KoraKeyPrefs.getFlyerData(this@ReceiptLogoPickerActivity)
                            KoraKeyPrefs.saveFlyerData(
                                this@ReceiptLogoPickerActivity,
                                flyer.copy(photoPath = outFile.absolutePath)
                            )
                        }
                        "product" -> {
                            val list = KoraKeyPrefs.getProducts(this@ReceiptLogoPickerActivity).map { p ->
                                if (p.id == productId) p.copy(imageUri = "file://${outFile.absolutePath}") else p
                            }
                            KoraKeyPrefs.saveProducts(this@ReceiptLogoPickerActivity, list)
                        }
                        else -> {
                            val brand = KoraKeyPrefs.getReceiptBrand(this@ReceiptLogoPickerActivity)
                            KoraKeyPrefs.saveReceiptBrand(
                                this@ReceiptLogoPickerActivity,
                                brand.copy(logoPath = outFile.absolutePath)
                            )
                        }
                    }
                } catch (_: Exception) {
                }
                finish()
            }
        })
        root.addView(bottomBar)
        setContentView(root)
    }

    private class SquareCropView(context: android.content.Context, private val bmp: Bitmap) : View(context) {
        private val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val shadePaint = Paint().apply { color = Color.parseColor("#99000000") }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        private val matrix = Matrix()
        private var scale = 1f
        private var offsetX = 0f
        private var offsetY = 0f
        private var lastX = 0f
        private var lastY = 0f
        private var initialized = false
        private val cropRect = RectF()

        private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val next = (scale * detector.scaleFactor).coerceIn(0.4f, 6f)
                val factor = next / scale
                scale = next
                offsetX = detector.focusX - (detector.focusX - offsetX) * factor
                offsetY = detector.focusY - (detector.focusY - offsetY) * factor
                invalidate()
                return true
            }
        })

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val box = minOf(w, h) * 0.78f
            cropRect.set((w - box) / 2f, (h - box) / 2f, (w + box) / 2f, (h + box) / 2f)
            if (!initialized && w > 0 && h > 0) {
                initialized = true
                scale = maxOf(box / bmp.width, box / bmp.height)
                offsetX = (w - bmp.width * scale) / 2f
                offsetY = (h - bmp.height * scale) / 2f
            }
        }

        override fun onDraw(canvas: Canvas) {
            matrix.reset()
            matrix.postScale(scale, scale)
            matrix.postTranslate(offsetX, offsetY)
            canvas.drawBitmap(bmp, matrix, imgPaint)

            // Dim outside square crop box
            canvas.drawRect(0f, 0f, width.toFloat(), cropRect.top, shadePaint)
            canvas.drawRect(0f, cropRect.bottom, width.toFloat(), height.toFloat(), shadePaint)
            canvas.drawRect(0f, cropRect.top, cropRect.left, cropRect.bottom, shadePaint)
            canvas.drawRect(cropRect.right, cropRect.top, width.toFloat(), cropRect.bottom, shadePaint)
            canvas.drawRect(cropRect, borderPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                        offsetX += event.x - lastX
                        offsetY += event.y - lastY
                        lastX = event.x
                        lastY = event.y
                        invalidate()
                    }
                }
            }
            return true
        }

        fun renderCroppedSquare(outSize: Int): Bitmap {
            val out = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawColor(Color.WHITE)
            val boxW = cropRect.width().coerceAtLeast(1f)
            val ratio = outSize / boxW
            val m = Matrix()
            m.postScale(scale * ratio, scale * ratio)
            m.postTranslate((offsetX - cropRect.left) * ratio, (offsetY - cropRect.top) * ratio)
            c.drawBitmap(bmp, m, imgPaint)
            return out
        }
    }
}
