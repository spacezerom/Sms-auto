package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ScheduleDateTimeParts
import com.example.model.ScheduleTimeFormatter
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private val MonthNames = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeMenuCard(
    parts: ScheduleDateTimeParts,
    onYearSelected: (Int) -> Unit,
    onMonthSelected: (Int) -> Unit,
    onDaySelected: (Int) -> Unit,
    onHourSelected: (Int) -> Unit,
    onMinuteSelected: (Int) -> Unit,
    onSecondSelected: (Int) -> Unit,
    onDatePickedUtcMillis: (Long) -> Unit,
    onQuickTimeOfDay: (hour24: Int, minute: Int, second: Int) -> Unit,
    onQuickOffsetMinutes: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var showCalendarDialog by remember { mutableStateOf(false) }
    var showClockDialog by remember { mutableStateOf(false) }

    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val yearOptions = remember(currentYear) { (currentYear..(currentYear + 10)).toList() }
    val monthOptions = remember { (1..12).toList() }
    val maxDayInMonth = remember(parts.year, parts.month) {
        ScheduleDateTimeParts.daysInMonth(parts.year, parts.month)
    }
    val dayOptions = remember(maxDayInMonth) { (1..maxDayInMonth).toList() }
    val hourOptions = remember { (0..23).toList() }
    val sixtyOptions = remember { (0..59).toList() }

    val scheduledMillis = remember(parts) { parts.toEpochMillis() }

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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.CalendarMonth,
                                contentDescription = "Schedule date and time",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Date & Time Menu",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Select day, month, year & time of day",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Live Target Date/Time Summary Pill
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = ScheduleTimeFormatter.formatFullDateTime(scheduledMillis),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = ScheduleTimeFormatter.formatCountdown(scheduledMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Day, Month, Year Menu Row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "DATE (DAY • MONTH • YEAR)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { showCalendarDialog = true },
                        modifier = Modifier.testTag("open_calendar_dialog_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Calendar")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MenuSelectorField(
                        label = "Day",
                        selectedDisplay = String.format(Locale.US, "%02d", parts.day),
                        options = dayOptions,
                        optionLabel = { String.format(Locale.US, "%02d", it) },
                        onSelected = onDaySelected,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_day")
                    )
                    MenuSelectorField(
                        label = "Month",
                        selectedDisplay = MonthNames[(parts.month - 1).coerceIn(0, 11)],
                        options = monthOptions,
                        optionLabel = { "${String.format(Locale.US, "%02d", it)} - ${MonthNames[it - 1]}" },
                        onSelected = onMonthSelected,
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("menu_month")
                    )
                    MenuSelectorField(
                        label = "Year",
                        selectedDisplay = parts.year.toString(),
                        options = yearOptions,
                        optionLabel = { it.toString() },
                        onSelected = onYearSelected,
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("menu_year")
                    )
                }
            }

            // Time of Day Menu Row (Hour, Minute, Second)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TIME OF DAY (HR • MIN • SEC)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { showClockDialog = true },
                        modifier = Modifier.testTag("open_clock_dialog_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clock Dial")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MenuSelectorField(
                        label = "Hour",
                        selectedDisplay = formatHour12Short(parts.hour24),
                        options = hourOptions,
                        optionLabel = { formatHourOption(it) },
                        onSelected = onHourSelected,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("menu_hour")
                    )
                    MenuSelectorField(
                        label = "Min",
                        selectedDisplay = String.format(Locale.US, "%02d", parts.minute),
                        options = sixtyOptions,
                        optionLabel = { String.format(Locale.US, "%02d min", it) },
                        onSelected = onMinuteSelected,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_minute")
                    )
                    MenuSelectorField(
                        label = "Sec",
                        selectedDisplay = String.format(Locale.US, "%02d", parts.second),
                        options = sixtyOptions,
                        optionLabel = { String.format(Locale.US, "%02d sec", it) },
                        onSelected = onSecondSelected,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("menu_second")
                    )
                }
            }

            // Quick Time-of-Day Presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = { onQuickOffsetMinutes(2) },
                    label = { Text("+2 min") }
                )
                AssistChip(
                    onClick = { onQuickOffsetMinutes(15) },
                    label = { Text("+15 min") }
                )
                AssistChip(
                    onClick = { onQuickOffsetMinutes(60) },
                    label = { Text("+1 hr") }
                )
                AssistChip(
                    onClick = { onQuickTimeOfDay(9, 0, 0) },
                    label = { Text("Morning 9:00 AM") }
                )
                AssistChip(
                    onClick = { onQuickTimeOfDay(12, 0, 0) },
                    label = { Text("Noon 12:00 PM") }
                )
                AssistChip(
                    onClick = { onQuickTimeOfDay(18, 0, 0) },
                    label = { Text("Evening 6:00 PM") }
                )
                AssistChip(
                    onClick = { onQuickTimeOfDay(21, 0, 0) },
                    label = { Text("Night 9:00 PM") }
                )
            }
        }
    }

    if (showCalendarDialog) {
        val utcInitMillis = remember(parts.year, parts.month, parts.day) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(parts.year, parts.month - 1, parts.day, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcInitMillis)
        DatePickerDialog(
            onDismissRequest = { showCalendarDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let(onDatePickedUtcMillis)
                        showCalendarDialog = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showCalendarDialog = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showClockDialog) {
        val timePickerState = rememberTimePickerState(
            initialHour = parts.hour24,
            initialMinute = parts.minute,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showClockDialog = false },
            title = { Text("Choose Time of Day") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onQuickTimeOfDay(timePickerState.hour, timePickerState.minute, parts.second)
                        showClockDialog = false
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showClockDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun <T> MenuSelectorField(
    label: String,
    selectedDisplay: String,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = selectedDisplay,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = "Select $label",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 320.dp)
        ) {
            options.forEach { item ->
                DropdownMenuItem(
                    text = { Text(optionLabel(item)) },
                    onClick = {
                        onSelected(item)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun formatHour12Short(hour24: Int): String {
    val amPm = if (hour24 < 12) "AM" else "PM"
    val h12 = when (val mod = hour24 % 12) {
        0 -> 12
        else -> mod
    }
    return String.format(Locale.US, "%02d %s", h12, amPm)
}

private fun formatHourOption(hour24: Int): String {
    val amPm = if (hour24 < 12) "AM" else "PM"
    val h12 = when (val mod = hour24 % 12) {
        0 -> 12
        else -> mod
    }
    return String.format(Locale.US, "%02d:00  (%02d %s)", hour24, h12, amPm)
}
