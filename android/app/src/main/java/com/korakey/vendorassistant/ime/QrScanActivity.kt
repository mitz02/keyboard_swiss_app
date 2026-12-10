package com.korakey.vendorassistant.ime

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.io.File

/**
 * Scan to Pay — real QR capture.
 *
 * Sources: system camera or a gallery image. Both are decoded with ML Kit
 * barcode scanning (QR only). The raw payload is handed back to the IME
 * through KoraKeyPrefs so the Send Money panel can show the detected card.
 */
class QrScanActivity : Activity() {

    private companion object {
        const val REQ_CAMERA = 4101
        const val REQ_GALLERY = 4102
        const val REQ_CAMERA_PERM = 4103
        const val MAX_IMAGE_DIM = 1600
    }

    private lateinit var palette: KoraPalette
    private var cameraOutputFile: File? = null
    private lateinit var previewImg: ImageView
    private lateinit var statusTv: TextView
    private lateinit var contentTv: TextView
    private lateinit var useBtn: LinearLayout

    private var decodedPayload: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        palette = KoraKeyTheme.paletteFor(KoraKeyPrefs.getSettings(this).theme)
        applySystemBars()

        fun dp(v: Float) = KoraKeyTheme.dp(this@QrScanActivity, v)

        fun iconLabel(icon: String, label: String, fg: Int, iconSize: Float = 15f): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(TextView(this@QrScanActivity).apply {
                    text = KoraIcons.glyph(icon)
                    textSize = iconSize
                    typeface = KoraIcons.typeface(this@QrScanActivity)
                    setTextColor(fg)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = 8 }
                })
                addView(TextView(this@QrScanActivity).apply {
                    text = label
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(fg)
                })
            }
        }

        val padX = dp(16f)
        val root = ScrollView(this).apply {
            setBackgroundColor(palette.keyboardBg)
            setPadding(padX, dp(28f), padX, dp(20f))
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // ── Header ──────────────────────────────────────────────
        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 6)
        }
        val hdrText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        hdrText.addView(TextView(this).apply {
            text = "Scan to Pay"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
        })
        hdrText.addView(TextView(this).apply {
            text = "Scan a QR code with the camera or upload an image"
            textSize = 12.5f
            setTextColor(palette.textMuted)
            setPadding(0, 3, 0, 0)
        })
        hdr.addView(hdrText)
        hdr.addView(TextView(this).apply {
            text = KoraIcons.glyph("x-lg")
            textSize = 16f
            typeface = KoraIcons.typeface(this@QrScanActivity)
            setTextColor(palette.textMuted)
            setPadding(20, 12, 12, 12)
            contentDescription = "Close"
            setOnClickListener { finish() }
        })
        col.addView(hdr)

        // ── Source buttons ──────────────────────────────────────
        val srcRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(18f), 0, dp(18f))
        }
        srcRow.addView(iconLabel("camera-fill", "Open Camera", Color.WHITE).apply {
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            background = KoraKeyTheme.roundedBox(
                this@QrScanActivity, palette.accent,
                radiusDp = 12f, rippleColor = palette.accentSoft
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = 12 }
            setOnClickListener { ensureCameraPermissionThenLaunch() }
        })
        srcRow.addView(iconLabel("image-fill", "Upload Image", palette.keyText).apply {
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            background = KoraKeyTheme.roundedBox(
                this@QrScanActivity, palette.keyModifierBg, palette.border,
                radiusDp = 12f, rippleColor = palette.keyPressedBg
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { launchPicker() }
        })
        col.addView(srcRow)

        // ── Preview ─────────────────────────────────────────────
        previewImg = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
            background = KoraKeyTheme.roundedBox(
                this@QrScanActivity, palette.cardBg, palette.border, radiusDp = 12f
            )
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 280
            ).apply { bottomMargin = dp(14f) }
        }
        col.addView(previewImg)

        // ── Status ──────────────────────────────────────────────
        statusTv = TextView(this).apply {
            text = "Point your camera at a payment QR code, or upload a screenshot of one."
            textSize = 12.5f
            setTextColor(palette.textMuted)
            setPadding(0, 0, 0, dp(14f))
        }
        col.addView(statusTv)

        // ── Decoded content card ────────────────────────────────
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
            background = KoraKeyTheme.roundedBox(
                this@QrScanActivity, palette.cardBg, palette.border, radiusDp = 14f
            )
        }
        card.addView(TextView(this).apply {
            text = "QR CONTENT"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
            letterSpacing = 0.12f
            setPadding(0, 0, 0, dp(8f))
        })
        contentTv = TextView(this).apply {
            text = "Nothing scanned yet."
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
            setLineSpacing(dp(4f).toFloat(), 1.1f)
        }
        card.addView(contentTv)
        col.addView(card)

        // ── Actions ─────────────────────────────────────────────
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(24f), 0, 0)
        }
        btnRow.addView(iconLabel("x-lg", "Cancel", palette.keyText).apply {
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            background = KoraKeyTheme.roundedBox(
                this@QrScanActivity, palette.keyModifierBg, palette.border,
                radiusDp = 12f, rippleColor = palette.keyPressedBg
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = 12 }
            setOnClickListener { finish() }
        })
        useBtn = iconLabel("check-circle-fill", "Use for Payment", palette.textMuted).apply {
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            background = KoraKeyTheme.roundedBox(
                this@QrScanActivity, palette.keyModifierBg, palette.border,
                radiusDp = 12f
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f)
            isEnabled = false
            alpha = 0.6f
            setOnClickListener { submit() }
        }
        btnRow.addView(useBtn)
        col.addView(btnRow)

        root.addView(col)
        setContentView(root)

        // The IME buttons deep-link straight into one of the two sources.
        when {
            intent.getBooleanExtra("auto_camera", false) ->
                window.decorView.post { ensureCameraPermissionThenLaunch() }
            intent.getBooleanExtra("auto_pick", false) ->
                window.decorView.post { launchPicker() }
        }
    }

    private fun launchPicker() {
        val i = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
        startActivityForResult(Intent.createChooser(i, "Select a QR image"), REQ_GALLERY)
    }

    private fun applySystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.statusBarColor = palette.toolbarBg
            val luminance = (
                0.299 * Color.red(palette.toolbarBg) +
                    0.587 * Color.green(palette.toolbarBg) +
                    0.114 * Color.blue(palette.toolbarBg)
                ) / 255.0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val flags = window.decorView.systemUiVisibility
                window.decorView.systemUiVisibility = if (luminance > 0.5) {
                    flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                } else {
                    flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                }
            }
        }
    }

    private fun setStatus(text: String, color: Int) {
        statusTv.text = text
        statusTv.setTextColor(color)
    }

    private fun submit() {
        val payload = decodedPayload
        if (payload.isNullOrBlank()) {
            setStatus("Scan or upload a QR code first.", palette.danger)
            return
        }
        KoraKeyPrefs.setPendingQrScan(this, payload)
        KoraKeyPrefs.setPendingReturnPanel(this, "send_money")
        finish()
    }

    private fun ensureCameraPermissionThenLaunch() {
        val granted = checkSelfPermission(android.Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCamera()
        } else {
            setStatus("Requesting camera permission…", palette.textSecondary)
            requestPermissions(arrayOf(android.Manifest.permission.CAMERA), REQ_CAMERA_PERM)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_CAMERA_PERM) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            launchCamera()
        } else {
            setStatus(
                "Camera permission denied. Allow it in settings, or use Upload Image.",
                palette.danger
            )
        }
    }

    private fun launchCamera() {
        try {
            val dir = File(cacheDir, "qr_scan").apply { mkdirs() }
            val file = File(dir, "qr_${System.currentTimeMillis()}.jpg")
            cameraOutputFile = file
            val uri = FileProvider.getUriForFile(this, "$packageName.korakey.fileprovider", file)
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val resolved = packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            if (resolved.isEmpty()) {
                setStatus("No camera app found. Use Upload Image instead.", palette.danger)
                return
            }
            for (info in resolved) {
                runCatching {
                    grantUriPermission(
                        info.activityInfo.packageName,
                        uri,
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            startActivityForResult(intent, REQ_CAMERA)
        } catch (e: Exception) {
            setStatus("Unable to open camera: ${e.message}", palette.danger)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQ_CAMERA -> {
                val f = cameraOutputFile ?: return
                if (f.exists()) {
                    val bmp = decodeScaled(f.absolutePath)
                    if (bmp != null) runQrOnBitmap(bmp)
                }
            }
            REQ_GALLERY -> {
                val uri: Uri = data?.data ?: return
                try {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream)
                        if (bmp != null) runQrOnBitmap(bmp)
                    }
                } catch (e: Exception) {
                    setStatus("Could not load image: ${e.message}", palette.danger)
                }
            }
        }
    }

    private fun decodeScaled(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > MAX_IMAGE_DIM || bounds.outHeight / sample > MAX_IMAGE_DIM) {
            sample *= 2
        }
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun runQrOnBitmap(bitmap: Bitmap) {
        previewImg.setImageBitmap(bitmap)
        previewImg.visibility = View.VISIBLE
        setStatus("Looking for a QR code…", palette.accent)

        val image = InputImage.fromBitmap(bitmap, 0)
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
        val scanner = BarcodeScanning.getClient(options)
        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                val value = barcodes.firstNotNullOfOrNull { it.rawValue }
                if (value.isNullOrBlank()) {
                    setStatus("No QR code found — try a closer, sharper image.", palette.danger)
                    return@addOnSuccessListener
                }
                onDecoded(value)
            }
            .addOnFailureListener { e ->
                setStatus("Scan error: ${e.message}", palette.danger)
            }
    }

    private fun onDecoded(value: String) {
        decodedPayload = value
        contentTv.text = value
        contentTv.setTextColor(palette.keyText)
        setStatus("QR detected — tap Use for Payment.", palette.accent)
        useBtn.isEnabled = true
        useBtn.alpha = 1f
        useBtn.background = KoraKeyTheme.roundedBox(
            this, palette.accent, radiusDp = 12f, rippleColor = palette.accentSoft
        )
        (useBtn.layoutParams as LinearLayout.LayoutParams).weight = 1.4f
        useBtn.requestLayout()
    }

    private fun dp(v: Float) = KoraKeyTheme.dp(this, v)
}
