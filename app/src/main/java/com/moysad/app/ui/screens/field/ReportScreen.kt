package com.moysad.app.ui.screens.field

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moysad.app.ui.components.formatMoney
import com.moysad.app.ui.theme.CardBorder
import com.moysad.app.ui.theme.DangerRed
import com.moysad.app.ui.theme.DarkGreen
import com.moysad.app.ui.theme.LightBackground
import com.moysad.app.ui.theme.LightGreen
import com.moysad.app.ui.theme.SecondaryText
import com.moysad.app.ui.theme.SurfaceWhite
import com.moysad.app.ui.viewmodel.GardenUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReportScreen(
    fieldId: String,
    fieldName: String,
    uiState: GardenUiState,
    onBack: () -> Unit
) {
    val years = remember(uiState) { uiState.availableReportYears() }
    var selectedYear by remember(years) { mutableStateOf(years.firstOrNull() ?: LocalDate.now().year) }
    var showAllFarm by remember { mutableStateOf(false) }

    val summary = remember(uiState, selectedYear, showAllFarm, fieldId) {
        uiState.buildReport(
            year = selectedYear,
            fieldId = if (showAllFarm) null else fieldId
        )
    }

    val hasFutureRecords = remember(uiState, selectedYear, showAllFarm, fieldId) {
        selectedYear == LocalDate.now().year &&
            uiState.hasFutureRecordsInCurrentYear(if (showAllFarm) null else fieldId)
    }

    val today = LocalDate.now()
    val dateFmt = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru", "RU"))
    val periodText = if (selectedYear == today.year) {
        "1 января $selectedYear — ${today.format(dateFmt)}"
    } else {
        "1 января $selectedYear — 31 декабря $selectedYear"
    }

    Scaffold(
        containerColor = LightBackground
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад",
                        tint = DarkGreen
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Отчёт",
                        style = MaterialTheme.typography.titleLarge,
                        color = DarkGreen
                    )
                    Text(
                        text = periodText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showAllFarm,
                    onClick = { showAllFarm = false },
                    label = { Text(fieldName) }
                )
                FilterChip(
                    selected = showAllFarm,
                    onClick = { showAllFarm = true },
                    label = { Text("Всё хозяйство") }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(years) { year ->
                    FilterChip(
                        selected = selectedYear == year,
                        onClick = { selectedYear = year },
                        label = { Text(year.toString()) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReportRow("Доход от продажи урожая", formatMoney(summary.harvestIncome), DarkGreen)
                    HorizontalDivider(color = CardBorder)
                    ReportRow("Расходы на работы", formatMoney(summary.workExpenses), DangerRed)
                    ReportRow("Расходы на лечение и удобрения", formatMoney(summary.treatmentFertilizerExpenses), DangerRed)
                    ReportRow("Всего учтённых расходов", formatMoney(summary.totalExpenses), DangerRed)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val isProfit = summary.netResult >= 0
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isProfit) LightGreen else DangerRed.copy(alpha = 0.08f)
                ),
                border = BorderStroke(
                    1.dp,
                    if (isProfit) CardBorder else DangerRed.copy(alpha = 0.3f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Чистый результат",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isProfit) DarkGreen else DangerRed
                    )
                    Text(
                        text = formatMoney(summary.netResult),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isProfit) DarkGreen else DangerRed
                    )
                }
            }

            if (hasFutureRecords) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Внимание: есть записи с будущей датой — они не входят в отчёт до наступления этой даты.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DangerRed
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Полив и планировщик не включаются в расходы. Экспорт в Excel (.xlsx) и PDF (.pdf) добавим на Этапе 6.",
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )
        }
    }
}

@Composable
private fun ReportRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = SecondaryText)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}
