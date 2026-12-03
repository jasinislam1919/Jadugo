package com.jadugo.fb

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver as AndroidBroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object DraftScheduler {
    private const val ACTION_REMIND = "com.jadugo.fb.ACTION_PUBLISH_REMINDER"

    fun schedule(context: Context, draft: PublishDraft): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = reminderPendingIntent(context, draft.id)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, draft.scheduledAt, pending)
                true
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, draft.scheduledAt, pending)
                false
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, draft.scheduledAt, pending)
            false
        }
    }

    fun cancel(context: Context, draftId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(reminderPendingIntent(context, draftId))
    }

    fun rescheduleAll(context: Context) {
        AppStore.scheduledDrafts(context).forEach { schedule(context, it) }
    }

    private fun reminderPendingIntent(context: Context, draftId: String): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java)
            .setAction(ACTION_REMIND)
            .putExtra(ScheduleReceiver.EXTRA_DRAFT_ID, draftId)
        return PendingIntent.getBroadcast(
            context,
            draftId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class ScheduleReceiver : AndroidBroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val draftId = intent?.getStringExtra(EXTRA_DRAFT_ID) ?: return
        val draft = AppStore.draft(context, draftId) ?: return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Publishing reminders", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        val open = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_DRAFT_ID, draftId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val contentPending = PendingIntent.getActivity(
            context,
            draftId.hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (draft.mimeType.startsWith("video/")) "Your Reel is ready" else "Your post is ready"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_upload)
            .setContentTitle("Jadugo FB • $title")
            .setContentText("Tap to review and share in your selected Facebook app.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(draft.caption.take(180).ifBlank { "Your saved content is ready to publish." }))
            .setContentIntent(contentPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(draftId.hashCode(), notification)
        } catch (_: SecurityException) {
            // The user has not granted notification permission; the scheduled draft remains saved.
        }
    }

    companion object {
        const val EXTRA_DRAFT_ID = "jadugo_draft_id"
        private const val CHANNEL_ID = "jadugo_publish_reminders"
    }
}

class BootReceiver : AndroidBroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) DraftScheduler.rescheduleAll(context)
    }
}