package com.example.data

import android.content.Context
import com.example.model.ScheduledMessageEntity
import com.example.model.TaskStatus
import com.example.scheduler.AlarmScheduler
import com.example.scheduler.BackgroundSmsSender
import com.example.scheduler.NotificationHelper
import com.example.scheduler.SmsSendDispatchResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed class AutoDispatchOutcome {
    data object Skipped : AutoDispatchOutcome()
    data class Submitted(val task: ScheduledMessageEntity) : AutoDispatchOutcome()
    data class Failed(
        val task: ScheduledMessageEntity,
        val reason: String,
        val missingPermission: Boolean
    ) : AutoDispatchOutcome()
}

class ScheduledMessageRepository(
    private val dao: ScheduledMessageDao,
    private val alarmScheduler: AlarmScheduler
) {
    val allTasks: Flow<List<ScheduledMessageEntity>> = dao.observeAll()

    fun observeTask(id: Long): Flow<ScheduledMessageEntity?> = dao.observeById(id)

    suspend fun getTask(id: Long): ScheduledMessageEntity? = dao.getById(id)

    suspend fun saveTask(task: ScheduledMessageEntity): Long {
        val normalizedStatus = if (task.status == TaskStatus.DUE || task.status == TaskStatus.SENT) {
            TaskStatus.SCHEDULED
        } else {
            task.status
        }
        val toSave = task.copy(
            status = normalizedStatus,
            hasPendingDispatch = false,
            lastError = null
        )
        return if (toSave.id == 0L) {
            val newId = dao.insert(toSave)
            val saved = toSave.copy(id = newId)
            alarmScheduler.schedule(saved)
            newId
        } else {
            dao.update(toSave)
            alarmScheduler.schedule(toSave)
            toSave.id
        }
    }

    suspend fun toggleActive(task: ScheduledMessageEntity, active: Boolean) {
        val now = System.currentTimeMillis()
        val updated = if (active) {
            var nextTime = task.scheduledAtMillis
            val interval = task.repeatInterval()
            if (nextTime <= now) {
                nextTime = if (task.repeatEnabled && interval.isNonZero()) {
                    interval.computeNextOccurrence(nextTime, ensureAfterMillis = now)
                } else {
                    now + 60_000L
                }
            }
            task.copy(
                status = TaskStatus.SCHEDULED,
                scheduledAtMillis = nextTime,
                hasPendingDispatch = false,
                lastError = null
            )
        } else {
            task.copy(
                status = TaskStatus.PAUSED,
                hasPendingDispatch = false
            )
        }
        dao.update(updated)
        if (updated.status == TaskStatus.SCHEDULED) {
            alarmScheduler.schedule(updated)
        } else {
            alarmScheduler.cancel(updated.id)
        }
    }

    suspend fun duplicateTask(task: ScheduledMessageEntity): Long {
        val now = System.currentTimeMillis()
        val targetMillis = if (task.scheduledAtMillis > now) {
            task.scheduledAtMillis
        } else {
            val interval = task.repeatInterval()
            if (task.repeatEnabled && interval.isNonZero()) {
                interval.computeNextOccurrence(task.scheduledAtMillis, ensureAfterMillis = now)
            } else {
                now + 15 * 60_000L
            }
        }
        val copy = task.copy(
            id = 0L,
            scheduledAtMillis = targetMillis,
            status = TaskStatus.SCHEDULED,
            hasPendingDispatch = false,
            sentCount = 0,
            lastTriggeredAtMillis = null,
            lastError = null,
            createdAtMillis = now
        )
        val newId = dao.insert(copy)
        alarmScheduler.schedule(copy.copy(id = newId))
        return newId
    }

    suspend fun deleteTask(taskId: Long) {
        alarmScheduler.cancel(taskId)
        dao.deleteById(taskId)
    }

    /**
     * Atomically claims a scheduled occurrence (or manual send) and sends the SMS in the background.
     */
    suspend fun dispatchTaskAutomatically(
        context: Context,
        taskId: Long,
        forceImmediate: Boolean = false,
        earlyToleranceMillis: Long = 0L
    ): AutoDispatchOutcome {
        val snapshotToSend: ScheduledMessageEntity = dispatchMutex.withLock {
            val task = dao.getById(taskId) ?: return AutoDispatchOutcome.Skipped
            val now = System.currentTimeMillis()

            if (!forceImmediate) {
                if (task.status != TaskStatus.SCHEDULED) return AutoDispatchOutcome.Skipped
                if (task.scheduledAtMillis > now + earlyToleranceMillis) return AutoDispatchOutcome.Skipped

                val interval = task.repeatInterval()
                val claimed = if (task.repeatEnabled && interval.isNonZero()) {
                    val nextOccurrence = interval.computeNextOccurrence(
                        fromEpochMillis = task.scheduledAtMillis,
                        ensureAfterMillis = now
                    )
                    task.copy(
                        scheduledAtMillis = nextOccurrence,
                        status = TaskStatus.SCHEDULED,
                        hasPendingDispatch = false,
                        lastTriggeredAtMillis = now,
                        lastError = null
                    )
                } else {
                    task.copy(
                        status = TaskStatus.SENT,
                        hasPendingDispatch = false,
                        lastTriggeredAtMillis = now,
                        lastError = null
                    )
                }
                dao.update(claimed)
                if (claimed.status == TaskStatus.SCHEDULED) {
                    alarmScheduler.schedule(claimed)
                } else {
                    alarmScheduler.cancel(claimed.id)
                }
            } else {
                val claimed = task.copy(
                    hasPendingDispatch = false,
                    lastTriggeredAtMillis = now,
                    lastError = null,
                    status = if (task.status == TaskStatus.DUE) TaskStatus.SENT else task.status
                )
                dao.update(claimed)
            }
            task
        }

        return when (val sendResult = BackgroundSmsSender.sendSms(context, snapshotToSend)) {
            is SmsSendDispatchResult.Submitted -> {
                AutoDispatchOutcome.Submitted(snapshotToSend)
            }
            is SmsSendDispatchResult.Failed -> {
                val updated = recordAutoSendResult(
                    taskId = snapshotToSend.id,
                    success = false,
                    errorReason = sendResult.reason
                ) ?: snapshotToSend
                NotificationHelper.showSendFailedNotification(context, updated, sendResult.reason)
                AutoDispatchOutcome.Failed(
                    task = updated,
                    reason = sendResult.reason,
                    missingPermission = sendResult.missingPermission
                )
            }
        }
    }

    suspend fun recordAutoSendResult(
        taskId: Long,
        success: Boolean,
        errorReason: String?
    ): ScheduledMessageEntity? = dispatchMutex.withLock {
        val task = dao.getById(taskId) ?: return@withLock null
        val updated = if (success) {
            task.copy(
                hasPendingDispatch = false,
                sentCount = task.sentCount + 1,
                lastError = null
            )
        } else {
            val isRepeating = task.repeatEnabled && task.repeatInterval().isNonZero()
            task.copy(
                status = if (isRepeating && task.status == TaskStatus.SCHEDULED) TaskStatus.SCHEDULED else TaskStatus.DUE,
                hasPendingDispatch = true,
                lastError = errorReason ?: "SMS delivery failed"
            )
        }
        dao.update(updated)
        updated
    }

    /**
     * Called when the user manually sends via Messages app or dismisses a failed/due spotlight item.
     */
    suspend fun markDispatched(taskId: Long, incrementSentCount: Boolean = true) = dispatchMutex.withLock {
        val task = dao.getById(taskId) ?: return@withLock
        val newCount = if (incrementSentCount) task.sentCount + 1 else task.sentCount
        val updated = if (task.repeatEnabled && task.repeatInterval().isNonZero() && task.status == TaskStatus.SCHEDULED) {
            task.copy(
                hasPendingDispatch = false,
                sentCount = newCount,
                lastError = null
            )
        } else if (task.status == TaskStatus.DUE) {
            task.copy(
                status = TaskStatus.SENT,
                hasPendingDispatch = false,
                sentCount = newCount,
                lastError = null
            )
        } else {
            task.copy(
                hasPendingDispatch = false,
                sentCount = newCount,
                lastError = null
            )
        }
        dao.update(updated)
    }

    suspend fun rescheduleAllActive() {
        val now = System.currentTimeMillis()
        val activeTasks = dao.getAllScheduledOnce()
        activeTasks.forEach { task ->
            val interval = task.repeatInterval()
            if (task.scheduledAtMillis <= now) {
                if (task.repeatEnabled && interval.isNonZero()) {
                    val nextTime = interval.computeNextOccurrence(task.scheduledAtMillis, ensureAfterMillis = now)
                    val updated = task.copy(
                        scheduledAtMillis = nextTime,
                        hasPendingDispatch = true,
                        lastTriggeredAtMillis = now,
                        lastError = "Scheduled time passed while inactive"
                    )
                    dao.update(updated)
                    alarmScheduler.schedule(updated)
                } else {
                    val updated = task.copy(
                        status = TaskStatus.DUE,
                        hasPendingDispatch = true,
                        lastTriggeredAtMillis = now,
                        lastError = "Scheduled time passed while inactive"
                    )
                    dao.update(updated)
                }
            } else {
                alarmScheduler.schedule(task)
            }
        }
    }

    companion object {
        private val dispatchMutex = Mutex()
    }
}
