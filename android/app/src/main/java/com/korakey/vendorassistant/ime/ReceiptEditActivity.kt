package com.korakey.vendorassistant.ime

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class ReceiptEditActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode") ?: "add_item" // add_item | edit_brand

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#111827"))
            setPadding(48, 96, 48, 48)
        }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun makeLabel(text: String) = TextView(this).apply {
            this.text = text
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#9CA3AF"))
            setPadding(0, 24, 0, 8)
        }

        fun makeInput(initial: String, hintText: String, numberOnly: Boolean = false) = EditText(this).apply {
            setText(initial)
            hint = hintText
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#6B7280"))
            textSize = 15f
            setPadding(32, 24, 32, 24)
            background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#1F2937"), Color.parseColor("#374151"), radiusDp = 10f)
            if (numberOnly) inputType = InputType.TYPE_CLASS_NUMBER
        }

        if (mode == "add_product" || mode == "edit_product") {
            val pid = intent.getStringExtra("productId") ?: ""
            val existing = if (mode == "edit_product") KoraKeyPrefs.getProducts(this).find { it.id == pid } else null
            var selCat = existing?.category ?: "Bags"
            var selAvail = existing?.availability ?: "In Stock"

            col.addView(TextView(this).apply {
                text = if (existing != null) "Edit Product" else "Add New Product"
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            col.addView(makeLabel("Product Name"))
            val nameEt = makeInput(existing?.name ?: "", "e.g. Classic Leather Tote")
            col.addView(nameEt)

            col.addView(makeLabel("Price (₦)"))
            val priceEt = makeInput(existing?.priceNaira?.toString() ?: "", "e.g. 25000", numberOnly = true)
            col.addView(priceEt)

            col.addView(makeLabel("Category"))
            val catRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val catBtns = mutableListOf<Pair<String, TextView>>()
            for (c in listOf("Bags", "Accessories", "Footwear", "Electronics", "Fabrics")) {
                val tv = TextView(this).apply {
                    text = c
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setPadding(16, 18, 16, 18)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
                }
                catBtns.add(c to tv)
                catRow.addView(tv)
            }
            fun refreshCats() {
                for ((c, tv) in catBtns) {
                    tv.background = KoraKeyTheme.roundedBox(
                        this@ReceiptEditActivity,
                        if (c == selCat) Color.parseColor("#25C16F") else Color.parseColor("#1F2937"),
                        Color.parseColor("#374151"),
                        radiusDp = 8f
                    )
                }
            }
            for ((c, tv) in catBtns) tv.setOnClickListener { selCat = c; refreshCats() }
            refreshCats()
            col.addView(catRow)

            col.addView(makeLabel("Availability"))
            val avRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val avBtns = mutableListOf<Pair<String, TextView>>()
            for (a in listOf("In Stock", "Low Stock", "Out of Stock")) {
                val tv = TextView(this).apply {
                    text = a
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setPadding(16, 18, 16, 18)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
                }
                avBtns.add(a to tv)
                avRow.addView(tv)
            }
            fun refreshAvs() {
                for ((a, tv) in avBtns) {
                    tv.background = KoraKeyTheme.roundedBox(
                        this@ReceiptEditActivity,
                        if (a == selAvail) Color.parseColor("#2563EB") else Color.parseColor("#1F2937"),
                        Color.parseColor("#374151"),
                        radiusDp = 8f
                    )
                }
            }
            for ((a, tv) in avBtns) tv.setOnClickListener { selAvail = a; refreshAvs() }
            refreshAvs()
            col.addView(avRow)

            col.addView(makeLabel("Description"))
            val descEt = makeInput(existing?.description ?: "", "Product details, sizes, colors...").apply {
                minLines = 3
                gravity = Gravity.TOP or Gravity.START
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            col.addView(descEt)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 40, 0, 0)
            }
            btnRow.addView(TextView(this).apply {
                text = "Cancel"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#374151"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 16 }
                setOnClickListener { finish() }
            })
            btnRow.addView(TextView(this).apply {
                text = if (existing != null) "Save Product" else "Add Product"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#25C16F"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val pName = nameEt.text.toString().trim().ifEmpty { "New Product" }
                    val pPrice = priceEt.text.toString().trim().toIntOrNull() ?: 0
                    val pDesc = descEt.text.toString().trim().ifEmpty { "$pName available for immediate order." }
                    val list = KoraKeyPrefs.getProducts(this@ReceiptEditActivity).toMutableList()
                    val savedId = existing?.id ?: "prod-${System.currentTimeMillis()}"
                    if (existing != null) {
                        val idx = list.indexOfFirst { it.id == existing.id }
                        if (idx >= 0) {
                            list[idx] = existing.copy(
                                name = pName,
                                priceNaira = pPrice,
                                category = selCat,
                                availability = selAvail,
                                description = pDesc
                            )
                        }
                    } else {
                        list.add(0, KoraProduct(savedId, pName, pPrice, selCat, selAvail, pDesc))
                    }
                    KoraKeyPrefs.saveProducts(this@ReceiptEditActivity, list)
                    KoraKeyPrefs.setPendingSelectedProductId(this@ReceiptEditActivity, savedId)
                    finish()
                }
            })
            col.addView(btnRow)
        } else if (mode == "add_quick_reply") {
            col.addView(TextView(this).apply {
                text = "Add Quick Reply"
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            col.addView(makeLabel("Title / Shortcut"))
            val titleEt = makeInput("", "e.g. Account Details")
            col.addView(titleEt)

            col.addView(makeLabel("Message"))
            val msgEt = makeInput("", "Type the reply to send to customers...")
            col.addView(msgEt)

            col.addView(makeLabel("Category"))
            var selectedCat = "Sales"
            val cats = listOf("Sales", "Payments", "Delivery", "Customer Support")
            val catRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 8, 0, 8)
            }
            val catViews = mutableListOf<TextView>()
            fun refreshCats() {
                catViews.forEachIndexed { idx, tv ->
                    val active = cats[idx] == selectedCat
                    tv.background = KoraKeyTheme.roundedBox(
                        this@ReceiptEditActivity,
                        if (active) Color.parseColor("#25C16F") else Color.parseColor("#1F2937"),
                        radiusDp = 8f
                    )
                    tv.setTextColor(Color.WHITE)
                }
            }
            for (c in cats) {
                val tv = TextView(this).apply {
                    text = c
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(16, 16, 16, 16)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 8 }
                    setOnClickListener {
                        selectedCat = c
                        refreshCats()
                    }
                }
                catViews.add(tv)
                catRow.addView(tv)
            }
            refreshCats()
            col.addView(catRow)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 40, 0, 0)
            }
            btnRow.addView(TextView(this).apply {
                text = "Cancel"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#374151"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 16 }
                setOnClickListener { finish() }
            })
            btnRow.addView(TextView(this).apply {
                text = "Save Reply"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#25C16F"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val t = titleEt.text.toString().trim()
                    val m = msgEt.text.toString().trim()
                    if (m.isEmpty()) {
                        msgEt.error = "Please enter a reply message"
                        return@setOnClickListener
                    }
                    val existing = KoraKeyPrefs.getQuickReplies(this@ReceiptEditActivity)
                    val newReply = KoraQuickReply(
                        id = "qr-${System.currentTimeMillis()}",
                        title = t.ifEmpty { m.take(24) },
                        message = m,
                        category = selectedCat
                    )
                    KoraKeyPrefs.saveQuickReplies(this@ReceiptEditActivity, listOf(newReply) + existing)
                    KoraKeyPrefs.setPendingReturnPanel(this@ReceiptEditActivity, "quick_replies")
                    finish()
                }
            })
            col.addView(btnRow)
        } else if (mode == "edit_voice") {
            col.addView(TextView(this).apply {
                text = "Edit Voice Transcription"
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            col.addView(makeLabel("Transcription Text"))
            val voiceEt = makeInput(KoraKeyPrefs.getVoiceDraft(this), "Speak or type your message...").apply {
                minLines = 5
                gravity = Gravity.TOP or Gravity.START
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }
            col.addView(voiceEt)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 40, 0, 0)
            }
            btnRow.addView(TextView(this).apply {
                text = "Cancel"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#374151"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 16 }
                setOnClickListener { finish() }
            })
            btnRow.addView(TextView(this).apply {
                text = "Save Text"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#25C16F"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    KoraKeyPrefs.saveVoiceDraft(this@ReceiptEditActivity, voiceEt.text.toString())
                    finish()
                }
            })
            col.addView(btnRow)
        } else if (mode == "add_item") {
            col.addView(TextView(this).apply {
                text = "Add Receipt Item"
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            col.addView(makeLabel("Item Name"))
            val nameEt = makeInput("", "e.g. Ankara Tote Bag")
            col.addView(nameEt)

            col.addView(makeLabel("Unit Price (₦)"))
            val priceEt = makeInput("", "e.g. 15000", numberOnly = true)
            col.addView(priceEt)

            col.addView(makeLabel("Quantity"))
            val qtyEt = makeInput("1", "1", numberOnly = true)
            col.addView(qtyEt)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 40, 0, 0)
            }
            btnRow.addView(TextView(this).apply {
                text = "Cancel"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#374151"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 16 }
                setOnClickListener { finish() }
            })
            btnRow.addView(TextView(this).apply {
                text = "Add Item"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#25C16F"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    val n = nameEt.text.toString().trim().ifEmpty { "Custom Item" }
                    val p = priceEt.text.toString().trim().toIntOrNull() ?: 0
                    val q = maxOf(1, qtyEt.text.toString().trim().toIntOrNull() ?: 1)
                    val current = KoraKeyPrefs.getReceiptItems(this@ReceiptEditActivity).toMutableList()
                    current.add(KoraReceiptItem(n, p, q))
                    KoraKeyPrefs.saveReceiptItems(this@ReceiptEditActivity, current)
                    finish()
                }
            })
            col.addView(btnRow)
        } else {
            val brand = KoraKeyPrefs.getReceiptBrand(this)
            val cust = KoraKeyPrefs.getReceiptCustomer(this)

            col.addView(TextView(this).apply {
                text = "Customize Receipt Info"
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            })
            col.addView(makeLabel("Business Name"))
            val bizEt = makeInput(brand.businessName, "Business Name")
            col.addView(bizEt)

            col.addView(makeLabel("Tagline"))
            val tagEt = makeInput(brand.tagline, "Store tagline")
            col.addView(tagEt)

            col.addView(makeLabel("Phone Number"))
            val phoneEt = makeInput(brand.phone, "+234 ...")
            col.addView(phoneEt)

            col.addView(makeLabel("Customer Name"))
            val custEt = makeInput(cust, "Customer Name")
            col.addView(custEt)

            col.addView(makeLabel("Footer Note"))
            val footEt = makeInput(brand.footerNote, "Thank you for your patronage!")
            col.addView(footEt)

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 40, 0, 0)
            }
            btnRow.addView(TextView(this).apply {
                text = "Cancel"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#374151"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 16 }
                setOnClickListener { finish() }
            })
            btnRow.addView(TextView(this).apply {
                text = "Save"
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, 28, 0, 28)
                background = KoraKeyTheme.roundedBox(this@ReceiptEditActivity, Color.parseColor("#25C16F"), radiusDp = 10f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    KoraKeyPrefs.saveReceiptBrand(
                        this@ReceiptEditActivity,
                        brand.copy(
                            businessName = bizEt.text.toString().trim().ifEmpty { brand.businessName },
                            tagline = tagEt.text.toString().trim(),
                            phone = phoneEt.text.toString().trim(),
                            footerNote = footEt.text.toString().trim().ifEmpty { "Thank you for your patronage!" }
                        )
                    )
                    KoraKeyPrefs.saveReceiptCustomer(
                        this@ReceiptEditActivity,
                        custEt.text.toString().trim().ifEmpty { "Customer" }
                    )
                    finish()
                }
            })
            col.addView(btnRow)
        }

        root.addView(col)
        setContentView(root)
    }
}
