package com.korakey.vendorassistant.ime

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.korakey.vendorassistant.MainActivity
import java.text.NumberFormat
import java.util.Locale

/**
 * Fires when a debt's due date arrives; also reschedules every debt alarm
 * after a reboot (alarms do not survive reboots).
 */
class DebtReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            DebtAlarmScheduler.ACTION_DEBT_DUE -> {
                val debtId = intent.getStringExtra("debt_id") ?: return
                val debt = KoraKeyPrefs.getDebts(context).find { it.id == debtId } ?: return
                if (debt.isSettled || debt.dueDateMillis == null) return
                showNotification(context, debt)
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                DebtAlarmScheduler.rescheduleAll(context)
            }
        }
    }

    private fun showNotification(context: Context, debt: KoraDebt) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        ensureChannel(context)

        val amount = NumberFormat.getNumberInstance(Locale.US).format(debt.balanceNaira)
        val what = debt.itemNote.ifBlank { "credit sale" }
        val title = "Debt due: ${debt.customerName}"
        val text = "₦$amount balance for $what"

        val contentIntent = PendingIntent.getActivity(
            context,
            debt.id.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, DebtAlarmScheduler.CHANNEL_ID)
            .setSmallIcon(com.korakey.vendorassistant.R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\nDue today — send a reminder from the Debt panel."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(debt.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // notification permission revoked between check and post — ignore
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(DebtAlarmScheduler.CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(
                DebtAlarmScheduler.CHANNEL_ID,
                "Debt reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Due-date reminders for customer credit sales"
            }
        )
    }
}
