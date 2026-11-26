package com.example.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scheduled_messages")
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val recipientName: String = "",
    val recipientPhone: String,
    val messageBody: String,
    val scheduledAtMillis: Long,
    val repeatEnabled: Boolean = false,
    val repeatSeconds: Int = 0,
    val repeatMinutes: Int = 0,
    val repeatHours: Int = 0,
    val repeatDays: Int = 0,
    val repeatMonths: Int = 0,
    val repeatYears: Int = 0,
    val status: TaskStatus = TaskStatus.SCHEDULED,
    val hasPendingDispatch: Boolean = false,
    val sentCount: Int = 0,
    val lastTriggeredAtMillis: Long? = null,
    val lastError: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun repeatInterval(): RepeatInterval = RepeatInterval(
        seconds = repeatSeconds,
        minutes = repeatMinutes,
        hours = repeatHours,
        days = repeatDays,
        months = repeatMonths,
        years = repeatYears
    )

    fun displayRecipient(): String =
        if (recipientName.isNotBlank()) recipientName else recipientPhone

    fun initials(): String {
        val label = recipientName.trim()
        if (label.isNotEmpty()) {
            val words = label.split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                words.size >= 2 -> "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
                words.size == 1 -> words[0].take(2).uppercase()
                else -> "#"
            }
        }
        val digits = recipientPhone.filter { it.isDigit() }
        return if (digits.length >= 2) digits.takeLast(2) else "#"
    }
}
