package com.korakey.vendorassistant.ime

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.RemoteMessage
import com.korakey.vendorassistant.MainActivity
import com.korakey.vendorassistant.R
import expo.modules.notifications.service.ExpoFirebaseMessagingService
import java.text.NumberFormat
import java.util.Locale

/**
 * Handles incoming FCM payment messages even when the app is killed,
 * backgrounded, or the screen is locked — with zero background polling.
 */
class KoraKeyFirebaseMessagingService : ExpoFirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val data = remoteMessage.data
        if (data["type"] != "payment") {
            super.onMessageReceived(remoteMessage)
            return
        }

        val amountNaira = data["amountNaira"]?.toDoubleOrNull()?.toLong() ?: 0L
        val reference = data["id"]?.takeIf { it.isNotBlank() }
            ?: remoteMessage.messageId
            ?: System.currentTimeMillis().toString()
        val sender = data["sender"]?.trim().orEmpty()

        // Always persist into shared keyboard alerts so the IME doesn't re-announce
        // and the Messages panel / badge are up-to-date when opened.
        val alreadySeen = persistKeyboardAlert(reference, amountNaira, sender)

        // Post the system push notification if FCM didn't already show one.
        if (remoteMessage.notification == null && amountNaira > 0L) {
            val formatted = NumberFormat.getIntegerInstance(Locale("en", "NG")).format(amountNaira)
            val title = data["title"]?.takeIf { it.isNotBlank() } ?: "Payment received"
            val body = data["body"]?.takeIf { it.isNotBlank() }
                ?: if (sender.isNotBlank()) "₦$formatted received from $sender"
                else "NGN $formatted credited to your wallet"
            showPaymentNotification(reference, title, body)
        } else if (remoteMessage.notification != null) {
            super.onMessageReceived(remoteMessage)
        }

        // Speak immediately via Android TTS when the app is NOT in the foreground
        // (when foregrounded, PaymentToast speaks it to avoid talking over itself).
        if (!alreadySeen && amountNaira > 0L && !isAppInForeground()) {
            val words = NumberFormat.getIntegerInstance(Locale("en", "NG")).format(amountNaira)
            val who = if (sender.isBlank()) "" else " from $sender"
            KoraKeyBackgroundSpeaker.speak(applicationContext, "You received $words naira$who")
        }
    }

    private fun persistKeyboardAlert(
        reference: String,
        amountNaira: Long,
        sender: String
    ): Boolean {
        val existing = KoraKeyPrefs.getIncomingAlerts(applicationContext).toMutableList()
        if (existing.any { it.id == reference }) {
            return true
        }
        if (amountNaira > 0L) {
            val formatted = NumberFormat.getIntegerInstance(Locale("en", "NG")).format(amountNaira)
            val displaySender = sender.ifBlank { "Bank transfer" }
            existing.add(
                0,
                KoraAlertMessage(
                    id = reference,
                    sender = displaySender,
                    amountText = "+₦$formatted",
                    body = "Credit Alert: ₦$formatted.00 received from $displaySender.",
                    time = "Just now",
                    unread = true
                )
            )
            while (existing.size > 50) {
                existing.removeAt(existing.size - 1)
            }
            KoraKeyPrefs.saveIncomingAlerts(applicationContext, existing)
        }
        KoraKeyPrefs.saveSeenPaymentRef(applicationContext, reference)
        return false
    }

    private fun showPaymentNotification(reference: String, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensurePaymentChannel()

        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("payment_reference", reference)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            reference.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(applicationContext).notify(reference.hashCode(), notification)
    }

    private fun ensurePaymentChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Payment alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Instant voice and banner alerts for incoming payments"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    private fun isAppInForeground(): Boolean {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val processes = am.runningAppProcesses ?: return false
        val pkg = packageName
        return processes.any {
            it.processName == pkg &&
                it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }
    }

    companion object {
        private const val CHANNEL_ID = "payments"
    }
}
