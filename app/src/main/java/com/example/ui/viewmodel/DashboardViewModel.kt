package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AutoDispatchOutcome
import com.example.data.ScheduledMessageRepository
import com.example.model.ScheduledMessageEntity
import com.example.model.TaskStatus
import com.example.scheduler.AlarmScheduler
import com.example.scheduler.NotificationHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DashboardFilter(val label: String) {
    ALL("All"),
    DUE("Attention"),
    SCHEDULED("Scheduled"),
    REPEATING("Repeating"),
    PAUSED("Paused"),
    SENT("Sent")
}

data class RecentRecipient(
    val name: String,
    val phone: String
)

data class DashboardUiState(
    val allTasks: List<ScheduledMessageEntity> = emptyList(),
    val filteredTasks: List<ScheduledMessageEntity> = emptyList(),
    val dueTasks: List<ScheduledMessageEntity> = emptyList(),
    val nextUpcomingTask: ScheduledMessageEntity? = null,
    val activeCount: Int = 0,
    val repeatingCount: Int = 0,
    val dueCount: Int = 0,
    val totalSentCount: Int = 0,
    val selectedFilter: DashboardFilter = DashboardFilter.ALL,
    val searchQuery: String = "",
    val nowMillis: Long = System.currentTimeMillis(),
    val recentRecipients: List<RecentRecipient> = emptyList()
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ScheduledMessageRepository
    private val selectedFilter = MutableStateFlow(DashboardFilter.ALL)
    private val searchQuery = MutableStateFlow("")
    private val handlingDueIds = mutableSetOf<Long>()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    init {
        val dao = AppDatabase.getInstance(application).scheduledMessageDao()
        val scheduler = AlarmScheduler(application)
        repository = ScheduledMessageRepository(dao, scheduler)
        viewModelScope.launch {
            repository.rescheduleAllActive()
        }
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.allTasks,
        selectedFilter,
        searchQuery,
        tickerFlow
    ) { tasks, filter, query, now ->
        checkExpiredActiveTasks(tasks, now)

        val dueTasks = tasks.filter { it.hasPendingDispatch || it.status == TaskStatus.DUE }
        val scheduledTasks = tasks.filter { it.status == TaskStatus.SCHEDULED }
        val nextUpcoming = scheduledTasks
            .filter { it.scheduledAtMillis > now }
            .minByOrNull { it.scheduledAtMillis }

        val filtered = tasks.filter { task ->
            val matchesFilter = when (filter) {
                DashboardFilter.ALL -> true
                DashboardFilter.DUE -> task.hasPendingDispatch || task.status == TaskStatus.DUE
                DashboardFilter.SCHEDULED -> task.status == TaskStatus.SCHEDULED
                DashboardFilter.REPEATING -> task.repeatEnabled && task.repeatInterval().isNonZero()
                DashboardFilter.PAUSED -> task.status == TaskStatus.PAUSED
                DashboardFilter.SENT -> task.status == TaskStatus.SENT || task.sentCount > 0
            }
            val trimmed = query.trim()
            val matchesQuery = if (trimmed.isEmpty()) {
                true
            } else {
                task.recipientName.contains(trimmed, ignoreCase = true) ||
                    task.recipientPhone.contains(trimmed, ignoreCase = true) ||
                    task.messageBody.contains(trimmed, ignoreCase = true)
            }
            matchesFilter && matchesQuery
        }

        val recentRecipients = tasks
            .sortedByDescending { it.createdAtMillis }
            .distinctBy { it.recipientPhone.filter { ch -> ch.isDigit() || ch == '+' } }
            .take(8)
            .map { RecentRecipient(name = it.recipientName, phone = it.recipientPhone) }

        DashboardUiState(
            allTasks = tasks,
            filteredTasks = filtered,
            dueTasks = dueTasks,
            nextUpcomingTask = nextUpcoming,
            activeCount = scheduledTasks.size,
            repeatingCount = tasks.count {
                it.repeatEnabled && it.repeatInterval().isNonZero() && it.status != TaskStatus.SENT
            },
            dueCount = dueTasks.size,
            totalSentCount = tasks.sumOf { it.sentCount },
            selectedFilter = filter,
            searchQuery = query,
            nowMillis = now,
            recentRecipients = recentRecipients
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DashboardUiState()
    )

    private fun checkExpiredActiveTasks(tasks: List<ScheduledMessageEntity>, now: Long) {
        val expired = tasks.filter {
            it.status == TaskStatus.SCHEDULED && it.scheduledAtMillis <= now && it.id !in handlingDueIds
        }
        if (expired.isEmpty()) return
        viewModelScope.launch {
            expired.forEach { task ->
                if (handlingDueIds.add(task.id)) {
                    try {
                        when (val outcome = repository.dispatchTaskAutomatically(getApplication(), task.id)) {
                            is AutoDispatchOutcome.Submitted ->
                                _events.tryEmit("Sending scheduled SMS to ${outcome.task.displayRecipient()}...")
                            is AutoDispatchOutcome.Failed ->
                                _events.tryEmit("Auto-send failed for ${outcome.task.displayRecipient()}: ${outcome.reason}")
                            AutoDispatchOutcome.Skipped -> Unit
                        }
                    } finally {
                        handlingDueIds.remove(task.id)
                    }
                }
            }
        }
    }

    fun sendNowAutomatically(task: ScheduledMessageEntity) {
        viewModelScope.launch {
            NotificationHelper.cancelNotification(getApplication(), task.id)
            when (
                val outcome = repository.dispatchTaskAutomatically(
                    context = getApplication(),
                    taskId = task.id,
                    forceImmediate = true
                )
            ) {
                is AutoDispatchOutcome.Submitted ->
                    _events.tryEmit("Sending SMS to ${outcome.task.displayRecipient()}...")
                is AutoDispatchOutcome.Failed ->
                    _events.tryEmit("Failed to send to ${outcome.task.displayRecipient()}: ${outcome.reason}")
                AutoDispatchOutcome.Skipped -> Unit
            }
        }
    }

    fun setFilter(filter: DashboardFilter) {
        selectedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun toggleActive(task: ScheduledMessageEntity, active: Boolean) {
        viewModelScope.launch {
            repository.toggleActive(task, active)
        }
    }

    fun duplicateTask(task: ScheduledMessageEntity) {
        viewModelScope.launch {
            repository.duplicateTask(task)
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            NotificationHelper.cancelNotification(getApplication(), taskId)
            repository.deleteTask(taskId)
        }
    }

    fun markDispatched(taskId: Long, incrementSentCount: Boolean = true) {
        viewModelScope.launch {
            NotificationHelper.cancelNotification(getApplication(), taskId)
            repository.markDispatched(taskId, incrementSentCount)
        }
    }
}
