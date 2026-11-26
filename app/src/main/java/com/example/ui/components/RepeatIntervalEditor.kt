package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.RepeatInterval
import com.example.model.ScheduleTimeFormatter
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.RepeatField
import java.util.Locale

private data class RepeatPreset(
    val label: String,
    val interval: RepeatInterval
)

private val RepeatPresets = listOf(
    RepeatPreset("30s", RepeatInterval(seconds = 30)),
    RepeatPreset("15m", RepeatInterval(minutes = 15)),
    RepeatPreset("1h", RepeatInterval(hours = 1)),
    RepeatPreset("Daily", RepeatInterval(days = 1)),
    RepeatPreset("Weekly", RepeatInterval(days = 7)),
    RepeatPreset("Monthly", RepeatInterval(months = 1)),
    RepeatPreset("Yearly", RepeatInterval(years = 1))
)

@Composable
fun RepeatIntervalCard(
    repeatEnabled: Boolean,
    repeatInterval: RepeatInterval,
    baseScheduledMillis: Long,
    onRepeatEnabledChange: (Boolean) -> Unit,
    onIncrementField: (RepeatField, Int) -> Unit,
    onUpdateField: (RepeatField, Int) -> Unit,
    onApplyPreset: (RepeatInterval) -> Unit,
    onApplyCodeString: (String) -> Boolean,
    modifier: Modifier = Modifier
) {
    var showRawCodeDialog by remember { mutableStateOf(false) }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (repeatEnabled) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Repeat,
                                contentDescription = "Repeat schedule",
                                tint = if (repeatEnabled) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Repeat Interval",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (repeatEnabled) repeatInterval.humanSummary() else "One-time message",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Switch(
                    checked = repeatEnabled,
                    onCheckedChange = onRepeatEnabledChange,
                    modifier = Modifier.testTag("repeat_toggle")
                )
            }

            AnimatedVisibility(visible = repeatEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Exact 00:00:00:00:00:00 SS:MM:HH:DD:MM:YY display + direct edit trigger
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { showRawCodeDialog = true }
                            .testTag("repeat_code_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = repeatInterval.formatCode(),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 21.sp,
                                    letterSpacing = 1.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit repeat code directly",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "SS : MM : HH : DD : MM : YY  (Sec : Min : Hrs : Days : Mos : Yrs)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Quick Repeat Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RepeatPresets.forEach { preset ->
                            val selected = repeatInterval == preset.interval
                            FilterChip(
                                selected = selected,
                                onClick = { onApplyPreset(preset.interval) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("preset_${preset.label.lowercase()}")
                            )
                        }
                    }

                    // 6-segment Steppers (2 rows x 3 columns)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RepeatUnitStepper(
                                label = "SEC",
                                value = repeatInterval.seconds,
                                onDecrement = { onIncrementField(RepeatField.SECONDS, -1) },
                                onIncrement = { onIncrementField(RepeatField.SECONDS, 1) },
                                onSetDirect = { onUpdateField(RepeatField.SECONDS, it) },
                                modifier = Modifier.weight(1f),
                                testTagPrefix = "repeat_sec"
                            )
                            RepeatUnitStepper(
                                label = "MIN",
                                value = repeatInterval.minutes,
                                onDecrement = { onIncrementField(RepeatField.MINUTES, -1) },
                                onIncrement = { onIncrementField(RepeatField.MINUTES, 1) },
                                onSetDirect = { onUpdateField(RepeatField.MINUTES, it) },
                                modifier = Modifier.weight(1f),
                                testTagPrefix = "repeat_min"
                            )
                            RepeatUnitStepper(
                                label = "HRS",
                                value = repeatInterval.hours,
                                onDecrement = { onIncrementField(RepeatField.HOURS, -1) },
                                onIncrement = { onIncrementField(RepeatField.HOURS, 1) },
                                onSetDirect = { onUpdateField(RepeatField.HOURS, it) },
                                modifier = Modifier.weight(1f),
                                testTagPrefix = "repeat_hrs"
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RepeatUnitStepper(
                                label = "DAY",
                                value = repeatInterval.days,
                                onDecrement = { onIncrementField(RepeatField.DAYS, -1) },
                                onIncrement = { onIncrementField(RepeatField.DAYS, 1) },
                                onSetDirect = { onUpdateField(RepeatField.DAYS, it) },
                                modifier = Modifier.weight(1f),
                                testTagPrefix = "repeat_day"
                            )
                            RepeatUnitStepper(
                                label = "MON",
                                value = repeatInterval.months,
                                onDecrement = { onIncrementField(RepeatField.MONTHS, -1) },
                                onIncrement = { onIncrementField(RepeatField.MONTHS, 1) },
                                onSetDirect = { onUpdateField(RepeatField.MONTHS, it) },
                                modifier = Modifier.weight(1f),
                                testTagPrefix = "repeat_mon"
                            )
                            RepeatUnitStepper(
                                label = "YRS",
                                value = repeatInterval.years,
                                onDecrement = { onIncrementField(RepeatField.YEARS, -1) },
                                onIncrement = { onIncrementField(RepeatField.YEARS, 1) },
                                onSetDirect = { onUpdateField(RepeatField.YEARS, it) },
                                modifier = Modifier.weight(1f),
                                testTagPrefix = "repeat_yrs"
                            )
                        }
                    }

                    // Next 3 Occurrences Preview
                    val upcoming = remember(baseScheduledMillis, repeatInterval) {
                        repeatInterval.computeNextOccurrences(baseScheduledMillis, count = 3)
                    }
                    if (upcoming.isNotEmpty()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Next Occurrences Preview",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                upcoming.forEachIndexed { index, millis ->
                                    Text(
                                        text = "#${index + 2}  ${ScheduleTimeFormatter.formatCompactDateTime(millis)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRawCodeDialog) {
        RawRepeatCodeDialog(
            initialCode = repeatInterval.formatCode(),
            onDismiss = { showRawCodeDialog = false },
            onConfirm = { code ->
                if (onApplyCodeString(code)) {
                    showRawCodeDialog = false
                }
            }
        )
    }
}

