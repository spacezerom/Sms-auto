package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import com.example.ui.components.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.AppPermissionsState
import com.example.R
import com.example.model.ScheduleTimeFormatter
import com.example.model.ScheduledMessageEntity
import com.example.model.TaskStatus
import com.example.scheduler.AlarmScheduler
import com.example.scheduler.BackgroundSmsSender
import com.example.scheduler.NotificationHelper
import com.example.scheduler.SmsIntentHelper
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.DashboardFilter
import com.example.ui.viewmodel.DashboardUiState
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    permissionsState: AppPermissionsState,
    events: SharedFlow<String>,
    onRequestSmsAndContacts: () -> Unit,
    onSelectFilter: (DashboardFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onCreateNew: () -> Unit,
    onEditTask: (Long) -> Unit,
    onToggleActive: (ScheduledMessageEntity, Boolean) -> Unit,
    onSendNowAuto: (ScheduledMessageEntity) -> Unit,
    onDuplicateTask: (ScheduledMessageEntity) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onMarkDispatched: (Long, Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val hasSmsPermission = permissionsState.hasSendSms
    val hasContactsPermission = permissionsState.hasReadContacts
    var hasNotifPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var canExactAlarm by remember {
        mutableStateOf(AlarmScheduler(context).canScheduleExactAlarms())
    }
    var pendingDeleteTask by remember { mutableStateOf<ScheduledMessageEntity?>(null) }

    LaunchedEffect(events) {
        events.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = NotificationHelper.hasNotificationPermission(context)
                canExactAlarm = AlarmScheduler(context).canScheduleExactAlarms()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    val sendTaskAutomaticallyOrRequest: (ScheduledMessageEntity) -> Unit = { task ->
        if (BackgroundSmsSender.hasSendSmsPermission(context)) {
            onSendNowAuto(task)
        } else {
            onRequestSmsAndContacts()
        }
    }

    val launchManualSmsFallback: (ScheduledMessageEntity) -> Unit = { task ->
        val launched = SmsIntentHelper.launchSmsComposer(context, task.recipientPhone, task.messageBody)
        if (launched) {
            onMarkDispatched(task.id, true)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("No SMS messaging app found on this device.")
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateNew,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Schedule new text"
                    )
                },
                text = { Text("Schedule Text") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_schedule_text")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Editorial Top Header
                item {
                    DashboardHeader(
                        hasSmsPermission = hasSmsPermission,
                        onCreateNew = onCreateNew
                    )
                }

                // Permission Readiness Banner (SEND_SMS, READ_CONTACTS, POST_NOTIFICATIONS, Exact Alarm)
                if (!hasSmsPermission || !hasContactsPermission || !hasNotifPermission || !canExactAlarm) {
                    item {
                        PermissionReadinessBanner(
                            needsSms = !hasSmsPermission,
                            needsContacts = !hasContactsPermission,
                            needsNotification = !hasNotifPermission,
                            needsExactAlarm = !canExactAlarm,
                            onGrantSmsAndContacts = onRequestSmsAndContacts,
                            onGrantNotification = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenExactAlarmSettings = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    val intent = Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    runCatching { context.startActivity(intent) }
                                }
                            }
                        )
                    }
                }

                // Hero Summary Bento Card
                item {
                    HeroSummaryCard(uiState = uiState)
                }

                // Attention / Retry Spotlight (e.g. failed send or missed while powered off)
                if (uiState.dueTasks.isNotEmpty()) {
                    item {
                        Text(
                            text = "NEEDS ATTENTION (${uiState.dueTasks.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(uiState.dueTasks, key = { "due_${it.id}" }) { dueTask ->
                        AttentionDispatchCard(
                            task = dueTask,
                            onRetryAutoSend = { sendTaskAutomaticallyOrRequest(dueTask) },
                            onOpenMessagesFallback = { launchManualSmsFallback(dueTask) },
                            onDismiss = { onMarkDispatched(dueTask.id, false) }
                        )
                    }
                }

                // Search + Filter Chips
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dashboard_search_input"),
                            placeholder = { Text("Search recipient, phone number, or message") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search tasks"
                                )
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search"
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DashboardFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = uiState.selectedFilter == filter,
                                    onClick = { onSelectFilter(filter) },
                                    label = { Text(filter.label) },
                                    modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Empty State or Task Cards
                if (uiState.filteredTasks.isEmpty()) {
                    item {
                        EmptyScheduleCard(
                            hasAnyTasks = uiState.allTasks.isNotEmpty(),
                            onCreateNew = onCreateNew,
                            onResetFilter = {
                                onSelectFilter(DashboardFilter.ALL)
                                onSearchQueryChange("")
                            }
                        )
                    }
                } else {
                    items(uiState.filteredTasks, key = { it.id }) { task ->
                        ScheduledTaskCard(
                            task = task,
                            nowMillis = uiState.nowMillis,
                            onToggleActive = { active -> onToggleActive(task, active) },
                            onSendNow = { sendTaskAutomaticallyOrRequest(task) },
                            onEdit = { onEditTask(task.id) },
                            onDuplicate = {
                                onDuplicateTask(task)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Duplicated scheduled message.")
                                }
                            },
                            onDelete = { pendingDeleteTask = task }
                        )
                    }
                }
            }
        }
    }

    pendingDeleteTask?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTask = null },
            title = { Text("Delete Scheduled Text?") },
            text = {
                Text("Remove the scheduled message to ${target.displayRecipient()}?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTask(target.id)
                        pendingDeleteTask = null
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTask = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DashboardHeader(
    hasSmsPermission: Boolean,
    onCreateNew: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PulseText",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasSmsPermission) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    }
                ) {
                    Text(
                        text = if (hasSmsPermission) "AUTO SMS ON" else "SMS PERMISSION",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasSmsPermission) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "Automatic Background SMS Scheduler",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            onClick = onCreateNew,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("header_new_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "New",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun HeroSummaryCard(uiState: DashboardUiState) {
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.84f)
        )
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NEXT AUTOMATIC DISPATCH",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    val next = uiState.nextUpcomingTask
                    if (next != null) {
                        Text(
                            text = ScheduleTimeFormatter.formatCountdown(
                                targetMillis = next.scheduledAtMillis,
                                nowMillis = uiState.nowMillis
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = "To ${next.displayRecipient()} • ${ScheduleTimeFormatter.formatCompactDateTime(next.scheduledAtMillis)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Queue Clear",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = "Tap + Schedule Text to queue an automatic SMS",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricPill(label = "Active", value = uiState.activeCount.toString())
                MetricPill(label = "Repeating", value = uiState.repeatingCount.toString())
                MetricPill(label = "Attention", value = uiState.dueCount.toString())
                MetricPill(label = "Sent", value = uiState.totalSentCount.toString())
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun PermissionReadinessBanner(
    needsSms: Boolean,
    needsContacts: Boolean,
    needsNotification: Boolean,
    needsExactAlarm: Boolean,
    onGrantSmsAndContacts: () -> Unit,
    onGrantNotification: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (needsSms || needsContacts) AppIcons.Sms else Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = if (needsSms || needsContacts) {
                        "Grant SMS & Contacts Permissions"
                    } else {
                        "Enable Reliable Dispatch Timing"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            Text(
                text = buildString {
                    if (needsSms || needsContacts) {
                        append("Allow SMS and Contacts access so PulseText can pick contacts and send scheduled texts automatically in the background. ")
                    }
                    if (needsNotification || needsExactAlarm) {
                        append("Allow alerts and exact timing for second-accurate delivery.")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (needsSms || needsContacts) {
                    Button(
                        onClick = onGrantSmsAndContacts,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary
                        ),
                        modifier = Modifier.testTag("grant_sms_button")
                    ) {
                        Text(
                            when {
                                needsSms && needsContacts -> "Allow SMS & Contacts"
                                needsSms -> "Allow Auto-SMS"
                                else -> "Allow Contacts"
                            }
                        )
                    }
                }
                if (needsNotification) {
                    OutlinedButton(
                        onClick = onGrantNotification,
                        modifier = Modifier.testTag("grant_notifications_button")
                    ) {
                        Text("Allow Alerts")
                    }
                }
                if (needsExactAlarm) {
                    OutlinedButton(
                        onClick = onOpenExactAlarmSettings,
                        modifier = Modifier.testTag("grant_exact_alarm_button")
                    ) {
                        Text("Exact Timing")
                    }
                }
            }
        }
    }
}

@Composable
private fun AttentionDispatchCard(
    task: ScheduledMessageEntity,
    onRetryAutoSend: () -> Unit,
    onOpenMessagesFallback: () -> Unit,
    onDismiss: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.displayRecipient(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (task.recipientName.isNotBlank()) {
                        Text(
                            text = task.recipientPhone,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiary
                ) {
                    Text(
                        text = if (task.lastError != null) "RETRY" else "DUE NOW",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!task.lastError.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = task.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Text(
                text = task.messageBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRetryAutoSend,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("retry_send_button_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send SMS Now")
                }
                OutlinedButton(
                    onClick = onOpenMessagesFallback,
                    modifier = Modifier.testTag("fallback_messages_button_${task.id}")
                ) {
                    Text("Messages")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_due_button_${task.id}")
                ) {
                    Text("Dismiss")
                }
            }
        }
    }
}

@Composable
private fun ScheduledTaskCard(
    task: ScheduledMessageEntity,
    nowMillis: Long,
    onToggleActive: (Boolean) -> Unit,
    onSendNow: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val interval = remember(task) { task.repeatInterval() }
    val isRepeating = task.repeatEnabled && interval.isNonZero()
    val isScheduled = task.status == TaskStatus.SCHEDULED

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Recipient Header Row + Active Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = when (task.status) {
                        TaskStatus.SCHEDULED -> MaterialTheme.colorScheme.primaryContainer
                        TaskStatus.DUE -> MaterialTheme.colorScheme.tertiaryContainer
                        TaskStatus.PAUSED -> MaterialTheme.colorScheme.surfaceVariant
                        TaskStatus.SENT -> MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = task.initials(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.displayRecipient(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (task.recipientName.isNotBlank()) task.recipientPhone else "Manual Number",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                if (task.status == TaskStatus.SCHEDULED || task.status == TaskStatus.PAUSED) {
                    Switch(
                        checked = isScheduled,
                        onCheckedChange = onToggleActive,
                        modifier = Modifier.testTag("task_toggle_${task.id}")
                    )
                } else {
                    StatusChip(status = task.status)
                }
            }

            // Message Body Box
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = task.messageBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(12.dp),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Schedule Timestamp + Repeat Code Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = AppIcons.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = ScheduleTimeFormatter.formatCompactDateTime(task.scheduledAtMillis),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isScheduled) {
                            Text(
                                text = ScheduleTimeFormatter.formatCountdown(task.scheduledAtMillis, nowMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isRepeating) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isRepeating) {
                            Icon(
                                imageVector = AppIcons.Repeat,
                                contentDescription = "Repeating",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = if (isRepeating) interval.formatCode() else "One-time",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isRepeating) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = task.sentCount > 0) {
                Text(
                    text = "Auto-sent ${task.sentCount} ${if (task.sentCount == 1) "time" else "times"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Quick Actions Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onSendNow,
                    modifier = Modifier.testTag("task_send_now_${task.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send Now")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_edit_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit task"
                        )
                    }
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_duplicate_${task.id}")
                    ) {
                        Icon(
                            imageVector = AppIcons.ContentCopy,
                            contentDescription = "Duplicate task"
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_delete_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete task",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(status: TaskStatus) {
    val (label, icon, container, content) = when (status) {
        TaskStatus.DUE -> Quad(
            "Retry",
            AppIcons.Alarm,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        TaskStatus.PAUSED -> Quad(
            "Paused",
            AppIcons.PauseCircleOutline,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        TaskStatus.SENT -> Quad(
            "Sent",
            Icons.Rounded.CheckCircle,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        TaskStatus.SCHEDULED -> Quad(
            "Scheduled",
            AppIcons.Schedule,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = container
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = content)
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = content)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun EmptyScheduleCard(
    hasAnyTasks: Boolean,
    onCreateNew: () -> Unit,
    onResetFilter: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!hasAnyTasks) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_schedule_1795490590557),
                    contentDescription = "Empty schedule illustration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .height(160.dp)
                        .clip(MaterialTheme.shapes.medium)
                )
            }
            Text(
                text = if (hasAnyTasks) "No matching scheduled texts" else "No scheduled texts yet",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (hasAnyTasks) {
                    "Try clearing your search or switching filter tabs."
                } else {
                    "Schedule an automatic SMS to any contact or phone number with exact date, time, and 00:00:00:00:00:00 repeat cadence."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = if (hasAnyTasks) onResetFilter else onCreateNew,
                modifier = Modifier.testTag("empty_cta_button")
            ) {
                Text(if (hasAnyTasks) "Show All Tasks" else "Schedule First Message")
            }
        }
    }
}
