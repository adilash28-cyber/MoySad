package com.adilfarm.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.theme.InputBackground
import com.adilfarm.app.ui.theme.InputBorder
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import com.adilfarm.app.ui.i18n.AppLanguage
import com.adilfarm.app.ui.i18n.LocalAppLanguage
import java.util.Locale

private val ruDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru", "RU"))

private val commaSymbols = DecimalFormatSymbols(Locale.US).apply {
    groupingSeparator = ','
    decimalSeparator = '.'
}

private val hyMonthsGenitive = listOf(
    "հունվարի", "փետրվարի", "մարտի", "ապրիլի", "մայիսի", "հունիսի",
    "հուլիսի", "օգոստոսի", "սեպտեմբերի", "հոկտեմբերի", "նոյեմբերի", "դեկտեմբերի"
)

private val ruMonthsShort = listOf(
    "янв", "фев", "мар", "апр", "мая", "июн",
    "июл", "авг", "сен", "окт", "ноя", "дек"
)

private val hyMonthsShort = listOf(
    "Հունվ․", "Փետր․", "Մարտ", "Ապրիլ", "Մայիս", "Հուն",
    "Հուլ", "Օգոս", "Սեպ", "Հոկ", "Նոյ", "Դեկ"
)

fun formatLocalDate(date: LocalDate, language: AppLanguage): String {
    return if (language == AppLanguage.HY) {
        "${date.dayOfMonth} ${hyMonthsGenitive[date.monthValue - 1]} ${date.year}"
    } else {
        date.format(ruDateFormatter)
    }
}

fun formatLocalDateShort(date: LocalDate, language: AppLanguage): String {
    val sameYear = date.year == LocalDate.now().year
    val month = if (language == AppLanguage.HY) {
        hyMonthsShort[date.monthValue - 1]
    } else {
        ruMonthsShort[date.monthValue - 1]
    }
    return if (sameYear) "${date.dayOfMonth} $month" else "${date.dayOfMonth} $month ${date.year}"
}

@Composable
fun formatEpochDay(epochDay: Long): String {
    val lang = LocalAppLanguage.current
    return formatLocalDate(LocalDate.ofEpochDay(epochDay), lang)
}

@Composable
fun formatEpochDayShort(epochDay: Long): String {
    val lang = LocalAppLanguage.current
    return formatLocalDateShort(LocalDate.ofEpochDay(epochDay), lang)
}

/**
 * Единое форматирование денежных сумм с запятыми между разрядами:
 * 1000 -> "1,000", 1000000 -> "1,000,000", 1250.5 -> "1,250.50"
 */
fun formatMoney(value: Double): String {
    val pattern = if (value % 1.0 == 0.0) "#,##0" else "#,##0.00"
    return DecimalFormat(pattern, commaSymbols).format(value)
}

/**
 * Единое форматирование количеств с запятыми между разрядами.
 */
fun formatNumber(value: Double): String {
    val pattern = if (value % 1.0 == 0.0) "#,##0" else "#,##0.##"
    return DecimalFormat(pattern, commaSymbols).format(value)
}

fun formatInt(value: Int): String {
    return DecimalFormat("#,##0", commaSymbols).format(value)
}

/**
 * Преобразование числа для поля редактирования без научной записи (например 1000000, а не 1.0E6).
 */
fun toEditableNumberString(value: Double?): String {
    if (value == null || value == 0.0) return ""
    return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}

/**
 * Надёжный разбор введённой суммы/числа:
 * - "20,000" -> 20000.0
 * - "20 000" -> 20000.0
 * - "1,000,000" -> 1000000.0
 * - "150.5" -> 150.5
 */
fun parseDecimalInput(raw: String): Double? {
    val cleaned = raw.trim().replace(" ", "").replace("\u00A0", "")
    if (cleaned.isEmpty()) return null

    val normalized = when {
        cleaned.contains(',') && cleaned.contains('.') -> cleaned.replace(",", "")
        cleaned.count { it == ',' } > 1 -> cleaned.replace(",", "")
        cleaned.contains(',') && cleaned.substringAfter(',').length == 3 && cleaned.substringBefore(',').isNotEmpty() -> {
            cleaned.replace(",", "")
        }
        cleaned.contains(',') -> cleaned.replace(',', '.')
        else -> cleaned
    }
    return normalized.toDoubleOrNull()
}

/**
 * Карточка итоговой суммы раздела (расход — красным, доход — зелёным).
 */
@Composable
fun SectionTotalCard(
    label: String,
    amountText: String,
    amountColor: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = backgroundColor.compositeOver(SurfaceWhite)),
        border = BorderStroke(1.dp, amountColor.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            } else {
                GoldCoinsIcon()
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                maxLines = 1
            )
            CardVerticalDivider(heightDp = 24, color = amountColor.copy(alpha = 0.25f))
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = amountColor,
                modifier = Modifier.padding(start = 12.dp),
                maxLines = 1
            )
        }
    }
}


/**
 * Единый контрастный стиль для всех полей ввода в приложении.
 */
@Composable
fun farmTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = PrimaryGreen,
    unfocusedBorderColor = InputBorder,
    focusedLabelColor = PrimaryGreen,
    unfocusedLabelColor = SecondaryText,
    focusedContainerColor = InputBackground,
    unfocusedContainerColor = InputBackground,
    disabledBorderColor = InputBorder,
    disabledLabelColor = SecondaryText,
    disabledTextColor = PrimaryText,
    disabledTrailingIconColor = PrimaryGreen,
    disabledContainerColor = InputBackground,
    cursorColor = PrimaryGreen
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerField(
    label: String,
    epochDay: Long,
    onDateSelected: (Long) -> Unit,
    allowFutureDates: Boolean = true,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val todayEpochDay = today.toEpochDay()
    val todayEndMillis = today.atTime(23, 59, 59).toInstant(ZoneOffset.UTC).toEpochMilli()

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
        shape = RoundedCornerShape(12.dp),
        colors = farmTextFieldColors(),
        modifier = modifier
            .fillMaxWidth()
            .clickable { showPicker = true }
    )

    if (showPicker) {
        val safeInitialDay = if (!allowFutureDates && epochDay > todayEpochDay) todayEpochDay else epochDay
        val initialMillis = LocalDate.ofEpochDay(safeInitialDay)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()

        val selectableDates = if (allowFutureDates) {
            object : SelectableDates {}
        } else {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val selectedDay = Instant.ofEpochMilli(utcTimeMillis)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                        .toEpochDay()
                    return selectedDay <= todayEpochDay
                }

                override fun isSelectableYear(year: Int): Boolean {
                    return year <= today.year
                }
            }
        }

        val state = rememberDatePickerState(
            initialSelectedDateMillis = minOf(initialMillis, if (allowFutureDates) Long.MAX_VALUE else todayEndMillis),
            selectableDates = selectableDates
        )

        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val selected = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            val clampedDay = if (!allowFutureDates && selected.toEpochDay() > todayEpochDay) {
                                todayEpochDay
                            } else {
                                selected.toEpochDay()
                            }
                            onDateSelected(clampedDay)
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
