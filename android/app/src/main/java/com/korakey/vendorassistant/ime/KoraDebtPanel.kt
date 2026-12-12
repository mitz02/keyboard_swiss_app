package com.korakey.vendorassistant.ime

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Debt Tracker panel — list, add/edit form, delete confirmation and
 * due-date reminder (alarm) management. State lives on this instance so it
 * survives keyboard rebuilds (KoraKeyVendorPanels creates it once).
 */
class KoraDebtPanel(
    private val context: Context,
    private val onInsertText: (String) -> Unit,
    private val onBackToKeys: () -> Unit,
    private val onOpenTools: () -> Unit,
    private val onRebuild: () -> Unit,
    private val onSetInlineEdit: (EditText?) -> Unit,
    private val onRenderKeyboard: (LinearLayout, KoraPalette) -> Unit
) {

    // ---- list state ----
    private var filter = "owing" // owing | settled | all
    private var confirmDeleteId: String? = null
    private var detailId: String? = null // row tapped → detail view

    // ---- form state ----
    private var formMode: String? = null // null = list, "add" | "edit"
    private var formId: String? = null
    private var activeField: String? = null
    private var fName = ""
    private var fPhone = ""
    private var fNote = ""
    private var fTotal = ""
    private var fPaid = ""
    private var fDueMillis: Long? = null
    private var fAlarm = true
    private var formError: String? = null

    // =====================================================================
    // Entry point
    // =====================================================================
    fun render(body: LinearLayout, palette: KoraPalette) {
        val form = formMode
        when {
            form != null -> renderForm(body, palette, form)
            detailId != null -> renderDetail(body, palette)
            else -> renderList(body, palette)
        }
    }

    // =====================================================================
    // LIST
    // =====================================================================
    private fun renderList(body: LinearLayout, palette: KoraPalette) {
        activeField = null
        onSetInlineEdit(null)
        DebtAlarmScheduler.rescheduleAll(context)

        body.addView(
            KoraKeyTheme.makeModalHeader(
                context = context,
                title = "Debt Tracker",
                palette = palette,
                onKeysClick = onBackToKeys,
                onToolsClick = onOpenTools,
                onCloseClick = onBackToKeys
            )
        )

        val debts = KoraKeyPrefs.getDebts(context)
        val owing = debts.filter { !it.isSettled }
        val settledCount = debts.size - owing.size
        val overdueCount = owing.count { d ->
            d.dueDateMillis != null && daysUntil(d.dueDateMillis!!) < 0
        }
        val outstanding = debts.sumOf { it.balanceNaira }

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isFillViewport = true
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(14f))
        }

        // --- summary card ---
        col.addView(summaryCard(palette, outstanding, owing.size, overdueCount))
        col.addView(spacer(8f))

        // --- notifications blocked banner ---
        if (DebtAlarmScheduler.remindersBlocked(context)) {
            col.addView(banner(palette))
            col.addView(spacer(8f))
        }

        // --- filter chips ---
        col.addView(
            chipRow(
                palette,
                listOf(
                    "owing" to "Owing (${owing.size})",
                    "settled" to "Settled ($settledCount)",
                    "all" to "All (${debts.size})"
                ),
                filter
            ) { id ->
                filter = id
                confirmDeleteId = null
                onRebuild()
            }
        )
        col.addView(spacer(6f))

        // --- table ---
        val visible = when (filter) {
            "owing" -> owing
            "settled" -> debts.filter { it.isSettled }
            else -> debts
        }

        if (visible.isEmpty()) {
            col.addView(emptyState(palette, debts.isEmpty()))
        } else {
            col.addView(debtTable(palette, visible))
            col.addView(TextView(context).apply {
                text = "Tap a row to view full details"
                textSize = 10.5f
                setTextColor(palette.textMuted)
                gravity = Gravity.CENTER
                setPadding(0, dp(7f), 0, 0)
            })
        }

        scroll.addView(col)
        body.addView(scroll)

        // --- fixed footer: Add Debt ---
        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12f), dp(8f), dp(12f), dp(12f))
            setBackgroundColor(palette.toolbarBg)
        }
        footer.addView(actionButton(palette, "+  Add Debt", primary = true) {
            openForm("add", null)
        })
        body.addView(footer)
    }

    private fun summaryCard(palette: KoraPalette, outstanding: Int, owingN: Int, overdueN: Int): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12f), dp(11f), dp(12f), dp(11f))
            background = KoraKeyTheme.roundedBox(context, palette.accentSoft, palette.accent, radiusDp = 12f)
        }
        fun stat(label: String, value: String, valueColor: Int, weight: Float = 1f) {
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
            }
            cell.addView(TextView(context).apply {
                text = label
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.textSecondary)
            })
            cell.addView(TextView(context).apply {
                text = value
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(valueColor)
                setPadding(0, dp(2f), 0, 0)
            })
            card.addView(cell)
        }
        stat("OUTSTANDING", naira(outstanding), palette.keyText, 1.4f)
        stat("OWING", owingN.toString(), palette.accent)
        stat("OVERDUE", overdueN.toString(), if (overdueN > 0) palette.danger else palette.textMuted)
        return card
    }

    private fun banner(palette: KoraPalette): View {
        return TextView(context).apply {
            text = KoraIcons.spanned(context, "x-circle", "  Reminders blocked — tap to enable", 13f)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.danger)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            background = KoraKeyTheme.roundedBox(
                context,
                KoraKeyTheme.withAlpha(palette.danger, 36),
                palette.danger,
                radiusDp = 10f
            )
            setOnClickListener {
                context.startActivity(
                    Intent(context, DebtNotificationPermissionActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun emptyState(palette: KoraPalette, noRecords: Boolean): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16f), dp(36f), dp(16f), dp(36f))
        }
        box.addView(TextView(context).apply {
            text = KoraIcons.glyph(if (noRecords) "cash-coin" else "search")
            textSize = 1f
            typeface = KoraIcons.typeface(context)
            setTextColor(palette.accent)
            gravity = Gravity.CENTER
            // draw icon large via span
            text = KoraIcons.spanned(context, if (noRecords) "cash-coin" else "search", "", 30f)
        })
        box.addView(TextView(context).apply {
            text = if (noRecords) "No debts yet" else "Nothing here"
            textSize = 14.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            gravity = Gravity.CENTER
            setPadding(0, dp(10f), 0, 0)
        })
        box.addView(TextView(context).apply {
            text = if (noRecords)
                "Record a credit sale to track who owes you,\nwhen it's due, and get reminders."
            else
                "Try another filter."
            textSize = 12f
            setTextColor(palette.textMuted)
            gravity = Gravity.CENTER
            setPadding(0, dp(4f), 0, 0)
        })
        return box
    }

    // =====================================================================
    // LIST (table)
    // =====================================================================
    private fun debtTable(palette: KoraPalette, debts: List<KoraDebt>): View {
        val table = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 10f)
            clipToOutline = true
        }

        table.addView(tableCellRow(palette, header = true).apply {
            addView(tableCell("CUSTOMER", 1f, Gravity.START, palette, true))
            addView(tableCell("OWED", 0f, Gravity.END, palette, true, fixedWidthDp = 84f))
            addView(tableCell("DUE", 0f, Gravity.END, palette, true, fixedWidthDp = 66f))
        })

        for ((i, debt) in debts.withIndex()) {
            if (i > 0) {
                table.addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)
                    ).apply { marginStart = dp(10f); marginEnd = dp(10f) }
                    setBackgroundColor(palette.border)
                })
            }
            val settled = debt.isSettled
            val days = debt.dueDateMillis?.let { daysUntil(it) }
            val amountColor = when {
                settled -> palette.accent
                days != null && days < 0 -> palette.danger
                else -> palette.keyText
            }
            val (dueText, dueColor) = dueCell(palette, debt, days)
            table.addView(tableCellRow(palette).apply {
                addView(tableCell(debt.customerName, 1f, Gravity.START, palette, false).apply {
                    setTextColor(palette.keyText)
                    textSize = 12.5f
                })
                addView(
                    tableCell(
                        if (settled) naira(0) else naira(debt.balanceNaira),
                        0f, Gravity.END, palette, false, fixedWidthDp = 84f
                    ).apply {
                        setTextColor(amountColor)
                        textSize = 12f
                        typeface = Typeface.DEFAULT_BOLD
                    }
                )
                addView(
                    tableCell(dueText, 0f, Gravity.END, palette, false, fixedWidthDp = 66f).apply {
                        setTextColor(dueColor)
                        textSize = 11.5f
                        typeface = Typeface.DEFAULT_BOLD
                    }
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    detailId = debt.id
                    confirmDeleteId = null
                    onRebuild()
                }
            })
        }
        return table
    }

    private fun tableCellRow(palette: KoraPalette, header: Boolean = false): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val vPad = if (header) dp(6f) else dp(9f)
            setPadding(dp(10f), vPad, dp(10f), vPad)
            if (header) setBackgroundColor(palette.keyModifierBg)
        }

    private fun tableCell(
        text: String,
        weight: Float,
        cellGravity: Int,
        palette: KoraPalette,
        header: Boolean,
        fixedWidthDp: Float = 0f
    ): TextView = TextView(context).apply {
        this.text = text
        textSize = if (header) 9.5f else 11.5f
        typeface = Typeface.DEFAULT_BOLD
        gravity = cellGravity
        setTextColor(if (header) palette.textSecondary else palette.keyText)
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        layoutParams = if (fixedWidthDp > 0f) {
            LinearLayout.LayoutParams(dp(fixedWidthDp), ViewGroup.LayoutParams.WRAP_CONTENT)
        } else {
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight)
        }
    }

    private fun dueCell(palette: KoraPalette, debt: KoraDebt, days: Long?): Pair<String, Int> = when {
        debt.isSettled -> "✓" to palette.accent
        debt.dueDateMillis == null -> "—" to palette.textMuted
        days != null && days < 0 -> "${-days}d late" to palette.danger
        days == 0L -> "Today" to Color.parseColor("#F59E0B")
        else -> "${days}d" to palette.textSecondary
    }

    // =====================================================================
    // DETAIL (tap a table row)
    // =====================================================================
    private fun renderDetail(body: LinearLayout, palette: KoraPalette) {
        activeField = null
        onSetInlineEdit(null)
        val debt = KoraKeyPrefs.getDebts(context).find { it.id == detailId }
        if (debt == null) {
            detailId = null
            renderList(body, palette)
            return
        }

        // --- header ---
        body.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.toolbarBg)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            addView(headerIcon(palette, "←") {
                detailId = null
                confirmDeleteId = null
                onRebuild()
            })
            addView(TextView(context).apply {
                text = "Debt Details"
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.keyText)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(headerIcon(palette, "✕") { onBackToKeys() })
        })

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isFillViewport = true
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(14f))
        }

        if (DebtAlarmScheduler.remindersBlocked(context)) {
            col.addView(banner(palette))
            col.addView(spacer(8f))
        }

        val settled = debt.isSettled
        val due = debt.dueDateMillis
        val days = due?.let { daysUntil(it) }
        val status = dueStatus(debt, days)
        val balanceColor = status.second

        // --- identity card ---
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14f), dp(13f), dp(14f), dp(13f))
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
        }
        card.addView(TextView(context).apply {
            text = debt.customerName
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.keyText)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        card.addView(TextView(context).apply {
            text = if (settled) "Settled ✓" else naira(debt.balanceNaira)
            textSize = if (settled) 20f else 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(balanceColor)
            setPadding(0, dp(3f), 0, 0)
        })

        // status + alarm chips
        val chips = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9f), 0, 0)
        }
        chips.addView(chipView(palette, status.first, status.second, status.third))
        val alarmOn = debt.alarmEnabled && due != null && !settled
        chips.addView(spacer(6f))
        chips.addView(
            chipView(palette, if (alarmOn) "🔔 Reminder on" else "🔕 Reminder off",
                palette.textSecondary, palette.inputBg).apply {
                setOnClickListener {
                    if (due == null) openForm("edit", debt.id) else toggleAlarm(debt)
                }
            })
        card.addView(chips)

        if (debt.phone.isNotBlank()) {
            card.addView(TextView(context).apply {
                text = "📱  ${debt.phone}"
                textSize = 12f
                setTextColor(palette.textSecondary)
                setPadding(0, dp(8f), 0, 0)
            })
        }
        if (debt.itemNote.isNotBlank()) {
            card.addView(TextView(context).apply {
                text = debt.itemNote
                textSize = 12f
                setTextColor(palette.textSecondary)
                setPadding(0, dp(3f), 0, 0)
            })
        }

        if (debt.totalNaira > 0) {
            val frac = debt.paidNaira.toFloat() / debt.totalNaira.toFloat()
            card.addView(
                ProgressBarView(context, frac, palette.accent, palette.inputBg).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(6f)
                    ).apply { topMargin = dp(11f); bottomMargin = dp(5f) }
                }
            )
            card.addView(TextView(context).apply {
                text = "Paid ${naira(debt.paidNaira)} of ${naira(debt.totalNaira)}"
                textSize = 11f
                setTextColor(palette.textMuted)
            })
        }
        col.addView(card)
        col.addView(spacer(10f))

        // --- info rows ---
        val info = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = KoraKeyTheme.roundedBox(context, palette.cardBg, palette.border, radiusDp = 12f)
        }
        infoRow(info, palette, "TOTAL", naira(debt.totalNaira), palette.keyText)
        infoDivider(info, palette)
        infoRow(info, palette, "DEPOSIT PAID", naira(debt.paidNaira), palette.keyText)
        infoDivider(info, palette)
        infoRow(info, palette, "BALANCE", naira(debt.balanceNaira), balanceColor)
        infoDivider(info, palette)
        infoRow(
            info, palette, "DUE DATE",
            due?.let { SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(it) } ?: "Not set",
            if (due != null) palette.keyText else palette.textMuted,
            onClick = { openForm("edit", debt.id) }
        )
        infoDivider(info, palette)
        val reminderValue = when {
            settled -> "—"
            alarmOn -> "🔔 9:00 AM on due day"
            else -> "🔕 Off"
        }
        infoRow(
            info, palette, "REMINDER", reminderValue,
            if (alarmOn) palette.accent else palette.textMuted,
            onClick = if (settled) null else ({
                if (due == null) openForm("edit", debt.id) else toggleAlarm(debt)
            })
        )
        if (debt.createdAt > 0) {
            infoDivider(info, palette)
            infoRow(
                info, palette, "ADDED",
                SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(debt.createdAt),
                palette.textMuted
            )
        }
        col.addView(info)
        col.addView(spacer(12f))

        // --- actions ---
        val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(
            actionButton(palette, "Edit", icon = "pencil-fill", primary = false) {
                openForm("edit", debt.id)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = dp(6f)
                }
            }
        )
        if (!settled) {
            actions.addView(
                actionButton(palette, "Remind", primary = true) {
                    sendReminder(debt)
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
        }
        col.addView(actions)
        col.addView(spacer(8f))

        if (confirmDeleteId == debt.id) {
            val confirm = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            confirm.addView(TextView(context).apply {
                text = "Delete this record?"
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.danger)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            confirm.addView(actionButton(palette, "Cancel", primary = false) {
                confirmDeleteId = null
                onRebuild()
            }.apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6f) })
            confirm.addView(actionButton(palette, "Delete", primary = true, danger = true) {
                deleteDebt(debt.id)
            })
            col.addView(confirm)
        } else {
            col.addView(actionButton(palette, "Delete Record", icon = "trash3", primary = false, danger = true) {
                confirmDeleteId = debt.id
                onRebuild()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                )
            })
        }

        scroll.addView(col)
        body.addView(scroll)
    }

    private fun headerIcon(palette: KoraPalette, label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            background = KoraKeyTheme.roundedBox(
                context, palette.keyModifierBg, palette.border,
                radiusDp = 9f, rippleColor = palette.keyPressedBg
            )
            layoutParams = LinearLayout.LayoutParams(dp(34f), dp(34f))
            setOnClickListener { onClick() }
        }

    private fun infoRow(
        parent: LinearLayout,
        palette: KoraPalette,
        label: String,
        value: String,
        valueColor: Int,
        onClick: (() -> Unit)? = null
    ) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(9f), dp(12f), dp(9f))
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
        }
        row.addView(TextView(context).apply {
            text = label
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textSecondary)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(context).apply {
            text = value
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(valueColor)
            gravity = Gravity.END
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        parent.addView(row)
    }

    private fun infoDivider(parent: LinearLayout, palette: KoraPalette) {
        parent.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)
            ).apply { marginStart = dp(12f); marginEnd = dp(12f) }
            setBackgroundColor(palette.border)
        })
    }

    // =====================================================================
    // FORM (add / edit)
    // =====================================================================
    private fun renderForm(body: LinearLayout, palette: KoraPalette, mode: String) {
        body.addView(formHeader(palette, if (mode == "edit") "Edit Debt" else "New Credit Sale"))

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isFillViewport = true
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12f), dp(8f), dp(12f), dp(12f))
        }

        addField(col, palette, "name", "CUSTOMER NAME *", fName, "e.g. Amina Bello",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS) { fName = it }

        addField(col, palette, "phone", "PHONE NUMBER", fPhone, "e.g. 0803 123 4567",
            InputType.TYPE_CLASS_PHONE) { fPhone = it }

        addField(col, palette, "note", "ITEM(S) ON CREDIT", fNote, "e.g. Ankara Tote Bag",
            InputType.TYPE_CLASS_TEXT) { fNote = it }

        // Total + Paid side by side
        val moneyRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4f), 0, 0)
        }
        val totalCell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6f)
            }
        }
        addField(totalCell, palette, "total", "TOTAL (₦) *", fTotal, "0",
            InputType.TYPE_CLASS_NUMBER) { fTotal = it }
        val paidCell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        addField(paidCell, palette, "paid", "DEPOSIT PAID (₦)", fPaid, "0",
            InputType.TYPE_CLASS_NUMBER) { fPaid = it }
        moneyRow.addView(totalCell)
        moneyRow.addView(paidCell)
        col.addView(moneyRow)

        // Due date chips
        col.addView(sectionLabel(palette, "DUE DATE  (for reminders)"))
        col.addView(dueChips(palette))
        if (fDueMillis != null) {
            col.addView(TextView(context).apply {
                text = "📅  Due " +
                    SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(fDueMillis!!) +
                    "  •  reminder at 9:00 AM"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.accent)
                setPadding(0, dp(7f), 0, 0)
            })
        }

        // Alarm toggle
        col.addView(spacer(8f))
        col.addView(TextView(context).apply {
            text = if (fAlarm) "🔔  Due-date reminder ON" else "🔕  Due-date reminder OFF"
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (fAlarm) palette.accent else palette.textMuted)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            background = KoraKeyTheme.roundedBox(
                context,
                if (fAlarm) palette.accentSoft else palette.cardBg,
                if (fAlarm) palette.accent else palette.border,
                radiusDp = 10f
            )
            alpha = if (fDueMillis == null) 0.55f else 1f
            setOnClickListener {
                fAlarm = !fAlarm
                onRebuild()
            }
        })
        if (fDueMillis == null) {
            col.addView(TextView(context).apply {
                text = "Pick a due date above to activate the reminder."
                textSize = 10.5f
                setTextColor(palette.textMuted)
                setPadding(0, dp(5f), 0, 0)
            })
        }

        // Error
        formError?.let { msg ->
            col.addView(TextView(context).apply {
                text = msg
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.danger)
                setPadding(0, dp(10f), 0, 0)
            })
        }

        // Save
        col.addView(spacer(12f))
        col.addView(actionButton(palette, if (mode == "edit") "Save Changes" else "Save Credit Record", primary = true) {
            saveForm()
        })

        scroll.addView(col)
        body.addView(scroll)

        // Keyboard for the focused field (catalogue/pay pattern)
        if (activeField != null) {
            val kbd = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(palette.keyboardBg)
            }
            onRenderKeyboard(kbd, palette)
            body.addView(kbd)
        }
    }

    private fun formHeader(palette: KoraPalette, title: String): LinearLayout {
        fun iconBtn(label: String, onClick: () -> Unit): TextView = TextView(context).apply {
            text = label
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(palette.keyText)
            background = KoraKeyTheme.roundedBox(
                context, palette.keyModifierBg, palette.border,
                radiusDp = 9f, rippleColor = palette.keyPressedBg
            )
            layoutParams = LinearLayout.LayoutParams(dp(34f), dp(34f))
            setOnClickListener { onClick() }
        }
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(palette.toolbarBg)
            setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
            addView(iconBtn("←") { closeForm() })
            addView(TextView(context).apply {
                text = title
                textSize = 14.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.keyText)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(iconBtn("✕") { onBackToKeys() })
        }
    }

    private fun addField(
        col: LinearLayout,
        palette: KoraPalette,
        key: String,
        label: String,
        value: String,
        hint: String,
        inputType: Int,
        onUpdate: (String) -> Unit
    ) {
        col.addView(TextView(context).apply {
            text = label
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textSecondary)
            setPadding(0, dp(6f), 0, dp(3f))
        })
        val focused = activeField == key
        val numeric = (inputType and InputType.TYPE_CLASS_NUMBER) != 0
        val et = EditText(context).apply {
            setText(value)
            setSelection(value.length)
            this.hint = hint
            this.inputType = inputType
            textSize = 13.5f
            setTextColor(palette.keyText)
            setHintTextColor(palette.textMuted)
            setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
            background = KoraKeyTheme.roundedBox(
                context,
                palette.inputBg,
                if (focused) palette.accent else palette.border,
                borderWidthDp = if (focused) 1.5f else 1f,
                radiusDp = 10f
            )
            isFocusable = false
            isFocusableInTouchMode = false
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val v = s?.toString() ?: ""
                    if (numeric) {
                        val digits = v.filter { it.isDigit() }
                        if (digits != v) {
                            setText(digits)
                            setSelection(digits.length)
                        }
                        onUpdate(digits)
                    } else {
                        onUpdate(v)
                    }
                }
            })
        }
        et.setOnClickListener {
            activeField = key
            onSetInlineEdit(et)
            onRebuild()
        }
        if (focused) onSetInlineEdit(et)
        col.addView(et)
    }

    private fun dueChips(palette: KoraPalette): LinearLayout {
        val today = startOfDay(System.currentTimeMillis())
        val options = listOf(
            "Today" to today,
            "In 3 days" to today + 3 * DAY,
            "In 7 days" to today + 7 * DAY,
            "In 14 days" to today + 14 * DAY,
            "None" to null
        )
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        for ((label, millis) in options) {
            val active = fDueMillis == millis
            row.addView(TextView(context).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) palette.accentText else palette.keyText)
                setPadding(dp(9f), dp(7f), dp(9f), dp(7f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) palette.accent else palette.cardBg,
                    if (active) palette.accent else palette.border,
                    radiusDp = 9f
                )
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = dp(5f) }
                setOnClickListener {
                    fDueMillis = millis
                    onRebuild()
                }
            })
        }
        return row
    }

    // =====================================================================
    // Actions
    // =====================================================================
    private fun openForm(mode: String, debtId: String?) {
        formMode = mode
        formId = debtId
        activeField = null
        formError = null
        confirmDeleteId = null
        if (mode == "edit" && debtId != null) {
            val d = KoraKeyPrefs.getDebts(context).find { it.id == debtId }
            if (d != null) {
                fName = d.customerName
                fPhone = d.phone
                fNote = d.itemNote
                fTotal = d.totalNaira.toString()
                fPaid = d.paidNaira.toString()
                fDueMillis = d.dueDateMillis
                fAlarm = d.alarmEnabled
            }
        } else {
            fName = ""
            fPhone = ""
            fNote = ""
            fTotal = ""
            fPaid = ""
            fDueMillis = null
            fAlarm = true
        }
        onSetInlineEdit(null)
        onRebuild()
    }

    private fun closeForm() {
        val returnTo = formId
        formMode = null
        formId = null
        formError = null
        activeField = null
        // Cancel/save of an edit returns to that debt's detail view
        if (returnTo != null && KoraKeyPrefs.getDebts(context).any { it.id == returnTo }) {
            detailId = returnTo
        }
        onSetInlineEdit(null)
        onRebuild()
    }

    private fun saveForm() {
        val name = fName.trim()
        if (name.isEmpty()) {
            formError = "Customer name is required."
            onRebuild()
            return
        }
        val total = fTotal.filter { it.isDigit() }.toIntOrNull() ?: 0
        if (total <= 0) {
            formError = "Enter the total amount owed."
            onRebuild()
            return
        }
        val paid = (fPaid.filter { it.isDigit() }.toIntOrNull() ?: 0).coerceAtMost(total)
        if (paid > total) {
            formError = "Deposit paid cannot exceed the total."
            onRebuild()
            return
        }

        val now = System.currentTimeMillis()
        val list = KoraKeyPrefs.getDebts(context).toMutableList()
        val existing = formId?.let { id -> list.find { it.id == id } }
        val debt = if (existing != null) {
            existing.copy(
                customerName = name,
                phone = fPhone.trim(),
                itemNote = fNote.trim(),
                totalNaira = total,
                paidNaira = paid,
                dueDateMillis = fDueMillis,
                alarmEnabled = fAlarm,
                updatedAt = now
            )
        } else {
            KoraDebt(
                id = "debt-$now",
                customerName = name,
                phone = fPhone.trim(),
                itemNote = fNote.trim(),
                totalNaira = total,
                paidNaira = paid,
                dueDateMillis = fDueMillis,
                alarmEnabled = fAlarm,
                createdAt = now,
                updatedAt = now
            )
        }

        if (existing != null) {
            val idx = list.indexOfFirst { it.id == debt.id }
            if (idx >= 0) list[idx] = debt
        } else {
            list.add(0, debt)
        }
        KoraKeyPrefs.saveDebts(context, list)
        DebtAlarmScheduler.schedule(context, debt)
        closeForm()
    }

    private fun deleteDebt(debtId: String) {
        val list = KoraKeyPrefs.getDebts(context).filterNot { it.id == debtId }
        KoraKeyPrefs.saveDebts(context, list)
        DebtAlarmScheduler.cancel(context, debtId)
        confirmDeleteId = null
        if (detailId == debtId) detailId = null
        onRebuild()
    }

    private fun toggleAlarm(debt: KoraDebt) {
        val updated = debt.copy(alarmEnabled = !debt.alarmEnabled, updatedAt = System.currentTimeMillis())
        val list = KoraKeyPrefs.getDebts(context).toMutableList()
        val idx = list.indexOfFirst { it.id == debt.id }
        if (idx >= 0) list[idx] = updated
        KoraKeyPrefs.saveDebts(context, list)
        if (updated.alarmEnabled) DebtAlarmScheduler.schedule(context, updated)
        else DebtAlarmScheduler.cancel(context, updated.id)
        onRebuild()
    }

    private fun sendReminder(debt: KoraDebt) {
        val balance = naira(debt.balanceNaira)
        val what = debt.itemNote.ifBlank { "your recent purchase" }
        val dueBit = when (val d = debt.dueDateMillis?.let { daysUntil(it) }) {
            null -> ""
            0L -> ", due today"
            else -> if (d < 0) ", overdue by ${-d} day(s)" else ", due in $d day(s)"
        }
        onInsertText(
            "Hello ${debt.customerName} 👋, a gentle reminder about your pending balance of $balance for $what$dueBit. Thank you! 🙏"
        )
    }

    // =====================================================================
    // Helpers
    // =====================================================================
    private fun dp(v: Float): Int = KoraKeyTheme.dp(context, v)

    private fun naira(amount: Int): String =
        "₦" + NumberFormat.getNumberInstance(Locale.US).format(amount)

    private fun spacer(dpValue: Float): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(dpValue)
        )
    }

    private fun sectionLabel(palette: KoraPalette, text: String): TextView =
        TextView(context).apply {
            this.text = text
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.textSecondary)
            setPadding(0, dp(10f), 0, dp(4f))
        }

    private fun chipRow(
        palette: KoraPalette,
        items: List<Pair<String, String>>,
        selected: String,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        for ((id, label) in items) {
            val active = id == selected
            row.addView(TextView(context).apply {
                text = label
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (active) palette.accentText else palette.textSecondary)
                setPadding(dp(11f), dp(6f), dp(11f), dp(6f))
                background = KoraKeyTheme.roundedBox(
                    context,
                    if (active) palette.accent else palette.cardBg,
                    if (active) palette.accent else palette.border,
                    radiusDp = 14f
                )
                layoutParams = LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                ).apply { marginEnd = dp(6f) }
                setOnClickListener { onSelect(id) }
            })
        }
        return row
    }

    private fun chipView(palette: KoraPalette, text: String, fg: Int, bg: Int): TextView =
        TextView(context).apply {
            this.text = text
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(fg)
            setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
            background = KoraKeyTheme.roundedBox(context, bg, Color.TRANSPARENT, radiusDp = 10f)
        }

    private fun actionButton(
        palette: KoraPalette,
        label: String,
        primary: Boolean,
        danger: Boolean = false,
        icon: String? = null,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = if (icon != null) KoraIcons.spanned(context, icon, "  $label", 12f) else label
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        val fg: Int
        val bg: Int
        val border: Int
        when {
            danger -> {
                fg = palette.danger
                bg = Color.TRANSPARENT
                border = KoraKeyTheme.withAlpha(palette.danger, 90)
            }
            primary -> {
                fg = palette.accentText
                bg = palette.accent
                border = Color.TRANSPARENT
            }
            else -> {
                fg = palette.keyText
                bg = palette.cardBg
                border = palette.border
            }
        }
        setTextColor(fg)
        setPadding(dp(12f), dp(8f), dp(12f), dp(8f))
        background = KoraKeyTheme.roundedBox(context, bg, border, radiusDp = 9f, rippleColor = palette.keyPressedBg)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setOnClickListener { onClick() }
    }

    private fun dueStatus(debt: KoraDebt, days: Long?): Triple<String, Int, Int> {
        val palette = KoraKeyTheme.paletteFor(currentTheme())
        return when {
            debt.isSettled -> Triple("Settled", palette.accent, palette.accentSoft)
            debt.dueDateMillis == null -> Triple("No due date", palette.textMuted, palette.inputBg)
            days != null && days < 0 -> Triple(
                "Overdue ${-days}d", palette.danger, KoraKeyTheme.withAlpha(palette.danger, 36)
            )
            days == 0L -> Triple("Due today", Color.parseColor("#F59E0B"), Color.parseColor("#30F59E0B"))
            else -> Triple("Due in ${days}d", palette.textSecondary, palette.inputBg)
        }
    }

    private fun currentTheme(): String = try {
        KoraKeyPrefs.getSettings(context).theme
    } catch (_: Exception) {
        "dark"
    }

    private fun startOfDay(millis: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** Days from today until the due day: negative = overdue, 0 = due today. */
    private fun daysUntil(dueMillis: Long): Long =
        (startOfDay(dueMillis) - startOfDay(System.currentTimeMillis())) / DAY

    companion object {
        private const val DAY = 86_400_000L
    }
}

/** Rounded horizontal progress bar for paid/total ratio. */
private class ProgressBarView(
    context: Context,
    private val fraction: Float,
    private val fillColor: Int,
    private val trackColor: Int
) : View(context) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = trackColor
        style = Paint.Style.FILL
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val w = width.toFloat()
        val r = h / 2f
        canvas.drawRoundRect(0f, 0f, w, h, r, r, trackPaint)
        val fillW = (w * fraction.coerceIn(0f, 1f))
        if (fillW > 0f) canvas.drawRoundRect(0f, 0f, fillW, h, r, r, fillPaint)
    }
}