@Composable
private fun RepeatUnitStepper(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onSetDirect: (Int) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var showEditNumber by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            width = 1.dp,
            color = if (value > 0) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (value > 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showEditNumber = true }
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = String.format(Locale.US, "%02d", value),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .testTag("${testTagPrefix}_dec")
                ) {
                    Icon(
                        imageVector = AppIcons.Remove,
                        contentDescription = "Decrease $label",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .testTag("${testTagPrefix}_inc")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Increase $label",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }

    if (showEditNumber) {
        var text by remember(value) { mutableStateOf(value.toString()) }
        AlertDialog(
            onDismissRequest = { showEditNumber = false },
            title = { Text("Set $label (00–99)") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input ->
                        if (input.length <= 2 && input.all { it.isDigit() }) {
                            text = input
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(label) }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetDirect(text.toIntOrNull()?.coerceIn(0, 99) ?: 0)
                        showEditNumber = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNumber = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun RawRepeatCodeDialog(
    initialCode: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var codeText by remember { mutableStateOf(initialCode) }
    var invalidFormat by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter Repeat Cadence") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Format: 00:00:00:00:00:00\n(Seconds : Minutes : Hours : Days : Months : Years)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = codeText,
                    onValueChange = {
                        codeText = it
                        invalidFormat = false
                    },
                    singleLine = true,
                    isError = invalidFormat,
                    label = { Text("SS:MM:HH:DD:MM:YY") },
                    supportingText = if (invalidFormat) {
                        { Text("Use 6 two-digit numbers separated by colons, e.g. 00:15:00:00:00:00") }
                    } else null
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = RepeatInterval.parse(codeText)
                    if (parsed != null) {
                        onConfirm(parsed.formatCode())
                    } else {
                        invalidFormat = true
                    }
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
