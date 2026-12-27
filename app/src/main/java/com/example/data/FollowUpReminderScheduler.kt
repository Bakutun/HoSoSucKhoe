package com.example.data

import android.Manifest
import android.app.AlarmManager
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
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

private const val CHANNEL_ID = "follow_up_reminders"
private const val CHANNEL_NAME = "Nhắc hẹn tái khám"
private const val EXTRA_RX_ID = "extra_rx_id"
private const val EXTRA_FOLLOW_UP_DATE = "extra_follow_up_date"
private const val EXTRA_DAYS_BEFORE = "extra_days_before"

data class ReminderScheduleResult(
    val scheduledCount: Int,
    val message: String,
)

object FollowUpReminderScheduler {

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Nhắc lịch hẹn tái khám trước 3 ngày và 1 ngày."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    internal fun requestCodeFor(rxId: String, daysBefore: Int): Int =
        "${rxId}_d$daysBefore".hashCode()

    private fun buildPendingIntent(
        context: Context,
        rxId: String,
        followUpDateIso: String,
        daysBefore: Int,
        flags: Int,
    ): PendingIntent {
        val intent = Intent(context, FollowUpReminderReceiver::class.java).apply {
            putExtra(EXTRA_RX_ID, rxId)
            putExtra(EXTRA_FOLLOW_UP_DATE, followUpDateIso)
            putExtra(EXTRA_DAYS_BEFORE, daysBefore)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(rxId, daysBefore),
            intent,
            flags or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, rxId: String, followUpDateIso: String): ReminderScheduleResult {
        ensureChannel(context)
        val parsed = runCatching { LocalDate.parse(followUpDateIso) }.getOrNull()
            ?: return ReminderScheduleResult(0, "Ngày hẹn tái khám không hợp lệ.")
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val nowMs = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val scheduledDays = mutableListOf<Int>()

        for (daysBefore in listOf(3, 1)) {
            val triggerDate = parsed.minusDays(daysBefore.toLong())
            val triggerMs = LocalDateTime.of(triggerDate, LocalTime.of(8, 0))
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
            if (triggerMs > nowMs + 60_000L) {
                val pi = buildPendingIntent(
                    context = context,
                    rxId = rxId,
                    followUpDateIso = followUpDateIso,
                    daysBefore = daysBefore,
                    flags = PendingIntent.FLAG_UPDATE_CURRENT,
                )
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
                scheduledDays += daysBefore
            }
        }

        return if (scheduledDays.isNotEmpty()) {
            val label = scheduledDays.joinToString(" & ") { "trước $it ngày" }
            ReminderScheduleResult(
                scheduledCount = scheduledDays.size,
                message = "Đã đặt nhắc hẹn tái khám ${HealthAnalytics.formatVnDate(followUpDateIso)} ($label lúc 08:00).",
            )
        } else {
            ReminderScheduleResult(
                scheduledCount = 0,
                message = "Ngày hẹn ${HealthAnalytics.formatVnDate(followUpDateIso)} đã quá gần hoặc đã qua mốc nhắc trước 1 ngày.",
            )
        }
    }

    fun cancel(context: Context, rxId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val notifManager = NotificationManagerCompat.from(context)
        for (daysBefore in listOf(3, 1)) {
            val rc = requestCodeFor(rxId, daysBefore)
            val intent = Intent(context, FollowUpReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                rc,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
            notifManager.cancel(rc)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}

class FollowUpReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val rxId = intent.getStringExtra(EXTRA_RX_ID).orEmpty()
        val dateIso = intent.getStringExtra(EXTRA_FOLLOW_UP_DATE).orEmpty()
        val daysBefore = intent.getIntExtra(EXTRA_DAYS_BEFORE, 1)

        if (!FollowUpReminderScheduler.hasNotificationPermission(context)) return
        FollowUpReminderScheduler.ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val vnDate = HealthAnalytics.formatVnDate(dateIso)
        val body = "Còn $daysBefore ngày nữa đến lịch tái khám ($vnDate). Nhớ mang theo đơn thuốc và sổ xét nghiệm."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nhắc hẹn tái khám")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        val notifId = FollowUpReminderScheduler.requestCodeFor(rxId, daysBefore)
        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (_: SecurityException) {
            // Permission revoked before alarm fired.
        }
    }
}
