package com.example.scheduler

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import com.example.data.AppDatabase
import com.example.data.ScheduledMessageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsSentStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SMS_SENT_STATUS) return
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val partIndex = intent.getIntExtra(EXTRA_PART_INDEX, 0)
        if (taskId <= 0L) return

        // Only update/notify once for the primary part (partIndex == 0) or on any failure
        val code = resultCode
        val errorMessage = when (code) {
            Activity.RESULT_OK -> null
            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Carrier rejected or generic SMS failure"
            SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular service"
            SmsManager.RESULT_ERROR_NULL_PDU -> "Invalid SMS PDU"
            SmsManager.RESULT_ERROR_RADIO_OFF -> "Cellular radio is off / Airplane mode"
            else -> "SMS failed (code $code)"
        }

        if (code == Activity.RESULT_OK && partIndex > 0) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.getInstance(appContext).scheduledMessageDao()
                val scheduler = AlarmScheduler(appContext)
                val repository = ScheduledMessageRepository(dao, scheduler)
                val updatedTask = repository.recordAutoSendResult(
                    taskId = taskId,
                    success = errorMessage == null,
                    errorReason = errorMessage
                )
                if (updatedTask != null) {
                    if (errorMessage == null) {
                        NotificationHelper.showSentConfirmationNotification(appContext, updatedTask)
                    } else {
                        NotificationHelper.showSendFailedNotification(appContext, updatedTask, errorMessage)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT_STATUS = "com.example.ACTION_SMS_SENT_STATUS"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_PART_INDEX = "extra_part_index"
    }
}
