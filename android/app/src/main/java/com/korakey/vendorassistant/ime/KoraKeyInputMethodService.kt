package com.korakey.vendorassistant.ime

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.korakey.vendorassistant.ime.prediction.KoraPredictionEngine
import java.io.File
import java.io.FileOutputStream
import android.inputmethodservice.InputMethodService
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.korakey.vendorassistant.bridge.KoraKeyVoiceRelay
import java.text.NumberFormat
import java.util.Locale

class KoraKeyInputMethodService : InputMethodService() {

    private enum class LayoutMode { LETTERS, SYMBOLS, SYMBOLS_MORE }
    private enum class ShiftState { OFF, ON, CAPS }
    private enum class PanelId { NONE, TOOLS, CHAT, AI, CATALOGUE, STOCK, DEBT, RECEIPT, SEND_MONEY, AIRTIME, DATA, QUICK_REPLIES, CLIPBOARD, VOICE, EMOJI, SETTINGS, MESSAGES }

    private data class CommandAction(
        val id: String,
        val kind: String, // "transfer" | "data" | "airtime"
        val title: String,
        val subtitle: String,
        val amountNaira: Int
    )

    private val incomingMessages = mutableListOf<KoraAlertMessage>()

    private var vendorPanels: KoraKeyVendorPanels? = null
    private var predictionEngine: KoraPredictionEngine? = null
    private var lastAutocorrectOriginal: String? = null
    private var lastAutocorrectCorrected: String? = null
    /** Last time the user edited the word before the cursor — powers the pause-before-space rule. */
    private var lastWordActivityAtMs = 0L
    /** Raw words corrected once this session; retyping one keeps it exactly as typed. */
    private val sessionAutoCorrectedTypos = HashSet<String>()
    /** Pause after the last edit of a word beyond which space must not force a correction. */
    private val pauseBeforeSpaceMs = 1200L
    /** Last rendered suggestion strip contents — skip rebuilds when unchanged (no flicker). */
    private var lastSuggestionSignature: String? = null

    private var rootLayout: LinearLayout? = null
    private var toolbarRow: LinearLayout? = null
    private var suggestionRow: LinearLayout? = null
    private var bodyContainer: LinearLayout? = null
    private var navBarBottomInset = 0
    private var navBarLeftInset = 0
    private var navBarRightInset = 0
    private var statusBarTopInset = 0

    private var settings = KoraKeySettingsData()
    private var layoutMode = LayoutMode.LETTERS
    private var shiftState = ShiftState.ON
    private var activePanel = PanelId.NONE
    private var isSensitiveField = false
    private var currentImeOptions = EditorInfo.IME_ACTION_UNSPECIFIED
    private var isMultiline = false

    private var lastShiftTapMs = 0L
    private val mainHandler = Handler(Looper.getMainLooper())
    private var repeatDeleteRunnable: Runnable? = null
    private var speaker: KoraKeySpeaker? = null
    private var autoTeaserPending = false

    private var selectedProduct: KoraProduct? = null
    private var catalogueSelectMode = false
    private val selectedCatalogueIds = linkedSetOf<String>()
    private var catalogueSearchQuery = ""
    private var catalogueSearchFocused = false
    private var catalogueFormMode: String? = null // null | "add" | "edit"
    private var catalogueFormName = ""
    private var catalogueFormPrice = ""
    private var catalogueFormDesc = ""
    private var catalogueFormActiveField = "name" // "name" | "price" | "desc"
    private var catalogueFormShowKeys = true
    private var selectedEmojiCategory = 0
    private var aiGeneratedText: String? = null
    private var voiceStatusText = "Tap mic to start continuous voice dictation"
    private var voiceTranscriptText = ""
    private var voiceLivePartial = ""
    /** Text last written to the message box by voice (for replace-on-update). */
    private var voiceEditorCommitted = ""
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningVoice = false
    private var voiceContinuousMode = false
    private var voiceEditingInline = false
    private var lastSpeechActivityMs = 0L
    private var voiceSilenceWatcher: Runnable? = null
    private var voiceSessionActive = false
    /** Bumped on every start/pause/finish so stale recognizer callbacks are ignored. */
    private var voiceSessionEpoch = 0

    // Voice Pay / Buy tab inside Voice panel
    private var voicePayMode = false
    private var commandInputText = ""
    private var commandListening = false
    private var commandEditingInline = false
    private var commandStep = "compose" // "compose" | "pin" | "done"
    private var commandPinText = ""
    private var commandPinError: String? = null
    private val commandActions = mutableListOf<CommandAction>()
    private var activeInlineEditText: android.widget.EditText? = null
    private val letterKeyViews = ArrayList<Pair<TextView, String>>()
    private var shiftKeyView: TextView? = null
    private var keyPreviewPopup: android.widget.PopupWindow? = null
    private var keyPreviewText: TextView? = null
    private val hidePreviewRunnable = Runnable { keyPreviewPopup?.dismiss() }
    private val suggestionRunnable = Runnable { refreshSuggestionStrip() }
    private var floatingMsgTeaser: TextView? = null
    private var floatingMsgTeaserClose: TextView? = null
    /** Auto-popup of the credit/message teaser. Disabled for now — badge still works. */
    private var teaserPopupEnabled = false
    private val hideTeaserRunnable = Runnable {
        floatingMsgTeaserClose?.visibility = View.GONE
        floatingMsgTeaser?.animate()
            ?.alpha(0f)
            ?.scaleX(0.85f)
            ?.scaleY(0.85f)
            ?.setDuration(220L)
            ?.withEndAction { floatingMsgTeaser?.visibility = View.GONE }
            ?.start()
    }
    private var cachedBgBitmap: Bitmap? = null
    private var cachedBgKey: String = ""
    private var particleOverlay: KoraKeyParticleOverlay? = null
    private var floatingMsgBadge: android.widget.FrameLayout? = null
    private var floatingMsgCircle: android.widget.FrameLayout? = null
    private var floatingMsgIconView: View? = null
    private var floatingMsgCountText: TextView? = null
    private var floatingMsgIconColor: Int = Color.parseColor("#6366F1")

    override fun onCreateInputView(): View {
        settings = KoraKeyPrefs.getSettings(this)
        incomingMessages.clear()
        incomingMessages.addAll(KoraKeyPrefs.getIncomingAlerts(this))
        if (speaker == null) speaker = KoraKeySpeaker(this)
        if (predictionEngine == null) {
            predictionEngine = KoraPredictionEngine(this).apply {
                syncPersonalAndProducts(settings.personalDictionary, KoraKeyPrefs.getProducts(this@KoraKeyInputMethodService))
            }
        }
        if (vendorPanels == null) {
            vendorPanels = KoraKeyVendorPanels(
                context = this,
                onInsertText = { text -> insertTextAndReturn(text) },
                onBackToKeys = {
                    stopVoiceRecognition()
                    activeInlineEditText = null
                    activePanel = PanelId.NONE
                    rebuildAll()
                },
                onOpenTools = {
                    stopVoiceRecognition()
                    activeInlineEditText = null
                    activePanel = PanelId.TOOLS
                    rebuildAll()
                },
                onRebuild = { rebuildAll() },
                onTogglePayVoice = { start ->
                    if (start) startPayVoiceRecognition() else stopVoiceRecognition()
                },
                onRenderKeyboard = { target, pal -> renderKeyboardKeys(target, pal) },
                onSetInlineEdit = { et -> activeInlineEditText = et }
            )
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        rootLayout = root
        rebuildAll()

        val wrapper = android.widget.FrameLayout(this).apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(wrapper) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val status = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            val changed = nav.bottom != navBarBottomInset ||
                nav.left != navBarLeftInset ||
                nav.right != navBarRightInset ||
                status.top != statusBarTopInset
            navBarBottomInset = nav.bottom
            navBarLeftInset = nav.left
            navBarRightInset = nav.right
            statusBarTopInset = status.top
            applyRootInsets(root)
            if (changed && activePanel != PanelId.NONE && activePanel != PanelId.CHAT) {
                rebuildAll()
            }
            insets
        }
        wrapper.addView(root)
        val overlay = KoraKeyParticleOverlay(this).apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        particleOverlay = overlay
        wrapper.addView(overlay)

        val badge = buildFloatingMessageBadge()
        floatingMsgBadge = badge
        wrapper.addView(badge)

        val teaser = buildFloatingMessageTeaser()
        floatingMsgTeaser = teaser
        wrapper.addView(teaser)

        val teaserClose = TextView(this).apply {
            text = "\u2715"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.argb(140, 0, 0, 0), Color.argb(90, 255, 255, 255), borderWidthDp = 1f, radiusDp = 12f)
            layoutParams = android.widget.FrameLayout.LayoutParams(dp(24f), dp(24f), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(40f)
                marginEnd = dp(52f)
            }
            elevation = dp(11f).toFloat()
            visibility = View.GONE
            setOnClickListener {
                triggerHaptic(this)
                hideTeaserRunnable.run()
            }
        }
        floatingMsgTeaserClose = teaserClose
        wrapper.addView(teaserClose)

        updateFloatingMessageBadge(KoraKeyTheme.paletteFor(settings.theme))

