package com.korakey.vendorassistant.ime

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class KoraKeySettingsData(
    val theme: String = "dark",
    val keyboardFont: String = "default",
    val keySound: Boolean = true,
    val vibration: Boolean = true,
    val showNumberRow: Boolean = false,
    val keyboardHeight: String = "standard",
    val showKeyBorders: Boolean = true,
    val showSuggestions: Boolean = true,
    val keyEffects: String = "auto",
    val personalDictionary: List<String> = listOf("Ankara", "Lekki", "Abuja", "Opay", "Moniepoint", "₦")
)

/** A real credit alert shown in the keyboard's Messages panel. */
data class KoraAlertMessage(
    val id: String,
    val sender: String,
    val amountText: String? = null,
    val body: String,
    val time: String,
    var unread: Boolean = true
)

/** The signed-in vendor's Supabase session, mirrored for the native keyboard poller. */
data class KoraPaymentSession(
    val vendorId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val supabaseUrl: String = "",
    val anonKey: String = "",
    val updatedAt: Long = 0L
) {
    val isUsable: Boolean
        get() = vendorId.isNotBlank() && accessToken.isNotBlank() &&
            supabaseUrl.isNotBlank() && anonKey.isNotBlank()
}

data class KoraProduct(
    val id: String,
    val name: String,
    val priceNaira: Int,
    val category: String,
    val availability: String,
    val description: String,
    val imageUri: String = ""
)

data class KoraQuickReply(
    val id: String,
    val title: String,
    val message: String,
    val category: String
)

/** A customer credit-sale (debt) record. [dueDateMillis] is epoch ms of the due day (local), null = no due date. */
data class KoraDebt(
    val id: String,
    val customerName: String,
    val phone: String = "",
    val itemNote: String = "",
    val totalNaira: Int = 0,
    val paidNaira: Int = 0,
    val dueDateMillis: Long? = null,
    val alarmEnabled: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val balanceNaira: Int get() = (totalNaira - paidNaira).coerceAtLeast(0)
    val isSettled: Boolean get() = balanceNaira <= 0
}

data class KoraReceiptBrand(
    val businessName: String = "KoraGlow Ventures",
    val tagline: String = "Lagos Fashion & Lifestyle Store",
    val phone: String = "+234 803 456 7890",
    val footerNote: String = "Thank you for your patronage!",
    val accentHex: String = "#7C3AED",
    val logoPath: String = ""
)

data class KoraReceiptItem(
    val name: String,
    val unitPriceNaira: Int,
    val qty: Int = 1
)

data class KoraFlyerData(
    val productId: String = "prod-1",
    val badge: String = "LIMITED OFFER",
    val headline: String = "Elevate Your Everyday Style",
    val productName: String = "Premium Leather Handbag",
    val priceNaira: Int = 35000,
    val oldPriceNaira: Int = 45000,
    val promoText: String = "Handcrafted full-grain leather with detachable strap. Fast nationwide delivery!",
    val ctaText: String = "DM or Call +234 803 456 7890 to Order",
    val template: String = "luxe_dark",
    val fontStyle: String = "modern",
    val accentHex: String = "#25C16F",
    val showOldPrice: Boolean = true,
    val showDeliveryBadge: Boolean = true,
    val photoPath: String = ""
)

object KoraKeyPrefs {
    private const val PREFS_NAME = "korakey_shared_prefs"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_PRODUCTS = "products_json"
    private const val KEY_QUICK_REPLIES = "quick_replies_json"
    private const val KEY_DEBTS = "debts_json"
    private const val KEY_RECEIPT_BRAND = "receipt_brand_json"
    private const val KEY_RECEIPT_ITEMS = "receipt_items_json"
    private const val KEY_RECEIPT_CUSTOMER = "receipt_customer"
    private const val KEY_RECEIPT_TEMPLATE = "receipt_template"
    private const val KEY_PENDING_PANEL = "pending_return_panel"
    private const val KEY_PENDING_PROD_ID = "pending_selected_prod_id"
    private const val KEY_VOICE_DRAFT = "voice_draft_text"
    private const val KEY_FLYER_DATA = "flyer_data_json"
    private const val KEY_ALERTS = "incoming_alerts_json"
    private const val KEY_SEEN_PAYMENT_REF = "seen_payment_ref"
    private const val KEY_PAYMENT_SESSION = "payment_session_json"

