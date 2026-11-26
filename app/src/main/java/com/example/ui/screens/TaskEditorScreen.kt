package com.example.ui.screens

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import com.example.ui.components.AppIcons
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.AppPermissionsState
import com.example.model.RepeatInterval
import com.example.scheduler.PickedContact
import com.example.scheduler.SmsIntentHelper
import com.example.ui.components.DateTimeMenuCard
import com.example.ui.components.RepeatIntervalCard
import com.example.ui.viewmodel.RecentRecipient
import com.example.ui.viewmodel.RepeatField
import com.example.ui.viewmodel.TaskEditorUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val QuickTemplates = listOf(
    "On my way now!",
    "Quick reminder:",
    "Running 10 mins late",
    "Happy Birthday!",
    "Checking in — free to chat?"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorScreen(
    uiState: TaskEditorUiState,
    permissionsState: AppPermissionsState,
    recentRecipients: List<RecentRecipient>,
    onRequestSmsAndContacts: () -> Unit,
    onBack: () -> Unit,
    onUpdateRecipient: (name: String, phone: String) -> Unit,
    onUpdateName: (String) -> Unit,
    onUpdatePhone: (String) -> Unit,
    onUpdateMessage: (String) -> Unit,
    onUpdateYear: (Int) -> Unit,
    onUpdateMonth: (Int) -> Unit,
    onUpdateDay: (Int) -> Unit,
    onUpdateHour: (Int) -> Unit,
    onUpdateMinute: (Int) -> Unit,
    onUpdateSecond: (Int) -> Unit,
    onApplyUtcDateMillis: (Long) -> Unit,
    onApplyTimeOfDay: (Int, Int, Int) -> Unit,
    onApplyQuickOffsetMinutes: (Int) -> Unit,
    onRepeatEnabledChange: (Boolean) -> Unit,
    onIncrementRepeatField: (RepeatField, Int) -> Unit,
    onUpdateRepeatField: (RepeatField, Int) -> Unit,
    onApplyRepeatPreset: (RepeatInterval) -> Unit,
    onApplyRepeatCodeString: (String) -> Boolean,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val hasSmsPermission = permissionsState.hasSendSms
    val hasContactsPermission = permissionsState.hasReadContacts
    var showContactsDialog by remember { mutableStateOf(false) }
    var deviceContacts by remember { mutableStateOf<List<PickedContact>>(emptyList()) }

    LaunchedEffect(uiState.savedSuccess) {
        if (uiState.savedSuccess) {
            onBack()
        }
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                val picked = SmsIntentHelper.extractContactFromUri(context, uri)
                if (picked != null) {
                    onUpdateRecipient(picked.displayName, picked.phoneNumber)
                } else {
                    scope.launch {
                        snackbarHostState.showSnackbar("Could not read phone number from selected contact.")
                    }
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.editingTaskId != null) "Edit Scheduled Text" else "Schedule Text",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to dashboard"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = onSave,
                        enabled = !uiState.isSaving,
                        modifier = Modifier.testTag("save_task_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Validation Error Banner
                AnimatedVisibility(visible = uiState.validationError != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.validationError.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                // 1. Recipient Card (Contacts Picker + Any Inputted Number)
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = "Recipient",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Recipient",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Choose from Contacts or enter any number",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    if (hasContactsPermission) {
                                        scope.launch {
                                            deviceContacts = withContext(Dispatchers.IO) {
                                                SmsIntentHelper.queryPhoneContacts(context)
                                            }
                                            showContactsDialog = true
                                        }
                                    } else {
                                        onRequestSmsAndContacts()
                                    }
                                },
                                modifier = Modifier.testTag("pick_contact_button")
                            ) {
                                Icon(
                                    imageVector = AppIcons.Contacts,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Contacts")
                            }
                        }

                        OutlinedTextField(
                            value = uiState.recipientPhone,
                            onValueChange = onUpdatePhone,
                            label = { Text("Phone Number") },
                            placeholder = { Text("+1 (555) 234-5678") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Phone,
                                    contentDescription = null
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("phone_number_input")
                        )

                        OutlinedTextField(
                            value = uiState.recipientName,
                            onValueChange = onUpdateName,
                            label = { Text("Contact Name (Optional)") },
                            placeholder = { Text("e.g., Jordan") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contact_name_input")
                        )

                        if (recentRecipients.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "RECENT RECIPIENTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    recentRecipients.forEach { recent ->
                                        AssistChip(
                                            onClick = { onUpdateRecipient(recent.name, recent.phone) },
                                            label = {
                                                Text(
                                                    if (recent.name.isNotBlank()) recent.name else recent.phone
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Message Composer Card
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.Sms,
                                        contentDescription = "Message",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Text Message",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val chars = uiState.messageBody.length
                                val segments = if (chars == 0) 0 else ((chars - 1) / 160) + 1
                                Text(
                                    text = "$chars chars • $segments SMS segment${if (segments == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = uiState.messageBody,
                            onValueChange = onUpdateMessage,
                            label = { Text("Outgoing Message") },
                            placeholder = { Text("Write the message to send on schedule...") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("message_body_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickTemplates.forEach { template ->
                                AssistChip(
                                    onClick = {
                                        val next = if (uiState.messageBody.isBlank()) {
                                            template
                                        } else {
                                            "${uiState.messageBody.trimEnd()} $template"
                                        }
                                        onUpdateMessage(next)
                                    },
                                    label = { Text(template) }
                                )
                            }
                        }
                    }
                }

                // 3. Date & Time Selector Menu Card (Day, Month, Year, Time of Day)
                DateTimeMenuCard(
                    parts = uiState.dateTimeParts,
                    onYearSelected = onUpdateYear,
                    onMonthSelected = onUpdateMonth,
                    onDaySelected = onUpdateDay,
                    onHourSelected = onUpdateHour,
                    onMinuteSelected = onUpdateMinute,
                    onSecondSelected = onUpdateSecond,
                    onDatePickedUtcMillis = onApplyUtcDateMillis,
                    onQuickTimeOfDay = onApplyTimeOfDay,
                    onQuickOffsetMinutes = onApplyQuickOffsetMinutes
                )

                // 4. Repeat Option Card (00:00:00:00:00:00 SS:MM:HH:DD:MM:YY)
                RepeatIntervalCard(
                    repeatEnabled = uiState.repeatEnabled,
                    repeatInterval = uiState.repeatInterval,
                    baseScheduledMillis = uiState.dateTimeParts.toEpochMillis(),
                    onRepeatEnabledChange = onRepeatEnabledChange,
                    onIncrementField = onIncrementRepeatField,
                    onUpdateField = onUpdateRepeatField,
                    onApplyPreset = onApplyRepeatPreset,
                    onApplyCodeString = onApplyRepeatCodeString
                )

                // 5. Automatic Background Dispatch Info & Permission Card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (hasSmsPermission && hasContactsPermission) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (hasSmsPermission && hasContactsPermission) {
                                    "Automatic Background SMS & Contacts are enabled. PulseText will send this text automatically at the scheduled time, even when the app is closed."
                                } else {
                                    "Grant SMS & Contacts permissions so PulseText can read your contacts and send scheduled texts automatically in the background."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!hasSmsPermission || !hasContactsPermission) {
                            FilledTonalButton(
                                onClick = onRequestSmsAndContacts,
                                modifier = Modifier.testTag("editor_grant_sms_button")
                            ) {
                                Text("Allow SMS & Contacts")
                            }
                        }
                    }
                }

                Button(
                    onClick = onSave,
                    enabled = !uiState.isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("bottom_save_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = if (uiState.editingTaskId != null) "Update Scheduled Message" else "Schedule Message",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showContactsDialog) {
        ContactsPickerDialog(
            contacts = deviceContacts,
            onDismiss = { showContactsDialog = false },
            onSelectContact = { picked ->
                onUpdateRecipient(picked.displayName, picked.phoneNumber)
                showContactsDialog = false
            },
            onOpenSystemPicker = {
                showContactsDialog = false
                runCatching {
                    contactPickerLauncher.launch(SmsIntentHelper.createPickPhoneContactIntent())
                }.onFailure {
                    scope.launch {
                        snackbarHostState.showSnackbar("System contacts picker unavailable.")
                    }
                }
            }
        )
    }
}

@Composable
private fun ContactsPickerDialog(
    contacts: List<PickedContact>,
    onDismiss: () -> Unit,
    onSelectContact: (PickedContact) -> Unit,
    onOpenSystemPicker: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(contacts, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) contacts
        else contacts.filter {
            it.displayName.contains(trimmed, ignoreCase = true) ||
                it.phoneNumber.contains(trimmed, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Contact") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name or number") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = if (contacts.isEmpty()) "No phone contacts found on this device." else "No contacts match \"$query\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        items(filtered) { contact ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectContact(contact) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = contact.displayName.ifBlank { contact.phoneNumber },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (contact.displayName.isNotBlank()) {
                                    Text(
                                        text = contact.phoneNumber,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenSystemPicker) {
                Text("System Picker")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
