package com.korakey.vendorassistant.ime

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.korakey.vendorassistant.R
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KoraKeyVendorPanels(
    private val context: Context,
    private val onInsertText: (String) -> Unit,
    private val onBackToKeys: () -> Unit,
    private val onOpenTools: () -> Unit,
    private val onRebuild: () -> Unit,
    private val onTogglePayVoice: (Boolean) -> Unit = {},
    private val onRenderKeyboard: (LinearLayout, KoraPalette) -> Unit = { _, _ -> },
    private val onSetInlineEdit: (android.widget.EditText?) -> Unit = {}
) {
    // Receipt state
    private var receiptDelivery = 2500
    private var receiptTab = "preview" // preview, customize
    private var receiptTemplate = "classic" // classic (existing), thermal (Classic Thermal Receipt)
    private var receiptDateLabel: String? = null
    private var receiptPaymentMethod = "Bank Transfer"
    private var receiptStatus = "PAID" // PAID, PENDING
    private var receiptNo = "#KR-2513"
    private var showColorPicker = false
    private var pickerHue = 262f
    private var pickerSat = 0.76f
    private var pickerVal = 0.93f

    fun setReceiptTab(tab: String) {
        receiptTab = tab
    }

    // Pay state
    private var payMode = "choose" // choose, voice, qr, snap, paste, bank
    private var payQrTab = "scan" // scan, create
    private var payKoraId = "AB4K"
    private var payAmount = 10000
    private var payAmountText = "10000"
    private var payNote = ""
    private var payPasteText = ""
    private var payScanned: Triple<String, String, Int>? = null
    private var paySnap: Triple<String, String, Int>? = null
    private var payReceipt: String? = null
    private var payInlineId: String? = null
    private var payBank = "OPay"
    private var payAccountNum = "8034567890"
    private var payAccountName = ""

    fun applySnapPayDetails(accountNumber: String, bankName: String, accountName: String) {
        payMode = "bank"
        if (accountNumber.isNotBlank()) payAccountNum = accountNumber
        if (bankName.isNotBlank()) {
            val idx = PAY_BANK_NAMES.indexOfFirst {
                it.equals(bankName, ignoreCase = true) ||
                    it.startsWith(bankName, ignoreCase = true) ||
                    bankName.startsWith(it, ignoreCase = true)
            }
            payBank = if (idx >= 0) PAY_BANK_IDS[idx] else bankName
        }
        payAccountName = accountName
    }

    /** QR payload decoded by [QrScanActivity] → reopen Scan to Pay on the detected card. */
    fun applyScannedQr(payload: String) {
        payMode = "qr"
        payQrTab = "scan"
        payReceipt = null
        payScanned = parseQrPayload(payload)
    }

    private fun parseQrPayload(raw: String): Triple<String, String, Int> {
        val text = raw.trim().replace(Regex("\\s+"), " ")
        Regex("^KORA:([^:\\s]+):(\\d+):(.*)$", RegexOption.IGNORE_CASE).find(text)?.let { m ->
            val id = m.groupValues[1]
            val amt = m.groupValues[2].toIntOrNull() ?: 0
            val note = m.groupValues[3].trim()
            return Triple(note.ifBlank { "Kora payment" }, id, amt)
        }
        val naira = Regex("[\u20A6]\\s*([\\d,]+)").find(text)
            ?.groupValues?.get(1)?.replace(",", "")?.toIntOrNull()
        val amount = naira ?: Regex("\\b(\\d{3,})\\b").find(text)
            ?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val name = if (text.length > 48) text.take(48).trimEnd() + "\u2026" else text
        return Triple(name.ifBlank { "Scanned QR" }, "QR", amount)
    }
    private var payVoiceListening = false
    private var payVoiceStatus = "Tap mic & say e.g. \"Send 40k to Mum\""
    private var payVoiceText = ""
    private var payVoicePartial = ""
    private var payVoiceEditing = false

    fun updatePayVoiceState(listening: Boolean, status: String) {
        payVoiceListening = listening
        payVoiceStatus = status
    }

    fun onPayVoicePartial(partial: String) {
        payVoicePartial = partial
    }

    fun onPayVoiceFinal(segment: String) {
        if (segment.isNotBlank()) {
            payVoiceText = if (payVoiceText.isBlank()) segment else "${payVoiceText.trimEnd()} $segment"
        }
        payVoicePartial = ""
        payVoiceListening = false
        payVoiceStatus = if (payVoiceText.isNotBlank()) "Tap text to edit or tap Send" else "Tap mic to try again"
    }

    // Airtime state
    private var airtimeMode = "airtime" // airtime, data
    private var airtimeNetwork = "MTN"
    private var airtimePhone = "0816 6411 207"
    private var airtimeAmount = 1000
    private var airtimeCustomAmount = 0 // 0 = use tier amount
    private var airtimeCustomEntry = false // inline digit pad active
    private var airtimeCustomBuffer = ""
    private var airtimeUseVoucher = false
    private var airtimePayStep = "form" // form, confirm, pin
    private var airtimePinBuffer = ""
    private var airtimePendingPayload = ""
    private val airtimeMainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var airtimePinSubmitRunnable: Runnable? = null
    private var selectedDataIdx = 0

    private fun dp(v: Float): Int = KoraKeyTheme.dp(context, v)
    private fun naira(amount: Int): String = "₦${NumberFormat.getNumberInstance(Locale.US).format(amount)}"

    private fun makeHeader(title: String, palette: KoraPalette): LinearLayout {
        return KoraKeyTheme.makeModalHeader(
            context = context,
            title = title,
            palette = palette,
            onKeysClick = onBackToKeys,
            onToolsClick = onOpenTools,
            onCloseClick = onBackToKeys
        )
    }

    // ==================== 1. RECEIPT PANEL ====================
    fun renderReceiptPanel(body: LinearLayout, palette: KoraPalette, panelHeightPx: Int) {
        val lightPalette = KoraKeyTheme.LIGHT
        body.setBackgroundColor(Color.parseColor("#F8FAFC"))
        body.addView(makeHeader("Receipt Generator", lightPalette))

        val overlayHost = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val scroll = ScrollView(context).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(8f), dp(12f), dp(82f))
        }

        val brand = KoraKeyPrefs.getReceiptBrand(context)
        val customer = KoraKeyPrefs.getReceiptCustomer(context)
        val items = KoraKeyPrefs.getReceiptItems(context)
        val brandAccent = try { Color.parseColor(brand.accentHex) } catch (_: Exception) { palette.accent }
        val softAccent = Color.argb(30, Color.red(brandAccent), Color.green(brandAccent), Color.blue(brandAccent))

        receiptTemplate = KoraKeyPrefs.getReceiptTemplate(context)
        if (receiptDateLabel == null) {
            receiptDateLabel = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date())
        }

        // Preview | Customize tab switcher
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8f))
        }
        for ((tId, tLabel) in listOf("preview" to "Receipt Preview", "customize" to "Customize & Logo")) {
            val active = receiptTab == tId
            tabRow.addView(TextView(context).apply {
                text = tLabel
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) Color.WHITE else palette.textSecondary)
                setPadding(0, dp(9f), 0, dp(9f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) brandAccent else palette.cardBg,
                    palette.border,
                    radiusDp = 9f
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    receiptTab = tId
                    onRebuild()
                }
            })
        }
        col.addView(tabRow)

        if (receiptTab == "customize") {
            // Logo section
            val logoCard = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
            }
            val logoThumb = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = KoraKeyTheme.roundedBox(context, Color.WHITE, palette.border, radiusDp = 10f)
                clipToOutline = true
                layoutParams = LinearLayout.LayoutParams(dp(50f), dp(50f)).apply { marginEnd = dp(10f) }
                if (brand.logoPath.isNotEmpty() && File(brand.logoPath).exists()) {
                    setImageBitmap(BitmapFactory.decodeFile(brand.logoPath))
                } else {
                    setImageResource(R.mipmap.ic_launcher)
                }
            }
            logoCard.addView(logoThumb)
            val logoBtns = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            logoBtns.addView(TextView(context).apply {
                text = "Business Logo"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
            })
            val logoBtnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(6f), 0, 0)
            }
            logoBtnRow.addView(TextView(context).apply {
                text = "Upload Logo"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
                background = KoraKeyTheme.roundedBox(context, brandAccent, radiusDp = 8f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    KoraKeyPrefs.setPendingReturnPanel(context, "receipt_customize")
                    val i = Intent(context, ReceiptLogoPickerActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(i)
                }
            })
            if (brand.logoPath.isNotEmpty()) {
                logoBtnRow.addView(TextView(context).apply {
                    text = "Reset"
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(palette.textSecondary)
                    setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
                    background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 8f)
                    setOnClickListener {
                        KoraKeyPrefs.saveReceiptBrand(context, brand.copy(logoPath = ""))
                        onRebuild()
                    }
                })
            }
            logoBtns.addView(logoBtnRow)
            logoCard.addView(logoBtns)
            col.addView(logoCard)

            // Business & Customer Info Card
            val infoCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
            }
            infoCard.addView(TextView(context).apply {
                text = "${brand.businessName}\n${brand.tagline} • ${brand.phone}\nCustomer: $customer"
                textSize = 12f
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, dp(8f))
            })
            infoCard.addView(TextView(context).apply {
                text = "Edit Business, Phone & Customer Info"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
                background = KoraKeyTheme.roundedBox(context, brandAccent, radiusDp = 8f)
                setOnClickListener {
                    KoraKeyPrefs.setPendingReturnPanel(context, "receipt_customize")
                    val i = Intent(context, ReceiptEditActivity::class.java).apply {
                        putExtra("mode", "edit_brand")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(i)
                }
            })
            col.addView(infoCard)

            // Expandable Full-Spectrum Color Picker
            val colorTrigger = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) }
                setOnClickListener {
                    val hsv = FloatArray(3)
                    Color.colorToHSV(brandAccent, hsv)
                    pickerHue = hsv[0]
                    pickerSat = hsv[1]
                    pickerVal = hsv[2]
                    showColorPicker = !showColorPicker
                    onRebuild()
                }
            }
            colorTrigger.addView(View(context).apply {
                background = KoraKeyTheme.roundedBox(context, brandAccent, Color.WHITE, radiusDp = 14f)
                layoutParams = LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginEnd = dp(10f) }
            })
            colorTrigger.addView(TextView(context).apply {
                text = "Receipt Accent Color (${brand.accentHex.uppercase()})"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            colorTrigger.addView(TextView(context).apply {
                text = if (showColorPicker) "▲ Close" else "▼ Pick Any Color"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(brandAccent)
            })
            col.addView(colorTrigger)

            if (showColorPicker) {
                val pickerBox = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12f), dp(10f), dp(12f), dp(12f))
                    background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
                }

                val liveHexLabel = TextView(context).apply {
                    text = "Drag below to pick any color • ${brand.accentHex.uppercase()}"
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(palette.textSecondary)
                    setPadding(0, 0, 0, dp(6f))
                }
                pickerBox.addView(liveHexLabel)

                // 2D Hue + Saturation Canvas
                val hueSatView = object : View(context) {
                    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
                    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = dp(2.5f).toFloat()
                        color = Color.WHITE
                    }
                    override fun onDraw(canvas: Canvas) {
                        val w = width.toFloat()
                        val h = height.toFloat()
                        val hues = intArrayOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED)
                        p.shader = LinearGradient(0f, 0f, w, 0f, hues, null, Shader.TileMode.CLAMP)
                        canvas.drawRect(0f, 0f, w, h, p)
                        p.shader = LinearGradient(0f, 0f, 0f, h, Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP)
                        canvas.drawRect(0f, 0f, w, h, p)
                        p.shader = null
                        val cx = (pickerHue / 360f) * w
                        val cy = (1f - pickerSat) * h
                        canvas.drawCircle(cx, cy, dp(7f).toFloat(), ringPaint)
                    }
                    override fun onTouchEvent(event: MotionEvent): Boolean {
                        parent.requestDisallowInterceptTouchEvent(true)
                        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE || event.action == MotionEvent.ACTION_UP) {
                            val w = width.coerceAtLeast(1).toFloat()
                            val h = height.coerceAtLeast(1).toFloat()
                            pickerHue = ((event.x / w).coerceIn(0f, 1f)) * 360f
                            pickerSat = 1f - (event.y / h).coerceIn(0f, 1f)
                            val picked = Color.HSVToColor(floatArrayOf(pickerHue, pickerSat, pickerVal))
                            val hex = String.format("#%06X", 0xFFFFFF and picked)
                            KoraKeyPrefs.saveReceiptBrand(context, KoraKeyPrefs.getReceiptBrand(context).copy(accentHex = hex))
                            liveHexLabel.text = "Selected: $hex"
                            invalidate()
                            if (event.action == MotionEvent.ACTION_UP) onRebuild()
                            return true
                        }
                        return super.onTouchEvent(event)
                    }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110f)).apply { bottomMargin = dp(8f) }
                }
                pickerBox.addView(hueSatView)

                // Brightness / Value Bar
                val valBar = object : View(context) {
                    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
                    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = dp(2.5f).toFloat()
                        color = Color.WHITE
                    }
                    override fun onDraw(canvas: Canvas) {
                        val w = width.toFloat()
                        val h = height.toFloat()
                        val full = Color.HSVToColor(floatArrayOf(pickerHue, pickerSat, 1f))
                        p.shader = LinearGradient(0f, 0f, w, 0f, Color.BLACK, full, Shader.TileMode.CLAMP)
                        canvas.drawRoundRect(0f, 0f, w, h, dp(6f).toFloat(), dp(6f).toFloat(), p)
                        p.shader = null
                        val cx = pickerVal.coerceIn(0f, 1f) * w
                        canvas.drawCircle(cx, h / 2f, dp(6f).toFloat(), thumbPaint)
                    }
                    override fun onTouchEvent(event: MotionEvent): Boolean {
                        parent.requestDisallowInterceptTouchEvent(true)
                        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE || event.action == MotionEvent.ACTION_UP) {
                            val w = width.coerceAtLeast(1).toFloat()
                            pickerVal = (event.x / w).coerceIn(0.05f, 1f)
                            val picked = Color.HSVToColor(floatArrayOf(pickerHue, pickerSat, pickerVal))
                            val hex = String.format("#%06X", 0xFFFFFF and picked)
                            KoraKeyPrefs.saveReceiptBrand(context, KoraKeyPrefs.getReceiptBrand(context).copy(accentHex = hex))
                            liveHexLabel.text = "Selected: $hex"
                            invalidate()
                            if (event.action == MotionEvent.ACTION_UP) onRebuild()
                            return true
                        }
                        return super.onTouchEvent(event)
                    }
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24f)).apply { bottomMargin = dp(10f) }
                }
                pickerBox.addView(valBar)

                // 24-color quick spectrum
                val spectrum = listOf(
                    "#25C16F", "#10B981", "#059669", "#14B8A6", "#06B6D4", "#0EA5E9",
                    "#2563EB", "#4F46E5", "#7C3AED", "#8B5CF6", "#A855F7", "#D946EF",
                    "#EC4899", "#F43F5E", "#EF4444", "#EA580C", "#F97316", "#F59E0B",
                    "#EAB308", "#84CC16", "#374151", "#1E293B", "#111827", "#000000"
                )
                for (rowHex in spectrum.chunked(8)) {
                    val sRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 0, 0, dp(6f))
                    }
                    for (hex in rowHex) {
                        val active = brand.accentHex.equals(hex, ignoreCase = true)
                        sRow.addView(TextView(context).apply {
                            text = if (active) "✓" else ""
                            textSize = 11f
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            setTextColor(Color.WHITE)
                            background = KoraKeyTheme.roundedBox(
                                context,
                                Color.parseColor(hex),
                                if (active) Color.WHITE else Color.TRANSPARENT,
                                radiusDp = 14f
                            )
                            layoutParams = LinearLayout.LayoutParams(0, dp(28f), 1f).apply { marginEnd = dp(5f) }
                            setOnClickListener {
                                val hsv = FloatArray(3)
                                Color.colorToHSV(Color.parseColor(hex), hsv)
                                pickerHue = hsv[0]; pickerSat = hsv[1]; pickerVal = hsv[2]
                                KoraKeyPrefs.saveReceiptBrand(context, brand.copy(accentHex = hex))
                                onRebuild()
                            }
                        })
                    }
                    pickerBox.addView(sRow)
                }
                col.addView(pickerBox)
            }

            scroll.addView(col)
            body.addView(scroll)
            return
        }

        // ==================== TEMPLATE PICKER (visual previews) ====================
        val tplRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8f))
        }
        for ((tplId, tplLabel) in listOf("classic" to "Modern", "thermal" to "Classic Thermal")) {
            val active = receiptTemplate == tplId
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    receiptTemplate = tplId
                    KoraKeyPrefs.saveReceiptTemplate(context, tplId)
                    onRebuild()
                }
            }
            val thumb = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    Color.WHITE,
                    if (active) brandAccent else palette.border,
                    borderWidthDp = if (active) 2f else 1f,
                    radiusDp = 8f
                )
                clipToOutline = true
            }
            thumb.addView(if (tplId == "classic") classicThumbView(brandAccent) else thermalThumbView())
            cell.addView(thumb)
            cell.addView(TextView(context).apply {
                text = tplLabel
                textSize = 10.5f
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                gravity = Gravity.CENTER
                setTextColor(if (active) brandAccent else palette.textSecondary)
                setPadding(0, dp(4f), 0, 0)
            })
            tplRow.addView(cell)
        }
        col.addView(tplRow)

        // ==================== RECEIPT PREVIEW TAB ====================
        // 1. Items Management Bar
        val itemsHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6f))
        }
        itemsHeader.addView(TextView(context).apply {
            text = "Items (${items.size})"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        itemsHeader.addView(TextView(context).apply {
            text = "+ Add Item"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(10f), dp(5f), dp(10f), dp(5f))
            background = KoraKeyTheme.roundedBox(context, brandAccent, radiusDp = 8f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) }
            setOnClickListener {
                KoraKeyPrefs.setPendingReturnPanel(context, "receipt")
                val i = Intent(context, ReceiptEditActivity::class.java).apply {
                    putExtra("mode", "add_item")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(i)
            }
        })
        itemsHeader.addView(TextView(context).apply {
            text = "Reset"
            textSize = 11f
            setTextColor(palette.textSecondary)
            setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 8f)
            setOnClickListener {
                KoraKeyPrefs.saveReceiptItems(context, KoraKeyPrefs.defaultReceiptItems())
                onRebuild()
            }
        })
        col.addView(itemsHeader)

        // Editable item chips row
        for (idx in items.indices) {
            val receiptItem = items[idx]
            val itemRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 8f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(5f) }
            }
            itemRow.addView(TextView(context).apply {
                text = "${receiptItem.name} (${naira(receiptItem.unitPriceNaira)})"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            itemRow.addView(TextView(context).apply {
                text = "−"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.keyText)
                background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, radiusDp = 6f)
                layoutParams = LinearLayout.LayoutParams(dp(26f), dp(24f)).apply { marginEnd = dp(4f) }
                setOnClickListener {
                    val list = items.toMutableList()
                    if (receiptItem.qty > 1) list[idx] = receiptItem.copy(qty = receiptItem.qty - 1)
                    KoraKeyPrefs.saveReceiptItems(context, list)
                    onRebuild()
                }
            })
            itemRow.addView(TextView(context).apply {
                text = "${receiptItem.qty}"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.keyText)
                layoutParams = LinearLayout.LayoutParams(dp(22f), ViewGroup.LayoutParams.WRAP_CONTENT)
            })
            itemRow.addView(TextView(context).apply {
                text = "+"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.keyText)
                background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, radiusDp = 6f)
                layoutParams = LinearLayout.LayoutParams(dp(26f), dp(24f)).apply { marginStart = dp(4f); marginEnd = dp(6f) }
                setOnClickListener {
                    val list = items.toMutableList()
                    list[idx] = receiptItem.copy(qty = receiptItem.qty + 1)
                    KoraKeyPrefs.saveReceiptItems(context, list)
                    onRebuild()
                }
            })
            if (items.size > 1) {
                itemRow.addView(TextView(context).apply {
                    text = "×"
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(palette.danger)
                    layoutParams = LinearLayout.LayoutParams(dp(24f), dp(24f))
                    setOnClickListener {
                        val list = items.toMutableList()
                        list.removeAt(idx)
                        KoraKeyPrefs.saveReceiptItems(context, list)
                        onRebuild()
                    }
                })
            }
            col.addView(itemRow)
        }

        // Delivery fee + Status row
        val optRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4f), 0, dp(6f))
        }
        for (fee in listOf(0, 1500, 2500, 4000)) {
            val active = receiptDelivery == fee
            optRow.addView(TextView(context).apply {
                text = if (fee == 0) "Free Del" else "+${naira(fee)}"
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) Color.WHITE else palette.textSecondary)
                setPadding(dp(4f), dp(6f), dp(4f), dp(6f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) brandAccent else palette.cardBg,
                    palette.border,
                    radiusDp = 8f
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) }
                setOnClickListener {
                    receiptDelivery = fee
                    onRebuild()
                }
            })
        }
        optRow.addView(TextView(context).apply {
            text = receiptStatus
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
            background = KoraKeyTheme.roundedBox(
                context,
                if (receiptStatus == "PAID") Color.parseColor("#16A34A") else Color.parseColor("#D97706"),
                radiusDp = 8f
            )
            setOnClickListener {
                receiptStatus = if (receiptStatus == "PAID") "PENDING" else "PAID"
                onRebuild()
            }
        })
        col.addView(optRow)

        // Payment Method pills
        val pmRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10f))
        }
        for (pm in listOf("Bank Transfer", "KoraPay", "POS", "Cash")) {
            val active = receiptPaymentMethod == pm
            pmRow.addView(TextView(context).apply {
                text = pm
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) brandAccent else palette.textSecondary)
                setPadding(dp(4f), dp(6f), dp(4f), dp(6f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) softAccent else palette.cardBg,
                    if (active) brandAccent else palette.border,
                    radiusDp = 8f
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) }
                setOnClickListener {
                    receiptPaymentMethod = pm
                    onRebuild()
                }
            })
        }
        col.addView(pmRow)

        // ==================== VISUAL RECEIPT CARD (MATCHING DESIGN) ====================
        val subtotal = items.sumOf { it.unitPriceNaira * it.qty }
        val total = subtotal + receiptDelivery
        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date())

        val logoBitmap = try {
            if (brand.logoPath.isNotEmpty() && File(brand.logoPath).exists()) {
                BitmapFactory.decodeFile(brand.logoPath)
            } else {
                val d = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
                if (d != null) {
                    val b = Bitmap.createBitmap(dp(64f), dp(64f), Bitmap.Config.ARGB_8888)
                    val dc = Canvas(b)
                    d.setBounds(0, 0, b.width, b.height)
                    d.draw(dc)
                    b
                } else null
            }
        } catch (_: Exception) {
            null
        }

        val paper: LinearLayout = if (receiptTemplate == "thermal") {
            buildThermalReceiptPaper(
                brand, items, customer, receiptPaymentMethod, receiptStatus,
                receiptNo, receiptDelivery, total, receiptDateLabel ?: dateStr
            )
        } else {
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(18f), dp(18f), dp(18f))
            background = object : android.graphics.drawable.Drawable() {
                private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                private val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F3F4F6") }
                private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#CBD5E1")
                    style = Paint.Style.STROKE
                    strokeWidth = dp(1.5f).toFloat()
                    pathEffect = DashPathEffect(floatArrayOf(dp(4f).toFloat(), dp(4f).toFloat()), 0f)
                }
                private val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 18 }
                private val clipPath = android.graphics.Path()
                private val rectF = android.graphics.RectF()

                override fun draw(canvas: Canvas) {
                    val b = bounds
                    if (b.isEmpty) return
                    val w = b.width().toFloat()
                    val h = b.height().toFloat()
                    rectF.set(b)

                    canvas.save()
                    clipPath.reset()
                    clipPath.addRect(rectF, android.graphics.Path.Direction.CW)
                    canvas.clipPath(clipPath)

                    // White card base
                    canvas.drawRect(rectF, bgPaint)

                    // Subtle smaller circular shapes on sides (#F3F4F6)
                    canvas.drawCircle(w * 0.92f, h * 0.16f, w * 0.20f, shapePaint)
                    canvas.drawCircle(w * 0.08f, h * 0.88f, w * 0.13f, shapePaint)

                    // Light repeated watermark of the brand logo
                    if (logoBitmap != null && !logoBitmap.isRecycled) {
                        val wmSize = dp(40f)
                        val stepX = dp(86f)
                        val stepY = dp(82f)
                        var y = dp(24f)
                        var rowIdx = 0
                        while (y < h) {
                            var x = if (rowIdx % 2 == 0) dp(18f) else dp(58f)
                            while (x < w) {
                                val dst = android.graphics.Rect(x, y, x + wmSize, y + wmSize)
                                canvas.save()
                                canvas.rotate(-18f, x + wmSize / 2f, y + wmSize / 2f)
                                canvas.drawBitmap(logoBitmap, null, dst, wmPaint)
                                canvas.restore()
                                x += stepX
                            }
                            y += stepY
                            rowIdx++
                        }
                    }

                    canvas.restore()
                    val inset = dp(1f).toFloat()
                    rectF.inset(inset, inset)
                    canvas.drawRect(rectF, borderPaint)
                }

                override fun setAlpha(alpha: Int) {}
                override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
                @Deprecated("Deprecated in Java")
                override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12f)
            }
        }
        }

        if (receiptTemplate != "thermal") {
        // Centered Logo
        val logoWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, dp(10f))
        }
        val logoView = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = KoraKeyTheme.roundedBox(context, Color.parseColor("#F3F4F6"), Color.parseColor("#E5E7EB"), radiusDp = 12f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(dp(56f), dp(56f))
            if (brand.logoPath.isNotEmpty() && File(brand.logoPath).exists()) {
                setImageBitmap(BitmapFactory.decodeFile(brand.logoPath))
            } else {
                setImageResource(R.mipmap.ic_launcher)
            }
        }
        logoWrap.addView(logoView)
        paper.addView(logoWrap)

        // Business Name, Tagline, Phone
        paper.addView(TextView(context).apply {
            text = brand.businessName
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#111827"))
        })
        if (brand.tagline.isNotEmpty()) {
            paper.addView(TextView(context).apply {
                text = brand.tagline
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#6B7280"))
                setPadding(0, dp(2f), 0, 0)
            })
        }
        if (brand.phone.isNotEmpty()) {
            paper.addView(TextView(context).apply {
                text = brand.phone
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#374151"))
                setPadding(0, dp(2f), 0, dp(8f))
            })
        }

        // Status Badge Pill
        val badgeWrap = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12f))
        }
        badgeWrap.addView(TextView(context).apply {
            text = if (receiptStatus == "PAID") "✓ PAID • VERIFIED" else "⏳ PENDING PAYMENT"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(brandAccent)
            setPadding(dp(14f), dp(5f), dp(14f), dp(5f))
            background = KoraKeyTheme.roundedBox(context, softAccent, radiusDp = 16f)
        })
        paper.addView(badgeWrap)

        // Dashed Divider
        paper.addView(object : View(context) {
            private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D1D5DB")
                style = Paint.Style.STROKE
                strokeWidth = dp(1.5f).toFloat()
                pathEffect = DashPathEffect(floatArrayOf(dp(4f).toFloat(), dp(4f).toFloat()), 0f)
            }
            override fun onDraw(canvas: Canvas) {
                val y = height / 2f
                canvas.drawLine(0f, y, width.toFloat(), y, dashPaint)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10f)).apply { bottomMargin = dp(8f) }
        })

        // Metadata rows
        fun addMetaRow(k: String, v: String) {
            val r = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(3f), 0, dp(3f))
            }
            r.addView(TextView(context).apply {
                text = k
                textSize = 12f
                setTextColor(Color.parseColor("#6B7280"))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            r.addView(TextView(context).apply {
                text = v
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#111827"))
            })
            paper.addView(r)
        }
        addMetaRow("Receipt No.", receiptNo)
        addMetaRow("Date", dateStr)
        addMetaRow("Customer", customer)
        addMetaRow("Payment", receiptPaymentMethod)

        paper.addView(View(context).apply {
            setBackgroundColor(Color.parseColor("#E5E7EB"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)).apply {
                topMargin = dp(10f); bottomMargin = dp(8f)
            }
        })

        // ITEM | AMOUNT Header
        val hdrRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(6f))
        }
        hdrRow.addView(TextView(context).apply {
            text = "ITEM"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#9CA3AF"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        hdrRow.addView(TextView(context).apply {
            text = "AMOUNT"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#9CA3AF"))
        })
        paper.addView(hdrRow)

        // Line Items
        for (it in items) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4f), 0, dp(4f))
            }
            val leftCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            leftCol.addView(TextView(context).apply {
                text = it.name
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#111827"))
            })
            leftCol.addView(TextView(context).apply {
                text = "${it.qty} × ${naira(it.unitPriceNaira)}"
                textSize = 11f
                setTextColor(Color.parseColor("#6B7280"))
            })
            row.addView(leftCol)
            row.addView(TextView(context).apply {
                text = naira(it.unitPriceNaira * it.qty)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#111827"))
            })
            paper.addView(row)
        }

        // Delivery Fee row
        val delRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8f), 0, dp(10f))
        }
        delRow.addView(TextView(context).apply {
            text = "Delivery Fee"
            textSize = 12f
            setTextColor(Color.parseColor("#6B7280"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        delRow.addView(TextView(context).apply {
            text = naira(receiptDelivery)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#111827"))
        })
        paper.addView(delRow)

        // Total Box
        val totalBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = KoraKeyTheme.roundedBox(context, softAccent, radiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12f)
            }
        }
        totalBox.addView(TextView(context).apply {
            text = if (receiptStatus == "PAID") "TOTAL PAID" else "TOTAL DUE"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#111827"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        totalBox.addView(TextView(context).apply {
            text = naira(total)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(brandAccent)
        })
        paper.addView(totalBox)

        // Footer
        paper.addView(TextView(context).apply {
            text = brand.footerNote
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#374151"))
        })
        paper.addView(TextView(context).apply {
            text = "Official Digital Receipt • ${brand.businessName}"
            textSize = 10.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#9CA3AF"))
            setPadding(0, dp(2f), 0, 0)
        })

        }
        col.addView(paper)

        val receiptText = buildString {
            appendLine("🧾 *OFFICIAL RECEIPT ($receiptNo) — ${brand.businessName}*")
            appendLine("Customer: $customer • $dateStr")
            appendLine("Payment: $receiptPaymentMethod • Status: *$receiptStatus*")
            for (it in items) {
                appendLine("• ${it.name} (${it.qty} × ${naira(it.unitPriceNaira)}) — ${naira(it.unitPriceNaira * it.qty)}")
            }
            appendLine("Delivery: ${naira(receiptDelivery)}")
            appendLine("💰 *TOTAL: ${naira(total)}* ($receiptStatus)")
            append(brand.footerNote)
        }

        // Floating Share Button (always visible, never hidden)
        val fabShare = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            elevation = dp(8f).toFloat()
            setPadding(dp(20f), dp(12f), dp(22f), dp(12f))
            background = KoraKeyTheme.roundedBox(
                context,
                Color.parseColor("#25D366"),
                Color.parseColor("#1DA851"),
                borderWidthDp = 1f,
                radiusDp = 28f,
                rippleColor = Color.parseColor("#128C7E")
            )
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            ).apply {
                bottomMargin = dp(14f)
            }
            setOnClickListener {
                try {
                    if (paper.width <= 0 || paper.height <= 0) {
                        val wSpec = View.MeasureSpec.makeMeasureSpec(dp(340f), View.MeasureSpec.EXACTLY)
                        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                        paper.measure(wSpec, hSpec)
                        paper.layout(0, 0, paper.measuredWidth, paper.measuredHeight)
                    }
                    val bmp = Bitmap.createBitmap(paper.width.coerceAtLeast(1), paper.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    val c = Canvas(bmp)
                    c.drawColor(Color.parseColor("#F8FAFC"))
                    paper.draw(c)
                    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
                    val file = File(dir, "receipt_${System.currentTimeMillis()}.png")
                    FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.korakey.fileprovider", file)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri("Receipt", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Receipt Image").apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } catch (_: Exception) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, receiptText)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Receipt").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
            }
        }
        fabShare.addView(object : View(context) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = dp(1.8f).toFloat()
                strokeCap = Paint.Cap.ROUND
            }
            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                canvas.drawCircle(w * 0.72f, h * 0.24f, dp(2.2f).toFloat(), p)
                canvas.drawCircle(w * 0.24f, h * 0.50f, dp(2.2f).toFloat(), p)
                canvas.drawCircle(w * 0.72f, h * 0.76f, dp(2.2f).toFloat(), p)
                canvas.drawLine(w * 0.34f, h * 0.45f, w * 0.62f, h * 0.29f, p)
                canvas.drawLine(w * 0.34f, h * 0.55f, w * 0.62f, h * 0.71f, p)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(18f), dp(18f)).apply { marginEnd = dp(8f) }
        })
        fabShare.addView(TextView(context).apply {
            text = "Share Receipt"
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })

        scroll.addView(col)
        overlayHost.addView(scroll)
        overlayHost.addView(fabShare)
        body.addView(overlayHost)
    }

    // ==================== RECEIPT: CLASSIC THERMAL TEMPLATE ====================
    private val THERMAL_PAPER = Color.parseColor("#FAF6EE")
    private val THERMAL_INK = Color.parseColor("#16213A")
    private val THERMAL_INK_SOFT = Color.parseColor("#44506B")

    // Code128 width patterns for values 0..105 (StartA=103, StartB=104, StartC=105)
    private val CODE128 = arrayOf(
        "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
        "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
        "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
        "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
        "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
        "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
        "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
        "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
        "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
        "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
        "114131", "311141", "411131", "211412", "211214", "211232"
    )

    private fun code128B(data: String): String? {
        val clean = data.map { c -> if (c.code in 32..126) c else '?' }
        if (clean.isEmpty()) return null
        val codes = IntArray(clean.size + 1)
        codes[0] = 104 // Start Code B
        for (i in clean.indices) codes[i + 1] = clean[i].code - 32
        var sum = 104
        for (i in 1 until codes.size) sum += codes[i] * i
        val sb = StringBuilder(codes.size * 6 + 13)
        for (c in codes) sb.append(CODE128[c])
        sb.append(CODE128[sum % 103])
        sb.append("2331112") // stop + final bar
        return sb.toString()
    }

    // Serrated thermal-paper edges (zigzag top and bottom), transparent outside the teeth
    private fun thermalEdgeDrawable(): android.graphics.drawable.Drawable {
        return object : android.graphics.drawable.Drawable() {
            private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = THERMAL_PAPER; style = Paint.Style.FILL }
            private val path = android.graphics.Path()
            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.isEmpty) return
                val w = b.width().toFloat()
                val h = b.height().toFloat()
                val th = dp(7f).toFloat()
                if (h <= th * 2f) {
                    canvas.drawRect(b, fill)
                    return
                }
                val n = Math.max(1, Math.round(w / dp(11f).toFloat()))
                val tw = w / n
                path.reset()
                path.moveTo(0f, th)
                var i = 0
                while (i < n) {
                    path.lineTo(tw * i + tw / 2f, 0f)
                    path.lineTo(tw * (i + 1), th)
                    i++
                }
                path.lineTo(w, h - th)
                i = n
                while (i > 0) {
                    path.lineTo(tw * i - tw / 2f, h)
                    path.lineTo(tw * (i - 1), h - th)
                    i--
                }
                path.close()
                canvas.drawPath(path, fill)
            }
            override fun setAlpha(alpha: Int) {
                fill.alpha = alpha
            }
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
                fill.colorFilter = colorFilter
            }
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
    }

    // Signature decorative navy bars beneath the total
    private fun thermalBarsRow(): LinearLayout {
        fun thickBar(lp: LinearLayout.LayoutParams): View = View(context).apply {
            setBackgroundColor(THERMAL_INK)
            layoutParams = lp
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10f), 0, dp(4f))
        }
        // Left group: long bar over a shorter bar
        val left = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f).apply {
                marginEnd = dp(14f)
            }
        }
        left.addView(thickBar(LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6f))))
        val leftSecond = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(5f)
            }
        }
        leftSecond.addView(thickBar(LinearLayout.LayoutParams(0, dp(6f), 1.5f)))
        leftSecond.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(0, dp(6f), 1f) })
        left.addView(leftSecond)
        row.addView(left)
        // Right group: two stacked bars, right-aligned, with a gap from the left group
        val right = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val r1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        r1.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(0, dp(6f), 1f) })
        r1.addView(thickBar(LinearLayout.LayoutParams(0, dp(6f), 1.4f)))
        right.addView(r1)
        val r2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(5f)
            }
        }
        r2.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(0, dp(6f), 1f) })
        r2.addView(thickBar(LinearLayout.LayoutParams(0, dp(6f), 1f)))
        right.addView(r2)
        row.addView(right)
        return row
    }

    // Valid Code128B barcode rendered from the receipt reference
    private fun barcodeView(data: String): View? {
        val bits = code128B(data) ?: return null
        val totalModules = bits.sumOf { it - '0' }
        return object : View(context) {
            private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = THERMAL_INK
                style = Paint.Style.FILL
            }
            override fun onDraw(canvas: Canvas) {
                if (width <= 0 || height <= 0) return
                val module = width.toFloat() / (totalModules + 20f)
                var x = module * 10f
                var isBar = true
                for (ch in bits) {
                    val bw = (ch - '0') * module
                    if (isBar) canvas.drawRect(x, 0f, x + bw, height.toFloat(), barPaint)
                    x += bw
                    isBar = !isBar
                }
            }
        }
    }

    private fun buildThermalReceiptPaper(
        brand: KoraReceiptBrand,
        items: List<KoraReceiptItem>,
        customer: String,
        paymentMethod: String,
        status: String,
        receiptNo: String,
        deliveryFee: Int,
        total: Int,
        dateLabel: String
    ): LinearLayout {
        val mono = Typeface.MONOSPACE
        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

        fun label(s: String, size: Float, bold: Boolean = false, color: Int = THERMAL_INK): TextView =
            TextView(context).apply {
                text = s
                textSize = size
                typeface = if (bold) monoBold else mono
                setTextColor(color)
            }

        fun row(left: String, right: String, size: Float, bold: Boolean): LinearLayout {
            val r = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2f), 0, dp(2f))
            }
            r.addView(label(left, size, bold).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            r.addView(label(right, size, bold).apply {
                gravity = Gravity.END
                setPadding(dp(8f), 0, 0, 0)
            })
            return r
        }

        fun separator(): TextView = label("* ".repeat(14).trim(), 11f, false, THERMAL_INK_SOFT).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(5f), 0, dp(5f))
        }

        val paper = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(16f), dp(16f), dp(14f))
            background = thermalEdgeDrawable()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12f)
            }
        }

        // Header
        paper.addView(label("RECEIPT", 26f, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.3f
            setPadding(0, dp(6f), 0, dp(8f))
        })
        paper.addView(label(brand.businessName, 11.5f).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.05f
        })
        if (brand.tagline.isNotBlank()) {
            paper.addView(label(brand.tagline, 10f, false, THERMAL_INK_SOFT).apply {
                gravity = Gravity.CENTER
            })
        }
        if (brand.phone.isNotBlank()) {
            paper.addView(label(brand.phone, 10.5f).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(1f), 0, 0)
            })
        }
        paper.addView(separator())

        // Date (dynamic)
        paper.addView(label("DATE: $dateLabel", 12.5f, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(2f))
        })
        paper.addView(separator())

        // Transaction details
        paper.addView(row("CUSTOMER:", customer, 11f, false))
        paper.addView(row("PAYMENT:", paymentMethod, 11f, false))
        paper.addView(row("STATUS:", status, 11f, false))

        paper.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8f))
        })

        // Items (dynamic count)
        for (it in items) {
            val name = if (it.qty > 1) "${it.name} x${it.qty}" else it.name
            paper.addView(row(name, naira(it.unitPriceNaira * it.qty), 12f, true))
        }
        if (deliveryFee > 0) {
            paper.addView(row("Delivery", naira(deliveryFee), 11.5f, false))
        }

        // Double decorative divider
        paper.addView(object : View(context) {
            private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = THERMAL_INK
                strokeWidth = dp(1.4f).toFloat()
            }
            override fun onDraw(canvas: Canvas) {
                val y1 = dp(2.5f).toFloat()
                val y2 = dp(6f).toFloat()
                canvas.drawLine(0f, y1, width.toFloat(), y1, linePaint)
                canvas.drawLine(0f, y2, width.toFloat(), y2, linePaint)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(9f)).apply {
                topMargin = dp(8f)
                bottomMargin = dp(4f)
            }
        })

        // TOTAL (calculated from actual receipt data)
        paper.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4f), 0, dp(2f))
            addView(label("TOTAL:", 15f, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(label(naira(total), 19f, true).apply {
                gravity = Gravity.END
            })
        })

        // Signature decorative navy bars
        paper.addView(thermalBarsRow())

        // Barcode from receipt reference
        val bc = barcodeView(receiptNo)
        if (bc != null) {
            paper.addView(bc.apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62f)).apply {
                    topMargin = dp(12f)
                    bottomMargin = dp(2f)
                }
            })
            paper.addView(label(receiptNo, 10f, false, THERMAL_INK_SOFT).apply {
                gravity = Gravity.CENTER
                letterSpacing = 0.12f
                setPadding(0, dp(2f), 0, dp(4f))
            })
        }

        return paper
    }

    // Mini preview: existing (Modern) template
    private fun classicThumbView(accent: Int): View = object : View(context) {
        private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        private val greyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#D1D5DB") }
        private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111827") }
        private val softPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(50, Color.red(accent), Color.green(accent), Color.blue(accent))
        }
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            canvas.drawRect(0f, 0f, w, h * 0.13f, accentPaint)
            canvas.drawCircle(w / 2f, h * 0.34f, h * 0.10f, greyPaint)
            canvas.drawRect(w * 0.22f, h * 0.52f, w * 0.78f, h * 0.52f + dp(2.5f), darkPaint)
            canvas.drawRect(w * 0.30f, h * 0.62f, w * 0.70f, h * 0.62f + dp(2f), greyPaint)
            canvas.drawRoundRect(
                android.graphics.RectF(w * 0.08f, h * 0.74f, w * 0.92f, h * 0.93f),
                dp(4f).toFloat(), dp(4f).toFloat(), softPaint
            )
            canvas.drawRect(w * 0.14f, h * 0.81f, w * 0.50f, h * 0.81f + dp(2f), darkPaint)
            canvas.drawRect(w * 0.66f, h * 0.80f, w * 0.86f, h * 0.80f + dp(3f), accentPaint)
        }
    }

    // Mini preview: Classic Thermal template
    private fun thermalThumbView(): View = object : View(context) {
        private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = THERMAL_INK }
        private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = THERMAL_PAPER }
        private val path = android.graphics.Path()
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val th = dp(4f).toFloat()
            val n = Math.max(1, Math.round(w / dp(7f).toFloat()))
            val step = w / n
            path.reset()
            path.moveTo(0f, th)
            var i = 0
            while (i < n) {
                path.lineTo(step * i + step / 2f, 0f)
                path.lineTo(step * (i + 1), th)
                i++
            }
            path.lineTo(w, h - th)
            i = n
            while (i > 0) {
                path.lineTo(step * i - step / 2f, h)
                path.lineTo(step * (i - 1), h - th)
                i--
            }
            path.close()
            canvas.drawPath(path, paperPaint)
            // heading bar
            canvas.drawRect(w * 0.30f, th + dp(4f), w * 0.70f, th + dp(8f), inkPaint)
            // item rows: name left, price right
            val y1 = h * 0.36f
            canvas.drawRect(dp(6f).toFloat(), y1, w * 0.50f, y1 + dp(2f), inkPaint)
            canvas.drawRect(w * 0.72f, y1, w - dp(6f), y1 + dp(2f), inkPaint)
            val y2 = h * 0.47f
            canvas.drawRect(dp(6f).toFloat(), y2, w * 0.42f, y2 + dp(2f), inkPaint)
            canvas.drawRect(w * 0.72f, y2, w - dp(6f), y2 + dp(2f), inkPaint)
            // total + decorative bars
            val y3 = h * 0.58f
            canvas.drawRect(dp(6f).toFloat(), y3, w * 0.55f, y3 + dp(4f), inkPaint)
            canvas.drawRect(dp(6f).toFloat(), y3 + dp(7f), w * 0.35f, y3 + dp(11f), inkPaint)
            canvas.drawRect(w * 0.68f, y3, w - dp(6f), y3 + dp(4f), inkPaint)
            canvas.drawRect(w * 0.68f, y3 + dp(7f), w - dp(6f), y3 + dp(11f), inkPaint)
            // barcode stripes
            var x = w * 0.18f
            var k = 0
            val by = h * 0.80f
            val bh = h * 0.13f
            while (x < w * 0.82f) {
                val bw = if (k % 3 == 0) dp(2f).toFloat() else dp(1f).toFloat()
                if (k % 2 == 0) canvas.drawRect(x, by, x + bw, by + bh, inkPaint)
                x += bw + dp(1f).toFloat()
                k++
            }
        }
    }

    // ==================== 2. SEND MONEY / PAY PANEL ====================
    private val OPAY_GREEN = Color.parseColor("#00B875")
    private val OPAY_GREEN_SOFT = Color.argb(36, 0, 184, 117)
    private val OPAY_GREEN_PRESSED = Color.parseColor("#009E63")
    private val RED_RECORD = Color.parseColor("#EF4444")
    private val SIMULATED_CLIPBOARD_PAYMENT = "Pay \u20A612,500 to Amina Bello \u00B7 GTBank \u00B7 0123456789"
    private val QUICK_SEND_AMOUNTS = listOf(1000, 5000, 10000, 25000, 50000, 100000)
    private val PAY_BANK_IDS = listOf("opay", "gtb", "access", "zenith", "uba", "first", "moniepoint", "kuda")
    private val PAY_BANK_NAMES = listOf("OPay", "GTBank", "Access Bank", "Zenith Bank", "UBA", "First Bank", "Moniepoint", "Kuda Bank")
    private val PAY_BANK_SHORTS = listOf("OPY", "GTB", "ACC", "ZEN", "UBA", "FBN", "MNP", "KUD")
    private val PAY_BANK_COLORS = listOf(
        Color.parseColor("#00B875"), Color.parseColor("#EA580C"), Color.parseColor("#0284C7"), Color.parseColor("#DC2626"),
        Color.parseColor("#B91C1C"), Color.parseColor("#1D4ED8"), Color.parseColor("#2563EB"), Color.parseColor("#7C3AED")
    )
    private val RECENT_BENEFICIARY_NAMES = listOf("Mum", "Amina Bello", "Chidi Okafor")
    private val RECENT_BENEFICIARY_BANKS = listOf("opay", "gtb", "access")
    private val RECENT_BENEFICIARY_ACCTS = listOf("8034567890", "0123456789", "0987654321")

    private fun bankIndexOf(id: String): Int = PAY_BANK_IDS.indexOf(id).coerceAtLeast(0)

    fun openPayPanel() {
        payMode = "choose"
        payReceipt = null
        payScanned = null
        paySnap = null
        payPasteText = ""
        payNote = ""
        payInlineId = null
        payVoiceText = ""
        payVoicePartial = ""
        payVoiceEditing = false
        if (payVoiceListening) onTogglePayVoice(false)
        payVoiceListening = false
        payVoiceStatus = "Tap mic & say e.g. \"Send 40k to Mum\""
        onSetInlineEdit(null)
    }

    private fun setPayMode(next: String) {
        if (payMode == next) return
        payMode = next
        payScanned = null
        paySnap = null
        payPasteText = ""
        payVoiceEditing = false
        payInlineId = null
        if (next != "voice" && payVoiceListening) onTogglePayVoice(false)
        onSetInlineEdit(null)
        onRebuild()
    }

    private fun closePayPanel() {
        if (payVoiceListening) onTogglePayVoice(false)
        payVoiceEditing = false
        payInlineId = null
        payReceipt = null
        onSetInlineEdit(null)
        onBackToKeys()
    }

    /** True when a near-full-screen pay mode (Scan / Snap / Paste / Manual) is active. */
    fun isPayExpanded(): Boolean =
        payMode == "qr" || payMode == "snap" || payMode == "paste" || payMode == "bank"

    private fun payRef(): String = "PAY-" + String.format(Locale.US, "%06d", System.currentTimeMillis() % 1000000L)

    private fun formatPaymentReceipt(recipient: String, methodLabel: String, amount: Int): String {
        val noteLine = if (payNote.isNotBlank()) "\nNote: ${payNote.trim()}" else ""
        return "\uD83D\uDCB8 *Payment Sent ($methodLabel)*\nTo: $recipient\nAmount: ${naira(amount)}$noteLine\nRef: ${payRef()} \u2705"
    }

    private fun formatVoiceReceipt(transfers: List<Pair<String, Int>>): String {
        val lines = transfers.joinToString("\n") { "\u2192 ${it.first}: ${naira(it.second)}" }
        val total = transfers.sumOf { it.second }
        return "\uD83D\uDCB8 *Voice Payment*\n$lines\nTotal: ${naira(total)}\nRef: ${payRef()} \u2705"
    }

    private fun parsePastedPayment(raw: String): Pair<String?, Int> {
        val text = raw.trim()
        if (text.isEmpty()) return null to 0
        var amount = 0
        val amountRe = Regex("\u20A6\\s*([\\d,]+(?:\\.\\d+)?)|(\\d+(?:\\.\\d+)?)\\s*([kKmM])?")
        amountRe.find(text)?.let { m ->
            val numStr = (if (m.groupValues[1].isNotEmpty()) m.groupValues[1] else m.groupValues[2]).replace(",", "")
            val num = numStr.toDoubleOrNull() ?: 0.0
            val suffix = m.groupValues[3].lowercase(Locale.US)
            val mult = when (suffix) { "k" -> 1000.0; "m" -> 1_000_000.0; else -> 1.0 }
            amount = Math.round(num * mult).toInt()
        }
        val recipient = Regex("\\bto\\b\\s+([^\\u00B7,\\n]+)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.trim()
        return recipient to amount
    }

    private fun readClipboardText(): String? = try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        val clip = cm?.primaryClip
        if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString() else null
    } catch (e: Exception) { null }

    private fun resolvedPayAccountName(): String {
        if (payAccountName.isNotBlank()) return payAccountName.uppercase(Locale.US)
        if (payAccountNum == "8034567890") return "MUM"
        if (payAccountNum == "0123456789") return "AMINA BELLO"
        if (payAccountNum == "0987654321") return "CHIDI OKAFOR"
        val mock = arrayOf(
            "CHIDI EMEKA OKAFOR", "AMINA BELLO", "ZARA DANJUMA", "NKEM OBIDIAKAN",
            "TUNDE BALOGUN", "GRACE EZE", "MUSA IBRAHIM", "CHIDI EMEKA OKAFOR", "OKAFOR CHIDI", "EBERE NWOSU"
        )
        val d = payAccountNum.takeLast(1).toIntOrNull() ?: 0
        return mock[d % mock.size]
    }

    private fun payIconView(id: String, color: Int, sizeDp: Float): View = when (id) {
        "snap", "receipt" -> TextView(context).apply {
            text = KoraIcons.spanned(context, if (id == "snap") "camera" else "check-circle-fill", "", 15f)
            textSize = 1f
            setTextColor(color)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        }
        "voice" -> KoraKeyTheme.makeToolbarIcon(context, "voice", color, sizeDp)
        "paste" -> KoraKeyTheme.makeToolbarIcon(context, "clipboard", color, sizeDp)
        "bank" -> KoraKeyTheme.makeToolbarIcon(context, "bank", color, sizeDp)
        "pay" -> KoraKeyTheme.makeToolbarIcon(context, "pay", color, sizeDp)
        else -> KoraKeyTheme.makeToolbarIcon(context, "qr", color, sizeDp)
    }

    private fun payCloseBtn(palette: KoraPalette): TextView = TextView(context).apply {
        text = "\u2715"
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setTextColor(palette.keyText)
        background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 9f, rippleColor = palette.keyPressedBg)
        layoutParams = LinearLayout.LayoutParams(dp(28f), dp(28f)).apply { marginStart = dp(4f) }
        setOnClickListener { closePayPanel() }
    }

    private fun payCompactHeader(iconId: String, title: String, palette: KoraPalette, onMethods: (() -> Unit)?): LinearLayout {
        val hdr = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.toolbarBg)
            setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val iconColor = if (iconId == "voice" && payVoiceListening) RED_RECORD else palette.accent
        hdr.addView(payIconView(iconId, iconColor, 18f).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6f)
        })
        hdr.addView(TextView(context).apply {
            text = title
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (onMethods != null) {
            hdr.addView(TextView(context).apply {
                text = "Methods"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.textSecondary)
                setPadding(dp(9f), dp(5f), dp(9f), dp(5f))
                background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, radiusDp = 12f, rippleColor = palette.keyPressedBg)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) }
                setOnClickListener { onMethods() }
            })
        }
        hdr.addView(payCloseBtn(palette))
        return hdr
    }

    private fun payFullHeader(palette: KoraPalette): LinearLayout {
        val hdr = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.toolbarBg)
            setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        hdr.addView(TextView(context).apply {
            text = "‹"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 9f, rippleColor = palette.keyPressedBg)
            layoutParams = LinearLayout.LayoutParams(dp(30f), dp(30f)).apply { marginEnd = dp(8f) }
            setOnClickListener { setPayMode("choose") }
        })
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(context).apply {
            text = "Send Money"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
        })
        col.addView(TextView(context).apply {
            text = when (payMode) {
                "qr" -> "Scan to Pay"
                "snap" -> "Snap to Pay"
                "paste" -> "Paste to Pay"
                "bank" -> "Manual Pay"
                else -> "Payment Method"
            }
            textSize = 10.5f
            setTextColor(palette.textSecondary)
            setPadding(0, dp(1f), 0, 0)
        })
        hdr.addView(col)
        hdr.addView(payCloseBtn(palette))
        return hdr
    }

    fun renderSendMoneyPanel(body: LinearLayout, palette: KoraPalette, panelHeightPx: Int) {
        payReceipt?.let {
            body.addView(payCompactHeader("receipt", "Payment Sent", palette, null))
            renderPayReceipt(body, palette, it)
            return
        }
        when (payMode) {
            "choose" -> { renderPayChooser(body, palette); return }
            "voice" -> { renderPayVoiceMode(body, palette); return }
        }
        body.addView(payFullHeader(palette))
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(14f), dp(14f), dp(20f))
        }
        when (payMode) {
            "qr" -> renderPayQrMode(col, palette)
            "snap" -> renderPaySnapMode(col, palette)
            "paste" -> renderPayPasteMode(col, palette)
            else -> renderPayBankMode(col, palette)
        }
        scroll.addView(col)
        body.addView(scroll)
        if (payMode == "bank") body.addView(payBankFooter(palette))
        if (payInlineId != null) {
            val kbd = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(palette.keyboardBg)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            onRenderKeyboard(kbd, palette)
            body.addView(kbd)
        }
    }

    private fun renderPayChooser(body: LinearLayout, palette: KoraPalette) {
        body.addView(payCompactHeader("pay", "Payment Method", palette, null))
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(12f), dp(12f), dp(20f))
        }
        val ids = listOf("voice", "qr", "snap", "paste", "bank")
        val labels = listOf("Voice Pay", "Scan to Pay", "Snap to Pay", "Paste to Pay", "Manual Pay")
        val hints = listOf("Speak", "Scan", "Photograph", "Copy and paste", "Enter details")
        fun makeTile(i: Int, isLastInRow: Boolean): LinearLayout {
            return LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8f), dp(14f), dp(8f), dp(14f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 14f, rippleColor = palette.keyPressedBg)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = if (isLastInRow) 0 else dp(8f)
                    bottomMargin = dp(8f)
                }
                setOnClickListener { setPayMode(ids[i]) }
                val iconBox = LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    background = KoraKeyTheme.roundedBox(context, palette.accentSoft, radiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f)).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        bottomMargin = dp(8f)
                    }
                }
                iconBox.addView(payIconView(ids[i], palette.accent, 21f))
                addView(iconBox)
                addView(TextView(context).apply {
                    text = labels[i]
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(palette.keyText)
                    gravity = Gravity.CENTER
                })
                addView(TextView(context).apply {
                    text = hints[i]
                    textSize = 10f
                    setTextColor(palette.textMuted)
                    gravity = Gravity.CENTER
                    setPadding(0, dp(2f), 0, 0)
                })
            }
        }
        val rows = listOf(listOf(0, 1, 2), listOf(3, 4))
        for (rowIds in rows) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            for ((idx, i) in rowIds.withIndex()) {
                row.addView(makeTile(i, idx == rowIds.lastIndex))
            }
            col.addView(row)
        }
        scroll.addView(col)
        body.addView(scroll)
    }

    private fun renderPayVoiceMode(body: LinearLayout, palette: KoraPalette) {
        body.addView(payCompactHeader("voice", "Voice Pay", palette) { setPayMode("choose") })
        onSetInlineEdit(null)
        val fullCmd = buildString {
            append(payVoiceText)
            if (payVoicePartial.isNotBlank()) {
                if (isNotEmpty() && !endsWith(" ")) append(" ")
                append(payVoicePartial)
            }
        }
        val transfers = parseNativeVoiceCommand(fullCmd)
        val total = transfers.sumOf { it.second }
        val canSend = !payVoiceListening && transfers.isNotEmpty()

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        // Pulse ring + mic button
        val micSection = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(64f), dp(64f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10f)
            }
        }
        val ringColor = if (payVoiceListening) Color.argb(56, 239, 68, 68) else palette.accentSoft
        val ring = View(context).apply {
            background = KoraKeyTheme.roundedBox(context, ringColor, radiusDp = 32f)
            layoutParams = FrameLayout.LayoutParams(dp(64f), dp(64f), Gravity.CENTER)
        }
        micSection.addView(ring)
        if (payVoiceListening) {
            val anim = android.animation.ValueAnimator.ofFloat(1f, 1.24f).apply {
                duration = 650
                repeatMode = android.animation.ValueAnimator.REVERSE
                repeatCount = android.animation.ValueAnimator.INFINITE
                addUpdateListener {
                    val s = it.animatedValue as Float
                    ring.scaleX = s
                    ring.scaleY = s
                }
                start()
            }
            ring.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { anim.cancel() }
            })
        }
        val micColor = if (payVoiceListening) RED_RECORD else palette.accent
        val mic = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            background = KoraKeyTheme.roundedBox(context, micColor, radiusDp = 27f, rippleColor = OPAY_GREEN_PRESSED)
            layoutParams = FrameLayout.LayoutParams(dp(54f), dp(54f), Gravity.CENTER)
            setOnClickListener { onTogglePayVoice(!payVoiceListening) }
        }
        mic.addView(KoraKeyTheme.makeToolbarIcon(context, if (payVoiceListening) "stop" else "voice", Color.WHITE, 24f))
        micSection.addView(mic)
        content.addView(micSection)

        val status = when {
            payVoiceListening -> payVoiceStatus.ifBlank { "Listening\u2026 tap to stop" }
            fullCmd.isNotBlank() -> "\u201C$fullCmd\u201D"
            else -> payVoiceStatus
        }
        content.addView(TextView(context).apply {
            text = status
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 2
            setTextColor(palette.keyText)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
        })

        if (transfers.isNotEmpty()) {
            val chipsScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
            }
            val chipsRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(4f), 0, dp(4f), 0)
            }
            for ((recipient, amt) in transfers) {
                val chip = TextView(context).apply {
                    val label = "$recipient \u00B7 "
                    val full = label + naira(amt)
                    val span = android.text.SpannableString(full)
                    span.setSpan(
                        android.text.style.ForegroundColorSpan(palette.accent),
                        label.length, full.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    span.setSpan(
                        android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        label.length, full.length,
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    text = span
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(palette.keyText)
                    setPadding(dp(10f), dp(5f), dp(10f), dp(5f))
                    background = KoraKeyTheme.roundedBox(context, palette.accentSoft, palette.accent, radiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) }
                }
                chipsRow.addView(chip)
            }
            chipsScroll.addView(chipsRow)
            content.addView(chipsScroll)
        } else {
            content.addView(TextView(context).apply {
                text = "Record your command, then tap Send."
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
            })
        }

        val bottom = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        if (payVoiceText.isNotBlank() && !payVoiceListening) {
            bottom.addView(TextView(context).apply {
                text = KoraIcons.spanned(context, "arrow-repeat", "  Retry", 13f)
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.keyText)
                setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
                background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 10f, rippleColor = palette.keyPressedBg)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) }
                setOnClickListener {
                    payVoiceText = ""
                    payVoicePartial = ""
                    onRebuild()
                    onTogglePayVoice(true)
                }
            })
        }
        val sendBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            background = KoraKeyTheme.roundedBox(
                context,
                if (canSend) palette.accent else palette.keyModifierBg,
                radiusDp = 10f,
                rippleColor = if (canSend) OPAY_GREEN_PRESSED else null
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            isEnabled = canSend
            setOnClickListener {
                if (!canSend) return@setOnClickListener
                payReceipt = formatVoiceReceipt(transfers)
                payVoiceText = ""
                payVoicePartial = ""
                onRebuild()
            }
        }
        sendBtn.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, "send-fill", if (canSend) "  Send ${naira(total)}" else "  Send", 13f)
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (canSend) palette.accentText else palette.textMuted)
        })
        bottom.addView(sendBtn)
        content.addView(bottom)
        body.addView(content)
    }

    private fun parseNativeVoiceCommand(command: String): List<Pair<String, Int>> {
        val amountRe = Regex("(?:\\u20A6)?(\\d+(?:\\.\\d+)?)\\s*(k|thousand|m|million)?", RegexOption.IGNORE_CASE)
        val segments = command.split(Regex("\\s+(?:and|then|also)\\s+|,\\s*", RegexOption.IGNORE_CASE))
        val results = mutableListOf<Pair<String, Int>>()
        for (seg in segments) {
            val m = amountRe.find(seg) ?: continue
            val base = m.groupValues[1].toDoubleOrNull() ?: continue
            val mult = when (m.groupValues[2].lowercase(Locale.US)) {
                "k", "thousand" -> 1000.0
                "m", "million" -> 1_000_000.0
                else -> 1.0
            }
            val amount = (base * mult).toInt()
            if (amount <= 0) continue
            val toMatch = Regex("\\bto\\b", RegexOption.IGNORE_CASE)
            val toMatchResult = toMatch.find(seg)
            var recipient = if (toMatchResult != null) {
                seg.substring(toMatchResult.range.last + 1).trim()
            } else {
                seg.replace(amountRe, " ").trim()
            }
            recipient = recipient
                .replace(Regex("^(a|an|the)\\s+", RegexOption.IGNORE_CASE), "")
                .trim()
                .split("\\s+".toRegex())
                .joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase(Locale.US) } }
            if (recipient.isEmpty()) recipient = "Recipient"
            results.add(recipient to amount)
        }
        return results
    }

    private fun payInput(
        id: String, palette: KoraPalette, initial: String, hint: String,
        inputType: Int, sizeSp: Float, bg: Int, border: Int, radiusDp: Float, minH: Float
    ): android.widget.EditText = android.widget.EditText(context).apply {
        setText(initial)
        setSelection(text.length)
        this.hint = hint
        this.inputType = inputType
        textSize = sizeSp
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(palette.keyText)
        setHintTextColor(palette.textMuted)
        background = KoraKeyTheme.roundedBox(context, bg, border, radiusDp = radiusDp)
        setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        if (minH > 0) minHeight = dp(minH)
        isFocusable = true
        isFocusableInTouchMode = true
        onFocusChangeListener = View.OnFocusChangeListener { _, has ->
            if (has) {
                if (payInlineId != id) {
                    payInlineId = id
                    onSetInlineEdit(this)
                    onRebuild()
                }
            } else if (payInlineId == id) {
                payInlineId = null
                onSetInlineEdit(null)
                onRebuild()
            }
        }
        addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val v = s?.toString() ?: ""
                when (id) {
                    "amount" -> if (v != payAmountText) {
                        payAmountText = v
                        payAmount = v.filter { it.isDigit() }.toIntOrNull() ?: 0
                        onRebuild()
                    }
                    "account" -> {
                        val digits = v.filter { it.isDigit() }.take(10)
                        if (v != payAccountNum) {
                            payAccountNum = digits
                            if (v != digits) {
                                setText(digits)
                                setSelection(digits.length)
                            }
                            onRebuild()
                        }
                    }
                    "note" -> if (v != payNote) {
                        payNote = v
                        onRebuild()
                    }
                }
            }
        })
        if (payInlineId == id) {
            post {
                requestFocus()
                setSelection(text.length)
                onSetInlineEdit(this)
            }
        }
    }

    private fun addSectionLabel(col: LinearLayout, palette: KoraPalette, label: String, topPad: Float = 0f) {
        col.addView(TextView(context).apply {
            text = label
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
            setPadding(0, dp(topPad), 0, dp(6f))
        })
    }

    private fun addRnAmountSection(col: LinearLayout, palette: KoraPalette) {
        addSectionLabel(col, palette, "AMOUNT (\u20A6)")
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(4f), dp(14f), dp(4f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54f)).apply { bottomMargin = dp(10f) }
        }
        card.addView(TextView(context).apply {
            text = "\u20A6"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(OPAY_GREEN)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) }
        })
        card.addView(payInput(
            "amount", palette, payAmountText, "0.00",
            android.text.InputType.TYPE_CLASS_NUMBER, 24f,
            palette.cardBg, palette.border, 12f, 0f
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            background = null
            setPadding(0, dp(10f), 0, dp(10f))
        })
        if (payAmountText.isNotEmpty()) {
            card.addView(TextView(context).apply {
                text = "\u2715"
                textSize = 16f
                setTextColor(palette.textMuted)
                setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
                setOnClickListener {
                    payAmountText = ""
                    payAmount = 0
                    onRebuild()
                }
            })
        }
        col.addView(card)

        val chipsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6f) }
        }
        val chipsRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (amt in QUICK_SEND_AMOUNTS) {
            val active = payAmount == amt
            chipsRow.addView(TextView(context).apply {
                text = naira(amt)
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) OPAY_GREEN else palette.keyText)
                setPadding(dp(12f), dp(7f), dp(12f), dp(7f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) OPAY_GREEN_SOFT else palette.cardBg,
                    if (active) OPAY_GREEN else palette.border,
                    radiusDp = 14f,
                    rippleColor = palette.keyPressedBg
                )
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(7f) }
                setOnClickListener {
                    payAmountText = amt.toString()
                    payAmount = amt
                    onRebuild()
                }
            })
        }
        chipsScroll.addView(chipsRow)
        col.addView(chipsScroll)
    }

    private fun addNoteInput(col: LinearLayout, palette: KoraPalette, hint: String, bg: Int) {
        col.addView(payInput(
            "note", palette, payNote, hint,
            android.text.InputType.TYPE_CLASS_TEXT, 13.5f,
            bg, palette.border, 12f, 44f
        ).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
    }

    private fun buildQrView(sizeDp: Float, seed: String): View {
        val matrix = try {
            com.google.zxing.qrcode.QRCodeWriter().encode(
                seed.ifBlank { "KORA" },
                com.google.zxing.BarcodeFormat.QR_CODE,
                0,
                0
            )
        } catch (_: Exception) {
            null
        }
        val cellsW = matrix?.width ?: 0
        val cellsH = matrix?.height ?: 0
        return object : View(context) {
            private val pFill = Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(canvas: Canvas) {
                pFill.color = Color.WHITE
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), pFill)
                if (matrix == null || cellsW == 0 || cellsH == 0) return
                pFill.color = Color.parseColor("#111827")
                val cell = width.toFloat() / cellsW
                for (r in 0 until cellsH) {
                    for (c in 0 until cellsW) {
                        if (matrix.get(c, r)) {
                            val x = c * cell
                            val y = r * cell
                            canvas.drawRect(x, y, x + cell + 0.5f, y + cell + 0.5f, pFill)
                        }
                    }
                }
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)) }
    }

    private fun buildViewfinder(palette: KoraPalette, centerIcon: String, iconColor: Int, withLaser: Boolean): FrameLayout {
        val vf = FrameLayout(context).apply {
            background = KoraKeyTheme.roundedBox(context, Color.parseColor("#11161B"), radiusDp = 20f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(dp(220f), dp(220f)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12f)
            }
        }
        vf.addView(object : View(context) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.accent
                style = Paint.Style.STROKE
                strokeWidth = dp(3.5f).toFloat()
                strokeCap = Paint.Cap.ROUND
            }
            override fun onDraw(canvas: Canvas) {
                val inset = dp(16f).toFloat()
                val len = dp(28f).toFloat()
                val w = width.toFloat()
                val h = height.toFloat()
                canvas.drawLine(inset, inset + len, inset, inset, p)
                canvas.drawLine(inset, inset, inset + len, inset, p)
                canvas.drawLine(w - inset, inset + len, w - inset, inset, p)
                canvas.drawLine(w - inset, inset, w - inset - len, inset, p)
                canvas.drawLine(inset, h - inset - len, inset, h - inset, p)
                canvas.drawLine(inset, h - inset, inset + len, h - inset, p)
                canvas.drawLine(w - inset, h - inset - len, w - inset, h - inset, p)
                canvas.drawLine(w - inset, h - inset, w - inset - len, h - inset, p)
            }
        }.apply { layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) })

        val icon: View = if (centerIcon == "camera") {
            TextView(context).apply {
                text = KoraIcons.spanned(context, "camera", "", 44f)
                textSize = 1f
                setTextColor(iconColor)
            }
        } else {
            KoraKeyTheme.makeToolbarIcon(context, "qr", iconColor, 64f)
        }
        vf.addView(icon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        if (withLaser) {
            val laserView = View(context).apply {
                background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 2f)
                layoutParams = FrameLayout.LayoutParams(dp(180f), dp(3f), Gravity.CENTER)
            }
            vf.addView(laserView)
            val anim = android.animation.ValueAnimator.ofFloat(dp(-64f).toFloat(), dp(64f).toFloat()).apply {
                duration = 1400
                repeatMode = android.animation.ValueAnimator.REVERSE
                repeatCount = android.animation.ValueAnimator.INFINITE
                addUpdateListener { laserView.translationY = it.animatedValue as Float }
                start()
            }
            laserView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}
                override fun onViewDetachedFromWindow(v: View) { anim.cancel() }
            })
        }
        return vf
    }

    private fun addDetectedCard(
        col: LinearLayout, palette: KoraPalette, badge: String,
        name: String, koraId: String, amount: Int, methodLabel: String,
        secondaryLabel: String = "Scan Again"
    ) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18f), dp(18f), dp(18f), dp(18f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.accent, borderWidthDp = 1.5f, radiusDp = 16f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) }
        }
        card.addView(TextView(context).apply {
            text = badge
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.accent)
            letterSpacing = 0.08f
            setPadding(0, 0, 0, dp(8f))
        })
        card.addView(TextView(context).apply {
            text = "$name ($koraId)"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4f))
        })
        card.addView(TextView(context).apply {
            text = naira(amount)
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.accent)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10f))
        })
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val canPay = amount > 0
        row.addView(TextView(context).apply {
            text = if (canPay) KoraIcons.spanned(context, "send-fill", "  Pay Now", 14f) else "Set Amount First"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (canPay) palette.accentText else palette.textMuted)
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = KoraKeyTheme.roundedBox(
                context,
                if (canPay) palette.accent else palette.keyModifierBg,
                radiusDp = 12f,
                rippleColor = if (canPay) OPAY_GREEN_PRESSED else null
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) }
            isEnabled = canPay
            setOnClickListener {
                if (!canPay) return@setOnClickListener
                payReceipt = formatPaymentReceipt("$name ($koraId)", methodLabel, amount)
                onRebuild()
            }
        })
        val secondaryIcon = if (secondaryLabel.contains("Retake", ignoreCase = true)) "camera-fill" else "arrow-repeat"
        row.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, secondaryIcon, "  $secondaryLabel", 13f)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 12f, rippleColor = palette.keyPressedBg)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4f) }
            setOnClickListener {
                payScanned = null
                paySnap = null
                onRebuild()
            }
        })
        card.addView(row)
        col.addView(card)
    }

    private fun renderPayQrMode(col: LinearLayout, palette: KoraPalette) {
        val tabs = listOf(
            Triple("scan", "Scan QR", "qr-code-scan"),
            Triple("create", "Create QR", "qr-code")
        )
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 14f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) }
        }
        for ((id, label, icon) in tabs) {
            val active = id == payQrTab
            tabRow.addView(TextView(context).apply {
                text = KoraIcons.spanned(context, icon, "  $label", 14f)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) palette.accentText else palette.keyText)
                setPadding(dp(10f), dp(11f), dp(10f), dp(11f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) palette.accent else Color.TRANSPARENT,
                    Color.TRANSPARENT,
                    radiusDp = 10f,
                    rippleColor = if (active) OPAY_GREEN_PRESSED else palette.keyPressedBg
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = if (id == "scan") dp(4f) else 0 }
                isClickable = true
                setOnClickListener {
                    if (payQrTab == id) return@setOnClickListener
                    payQrTab = id
                    payScanned = null
                    onRebuild()
                }
            })
        }
        col.addView(tabRow)

        if (payQrTab == "create") {
            val qrCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 16f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) }
            }
            qrCard.addView(TextView(context).apply {
                text = "KoraGlow Ventures \u2022 ID: KR7X"
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
                setPadding(0, 0, 0, dp(6f))
            })
            qrCard.addView(TextView(context).apply {
                text = if (payAmount > 0) naira(payAmount) else "Open Amount"
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.accent)
                setPadding(0, 0, 0, dp(10f))
            })
            val whiteFrame = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setBackgroundColor(Color.WHITE)
                setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
                background = KoraKeyTheme.roundedBox(context, Color.WHITE, radiusDp = 12f)
            }
            whiteFrame.addView(buildQrView(168f, "KORA:KR7X:${payAmount}:${payNote}"))
            qrCard.addView(whiteFrame)
            qrCard.addView(TextView(context).apply {
                text = "Customers can scan this QR or pay via ID: KR7X"
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
            })
            col.addView(qrCard)

            addRnAmountSection(col, palette)
            addNoteInput(col, palette, "Optional note (e.g. Leather Handbag)", palette.cardBg)
            col.addView(TextView(context).apply {
                text = KoraIcons.spanned(context, "share-fill", "  Share Payment QR to Chat", 14f)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.accentText)
                setPadding(dp(12f), dp(14f), dp(12f), dp(14f))
                background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 12f, rippleColor = OPAY_GREEN_PRESSED)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14f) }
                setOnClickListener {
                    val amtLine = if (payAmount > 0) naira(payAmount) else "Any amount"
                    val noteLine = if (payNote.isNotBlank()) "\nFor: ${payNote.trim()}" else ""
                    onInsertText("\uD83D\uDCB3 *Pay KoraGlow Ventures*\nKora ID: KR7X\nAmount: $amtLine$noteLine\nScan our QR or pay with ID KR7X!")
                }
            })
        } else {
            val target = payScanned
            if (target == null) {
                col.addView(buildViewfinder(palette, "qr", Color.argb(56, 255, 255, 255), withLaser = true))
                col.addView(TextView(context).apply {
                    text = "Scan a payment QR code with your camera, or upload an image of one"
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(palette.textMuted)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) }
                })
                val srcRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12f) }
                }
                srcRow.addView(TextView(context).apply {
                    text = KoraIcons.spanned(context, "camera-fill", "  Open Camera", 14f)
                    textSize = 13.5f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(palette.accentText)
                    setPadding(dp(12f), dp(13f), dp(12f), dp(13f))
                    background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 12f, rippleColor = OPAY_GREEN_PRESSED)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5f) }
                    setOnClickListener { launchQrScanner("auto_camera") }
                })
                srcRow.addView(TextView(context).apply {
                    text = KoraIcons.spanned(context, "image-fill", "  Upload Image", 14f)
                    textSize = 13.5f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(palette.keyText)
                    setPadding(dp(12f), dp(13f), dp(12f), dp(13f))
                    background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 12f, rippleColor = palette.keyPressedBg)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(5f) }
                    setOnClickListener { launchQrScanner("auto_pick") }
                })
                col.addView(srcRow)
                col.addView(TextView(context).apply {
                    text = KoraIcons.spanned(context, "qr-code-scan", "  No QR scanned yet", 13f)
                    textSize = 12f
                    gravity = Gravity.CENTER
                    setTextColor(palette.textMuted)
                    setPadding(dp(8f), dp(4f), dp(8f), dp(8f))
                })
            } else {
                val amount = target.third.takeIf { it > 0 } ?: payAmount
                addDetectedCard(col, palette, "QR CODE DETECTED", target.first, target.second, amount, "QR Scan")
                if (target.third <= 0) addRnAmountSection(col, palette)
            }
        }
    }

    /** Opens the QR scanner activity; [autoAction] is "auto_camera" or "auto_pick". */
    private fun launchQrScanner(autoAction: String? = null) {
        KoraKeyPrefs.setPendingReturnPanel(context, "send_money")
        context.startActivity(Intent(context, QrScanActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (autoAction != null) putExtra(autoAction, true)
        })
    }

    /** Opens the existing Snap & Pay camera / gallery OCR flow. */
    private fun launchSnapOcr() {
        KoraKeyPrefs.setPendingReturnPanel(context, "send_money")
        context.startActivity(Intent(context, SnapAndPayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun renderPaySnapMode(col: LinearLayout, palette: KoraPalette) {
        val target = paySnap
        if (target == null) {
            col.addView(buildViewfinder(palette, "camera", Color.argb(71, 255, 255, 255), withLaser = false))
            val takePhoto = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16f), dp(13f), dp(16f), dp(13f))
                background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 16f, rippleColor = OPAY_GREEN_PRESSED)
                elevation = dp(4f).toFloat()
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6f) }
                isClickable = true
                setOnClickListener { launchSnapOcr() }
            }
            val iconChip = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                background = KoraKeyTheme.roundedBox(context, Color.argb(46, 255, 255, 255), radiusDp = 13f)
                layoutParams = LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { marginEnd = dp(12f) }
            }
            iconChip.addView(TextView(context).apply {
                text = KoraIcons.spanned(context, "camera-fill", "", 20f)
                textSize = 1f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            })
            takePhoto.addView(iconChip)
            val photoLabels = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            photoLabels.addView(TextView(context).apply {
                text = "Take Photo"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            photoLabels.addView(TextView(context).apply {
                text = "Photograph a payment QR code or bank bill"
                textSize = 11f
                setTextColor(Color.argb(225, 255, 255, 255))
                setPadding(0, dp(2f), 0, 0)
            })
            takePhoto.addView(photoLabels)
            takePhoto.addView(TextView(context).apply {
                text = KoraIcons.spanned(context, "arrow-right-circle-fill", "", 18f)
                textSize = 1f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(26f), dp(26f)).apply { marginStart = dp(8f) }
            })
            col.addView(takePhoto)
        } else {
            addDetectedCard(col, palette, "PHOTO CAPTURED", target.first, target.second, target.third, "Snap to Pay", "Retake")
        }
    }

    private fun renderPayPasteMode(col: LinearLayout, palette: KoraPalette) {
        addSectionLabel(col, palette, "PASTED PAYMENT DETAILS")
        val pasteEt = android.widget.EditText(context).apply {
            setText(payPasteText)
            setSelection(text.length)
            hint = "Paste payment details, e.g. Pay \u20A612,500 to Amina Bello"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            textSize = 13.5f
            setTextColor(palette.keyText)
            setHintTextColor(palette.textMuted)
            minHeight = dp(92f)
            gravity = Gravity.TOP or Gravity.START
            isFocusable = false
            isFocusableInTouchMode = false
            background = KoraKeyTheme.roundedBox(
                context, palette.cardBg,
                if (payPasteText.isNotEmpty()) palette.accent else palette.border,
                radiusDp = 12f
            )
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
        }
        col.addView(pasteEt)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) }
        }
        btnRow.addView(TextView(context).apply {
            val label = KoraIcons.spanned(context, "clipboard", "  Paste from Clipboard", 13f)
            text = label
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.accentText)
            setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
            background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 12f, rippleColor = OPAY_GREEN_PRESSED)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) }
            setOnClickListener {
                payPasteText = readClipboardText()?.takeIf { it.isNotBlank() } ?: SIMULATED_CLIPBOARD_PAYMENT
                onRebuild()
            }
        })
        btnRow.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, "x-circle", "  Clear", 13f)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (payPasteText.isNotEmpty()) palette.keyText else palette.textMuted)
            setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
            background = KoraKeyTheme.roundedBox(
                context,
                if (payPasteText.isNotEmpty()) palette.keyModifierBg else Color.TRANSPARENT,
                palette.border,
                radiusDp = 12f,
                rippleColor = palette.keyPressedBg
            )
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4f) }
            isEnabled = payPasteText.isNotEmpty()
            setOnClickListener {
                payPasteText = ""
                onRebuild()
            }
        })
        col.addView(btnRow)

        if (payPasteText.isBlank()) {
            col.addView(TextView(context).apply {
                text = KoraIcons.spanned(context, "clipboard", "  Copy payment details anywhere, then paste them here", 13f)
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
                setPadding(dp(8f), dp(16f), dp(8f), dp(8f))
            })
            return
        }

        val (recipient, amount) = parsePastedPayment(payPasteText)
        val canPay = amount > 0
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18f), dp(18f), dp(18f), dp(18f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.accent, borderWidthDp = 1.5f, radiusDp = 16f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        card.addView(TextView(context).apply {
            text = "DETAILS DETECTED"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.accent)
            letterSpacing = 0.08f
            setPadding(0, 0, 0, dp(8f))
        })
        card.addView(TextView(context).apply {
            text = recipient ?: "Recipient not detected"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4f))
        })
        card.addView(TextView(context).apply {
            text = if (amount > 0) naira(amount) else "Amount not detected"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.accent)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12f))
        })
        card.addView(TextView(context).apply {
            text = if (canPay) KoraIcons.spanned(context, "send-fill", "  Pay Now", 14f) else "Enter Amount to Pay"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (canPay) palette.accentText else palette.textMuted)
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = KoraKeyTheme.roundedBox(
                context,
                if (canPay) palette.accent else palette.keyModifierBg,
                radiusDp = 12f,
                rippleColor = if (canPay) OPAY_GREEN_PRESSED else null
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            isEnabled = canPay
            setOnClickListener {
                if (!canPay) return@setOnClickListener
                payReceipt = formatPaymentReceipt(recipient ?: "Pasted recipient", "Paste to Pay", amount)
                onRebuild()
            }
        })
        col.addView(card)
    }

    private fun renderPayBankMode(col: LinearLayout, palette: KoraPalette) {
        addSectionLabel(col, palette, "RECENT BENEFICIARIES")
        val benScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) }
        }
        val benRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in RECENT_BENEFICIARY_NAMES.indices) {
            val acct = RECENT_BENEFICIARY_ACCTS[i]
            val bankId = RECENT_BENEFICIARY_BANKS[i]
            val selected = payAccountNum == acct && bankIndexOf(payBank) == bankIndexOf(bankId)
            val bi = bankIndexOf(bankId)
            val chip = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (selected) OPAY_GREEN_SOFT else palette.cardBg,
                    if (selected) OPAY_GREEN else palette.border,
                    radiusDp = 12f,
                    rippleColor = palette.keyPressedBg
                )
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) }
                setOnClickListener {
                    payAccountNum = acct
                    payBank = bankId
                    payAccountName = RECENT_BENEFICIARY_NAMES[i]
                    onRebuild()
                }
            }
            val avatar = LinearLayout(context).apply {
                gravity = Gravity.CENTER
                background = KoraKeyTheme.roundedBox(context, PAY_BANK_COLORS[bi], radiusDp = 15f)
                layoutParams = LinearLayout.LayoutParams(dp(30f), dp(30f)).apply { marginEnd = dp(8f) }
            }
            avatar.addView(TextView(context).apply {
                text = RECENT_BENEFICIARY_NAMES[i].take(1)
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            chip.addView(avatar)
            val chipInfo = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            chipInfo.addView(TextView(context).apply {
                text = RECENT_BENEFICIARY_NAMES[i]
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
            })
            chipInfo.addView(TextView(context).apply {
                text = "${PAY_BANK_NAMES[bi]} \u00B7 ${acct.takeLast(4)}"
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.textMuted)
            })
            chip.addView(chipInfo)
            benRow.addView(chip)
        }
        benScroll.addView(benRow)
        col.addView(benScroll)

        // Recipient Account card
        val card1 = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 16f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14f) }
        }
        val c1Header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12f) }
        }
        c1Header.addView(TextView(context).apply {
            text = "Recipient Account"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val badge = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            background = KoraKeyTheme.roundedBox(context, OPAY_GREEN_SOFT, radiusDp = 10f)
        }
        badge.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, "lightning-charge-fill", "", 12f)
            textSize = 1f
            setTextColor(OPAY_GREEN)
            layoutParams = LinearLayout.LayoutParams(dp(14f), dp(14f))
            gravity = Gravity.CENTER
        })
        badge.addView(TextView(context).apply {
            text = " Instant \u00B7 Free"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(OPAY_GREEN)
        })
        c1Header.addView(badge)
        card1.addView(c1Header)

        val inputRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
            background = KoraKeyTheme.roundedBox(context, palette.inputBg, palette.border, radiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48f)).apply { bottomMargin = dp(12f) }
        }
        inputRow.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, "wallet2", "", 16f)
            textSize = 1f
            setTextColor(OPAY_GREEN)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginEnd = dp(8f) }
        })
        inputRow.addView(payInput(
            "account", palette, payAccountNum, "Enter 10-digit account number",
            android.text.InputType.TYPE_CLASS_NUMBER, 16f,
            palette.inputBg, Color.TRANSPARENT, 0f, 0f
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            background = null
            setPadding(0, dp(10f), 0, dp(10f))
            letterSpacing = 0.1f
            filters = arrayOf(android.text.InputFilter.LengthFilter(10))
        })
        inputRow.addView(TextView(context).apply {
            text = "${payAccountNum.length}/10"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
        })
        card1.addView(inputRow)

        card1.addView(TextView(context).apply {
            text = "SELECT BANK"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
            setPadding(0, 0, 0, dp(6f))
        })
        val activeBank = payBank
        for (rowIdx in 0..1) {
            val gridRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7f) }
            }
            for (colIdx in 0..3) {
                val bi = rowIdx * 4 + colIdx
                val active = PAY_BANK_IDS[bi] == activeBank
                val tile = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(4f), dp(9f), dp(4f), dp(9f))
                    background = KoraKeyTheme.roundedBox(
                        context,
                        if (active) OPAY_GREEN_SOFT else palette.inputBg,
                        if (active) OPAY_GREEN else palette.border,
                        borderWidthDp = 1.5f,
                        radiusDp = 12f,
                        rippleColor = palette.keyPressedBg
                    )
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = if (colIdx < 3) dp(7f) else 0 }
                    setOnClickListener {
                        payBank = PAY_BANK_IDS[bi]
                        payAccountName = ""
                        onRebuild()
                    }
                }
                val dot = LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    background = KoraKeyTheme.roundedBox(context, PAY_BANK_COLORS[bi], radiusDp = 15f)
                    layoutParams = LinearLayout.LayoutParams(dp(30f), dp(30f)).apply { bottomMargin = dp(5f) }
                }
                dot.addView(TextView(context).apply {
                    text = PAY_BANK_SHORTS[bi]
                    textSize = 9f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                })
                tile.addView(dot)
                tile.addView(TextView(context).apply {
                    text = PAY_BANK_NAMES[bi]
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(if (active) OPAY_GREEN else palette.keyText)
                })
                gridRow.addView(tile)
            }
            card1.addView(gridRow)
        }

        if (payAccountNum.isNotBlank()) {
            val banner = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(11f), dp(11f), dp(11f), dp(11f))
                background = KoraKeyTheme.roundedBox(context, OPAY_GREEN_SOFT, OPAY_GREEN, radiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(5f) }
            }
            banner.addView(TextView(context).apply {
                text = KoraIcons.spanned(context, "check-circle-fill", "", 18f)
                textSize = 1f
                setTextColor(OPAY_GREEN)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(dp(22f), dp(22f)).apply { marginEnd = dp(10f) }
            })
            val bCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            bCol.addView(TextView(context).apply {
                text = resolvedPayAccountName()
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
            })
            bCol.addView(TextView(context).apply {
                text = "${PAY_BANK_NAMES[bankIndexOf(payBank)]} \u2022 $payAccountNum"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(OPAY_GREEN)
            })
            banner.addView(bCol)
            card1.addView(banner)
        } else {
            col.addView(TextView(context).apply {
                text = "Enter 10 digits to verify account name"
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
                setPadding(0, 0, 0, dp(14f))
            })
        }
        col.addView(card1)

        // Amount & Remark card
        val card2 = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 16f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        addRnAmountSection(card2, palette)
        addNoteInput(card2, palette, "Remark (Optional, e.g. Order #204)", palette.inputBg)
        col.addView(card2)
    }

    private fun payBankFooter(palette: KoraPalette): LinearLayout {
        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.toolbarBg)
            setPadding(dp(14f), dp(10f), dp(14f), dp(14f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val feeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) }
        }
        feeRow.addView(TextView(context).apply {
            text = "Transfer Fee"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        feeRow.addView(TextView(context).apply {
            text = "\u20A60.00 (Free)"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(OPAY_GREEN)
        })
        footer.addView(feeRow)

        val canPay = payAmount > 0 && payAccountNum.isNotBlank()
        footer.addView(TextView(context).apply {
            text = if (canPay) KoraIcons.spanned(context, "send-fill", "  Send ${naira(payAmount)}", 14f) else "Enter Account & Amount"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (canPay) Color.WHITE else palette.textMuted)
            setPadding(dp(12f), dp(13f), dp(12f), dp(13f))
            background = KoraKeyTheme.roundedBox(
                context,
                if (canPay) OPAY_GREEN else palette.keyModifierBg,
                radiusDp = 12f,
                rippleColor = if (canPay) OPAY_GREEN_PRESSED else null
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            isEnabled = canPay
            setOnClickListener {
                if (!canPay) return@setOnClickListener
                val bi = bankIndexOf(payBank)
                val recipient = "${resolvedPayAccountName()} (${PAY_BANK_NAMES[bi]} \u2022 $payAccountNum)"
                payReceipt = formatPaymentReceipt(recipient, "Bank Transfer", payAmount)
                onRebuild()
            }
        })
        return footer
    }

    private fun renderPayReceipt(body: LinearLayout, palette: KoraPalette, receipt: String) {
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, OPAY_GREEN, borderWidthDp = 1.5f, radiusDp = 16f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val circle = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            background = KoraKeyTheme.roundedBox(context, OPAY_GREEN_SOFT, radiusDp = 21f)
            layoutParams = LinearLayout.LayoutParams(dp(42f), dp(42f)).apply { bottomMargin = dp(8f) }
        }
        circle.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, "check-circle-fill", "", 26f)
            textSize = 1f
            setTextColor(OPAY_GREEN)
        })
        card.addView(circle)
        card.addView(TextView(context).apply {
            text = "Transfer Successful"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(6f))
        })
        card.addView(TextView(context).apply {
            text = receipt
            textSize = 12f
            lineHeight = dp(17f)
            gravity = Gravity.CENTER
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, dp(12f))
        })

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        actions.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, "share-fill", "  Send Receipt to Chat", 13f)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
            background = KoraKeyTheme.roundedBox(context, OPAY_GREEN, radiusDp = 10f, rippleColor = OPAY_GREEN_PRESSED)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) }
            setOnClickListener {
                onInsertText(receipt)
            }
        })
        actions.addView(TextView(context).apply {
            text = KoraIcons.spanned(context, "arrow-repeat", "  New Payment", 13f)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
            background = KoraKeyTheme.roundedBox(context, palette.keyModifierBg, palette.border, radiusDp = 10f, rippleColor = palette.keyPressedBg)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4f) }
            setOnClickListener {
                payReceipt = null
                setPayMode("choose")
            }
        })
        card.addView(actions)
        wrap.addView(card)
        scroll.addView(wrap)
        body.addView(scroll)
    }

    // ==================== 3. AIRTIME & DATA PANEL ====================
    private fun commitCustomAmount() {
        val parsed = airtimeCustomBuffer.filter { it.isDigit() }.toIntOrNull() ?: 0
        airtimeCustomAmount = parsed
        airtimeCustomBuffer = when {
            parsed in 100..500_000 -> parsed.toString()
            parsed == 0 -> ""
            else -> airtimeCustomBuffer // keep invalid entry visible
        }
    }

    fun setAirtimeMode(mode: String) {
        airtimeMode = if (mode == "data") "data" else "airtime"
        airtimePayStep = "form"
    }

    fun renderAirtimePanel(body: LinearLayout, palette: KoraPalette, panelHeightPx: Int) {
        body.addView(makeHeader("Airtime & Data", palette))

        if (airtimePayStep == "confirm") {
            renderAirtimeConfirmStep(body, palette)
            return
        }
        if (airtimePayStep == "pin") {
            renderAirtimePinStep(body, palette)
            return
        }

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(8f), dp(12f), dp(14f))
        }

        // Mode toggle (Airtime | Data)
        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8f))
        }
        for ((mId, mLabel) in listOf("airtime" to "Airtime", "data" to "Data")) {
            val active = airtimeMode == mId
            modeRow.addView(TextView(context).apply {
                text = mLabel
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) palette.accentText else palette.textSecondary)
                setPadding(0, dp(8f), 0, dp(8f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) palette.accent else palette.cardBg,
                    palette.border,
                    radiusDp = 9f
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    airtimeMode = mId
                    onRebuild()
                }
            })
        }
        col.addView(modeRow)

        // Network row
        val netRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8f))
        }
        for (net in listOf("MTN", "Airtel", "Glo", "9mobile")) {
            val active = airtimeNetwork == net
            netRow.addView(TextView(context).apply {
                text = net
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) palette.accent else palette.keyText)
                setPadding(0, dp(7f), 0, dp(7f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) palette.accentSoft else palette.cardBg,
                    if (active) palette.accent else palette.border,
                    radiusDp = 8f
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5f) }
                setOnClickListener {
                    airtimeNetwork = net
                    onRebuild()
                }
            })
        }
        col.addView(netRow)

        // Phone display
        col.addView(TextView(context).apply {
            text = "Recipient: $airtimePhone ($airtimeNetwork)"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 8f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            }
        })

        // Super Value Pack Voucher
        col.addView(TextView(context).apply {
            text = if (airtimeUseVoucher) "✓ Super Value Pack Applied • ₦70 Off" else "○ Super Value Pack • Tap for ₦70 Off"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.accent)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            background = KoraKeyTheme.roundedBox(
                context,
                palette.accentSoft,
                if (airtimeUseVoucher) palette.accent else Color.TRANSPARENT,
                radiusDp = 9f
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8f)
            }
            setOnClickListener {
                airtimeUseVoucher = !airtimeUseVoucher
                onRebuild()
            }
        })

        if (airtimeMode == "airtime") {
            val tiers = listOf(
                50 to "₦1 Cashback", 100 to "₦2 Cashback", 200 to "₦4 Cashback",
                300 to "₦6 Cashback", 500 to "₦10 Cashback", 1000 to "₦20 Cashback",
                1500 to "₦30 Cashback", 2000 to "₦40 Cashback", 5000 to "₦100 Cashback"
            )
            for (rowTiers in tiers.chunked(3)) {
                val r = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(10f))
                }
                for ((amt, cb) in rowTiers) {
                    val active = airtimeCustomAmount == 0 && airtimeAmount == amt
                    val tile = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(4f), dp(16f), dp(4f), dp(16f))
                        minimumHeight = dp(78f)
                        background = KoraKeyTheme.roundedBox(
                            context,
                            if (active) palette.accentSoft else palette.cardBg,
                            if (active) palette.accent else palette.border,
                            radiusDp = 12f
                        )
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(10f)
                        }
                        setOnClickListener {
                            airtimeAmount = amt
                            airtimeCustomAmount = 0
                            onRebuild()
                        }
                    }
                    tile.addView(TextView(context).apply {
                        text = naira(amt)
                        textSize = 15f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(palette.keyText)
                    })
                    tile.addView(TextView(context).apply {
                        text = cb
                        textSize = 9.5f
                        setTextColor(palette.accent)
                        setPadding(0, dp(3f), 0, 0)
                    })
                    r.addView(tile)
                }
                col.addView(r)
            }

            // Custom amount input (min ₦100)
            val customRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2f), 0, dp(4f))
            }
            customRow.addView(TextView(context).apply {
                text = "₦"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
                setPadding(0, 0, dp(6f), 0)
            })
            val customDisplay = when {
                airtimeCustomEntry && airtimeCustomBuffer.isNotEmpty() -> airtimeCustomBuffer
                airtimeCustomEntry -> "Type amount…"
                airtimeCustomAmount > 0 -> NumberFormat.getNumberInstance(Locale.US).format(airtimeCustomAmount)
                else -> "Custom amount (min ₦100)"
            }
            customRow.addView(TextView(context).apply {
                text = customDisplay
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(
                    when {
                        airtimeCustomEntry -> palette.keyText
                        airtimeCustomAmount > 0 -> palette.keyText
                        else -> palette.textMuted
                    }
                )
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                background = KoraKeyTheme.roundedBox(
                    context,
                    palette.inputBg,
                    if (airtimeCustomEntry) palette.accent else palette.border,
                    radiusDp = 8f
                )
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                setOnClickListener {
                    airtimeCustomEntry = !airtimeCustomEntry
                    if (airtimeCustomEntry) {
                        airtimeCustomBuffer = if (airtimeCustomAmount > 0) airtimeCustomAmount.toString() else ""
                    } else {
                        commitCustomAmount()
                    }
                    onRebuild()
                }
            })
            // Clear custom → back to tier
            if (airtimeCustomAmount > 0 && !airtimeCustomEntry) {
                customRow.addView(TextView(context).apply {
                    text = "✕"
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(palette.textMuted)
                    setPadding(dp(8f), dp(10f), dp(4f), dp(10f))
                    setOnClickListener {
                        airtimeCustomAmount = 0
                        airtimeCustomBuffer = ""
                        onRebuild()
                    }
                })
            }
            col.addView(customRow)

            if (airtimeCustomEntry) {
                val padRows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("⌫", "0", "✓")
                )
                for (padRow in padRows) {
                    val pr = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(0, 0, 0, dp(4f))
                    }
                    for (key in padRow) {
                        pr.addView(TextView(context).apply {
                            text = key
                            textSize = 16f
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            setTextColor(
                                when (key) {
                                    "✓" -> palette.accentText
                                    "⌫" -> palette.keyText
                                    else -> palette.keyText
                                }
                            )
                            setPadding(0, dp(10f), 0, dp(10f))
                            background = KoraKeyTheme.roundedBox(
                                context,
                                when (key) {
                                    "✓" -> palette.accent
                                    else -> palette.cardBg
                                },
                                palette.border,
                                radiusDp = 8f
                            )
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = if (key != "✓") dp(5f) else 0
                            }
                            setOnClickListener {
                                when (key) {
                                    "⌫" -> airtimeCustomBuffer = airtimeCustomBuffer.dropLast(1)
                                    "✓" -> {
                                        commitCustomAmount()
                                        airtimeCustomEntry = false
                                    }
                                    else -> {
                                        if (airtimeCustomBuffer.length < 7) {
                                            airtimeCustomBuffer = (airtimeCustomBuffer + key).trimStart('0')
                                        }
                                    }
                                }
                                onRebuild()
                            }
                        })
                    }
                    col.addView(pr)
                }
            }

            val effectiveAmt = if (airtimeCustomAmount >= 100) airtimeCustomAmount else airtimeAmount
            val finalAmt = maxOf(0, effectiveAmt - if (airtimeUseVoucher) 70 else 0)
            val canPay = airtimeCustomAmount == 0 || airtimeCustomAmount >= 100
            airtimePendingPayload =
                "📱 *Airtime Top-Up*\nNetwork: $airtimeNetwork\nPhone: $airtimePhone\nAmount: ${naira(effectiveAmt)} (Paid: ${naira(finalAmt)}) ✅"
            col.addView(TextView(context).apply {
                text = if (canPay) {
                    "Pay ${naira(finalAmt)}"
                } else {
                    "Minimum custom amount is ₦100"
                }
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (canPay) palette.accentText else palette.textMuted)
                setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (canPay) palette.accent else palette.inputBg,
                    if (canPay) Color.TRANSPARENT else palette.border,
                    radiusDp = 10f
                )
                setOnClickListener {
                    if (!canPay) return@setOnClickListener
                    airtimePinSubmitRunnable?.let { airtimeMainHandler.removeCallbacks(it) }
                    airtimePinSubmitRunnable = null
                    airtimePinBuffer = ""
                    airtimePayStep = "confirm"
                    onRebuild()
                }
            })
        } else {
            val bundles = listOf(
                Triple("1 GB • 1 Day", 350, "1 GB"),
                Triple("2.5 GB • 2 Days", 600, "2.5 GB"),
                Triple("10 GB • 30 Days", 3000, "10 GB"),
                Triple("20 GB • 30 Days", 5500, "20 GB")
            )
            bundles.forEachIndexed { idx, (label, price, size) ->
                val active = idx == selectedDataIdx
                col.addView(TextView(context).apply {
                    text = "$label — ${naira(price)}"
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (active) palette.accent else palette.keyText)
                    setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
                    background = KoraKeyTheme.roundedBox(
                        context,
                        if (active) palette.accentSoft else palette.cardBg,
                        if (active) palette.accent else palette.border,
                        radiusDp = 8f
                    )
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(6f)
                    }
                    setOnClickListener {
                        selectedDataIdx = idx
                        onRebuild()
                    }
                })
            }
            val chosen = bundles.getOrElse(selectedDataIdx) { bundles[0] }
            airtimePendingPayload =
                "🌐 *Data Bundle*\nNetwork: $airtimeNetwork\nPlan: ${chosen.first}\nPhone: $airtimePhone\nPrice: ${naira(chosen.second)} ✅"
            col.addView(TextView(context).apply {
                text = "Pay ${naira(chosen.second)} (${chosen.third})"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.accentText)
                setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 10f)
                setOnClickListener {
                    airtimePinSubmitRunnable?.let { airtimeMainHandler.removeCallbacks(it) }
                    airtimePinSubmitRunnable = null
                    airtimePinBuffer = ""
                    airtimePayStep = "confirm"
                    onRebuild()
                }
            })
        }

        scroll.addView(col)
        body.addView(scroll)
    }

    private fun renderAirtimeConfirmStep(body: LinearLayout, palette: KoraPalette) {
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(20f), dp(16f), dp(16f))
        }

        val isAirtime = airtimeMode == "airtime"
        val effectiveAmt = if (isAirtime) {
            if (airtimeCustomAmount >= 100) airtimeCustomAmount else airtimeAmount
        } else {
            val bundles = listOf(350, 600, 3000, 5500)
            bundles.getOrElse(selectedDataIdx) { bundles[0] }
        }
        val finalAmt = if (isAirtime) {
            maxOf(0, effectiveAmt - if (airtimeUseVoucher) 70 else 0)
        } else effectiveAmt

        col.addView(TextView(context).apply {
            text = "Confirm Top-Up"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            setPadding(0, 0, 0, dp(4f))
        })
        col.addView(TextView(context).apply {
            text = "Review details before entering your PIN"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(palette.textMuted)
            setPadding(0, 0, 0, dp(16f))
        })

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(8f), dp(14f), dp(8f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
        }
        fun addRow(label: String, value: String, valueColor: Int = palette.keyText, last: Boolean = false) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10f), 0, if (last) dp(4f) else dp(10f))
            }
            row.addView(TextView(context).apply {
                text = label
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.textMuted)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(context).apply {
                text = value
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.END
                setTextColor(valueColor)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f)
            })
            card.addView(row)
        }
        addRow("Type", if (isAirtime) "Airtime" else "Data Bundle")
        addRow("Network", airtimeNetwork)
        addRow("Recipient", airtimePhone)
        if (isAirtime) {
            addRow("Amount", naira(effectiveAmt))
            if (airtimeUseVoucher) addRow("Voucher", "-₦70 Applied", palette.accent)
        } else {
            val labels = listOf("1 GB • 1 Day", "2.5 GB • 2 Days", "10 GB • 30 Days", "20 GB • 30 Days")
            addRow("Plan", labels.getOrElse(selectedDataIdx) { labels[0] })
        }
        addRow("You Pay", naira(finalAmt), palette.accent, last = true)
        col.addView(card)

        col.addView(TextView(context).apply {
            text = "Confirm — Enter PIN"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.accentText)
            setPadding(dp(12f), dp(14f), dp(12f), dp(14f))
            background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(18f)
            }
            setOnClickListener {
                airtimePinBuffer = ""
                airtimePayStep = "pin"
                onRebuild()
            }
        })
        col.addView(TextView(context).apply {
            text = "Cancel"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.textMuted)
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            setOnClickListener {
                airtimePayStep = "form"
                airtimePinBuffer = ""
                onRebuild()
            }
        })

        scroll.addView(col)
        body.addView(scroll)
    }

    private fun renderAirtimePinStep(body: LinearLayout, palette: KoraPalette) {
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(16f), dp(16f), dp(16f))
        }

        val isAirtime = airtimeMode == "airtime"
        val effectiveAmt = if (isAirtime) {
            if (airtimeCustomAmount >= 100) airtimeCustomAmount else airtimeAmount
        } else {
            val bundles = listOf(350, 600, 3000, 5500)
            bundles.getOrElse(selectedDataIdx) { bundles[0] }
        }
        val finalAmt = if (isAirtime) {
            maxOf(0, effectiveAmt - if (airtimeUseVoucher) 70 else 0)
        } else effectiveAmt

        col.addView(TextView(context).apply {
            text = "🔒"
            textSize = 32f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8f))
        })
        col.addView(TextView(context).apply {
            text = "Enter Transaction PIN"
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
        })
        col.addView(TextView(context).apply {
            text = "Enter your 4-digit PIN to authorize ${naira(finalAmt)}"
            textSize = 12.5f
            gravity = Gravity.CENTER
            setTextColor(palette.textMuted)
            setPadding(dp(20f), dp(4f), dp(20f), dp(16f))
        })

        // PIN dots
        val dotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(20f))
        }
        for (i in 0 until 4) {
            val filled = i < airtimePinBuffer.length
            dotsRow.addView(TextView(context).apply {
                text = if (filled) "●" else "○"
                textSize = 22f
                setTextColor(if (filled) palette.accent else palette.textMuted)
                setPadding(dp(8f), 0, dp(8f), 0)
            })
        }
        col.addView(dotsRow)

        // Number pad
        val padRows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("⌫", "0", "✓")
        )
        for (padRow in padRows) {
            val pr = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(6f))
            }
            for (key in padRow) {
                val keyBtn = TextView(context).apply {
                    text = key
                    textSize = 18f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(
                        when (key) {
                            "✓" -> palette.accentText
                            else -> palette.keyText
                        }
                    )
                    setPadding(0, dp(12f), 0, dp(12f))
                    background = KoraKeyTheme.roundedBox(
                        context,
                        when (key) {
                            "✓" -> palette.accent
                            else -> palette.cardBg
                        },
                        palette.border,
                        radiusDp = 10f
                    )
                    layoutParams = LinearLayout.LayoutParams(dp(72f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = if (key != "✓") dp(8f) else 0
                    }
                    setOnClickListener {
                        when (key) {
                            "⌫" -> {
                                airtimePinBuffer = airtimePinBuffer.dropLast(1)
                                onRebuild()
                            }
                            "✓" -> {
                                if (airtimePinBuffer.length == 4) {
                                    airtimePinSubmitRunnable?.let { airtimeMainHandler.removeCallbacks(it) }
                                    airtimePinSubmitRunnable = null
                                    onInsertText(airtimePendingPayload)
                                    airtimePayStep = "form"
                                    airtimePinBuffer = ""
                                    onRebuild()
                                }
                            }
                            else -> {
                                if (airtimePinBuffer.length < 4) {
                                    airtimePinBuffer += key
                                    if (airtimePinBuffer.length == 4) {
                                        airtimePinSubmitRunnable?.let { airtimeMainHandler.removeCallbacks(it) }
                                        val submit = Runnable {
                                            airtimePinSubmitRunnable = null
                                            if (airtimePayStep == "pin" && airtimePinBuffer.length == 4) {
                                                onInsertText(airtimePendingPayload)
                                                airtimePayStep = "form"
                                                airtimePinBuffer = ""
                                                onRebuild()
                                            }
                                        }
                                        airtimePinSubmitRunnable = submit
                                        airtimeMainHandler.postDelayed(submit, 350)
                                    }
                                    onRebuild()
                                }
                            }
                        }
                    }
                }
                pr.addView(keyBtn)
            }
            col.addView(pr)
        }

        col.addView(TextView(context).apply {
            text = "Cancel"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.textMuted)
            setPadding(dp(12f), dp(14f), dp(12f), dp(14f))
            setOnClickListener {
                airtimePinSubmitRunnable?.let { airtimeMainHandler.removeCallbacks(it) }
                airtimePinSubmitRunnable = null
                airtimePayStep = "form"
                airtimePinBuffer = ""
                onRebuild()
            }
        })

        scroll.addView(col)
        body.addView(scroll)
    }

    // ==================== 4. TOOLS MENU PANEL (OPAY DASHBOARD STYLE) ====================
    fun renderToolsPanel(
        body: LinearLayout,
        palette: KoraPalette,
        panelHeightPx: Int,
        onSelectTool: (String) -> Unit
    ) {
        val lightUi = KoraKeyTheme.LIGHT
        body.setBackgroundColor(Color.parseColor("#F8FAFC"))
        body.addView(makeHeader("KeySwis Tools", lightUi))

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(10f), dp(14f), dp(18f))
        }

        val brand = KoraKeyPrefs.getReceiptBrand(context)
        val products = KoraKeyPrefs.getProducts(context)
        val totalCatalog = products.sumOf { it.priceNaira }

        // 1. Hero Gradient Card + Overlapping "+" Button
        val heroWrap = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
        }
        val heroCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(16f), dp(18f), dp(28f))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#10B981"), Color.parseColor("#3B82F6"), Color.parseColor("#6366F1"))
            ).apply {
                cornerRadius = dp(16f).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(20f)
            }
        }
        heroCard.addView(TextView(context).apply {
            text = "Good morning,"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#E0F2FE"))
        })
        heroCard.addView(TextView(context).apply {
            text = brand.businessName
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, dp(2f), 0, dp(12f))
        })

        fun addHeroRow(label: String, value: String, big: Boolean = false) {
            val r = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(2f), 0, dp(2f))
            }
            r.addView(TextView(context).apply {
                text = label
                textSize = if (big) 14f else 12f
                typeface = if (big) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            r.addView(TextView(context).apply {
                text = value
                textSize = if (big) 20f else 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            heroCard.addView(r)
        }
        addHeroRow("Active Products", "${products.size} items")
        addHeroRow("Kora ID", payKoraId)
        addHeroRow("Catalog Value", naira(totalCatalog), big = true)
        heroWrap.addView(heroCard)

        val plusFab = TextView(context).apply {
            text = "+"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            elevation = dp(6f).toFloat()
            background = KoraKeyTheme.roundedBox(context, palette.accent, Color.WHITE, borderWidthDp = 2.5f, radiusDp = 24f)
            layoutParams = FrameLayout.LayoutParams(dp(46f), dp(46f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            setOnClickListener {
                KoraKeyPrefs.setPendingReturnPanel(context, "catalogue")
                val i = Intent(context, ReceiptEditActivity::class.java).apply {
                    putExtra("mode", "add_product")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(i)
            }
        }
        heroWrap.addView(plusFab)
        col.addView(heroWrap)

        // 2. Info Banner Card + Pagination Dots (themed to keyboard palette)
        val banner = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
            background = KoraKeyTheme.roundedBox(context, palette.accentSoft, palette.accent, borderWidthDp = 1f, radiusDp = 12f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) }
            setOnClickListener { onSelectTool("receipt") }
        }
        banner.addView(KoraKeyTheme.makeToolbarIcon(context, "receipt", palette.accent, sizeDp = 24f).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(12f)
        })
        banner.addView(TextView(context).apply {
            text = "Create branded receipts, quick replies & accept payments right inside WhatsApp!"
            textSize = 12f
            setTextColor(palette.keyText)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        col.addView(banner)

        val dots = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10f))
        }
        for (i in 0..3) {
            dots.addView(View(context).apply {
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (i == 0) palette.accent else palette.border,
                    radiusDp = 4f
                )
                layoutParams = LinearLayout.LayoutParams(dp(6f), dp(6f)).apply { marginEnd = dp(5f) }
            })
        }
        col.addView(dots)

        // 3. Section Header + 2-Column Clean Action Cards
        col.addView(TextView(context).apply {
            text = "Vendor Tools"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#111827"))
            setPadding(0, 0, 0, dp(8f))
        })

        data class ToolTile(val id: String, val iconId: String, val title: String, val sub: String, val highlighted: Boolean = false)
        val tools = listOf(
            ToolTile("catalogue", "catalogue", "Marketplace", "${products.size} products"),
            ToolTile("receipt", "receipt", "Receipt", "Branded PNG", highlighted = true),
            ToolTile("send_money", "pay", "Send & Pay", "Kora ID & Bank"),
            ToolTile("snap_pay", "search", "Snap & Pay", "OCR scan & pay"),
            ToolTile("airtime", "airtime", "Airtime", "4 networks"),
            ToolTile("voice", "voice", "Voice Note", "Long dictation"),
            ToolTile("stock", "stock", "Stock", "Inventory status"),
            ToolTile("debt", "debt", "Debt Tracker", "Buyer reminders"),
            ToolTile("ai", "ai", "AI Assistant", "Smart replies"),
            ToolTile("quick_replies", "replies", "Quick Replies", "Saved templates"),
            ToolTile("clipboard", "clipboard", "Clipboard", "Copied history"),
            ToolTile("settings", "settings", "Settings", "Themes & keys")
        )
        for (pair in tools.chunked(2)) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(8f))
            }
            for (t in pair) {
                val bg = if (t.highlighted) Color.parseColor("#10B981") else Color.WHITE
                val border = if (t.highlighted) Color.parseColor("#10B981") else Color.parseColor("#E5E7EB")
                val iconTint = if (t.highlighted) Color.WHITE else Color.parseColor("#10B981")
                val titleClr = if (t.highlighted) Color.WHITE else Color.parseColor("#111827")
                val subClr = if (t.highlighted) Color.parseColor("#D1FAE5") else Color.parseColor("#6B7280")

                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12f), dp(12f), dp(10f), dp(12f))
                    background = KoraKeyTheme.roundedBox(context, bg, border, radiusDp = 12f, rippleColor = Color.parseColor("#E2E8F0"))
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) }
                    setOnClickListener { onSelectTool(t.id) }
                }
                card.addView(KoraKeyTheme.makeToolbarIcon(context, t.iconId, iconTint, sizeDp = 22f).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(10f)
                })
                val txtCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                txtCol.addView(TextView(context).apply {
                    text = t.title
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(titleClr)
                })
                txtCol.addView(TextView(context).apply {
                    text = t.sub
                    textSize = 10.5f
                    setTextColor(subClr)
                })
                card.addView(txtCol)
                row.addView(card)
            }
            col.addView(row)
        }
        scroll.addView(col)
        body.addView(scroll)
    }

    // ==================== 5. STOCK MANAGER PANEL ====================
    fun renderStockPanel(body: LinearLayout, palette: KoraPalette, panelHeightPx: Int) {
        body.addView(makeHeader("Stock Manager", palette))
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(14f))
        }
        val products = KoraKeyPrefs.getProducts(context)
        for (p in products) {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7f) }
            }
            val info = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(context).apply {
                text = p.name
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
            })
            info.addView(TextView(context).apply {
                text = "${p.category} • ${naira(p.priceNaira)} • ${p.availability}"
                textSize = 11f
                setTextColor(palette.accent)
            })
            card.addView(info)
            card.addView(TextView(context).apply {
                text = "Share"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.accentText)
                setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
                background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 8f)
                setOnClickListener {
                    onInsertText("📦 *${p.name}*\nStatus: ${p.availability}\nPrice: ${naira(p.priceNaira)}")
                }
            })
            col.addView(card)
        }
        scroll.addView(col)
        body.addView(scroll)
    }

    // ==================== 6. DEBT TRACKER PANEL ====================
    fun renderDebtPanel(body: LinearLayout, palette: KoraPalette, panelHeightPx: Int) {
        body.addView(makeHeader("Debt Tracker", palette))
        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(14f))
        }
        val entries = listOf(
            Triple("Amina Bello", 18500, "Due Today • Ankara Tote Bag"),
            Triple("Chidi Okafor", 32000, "2 days overdue • Wireless Earbuds"),
            Triple("Zara Danjuma", 9500, "Due Friday • Silk Scarf")
        )
        for ((name, amt, note) in entries) {
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7f) }
            }
            val info = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(context).apply {
                text = "$name — ${naira(amt)}"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
            })
            info.addView(TextView(context).apply {
                text = note
                textSize = 11f
                setTextColor(palette.textSecondary)
            })
            card.addView(info)
            card.addView(TextView(context).apply {
                text = "Remind"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.accentText)
                setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
                background = KoraKeyTheme.roundedBox(context, palette.accent, radiusDp = 8f)
                setOnClickListener {
                    onInsertText("Hello $name 👋, gentle reminder regarding your pending balance of ${naira(amt)} ($note). Thank you! 🙏")
                }
            })
            col.addView(card)
        }
        scroll.addView(col)
        body.addView(scroll)
    }

}
