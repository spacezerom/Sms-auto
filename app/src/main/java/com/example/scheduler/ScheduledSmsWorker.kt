package com.example.scheduler

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.data.AutoDispatchOutcome
import com.example.data.ScheduledMessageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ScheduledSmsWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        NotificationHelper.ensureChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, NotificationHelper.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentTitle("Sending scheduled text")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notification)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val dao = AppDatabase.getInstance(applicationContext).scheduledMessageDao()
        val scheduler = AlarmScheduler(applicationContext)
        val repository = ScheduledMessageRepository(dao, scheduler)

        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        if (taskId > 0L) {
            return@withContext processSingleTask(repository, taskId)
        }

        // Fallback sweep: dispatch any scheduled tasks in Room whose timestamp is due now
        val now = System.currentTimeMillis()
        val dueTasks = dao.getAllScheduledOnce().filter { it.scheduledAtMillis <= now + 2000L }
        dueTasks.forEach { task ->
            repository.dispatchTaskAutomatically(
                context = applicationContext,
                taskId = task.id,
                forceImmediate = false,
                earlyToleranceMillis = 2000L
            )
        }
        Result.success()
    }

    private suspend fun processSingleTask(
        repository: ScheduledMessageRepository,
        taskId: Long
    ): Result {
        return try {
            when (
                repository.dispatchTaskAutomatically(
                    context = applicationContext,
                    taskId = taskId,
                    forceImmediate = false,
                    earlyToleranceMillis = 2000L
                )
            ) {
                is AutoDispatchOutcome.Submitted -> Result.success()
                is AutoDispatchOutcome.Failed -> Result.success()
                is AutoDispatchOutcome.Skipped -> {
                    // Re-sync WorkManager/Alarm if the task is still scheduled in the future
                    val task = repository.getTask(taskId)
                    if (task != null && task.scheduledAtMillis > System.currentTimeMillis() + 2000L) {
                        AlarmScheduler(applicationContext).schedule(task)
                    }
                    Result.success()
                }
            }
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_TASK_ID = "key_task_id"
        const val WORK_TAG = "scheduled_sms_work"
        private const val FOREGROUND_NOTIFICATION_ID = 9001
    }
}
