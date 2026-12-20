package com.moysad.app.ui.screens.field

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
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
    fieldId: String?,
    fieldName: String? = null,
    isGlobalReport: Boolean = false,
    uiState: GardenUiState,
    onBack: () -> Unit
) {
    val years = remember(uiState) { uiState.availableReportYears() }
    var selectedYear by remember(years) { mutableStateOf(years.firstOrNull() ?: LocalDate.now().year) }
    var selectedFieldId by remember(fieldId, isGlobalReport) {
        mutableStateOf(if (isGlobalReport) null else fieldId)
    }

    val summary = remember(uiState, selectedYear, selectedFieldId) {
        uiState.buildReport(
            year = selectedYear,
            fieldId = selectedFieldId
        )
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
                .verticalScroll(rememberScrollState())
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
                        text = if (isGlobalReport) "Общий отчёт" else "Отчёт • ${fieldName ?: ""}",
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

            if (isGlobalReport) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedFieldId == null,
                            onClick = { selectedFieldId = null },
                            label = { Text("Все участки") }
                        )
                    }
                    items(uiState.fields, key = { it.id }) { field ->
                        FilterChip(
                            selected = selectedFieldId == field.id,
                            onClick = { selectedFieldId = field.id },
                            label = { Text(field.name) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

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

            // 1. Отдельная подчёркнутая карточка итоговых доходов
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LightGreen),
                border = BorderStroke(1.5.dp, DarkGreen.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Итого доходы",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkGreen
                    )
                    Text(
                        text = "Продажа урожая",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatMoney(summary.harvestIncome),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkGreen
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Карточка расходов: сначала обычным шрифтом подпункты, внизу крупный выделенный итог
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ReportSubItem("Работы", formatMoney(summary.workExpenses))
                    ReportSubItem("Защита и удобрения", formatMoney(summary.treatmentFertilizerExpenses))
                    ReportSubItem("Прочие расходы", formatMoney(summary.otherExpenses))

                    HorizontalDivider(color = DangerRed.copy(alpha = 0.25f), thickness = 1.dp)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(DangerRed.copy(alpha = 0.08f))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Итого расходы",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = DangerRed
                        )
                        Text(
                            text = formatMoney(summary.totalExpenses),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = DangerRed
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Главный итог — чистый результат
            val isProfit = summary.netResult >= 0
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isProfit) DarkGreen else DangerRed
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Чистый результат",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SurfaceWhite.copy(alpha = 0.9f)
                    )
                    Text(
                        text = formatMoney(summary.netResult),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = SurfaceWhite
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Полив и планировщик не включаются в расходы. Экспорт в Excel (.xlsx) и PDF (.pdf) добавим на Этапе 6.",
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReportSubItem(
    label: String,
    value: String
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = DangerRed
        )
    }
}
