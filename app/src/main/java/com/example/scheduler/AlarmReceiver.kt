package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(AlarmScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        // Hand off exact-timestamp dispatch immediately to WorkManager's ScheduledSmsWorker
        AlarmScheduler(context.applicationContext).enqueueImmediateDispatch(taskId)
    }
}
