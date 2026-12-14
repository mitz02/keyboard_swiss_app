package com.korakey.vendorassistant.bridge

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.modules.core.DeviceEventManagerModule
import com.korakey.vendorassistant.ime.KoraKeyInputMethodService
import com.korakey.vendorassistant.ime.KoraKeyPrefs
import com.korakey.vendorassistant.ime.KoraPaymentSession

class KoraKeyBridgeModule(
    private val reactContext: ReactApplicationContext
) : ReactContextBaseJavaModule(reactContext) {

    override fun getName(): String = "KoraKeyBridge"

    init {
        // Forward IME voice dictation into RN so the message box updates live
        KoraKeyVoiceRelay.listener = { event ->
            if (reactContext.hasActiveReactInstance()) {
                val map = Arguments.createMap().apply {
                    when (event) {
                        is KoraKeyVoiceRelay.Event.Start -> {
                            putString("type", "start")
                            putString("voiceText", "")
                            putString("baseline", event.baseline)
                            putBoolean("cancelled", false)
                        }
                        is KoraKeyVoiceRelay.Event.Live -> {
                            putString("type", "live")
                            putString("voiceText", event.voiceText)
                            putBoolean("cancelled", false)
                        }
                        is KoraKeyVoiceRelay.Event.End -> {
                            putString("type", "end")
                            putString("voiceText", event.voiceText)
                            putBoolean("cancelled", event.cancelled)
                        }
                    }
                }
                reactContext
                    .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
                    .emit("KoraKeyVoice", map)
            }
        }
    }

    override fun invalidate() {
        KoraKeyVoiceRelay.listener = null
        super.invalidate()
    }

    private fun expectedComponent(): ComponentName {
        return ComponentName(reactContext.packageName, KoraKeyInputMethodService::class.java.name)
    }

    @ReactMethod
    fun getKeyboardStatus(promise: Promise) {
        try {
            val imm = reactContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            val expected = expectedComponent()
            val expectedShort = expected.flattenToShortString()
            val expectedFull = expected.flattenToString()

            val isEnabled = imm?.enabledInputMethodList?.any {
                it.id == expectedShort || it.id == expectedFull || it.packageName == reactContext.packageName
            } ?: false

            val defaultIme = Settings.Secure.getString(
                reactContext.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD
            ) ?: ""

            val isDefault = defaultIme == expectedShort ||
                defaultIme == expectedFull ||
                defaultIme.startsWith("${reactContext.packageName}/")

            val result = Arguments.createMap().apply {
                putBoolean("isEnabled", isEnabled)
                putBoolean("isDefault", isDefault)
                putString("imeId", expectedShort)
            }
            promise.resolve(result)
        } catch (e: Exception) {
            promise.reject("STATUS_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun openInputMethodSettings(promise: Promise) {
        try {
            val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            reactContext.startActivity(intent)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("SETTINGS_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun showInputMethodPicker(promise: Promise) {
        try {
            val imm = reactContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("PICKER_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun syncSettings(settingsJson: String, promise: Promise) {
        try {
            KoraKeyPrefs.saveSettingsJson(reactContext, settingsJson)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("SYNC_SETTINGS_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun syncProducts(productsJson: String, promise: Promise) {
        try {
            KoraKeyPrefs.saveProductsJson(reactContext, productsJson)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("SYNC_PRODUCTS_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun syncQuickReplies(quickRepliesJson: String, promise: Promise) {
        try {
            KoraKeyPrefs.saveQuickRepliesJson(reactContext, quickRepliesJson)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("SYNC_REPLIES_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun syncPaymentSession(
        vendorId: String,
        accessToken: String,
        refreshToken: String,
        supabaseUrl: String,
        anonKey: String,
        promise: Promise
    ) {
        try {
            KoraKeyPrefs.savePaymentSession(
                reactContext,
                KoraPaymentSession(
                    vendorId = vendorId,
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    supabaseUrl = supabaseUrl,
                    anonKey = anonKey,
                    updatedAt = System.currentTimeMillis()
                )
            )
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("SYNC_PAYMENT_SESSION_ERROR", e.message, e)
        }
    }

    @ReactMethod
    fun clearPaymentSession(promise: Promise) {
        try {
            KoraKeyPrefs.clearPaymentSession(reactContext)
            promise.resolve(true)
        } catch (e: Exception) {
            promise.reject("CLEAR_PAYMENT_SESSION_ERROR", e.message, e)
        }
    }
}