    private fun prefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getSettings(context: Context): KoraKeySettingsData {
        val raw = prefs(context).getString(KEY_SETTINGS, null) ?: return KoraKeySettingsData()
        return try {
            val obj = JSONObject(raw)
            val dictArr = obj.optJSONArray("personalDictionary")
            val dict = mutableListOf<String>()
            if (dictArr != null) {
                for (i in 0 until dictArr.length()) {
                    dict.add(dictArr.optString(i))
                }
            }
            KoraKeySettingsData(
                theme = obj.optString("theme", "dark"),
                keyboardFont = obj.optString("keyboardFont", "default"),
                keySound = obj.optBoolean("keySound", true),
                vibration = obj.optBoolean("vibration", true),
                showNumberRow = obj.optBoolean("showNumberRow", false),
                keyboardHeight = obj.optString("keyboardHeight", "standard"),
                showKeyBorders = obj.optBoolean("showKeyBorders", true),
                showSuggestions = obj.optBoolean("showSuggestions", true),
                keyEffects = obj.optString("keyEffects", "auto"),
                personalDictionary = if (dict.isNotEmpty()) dict else KoraKeySettingsData().personalDictionary
            )
        } catch (_: Exception) {
            KoraKeySettingsData()
        }
    }

    fun saveSettingsJson(context: Context, json: String) {
        prefs(context).edit().putString(KEY_SETTINGS, json).apply()
    }

    fun saveSettings(context: Context, settings: KoraKeySettingsData) {
        val obj = JSONObject().apply {
            put("theme", settings.theme)
            put("keySound", settings.keySound)
            put("vibration", settings.vibration)
            put("showNumberRow", settings.showNumberRow)
            put("keyboardHeight", settings.keyboardHeight)
            put("showKeyBorders", settings.showKeyBorders)
            put("showSuggestions", settings.showSuggestions)
            put("keyEffects", settings.keyEffects)
            put("personalDictionary", JSONArray(settings.personalDictionary))
        }
        saveSettingsJson(context, obj.toString())
    }

    fun saveProductsJson(context: Context, json: String) {
        prefs(context).edit().putString(KEY_PRODUCTS, json).apply()
    }

