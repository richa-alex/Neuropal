package com.example.neuropal.adultdashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.neuropal.adultuser.Task
import com.example.neuropal.adultuser.parseDateTimeSafely
import io.github.boguszpawlowski.composecalendar.Calendar
import io.github.boguszpawlowski.composecalendar.rememberCalendarState
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarTab(tasks: List<Task>, onDayClick: (LocalDate) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Calendar(
            calendarState = rememberCalendarState(),
            dayContent = { day ->
                val dayTasks = tasks.filter { task ->
                    task.isDaily || task.startTime?.let {
                        parseDateTimeSafely(it)?.toLocalDate() == day.date
                    } == true
                }
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .padding(2.dp)
                        .clickable {
                            onDayClick(day.date)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(day.date.dayOfMonth.toString())
                    if (dayTasks.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(MaterialTheme.colorScheme.primary, shape = CircleShape)
                                .align(Alignment.BottomEnd)
                        )
                    }
                }
            }
        )
    }
}

@Composable
fun CalendarDialog(onDismiss: () -> Unit, onDateSelected: (LocalDate) -> Unit) {
    val calendarState = rememberCalendarState()
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Date", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Calendar(
                    calendarState = calendarState,
                    monthHeader = { monthState ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { monthState.currentMonth = monthState.currentMonth.minusMonths(1) }) {
                                Icon(
                                    Icons.Default.ArrowBack,
                                    contentDescription = "Previous Month",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = monthState.currentMonth.month.getDisplayName(
                                    TextStyle.FULL,
                                    Locale.getDefault()
                                ),
                                style = MaterialTheme.typography.titleMedium
                            )
                            IconButton(onClick = { monthState.currentMonth = monthState.currentMonth.plusMonths(1) }) {
                                Icon(
                                    Icons.Default.ArrowForward,
                                    contentDescription = "Next Month",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    dayContent = { day ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clickable { onDateSelected(day.date) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(day.date.dayOfMonth.toString())
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { 
                Text("Close", style = MaterialTheme.typography.labelLarge) 
            }
        }
    )
}