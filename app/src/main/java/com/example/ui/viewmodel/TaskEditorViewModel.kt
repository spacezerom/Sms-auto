package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ScheduledMessageRepository
import com.example.model.RepeatInterval
import com.example.model.ScheduleDateTimeParts
import com.example.model.ScheduledMessageEntity
import com.example.model.TaskStatus
import com.example.scheduler.AlarmScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

enum class RepeatField {
    SECONDS, MINUTES, HOURS, DAYS, MONTHS, YEARS
}

data class TaskEditorUiState(
    val editingTaskId: Long? = null,
    val recipientName: String = "",
    val recipientPhone: String = "",
    val messageBody: String = "",
    val dateTimeParts: ScheduleDateTimeParts = ScheduleDateTimeParts.fromEpochMillis(
        System.currentTimeMillis() + 5 * 60_000L
    ).copy(second = 0),
    val repeatEnabled: Boolean = false,
    val repeatInterval: RepeatInterval = RepeatInterval(days = 1),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val savedSuccess: Boolean = false,
    val validationError: String? = null
)

class TaskEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ScheduledMessageRepository
    private val _uiState = MutableStateFlow(TaskEditorUiState())
    val uiState: StateFlow<TaskEditorUiState> = _uiState.asStateFlow()

    private var loadedTaskId: Long? = null

    init {
        val dao = AppDatabase.getInstance(application).scheduledMessageDao()
        val scheduler = AlarmScheduler(application)
        repository = ScheduledMessageRepository(dao, scheduler)
    }

    fun initialize(taskId: Long?) {
        if (loadedTaskId == taskId && taskId != null) return
        loadedTaskId = taskId

        if (taskId == null || taskId <= 0L) {
            val defaultMillis = System.currentTimeMillis() + 5 * 60_000L
            _uiState.value = TaskEditorUiState(
                editingTaskId = null,
                dateTimeParts = ScheduleDateTimeParts.fromEpochMillis(defaultMillis).copy(second = 0)
            )
            return
        }

        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val existing = repository.getTask(taskId)
            if (existing != null) {
                val targetMillis = if (existing.scheduledAtMillis > System.currentTimeMillis()) {
                    existing.scheduledAtMillis
                } else {
                    System.currentTimeMillis() + 5 * 60_000L
                }
                _uiState.value = TaskEditorUiState(
                    editingTaskId = existing.id,
                    recipientName = existing.recipientName,
                    recipientPhone = existing.recipientPhone,
                    messageBody = existing.messageBody,
                    dateTimeParts = ScheduleDateTimeParts.fromEpochMillis(targetMillis),
                    repeatEnabled = existing.repeatEnabled,
                    repeatInterval = existing.repeatInterval().let {
                        if (it.isNonZero()) it else RepeatInterval(days = 1)
                    },
                    isLoading = false
                )
            } else {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun updateRecipient(name: String, phone: String) {
        _uiState.update {
            it.copy(
                recipientName = name,
                recipientPhone = phone,
                validationError = null
            )
        }
    }

    fun updateRecipientName(name: String) {
        _uiState.update { it.copy(recipientName = name, validationError = null) }
    }

    fun updateRecipientPhone(phone: String) {
        _uiState.update { it.copy(recipientPhone = phone, validationError = null) }
    }

    fun updateMessageBody(body: String) {
        _uiState.update { it.copy(messageBody = body, validationError = null) }
    }

    fun updateYear(year: Int) {
        _uiState.update { state ->
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(year = year).clampedDay(),
                validationError = null
            )
        }
    }

    fun updateMonth(month1To12: Int) {
        _uiState.update { state ->
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(month = month1To12.coerceIn(1, 12)).clampedDay(),
                validationError = null
            )
        }
    }

    fun updateDay(day: Int) {
        _uiState.update { state ->
            val maxDay = ScheduleDateTimeParts.daysInMonth(state.dateTimeParts.year, state.dateTimeParts.month)
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(day = day.coerceIn(1, maxDay)),
                validationError = null
            )
        }
    }

    fun updateHour24(hour: Int) {
        _uiState.update { state ->
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(hour24 = hour.coerceIn(0, 23)),
                validationError = null
            )
        }
    }

    fun updateMinute(minute: Int) {
        _uiState.update { state ->
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(minute = minute.coerceIn(0, 59)),
                validationError = null
            )
        }
    }

    fun updateSecond(second: Int) {
        _uiState.update { state ->
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(second = second.coerceIn(0, 59)),
                validationError = null
            )
        }
    }

    fun applyUtcDateMillis(utcDateMillis: Long) {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcDateMillis
        }
        _uiState.update { state ->
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(
                    year = utcCal.get(Calendar.YEAR),
                    month = utcCal.get(Calendar.MONTH) + 1,
                    day = utcCal.get(Calendar.DAY_OF_MONTH)
                ).clampedDay(),
                validationError = null
            )
        }
    }

    fun applyTimeOfDay(hour24: Int, minute: Int, second: Int = 0) {
        _uiState.update { state ->
            state.copy(
                dateTimeParts = state.dateTimeParts.copy(
                    hour24 = hour24.coerceIn(0, 23),
                    minute = minute.coerceIn(0, 59),
                    second = second.coerceIn(0, 59)
                ),
                validationError = null
            )
        }
    }

    fun applyQuickOffsetMinutes(minutesToAdd: Int) {
        val targetMillis = System.currentTimeMillis() + minutesToAdd * 60_000L
        _uiState.update { state ->
            state.copy(
                dateTimeParts = ScheduleDateTimeParts.fromEpochMillis(targetMillis).copy(second = 0),
                validationError = null
            )
        }
    }

    fun setRepeatEnabled(enabled: Boolean) {
        _uiState.update { state ->
            val currentInterval = state.repeatInterval
            state.copy(
                repeatEnabled = enabled,
                repeatInterval = if (enabled && !currentInterval.isNonZero()) {
                    RepeatInterval(days = 1)
                } else {
                    currentInterval
                },
                validationError = null
            )
        }
    }

    fun updateRepeatField(field: RepeatField, value: Int) {
        val clamped = value.coerceIn(0, 99)
        _uiState.update { state ->
            val cur = state.repeatInterval
            val updated = when (field) {
                RepeatField.SECONDS -> cur.copy(seconds = clamped)
                RepeatField.MINUTES -> cur.copy(minutes = clamped)
                RepeatField.HOURS -> cur.copy(hours = clamped)
                RepeatField.DAYS -> cur.copy(days = clamped)
                RepeatField.MONTHS -> cur.copy(months = clamped)
                RepeatField.YEARS -> cur.copy(years = clamped)
            }
            state.copy(repeatInterval = updated, validationError = null)
        }
    }

    fun incrementRepeatField(field: RepeatField, delta: Int) {
        val cur = _uiState.value.repeatInterval
        val nextVal = when (field) {
            RepeatField.SECONDS -> (cur.seconds + delta).let { if (it < 0) 99 else if (it > 99) 0 else it }
            RepeatField.MINUTES -> (cur.minutes + delta).let { if (it < 0) 99 else if (it > 99) 0 else it }
            RepeatField.HOURS -> (cur.hours + delta).let { if (it < 0) 99 else if (it > 99) 0 else it }
            RepeatField.DAYS -> (cur.days + delta).let { if (it < 0) 99 else if (it > 99) 0 else it }
            RepeatField.MONTHS -> (cur.months + delta).let { if (it < 0) 99 else if (it > 99) 0 else it }
            RepeatField.YEARS -> (cur.years + delta).let { if (it < 0) 99 else if (it > 99) 0 else it }
        }
        updateRepeatField(field, nextVal)
    }

    fun applyRepeatInterval(interval: RepeatInterval) {
        _uiState.update {
            it.copy(
                repeatEnabled = true,
                repeatInterval = interval.clamped(),
                validationError = null
            )
        }
    }

    fun applyRepeatCodeString(code: String): Boolean {
        val parsed = RepeatInterval.parse(code) ?: return false
        _uiState.update {
            it.copy(
                repeatInterval = parsed,
                validationError = null
            )
        }
        return true
    }

    fun clearValidationError() {
        _uiState.update { it.copy(validationError = null) }
    }

    fun saveTask() {
        val state = _uiState.value
        val cleanedPhone = state.recipientPhone.trim()
        val phoneDigits = cleanedPhone.filter { it.isDigit() }
        val cleanedMessage = state.messageBody.trim()
        val targetMillis = state.dateTimeParts.toEpochMillis()
        val now = System.currentTimeMillis()

        val error = when {
            phoneDigits.length < 3 -> "Enter a valid phone number or select a contact."
            cleanedMessage.isEmpty() -> "Enter the text message you want to schedule."
            targetMillis <= now + 1000L -> "Choose a scheduled date and time in the future."
            state.repeatEnabled && !state.repeatInterval.isNonZero() ->
                "Repeat cadence 00:00:00:00:00:00 must be greater than zero when Repeat is enabled."
            else -> null
        }

        if (error != null) {
            _uiState.update { it.copy(validationError = error) }
            return
        }

        _uiState.update { it.copy(isSaving = true, validationError = null) }
        viewModelScope.launch {
            val existing = state.editingTaskId?.let { repository.getTask(it) }
            val interval = if (state.repeatEnabled) state.repeatInterval.clamped() else RepeatInterval()
            val entity = ScheduledMessageEntity(
                id = existing?.id ?: 0L,
                recipientName = state.recipientName.trim(),
                recipientPhone = cleanedPhone,
                messageBody = cleanedMessage,
                scheduledAtMillis = targetMillis,
                repeatEnabled = state.repeatEnabled,
                repeatSeconds = interval.seconds,
                repeatMinutes = interval.minutes,
                repeatHours = interval.hours,
                repeatDays = interval.days,
                repeatMonths = interval.months,
                repeatYears = interval.years,
                status = TaskStatus.SCHEDULED,
                hasPendingDispatch = false,
                sentCount = existing?.sentCount ?: 0,
                lastTriggeredAtMillis = existing?.lastTriggeredAtMillis,
                createdAtMillis = existing?.createdAtMillis ?: now
            )
            repository.saveTask(entity)
            _uiState.update { it.copy(isSaving = false, savedSuccess = true) }
        }
    }
}
