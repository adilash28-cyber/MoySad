package com.moysad.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.moysad.app.ui.theme.CardBorder
import com.moysad.app.ui.theme.PrimaryGreen
import com.moysad.app.ui.theme.PrimaryText
import com.moysad.app.ui.theme.SecondaryText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ruDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru", "RU"))

fun formatEpochDay(epochDay: Long): String {
    return LocalDate.ofEpochDay(epochDay).format(ruDateFormatter)
}

fun formatMoney(value: Double): String {
    return if (value % 1.0 == 0.0) {
        String.format(Locale("ru", "RU"), "%,.0f", value)
    } else {
        String.format(Locale("ru", "RU"), "%,.2f", value)
    }
}

fun formatNumber(value: Double): String {
    return if (value % 1.0 == 0.0) {
        String.format(Locale("ru", "RU"), "%.0f", value)
    } else {
        String.format(Locale("ru", "RU"), "%.2f", value)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    epochDay: Long,
    onDateSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = formatEpochDay(epochDay),
        onValueChange = {},
        readOnly = true,
        enabled = false,
        label = { Text(label) },
        trailingIcon = {
            Icon(
                imageVector = Icons.Outlined.CalendarToday,
                contentDescription = "Выбрать дату",
                tint = PrimaryGreen
            )
        },
        colors = OutlinedTextFieldDefaults.colors(
            disabledTextColor = PrimaryText,
            disabledBorderColor = CardBorder,
            disabledLabelColor = SecondaryText,
            disabledTrailingIconColor = PrimaryGreen
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable { showPicker = true }
    )

    if (showPicker) {
        val initialMillis = LocalDate.ofEpochDay(epochDay)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val selected = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            onDateSelected(selected.toEpochDay())
                        }
                        showPicker = false
                    }
                ) {
                    Text("Выбрать", color = PrimaryGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("Отмена", color = SecondaryText)
                }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
