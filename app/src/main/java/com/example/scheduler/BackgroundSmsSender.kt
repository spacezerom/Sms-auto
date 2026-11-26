package com.example.scheduler

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.model.ScheduledMessageEntity

sealed class SmsSendDispatchResult {
    data object Submitted : SmsSendDispatchResult()
    data class Failed(val reason: String, val missingPermission: Boolean = false) : SmsSendDispatchResult()
}

object BackgroundSmsSender {

    fun hasSendSmsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun sendSms(context: Context, task: ScheduledMessageEntity): SmsSendDispatchResult {
        if (!hasSendSmsPermission(context)) {
            return SmsSendDispatchResult.Failed(
                reason = "SMS permission not granted",
                missingPermission = true
            )
        }

        val destination = task.recipientPhone.trim()
        val body = task.messageBody
        if (destination.isEmpty() || body.isEmpty()) {
            return SmsSendDispatchResult.Failed(reason = "Recipient phone or message is empty")
        }

        val smsManager = resolveSmsManager(context)
            ?: return SmsSendDispatchResult.Failed(reason = "SMS service unavailable on this device")

        return try {
            val parts = smsManager.divideMessage(body)
            val requestCodeBase = (task.id * 100L + (System.currentTimeMillis() % 90L)).toInt()
            if (parts.size > 1) {
                val sentIntents = ArrayList<PendingIntent>(parts.size)
                for (i in parts.indices) {
                    sentIntents.add(createSentPendingIntent(context, task.id, requestCodeBase + i, partIndex = i))
                }
                smsManager.sendMultipartTextMessage(destination, null, parts, sentIntents, null)
            } else {
                val sentIntent = createSentPendingIntent(context, task.id, requestCodeBase, partIndex = 0)
                smsManager.sendTextMessage(destination, null, body, sentIntent, null)
            }
            SmsSendDispatchResult.Submitted
        } catch (e: SecurityException) {
            SmsSendDispatchResult.Failed(
                reason = e.message ?: "SMS permission denied",
                missingPermission = true
            )
        } catch (e: IllegalArgumentException) {
            SmsSendDispatchResult.Failed(reason = e.message ?: "Invalid phone number or message")
        } catch (e: Exception) {
            SmsSendDispatchResult.Failed(reason = e.message ?: "Failed to queue SMS")
        }
    }

    private fun resolveSmsManager(context: Context): SmsManager? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
                ?: @Suppress("DEPRECATION") SmsManager.getDefault()
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }

    private fun createSentPendingIntent(
        context: Context,
        taskId: Long,
        requestCode: Int,
        partIndex: Int
    ): PendingIntent {
        val intent = Intent(context, SmsSentStatusReceiver::class.java).apply {
            action = SmsSentStatusReceiver.ACTION_SMS_SENT_STATUS
            putExtra(SmsSentStatusReceiver.EXTRA_TASK_ID, taskId)
            putExtra(SmsSentStatusReceiver.EXTRA_PART_INDEX, partIndex)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