    fun saveProducts(context: Context, products: List<KoraProduct>) {
        val arr = JSONArray()
        for (p in products) {
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("priceNaira", p.priceNaira)
                put("category", p.category)
                put("availability", p.availability)
                put("description", p.description)
                put("imageUri", p.imageUri)
            })
        }
        saveProductsJson(context, arr.toString())
    }

    fun saveDebts(context: Context, debts: List<KoraDebt>) {
        val arr = JSONArray()
        for (d in debts) {
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("customerName", d.customerName)
                put("phone", d.phone)
                put("itemNote", d.itemNote)
                put("totalNaira", d.totalNaira)
                put("paidNaira", d.paidNaira)
                put("dueDateMillis", d.dueDateMillis ?: -1L)
                put("alarmEnabled", d.alarmEnabled)
                put("createdAt", d.createdAt)
                put("updatedAt", d.updatedAt)
            })
        }
        prefs(context).edit().putString(KEY_DEBTS, arr.toString()).apply()
    }

    fun getDebts(context: Context): List<KoraDebt> {
        val raw = prefs(context).getString(KEY_DEBTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<KoraDebt>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val due = obj.optLong("dueDateMillis", -1L).takeIf { it > 0L }
                list.add(
                    KoraDebt(
                        id = obj.optString("id"),
                        customerName = obj.optString("customerName"),
                        phone = obj.optString("phone"),
                        itemNote = obj.optString("itemNote"),
                        totalNaira = obj.optInt("totalNaira", 0),
                        paidNaira = obj.optInt("paidNaira", 0),
                        dueDateMillis = due,
                        alarmEnabled = obj.optBoolean("alarmEnabled", true),
                        createdAt = obj.optLong("createdAt", 0L),
                        updatedAt = obj.optLong("updatedAt", 0L)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun setPendingSelectedProductId(context: Context, id: String?) {
        if (id == null) prefs(context).edit().remove(KEY_PENDING_PROD_ID).apply()
        else prefs(context).edit().putString(KEY_PENDING_PROD_ID, id).apply()
    }

    fun consumePendingSelectedProductId(context: Context): String? {
        val v = prefs(context).getString(KEY_PENDING_PROD_ID, null)
        if (v != null) prefs(context).edit().remove(KEY_PENDING_PROD_ID).apply()
        return v
    }

    fun getProducts(context: Context): List<KoraProduct> {
        val raw = prefs(context).getString(KEY_PRODUCTS, null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                val list = mutableListOf<KoraProduct>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        KoraProduct(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            priceNaira = obj.optInt("priceNaira", 0),
                            category = obj.optString("category", "General"),
                            availability = obj.optString("availability", "In Stock"),
                            description = obj.optString("description", ""),
                            imageUri = obj.optString("imageUri", "")
                        )
                    )
                }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {
                // Fall back to built-in defaults
            }
        }
        return defaultProducts()
    }

    fun saveQuickRepliesJson(context: Context, json: String) {
        prefs(context).edit().putString(KEY_QUICK_REPLIES, json).apply()
    }

    fun saveQuickReplies(context: Context, list: List<KoraQuickReply>) {
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("message", r.message)
                    put("category", r.category)
                }
            )
        }
        saveQuickRepliesJson(context, arr.toString())
    }

    fun getQuickReplies(context: Context): List<KoraQuickReply> {
        val raw = prefs(context).getString(KEY_QUICK_REPLIES, null)
        if (raw != null) {
            try {
                val arr = JSONArray(raw)
                val list = mutableListOf<KoraQuickReply>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    list.add(
                        KoraQuickReply(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            message = obj.optString("message"),
                            category = obj.optString("category", "Sales")
                        )
                    )
                }
                return list
            } catch (_: Exception) {
                // Fall back to built-in defaults
            }
        }
        return defaultQuickReplies()
    }

    private fun defaultProducts(): List<KoraProduct> = listOf(
        KoraProduct(
            id = "prod-1",
            name = "Premium Leather Handbag",
            priceNaira = 35000,
            category = "Bags",
            availability = "In Stock",
            description = "Handcrafted full-grain leather tote with reinforced stitching and detachable strap."
        ),
        KoraProduct(
            id = "prod-2",
            name = "Men's Wristwatch",
            priceNaira = 18500,
            category = "Accessories",
            availability = "In Stock",
            description = "Classic stainless steel chronograph wristwatch with water-resistant casing."
        ),
        KoraProduct(
            id = "prod-3",
            name = "Women's Sneakers",
            priceNaira = 42000,
            category = "Footwear",
            availability = "Low Stock",
            description = "Breathable cushioned everyday sneakers with non-slip sole. Sizes EU 37–42."
        ),
        KoraProduct(
            id = "prod-4",
            name = "Wireless Earbuds",
            priceNaira = 15000,
            category = "Electronics",
            availability = "In Stock",
            description = "Bluetooth 5.3 earbuds with active noise reduction and 24h charging case."
        ),
        KoraProduct(
            id = "prod-5",
            name = "Ankara Fabric",
            priceNaira = 12000,
            category = "Fabrics",
            availability = "In Stock",
            description = "6 yards 100% cotton wax print Ankara fabric — vibrant colourfast pattern."
        ),
        KoraProduct(
            id = "prod-6",
            name = "Crossbody Sling Bag",
            priceNaira = 22000,
            category = "Bags",
            availability = "Out of Stock",
            description = "Compact unisex travel sling bag with anti-theft pocket."
        )
    )

    private fun defaultQuickReplies(): List<KoraQuickReply> = listOf(
        KoraQuickReply("qr-1", "Order appreciation", "Thank you for your order.", "Sales"),
        KoraQuickReply("qr-2", "Payment confirmed", "Your payment has been confirmed.", "Payments"),
        KoraQuickReply("qr-3", "Order processing", "Your order is being processed.", "Sales"),
        KoraQuickReply("qr-4", "Delivery timeline", "Delivery will take 2–3 business days.", "Delivery"),
        KoraQuickReply("qr-5", "Item unavailable", "Sorry, this item is currently unavailable.", "Customer Support"),
        KoraQuickReply("qr-6", "Share catalogue", "Here is our product catalogue.", "Sales"),
        KoraQuickReply("qr-7", "Patronage thanks", "We appreciate your patronage.", "Customer Support")
    )

    fun getReceiptBrand(context: Context): KoraReceiptBrand {
        val raw = prefs(context).getString(KEY_RECEIPT_BRAND, null) ?: return KoraReceiptBrand()
        return try {
            val o = JSONObject(raw)
            KoraReceiptBrand(
                businessName = o.optString("businessName", "KoraGlow Ventures"),
                tagline = o.optString("tagline", "Lagos Fashion & Lifestyle Store"),
                phone = o.optString("phone", "+234 803 456 7890"),
                footerNote = o.optString("footerNote", "Thank you for your patronage!"),
                accentHex = o.optString("accentHex", "#7C3AED"),
                logoPath = o.optString("logoPath", "")
            )
        } catch (_: Exception) {
            KoraReceiptBrand()
        }
    }

    fun saveReceiptBrand(context: Context, b: KoraReceiptBrand) {
        val o = JSONObject().apply {
            put("businessName", b.businessName)
            put("tagline", b.tagline)
            put("phone", b.phone)
            put("footerNote", b.footerNote)
            put("accentHex", b.accentHex)
            put("logoPath", b.logoPath)
        }
        prefs(context).edit().putString(KEY_RECEIPT_BRAND, o.toString()).apply()
    }

    fun getReceiptCustomer(context: Context): String {
        return prefs(context).getString(KEY_RECEIPT_CUSTOMER, "Amina Bello") ?: "Amina Bello"
    }

    fun saveReceiptCustomer(context: Context, name: String) {
        prefs(context).edit().putString(KEY_RECEIPT_CUSTOMER, name).apply()
    }

    fun getReceiptTemplate(context: Context): String {
        return prefs(context).getString(KEY_RECEIPT_TEMPLATE, "classic") ?: "classic"
    }

    fun saveReceiptTemplate(context: Context, template: String) {
        prefs(context).edit().putString(KEY_RECEIPT_TEMPLATE, template).apply()
    }

    fun defaultReceiptItems(): List<KoraReceiptItem> = listOf(
        KoraReceiptItem("Item 1", 15000, 1),
        KoraReceiptItem("Item 2", 8500, 1)
    )

    fun getReceiptItems(context: Context): List<KoraReceiptItem> {
        val raw = prefs(context).getString(KEY_RECEIPT_ITEMS, null) ?: return defaultReceiptItems()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<KoraReceiptItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    KoraReceiptItem(
                        name = o.optString("name", "Item"),
                        unitPriceNaira = o.optInt("unitPriceNaira", 0),
                        qty = maxOf(1, o.optInt("qty", 1))
                    )
                )
            }
            if (list.isEmpty()) defaultReceiptItems() else list
        } catch (_: Exception) {
            defaultReceiptItems()
        }
    }

    fun saveReceiptItems(context: Context, items: List<KoraReceiptItem>) {
        val arr = JSONArray()
        for (it in items) {
            arr.put(JSONObject().apply {
                put("name", it.name)
                put("unitPriceNaira", it.unitPriceNaira)
                put("qty", it.qty)
            })
        }
        prefs(context).edit().putString(KEY_RECEIPT_ITEMS, arr.toString()).apply()
    }

    fun setPendingReturnPanel(context: Context, panel: String) {
        prefs(context).edit().putString(KEY_PENDING_PANEL, panel).apply()
    }

    fun consumePendingReturnPanel(context: Context): String? {
        val v = prefs(context).getString(KEY_PENDING_PANEL, null)
        if (v != null) prefs(context).edit().remove(KEY_PENDING_PANEL).apply()
        return v
    }

    fun getVoiceDraft(context: Context): String = prefs(context).getString(KEY_VOICE_DRAFT, "") ?: ""

    fun saveVoiceDraft(context: Context, text: String) {
        prefs(context).edit().putString(KEY_VOICE_DRAFT, text).apply()
    }

    fun getFlyerData(context: Context): KoraFlyerData {
        val raw = prefs(context).getString(KEY_FLYER_DATA, null) ?: return KoraFlyerData()
        return try {
            val o = JSONObject(raw)
            KoraFlyerData(
                productId = o.optString("productId", "prod-1"),
                badge = o.optString("badge", "LIMITED OFFER"),
                headline = o.optString("headline", "Elevate Your Everyday Style"),
                productName = o.optString("productName", "Premium Leather Handbag"),
                priceNaira = o.optInt("priceNaira", 35000),
                oldPriceNaira = o.optInt("oldPriceNaira", 45000),
                promoText = o.optString("promoText", "Handcrafted full-grain leather. Fast nationwide delivery!"),
                ctaText = o.optString("ctaText", "DM or Call +234 803 456 7890 to Order"),
                template = o.optString("template", "luxe_dark"),
                fontStyle = o.optString("fontStyle", "modern"),
                accentHex = o.optString("accentHex", "#25C16F"),
                showOldPrice = o.optBoolean("showOldPrice", true),
                showDeliveryBadge = o.optBoolean("showDeliveryBadge", true),
                photoPath = o.optString("photoPath", "")
            )
        } catch (_: Exception) {
            KoraFlyerData()
        }
    }

    fun saveFlyerData(context: Context, f: KoraFlyerData) {
        val o = JSONObject().apply {
            put("productId", f.productId)
            put("badge", f.badge)
            put("headline", f.headline)
            put("productName", f.productName)
            put("priceNaira", f.priceNaira)
            put("oldPriceNaira", f.oldPriceNaira)
            put("promoText", f.promoText)
            put("ctaText", f.ctaText)
            put("template", f.template)
            put("fontStyle", f.fontStyle)
            put("accentHex", f.accentHex)
            put("showOldPrice", f.showOldPrice)
            put("showDeliveryBadge", f.showDeliveryBadge)
            put("photoPath", f.photoPath)
        }
        prefs(context).edit().putString(KEY_FLYER_DATA, o.toString()).apply()
    }

    data class KoraSnapPayData(
        val accountNumber: String = "",
        val bankName: String = "",
        val accountName: String = ""
    )

    fun setPendingSnapPay(context: Context, accountNumber: String, bankName: String, accountName: String) {
        val o = JSONObject().apply {
            put("accountNumber", accountNumber)
            put("bankName", bankName)
            put("accountName", accountName)
        }
        prefs(context).edit().putString("pending_snap_pay", o.toString()).apply()
    }

    fun consumePendingSnapPay(context: Context): KoraSnapPayData? {
        val raw = prefs(context).getString("pending_snap_pay", null) ?: return null
        prefs(context).edit().remove("pending_snap_pay").apply()
        return try {
            val o = JSONObject(raw)
            KoraSnapPayData(
                accountNumber = o.optString("accountNumber", ""),
                bankName = o.optString("bankName", ""),
                accountName = o.optString("accountName", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun setPendingQrScan(context: Context, payload: String) {
        prefs(context).edit().putString("pending_qr_scan", payload).apply()
    }

    fun consumePendingQrScan(context: Context): String? {
        val raw = prefs(context).getString("pending_qr_scan", null)
        if (raw != null) prefs(context).edit().remove("pending_qr_scan").apply()
        return raw
    }

    // -----------------------------------------------------------------------
    // Payment alerts (populated natively by KoraKeyPaymentSync)
    // -----------------------------------------------------------------------

    fun getIncomingAlerts(context: Context): List<KoraAlertMessage> {
        val raw = prefs(context).getString(KEY_ALERTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<KoraAlertMessage>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val amount = if (o.isNull("amountText")) null else o.optString("amountText", "")
                list.add(
                    KoraAlertMessage(
                        id = o.optString("id"),
                        sender = o.optString("sender"),
                        amountText = amount,
                        body = o.optString("body"),
                        time = o.optString("time", ""),
                        unread = o.optBoolean("unread", false)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveIncomingAlerts(context: Context, alerts: List<KoraAlertMessage>) {
        val arr = JSONArray()
        for (a in alerts.take(50)) {
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("sender", a.sender)
                put("amountText", a.amountText ?: JSONObject.NULL)
                put("body", a.body)
                put("time", a.time)
                put("unread", a.unread)
            })
        }
        prefs(context).edit().putString(KEY_ALERTS, arr.toString()).apply()
    }

    fun getSeenPaymentRef(context: Context): String =
        prefs(context).getString(KEY_SEEN_PAYMENT_REF, "") ?: ""

    fun saveSeenPaymentRef(context: Context, reference: String) {
        prefs(context).edit().putString(KEY_SEEN_PAYMENT_REF, reference).apply()
    }

    fun getPaymentSession(context: Context): KoraPaymentSession {
        val raw = prefs(context).getString(KEY_PAYMENT_SESSION, null) ?: return KoraPaymentSession()
        return try {
            val o = JSONObject(raw)
            KoraPaymentSession(
                vendorId = o.optString("vendorId", ""),
                accessToken = o.optString("accessToken", ""),
                refreshToken = o.optString("refreshToken", ""),
                supabaseUrl = o.optString("supabaseUrl", ""),
                anonKey = o.optString("anonKey", ""),
                updatedAt = o.optLong("updatedAt", 0L)
            )
        } catch (_: Exception) {
            KoraPaymentSession()
        }
    }

    fun savePaymentSession(context: Context, session: KoraPaymentSession) {
        val o = JSONObject().apply {
            put("vendorId", session.vendorId)
            put("accessToken", session.accessToken)
            put("refreshToken", session.refreshToken)
            put("supabaseUrl", session.supabaseUrl)
            put("anonKey", session.anonKey)
            put("updatedAt", session.updatedAt)
        }
        prefs(context).edit().putString(KEY_PAYMENT_SESSION, o.toString()).apply()
    }

    fun clearPaymentSession(context: Context) {
        prefs(context).edit().remove(KEY_PAYMENT_SESSION).apply()
    }
}
