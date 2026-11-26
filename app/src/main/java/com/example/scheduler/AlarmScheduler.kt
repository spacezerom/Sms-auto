package com.example.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.model.ScheduledMessageEntity
import com.example.model.TaskStatus
import java.util.concurrent.TimeUnit

class AlarmScheduler(private val context: Context) {

    private val alarmManager: AlarmManager
        get() = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context.applicationContext)

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedule(task: ScheduledMessageEntity) {
        if (task.status != TaskStatus.SCHEDULED) {
            cancel(task.id)
            return
        }

        val now = System.currentTimeMillis()
        val triggerAt = maxOf(task.scheduledAtMillis, now + 500L)
        val delayMillis = maxOf(0L, triggerAt - now)

        // 1. Schedule persistent WorkManager OneTimeWorkRequest with exact initial delay
        val workRequest = OneTimeWorkRequestBuilder<ScheduledSmsWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ScheduledSmsWorker.KEY_TASK_ID to task.id))
            .addTag(ScheduledSmsWorker.WORK_TAG)
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(task.id),
            ExistingWorkPolicy.REPLACE,
            workRequest
        )

        // 2. Pair with exact AlarmManager wakeup to trigger expedited WorkManager execution at the exact second
        val pendingIntent = buildPendingIntent(task.id)
        try {
            if (canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        }
    }

    /**
     * Enqueues immediate expedited WorkManager execution when AlarmManager fires at the exact timestamp.
     */
    fun enqueueImmediateDispatch(taskId: Long) {
        val builder = OneTimeWorkRequestBuilder<ScheduledSmsWorker>()
            .setInputData(workDataOf(ScheduledSmsWorker.KEY_TASK_ID to taskId))
            .addTag(ScheduledSmsWorker.WORK_TAG)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        val immediateWork = builder.build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(taskId),
            ExistingWorkPolicy.REPLACE,
            immediateWork
        )
    }

    fun cancel(taskId: Long) {
        workManager.cancelUniqueWork(uniqueWorkName(taskId))

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_DISPATCH_SCHEDULED_TEXT
            putExtra(EXTRA_TASK_ID, taskId)
        }
        val existing = PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager.cancel(existing)
            existing.cancel()
        }
    }

    private fun buildPendingIntent(taskId: Long): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_DISPATCH_SCHEDULED_TEXT
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_DISPATCH_SCHEDULED_TEXT = "com.example.ACTION_DISPATCH_SCHEDULED_TEXT"
        const val EXTRA_TASK_ID = "extra_task_id"

        fun uniqueWorkName(taskId: Long): String = "sms_task_$taskId"
    }
}
