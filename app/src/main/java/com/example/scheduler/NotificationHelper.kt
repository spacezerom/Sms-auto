package com.example.scheduler

import android.Manifest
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
import com.example.MainActivity
import com.example.R
import com.example.model.ScheduledMessageEntity

object NotificationHelper {
    const val CHANNEL_ID = "scheduled_sms_dispatch"
    const val EXTRA_TASK_ID = "extra_task_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showSentConfirmationNotification(context: Context, task: ScheduledMessageEntity) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val contentPendingIntent = openDashboardPendingIntent(context, task.id)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentTitle("Sent text to ${task.displayRecipient()}")
            .setContentText(task.messageBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(task.messageBody))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        postSafely(context, task.id.toInt(), notification)
    }

    fun showSendFailedNotification(
        context: Context,
        task: ScheduledMessageEntity,
        reason: String
    ) {
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return

        val contentPendingIntent = openDashboardPendingIntent(context, task.id)
        val smsIntent = SmsIntentHelper.createSendSmsIntent(task.recipientPhone, task.messageBody).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackPendingIntent = PendingIntent.getActivity(
            context,
            (task.id * 31L + 7L).toInt(),
            smsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Auto-send failed for ${task.displayRecipient()}")
            .setContentText("$reason • Tap to review or send manually")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$reason\n\"${task.messageBody}\""))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_send,
                context.getString(R.string.action_send_text),
                fallbackPendingIntent
            )
            .build()

        postSafely(context, task.id.toInt(), notification)
    }

    private fun openDashboardPendingIntent(context: Context, taskId: Long): PendingIntent {
        val openDashboardIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getActivity(
            context,
            taskId.toInt(),
            openDashboardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postSafely(context: Context, id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked at runtime
        }
    }

    fun cancelNotification(context: Context, taskId: Long) {
        NotificationManagerCompat.from(context).cancel(taskId.toInt())
    }
}
