package com.korakey.vendorassistant.ime

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar

/**
 * Schedules due-date notification alarms for customer debts.
 *
 * Uses exact alarms when the app is allowed to (API 31+ opt-in), otherwise
 * falls back to inexact `setAndAllowWhileIdle` — always good enough for a
 * "debt due today" reminder.
 */
object DebtAlarmScheduler {

    const val ACTION_DEBT_DUE = "com.korakey.vendorassistant.action.DEBT_DUE"
    const val CHANNEL_ID = "debt_reminders"
    private const val EXTRA_DEBT_ID = "debt_id"

    /** Trigger time for a due day: 09:00 local; if already past, one minute from now. */
    fun dueTriggerAt(dueDateMillis: Long): Long {
        val at = Calendar.getInstance().apply {
            timeInMillis = dueDateMillis
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()
        return if (at <= now) now + 60_000L else at
    }

    fun schedule(context: Context, debt: KoraDebt) {
        cancel(context, debt.id)
        if (!debt.alarmEnabled || debt.isSettled || debt.dueDateMillis == null) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context, debt.id) ?: return
        val trigger = dueTriggerAt(debt.dueDateMillis)
        val canExact = Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms()
        if (canExact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
    }

    fun cancel(context: Context, debtId: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pendingIntent(context, debtId) ?: return
        am.cancel(pi)
        pi.cancel()
    }

    /** Re-registers alarms for every eligible debt (boot, IME restart). */
    fun rescheduleAll(context: Context) {
        for (debt in KoraKeyPrefs.getDebts(context)) {
            schedule(context, debt)
        }
    }

    /** True when due-date reminders cannot reach the user (permission or settings off). */
    fun remindersBlocked(context: Context): Boolean {
        return !NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun pendingIntent(context: Context, debtId: String): PendingIntent? {
        val intent = Intent(context, DebtReminderReceiver::class.java).apply {
            action = ACTION_DEBT_DUE
            putExtra(EXTRA_DEBT_ID, debtId)
        }
        return PendingIntent.getBroadcast(
            context,
            debtId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
