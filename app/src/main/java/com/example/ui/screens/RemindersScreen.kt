package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.assistant.DeviceClockHelper
import com.example.data.ReminderEntity
import com.example.notification.RecurrenceType
import com.example.notification.RecurringReminderParser
import com.example.ui.AriaViewModel
import com.example.ui.theme.ArcTheme
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceVariantDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Calendar

private val weekdayOptions = listOf(
    Calendar.MONDAY to "Mon",
    Calendar.TUESDAY to "Tue",
    Calendar.WEDNESDAY to "Wed",
    Calendar.THURSDAY to "Thu",
    Calendar.FRIDAY to "Fri",
    Calendar.SATURDAY to "Sat",
    Calendar.SUNDAY to "Sun"
)

@Composable
fun RemindersScreen(
    viewModel: AriaViewModel,
    modifier: Modifier = Modifier
) {
    val reminders by viewModel.reminders.collectAsState()

    var newReminderTitle by remember { mutableStateOf("") }
    var newReminderTime by remember { mutableStateOf("") }
    var selectedRecurrence by remember { mutableStateOf(RecurrenceType.NONE) }
    var selectedDayOfWeek by remember { mutableIntStateOf(Calendar.MONDAY) }

    var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editTime by remember { mutableStateOf("") }
    var editRecurrence by remember { mutableStateOf(RecurrenceType.NONE) }
    var editDayOfWeek by remember { mutableIntStateOf(Calendar.MONDAY) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpace)
            .padding(16.dp)
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = "Reminders",
                tint = CyberCyan,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "ARC Reminders",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "One-time & Recurring Schedules (Daily / Weekly)",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
            }
        }

        // Add Reminder Input Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, SurfaceVariantDark)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Add New Reminder",
                    color = CyberCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = newReminderTitle,
                    onValueChange = { newReminderTitle = it },
                    placeholder = { Text("Task description (e.g., Medicine / Gym)", color = TextSecondary) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_reminder_input"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SurfaceVariantDark,
                        unfocusedContainerColor = SurfaceVariantDark,
                        focusedBorderColor = CyberCyan,
                        unfocusedBorderColor = CyberCyan.copy(alpha = 0.3f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newReminderTime,
                        onValueChange = { newReminderTime = it },
                        placeholder = { Text("Time (e.g., 7:00 AM)", color = TextSecondary) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_reminder_time_input"),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceVariantDark,
                            unfocusedContainerColor = SurfaceVariantDark,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = CyberCyan.copy(alpha = 0.3f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            if (newReminderTitle.isNotBlank()) {
                                val timeToSave = if (newReminderTime.isBlank()) {
                                    DeviceClockHelper.getCurrentDeviceClockInfo(
                                        logDebug = false,
                                        source = "RemindersDefaultTime"
                                    ).formattedTime
                                } else newReminderTime

                                val dayArg = if (selectedRecurrence == RecurrenceType.WEEKLY) selectedDayOfWeek else -1
                                viewModel.addReminder(
                                    title = newReminderTitle.trim(),
                                    timeStr = timeToSave.trim(),
                                    recurrenceType = selectedRecurrence,
                                    recurrenceDayOfWeek = dayArg,
                                    recurrenceLabel = RecurringReminderParser.buildRecurrenceLabel(selectedRecurrence, dayArg)
                                )
                                newReminderTitle = ""
                                newReminderTime = ""
                                selectedRecurrence = RecurrenceType.NONE
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("save_reminder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Save Reminder",
                            tint = ArcTheme.colors.onAccent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Recurrence Selector Row
                RecurrenceSelectorRow(
                    selectedRecurrence = selectedRecurrence,
                    selectedDayOfWeek = selectedDayOfWeek,
                    onSelectRecurrence = { selectedRecurrence = it },
                    onSelectDay = { selectedDayOfWeek = it },
                    tagPrefix = "add"
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Reminders List
        if (reminders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Alarm,
                        contentDescription = "No Reminders",
                        tint = TextSecondary,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No reminders set yet.",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Say \"Roz subah 7 baje reminder lagao\" or add above!",
                        color = CyberCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .testTag("reminders_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(reminders, key = { it.id }) { reminder ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reminder_card_${reminder.id}"),
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (reminder.isCompleted) ElectricEmerald.copy(alpha = 0.3f) else CyberCyan.copy(alpha = 0.25f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = reminder.isCompleted,
                                    onCheckedChange = { viewModel.toggleReminderCompletion(reminder) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = ElectricEmerald,
                                        uncheckedColor = CyberCyan
                                    ),
                                    modifier = Modifier.testTag("reminder_checkbox_${reminder.id}")
                                )

                                Spacer(modifier = Modifier.width(6.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = reminder.title,
                                        color = if (reminder.isCompleted) TextSecondary else TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "⏰ ${reminder.timeString}",
                                            color = CyberCyan,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        val recLabel = reminder.recurrenceLabel.ifBlank {
                                            RecurringReminderParser.buildRecurrenceLabel(
                                                reminder.recurrenceType,
                                                reminder.recurrenceDayOfWeek
                                            )
                                        }
                                        if (recLabel.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(ElectricEmerald.copy(alpha = 0.16f))
                                                    .border(
                                                        1.dp,
                                                        ElectricEmerald.copy(alpha = 0.5f),
                                                        RoundedCornerShape(6.dp)
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    .testTag("reminder_recurrence_badge_${reminder.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Repeat,
                                                    contentDescription = "Recurring",
                                                    tint = ElectricEmerald,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = recLabel.uppercase(),
                                                    color = ElectricEmerald,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        editingReminder = reminder
                                        editTitle = reminder.title
                                        editTime = reminder.timeString
                                        editRecurrence = reminder.recurrenceType
                                        editDayOfWeek = if (reminder.recurrenceDayOfWeek in Calendar.SUNDAY..Calendar.SATURDAY) {
                                            reminder.recurrenceDayOfWeek
                                        } else {
                                            Calendar.MONDAY
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("edit_reminder_button_${reminder.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Reminder",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { viewModel.deleteReminder(reminder.id) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("delete_reminder_button_${reminder.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Reminder",
                                        tint = ArcTheme.colors.dangerRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (!reminder.isCompleted) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(start = 48.dp)
                                ) {
                                    Text(
                                        text = "Snooze:",
                                        fontSize = 11.sp,
                                        color = TextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    listOf(5, 10, 15).forEach { mins ->
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(SurfaceVariantDark)
                                                .border(1.dp, CyberCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                                .clickable { viewModel.snoozeReminder(reminder, mins) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "+${mins}m ⏰",
                                                fontSize = 10.sp,
                                                color = CyberCyan,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Edit Reminder Dialog
    editingReminder?.let { target ->
        AlertDialog(
            onDismissRequest = { editingReminder = null },
            containerColor = SurfaceDark,
            title = {
                Text(
                    text = "Edit Reminder",
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.testTag("edit_reminder_dialog")
                ) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Title", color = TextSecondary) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_reminder_title_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceVariantDark,
                            unfocusedContainerColor = SurfaceVariantDark,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = CyberCyan.copy(alpha = 0.35f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    OutlinedTextField(
                        value = editTime,
                        onValueChange = { editTime = it },
                        label = { Text("Time (e.g., 07:00 AM)", color = TextSecondary) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_reminder_time_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceVariantDark,
                            unfocusedContainerColor = SurfaceVariantDark,
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = CyberCyan.copy(alpha = 0.35f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    RecurrenceSelectorRow(
                        selectedRecurrence = editRecurrence,
                        selectedDayOfWeek = editDayOfWeek,
                        onSelectRecurrence = { editRecurrence = it },
                        onSelectDay = { editDayOfWeek = it },
                        tagPrefix = "edit"
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val dayArg = if (editRecurrence == RecurrenceType.WEEKLY) editDayOfWeek else -1
                        viewModel.updateReminder(
                            reminder = target,
                            newTitle = editTitle,
                            newTime = editTime,
                            newRecurrenceType = editRecurrence,
                            newRecurrenceDayOfWeek = dayArg
                        )
                        editingReminder = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("confirm_edit_reminder_button")
                ) {
                    Text("Save", color = ArcTheme.colors.onAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingReminder = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun RecurrenceSelectorRow(
    selectedRecurrence: String,
    selectedDayOfWeek: Int,
    onSelectRecurrence: (String) -> Unit,
    onSelectDay: (Int) -> Unit,
    tagPrefix: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                RecurrenceType.NONE to "One-Time",
                RecurrenceType.DAILY to "Daily",
                RecurrenceType.WEEKLY to "Weekly"
            ).forEach { (type, label) ->
                val isSelected = selectedRecurrence == type
                Surface(
                    onClick = { onSelectRecurrence(type) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) ElectricCyan.copy(alpha = 0.2f) else SurfaceVariantDark,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) ElectricCyan else TextSecondary.copy(alpha = 0.28f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("${tagPrefix}_recurrence_${type.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                        Text(
                            text = label,
                            color = if (isSelected) ElectricCyan else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (selectedRecurrence == RecurrenceType.WEEKLY) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                weekdayOptions.forEach { (calDay, shortLabel) ->
                    val isSelected = selectedDayOfWeek == calDay
                    Surface(
                        onClick = { onSelectDay(calDay) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) ElectricEmerald.copy(alpha = 0.22f) else SurfaceVariantDark,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) ElectricEmerald else TextSecondary.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 42.dp, minHeight = 36.dp)
                            .testTag("${tagPrefix}_weekday_${shortLabel.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = shortLabel,
                                color = if (isSelected) ElectricEmerald else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
