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
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.util.Locale

/**
 * Snap & Pay — OCR scanner that extracts exactly two things:
 *   1. Account number (10-digit NUBAN)
 *   2. Bank name
 * Everything else in the image is ignored. Both fields are read-only:
 * values only ever arrive from OCR or from tapping a detected candidate.
 */
class SnapAndPayActivity : Activity() {

    private companion object {
        const val REQ_CAMERA = 3101
        const val REQ_GALLERY = 3102
        const val REQ_CAMERA_PERM = 3103
        const val MAX_IMAGE_DIM = 1600
    }

    private lateinit var palette: KoraPalette
    private var cameraOutputFile: File? = null
    private lateinit var previewImg: ImageView
    private lateinit var statusTv: TextView
    private lateinit var acctEt: EditText
    private lateinit var bankEt: EditText
    private lateinit var chipsWrap: LinearLayout
    private lateinit var emptyHintTv: TextView

    private val knownBanks = listOf(
        "OPay" to listOf("opay", "o-pay"),
        "PalmPay" to listOf("palmpay", "palm pay"),
        "Kuda" to listOf("kuda"),
        "Moniepoint" to listOf("moniepoint"),
        "GTBank" to listOf("gtbank", "gtb", "guaranty trust"),
        "Access Bank" to listOf("access bank", "access"),
        "Zenith Bank" to listOf("zenith"),
        "UBA" to listOf("uba", "united bank for africa"),
        "First Bank" to listOf("first bank", "firstbank", "fbn"),
        "Fidelity Bank" to listOf("fidelity"),
        "FCMB" to listOf("fcmb", "first city monument"),
        "Union Bank" to listOf("union bank"),
        "Sterling Bank" to listOf("sterling"),
        "Wema Bank" to listOf("wema", "alat"),
        "Stanbic IBTC" to listOf("stanbic"),
        "Polaris Bank" to listOf("polaris", "skye"),
        "Ecobank" to listOf("ecobank"),
        "Keystone Bank" to listOf("keystone"),
        "Jaiz Bank" to listOf("jaiz"),
        "Providus Bank" to listOf("providus")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        palette = KoraKeyTheme.paletteFor(KoraKeyPrefs.getSettings(this).theme)
        applySystemBars()

        val padX = KoraKeyTheme.dp(this, 16f)
        val root = ScrollView(this).apply {
            setBackgroundColor(palette.keyboardBg)
            setPadding(
                padX,
                KoraKeyTheme.dp(this@SnapAndPayActivity, 28f),
                padX,
                KoraKeyTheme.dp(this@SnapAndPayActivity, 20f)
            )
        }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun dp(v: Float) = KoraKeyTheme.dp(this@SnapAndPayActivity, v)

        fun iconLabel(icon: String, label: String, fg: Int, iconSize: Float = 15f): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                addView(TextView(this@SnapAndPayActivity).apply {
                    text = KoraIcons.glyph(icon)
                    textSize = iconSize
                    typeface = KoraIcons.typeface(this@SnapAndPayActivity)
                    setTextColor(fg)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = 8 }
                })
                addView(TextView(this@SnapAndPayActivity).apply {
                    text = label
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(fg)
                })
            }
        }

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
            text = "Snap & Pay"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
        })
        hdrText.addView(TextView(this).apply {
            text = "Scan for account number & bank"
            textSize = 12.5f
            setTextColor(palette.textMuted)
            setPadding(0, 3, 0, 0)
        })
        hdr.addView(hdrText)
        hdr.addView(TextView(this).apply {
            text = KoraIcons.glyph("x-lg")
            textSize = 16f
            typeface = KoraIcons.typeface(this@SnapAndPayActivity)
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
        srcRow.addView(iconLabel("camera-fill", "Snap Photo", palette.accentText).apply {
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            background = KoraKeyTheme.roundedBox(
                this@SnapAndPayActivity, palette.accent,
                radiusDp = 12f, rippleColor = palette.accentSoft
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = 12 }
            setOnClickListener { ensureCameraPermissionThenLaunch() }
        })
        srcRow.addView(iconLabel("image-fill", "Pick Image", palette.keyText).apply {
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            background = KoraKeyTheme.roundedBox(
                this@SnapAndPayActivity, palette.keyModifierBg, palette.border,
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
                this@SnapAndPayActivity, palette.cardBg, palette.border, radiusDp = 12f
            )
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 300
            ).apply { bottomMargin = dp(14f) }
        }
        col.addView(previewImg)

        // ── Status ──────────────────────────────────────────────
        statusTv = TextView(this).apply {
            text = "Snap or pick a bank slip / screenshot. We'll pull out only the account number and bank."
            textSize = 12.5f
            setTextColor(palette.textMuted)
            setPadding(0, 0, 0, dp(14f))
        }
        col.addView(statusTv)

        // ── Results card ────────────────────────────────────────
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
            background = KoraKeyTheme.roundedBox(
                this@SnapAndPayActivity, palette.cardBg, palette.border, radiusDp = 14f
            )
        }

        fun sectionLabel(t: String) = TextView(this).apply {
            text = t
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
            letterSpacing = 0.12f
            setPadding(0, dp(4f), 0, dp(6f))
        }

        // Read-only: values only come from OCR / candidate chips, never typing.
        fun scannedField(hintText: String, sizeSp: Float, spacing: Float) =
            EditText(this).apply {
                hint = hintText
                setTextColor(palette.keyText)
                setHintTextColor(palette.textMuted)
                textSize = sizeSp
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = spacing
                setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
                background = KoraKeyTheme.roundedBox(
                    this@SnapAndPayActivity, palette.inputBg, palette.border, radiusDp = 10f
                )
                inputType = InputType.TYPE_NULL
                isFocusable = false
                isFocusableInTouchMode = false
                isCursorVisible = false
                showSoftInputOnFocus = false
                keyListener = null
            }

        card.addView(sectionLabel("ACCOUNT NUMBER · 10 DIGITS"))
        acctEt = scannedField("Waiting for scan…", 19f, 0.06f)
        card.addView(acctEt)

        card.addView(TextView(this).apply {
            text = "BANK"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
            letterSpacing = 0.12f
            setPadding(0, dp(16f), 0, dp(6f))
        })
        bankEt = scannedField("Waiting for scan…", 16f, 0.02f)
        card.addView(bankEt)

        emptyHintTv = TextView(this).apply {
            text = "Nothing scanned yet."
            textSize = 12f
            setTextColor(palette.textMuted)
            setPadding(0, dp(14f), 0, 0)
        }
        card.addView(emptyHintTv)

        // Candidate chips live inside the card, right under the fields.
        chipsWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(12f), 0, 0)
        }
        card.addView(chipsWrap)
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
                this@SnapAndPayActivity, palette.keyModifierBg, palette.border,
                radiusDp = 12f, rippleColor = palette.keyPressedBg
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { marginEnd = 12 }
            setOnClickListener { finish() }
        })
        btnRow.addView(iconLabel("check-circle-fill", "Use for Payment", palette.accentText).apply {
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
            background = KoraKeyTheme.roundedBox(
                this@SnapAndPayActivity, palette.accent,
                radiusDp = 12f, rippleColor = palette.accentSoft
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f)
            setOnClickListener { submit() }
        })
        col.addView(btnRow)

        root.addView(col)
        setContentView(root)

        // Deep-links from the keyboard open the source straight away; this
        // screen (Snap Photo / Pick Image) is the fallback if the user cancels.
        when {
            intent.getBooleanExtra("auto_camera", false) ->
                window.decorView.post { ensureCameraPermissionThenLaunch() }
            intent.getBooleanExtra("auto_pick", false) ->
                window.decorView.post { launchPicker() }
        }
    }

    private fun launchPicker() {
        val i = Intent(Intent.ACTION_GET_CONTENT).apply { type = "image/*" }
        startActivityForResult(
            Intent.createChooser(i, "Select Bank Details Image"), REQ_GALLERY
        )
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

    private fun fieldText(v: EditText) = v.text.toString().trim()

    private fun refreshEmptyHint() {
        val hasAcct = fieldText(acctEt).isNotEmpty()
        val hasBank = fieldText(bankEt).isNotEmpty()
        emptyHintTv.visibility = if (hasAcct || hasBank) View.GONE else View.VISIBLE
        emptyHintTv.text = "Nothing scanned yet."
    }

    private fun submit() {
        val acct = fieldText(acctEt)
        if (!Regex("^\\d{10}$").matches(acct)) {
            setStatus(
                "No 10-digit account number found — take a clearer, closer photo.",
                palette.danger
            )
            return
        }
        val bank = fieldText(bankEt)
        if (bank.isEmpty()) {
            setStatus("No bank detected — tap one of the banks listed in the card.", palette.danger)
            return
        }
        // Account name is intentionally not collected.
        KoraKeyPrefs.setPendingSnapPay(this, acct, bank, "")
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
                "Camera permission denied. Allow it in settings, or use Pick Image.",
                palette.danger
            )
        }
    }

    private fun launchCamera() {
        try {
            val dir = File(cacheDir, "snap_pay").apply { mkdirs() }
            val file = File(dir, "snap_${System.currentTimeMillis()}.jpg")
            cameraOutputFile = file
            val uri = FileProvider.getUriForFile(this, "$packageName.korakey.fileprovider", file)
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val resolved = packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            if (resolved.isEmpty()) {
                setStatus("No camera app found. Use Pick Image instead.", palette.danger)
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
                    if (bmp != null) runOcrOnBitmap(bmp)
                }
            }
            REQ_GALLERY -> {
                val uri: Uri = data?.data ?: return
                try {
                    contentResolver.openInputStream(uri)?.use { stream ->
                        val bmp = BitmapFactory.decodeStream(stream)
                        if (bmp != null) runOcrOnBitmap(bmp)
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

    private fun runOcrOnBitmap(bitmap: Bitmap) {
        previewImg.setImageBitmap(bitmap)
        previewImg.visibility = View.VISIBLE
        setStatus("Scanning for account number & bank…", palette.accent)

        val image = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                val raw = visionText.text
                if (raw.isBlank()) {
                    setStatus("No text detected. Try a clearer, closer photo.", palette.danger)
                    return@addOnSuccessListener
                }
                parseAndPopulate(raw)
            }
            .addOnFailureListener { e ->
                setStatus("OCR error: ${e.message}", palette.danger)
            }
    }

    /** Extracts only the account number and the bank name — nothing else. */
    private fun parseAndPopulate(rawText: String) {
        val normalizedAll = rawText.replace(Regex("[\\s-]"), "")

        // 1. 10-digit Nigerian NUBAN account numbers
        val acctCandidates = LinkedHashSet<String>()
        Regex("\\b\\d{10}\\b").findAll(rawText).forEach { acctCandidates.add(it.value) }
        Regex("\\d{10}").findAll(normalizedAll).forEach { acctCandidates.add(it.value) }
        val firstAcct = acctCandidates.firstOrNull().orEmpty()
        if (firstAcct.isNotEmpty()) acctEt.setText(firstAcct)

        // 2. Bank name from a known list
        val lower = rawText.lowercase(Locale.US)
        val detectedBanks = knownBanks
            .filter { (_, kws) -> kws.any { lower.contains(it) } }
            .map { it.first }
        if (detectedBanks.isNotEmpty()) bankEt.setText(detectedBanks.first())

        val hasAcct = fieldText(acctEt).isNotEmpty()
        val hasBank = fieldText(bankEt).isNotEmpty()

        setStatus(
            when {
                hasAcct && hasBank -> "Done — account number and bank captured."
                hasAcct -> "Account number found. Now tap the bank below."
                else -> "Couldn't read an account number. Try a sharper, well-lit photo."
            },
            if (hasAcct) palette.accent else palette.danger
        )

        refreshEmptyHint()
        renderChips(acctCandidates, detectedBanks, hasAcct, hasBank)
    }

    private fun renderChips(
        acctCandidates: Collection<String>,
        detectedBanks: Collection<String>,
        hasAcct: Boolean,
        hasBank: Boolean
    ) {
        chipsWrap.removeAllViews()

        val needBankPicker = hasAcct && !hasBank
        val show = acctCandidates.size > 1 || detectedBanks.size > 1 || needBankPicker
        if (!show) {
            chipsWrap.visibility = View.GONE
            return
        }
        chipsWrap.visibility = View.VISIBLE

        fun chipGroup(title: String, items: List<String>, perRow: Int, onPick: (String) -> Unit) {
            if (items.isEmpty()) return
            chipsWrap.addView(TextView(this).apply {
                text = title
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                letterSpacing = 0.1f
                setTextColor(palette.textMuted)
                setPadding(0, dp(6f), 0, dp(6f))
            })
            items.chunked(perRow).forEach { chunk ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                chunk.forEach { item ->
                    row.addView(TextView(this).apply {
                        text = item
                        textSize = 12f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(palette.keyText)
                        setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
                        background = KoraKeyTheme.roundedBox(
                            this@SnapAndPayActivity,
                            palette.inputBg,
                            palette.accent,
                            borderWidthDp = 1f,
                            radiusDp = 14f,
                            rippleColor = palette.accentSoft
                        )
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(8f); bottomMargin = dp(8f) }
                        setOnClickListener { onPick(item) }
                    })
                }
                chipsWrap.addView(row)
            }
        }

        if (acctCandidates.size > 1) {
            chipGroup("OTHER NUMBERS FOUND", acctCandidates.toList(), 2) { acctEt.setText(it) }
        }
        if (detectedBanks.size > 1) {
            chipGroup("OTHER BANKS FOUND", detectedBanks.toList(), 3) { bankEt.setText(it) }
        }
        if (needBankPicker) {
            chipGroup("SELECT BANK", knownBanks.map { it.first }, 3) { bankEt.setText(it) }
        }
    }

    private fun dp(v: Float) = KoraKeyTheme.dp(this, v)
}