        ViewCompat.requestApplyInsets(wrapper)
        return wrapper
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isCandidatesOnly: Boolean) {
        super.onConfigureWindow(win, false, isCandidatesOnly)
        win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        win.setGravity(Gravity.BOTTOM)
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val root = rootLayout ?: return
        if (root.height > 0) {
            val loc = IntArray(2)
            root.getLocationInWindow(loc)
            outInsets.contentTopInsets = loc[1]
            outInsets.visibleTopInsets = loc[1]
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_VISIBLE
        }
    }

    private fun applyRootInsets(root: View) {
        // Voice & Send Money sit in the normal keyboard frame — no status-bar overlay padding
        val isOverlay = activePanel != PanelId.NONE &&
            activePanel != PanelId.CHAT &&
            activePanel != PanelId.VOICE &&
            activePanel != PanelId.SEND_MONEY
        val topPad = if (isOverlay) statusBarTopInset else 0
        root.setPadding(navBarLeftInset, topPad, navBarRightInset, navBarBottomInset)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        settings = KoraKeyPrefs.getSettings(this)
        val pendingPanel = KoraKeyPrefs.consumePendingReturnPanel(this)
        val pendingProdId = KoraKeyPrefs.consumePendingSelectedProductId(this)
        activePanel = when (pendingPanel) {
            "receipt", "receipt_customize" -> PanelId.RECEIPT
            "voice" -> PanelId.VOICE
            "catalogue" -> PanelId.CATALOGUE
            "quick_replies" -> PanelId.QUICK_REPLIES
            "send_money" -> PanelId.SEND_MONEY
            else -> PanelId.NONE
        }
        if (pendingPanel == "send_money") {
            vendorPanels?.openPayPanel()
            KoraKeyPrefs.consumePendingSnapPay(this)?.let { snap ->
                vendorPanels?.applySnapPayDetails(snap.accountNumber, snap.bankName, snap.accountName)
            }
            KoraKeyPrefs.consumePendingQrScan(this)?.let { payload ->
                vendorPanels?.applyScannedQr(payload)
            }
        }
        if (pendingPanel == "receipt_customize") {
            vendorPanels?.setReceiptTab("customize")
        } else if (pendingPanel == "receipt") {
            vendorPanels?.setReceiptTab("preview")
        } else if (pendingPanel == "voice") {
            voiceTranscriptText = KoraKeyPrefs.getVoiceDraft(this)
            voiceEditorCommitted = ""
        } else {
            voiceSessionActive = false
            voiceTranscriptText = ""
            voiceLivePartial = ""
            voiceEditorCommitted = ""
            KoraKeyPrefs.saveVoiceDraft(this, "")
        }
        selectedProduct = if (pendingPanel == "catalogue" && pendingProdId != null) {
            KoraKeyPrefs.getProducts(this).find { it.id == pendingProdId }
        } else null
        aiGeneratedText = null

        val inputType = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION

        isSensitiveField = isPasswordOrSensitive(inputClass, variation)
        isMultiline = (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        currentImeOptions = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION

        layoutMode = when (inputClass) {
            InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE -> LayoutMode.SYMBOLS
            else -> LayoutMode.LETTERS
        }

        shiftState = when {
            isSensitiveField -> ShiftState.OFF
            (inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0 -> ShiftState.CAPS
            (inputType and InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0 ||
                (inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0 -> ShiftState.ON
            else -> ShiftState.ON
        }

        rebuildAll()
        rootLayout?.let { ViewCompat.requestApplyInsets(it) }
        showFloatingMessageTeaser()
        startPaymentSync()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        mainHandler.postDelayed({ showFloatingMessageTeaser() }, 180L)
        startPaymentSync()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        KoraKeyPaymentSync.stop()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        KoraKeyPaymentSync.stop()
        stopRepeatDelete()
        stopSilenceWatcher()
        stopVoiceRecognition()
    }

    override fun onDestroy() {
        super.onDestroy()
        KoraKeyPaymentSync.stop()
        speaker?.shutdown()
        speaker = null
        stopRepeatDelete()
        stopSilenceWatcher()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    private fun startPaymentSync() {
        KoraKeyPaymentSync.start(this) { event ->
            mainHandler.post { onIncomingPayment(event) }
        }
    }

    private fun onIncomingPayment(event: KoraPaymentEvent) {
        if (incomingMessages.any { it.id == event.reference }) return
        val formatted = NumberFormat.getIntegerInstance(Locale("en", "NG")).format(event.amountNaira)
        val sender = event.sender.trim().ifBlank { "Bank transfer" }
        incomingMessages.add(
            0,
            KoraAlertMessage(
                id = event.reference,
                sender = sender,
                amountText = "+₦$formatted",
                body = "Credit Alert: ₦$formatted.00 received from $sender.",
                time = "Just now",
                unread = true
            )
        )
        while (incomingMessages.size > 50) {
            incomingMessages.removeAt(incomingMessages.size - 1)
        }
        KoraKeyPrefs.saveIncomingAlerts(this, incomingMessages)

        if (rootLayout == null) return
        updateFloatingMessageBadge(KoraKeyTheme.paletteFor(settings.theme))
        when (activePanel) {
            PanelId.MESSAGES -> rebuildAll()
            PanelId.NONE -> {
                autoTeaserPending = true
                showFloatingMessageTeaser()
            }
            else -> Unit
        }
        val words = NumberFormat.getIntegerInstance(Locale("en", "NG")).format(event.amountNaira)
        val who = if (event.sender.isBlank()) "" else " from $sender"
        speaker?.speak("You received $words naira$who")
    }

    private fun isPasswordOrSensitive(inputClass: Int, variation: Int): Boolean {
        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        }
        if (inputClass == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        return false
    }

    private fun rebuildAll() {
        val root = rootLayout ?: return
        applyRootInsets(root)
        val palette = KoraKeyTheme.paletteFor(settings.theme)
        if (activePanel == PanelId.RECEIPT || activePanel == PanelId.TOOLS || activePanel == PanelId.VOICE) {
            root.setBackgroundColor(Color.parseColor("#F4F6F8"))
        } else {
            when (settings.theme) {
                "neon_love" -> setCenterCropBackground(root, com.korakey.vendorassistant.R.drawable.neon_love_bg)
                "pink_glass" -> setCenterCropBackground(root, com.korakey.vendorassistant.R.drawable.pink_glass_bg)
                "bible_lightning" -> setCenterCropBackground(root, com.korakey.vendorassistant.R.drawable.bible_lightning_bg)
                "sparkle_pink" -> setSparklePinkBackground(root)
                else -> root.setBackgroundColor(palette.keyboardBg)
            }
        }
        root.removeAllViews()

        val isOverlayModal = activePanel != PanelId.NONE && activePanel != PanelId.CHAT
        // Voice (compose) & Send Money cover the normal keyboard footprint; Confirm/PIN expand cleanly.
        // Scan/Snap/Manual inside Send Money expand to near-full-screen instead.
        val isKeyboardFootprint =
            (activePanel == PanelId.VOICE && !(voicePayMode && commandStep != "compose") && !commandEditingInline) ||
                (activePanel == PanelId.SEND_MONEY && vendorPanels?.isPayExpanded() != true)

        // 1. Toolbar (only shown in keyboard mode, hidden when a modal is open)
        if (!isOverlayModal) {
            val toolbarScroll = HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                setBackgroundColor(palette.toolbarBg)
            }
            val tRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
            }
            toolbarRow = tRow
            populateToolbar(tRow, palette)
            toolbarScroll.addView(tRow)
            root.addView(toolbarScroll)

            // Divider
            root.addView(makeDivider(palette.border))
        } else {
            toolbarRow = null
        }

        // 2. Suggestion Row (only when in keyboard mode and enabled)
        if (activePanel == PanelId.NONE && settings.showSuggestions) {
            val sRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(36f)
                )
                setPadding(dp(6f), 0, dp(6f), 0)
            }
            suggestionRow = sRow
            populateSuggestions(sRow, palette)
            root.addView(sRow)
            root.addView(makeDivider(palette.border))
        }

        // 3. Body (Keys or Active Panel)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                when {
                    isKeyboardFootprint -> keyboardFrameHeightPx()
                    isOverlayModal -> panelHeightPx()
                    else -> ViewGroup.LayoutParams.WRAP_CONTENT
                }
            )
        }
        bodyContainer = body
        populateBody(body, palette)
        root.addView(body)
        updateFloatingMessageBadge(palette)
    }

    private fun populateToolbar(row: LinearLayout, palette: KoraPalette) {
        data class TbItem(val panel: PanelId, val iconId: String, val label: String, val enabled: Boolean)
        val items = listOf(
            TbItem(PanelId.TOOLS, "tools", "Tools", true),
            TbItem(PanelId.VOICE, "voice", "Voice", !isSensitiveField),
            TbItem(PanelId.SEND_MONEY, "pay", "Payment", true),
            TbItem(PanelId.AIRTIME, "airtime", "Airtime", true),
            TbItem(PanelId.DATA, "airtime", "Data", true),
            TbItem(PanelId.RECEIPT, "receipt", "Receipt", true),
            TbItem(PanelId.CATALOGUE, "catalogue", "Catalogue", true),
            TbItem(PanelId.CHAT, "chat", "Chat", true),
            TbItem(PanelId.AI, "ai", "AI", !isSensitiveField),
            TbItem(PanelId.STOCK, "stock", "Stock", true),
            TbItem(PanelId.DEBT, "debt", "Debt", true),
            TbItem(PanelId.QUICK_REPLIES, "replies", "Replies", true),
            TbItem(PanelId.CLIPBOARD, "clipboard", "Clipboard", !isSensitiveField),
            TbItem(PanelId.EMOJI, "emoji", "Emoji", true),
            TbItem(PanelId.SETTINGS, "settings", "Settings", true)
        )

        for (item in items) {
            val isActive = activePanel == item.panel
            val tint = when {
                isActive -> palette.accent
                item.panel == PanelId.AI -> palette.accent
                else -> palette.textSecondary
            }
            val pill = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                alpha = if (item.enabled) 1f else 0.4f
                setPadding(dp(9f), dp(6f), dp(9f), dp(6f))
                background = KoraKeyTheme.roundedBox(
                    context = this@KoraKeyInputMethodService,
                    bgColor = if (isActive) palette.accentSoft else android.graphics.Color.TRANSPARENT,
                    borderColor = if (isActive) palette.accent else android.graphics.Color.TRANSPARENT,
                    radiusDp = 9f,
                    rippleColor = palette.keyPressedBg
                )
                setOnClickListener {
                    if (!item.enabled) return@setOnClickListener
                    triggerHaptic(this)
                    if (item.panel == PanelId.CHAT) {
                        val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        if (launch != null) startActivity(launch)
                        return@setOnClickListener
                    }
                    if (item.panel == PanelId.AIRTIME) {
                        vendorPanels?.setAirtimeMode("airtime")
                    } else if (item.panel == PanelId.DATA) {
                        vendorPanels?.setAirtimeMode("data")
                    }
                    activePanel = if (activePanel == item.panel) PanelId.NONE else item.panel
                    selectedProduct = null
                    aiGeneratedText = null
                    rebuildAll()
                }
            }
            val iconView = KoraKeyTheme.makeToolbarIcon(this, item.iconId, tint, sizeDp = 15f)
            (iconView.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(5f)
            pill.addView(iconView)
            pill.addView(TextView(this).apply {
                text = item.label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(tint)
            })
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(4f)
            }
            row.addView(pill, lp)
        }
    }

    private fun populateSuggestions(row: LinearLayout, palette: KoraPalette) {
        if (isSensitiveField) {
            if (lastSuggestionSignature == "sensitive" && row.childCount > 0) return
            lastSuggestionSignature = "sensitive"
            row.removeAllViews()
            val privacyLabel = TextView(this).apply {
                text = "Sensitive field • AI & suggestions paused"
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            row.addView(privacyLabel)
            return
        }

        val beforeCursor = currentInputConnection?.getTextBeforeCursor(140, 0)?.toString() ?: ""
        val engine = predictionEngine
        if (engine == null) {
            return
        }
        val pred = engine.predict(beforeCursor, isSensitiveField = isSensitiveField)

        val orig = lastAutocorrectOriginal
        val corr = lastAutocorrectCorrected
        // Rebuild the strip only when its visible contents actually change.
        val signature = buildString {
            append('|').append(orig ?: "").append('>').append(corr ?: "").append('|')
            for (s in pred.suggestions.take(3)) append(s.text).append(';')
            append('|').append(pred.unknownWordToAdd ?: "").append('|')
            append(pred.sentenceCompletion ?: "")
        }
        if (signature == lastSuggestionSignature && row.childCount > 0) return
        lastSuggestionSignature = signature
        row.removeAllViews()

        // Show Undo Autocorrect chip if an autocorrection just occurred
        if (orig != null && corr != null) {
            val undoChip = TextView(this).apply {
                text = "↩ $orig"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(palette.accent)
                setPadding(dp(8f), 0, dp(8f), 0)
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accentSoft, palette.accent, radiusDp = 6f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28f)).apply { marginEnd = dp(4f) }
                setOnClickListener {
                    val ic = currentInputConnection ?: return@setOnClickListener
                    val tail = ic.getTextBeforeCursor(corr.length + 1, 0)?.toString() ?: ""
                    if (tail == "$corr ") {
                        ic.deleteSurroundingText(corr.length + 1, 0)
                        ic.commitText("$orig ", 1)
                        engine.recordCorrectionUndo(orig)
                    }
                    lastAutocorrectOriginal = null
                    lastAutocorrectCorrected = null
                    refreshSuggestionStrip()
                }
            }
            row.addView(undoChip)
        }

        val displayList = pred.suggestions.take(3)
        for (i in displayList.indices) {
            val item = displayList[i]
            val chip = TextView(this).apply {
                text = if (item.isAutocorrect) "✓ ${item.text}" else item.text
                textSize = 12.5f
                typeface = if (item.isAutocorrect || i == 0) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(if (item.isAutocorrect) palette.accent else palette.keyText)
                background = KoraKeyTheme.roundedBox(
                    context = this@KoraKeyInputMethodService,
                    bgColor = if (item.isAutocorrect) palette.accentSoft else android.graphics.Color.TRANSPARENT,
                    radiusDp = 6f,
                    rippleColor = palette.keyPressedBg
                )
                layoutParams = LinearLayout.LayoutParams(0, dp(28f), 1f)
                setOnClickListener {
                    triggerHaptic(this)
                    lastAutocorrectOriginal = null
                    lastAutocorrectCorrected = null
                    insertSuggestion(item.text, beforeCursor)
                    val prevTokens = beforeCursor.trim().split(Regex("\\s+")).dropLast(1)
                    engine.learnConfirmedWord(item.text, prevTokens, beforeCursor, isSensitiveField)
                }
            }
            row.addView(chip)
            if (i < displayList.lastIndex) {
                row.addView(makeVerticalDivider(palette.border))
            }
        }

        // Quick Add unknown word to personal dictionary
        val unknown = pred.unknownWordToAdd
        if (unknown != null && orig == null) {
            row.addView(makeVerticalDivider(palette.border))
            val addChip = TextView(this).apply {
                text = "+ \"$unknown\""
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(palette.accent)
                setPadding(dp(6f), 0, dp(6f), 0)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28f))
                setOnClickListener {
                    engine.addUserWord(unknown)
                    refreshSuggestionStrip()
                }
            }
            row.addView(addChip)
        } else if (pred.sentenceCompletion != null && displayList.size < 3) {
            row.addView(makeVerticalDivider(palette.border))
            val sent = pred.sentenceCompletion
            val sentChip = TextView(this).apply {
                text = sent
                textSize = 11.5f
                maxLines = 1
                gravity = Gravity.CENTER
                setTextColor(palette.accent)
                layoutParams = LinearLayout.LayoutParams(0, dp(28f), 1.3f)
                setOnClickListener {
                    currentInputConnection?.commitText("$sent ", 1)
                    refreshSuggestionStrip()
                }
            }
            row.addView(sentChip)
        }

        row.addView(makeVerticalDivider(palette.border))

        val moreBtn = TextView(this).apply {
            text = "•••"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(palette.textSecondary)
            layoutParams = LinearLayout.LayoutParams(dp(34f), dp(28f))
            setOnClickListener {
                triggerHaptic(this)
                activePanel = PanelId.QUICK_REPLIES
                rebuildAll()
            }
        }
        row.addView(moreBtn)
    }

    private fun scheduleSuggestionRefresh() {
        mainHandler.removeCallbacks(suggestionRunnable)
        mainHandler.postDelayed(suggestionRunnable, 55L)
    }

    private fun refreshSuggestionStrip() {
        if (activePanel == PanelId.NONE && settings.showSuggestions) {
            suggestionRow?.let {
                populateSuggestions(it, KoraKeyTheme.paletteFor(settings.theme))
            }
        }
    }

    private fun populateBody(body: LinearLayout, palette: KoraPalette) {
        when (activePanel) {
            PanelId.NONE, PanelId.CHAT -> renderKeyboardKeys(body, palette)
            PanelId.TOOLS -> vendorPanels?.renderToolsPanel(body, palette, panelHeightPx()) { targetId ->
                if (targetId == "snap_pay") {
                    KoraKeyPrefs.setPendingReturnPanel(this@KoraKeyInputMethodService, "send_money")
                    startActivity(Intent(this@KoraKeyInputMethodService, SnapAndPayActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        putExtra("auto_camera", true)
                    })
                    return@renderToolsPanel
                }
                activePanel = when (targetId) {
                    "ai" -> PanelId.AI
                    "catalogue" -> PanelId.CATALOGUE
                    "stock" -> PanelId.STOCK
                    "debt" -> PanelId.DEBT
                    "receipt" -> PanelId.RECEIPT
                    "send_money" -> PanelId.SEND_MONEY
                    "airtime" -> PanelId.AIRTIME
                    "quick_replies" -> PanelId.QUICK_REPLIES
                    "voice" -> PanelId.VOICE
                    "clipboard" -> PanelId.CLIPBOARD
                    "emoji" -> PanelId.EMOJI
                    "settings" -> PanelId.SETTINGS
                    else -> PanelId.NONE
                }
                if (targetId == "send_money") vendorPanels?.openPayPanel()
                rebuildAll()
            }
            PanelId.AI -> renderAIPanel(body, palette)
            PanelId.CATALOGUE -> renderCataloguePanel(body, palette)
            PanelId.STOCK -> vendorPanels?.renderStockPanel(body, palette, panelHeightPx())
            PanelId.DEBT -> vendorPanels?.renderDebtPanel(body, palette, panelHeightPx())
            PanelId.RECEIPT -> vendorPanels?.renderReceiptPanel(body, palette, panelHeightPx())
            PanelId.SEND_MONEY -> vendorPanels?.renderSendMoneyPanel(body, palette, keyboardFrameHeightPx())
            PanelId.AIRTIME, PanelId.DATA -> vendorPanels?.renderAirtimePanel(body, palette, panelHeightPx())
            PanelId.QUICK_REPLIES -> renderQuickRepliesPanel(body, palette)
            PanelId.CLIPBOARD -> renderClipboardPanel(body, palette)
            PanelId.VOICE -> renderVoicePanel(body, palette)
            PanelId.EMOJI -> renderEmojiPanel(body, palette)
            PanelId.SETTINGS -> renderSettingsPanel(body, palette)
            PanelId.MESSAGES -> renderIncomingMessagesPanel(body, palette)
        }
    }

    private fun keyHeightDp(): Float = when (settings.keyboardHeight) {
        "compact" -> 46f
        "tall" -> 58f
        else -> 52f
    }

    private fun panelHeightPx(): Int {
        val screenH = resources.displayMetrics.heightPixels
        val topReserve = maxOf(statusBarTopInset, dp(32f))
        val bottomReserve = maxOf(navBarBottomInset, dp(48f))
        return maxOf(dp(420f), screenH - topReserve - bottomReserve)
    }

    /** Exact height of the normal keyboard (toolbar + suggestions + key rows). */
    private fun keyboardFrameHeightPx(): Int {
        // Toolbar: paddingVertical 5dp*2 + item (icon 18 + padding 6*2) ≈ 40dp
        var h = dp(40f) + dp(1f) // + divider
        if (settings.showSuggestions) {
            h += dp(36f) + dp(1f)
        }
        // Keys body: paddingTop 6 + paddingBottom 8
        h += dp(6f) + dp(8f)
        val keyH = dp(keyHeightDp())
        if (settings.showNumberRow) {
            h += dp(34f) + dp(6f) // number row + its bottom padding
        }
        // 4 letter rows, each with bottom padding 6dp (makeKeyRowContainer)
        h += 4 * (keyH + dp(6f))
        return h
    }

    private fun renderKeyboardKeys(body: LinearLayout, palette: KoraPalette) {
        letterKeyViews.clear()
        shiftKeyView = null
        body.setPadding(dp(4f), dp(6f), dp(4f), dp(8f))
        val keyH = dp(keyHeightDp())
        val isCyber = settings.theme == "cyber_rgb"
        val isLove = settings.theme == "neon_love"

        if (layoutMode == LayoutMode.LETTERS) {
            if (settings.showNumberRow) {
                addKeyRow(body, listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), dp(34f), palette)
            }
            val r1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
            val r2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
            val r3 = listOf("z", "x", "c", "v", "b", "n", "m")
            val upper = shiftState != ShiftState.OFF

            addKeyRow(body, r1.map { if (upper) it.uppercase() else it }, keyH, palette)
            addKeyRow(body, r2.map { if (upper) it.uppercase() else it }, keyH, palette, horizontalPadDp = 14f)

            // Row 3: Shift + Z..M + Backspace
            val row3 = makeKeyRowContainer()
            val shiftBtn = makeKeyView(
                    label = when (shiftState) {
                        ShiftState.CAPS -> "⇪"
                        ShiftState.ON -> "⬆"
                        ShiftState.OFF -> "⇧"
                    },
                    weight = 1.45f,
                    heightPx = keyH,
                    palette = palette,
                    isModifier = true,
                    isActive = shiftState != ShiftState.OFF,
                    neonColorOverride = when {
                        isCyber -> android.graphics.Color.parseColor("#22FF66")
                        isLove -> android.graphics.Color.parseColor("#38BDF8")
                        else -> null
                    },
                    neonTextColorOverride = if (isCyber) android.graphics.Color.parseColor("#22FF66") else null
                ) {
                    val now = System.currentTimeMillis()
                    shiftState = if (now - lastShiftTapMs < 300) {
                        if (shiftState == ShiftState.CAPS) ShiftState.OFF else ShiftState.CAPS
                    } else {
                        if (shiftState == ShiftState.OFF) ShiftState.ON else ShiftState.OFF
                    }
                    lastShiftTapMs = now
                    rebuildAll()
                }
            shiftKeyView = shiftBtn
            row3.addView(shiftBtn)
            r3.forEachIndexed { idx, ch ->
                val display = if (upper) ch.uppercase() else ch
                val neon = when {
                    isCyber -> KoraKeyTheme.cyberRgbColor(idx + 1, r3.size + 2)
                    isLove -> KoraKeyTheme.neonLoveColor(idx + 1, r3.size + 2)
                    else -> null
                }
                row3.addView(makeCharKeyView(display, keyH, palette, neonColorOverride = neon))
            }
            row3.addView(makeBackspaceKeyView(1.45f, keyH, palette))
            body.addView(row3)

            // Row 4: ?123 , Emoji Space . Enter
            val row4 = makeKeyRowContainer()
            row4.addView(
                makeKeyView(
                    "?123",
                    1.4f,
                    keyH,
                    palette,
                    isModifier = true,
                    neonColorOverride = when {
                        isCyber -> android.graphics.Color.parseColor("#84FF2E")
                        isLove -> android.graphics.Color.parseColor("#A855F7")
                        else -> null
                    },
                    neonTextColorOverride = if (isCyber) android.graphics.Color.parseColor("#84FF2E") else null
                ) {
                    layoutMode = LayoutMode.SYMBOLS
                    rebuildAll()
                }
            )
            row4.addView(
                makeCharKeyView(
                    ",",
                    keyH,
                    palette,
                    weight = 0.9f,
                    isModifier = true,
                    neonColorOverride = when {
                        isCyber -> android.graphics.Color.parseColor("#8B5CF6")
                        isLove -> android.graphics.Color.parseColor("#8B5CF6")
                        else -> null
                    }
                )
            )
            row4.addView(
                makeKeyView(
                    "☺",
                    heightPx = keyH,
                    weight = 1.0f,
                    palette = palette,
                    isModifier = true,
                    neonColorOverride = when {
                        isCyber -> android.graphics.Color.parseColor("#00F5FF")
                        isLove -> android.graphics.Color.parseColor("#60A5FA")
                        else -> null
                    },
                    neonTextColorOverride = if (isCyber) android.graphics.Color.parseColor("#00F5FF") else null
                ) {
                    activePanel = PanelId.EMOJI
                    rebuildAll()
                }
            )
            row4.addView(
                makeKeyView(
                    when {
                        isLove -> "♡  English  ♡"
                        settings.theme == "pink_glass" -> "🌸  English  🌸"
                        settings.theme == "bible_lightning" -> "⚡  English  ⚡"
                        else -> "English"
                    },
                    4.2f,
                    keyH,
                    palette,
                    neonColorOverride = when {
                        isCyber -> android.graphics.Color.parseColor("#00E5FF")
                        isLove -> android.graphics.Color.parseColor("#60A5FA")
                        else -> null
                    }
                ) {
                    commitChar(" ")
                }
            )
            row4.addView(
                makeCharKeyView(
                    ".",
                    keyH,
                    palette,
                    weight = 0.9f,
                    isModifier = true,
                    neonColorOverride = when {
                        isCyber -> android.graphics.Color.parseColor("#FF5E1A")
                        isLove -> android.graphics.Color.parseColor("#C084FC")
                        else -> null
                    }
                )
            )
            row4.addView(makeEnterKeyView(1.55f, keyH, palette))
            body.addView(row4)
        } else {
            val isSec = layoutMode == LayoutMode.SYMBOLS_MORE
            val r1 = if (isSec) listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "Δ")
            else listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            val r2 = if (isSec) listOf("%", "^", "=", "{", "}", "\\", "[", "]", "<", ">")
            else listOf("@", "#", "₦", "$", "€", "£", "¥", "&", "-", "+")
            val r3 = if (isSec) listOf("©", "®", "™", "✓", "(", ")", "/")
            else listOf("*", "\"", "'", ":", ";", "!", "?")

            addKeyRow(body, r1, keyH, palette)
            addKeyRow(body, r2, keyH, palette)

            val row3 = makeKeyRowContainer()
            row3.addView(
                makeKeyView(if (isSec) "?123" else "=\\<", 1.45f, keyH, palette, isModifier = true) {
                    layoutMode = if (isSec) LayoutMode.SYMBOLS else LayoutMode.SYMBOLS_MORE
                    rebuildAll()
                }
            )
            for (ch in r3) {
                row3.addView(makeCharKeyView(ch, keyH, palette))
            }
            row3.addView(makeBackspaceKeyView(1.45f, keyH, palette))
            body.addView(row3)

            val row4 = makeKeyRowContainer()
            row4.addView(
                makeKeyView("ABC", 1.55f, keyH, palette, isModifier = true) {
                    layoutMode = LayoutMode.LETTERS
                    rebuildAll()
                }
            )
            row4.addView(makeCharKeyView(",", keyH, palette, weight = 0.95f, isModifier = true))
            row4.addView(makeCharKeyView("₦", keyH, palette, weight = 1.0f, isModifier = true))
            row4.addView(makeKeyView("Space", 4.0f, keyH, palette) { commitChar(" ") })
            row4.addView(makeCharKeyView(".", keyH, palette, weight = 0.95f, isModifier = true))
            row4.addView(makeEnterKeyView(1.55f, keyH, palette))
            body.addView(row4)
        }
    }

    private fun makeKeyRowContainer(horizontalPadDp: Float = 0f): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val pad = dp(horizontalPadDp)
            setPadding(pad, 0, pad, dp(6f))
        }
    }

    private fun addKeyRow(
        parent: LinearLayout,
        chars: List<String>,
        heightPx: Int,
        palette: KoraPalette,
        horizontalPadDp: Float = 0f
    ) {
        val row = makeKeyRowContainer(horizontalPadDp)
        val isCyber = settings.theme == "cyber_rgb"
        val isLove = settings.theme == "neon_love"
        chars.forEachIndexed { idx, ch ->
            val neon = when {
                isCyber -> KoraKeyTheme.cyberRgbColor(idx, chars.size)
                isLove -> KoraKeyTheme.neonLoveColor(idx, chars.size)
                else -> null
            }
            row.addView(makeCharKeyView(ch, heightPx, palette, neonColorOverride = neon))
        }
        parent.addView(row)
    }

    private fun makeCharKeyView(
        ch: String,
        heightPx: Int,
        palette: KoraPalette,
        weight: Float = 1f,
        isModifier: Boolean = false,
        neonColorOverride: Int? = null
    ): TextView {
        lateinit var tv: TextView
        tv = makeKeyView(
            label = ch,
            weight = weight,
            heightPx = heightPx,
            palette = palette,
            isModifier = isModifier,
            isActive = ch == "₦" && layoutMode != LayoutMode.LETTERS,
            neonColorOverride = neonColorOverride
        ) {
            commitChar(tv.text.toString())
        }
        if (ch.length == 1 && ch[0].isLetter()) {
            letterKeyViews.add(tv to ch.lowercase())
        }
        return tv
    }

    private fun makeKeyView(
        label: String,
        weight: Float,
        heightPx: Int,
        palette: KoraPalette,
        isModifier: Boolean = false,
        isAccent: Boolean = false,
        isActive: Boolean = false,
        neonColorOverride: Int? = null,
        neonTextColorOverride: Int? = null,
        onClick: () -> Unit
    ): TextView {
        val isCyber = settings.theme == "cyber_rgb"
        val isLove = settings.theme == "neon_love"
        val hasNeonGlass = isCyber || isLove
        val cyberNeon = neonColorOverride ?: palette.accent
        val bg = when {
            hasNeonGlass && isAccent -> KoraKeyTheme.withAlpha(cyberNeon, if (isLove) 130 else 62)
            hasNeonGlass && isActive -> KoraKeyTheme.withAlpha(cyberNeon, if (isLove) 95 else 52)
            hasNeonGlass -> palette.keyBg
            isAccent -> palette.accent
            isActive -> palette.accentSoft
            isModifier -> palette.keyModifierBg
            else -> palette.keyBg
        }
        val borderColor = when {
            hasNeonGlass && (settings.showKeyBorders || isActive || isAccent) ->
                KoraKeyTheme.withAlpha(cyberNeon, if (isModifier || isAccent) 235 else 190)
            isActive -> palette.accent
            settings.showKeyBorders -> palette.keyBorder
            else -> android.graphics.Color.TRANSPARENT
        }
        val textColor = when {
            hasNeonGlass && neonTextColorOverride != null -> neonTextColorOverride
            isCyber && isActive -> cyberNeon
            hasNeonGlass -> android.graphics.Color.WHITE
            isAccent -> palette.accentText
            isActive -> palette.accent
            else -> palette.keyText
        }

        val keyTypeface = if (isModifier || isAccent) {
            Typeface.DEFAULT_BOLD
        } else {
            when (settings.keyboardFont) {
                "rounded" -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
                "serif" -> Typeface.SERIF
                "mono" -> Typeface.MONOSPACE
                "condensed" -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
                "italic" -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                else -> if (isLove) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
        }

        return TextView(this).apply {
            text = label
            textSize = if (isModifier || label.length > 2) 13.5f else 21f
            typeface = keyTypeface
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = false
            setTextColor(textColor)
            background = KoraKeyTheme.roundedBox(
                context = this@KoraKeyInputMethodService,
                bgColor = bg,
                borderColor = borderColor,
                borderWidthDp = if (hasNeonGlass && (isModifier || isAccent)) 1.5f else 1.2f,
                radiusDp = 6f,
                rippleColor = if (hasNeonGlass) KoraKeyTheme.withAlpha(cyberNeon, 110) else palette.keyPressedBg
            )
            layoutParams = LinearLayout.LayoutParams(0, heightPx, weight).apply {
                marginStart = dp(1f)
                marginEnd = dp(1f)
            }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        // Text first — visuals and haptics never delay the commit.
                        onClick()
                        v.isPressed = true
                        triggerHaptic(this)
                        particleOverlay?.burstAtKey(v, resolvedEffectStyle())
                        if (!isModifier && !isAccent && text.isNotBlank() && text.length <= 2) {
                            showKeyPreview(v, text.toString(), palette)
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.isPressed = false
                        dismissKeyPreviewDelayed()
                        true
                    }
                    else -> false
                }
            }
        }
    }

    private fun showKeyPreview(anchor: View, label: String, palette: KoraPalette) {
        mainHandler.removeCallbacks(hidePreviewRunnable)
        val pw = dp(52f)
        val ph = dp(62f)
        val tv = keyPreviewText ?: TextView(this).apply {
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            elevation = dp(10f).toFloat()
        }.also { keyPreviewText = it }

        tv.text = label
        tv.setTextColor(palette.keyText)
        tv.background = KoraKeyTheme.roundedBox(
            context = this,
            bgColor = palette.keyPressedBg,
            borderColor = palette.accent,
            borderWidthDp = 1.5f,
            radiusDp = 12f
        )

        val popup = keyPreviewPopup ?: android.widget.PopupWindow(tv, pw, ph, false).apply {
            isTouchable = false
            isClippingEnabled = false
        }.also { keyPreviewPopup = it }

        val xOff = (anchor.width - pw) / 2
        val yOff = -(anchor.height + ph + dp(4f))
        if (popup.isShowing) {
            popup.update(anchor, xOff, yOff, pw, ph)
        } else {
            try {
                popup.showAsDropDown(anchor, xOff, yOff)
            } catch (_: Exception) {
            }
        }
    }

    private fun dismissKeyPreviewDelayed() {
        mainHandler.removeCallbacks(hidePreviewRunnable)
        mainHandler.postDelayed(hidePreviewRunnable, 75L)
    }

    private fun makeBackspaceKeyView(weight: Float, heightPx: Int, palette: KoraPalette): TextView {
        val isCyber = settings.theme == "cyber_rgb"
        val pink = android.graphics.Color.parseColor("#FF2E93")
        val view = makeKeyView(
            "⌫",
            weight,
            heightPx,
            palette,
            isModifier = true,
            neonColorOverride = if (isCyber) pink else null,
            neonTextColorOverride = if (isCyber) pink else null
        ) {
            performBackspace()
        }
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    triggerHaptic(v)
                    performBackspace()
                    startRepeatDelete()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    stopRepeatDelete()
                    true
                }
                else -> false
            }
        }
        return view
    }

    private fun makeEnterKeyView(weight: Float, heightPx: Int, palette: KoraPalette): TextView {
        val label = when (currentImeOptions) {
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> "↵"
        }
        val isCyber = settings.theme == "cyber_rgb"
        val enterPinkPurple = android.graphics.Color.parseColor("#D946EF")
        return makeKeyView(
            label,
            weight,
            heightPx,
            palette,
            isAccent = true,
            neonColorOverride = if (isCyber) enterPinkPurple else null,
            neonTextColorOverride = if (isCyber) enterPinkPurple else null
        ) {
            performEnter()
        }
    }

    private fun commitChar(ch: String) {
        if (ch != " ") lastWordActivityAtMs = SystemClock.uptimeMillis()
        val inlineEt = activeInlineEditText
        if ((activePanel == PanelId.VOICE || activePanel == PanelId.SEND_MONEY || activePanel == PanelId.CATALOGUE || activePanel == PanelId.DEBT) && inlineEt != null) {
            val start = inlineEt.selectionStart.coerceAtLeast(0)
            val end = inlineEt.selectionEnd.coerceAtLeast(0)
            val lo = minOf(start, end)
            val hi = maxOf(start, end)
            inlineEt.text.replace(lo, hi, ch)
            if (shiftState == ShiftState.ON && ch.length == 1 && ch[0].isLetter()) {
                shiftState = ShiftState.OFF
                rebuildAll()
            }
            return
        }
        val ic = currentInputConnection ?: return
        var spaceHandled = false
        if (ch == " " && !isSensitiveField) {
            val before = ic.getTextBeforeCursor(140, 0)?.toString() ?: ""
            val tokens = before.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (before.isNotEmpty() && !before.last().isWhitespace() && tokens.isNotEmpty()) {
                val lastWord = tokens.last()
                val prevTokens = tokens.dropLast(1)
                val normLast = lastWord.lowercase(Locale.US)
                // Respect deliberate input: keep the word as typed when the user
                // paused before space, or when this exact word was already
                // corrected once this session (retype = user's choice).
                val pausedTooLong = SystemClock.uptimeMillis() - lastWordActivityAtMs >= pauseBeforeSpaceMs
                val keptBefore = sessionAutoCorrectedTypos.contains(normLast)
                // Gboard-style: replace a confident misspelling on space, with undo chip.
                // Known or gated words skip predict() entirely so space stays instant.
                val pred = if (settings.showSuggestions && !pausedTooLong && !keptBefore &&
                    lastWord.length >= 3 &&
                    lastWord.all { it.isLetter() || it == '\'' || it == '-' } &&
                    predictionEngine?.isKnownWord(lastWord) != true
                ) {
                    predictionEngine?.predict(before, isSensitiveField = false, sentenceCompletionEnabled = false)
                } else null
                val ac = pred?.autocorrect
                if (ac != null && ac.score >= 54.0 && !ac.text.equals(lastWord, ignoreCase = true)) {
                    ic.deleteSurroundingText(lastWord.length, 0)
                    ic.commitText(ac.text + " ", 1)
                    lastAutocorrectOriginal = lastWord
                    lastAutocorrectCorrected = ac.text
                    sessionAutoCorrectedTypos.add(normLast)
                    predictionEngine?.learnConfirmedWord(ac.text, prevTokens, before, false)
                    spaceHandled = true
                } else {
                    // Never force a word on the user — always keep what they typed and learn it
                    lastAutocorrectOriginal = null
                    lastAutocorrectCorrected = null
                    predictionEngine?.learnConfirmedWord(lastWord, prevTokens, before, false)
                }
            } else {
                lastAutocorrectOriginal = null
                lastAutocorrectCorrected = null
            }
        } else {
            lastAutocorrectOriginal = null
            lastAutocorrectCorrected = null
        }

        if (!spaceHandled) ic.commitText(ch, 1)
        if (shiftState == ShiftState.ON && ch.length == 1 && ch[0].isLetter()) {
            shiftState = ShiftState.OFF
            if (letterKeyViews.isNotEmpty()) {
                for ((tv, lowerCh) in letterKeyViews) {
                    tv.text = lowerCh
                }
                shiftKeyView?.text = "⇧"
            } else {
                rebuildAll()
            }
        }
        scheduleSuggestionRefresh()
    }

    private fun performBackspace() {
        lastWordActivityAtMs = SystemClock.uptimeMillis()
        val inlineEt = activeInlineEditText
        if ((activePanel == PanelId.VOICE || activePanel == PanelId.SEND_MONEY || activePanel == PanelId.CATALOGUE || activePanel == PanelId.DEBT) && inlineEt != null) {
            val start = inlineEt.selectionStart.coerceAtLeast(0)
            val end = inlineEt.selectionEnd.coerceAtLeast(0)
            if (start != end) {
                inlineEt.text.delete(minOf(start, end), maxOf(start, end))
            } else if (start > 0) {
                inlineEt.text.delete(start - 1, start)
            }
            return
        }
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            val before = ic.getTextBeforeCursor(2, 0)
            if (!before.isNullOrEmpty()) {
                // Handle surrogate pairs (emojis) cleanly
                val deleteLen = if (before.length >= 2 && Character.isSurrogatePair(before[before.length - 2], before[before.length - 1])) 2 else 1
                ic.deleteSurroundingText(deleteLen, 0)
            } else {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }
        // Debounced instead of synchronous so held-backspace stays smooth.
        scheduleSuggestionRefresh()
    }

    private fun performEnter() {
        val inlineEt = activeInlineEditText
        if ((activePanel == PanelId.VOICE || activePanel == PanelId.SEND_MONEY || activePanel == PanelId.CATALOGUE || activePanel == PanelId.DEBT) && inlineEt != null) {
            val start = inlineEt.selectionStart.coerceAtLeast(0)
            inlineEt.text.insert(start, "\n")
            return
        }
        val ic = currentInputConnection ?: return
        if (!isMultiline && currentImeOptions != EditorInfo.IME_ACTION_NONE &&
            currentImeOptions != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(currentImeOptions)
        } else {
            ic.commitText("\n", 1)
        }
    }

    private fun insertTextAndReturn(text: String) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(1, 0)?.toString() ?: ""
        val needsSpace = before.isNotEmpty() && !before.endsWith(" ") && !before.endsWith("\n")
        ic.commitText((if (needsSpace) " " else "") + text, 1)
        activePanel = PanelId.NONE
        selectedProduct = null
        rebuildAll()
        rootLayout?.let { ViewCompat.requestApplyInsets(it) }
        showFloatingMessageTeaser()
    }

    private fun insertSuggestion(suggestion: String, beforeCursor: String) {
        val ic = currentInputConnection ?: return
        val match = Regex("([a-zA-Z0-9]+)$").find(beforeCursor)
        if (match != null && !beforeCursor.endsWith(" ")) {
            ic.deleteSurroundingText(match.value.length, 0)
        }
        ic.commitText("$suggestion ", 1)
        refreshSuggestionStrip()
    }

    private fun computeSuggestions(before: String): List<String> {
        val lower = before.trim().lowercase(Locale.getDefault())
        val lastWord = Regex("([a-z0-9]+)$").find(lower)?.value
        if (lastWord != null && lastWord.length >= 2) {
            val pool = settings.personalDictionary + listOf(
                "available", "confirmed", "delivery", "discount", "dispatch",
                "location", "Nigeria", "payment", "please", "receipt", "thank you"
            )
            val matches = pool.filter {
                it.lowercase(Locale.getDefault()).startsWith(lastWord) &&
                    it.lowercase(Locale.getDefault()) != lastWord
            }.take(3)
            if (matches.isNotEmpty()) {
                val padded = matches.toMutableList()
                val defaults = listOf("Thank you", "Available in stock", "Send your location")
                while (padded.size < 3) padded.add(defaults[padded.size])
                return padded
            }
        }
        return when {
            lower.contains("price") || lower.contains("how much") ->
                listOf("₦35,000", "Delivery is ₦2,500", "Send your address")
            lower.contains("pay") || lower.contains("transfer") ->
                listOf("Payment confirmed ✅", "Thank you!", "Sending receipt now")
            lower.contains("deliver") || lower.contains("lagos") ->
                listOf("2–3 business days", "Same-day Lagos delivery", "Track your order")
            else -> listOf("Thank you", "Available in stock", "Send your location")
        }
    }

    private fun startRepeatDelete() {
        stopRepeatDelete()
        val runnable = object : Runnable {
            override fun run() {
                performBackspace()
                mainHandler.postDelayed(this, 45L)
            }
        }
        repeatDeleteRunnable = runnable
        mainHandler.postDelayed(runnable, 240L)
    }

    private fun stopRepeatDelete() {
        repeatDeleteRunnable?.let { mainHandler.removeCallbacks(it) }
        repeatDeleteRunnable = null
    }

    private fun triggerHaptic(view: View) {
        if (!settings.vibration) return
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    // ---------------- PANELS ----------------

    private fun makePanelHeader(title: String, palette: KoraPalette, onBack: () -> Unit): LinearLayout {
        return KoraKeyTheme.makeModalHeader(
            context = this,
            title = title,
            palette = palette,
            onKeysClick = {
                triggerHaptic(rootLayout ?: return@makeModalHeader)
                activePanel = PanelId.NONE
                rebuildAll()
            },
            onToolsClick = {
                triggerHaptic(rootLayout ?: return@makeModalHeader)
                activePanel = PanelId.TOOLS
                rebuildAll()
            },
            onCloseClick = {
                triggerHaptic(rootLayout ?: return@makeModalHeader)
                onBack()
            }
        )
    }

    private fun renderAIPanel(body: LinearLayout, palette: KoraPalette) {
        body.addView(makePanelHeader("AI Writing Assistant (Mock)", palette) {
            activePanel = PanelId.NONE
            rebuildAll()
        })
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelHeightPx() - dp(40f))
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
        }

        val ic = currentInputConnection
        val selected = ic?.getSelectedText(0)?.toString()?.trim()
        val before = ic?.getTextBeforeCursor(160, 0)?.toString()?.trim()
        val sourceText = if (!selected.isNullOrEmpty()) selected else (before ?: "")

        if (aiGeneratedText != null) {
            val resultCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.accent, radiusDp = 10f)
            }
            resultCard.addView(TextView(this).apply {
                text = aiGeneratedText
                textSize = 13.5f
                setTextColor(palette.keyText)
            })
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(10f), 0, 0)
            }
            btnRow.addView(TextView(this).apply {
                text = "Insert Result"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.accentText)
                setPadding(0, dp(9f), 0, dp(9f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accent, radiusDp = 8f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) }
                setOnClickListener {
                    val out = aiGeneratedText ?: return@setOnClickListener
                    if (!selected.isNullOrEmpty()) {
                        ic?.commitText(out, 1)
                        activePanel = PanelId.NONE
                        aiGeneratedText = null
                        rebuildAll()
                    } else {
                        insertTextAndReturn(out)
                    }
                }
            })
            btnRow.addView(TextView(this).apply {
                text = "Dismiss"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.keyText)
                setPadding(0, dp(9f), 0, dp(9f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.keyModifierBg, radiusDp = 8f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    aiGeneratedText = null
                    rebuildAll()
                }
            })
            resultCard.addView(btnRow)
            content.addView(resultCard)
        } else {
            val actions = listOf(
                "improve" to "Improve writing",
                "grammar" to "Correct grammar",
                "professional" to "Rewrite professionally",
                "shorter" to "Make it shorter",
                "friendlier" to "Make it friendlier",
                "persuasive" to "Make it persuasive",
                "translate" to "Translate (Pidgin)",
                "reply" to "Generate a reply"
            )
            for (pair in actions.chunked(2)) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(7f))
                }
                for ((id, label) in pair) {
                    val card = TextView(this).apply {
                        text = label
                        textSize = 12.5f
                        typeface = Typeface.DEFAULT_BOLD
                        setTextColor(palette.keyText)
                        setPadding(dp(10f), dp(11f), dp(10f), dp(11f))
                        background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.border, radiusDp = 9f)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = dp(6f)
                        }
                        setOnClickListener {
                            aiGeneratedText = runLocalMockAI(id, sourceText)
                            rebuildAll()
                        }
                    }
                    row.addView(card)
                }
                content.addView(row)
            }
        }

        scroll.addView(content)
        body.addView(scroll)
    }

    private fun runLocalMockAI(action: String, input: String): String {
        val base = if (input.isNotBlank()) input else "This item is available in stock. Let me know if you want to order."
        return when (action) {
            "improve" -> "$base Please let us know if you need delivery details."
            "grammar" -> base.replaceFirstChar { it.uppercase() }.let { if (it.endsWith(".")) it else "$it." }
            "professional" -> "Good day. $base Kindly share your delivery address so we can process your order promptly."
            "shorter" -> base.split(Regex("\\s+")).take(10).joinToString(" ")
            "friendlier" -> "Hi there! 😊 $base Happy to help anytime! 🙏"
            "persuasive" -> "Great choice! ✨ $base Limited pieces left — order now for fast dispatch! 🚚"
            "translate" -> "$base\n[Pidgin]: Dis item dey ground well-well. Make we package am send give you today?"
            else -> "Thank you for reaching out! Yes, this item is available. Kindly share your location so we can confirm delivery."
        }
    }

    private fun renderCatalogueProductForm(body: LinearLayout, palette: KoraPalette) {
        val isEdit = catalogueFormMode == "edit" && selectedProduct != null
        val editing = if (isEdit) selectedProduct else null
        body.addView(makePanelHeader(if (isEdit) "Edit Product" else "Add New Product", palette) {
            catalogueFormMode = null
            activeInlineEditText = null
            rebuildAll()
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        }

        fun makeField(key: String, label: String, value: String, hintText: String, onUpdate: (String) -> Unit): android.widget.EditText {
            col.addView(TextView(this).apply {
                text = label
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.textSecondary)
                setPadding(0, dp(4f), 0, dp(3f))
            })
            val focused = catalogueFormActiveField == key
            val et = android.widget.EditText(this).apply {
                setText(value)
                setSelection(value.length)
                hint = hintText
                textSize = 13f
                setTextColor(palette.keyText)
                setHintTextColor(palette.textMuted)
                setPadding(dp(10f), dp(7f), dp(10f), dp(7f))
                background = KoraKeyTheme.roundedBox(
                    this@KoraKeyInputMethodService,
                    palette.cardBg,
                    if (focused) palette.accent else palette.border,
                    borderWidthDp = if (focused) 1.5f else 1f,
                    radiusDp = 8f
                )
                setOnClickListener {
                    catalogueFormActiveField = key
                    catalogueFormShowKeys = true
                    activeInlineEditText = this
                    rebuildAll()
                }
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: android.text.Editable?) {
                        onUpdate(s?.toString().orEmpty())
                    }
                })
            }
            if (focused) {
                activeInlineEditText = et
            }
            col.addView(et)
            return et
        }

        makeField("name", "Product Name", catalogueFormName, "e.g. Classic Leather Bag") { catalogueFormName = it }
        makeField("price", "Price (NGN)", catalogueFormPrice, "e.g. 25000") { catalogueFormPrice = it }
        makeField("desc", "Description", catalogueFormDesc, "Details, sizes, colors...") { catalogueFormDesc = it }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10f), 0, dp(4f))
        }
        btnRow.addView(TextView(this).apply {
            text = "Cancel"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.border, radiusDp = 8f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) }
            setOnClickListener {
                catalogueFormMode = null
                activeInlineEditText = null
                rebuildAll()
            }
        })
        btnRow.addView(TextView(this).apply {
            text = if (isEdit) "Save Changes" else "Save Product"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.parseColor("#16A34A"), radiusDp = 8f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f)
            setOnClickListener {
                val pName = catalogueFormName.trim().ifEmpty { "New Product" }
                val pPrice = catalogueFormPrice.replace(",", "").trim().toIntOrNull() ?: 0
                val pDesc = catalogueFormDesc.trim().ifEmpty { "$pName available for immediate order." }
                val list = KoraKeyPrefs.getProducts(this@KoraKeyInputMethodService).toMutableList()
                if (editing != null) {
                    val idx = list.indexOfFirst { it.id == editing.id }
                    val updated = editing.copy(name = pName, priceNaira = pPrice, description = pDesc)
                    if (idx >= 0) list[idx] = updated
                    selectedProduct = updated
                } else {
                    val created = KoraProduct(
                        id = "prod-${System.currentTimeMillis()}",
                        name = pName,
                        priceNaira = pPrice,
                        category = "General",
                        availability = "In Stock",
                        description = pDesc
                    )
                    list.add(0, created)
                    selectedProduct = null
                }
                KoraKeyPrefs.saveProducts(this@KoraKeyInputMethodService, list)
                catalogueFormMode = null
                activeInlineEditText = null
                rebuildAll()
            }
        })
        col.addView(btnRow)
        scroll.addView(col)
        body.addView(scroll)

        if (catalogueFormShowKeys) {
            val inlineKeys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            renderKeyboardKeys(inlineKeys, palette)
            body.addView(inlineKeys)
        }
    }

    private fun renderCataloguePanel(body: LinearLayout, palette: KoraPalette) {
        if (catalogueFormMode != null) {
            renderCatalogueProductForm(body, palette)
            return
        }
        val prod = selectedProduct
        if (prod != null) {
            body.addView(makePanelHeader(prod.name, palette) {
                selectedProduct = null
                rebuildAll()
            })
            val naira = "₦${NumberFormat.getNumberInstance(Locale.US).format(prod.priceNaira)}"
            val brandName = KoraKeyPrefs.getReceiptBrand(this).businessName.ifBlank { "KoraGlow Store" }
            val scroll = ScrollView(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12f), dp(10f), dp(12f), dp(14f))
            }

            // Realistic Product Hero Card
            val heroCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12f), dp(12f), dp(12f), dp(14f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.border, radiusDp = 14f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
            }
            val photoPath = prod.imageUri.removePrefix("file://")
            if (prod.imageUri.startsWith("file://") && File(photoPath).exists()) {
                heroCard.addView(android.widget.ImageView(this).apply {
                    scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                    background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.keyModifierBg, palette.border, radiusDp = 12f)
                    clipToOutline = true
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(165f)).apply { bottomMargin = dp(12f) }
                    setImageBitmap(android.graphics.BitmapFactory.decodeFile(photoPath))
                })
            } else {
                heroCard.addView(TextView(this).apply {
                    text = when (prod.category) {
                        "Bags" -> "👜"
                        "Accessories" -> "🕶️"
                        "Footwear" -> "👟"
                        "Electronics" -> "🎧"
                        "Fabrics" -> "🧵"
                        else -> "🛍️"
                    }
                    textSize = 52f
                    gravity = Gravity.CENTER
                    background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accentSoft, palette.border, radiusDp = 12f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(136f)).apply { bottomMargin = dp(12f) }
                })
            }

            val availColor = when (prod.availability) {
                "Out of Stock" -> Color.parseColor("#EF4444")
                "Low Stock" -> Color.parseColor("#F59E0B")
                else -> Color.parseColor("#16A34A")
            }
            val metaRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(6f))
            }
            metaRow.addView(TextView(this).apply {
                text = brandName
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.textSecondary)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            metaRow.addView(TextView(this).apply {
                text = "${prod.category.uppercase()} • ${prod.availability.uppercase()}"
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(availColor)
                setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.argb(28, Color.red(availColor), Color.green(availColor), Color.blue(availColor)), radiusDp = 8f)
            })
            heroCard.addView(metaRow)

            heroCard.addView(TextView(this).apply {
                text = prod.name
                textSize = 18f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.keyText)
            })
            heroCard.addView(TextView(this).apply {
                text = naira
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.accent)
                setPadding(0, dp(3f), 0, dp(8f))
            })
            heroCard.addView(TextView(this).apply {
                text = prod.description.ifBlank { "Quality ${prod.category.lowercase()} item ready for immediate dispatch." }
                textSize = 12.5f
                setTextColor(palette.textSecondary)
                setLineSpacing(dp(2f).toFloat(), 1f)
                setPadding(0, 0, 0, dp(10f))
            })
            heroCard.addView(TextView(this).apply {
                text = "🚚 Same-day dispatch in city • Nationwide delivery available"
                textSize = 11f
                setTextColor(palette.textMuted)
                setPadding(dp(9f), dp(7f), dp(9f), dp(7f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.keyBg, palette.border, radiusDp = 8f)
            })
            col.addView(heroCard)

            // Edit / Photo / Delete Actions
            val manageRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(8f))
            }
            manageRow.addView(TextView(this).apply {
                text = "✎ Edit"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(6f), dp(9f), dp(6f), dp(9f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.parseColor("#2563EB"), radiusDp = 8f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5f) }
                setOnClickListener {
                    catalogueFormMode = "edit"
                    catalogueFormName = prod.name
                    catalogueFormPrice = prod.priceNaira.toString()
                    catalogueFormDesc = prod.description
                    catalogueFormActiveField = "name"
                    catalogueFormShowKeys = true
                    rebuildAll()
                }
            })
            manageRow.addView(TextView(this).apply {
                text = "📷 Photo"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(6f), dp(9f), dp(6f), dp(9f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.parseColor("#0EA5E9"), radiusDp = 8f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5f) }
                setOnClickListener {
                    KoraKeyPrefs.setPendingReturnPanel(this@KoraKeyInputMethodService, "catalogue")
                    KoraKeyPrefs.setPendingSelectedProductId(this@KoraKeyInputMethodService, prod.id)
                    val i = Intent(this@KoraKeyInputMethodService, ReceiptLogoPickerActivity::class.java).apply {
                        putExtra("target", "product")
                        putExtra("productId", prod.id)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(i)
                }
            })
            manageRow.addView(TextView(this).apply {
                text = "🗑 Delete"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.danger)
                setPadding(dp(8f), dp(9f), dp(8f), dp(9f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.danger, borderWidthDp = 1f, radiusDp = 8f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val remaining = KoraKeyPrefs.getProducts(this@KoraKeyInputMethodService).filter { it.id != prod.id }
                    KoraKeyPrefs.saveProducts(this@KoraKeyInputMethodService, remaining)
                    selectedCatalogueIds.remove(prod.id)
                    selectedProduct = null
                    rebuildAll()
                }
            })
            col.addView(manageRow)

            // Quick Insert Text Grid
            val btns = listOf(
                "Insert Details" to "${prod.name} — $naira\n${prod.description}",
                "Insert Price ($naira)" to naira,
                "Insert Name" to prod.name,
                "Insert Caption" to "🛍️ *${prod.name}*\n💰 Price: $naira\n📦 Status: ${prod.availability}\n📝 ${prod.description}"
            )
            for (pair in btns.chunked(2)) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(6f))
                }
                for ((label, payload) in pair) {
                    row.addView(TextView(this).apply {
                        text = label
                        textSize = 12f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        setTextColor(palette.keyText)
                        setPadding(dp(8f), dp(10f), dp(8f), dp(10f))
                        background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.border, radiusDp = 9f)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) }
                        setOnClickListener { insertTextAndReturn(payload) }
                    })
                }
                col.addView(row)
            }

            scroll.addView(col)
            body.addView(scroll)

            // Sticky Share Image & Pricing Bar
            val stickyBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(palette.toolbarBg)
                setPadding(dp(12f), dp(8f), dp(12f), dp(10f))
            }
            stickyBar.addView(TextView(this).apply {
                text = "Share Image & Price"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.parseColor("#25D366"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setOnClickListener { shareMultipleProductsToWhatsApp(listOf(prod)) }
            })
            body.addView(stickyBar)
            return
        }

        body.addView(makePanelHeader("Products Catalogue", palette) {
            catalogueSelectMode = false
            catalogueSearchFocused = false
            activeInlineEditText = null
            selectedCatalogueIds.clear()
            activePanel = PanelId.NONE
            rebuildAll()
        })
        val allProducts = KoraKeyPrefs.getProducts(this)
        val q = catalogueSearchQuery.trim().lowercase(Locale.US)
        val products = if (q.isEmpty()) allProducts else allProducts.filter {
            it.name.lowercase(Locale.US).contains(q) || it.description.lowercase(Locale.US).contains(q)
        }

        // Search Bar
        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(6f), dp(10f), dp(2f))
        }
        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(4f), dp(8f), dp(4f))
            background = KoraKeyTheme.roundedBox(
                this@KoraKeyInputMethodService,
                palette.cardBg,
                if (catalogueSearchFocused) palette.accent else palette.border,
                borderWidthDp = if (catalogueSearchFocused) 1.5f else 1f,
                radiusDp = 10f
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        searchBox.addView(KoraKeyTheme.makeToolbarIcon(this, "search", palette.textMuted, sizeDp = 15f).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(7f)
        })
        val searchEt = android.widget.EditText(this).apply {
            setText(catalogueSearchQuery)
            setSelection(catalogueSearchQuery.length)
            hint = "Search products..."
            textSize = 12.5f
            background = null
            setTextColor(palette.keyText)
            setHintTextColor(palette.textMuted)
            setPadding(0, dp(4f), 0, dp(4f))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                catalogueSearchFocused = true
                activeInlineEditText = this
                rebuildAll()
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    val next = s?.toString().orEmpty()
                    if (next != catalogueSearchQuery) {
                        catalogueSearchQuery = next
                        rebuildAll()
                    }
                }
            })
        }
        if (catalogueSearchFocused) {
            activeInlineEditText = searchEt
        }
        searchBox.addView(searchEt)
        if (catalogueSearchQuery.isNotEmpty() || catalogueSearchFocused) {
            searchBox.addView(TextView(this).apply {
                text = if (catalogueSearchFocused && catalogueSearchQuery.isEmpty()) "Done" else "✕"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.textSecondary)
                setPadding(dp(8f), dp(4f), dp(4f), dp(4f))
                setOnClickListener {
                    if (catalogueSearchQuery.isNotEmpty()) {
                        catalogueSearchQuery = ""
                    } else {
                        catalogueSearchFocused = false
                        activeInlineEditText = null
                    }
                    rebuildAll()
                }
            })
        }
        searchRow.addView(searchBox)
        body.addView(searchRow)

        val actionBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
        }
        actionBar.addView(TextView(this).apply {
            text = "+ Add Product"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accent, radiusDp = 14f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) }
            setOnClickListener {
                catalogueSearchFocused = false
                activeInlineEditText = null
                catalogueFormMode = "add"
                catalogueFormName = ""
                catalogueFormPrice = ""
                catalogueFormDesc = ""
                catalogueFormActiveField = "name"
                catalogueFormShowKeys = true
                rebuildAll()
            }
        })
        actionBar.addView(TextView(this).apply {
            text = if (catalogueSelectMode) "Done" else "Select"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (catalogueSelectMode) Color.WHITE else palette.keyText)
            setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            background = KoraKeyTheme.roundedBox(
                this@KoraKeyInputMethodService,
                if (catalogueSelectMode) Color.parseColor("#2563EB") else palette.cardBg,
                palette.border,
                radiusDp = 14f
            )
            setOnClickListener {
                catalogueSelectMode = !catalogueSelectMode
                if (!catalogueSelectMode) selectedCatalogueIds.clear()
                rebuildAll()
            }
        })
        actionBar.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })
        actionBar.addView(TextView(this).apply {
            text = "${products.size} item(s)"
            textSize = 11f
            setTextColor(palette.textMuted)
        })
        body.addView(actionBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val listCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2f), 0, dp(10f))
        }
        if (products.isEmpty()) {
            listCol.addView(TextView(this).apply {
                text = "No products in this category. Tap + Add to create one."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
                setPadding(dp(12f), dp(32f), dp(12f), dp(16f))
            })
        } else {
            for (pair in products.chunked(2)) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, dp(4f))
                }
                pair.forEachIndexed { idx, item ->
                    val ngn = "NGN${NumberFormat.getNumberInstance(Locale.US).format(item.priceNaira)}"
                    val isSelected = selectedCatalogueIds.contains(item.id)
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundColor(palette.cardBg)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            marginEnd = if (idx == 0) dp(3f) else 0
                        }
                        setOnClickListener {
                            if (catalogueSelectMode) {
                                if (isSelected) selectedCatalogueIds.remove(item.id) else selectedCatalogueIds.add(item.id)
                                rebuildAll()
                            } else {
                                selectedProduct = item
                                rebuildAll()
                            }
                        }
                        setOnLongClickListener {
                            catalogueSelectMode = true
                            selectedCatalogueIds.add(item.id)
                            rebuildAll()
                            true
                        }
                    }

                    // Full-bleed Marketplace-style square/tall image + optional multi-select badge
                    val imgHost = android.widget.FrameLayout(this).apply {
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(148f))
                    }
                    val itemPhoto = item.imageUri.removePrefix("file://")
                    if (item.imageUri.startsWith("file://") && File(itemPhoto).exists()) {
                        imgHost.addView(android.widget.ImageView(this).apply {
                            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                            setBackgroundColor(palette.keyModifierBg)
                            layoutParams = android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            setImageBitmap(android.graphics.BitmapFactory.decodeFile(itemPhoto))
                        })
                    } else {
                        imgHost.addView(TextView(this).apply {
                            text = when (item.category) {
                                "Bags" -> "👜"
                                "Accessories" -> "🕶️"
                                "Footwear" -> "👟"
                                "Electronics" -> "🎧"
                                "Fabrics" -> "🧵"
                                else -> "🛍️"
                            }
                            textSize = 42f
                            gravity = Gravity.CENTER
                            setBackgroundColor(palette.accentSoft)
                            layoutParams = android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        })
                    }
                    if (isSelected) {
                        imgHost.addView(View(this).apply {
                            background = KoraKeyTheme.roundedBox(
                                this@KoraKeyInputMethodService,
                                Color.TRANSPARENT,
                                palette.accent,
                                borderWidthDp = 3f,
                                radiusDp = 0f
                            )
                            layoutParams = android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        })
                    }
                    if (catalogueSelectMode) {
                        imgHost.addView(TextView(this).apply {
                            text = if (isSelected) "✓" else ""
                            textSize = 11f
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            setTextColor(Color.WHITE)
                            background = KoraKeyTheme.roundedBox(
                                this@KoraKeyInputMethodService,
                                if (isSelected) palette.accent else Color.argb(145, 15, 23, 42),
                                Color.WHITE,
                                borderWidthDp = 1.5f,
                                radiusDp = 12f
                            )
                            layoutParams = android.widget.FrameLayout.LayoutParams(dp(24f), dp(24f), Gravity.TOP or Gravity.END).apply {
                                topMargin = dp(8f)
                                marginEnd = dp(8f)
                            }
                        })
                    }
                    card.addView(imgHost)

                    // Single clean Marketplace caption line: NGN120,000 · Product Name...
                    card.addView(TextView(this).apply {
                        text = "$ngn · ${item.name}"
                        textSize = 13f
                        typeface = Typeface.DEFAULT_BOLD
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        setTextColor(palette.keyText)
                        setPadding(dp(7f), dp(6f), dp(7f), dp(9f))
                    })
                    row.addView(card)
                }
                if (pair.size == 1) {
                    row.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    })
                }
                listCol.addView(row)
            }
        }
        scroll.addView(listCol)
        body.addView(scroll)

        if (catalogueSearchFocused) {
            val inlineKeys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            renderKeyboardKeys(inlineKeys, palette)
            body.addView(inlineKeys)
        } else if (catalogueSelectMode && selectedCatalogueIds.isNotEmpty()) {
            val selectedItems = allProducts.filter { selectedCatalogueIds.contains(it.id) }
            val stickyBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(palette.toolbarBg)
                setPadding(dp(10f), dp(8f), dp(10f), dp(10f))
            }
            stickyBar.addView(TextView(this).apply {
                text = "Share (${selectedItems.size})"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.parseColor("#25D366"), radiusDp = 9f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    shareMultipleProductsToWhatsApp(selectedItems)
                    catalogueSelectMode = false
                    selectedCatalogueIds.clear()
                    rebuildAll()
                }
            })
            stickyBar.addView(TextView(this).apply {
                text = "Delete (${selectedItems.size})"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.danger, radiusDp = 9f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val remaining = allProducts.filter { !selectedCatalogueIds.contains(it.id) }
                    KoraKeyPrefs.saveProducts(this@KoraKeyInputMethodService, remaining)
                    selectedCatalogueIds.clear()
                    catalogueSelectMode = false
                    rebuildAll()
                }
            })
            body.addView(stickyBar)
        }
    }

    private fun renderQuickRepliesPanel(body: LinearLayout, palette: KoraPalette) {
        body.addView(makePanelHeader("Quick Replies", palette) {
            activePanel = PanelId.NONE
            rebuildAll()
        })
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(8f), dp(10f), dp(4f))
        }
        topBar.addView(TextView(this).apply {
            text = "Tap a reply to insert into message box"
            textSize = 11f
            setTextColor(palette.textMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topBar.addView(TextView(this).apply {
            text = "+ Add Reply"
            textSize = 11.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accent, radiusDp = 8f)
            setOnClickListener {
                KoraKeyPrefs.setPendingReturnPanel(this@KoraKeyInputMethodService, "quick_replies")
                val i = Intent(this@KoraKeyInputMethodService, ReceiptEditActivity::class.java).apply {
                    putExtra("mode", "add_quick_reply")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(i)
            }
        })
        body.addView(topBar)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelHeightPx() - dp(80f))
        }
        val listCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(4f), dp(10f), dp(10f))
        }
        val replies = KoraKeyPrefs.getQuickReplies(this)
        if (replies.isEmpty()) {
            listCol.addView(TextView(this).apply {
                text = "No quick replies yet. Tap + Add Reply above to create one."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
                setPadding(dp(12f), dp(28f), dp(12f), dp(16f))
            })
        } else {
            for (reply in replies) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10f), dp(9f), dp(8f), dp(9f))
                    background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.border, radiusDp = 9f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(7f) }
                }
                val textCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) }
                    setOnClickListener { insertTextAndReturn(reply.message) }
                }
                textCol.addView(TextView(this).apply {
                    text = "${reply.title} • ${reply.category}"
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(palette.accent)
                })
                textCol.addView(TextView(this).apply {
                    text = reply.message
                    textSize = 12.5f
                    setTextColor(palette.keyText)
                })
                card.addView(textCol)
                card.addView(TextView(this).apply {
                    text = "🗑"
                    textSize = 13.5f
                    gravity = Gravity.CENTER
                    setTextColor(palette.danger)
                    setPadding(dp(9f), dp(7f), dp(9f), dp(7f))
                    background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.keyBg, palette.border, radiusDp = 7f)
                    setOnClickListener {
                        val remaining = KoraKeyPrefs.getQuickReplies(this@KoraKeyInputMethodService).filter { it.id != reply.id }
                        KoraKeyPrefs.saveQuickReplies(this@KoraKeyInputMethodService, remaining)
                        rebuildAll()
                    }
                })
                listCol.addView(card)
            }
        }
        scroll.addView(listCol)
        body.addView(scroll)
    }

    private fun buildFloatingMessageBadge(): android.widget.FrameLayout {
        val host = android.widget.FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            layoutParams = android.widget.FrameLayout.LayoutParams(
                dp(46f),
                dp(46f),
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = dp(44f)
                marginEnd = dp(10f)
            }
            setOnClickListener {
                triggerHaptic(this)
                activePanel = PanelId.MESSAGES
                rebuildAll()
            }
        }

        val circle = android.widget.FrameLayout(this).apply {
            elevation = dp(6f).toFloat()
            layoutParams = android.widget.FrameLayout.LayoutParams(
                dp(38f),
                dp(38f),
                Gravity.BOTTOM or Gravity.START
            )
        }

        val iconView = object : View(this) {
            private val p = Paint(Paint.ANTI_ALIAS_FLAG)
            private val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = Paint.Cap.ROUND
            }
            private val bubblePath = android.graphics.Path()
            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat()
                val h = height.toFloat()
                if (w <= 0f || h <= 0f) return
                val color = floatingMsgIconColor
                p.style = Paint.Style.STROKE
                p.strokeWidth = dp(1.8f).toFloat()
                p.color = color
                p.strokeJoin = Paint.Join.ROUND

                val l = w * 0.16f
                val t = h * 0.20f
                val r = w * 0.84f
                val b = h * 0.72f
                val rad = dp(4.5f).toFloat()

                // Sleek rounded chat bubble with tail
                bubblePath.reset()
                bubblePath.addRoundRect(l, t, r, b, rad, rad, android.graphics.Path.Direction.CW)
                canvas.drawPath(bubblePath, p)

                // Little tail at bottom-left
                val tailPath = android.graphics.Path().apply {
                    moveTo(l + w * 0.14f, b)
                    lineTo(l + w * 0.08f, h * 0.84f)
                    lineTo(l + w * 0.30f, b)
                }
                p.style = Paint.Style.FILL
                canvas.drawPath(tailPath, p)

                // Two crisp message lines inside bubble
                lineP.color = color
                lineP.strokeWidth = dp(1.7f).toFloat()
                canvas.drawLine(l + w * 0.16f, h * 0.39f, r - w * 0.16f, h * 0.39f, lineP)
                canvas.drawLine(l + w * 0.16f, h * 0.53f, r - w * 0.30f, h * 0.53f, lineP)
            }
        }.apply {
            layoutParams = android.widget.FrameLayout.LayoutParams(
                dp(24f),
                dp(24f),
                Gravity.CENTER
            )
        }
        floatingMsgIconView = iconView
        circle.addView(iconView)
        floatingMsgCircle = circle
        host.addView(circle)

        val countTv = TextView(this).apply {
            textSize = 9.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            elevation = dp(8f).toFloat()
            layoutParams = android.widget.FrameLayout.LayoutParams(
                dp(18f),
                dp(18f),
                Gravity.TOP or Gravity.END
            )
        }
        floatingMsgCountText = countTv
        host.addView(countTv)
        return host
    }

    private var teaserFillColor: Int = Color.parseColor("#00B875")
    private var teaserBorderColor: Int = Color.WHITE

    private fun buildFloatingMessageTeaser(): TextView {
        return TextView(this).apply {
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            elevation = dp(10f).toFloat()
            visibility = View.GONE
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 5
            // Wide bubble so the full sender name and message body fit
            // instead of being cut off.
            maxWidth = (resources.displayMetrics.widthPixels * 0.78f).toInt()
            minHeight = dp(66f)
            setPadding(dp(18f), dp(16f), dp(18f), dp(24f))
            setLineSpacing(dp(4f).toFloat(), 1.05f)
            background = object : android.graphics.drawable.Drawable() {
                private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                }
                private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = dp(1.5f).toFloat()
                }
                override fun draw(canvas: Canvas) {
                    val w = bounds.width().toFloat()
                    val h = bounds.height().toFloat()
                    if (w <= 0f || h <= 0f) return
                    fillPaint.color = teaserFillColor
                    strokePaint.color = teaserBorderColor
                    val bodyBottom = h - dp(8f)
                    val radius = minOf(bodyBottom / 2f, dp(18f).toFloat())
                    val inset = dp(1f).toFloat()
                    val tail = android.graphics.Path().apply {
                        moveTo(w - dp(24f), bodyBottom - dp(2f))
                        quadTo(w - dp(14f), h, w - dp(5f), h)
                        quadTo(w - dp(11f), bodyBottom + dp(2f), w - dp(12f), bodyBottom - dp(2f))
                        close()
                    }
                    canvas.drawRoundRect(inset, inset, w - inset, bodyBottom, radius, radius, fillPaint)
                    canvas.drawRoundRect(inset, inset, w - inset, bodyBottom, radius, radius, strokePaint)
                    canvas.drawPath(tail, fillPaint)
                }
                override fun setAlpha(alpha: Int) { fillPaint.alpha = alpha; strokePaint.alpha = alpha }
                override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
                @Deprecated("Deprecated in Java")
                override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
            }
            layoutParams = android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply {
                topMargin = dp(34f)
                marginEnd = dp(46f)
            }
            setOnClickListener {
                mainHandler.removeCallbacks(hideTeaserRunnable)
                visibility = View.GONE
                triggerHaptic(this)
                activePanel = PanelId.MESSAGES
                rebuildAll()
            }
        }
    }

    private fun showFloatingMessageTeaser() {
        val teaser = floatingMsgTeaser ?: return
        mainHandler.removeCallbacks(hideTeaserRunnable)
        val allowPopup = teaserPopupEnabled || autoTeaserPending
        autoTeaserPending = false
        if (!allowPopup) {
            teaser.visibility = View.GONE
            floatingMsgTeaserClose?.visibility = View.GONE
            return
        }
        val latest = incomingMessages.firstOrNull { it.unread }
        if (latest == null || activePanel != PanelId.NONE) {
            teaser.visibility = View.GONE
            floatingMsgTeaserClose?.visibility = View.GONE
            return
        }
        val palette = KoraKeyTheme.paletteFor(settings.theme)
        teaserFillColor = palette.accent
        teaserBorderColor = Color.WHITE
        teaser.setTextColor(palette.accentText)
        // Full sender string — never truncate the name.
        val sender = latest.sender.trim()
        val icon = if (latest.amountText != null) "cash-stack" else "chat-dots-fill"
        val headline = latest.amountText ?: "New message"
        val glyph = KoraIcons.glyph(icon)
        val rawBody = latest.body.replace(Regex("\\s+"), " ").trim()
        val body = if (rawBody.length > 110) rawBody.take(110).trimEnd() + "…" else rawBody
        val head = "$glyph $headline\nfrom $sender\n"
        val composed = SpannableString(head + body)
        if (glyph.isNotEmpty()) {
            composed.setSpan(
                KoraIcons.span(this, 16f),
                0,
                glyph.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // Headline (amount) slightly larger than the rest.
        if (headline.isNotEmpty()) {
            composed.setSpan(
                AbsoluteSizeSpan(18, true),
                glyph.length + 1,
                glyph.length + 1 + headline.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // Sender line: full size, bold (inherited).
        val senderStart = head.indexOf(sender)
        if (senderStart >= 0) {
            composed.setSpan(
                AbsoluteSizeSpan(15, true),
                senderStart,
                senderStart + sender.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // Body: normal weight, slightly smaller.
        composed.setSpan(
            StyleSpan(Typeface.NORMAL),
            head.length,
            head.length + body.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        composed.setSpan(
            AbsoluteSizeSpan(13, true),
            head.length,
            head.length + body.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        teaser.text = composed
        teaser.background?.invalidateSelf()
        teaser.animate().cancel()
        teaser.visibility = View.VISIBLE
        teaser.bringToFront()
        teaser.alpha = 0f
        teaser.scaleX = 0.7f
        teaser.scaleY = 0.7f
        teaser.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(300L)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.6f))
            .start()
        floatingMsgTeaserClose?.apply {
            alpha = 0f
            visibility = View.VISIBLE
            bringToFront()
            animate().alpha(1f).setDuration(300L).start()
        }
        mainHandler.postDelayed(hideTeaserRunnable, 9000L)
    }

    private fun updateFloatingMessageBadge(palette: KoraPalette) {
        val badge = floatingMsgBadge ?: return
        val unread = incomingMessages.count { it.unread }
        badge.visibility = if (activePanel == PanelId.NONE) View.VISIBLE else View.GONE
        if (activePanel != PanelId.NONE) {
            mainHandler.removeCallbacks(hideTeaserRunnable)
            floatingMsgTeaser?.visibility = View.GONE
            floatingMsgTeaserClose?.visibility = View.GONE
        }

        val cardAlpha = Color.argb(
            238,
            Color.red(palette.cardBg),
            Color.green(palette.cardBg),
            Color.blue(palette.cardBg)
        )
        val borderSoft = Color.argb(
            180,
            Color.red(palette.accent),
            Color.green(palette.accent),
            Color.blue(palette.accent)
        )
        floatingMsgCircle?.background = KoraKeyTheme.roundedBox(
            this,
            cardAlpha,
            borderSoft,
            borderWidthDp = 1.3f,
            radiusDp = 19f
        )
        floatingMsgIconColor = palette.accent
        floatingMsgIconView?.invalidate()

        floatingMsgCountText?.apply {
            if (unread > 0) {
                text = unread.toString()
                background = KoraKeyTheme.roundedBox(
                    this@KoraKeyInputMethodService,
                    palette.accent,
                    palette.cardBg,
                    borderWidthDp = 1.5f,
                    radiusDp = 9f
                )
                visibility = View.VISIBLE
            } else {
                visibility = View.GONE
            }
        }
    }

    private fun renderIncomingMessagesPanel(body: LinearLayout, palette: KoraPalette) {
        body.addView(makePanelHeader("Messages & Credit Alerts", palette) {
            activePanel = PanelId.NONE
            rebuildAll()
        })
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), dp(8f), dp(10f), dp(4f))
        }
        val unreadCount = incomingMessages.count { it.unread }
        topBar.addView(TextView(this).apply {
            text = when {
                incomingMessages.isEmpty() -> "No alerts yet"
                unreadCount > 0 -> "$unreadCount unread alert(s)"
                else -> "All messages read"
            }
            textSize = 11.5f
            setTextColor(palette.textMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (unreadCount > 0) {
            topBar.addView(TextView(this).apply {
                text = "Mark all read"
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(9f), dp(5f), dp(9f), dp(5f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accent, radiusDp = 7f)
                setOnClickListener {
                    incomingMessages.forEach { it.unread = false }
                    KoraKeyPrefs.saveIncomingAlerts(this@KoraKeyInputMethodService, incomingMessages)
                    rebuildAll()
                }
            })
        }
        body.addView(topBar)

        if (incomingMessages.isEmpty()) {
            body.addView(TextView(this).apply {
                text = "No alerts yet — new customer payments will appear here automatically."
                textSize = 12.5f
                setTextColor(palette.textMuted)
                gravity = Gravity.CENTER
                setPadding(dp(22f), dp(30f), dp(22f), dp(30f))
            })
            return
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelHeightPx() - dp(80f))
        }
        val listCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(4f), dp(10f), dp(10f))
        }
        for (msg in incomingMessages) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(11f), dp(10f), dp(11f), dp(10f))
                background = KoraKeyTheme.roundedBox(
                    this@KoraKeyInputMethodService,
                    palette.cardBg,
                    if (msg.unread) Color.parseColor("#10B981") else palette.border,
                    borderWidthDp = if (msg.unread) 1.5f else 1f,
                    radiusDp = 10f
                )
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) }
                setOnClickListener {
                    if (msg.unread) {
                        msg.unread = false
                        KoraKeyPrefs.saveIncomingAlerts(this@KoraKeyInputMethodService, incomingMessages)
                        rebuildAll()
                    }
                }
            }
            val headRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(4f))
            }
            headRow.addView(TextView(this).apply {
                text = (if (msg.unread) "● " else "") + msg.sender
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (msg.unread) Color.parseColor("#10B981") else palette.keyText)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (msg.amountText != null) {
                headRow.addView(TextView(this).apply {
                    text = msg.amountText
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    setPadding(dp(7f), dp(2f), dp(7f), dp(2f))
                    background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.parseColor("#059669"), radiusDp = 6f)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6f) }
                })
            }
            headRow.addView(TextView(this).apply {
                text = msg.time
                textSize = 10.5f
                setTextColor(palette.textMuted)
            })
            card.addView(headRow)

            card.addView(TextView(this).apply {
                text = msg.body
                textSize = 12.5f
                setTextColor(palette.keyText)
                setPadding(0, 0, 0, dp(8f))
            })

            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            actionRow.addView(TextView(this).apply {
                text = "Reply \"Received\""
                textSize = 11f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accent, radiusDp = 7f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6f) }
                setOnClickListener {
                    msg.unread = false
                    KoraKeyPrefs.saveIncomingAlerts(this@KoraKeyInputMethodService, incomingMessages)
                    insertTextAndReturn(
                        if (msg.amountText != null) "Payment of ${msg.amountText.removePrefix("+")} received, thank you! 🙏"
                        else "Thanks for reaching out! How can I help?"
                    )
                }
            })
            if (msg.amountText != null) {
                actionRow.addView(TextView(this).apply {
                    text = "Issue Receipt"
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(palette.keyText)
                    setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
                    background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.keyBg, palette.border, radiusDp = 7f)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        msg.unread = false
                        KoraKeyPrefs.saveIncomingAlerts(this@KoraKeyInputMethodService, incomingMessages)
                        activePanel = PanelId.RECEIPT
                        rebuildAll()
                    }
                })
            }
            card.addView(actionRow)
            listCol.addView(card)
        }
        scroll.addView(listCol)
        body.addView(scroll)
    }

    private fun renderClipboardPanel(body: LinearLayout, palette: KoraPalette) {
        body.addView(makePanelHeader("Clipboard", palette) {
            activePanel = PanelId.NONE
            rebuildAll()
        })
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelHeightPx() - dp(40f))
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
        }

        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()

        if (!clipText.isNullOrBlank()) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10f), dp(10f), dp(10f), dp(10f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.accent, radiusDp = 9f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) }
                setOnClickListener { insertTextAndReturn(clipText) }
            }
            card.addView(TextView(this).apply {
                text = "SYSTEM CLIPBOARD (Tap to insert)"
                textSize = 10.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.accent)
            })
            card.addView(TextView(this).apply {
                text = clipText
                textSize = 13f
                maxLines = 3
                setTextColor(palette.keyText)
            })
            col.addView(card)
        } else {
            col.addView(TextView(this).apply {
                text = "No text currently on system clipboard."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(palette.textMuted)
                setPadding(0, dp(24f), 0, dp(16f))
            })
        }

        scroll.addView(col)
        body.addView(scroll)
    }

    private fun renderVoicePanel(body: LinearLayout, palette: KoraPalette) {
        // Top bar: Tabs take the top space + close button (no "Voice to Text" title)
        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(10f), dp(6f), dp(8f), dp(6f))
        }
        val tabAccent = Color.parseColor("#00B875")
        val tabIdleText = Color.parseColor("#374151")
        val tabIdleLine = Color.parseColor("#E2E8F0")
        for ((isPayTab, label) in listOf(false to "Voice to Text", true to "Voice Pay / Buy")) {
            val active = voicePayMode == isPayTab
            // No pill background — the tab is just its label over an underline.
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6f)
                }
            }
            cell.addView(TextView(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) tabAccent else tabIdleText)
                setPadding(dp(8f), dp(7f), dp(8f), dp(8f))
                setBackgroundColor(Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    if (voicePayMode != isPayTab) {
                        triggerHaptic(this)
                        stopVoiceRecognition()
                        commandListening = false
                        commandEditingInline = false
                        activeInlineEditText = null
                        voicePayMode = isPayTab
                        rebuildAll()
                    }
                }
            })
            cell.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    if (active) dp(2f) else dp(1f)
                )
                setBackgroundColor(if (active) tabAccent else tabIdleLine)
            })
            tabRow.addView(cell)
        }
        tabRow.addView(TextView(this).apply {
            text = "✕"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#6B7280"))
            setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
            setOnClickListener {
                triggerHaptic(this)
                commandListening = false
                commandEditingInline = false
                activeInlineEditText = null
                finishVoiceSession(cancelled = true)
            }
        })
        body.addView(tabRow)
        body.addView(makeDivider(Color.parseColor("#E5E7EB")))

        if (voicePayMode) {
            renderVoiceTransactionContent(body, palette)
            return
        }

        val hasAudioPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) {
            val permCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(20f), dp(24f), dp(20f), dp(24f))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            permCol.addView(TextView(this).apply {
                text = "Microphone permission is required for continuous voice-to-text dictation."
                textSize = 13.5f
                gravity = Gravity.CENTER
                setTextColor(palette.textSecondary)
                setPadding(0, 0, 0, dp(16f))
            })
            permCol.addView(TextView(this).apply {
                text = "Grant Microphone Permission"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dp(18f), dp(11f), dp(18f), dp(11f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.accent, radiusDp = 10f)
                setOnClickListener {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", packageName, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                }
            })
            body.addView(permCol)
            return
        }

        val fullText = voiceFullDisplay()

        val recActive = voiceContinuousMode || isListeningVoice
        activeInlineEditText = null
        voiceEditingInline = false

        // Single centered column: mic + status (text streams into the message box)
        val centerHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val recColor = if (recActive) Color.parseColor("#EF4444") else palette.accent
        val recSoft = Color.argb(34, Color.red(recColor), Color.green(recColor), Color.blue(recColor))

        val micOuter = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, recSoft, recColor, borderWidthDp = 2f, radiusDp = 44f)
            layoutParams = LinearLayout.LayoutParams(dp(88f), dp(88f)).apply { bottomMargin = dp(12f) }
            setOnClickListener {
                triggerHaptic(this)
                if (recActive) {
                    // Manual stop → pause on the voice panel (do not close it)
                    pauseVoiceSession()
                } else {
                    startVoiceRecognition(continuous = true)
                }
            }
        }
        val micInner = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, recColor, radiusDp = 34f)
            layoutParams = LinearLayout.LayoutParams(dp(64f), dp(64f))
        }
        micInner.addView(KoraKeyTheme.makeToolbarIcon(this, "voice", Color.WHITE, sizeDp = 28f))
        micOuter.addView(micInner)
        centerHost.addView(micOuter)

        centerHost.addView(TextView(this).apply {
            text = if (recActive) "Listening… speak — text goes into your message" else if (fullText.isNotBlank() || voiceEditorCommitted.isNotBlank()) "Tap mic to continue" else "Tap Mic to Start"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            setPadding(0, 0, 0, dp(4f))
        })
        centerHost.addView(TextView(this).apply {
            text = if (recActive) "Pauses of 8s finish dictation — or tap mic to stop" else voiceStatusText
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(palette.textSecondary)
            setPadding(0, 0, 0, dp(8f))
        })

        centerHost.addView(TextView(this).apply {
            text = "Text streams into your message box — edit it there."
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(palette.textMuted)
            setPadding(0, dp(4f), 0, 0)
        })

        body.addView(centerHost)
    }

    private fun voiceFullDisplay(): String {
        val finalPart = voiceTranscriptText.trim()
        val partial = voiceLivePartial.trim()
        return when {
            finalPart.isEmpty() -> partial
            partial.isEmpty() -> finalPart
            else -> "$finalPart $partial"
        }
    }

    /**
     * Write the current voice text into the message box, replacing any previous
     * voice write so partials update in place as the user talks.
     */
    private fun syncVoiceToEditor() {
        val display = voiceFullDisplay()
        // Always notify the app so the RN message box updates live
        KoraKeyVoiceRelay.publish(KoraKeyVoiceRelay.Event.Live(display))
        val ic = currentInputConnection ?: return
        if (display == voiceEditorCommitted) return
        if (voiceEditorCommitted.isNotEmpty()) {
            ic.deleteSurroundingText(voiceEditorCommitted.length, 0)
        }
        if (display.isNotEmpty()) {
            ic.commitText(display, 1)
        }
        voiceEditorCommitted = display
    }

    private fun touchSpeechActivity() {
        lastSpeechActivityMs = System.currentTimeMillis()
    }

    private fun startSilenceWatcher() {
        stopSilenceWatcher()
        val r = object : Runnable {
            override fun run() {
                if (!voiceContinuousMode) return
                val quietMs = System.currentTimeMillis() - lastSpeechActivityMs
                if (quietMs >= 8000L) {
                    finishVoiceSession()
                } else {
                    mainHandler.postDelayed(this, 400L)
                }
            }
        }
        voiceSilenceWatcher = r
        mainHandler.postDelayed(r, 400L)
    }

    private fun stopSilenceWatcher() {
        voiceSilenceWatcher?.let { mainHandler.removeCallbacks(it) }
        voiceSilenceWatcher = null
    }

    /**
     * Manual mic stop: halt recognition but keep the voice panel open so the
     * user can tap the mic again to continue. Text stays in the message box.
     */
    private fun pauseVoiceSession() {
        voiceSessionEpoch++
        stopSilenceWatcher()
        voiceContinuousMode = false
        isListeningVoice = false
        lastSpeechActivityMs = 0L
        speechRecognizer?.destroy()
        speechRecognizer = null

        if (voiceLivePartial.isNotBlank()) {
            voiceTranscriptText = if (voiceTranscriptText.isBlank()) {
                voiceLivePartial
            } else {
                "${voiceTranscriptText.trimEnd()} $voiceLivePartial"
            }
            voiceLivePartial = ""
        }
        syncVoiceToEditor()
        voiceStatusText = "Paused. Tap mic to continue."
        // Stay on PanelId.VOICE — only silence timeout / header close leave it
        rebuildAll()
    }

    /**
     * Stop listening. Text is already live in the message box — just return to the keyboard.
     * Falls back to a one-shot insert if the editor connection was unavailable during dictation.
     */
    private fun finishVoiceSession(cancelled: Boolean = false) {
        voiceSessionEpoch++
        stopSilenceWatcher()
        voiceContinuousMode = false
        isListeningVoice = false
        lastSpeechActivityMs = 0L
        speechRecognizer?.destroy()
        speechRecognizer = null

        if (voiceLivePartial.isNotBlank()) {
            voiceTranscriptText = if (voiceTranscriptText.isBlank()) {
                voiceLivePartial
            } else {
                "${voiceTranscriptText.trimEnd()} $voiceLivePartial"
            }
            voiceLivePartial = ""
        }
        syncVoiceToEditor()

        val finalVoice = voiceFullDisplay()
        val unsynced = if (voiceEditorCommitted.isEmpty()) voiceTranscriptText.trim() else ""
        voiceTranscriptText = ""
        voiceLivePartial = ""
        voiceEditorCommitted = ""
        voiceEditingInline = false
        voiceSessionActive = false
        activeInlineEditText = null
        voiceStatusText = "Tap mic to start continuous voice dictation"
        KoraKeyPrefs.saveVoiceDraft(this, "")

        KoraKeyVoiceRelay.publish(KoraKeyVoiceRelay.Event.End(finalVoice, cancelled))

        if (!cancelled && unsynced.isNotEmpty()) {
            insertTextAndReturn(unsynced)
            return
        }
        activePanel = PanelId.NONE
        rebuildAll()
        rootLayout?.let { ViewCompat.requestApplyInsets(it) }
        showFloatingMessageTeaser()
    }

    private fun startPayVoiceRecognition() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            vendorPanels?.updatePayVoiceState(listening = false, status = "Microphone permission required in App Settings")
            rebuildAll()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            vendorPanels?.updatePayVoiceState(listening = false, status = "Speech recognition unavailable on this device")
            rebuildAll()
            return
        }
        speechRecognizer?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListeningVoice = true
                vendorPanels?.updatePayVoiceState(listening = true, status = "Listening... say e.g. \"Send 40k to Mum\"")
                rebuildAll()
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListeningVoice = false
            }
            override fun onError(error: Int) {
                isListeningVoice = false
                vendorPanels?.updatePayVoiceState(listening = false, status = "Tap mic to record command")
                rebuildAll()
            }
            override fun onResults(results: Bundle?) {
                isListeningVoice = false
                val seg = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                vendorPanels?.onPayVoiceFinal(seg)
                rebuildAll()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    vendorPanels?.onPayVoicePartial(partial)
                    rebuildAll()
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        }
        sr.startListening(intent)
    }

    private fun startVoiceRecognition(continuous: Boolean = true) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            voiceStatusText = "No speech recognition service available on this device."
            voiceContinuousMode = false
            rebuildAll()
            return
        }
        // Invalidate callbacks/delays from any previous recognizer before replacing it
        voiceSessionEpoch++
        val epoch = voiceSessionEpoch
        voiceContinuousMode = continuous
        // Always restart the 8s silence clock — a stale timestamp from a
        // previous session would otherwise finish the panel immediately.
        touchSpeechActivity()
        // First entry into a new voice session → reset any leftover text from prior sessions
        if (!voiceSessionActive) {
            voiceSessionActive = true
            voiceTranscriptText = ""
            voiceLivePartial = ""
            voiceEditorCommitted = ""
            KoraKeyPrefs.saveVoiceDraft(this, "")
            KoraKeyVoiceRelay.publish(KoraKeyVoiceRelay.Event.Start(""))
        }
        speechRecognizer?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (epoch != voiceSessionEpoch) return
                isListeningVoice = true
                voiceStatusText = "Listening... speak naturally"
                rebuildAll()
            }
            override fun onBeginningOfSpeech() {
                if (epoch != voiceSessionEpoch) return
                touchSpeechActivity()
            }
            override fun onRmsChanged(rmsdB: Float) {
                // Intentionally ignore — ambient noise must not reset the 8s silence clock
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (epoch != voiceSessionEpoch) return
                isListeningVoice = false
            }
            override fun onError(error: Int) {
                if (epoch != voiceSessionEpoch) return
                isListeningVoice = false
                val quietMs = System.currentTimeMillis() - lastSpeechActivityMs
                if (voiceContinuousMode && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    if (quietMs >= 8000L) {
                        finishVoiceSession()
                    } else {
                        // Brief pause — keep listening; do NOT reset the silence clock
                        mainHandler.postDelayed({
                            if (epoch == voiceSessionEpoch && voiceContinuousMode) startVoiceRecognition(true)
                        }, 120)
                    }
                    return
                }
                // Recognition error → pause on-panel; never tear the panel down here
                voiceContinuousMode = false
                stopSilenceWatcher()
                voiceStatusText = "Paused (code $error). Tap mic to continue."
                rebuildAll()
            }
            override fun onResults(results: Bundle?) {
                if (epoch != voiceSessionEpoch) return
                isListeningVoice = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val seg = matches?.firstOrNull()?.trim().orEmpty()
                if (seg.isNotEmpty()) {
                    touchSpeechActivity()
                    voiceTranscriptText = if (voiceTranscriptText.isBlank()) seg else "${voiceTranscriptText.trimEnd()} $seg"
                    KoraKeyPrefs.saveVoiceDraft(this@KoraKeyInputMethodService, voiceTranscriptText)
                }
                voiceLivePartial = ""
                syncVoiceToEditor()
                val quietMs = System.currentTimeMillis() - lastSpeechActivityMs
                if (voiceContinuousMode && quietMs < 8000L) {
                    mainHandler.postDelayed({
                        if (epoch == voiceSessionEpoch && voiceContinuousMode) startVoiceRecognition(true)
                    }, 120)
                    rebuildAll()
                } else {
                    finishVoiceSession()
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                if (epoch != voiceSessionEpoch) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    touchSpeechActivity()
                    voiceLivePartial = partial
                    // Live update in the message box as the user talks
                    syncVoiceToEditor()
                    rebuildAll()
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 8000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 8000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 0L)
        }
        sr.startListening(intent)
        startSilenceWatcher()
    }

    private fun stopVoiceRecognition() {
        stopSilenceWatcher()
        voiceContinuousMode = false
        isListeningVoice = false
        voiceSessionActive = false
        voiceLivePartial = ""
        voiceTranscriptText = ""
        voiceEditorCommitted = ""
        KoraKeyPrefs.saveVoiceDraft(this, "")
        speechRecognizer?.destroy()
        speechRecognizer = null
        voiceStatusText = "Tap Mic to Start"
    }

    private fun renderVoiceTransactionContent(body: LinearLayout, palette: KoraPalette) {
        val opayGreen = Color.parseColor("#00B875")
        val darkInk = Color.parseColor("#111827")
        val mutedInk = Color.parseColor("#6B7280")

        if (commandStep == "done") {
            val doneCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setBackgroundColor(Color.parseColor("#F4F6F8"))
                setPadding(dp(18f), dp(24f), dp(18f), dp(24f))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            doneCol.addView(TextView(this).apply {
                text = "✓"
                textSize = 34f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, opayGreen, radiusDp = 34f)
                layoutParams = LinearLayout.LayoutParams(dp(64f), dp(64f)).apply { bottomMargin = dp(12f) }
            })
            val total = commandActions.sumOf { it.amountNaira }
            val nairaTotal = "₦${NumberFormat.getNumberInstance(Locale.US).format(total)}.00"
            doneCol.addView(TextView(this).apply {
                text = "Transaction Successful"
                textSize = 17f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(darkInk)
            })
            doneCol.addView(TextView(this).apply {
                text = "${commandActions.size} Action(s) • $nairaTotal"
                textSize = 13f
                setTextColor(mutedInk)
                setPadding(0, dp(4f), 0, dp(16f))
            })
            val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(TextView(this).apply {
                text = "New Payment"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(darkInk)
                setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.WHITE, Color.parseColor("#E5E7EB"), radiusDp = 22f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8f) }
                setOnClickListener {
                    commandInputText = ""
                    commandActions.clear()
                    commandPinText = ""
                    commandPinError = null
                    commandStep = "compose"
                    rebuildAll()
                }
            })
            btnRow.addView(TextView(this).apply {
                text = "Done"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(dp(24f), dp(10f), dp(24f), dp(10f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, opayGreen, radiusDp = 22f)
                setOnClickListener {
                    commandInputText = ""
                    commandActions.clear()
                    commandPinText = ""
                    commandPinError = null
                    commandStep = "compose"
                    activePanel = PanelId.NONE
                    rebuildAll()
                }
            })
            doneCol.addView(btnRow)
            body.addView(doneCol)
            return
        }

        // OPay-style Confirmation Page
        if (commandStep == "confirm") {
            val total = commandActions.sumOf { it.amountNaira }
            val nairaTotal = "₦${NumberFormat.getNumberInstance(Locale.US).format(total)}.00"
            val scroll = ScrollView(this).apply {
                setBackgroundColor(Color.parseColor("#F4F6F8"))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14f), dp(8f), dp(14f), dp(12f))
            }
            val topNav = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            topNav.addView(TextView(this).apply {
                text = "✕"
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(mutedInk)
                setPadding(dp(4f), dp(4f), dp(12f), dp(4f))
                setOnClickListener {
                    commandStep = "compose"
                    rebuildAll()
                }
            })
            topNav.addView(TextView(this).apply {
                text = "Confirm Transaction"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(darkInk)
            })
            col.addView(topNav)

            // Big centered total amount
            col.addView(TextView(this).apply {
                text = nairaTotal
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(darkInk)
                setPadding(0, dp(6f), 0, dp(12f))
            })

            // White summary card
            val summaryCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.WHITE, Color.parseColor("#EEF2F6"), radiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10f) }
            }
            commandActions.forEachIndexed { idx, act ->
                val itemNaira = "₦${NumberFormat.getNumberInstance(Locale.US).format(act.amountNaira)}.00"
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(6f), 0, dp(6f))
                }
                r.addView(TextView(this).apply {
                    text = "${act.title} (${act.subtitle.substringBefore(" •")})"
                    textSize = 12f
                    setTextColor(mutedInk)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                r.addView(TextView(this).apply {
                    text = itemNaira
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(darkInk)
                })
                summaryCard.addView(r)
                if (idx < commandActions.lastIndex) {
                    summaryCard.addView(makeDivider(Color.parseColor("#F1F5F9")))
                }
            }
            col.addView(summaryCard)

            // Payment Method Card
            col.addView(TextView(this).apply {
                text = "Payment Method"
                textSize = 11.5f
                setTextColor(mutedInk)
                setPadding(dp(2f), 0, 0, dp(6f))
            })
            val walletCard = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.WHITE, Color.parseColor("#EEF2F6"), radiusDp = 12f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12f) }
            }
            walletCard.addView(TextView(this).apply {
                text = "Available Balance (₦125,000.00)"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(darkInk)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            walletCard.addView(TextView(this).apply {
                text = "Wallet ✓"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(opayGreen)
            })
            col.addView(walletCard)

            // Green Pay CTA
            col.addView(TextView(this).apply {
                text = "Pay"
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, dp(12f), 0, dp(12f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, opayGreen, radiusDp = 24f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setOnClickListener {
                    commandPinText = ""
                    commandPinError = null
                    commandStep = "pin"
                    rebuildAll()
                }
            })
            scroll.addView(col)
            body.addView(scroll)
            return
        }

        // Enter Payment PIN modal at top + 3x4 keypad below
        if (commandStep == "pin") {
            val pinModal = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setBackgroundColor(Color.WHITE)
                setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            val pinHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(12f))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            pinHeader.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(24f), 1) })
            pinHeader.addView(TextView(this).apply {
                text = "Enter Payment PIN"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(darkInk)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            pinHeader.addView(TextView(this).apply {
                text = "✕"
                textSize = 15f
                setTextColor(mutedInk)
                setPadding(dp(6f), dp(2f), dp(4f), dp(2f))
                setOnClickListener {
                    commandPinText = ""
                    commandStep = "confirm"
                    rebuildAll()
                }
            })
            pinModal.addView(pinHeader)

            // 4 Square PIN boxes
            val boxRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(8f))
            }
            for (i in 0 until 4) {
                val filled = i < commandPinText.length
                val active = i == commandPinText.length
                boxRow.addView(TextView(this).apply {
                    text = if (filled) "●" else ""
                    textSize = 18f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(darkInk)
                    background = KoraKeyTheme.roundedBox(
                        this@KoraKeyInputMethodService,
                        Color.parseColor("#F9FAFB"),
                        if (active || filled) opayGreen else Color.parseColor("#D1D5DB"),
                        borderWidthDp = if (active) 1.8f else 1f,
                        radiusDp = 8f
                    )
                    layoutParams = LinearLayout.LayoutParams(dp(46f), dp(46f)).apply {
                        if (i < 3) marginEnd = dp(10f)
                    }
                })
            }
            pinModal.addView(boxRow)
            pinModal.addView(TextView(this).apply {
                text = "Forgot Payment PIN?"
                textSize = 11.5f
                setTextColor(opayGreen)
                setPadding(0, dp(2f), 0, dp(4f))
            })
            body.addView(pinModal)
            body.addView(makeDivider(Color.parseColor("#E5E7EB")))

            // Clean white 3x4 PIN keypad
            val keypad = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            for (rowDigits in listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("Back", "0", "⌫"))) {
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                }
                rowDigits.forEachIndexed { cIdx, d ->
                    r.addView(TextView(this).apply {
                        text = d
                        textSize = if (d.length > 1) 13f else 20f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        setTextColor(darkInk)
                        setBackgroundColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                        setOnClickListener {
                            triggerHaptic(this)
                            when (d) {
                                "Back" -> {
                                    commandPinText = ""
                                    commandStep = "confirm"
                                    rebuildAll()
                                }
                                "⌫" -> {
                                    if (commandPinText.isNotEmpty()) {
                                        commandPinText = commandPinText.dropLast(1)
                                        rebuildAll()
                                    }
                                }
                                else -> {
                                    if (commandPinText.length < 4) {
                                        commandPinText += d
                                        if (commandPinText.length == 4) {
                                            commandStep = "done"
                                        }
                                        rebuildAll()
                                    }
                                }
                            }
                        }
                    })
                    if (cIdx < 2) {
                        r.addView(View(this).apply {
                            setBackgroundColor(Color.parseColor("#F1F5F9"))
                            layoutParams = LinearLayout.LayoutParams(dp(1f), ViewGroup.LayoutParams.MATCH_PARENT)
                        })
                    }
                }
                keypad.addView(r)
                keypad.addView(makeDivider(Color.parseColor("#F1F5F9")))
            }
            body.addView(keypad)
            return
        }

        // Compose: Same centered Mic as Voice to Text + live transcript display + Edit / Send
        val centerHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        if (!commandEditingInline) {
            val recColor = if (commandListening) Color.parseColor("#EF4444") else opayGreen
            val recSoft = Color.argb(30, Color.red(recColor), Color.green(recColor), Color.blue(recColor))
            val micOuter = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, recSoft, recColor, borderWidthDp = 2f, radiusDp = 40f)
                layoutParams = LinearLayout.LayoutParams(dp(76f), dp(76f)).apply { bottomMargin = dp(8f) }
                setOnClickListener {
                    triggerHaptic(this)
                    if (commandListening) {
                        commandListening = false
                        speechRecognizer?.stopListening()
                        rebuildAll()
                    } else {
                        startCommandVoiceRecognition()
                    }
                }
            }
            val micInner = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, recColor, radiusDp = 30f)
                layoutParams = LinearLayout.LayoutParams(dp(56f), dp(56f))
            }
            micInner.addView(KoraKeyTheme.makeToolbarIcon(this, "voice", Color.WHITE, sizeDp = 24f))
            micOuter.addView(micInner)
            centerHost.addView(micOuter)
        }

        val cmdEt = android.widget.EditText(this).apply {
            setText(commandInputText)
            setSelection(commandInputText.length)
            hint = if (commandListening) "Listening... speak your command" else "Tap mic & say e.g. \"send 10k to john also buy data for mum\""
            textSize = 13f
            setTextColor(darkInk)
            setHintTextColor(mutedInk)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.WHITE, Color.parseColor("#D1D5DB"), borderWidthDp = 1f, radiusDp = 10f)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8f) }
            setOnClickListener {
                activeInlineEditText = this
                commandEditingInline = true
                rebuildAll()
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    commandInputText = s?.toString().orEmpty()
                }
            })
        }
        if (commandEditingInline) {
            activeInlineEditText = cmdEt
        }
        centerHost.addView(cmdEt)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        btnRow.addView(TextView(this).apply {
            text = if (commandEditingInline) "Done Editing" else "✎ Edit"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(darkInk)
            setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, Color.WHITE, Color.parseColor("#D1D5DB"), radiusDp = 9f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8f) }
            setOnClickListener {
                commandEditingInline = !commandEditingInline
                activeInlineEditText = if (commandEditingInline) cmdEt else null
                rebuildAll()
            }
        })
        btnRow.addView(TextView(this).apply {
            text = "Send"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
            background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, opayGreen, radiusDp = 9f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f)
            setOnClickListener {
                if (commandInputText.isBlank()) return@setOnClickListener
                commandEditingInline = false
                activeInlineEditText = null
                commandActions.clear()
                commandActions.addAll(parseCompoundCommand(commandInputText))
                commandStep = "confirm"
                rebuildAll()
            }
        })
        centerHost.addView(btnRow)
        body.addView(centerHost)

        if (commandEditingInline) {
            val inlineKeys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            renderKeyboardKeys(inlineKeys, palette)
            body.addView(inlineKeys)
        }
    }

    private fun parseCompoundCommand(raw: String): List<CommandAction> {
        val clauses = raw.split(Regex("\\s+(?:and then|then|also|plus|and)\\s+|[,;]+", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val out = mutableListOf<CommandAction>()
        clauses.forEachIndexed { idx, clause ->
            val lower = clause.lowercase(Locale.US)
            val amtMatch = Regex("(\\d+(?:,\\d{3})*(?:\\.\\d+)?)\\s*(k|m)?", RegexOption.IGNORE_CASE).find(lower)
            val parsedAmount = if (amtMatch != null) {
                val base = amtMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: 0.0
                val mul = when (amtMatch.groupValues[2].lowercase(Locale.US)) {
                    "k" -> 1000.0
                    "m" -> 1000000.0
                    else -> 1.0
                }
                (base * mul).toInt()
            } else 0

            val isData = lower.contains("data") || lower.contains("gb") || lower.contains("mb")
            val isAirtime = !isData && (lower.contains("airtime") || lower.contains("recharge") || lower.contains("credit"))
            val network = when {
                lower.contains("airtel") -> "Airtel"
                lower.contains("glo") -> "Glo"
                lower.contains("9mobile") || lower.contains("etisalat") -> "9mobile"
                else -> "MTN"
            }
            val recipientMatch = Regex("(?:to|for)\\s+([a-z0-9\\s]+)$", RegexOption.IGNORE_CASE).find(clause)
            val recipient = recipientMatch?.groupValues?.get(1)?.trim()?.replaceFirstChar { it.uppercase() } ?: "Saved Contact"

            when {
                isData -> out.add(
                    CommandAction(
                        id = "cmd-$idx",
                        kind = "data",
                        title = "$network Data",
                        subtitle = "For $recipient • Bundle ready",
                        amountNaira = if (parsedAmount > 0) parsedAmount else 1000
                    )
                )
                isAirtime -> out.add(
                    CommandAction(
                        id = "cmd-$idx",
                        kind = "airtime",
                        title = "$network Airtime",
                        subtitle = "For $recipient • Instant top-up",
                        amountNaira = if (parsedAmount > 0) parsedAmount else 1000
                    )
                )
                else -> out.add(
                    CommandAction(
                        id = "cmd-$idx",
                        kind = "transfer",
                        title = "Transfer to $recipient",
                        subtitle = "Bank / Wallet transfer • Ready",
                        amountNaira = if (parsedAmount > 0) parsedAmount else 5000
                    )
                )
            }
        }
        return out
    }

    private fun startCommandVoiceRecognition() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            commandInputText = "Grant microphone permission in App Settings"
            rebuildAll()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        speechRecognizer?.destroy()
        val sr = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                commandListening = true
                rebuildAll()
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                commandListening = false
            }
            override fun onError(error: Int) {
                commandListening = false
                rebuildAll()
            }
            override fun onResults(results: Bundle?) {
                commandListening = false
                val seg = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                if (seg.isNotEmpty()) {
                    commandInputText = seg
                    commandActions.clear()
                    commandActions.addAll(parseCompoundCommand(seg))
                }
                rebuildAll()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    commandInputText = partial
                    rebuildAll()
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        sr.startListening(intent)
    }

    private fun renderEmojiPanel(body: LinearLayout, palette: KoraPalette) {
        body.addView(makePanelHeader("Emojis", palette) {
            activePanel = PanelId.NONE
            rebuildAll()
        })
        val categories = listOf(
            "Frequent" to listOf("🙏", "✅", "🔥", "💯", "❤️", "😊", "👍", "🎉", "🛍️", "📦", "💳", "🚚", "💰", "✨", "🤝", "🙌"),
            "Smileys" to listOf("😀", "😃", "😄", "😁", "😅", "😂", "🤣", "😊", "😇", "🙂", "😉", "😍", "🥰", "😘", "😎", "🥳"),
            "Vendor" to listOf("🛍️", "👜", "👟", "⌚", "🎧", "📱", "📦", "🚚", "💳", "💵", "🏷️", "🧾", "🎁", "💎", "🛒", "🏪"),
            "Symbols" to listOf("✅", "✔️", "❌", "⭐", "🌟", "💯", "🔥", "⚡", "❤️", "💚", "💬", "🔔", "⚠️", "🆕", "🔝", "➡️")
        )
        val selected = categories.getOrElse(selectedEmojiCategory) { categories[0] }

        val tabRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
        }
        categories.forEachIndexed { idx, (name, _) ->
            val active = idx == selectedEmojiCategory
            tabRow.addView(TextView(this).apply {
                text = name
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) palette.accentText else palette.textSecondary)
                setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
                background = KoraKeyTheme.roundedBox(
                    this@KoraKeyInputMethodService,
                    if (active) palette.accent else palette.cardBg,
                    radiusDp = 8f
                )
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4f) }
                setOnClickListener {
                    selectedEmojiCategory = idx
                    rebuildAll()
                }
            })
        }
        body.addView(tabRow)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelHeightPx() - dp(76f))
        }
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8f), dp(4f), dp(8f), dp(8f))
        }
        for (rowEmojis in selected.second.chunked(8)) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, 0, dp(6f))
            }
            for (emoji in rowEmojis) {
                r.addView(TextView(this).apply {
                    text = emoji
                    textSize = 22f
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, dp(40f), 1f)
                    setOnClickListener {
                        triggerHaptic(this)
                        commitChar(emoji)
                    }
                })
            }
            grid.addView(r)
        }
        scroll.addView(grid)
        body.addView(scroll)
    }

    private fun renderSettingsPanel(body: LinearLayout, palette: KoraPalette) {
        body.addView(makePanelHeader("Keyboard Settings", palette) {
            activePanel = PanelId.NONE
            rebuildAll()
        })
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, panelHeightPx() - dp(40f))
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(8f), dp(10f), dp(10f))
        }

        val toggles = listOf(
            Triple("Theme: ${settings.theme.uppercase()}", settings.theme != "light") {
                val nextTheme = when (settings.theme) {
                    "dark" -> "light"
                    "light" -> "emerald_fx"
                    "emerald_fx" -> "cyber_rgb"
                    "cyber_rgb" -> "neon_love"
                    "neon_love" -> "pink_glass"
                    "pink_glass" -> "sparkle_pink"
                    "sparkle_pink" -> "bible_lightning"
                    else -> "dark"
                }
                settings = settings.copy(theme = nextTheme)
            },
            Triple("Key effects: ${settings.keyEffects.uppercase()}", settings.keyEffects != "off") {
                val nextFx = when (settings.keyEffects) {
                    "auto" -> "money"
                    "money" -> "stars"
                    "stars" -> "hearts"
                    "hearts" -> "mixed"
                    "mixed" -> "off"
                    else -> "auto"
                }
                settings = settings.copy(keyEffects = nextFx)
            },
            Triple("Number row above letters", settings.showNumberRow) {
                settings = settings.copy(showNumberRow = !settings.showNumberRow)
            },
            Triple("Key borders", settings.showKeyBorders) {
                settings = settings.copy(showKeyBorders = !settings.showKeyBorders)
            },
            Triple("Suggestion strip", settings.showSuggestions) {
                settings = settings.copy(showSuggestions = !settings.showSuggestions)
            },
            Triple("Haptic vibration", settings.vibration) {
                settings = settings.copy(vibration = !settings.vibration)
            }
        )

        for ((label, isOn, toggleAction) in toggles) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
                background = KoraKeyTheme.roundedBox(this@KoraKeyInputMethodService, palette.cardBg, palette.border, radiusDp = 9f)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6f) }
                setOnClickListener {
                    toggleAction()
                    KoraKeyPrefs.saveSettings(this@KoraKeyInputMethodService, settings)
                    rebuildAll()
                }
            }
            row.addView(TextView(this).apply {
                text = label
                textSize = 13f
                setTextColor(palette.keyText)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = if (isOn) "ON" else "OFF"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isOn) palette.accent else palette.textMuted)
            })
            col.addView(row)
        }

        scroll.addView(col)
        body.addView(scroll)
    }

    private fun makeDivider(color: Int): View {
        return View(this).apply {
            setBackgroundColor(color)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
        }
    }

    private fun makeVerticalDivider(color: Int): View {
        return View(this).apply {
            setBackgroundColor(color)
            layoutParams = LinearLayout.LayoutParams(1, dp(16f))
        }
    }

    private fun shareMultipleProductsToWhatsApp(products: List<KoraProduct>) {
        if (products.isEmpty()) return
        try {
            val uris = ArrayList<Uri>()
            val lines = mutableListOf<String>()
            for (prod in products) {
                val naira = "₦${NumberFormat.getNumberInstance(Locale.US).format(prod.priceNaira)}"
                uris.add(renderProductCardUri(prod, naira))
                lines.add("• ${prod.name} — $naira")
            }
            val caption = lines.joinToString("\n")
            val shareIntent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                    putExtra(Intent.EXTRA_TEXT, caption)
                    clipData = android.content.ClipData.newRawUri("Product", uris[0])
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                val clip = android.content.ClipData.newUri(contentResolver, "Products", uris[0])
                for (i in 1 until uris.size) {
                    clip.addItem(android.content.ClipData.Item(uris[i]))
                }
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "image/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    clipData = clip
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            val chooser = Intent.createChooser(shareIntent, "Share ${products.size} Product(s)").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(chooser)
        } catch (_: Exception) {
            val fallback = products.joinToString("\n") {
                val naira = "₦${NumberFormat.getNumberInstance(Locale.US).format(it.priceNaira)}"
                "${it.name} — $naira"
            }
            insertTextAndReturn(fallback)
        }
    }

    private fun renderProductCardUri(prod: KoraProduct, naira: String): Uri {
        val dir = File(cacheDir, "shared_products").apply { mkdirs() }
        val file = File(dir, "${prod.id}_card.png")
        val w = 720
        val h = 860
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        // Top product image (0..640)
        val photoPath = prod.imageUri.removePrefix("file://")
        val photoBmp = if (prod.imageUri.startsWith("file://") && File(photoPath).exists()) {
            android.graphics.BitmapFactory.decodeFile(photoPath)
        } else null

        if (photoBmp != null) {
            val scale = maxOf(w.toFloat() / photoBmp.width, 640f / photoBmp.height)
            val dw = photoBmp.width * scale
            val dh = photoBmp.height * scale
            val left = (w - dw) / 2f
            val top = (640f - dh) / 2f
            canvas.save()
            canvas.clipRect(0f, 0f, w.toFloat(), 640f)
            canvas.drawBitmap(photoBmp, null, android.graphics.RectF(left, top, left + dw, top + dh), null)
            canvas.restore()
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
            canvas.drawRect(0f, 0f, w.toFloat(), 640f, bgPaint)
            val emoji = when (prod.category) {
                "Bags" -> "👜"
                "Accessories" -> "🕶️"
                "Footwear" -> "👟"
                "Electronics" -> "🎧"
                "Fabrics" -> "🧵"
                else -> "🛍️"
            }
            val emPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 180f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(emoji, w / 2f, 380f, emPaint)
        }

        // Bottom strip: Product Name + Price right under the image
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 42f
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(prod.name.take(30), 36f, 725f, namePaint)

        val pricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#059669")
            textSize = 48f
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(naira, 36f, 795f, pricePaint)

        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return FileProvider.getUriForFile(this, "$packageName.korakey.fileprovider", file)
    }

    private fun resolvedEffectStyle(): String {
        if (settings.keyEffects != "auto") return settings.keyEffects
        return when (settings.theme) {
            "sparkle_pink", "pink_glass" -> "stars"
            "neon_love" -> "hearts"
            "emerald_fx" -> "money"
            else -> "mixed"
        }
    }

    private fun setSparklePinkBackground(view: View) {
        view.background = object : android.graphics.drawable.Drawable() {
            private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            private val path = android.graphics.Path()
            override fun getIntrinsicWidth(): Int = -1
            override fun getIntrinsicHeight(): Int = -1
            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.isEmpty) return
                val w = b.width().toFloat(); val h = b.height().toFloat()
                bgPaint.shader = android.graphics.LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf(Color.parseColor("#FF7CC3"), Color.parseColor("#FFA6D6"), Color.parseColor("#FFC6E5")),
                    null,
                    android.graphics.Shader.TileMode.CLAMP
                )
                canvas.drawRect(b, bgPaint)
                val pts = listOf(0.08f to 0.16f, 0.28f to 0.08f, 0.54f to 0.22f, 0.78f to 0.12f, 0.93f to 0.28f, 0.14f to 0.62f, 0.44f to 0.78f, 0.86f to 0.72f)
                for ((idx, pt) in pts.withIndex()) {
                    val cx = w * pt.first; val cy = h * pt.second
                    val s = dp(if (idx % 2 == 0) 7f else 4.5f).toFloat()
                    starPaint.alpha = if (idx % 2 == 0) 150 else 100
                    path.reset()
                    path.moveTo(cx, cy - s)
                    path.quadTo(cx, cy, cx + s, cy)
                    path.quadTo(cx, cy, cx, cy + s)
                    path.quadTo(cx, cy, cx - s, cy)
                    path.quadTo(cx, cy, cx, cy - s)
                    path.close()
                    canvas.drawPath(path, starPaint)
                }
            }
            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
        }
    }

    private fun setCenterCropBackground(view: View, resId: Int) {
        val raw = ContextCompat.getDrawable(this, resId) ?: return
        view.background = object : android.graphics.drawable.Drawable() {
            override fun getIntrinsicWidth(): Int = -1
            override fun getIntrinsicHeight(): Int = -1
            override fun draw(canvas: Canvas) {
                val b = bounds
                if (b.isEmpty) return
                val bw = b.width().coerceAtLeast(1)
                val bh = b.height().coerceAtLeast(1)
                val key = "$resId:$bw:$bh"
                var bmp = cachedBgBitmap
                if (bmp == null || cachedBgKey != key || bmp.isRecycled) {
                    bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                    val bc = Canvas(bmp)
                    val iw = raw.intrinsicWidth.takeIf { it > 0 } ?: bw
                    val ih = raw.intrinsicHeight.takeIf { it > 0 } ?: bh
                    val scale = maxOf(bw.toFloat() / iw, bh.toFloat() / ih)
                    val dw = (iw * scale).toInt()
                    val dh = (ih * scale).toInt()
                    val left = (bw - dw) / 2
                    val top = (bh - dh) / 2
                    raw.setBounds(left, top, left + dw, top + dh)
                    raw.draw(bc)
                    cachedBgBitmap = bmp
                    cachedBgKey = key
                }
                canvas.drawBitmap(bmp, b.left.toFloat(), b.top.toFloat(), null)
            }
            override fun setAlpha(alpha: Int) { raw.alpha = alpha }
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { raw.colorFilter = colorFilter }
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = raw.opacity
        }
    }

    private fun dp(value: Float): Int = KoraKeyTheme.dp(this, value)
}
