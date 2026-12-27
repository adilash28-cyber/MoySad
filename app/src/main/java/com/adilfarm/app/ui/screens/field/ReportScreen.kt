package com.adilfarm.app.ui.screens.field

import com.adilfarm.app.ui.components.formatLocalDate
import com.adilfarm.app.ui.components.formatLocalDateShort
import com.adilfarm.app.ui.components.GoldCoinsIcon
import com.adilfarm.app.domain.model.effectiveItems
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.animation.AnimatedVisibility
import com.adilfarm.app.ui.i18n.AppLanguage
import com.adilfarm.app.ui.i18n.LocalAppLanguage
import com.adilfarm.app.domain.model.FeedUnit
import com.adilfarm.app.domain.model.ProductUnit
import com.adilfarm.app.ui.i18n.S
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import com.adilfarm.app.domain.model.MeasurementUnit
import com.adilfarm.app.domain.model.TreatmentFertilizerType
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.adilfarm.app.R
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
import androidx.compose.ui.unit.sp
import com.adilfarm.app.ui.components.formatMoney
import com.adilfarm.app.ui.components.formatNumber
import com.adilfarm.app.ui.components.formatEpochDayShort
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.IrrigationBlue
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.LightGreen
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import android.widget.Toast
import androidx.compose.material.icons.outlined.Download
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.adilfarm.app.ui.export.ReportExporter
import com.adilfarm.app.ui.viewmodel.GardenUiState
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
    val strings = S
    val years = remember(uiState) { uiState.availableReportYears() }
    var selectedYear by remember(years) { mutableStateOf(years.firstOrNull() ?: LocalDate.now().year) }
    var selectedFieldId by remember(fieldId, isGlobalReport) {
        mutableStateOf(if (isGlobalReport) null else fieldId)
    }
    var selectedTab by remember { mutableStateOf(0) } // 0 = Финансы, 1 = Полив
    var exportMenuExpanded by remember { mutableStateOf(false) }
    var savedReport by remember { mutableStateOf<ReportExporter.SavedReport?>(null) }
    var detailCategory by remember { mutableStateOf<ReportDetailCategory?>(null) }
    val context = LocalContext.current

    val summary = remember(uiState, selectedYear, selectedFieldId) {
        uiState.buildReport(
            year = selectedYear,
            fieldId = selectedFieldId
        )
    }

    val currentLang = LocalAppLanguage.current
    val today = LocalDate.now()
    val shortNumFmt = DateTimeFormatter.ofPattern("dd/MM/yy")
    val jan1 = LocalDate.of(selectedYear, 1, 1).format(shortNumFmt)
    val dec31 = LocalDate.of(selectedYear, 12, 31).format(shortNumFmt)
    val periodText = if (selectedYear == today.year) {
        "$jan1 — ${today.format(shortNumFmt)}"
    } else {
        "$jan1 — $dec31"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_section_report),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

    Scaffold(
        containerColor = Color.Transparent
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
                        contentDescription = strings.back,
                        tint = DarkGreen
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isGlobalReport) strings.globalReport else "${strings.secReport} • ${fieldName ?: ""}",
                        style = MaterialTheme.typography.titleLarge,
                        color = DarkGreen
                    )
                    Text(
                        text = periodText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                }
                Box {
                    IconButton(onClick = { exportMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = strings.exportReport,
                            tint = DarkGreen
                        )
                    }
                    DropdownMenu(
                        expanded = exportMenuExpanded,
                        onDismissRequest = { exportMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Excel (.xlsx)") },
                            onClick = {
                                exportMenuExpanded = false
                                ReportExporter.exportExcel(context, uiState, selectedYear, selectedFieldId)
                                    .onSuccess { report -> savedReport = report }
                                    .onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            String.format(strings.errSaveExcelFormat, err.message ?: strings.unknownError),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("PDF (.pdf)") },
                            onClick = {
                                exportMenuExpanded = false
                                ReportExporter.exportPdf(context, uiState, selectedYear, selectedFieldId)
                                    .onSuccess { report -> savedReport = report }
                                    .onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            String.format(strings.errSavePdfFormat, err.message ?: strings.unknownError),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isGlobalReport) {
                var expanded by remember { mutableStateOf(false) }
                val selectedLabel = if (selectedFieldId == null) {
                    strings.all
                } else {
                    uiState.fields.firstOrNull { it.id == selectedFieldId }?.name ?: strings.all
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expanded = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                        border = BorderStroke(1.dp, CardBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkGreen
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = strings.selectPlotLabel,
                                tint = DarkGreen
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth(0.88f)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = strings.all,
                                    fontWeight = if (selectedFieldId == null) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedFieldId == null) DarkGreen else com.adilfarm.app.ui.theme.PrimaryText
                                )
                            },
                            onClick = {
                                selectedFieldId = null
                                expanded = false
                            }
                        )
                        uiState.fields.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = field.name,
                                        fontWeight = if (selectedFieldId == field.id) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selectedFieldId == field.id) DarkGreen else com.adilfarm.app.ui.theme.PrimaryText
                                    )
                                },
                                onClick = {
                                    selectedFieldId = field.id
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
            }

            if (years.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(years) { year ->
                        FilterChip(
                            selected = selectedYear == year,
                            onClick = { selectedYear = year },
                            label = { Text(year.toString()) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            val isSelectedFarm = selectedFieldId?.let { id ->
                uiState.fields.firstOrNull { it.id == id }?.isCattle == true
            } ?: false
            if (isSelectedFarm && selectedTab == 1) {
                selectedTab = 0
            }

            // Переключатель вкладок: Финансы / Полив (скрыт для Фермы)
            if (!isSelectedFarm) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val finSelected = selectedTab == 0
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (finSelected) DarkGreen else SurfaceWhite)
                            .border(1.dp, if (finSelected) DarkGreen else CardBorder, RoundedCornerShape(12.dp))
                            .clickable { selectedTab = 0 }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = strings.tabFinance,
                            color = if (finSelected) SurfaceWhite else DarkGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    val irrSelected = selectedTab == 1
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (irrSelected) DarkGreen else SurfaceWhite)
                            .border(1.dp, if (irrSelected) DarkGreen else CardBorder, RoundedCornerShape(12.dp))
                            .clickable { selectedTab = 1 }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = strings.secIrrigation,
                            color = if (irrSelected) SurfaceWhite else DarkGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (selectedTab == 0) {
            // 1. Отдельная подчёркнутая карточка итоговых доходов
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val selectedIsFarm = selectedFieldId?.let { id ->
                            uiState.fields.firstOrNull { it.id == id }?.isCattle == true
                        } ?: false
                        detailCategory = if (selectedIsFarm || (selectedFieldId == null && summary.harvestIncome == 0.0 && summary.productsIncome > 0.0)) {
                            ReportDetailCategory.PRODUCTS
                        } else {
                            ReportDetailCategory.HARVEST
                        }
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LightGreen),
                border = BorderStroke(1.5.dp, DarkGreen.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = strings.totalIncomes,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = DarkGreen
                        )
                        val incomeSubtitle = when {
                            isSelectedFarm -> strings.productsSalesRow
                            selectedFieldId != null -> strings.harvestSalesRow
                            summary.harvestIncome > 0.0 && summary.productsIncome > 0.0 -> "${strings.harvestSalesRow} + ${strings.productsSalesRow}"
                            summary.productsIncome > 0.0 -> strings.productsSalesRow
                            else -> strings.harvestSalesRow
                        }
                        Text(
                            text = incomeSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GoldCoinsIcon(modifier = Modifier.size(26.dp))
                            Text(
                                text = formatMoney(summary.totalIncome),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = DarkGreen
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = S.showRecords,
                        tint = DarkGreen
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
                    val selectedIsFarm = selectedFieldId?.let { id ->
                        uiState.fields.firstOrNull { it.id == id }?.isCattle == true
                    } ?: false
                    if (!selectedIsFarm) {
                        ReportSubItem(
                            label = strings.secWork,
                            value = formatMoney(summary.workExpenses),
                            onClick = { detailCategory = ReportDetailCategory.WORKS }
                        )
                        ReportSubItem(
                            label = strings.secTreatment,
                            value = formatMoney(summary.treatmentFertilizerExpenses),
                            onClick = { detailCategory = ReportDetailCategory.TREATMENTS }
                        )
                    }
                    if (selectedIsFarm || summary.feedExpenses > 0.0) {
                        ReportSubItem(
                            label = strings.feedExpensesRow,
                            value = formatMoney(summary.feedExpenses),
                            onClick = { detailCategory = ReportDetailCategory.FEED }
                        )
                    }
                    if (selectedIsFarm || summary.vetExpenses > 0.0) {
                        ReportSubItem(
                            label = strings.vetExpensesRow,
                            value = formatMoney(summary.vetExpenses),
                            onClick = { detailCategory = ReportDetailCategory.VET }
                        )
                    }
                    ReportSubItem(
                        label = strings.secOtherExpenses,
                        value = formatMoney(summary.otherExpenses),
                        onClick = { detailCategory = ReportDetailCategory.OTHER_EXPENSES }
                    )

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
                            text = strings.totalExpenses,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = DangerRed
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GoldCoinsIcon(modifier = Modifier.size(26.dp))
                            Text(
                                text = formatMoney(summary.totalExpenses),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = DangerRed
                            )
                        }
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
                        text = strings.netResult,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SurfaceWhite.copy(alpha = 0.9f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GoldCoinsIcon(modifier = Modifier.size(30.dp))
                        Text(
                            text = formatMoney(summary.netResult),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = SurfaceWhite
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = strings.reportTapHint,
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )
            } else {
                val filteredIrrigation = remember(uiState.irrigationRecords, selectedYear, selectedFieldId) {
                    uiState.irrigationRecords
                        .filter { rec ->
                            val recYear = LocalDate.ofEpochDay(rec.dateEpochDay).year
                            val matchesYear = recYear == selectedYear
                            val matchesField = selectedFieldId == null || rec.fieldId == selectedFieldId
                            matchesYear && matchesField
                        }
                        .sortedByDescending { it.dateEpochDay }
                }
                val totalMinutes = filteredIrrigation.sumOf { it.durationHours * 60 + it.durationMinutes }
                val totalHours = totalMinutes / 60
                val remMinutes = totalMinutes % 60
                val count = filteredIrrigation.size

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = IrrigationBlue.copy(alpha = 0.10f).compositeOver(SurfaceWhite)),
                    border = BorderStroke(1.5.dp, IrrigationBlue.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = strings.totalIrrigation,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = IrrigationBlue
                        )
                        Text(
                            text = "$totalHours ${strings.unitHour} $remMinutes ${strings.unitMin}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = IrrigationBlue
                        )
                        Text(
                            text = pluralizeIrrigation(count, currentLang, strings.irrCountHy),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                }

                if (selectedFieldId == null && uiState.fields.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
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
                            Text(
                                text = strings.tabByPlot,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText
                            )
                            uiState.fields.forEach { field ->
                                val fieldRecs = filteredIrrigation.filter { it.fieldId == field.id }
                                val fMin = fieldRecs.sumOf { it.durationHours * 60 + it.durationMinutes }
                                val fH = fMin / 60
                                val fM = fMin % 60
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = field.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryText
                                        )
                                        Text(
                                            text = pluralizeIrrigation(fieldRecs.size, currentLang, strings.irrCountHy),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryText
                                        )
                                    }
                                    Text(
                                        text = "$fH ${strings.unitHour} $fM ${strings.unitMin}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = IrrigationBlue
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredIrrigation.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.tabIrrigationDates,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryText
                            )
                            filteredIrrigation.forEach { rec ->
                                val recDate = formatLocalDateShort(LocalDate.ofEpochDay(rec.dateEpochDay), currentLang)
                                val plotName = uiState.fields.firstOrNull { it.id == rec.fieldId }?.name
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = recDate,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryText
                                        )
                                        if (selectedFieldId == null && !plotName.isNullOrBlank()) {
                                            Text(
                                                text = plotName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SecondaryText
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${rec.durationHours} ${strings.unitHour} ${rec.durationMinutes} ${strings.unitMin}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = IrrigationBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
    }
    savedReport?.let { report ->
        AlertDialog(
            onDismissRequest = { savedReport = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text(strings.reportSaved) },
            text = {
                Text(String.format(strings.reportSavedMsgFormat, report.fileName, report.locationLabel))
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        ReportExporter.shareSavedReport(context, report)
                        savedReport = null
                    }
                ) {
                    Text(strings.share, color = PrimaryGreen)
                }
            },
            confirmButton = {
                TextButton(onClick = { savedReport = null }) {
                    Text(strings.done, color = DarkGreen, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    val openCategory = detailCategory
    if (openCategory != null) {
        val startEpoch = LocalDate.of(selectedYear, 1, 1).toEpochDay()
        val endEpoch = if (selectedYear == today.year) today.toEpochDay() else LocalDate.of(selectedYear, 12, 31).toEpochDay()
        val showPlotName = selectedFieldId == null
        val fieldNameById = uiState.fields.associate { it.id to it.name }
        
        val dialogTitle = when (openCategory) {
            ReportDetailCategory.HARVEST -> if (selectedFieldId == null && summary.productsIncome > 0.0) {
                "${strings.totalIncomes} ($selectedYear)"
            } else {
                "${strings.harvestSalesRow} ($selectedYear)"
            }
            ReportDetailCategory.WORKS -> "${strings.secWork} ($selectedYear)"
            ReportDetailCategory.TREATMENTS -> "${strings.secTreatment} ($selectedYear)"
            ReportDetailCategory.OTHER_EXPENSES -> "${strings.secOtherExpenses} ($selectedYear)"
            ReportDetailCategory.FEED -> "${strings.feedExpensesRow} ($selectedYear)"
            ReportDetailCategory.VET -> "${strings.vetExpensesRow} ($selectedYear)"
            ReportDetailCategory.PRODUCTS -> "${strings.productsSalesRow} ($selectedYear)"
        }

        val items: List<ReportDetailRow> = when (openCategory) {
            ReportDetailCategory.HARVEST -> {
                val harvestRows = uiState.harvestRecords
                    .filter { (selectedFieldId == null || it.fieldId == selectedFieldId) && it.saleDateEpochDay in startEpoch..endEpoch }
                    .map { rec ->
                        val dateStr = formatLocalDateShort(LocalDate.ofEpochDay(rec.saleDateEpochDay), currentLang)
                        val plotPrefix = if (showPlotName) "${fieldNameById[rec.fieldId] ?: strings.plot} • " else ""
                        val saleItems = rec.effectiveItems()
                        val isMulti = saleItems.size >= 2
                        val subtitleStr = if (isMulti) {
                            "$plotPrefix$dateStr"
                        } else {
                            "$plotPrefix$dateStr • ${formatNumber(rec.quantityKg)} ${strings.unitKg} × ${formatMoney(rec.pricePerKg)}"
                        }
                        val breakdownList = if (isMulti) {
                            saleItems.map { item ->
                                "${item.productName} (${formatNumber(item.quantityKg)} ${strings.unitKg} × ${formatMoney(item.pricePerKg)})" to formatMoney(item.totalAmount)
                            }
                        } else emptyList()
                        rec.saleDateEpochDay to ReportDetailRow(
                            title = rec.productName.ifBlank { strings.secHarvest },
                            subtitle = subtitleStr,
                            amount = formatMoney(rec.totalAmount),
                            isIncome = true,
                            note = rec.note,
                            breakdown = breakdownList
                        )
                    }
                val productRows = if (selectedFieldId == null) {
                    uiState.productRecords
                        .filter { it.dateEpochDay in startEpoch..endEpoch }
                        .map { rec ->
                            val first = rec.items.firstOrNull()
                            val title = rec.items.map { it.productName }.filter { it.isNotBlank() }.joinToString(" + ").ifBlank { strings.productsSalesRow }
                            val breakdown = if (rec.items.size > 1) {
                                rec.items.map { item ->
                                    val u = when (ProductUnit.fromNameOrDefault(item.unit)) {
                                        ProductUnit.KG -> strings.unitKg
                                        ProductUnit.L -> strings.unitL
                                        ProductUnit.PCS -> strings.unitPcs
                                        ProductUnit.FRAME -> strings.unitFrame
                                    }
                                    "${item.productName} (${formatNumber(item.quantity)} $u × ${formatNumber(item.pricePerUnit)})" to formatMoney(item.totalAmount)
                                }
                            } else emptyList()
                            val singleInfo = if (rec.items.size == 1 && first != null) {
                                val u = when (ProductUnit.fromNameOrDefault(first.unit)) {
                                    ProductUnit.KG -> strings.unitKg
                                    ProductUnit.L -> strings.unitL
                                    ProductUnit.PCS -> strings.unitPcs
                                    ProductUnit.FRAME -> strings.unitFrame
                                }
                                "${formatNumber(first.quantity)} $u × ${formatNumber(first.pricePerUnit)}"
                            } else ""
                            val fieldTitle = fieldNameById[rec.fieldId].orEmpty()
                            val sub = listOf(fieldTitle, formatEpochDayShort(rec.dateEpochDay), singleInfo).filter { it.isNotBlank() }.joinToString(" • ")
                            rec.dateEpochDay to ReportDetailRow(
                                title = title,
                                subtitle = sub,
                                amount = formatMoney(rec.totalAmount),
                                isIncome = true,
                                note = rec.note,
                                breakdown = breakdown
                            )
                        }
                } else emptyList()
                (harvestRows + productRows).sortedByDescending { it.first }.map { it.second }
            }

            ReportDetailCategory.WORKS -> uiState.workRecords
                .filter { (selectedFieldId == null || it.fieldId == selectedFieldId) && it.dateEpochDay in startEpoch..endEpoch }
                .sortedByDescending { it.dateEpochDay }
                .map { rec ->
                    val dateStr = formatLocalDateShort(LocalDate.ofEpochDay(rec.dateEpochDay), currentLang)
                    val plotPrefix = if (showPlotName) "${fieldNameById[rec.fieldId] ?: strings.plot} • " else ""
                    ReportDetailRow(
                        title = rec.workType.ifBlank { strings.secWork },
                        subtitle = "$plotPrefix$dateStr",
                        amount = formatMoney(rec.totalCost),
                        isIncome = false,
                        note = rec.note
                    )
                }

            ReportDetailCategory.TREATMENTS -> uiState.treatmentRecords
                .filter { (selectedFieldId == null || it.fieldId == selectedFieldId) && it.dateEpochDay in startEpoch..endEpoch }
                .sortedByDescending { it.dateEpochDay }
                .map { rec ->
                    val dateStr = formatLocalDateShort(LocalDate.ofEpochDay(rec.dateEpochDay), currentLang)
                    val plotPrefix = if (showPlotName) "${fieldNameById[rec.fieldId] ?: strings.plot} • " else ""
                    val typeLabel = if (rec.type == TreatmentFertilizerType.FERTILIZER.name) strings.fertilizer else strings.protection
                    val mixItems = rec.effectiveItems()
                    val isMix = mixItems.size >= 2
                    val unitLabel = if (rec.unit == MeasurementUnit.KILOGRAMS.name) strings.unitKg else strings.unitL
                    val namePart = rec.productName.ifBlank { typeLabel }
                    val subtitleStr = if (isMix) {
                        "$plotPrefix$dateStr"
                    } else {
                        "$plotPrefix$dateStr • ${rec.quantity} $unitLabel"
                    }
                    val breakdownList = if (isMix) {
                        mixItems.map { item ->
                            val iu = if (item.unit == MeasurementUnit.KILOGRAMS.name) strings.unitKg else strings.unitL
                            "${item.productName} (${item.quantity} $iu)" to formatMoney(item.cost)
                        }
                    } else emptyList()
                    ReportDetailRow(
                        title = "$typeLabel: $namePart",
                        subtitle = subtitleStr,
                        amount = formatMoney(rec.cost),
                        isIncome = false,
                        note = rec.note,
                        breakdown = breakdownList
                    )
                }

            ReportDetailCategory.FEED -> uiState.feedRecords
                .filter { (selectedFieldId == null || it.fieldId == selectedFieldId) && it.dateEpochDay in startEpoch..endEpoch }
                .sortedByDescending { it.dateEpochDay }
                .map { rec ->
                    val first = rec.items.firstOrNull()
                    val title = rec.items.map { it.feedName }.filter { it.isNotBlank() }.joinToString(" + ").ifBlank { strings.feedExpensesRow }
                    val breakdown = if (rec.items.size > 1) {
                        rec.items.map { item ->
                            val u = when (FeedUnit.fromNameOrDefault(item.unit)) {
                                FeedUnit.KG -> strings.unitKg
                                FeedUnit.BALE -> strings.unitBale
                                FeedUnit.BAG -> strings.unitBag
                            }
                            "${item.feedName} (${formatNumber(item.quantity)} $u × ${formatNumber(item.pricePerUnit)})" to formatMoney(item.totalAmount)
                        }
                    } else emptyList()
                    val singleInfo = if (rec.items.size == 1 && first != null) {
                        val u = when (FeedUnit.fromNameOrDefault(first.unit)) {
                            FeedUnit.KG -> strings.unitKg
                            FeedUnit.BALE -> strings.unitBale
                            FeedUnit.BAG -> strings.unitBag
                        }
                        "${formatNumber(first.quantity)} $u × ${formatNumber(first.pricePerUnit)}"
                    } else ""
                    val fieldTitle = uiState.fields.firstOrNull { it.id == rec.fieldId }?.name.orEmpty()
                    val sub = listOf(fieldTitle, formatEpochDayShort(rec.dateEpochDay), singleInfo).filter { it.isNotBlank() }.joinToString(" • ")
                    ReportDetailRow(
                        title = title,
                        subtitle = sub,
                        amount = formatMoney(rec.totalAmount),
                        isIncome = false,
                        note = rec.note,
                        breakdown = breakdown
                    )
                }

            ReportDetailCategory.VET -> uiState.vetRecords
                .filter { (selectedFieldId == null || it.fieldId == selectedFieldId) && it.dateEpochDay in startEpoch..endEpoch }
                .sortedByDescending { it.dateEpochDay }
                .map { rec ->
                    val first = rec.items.firstOrNull()
                    val title = rec.items.map { it.productName }.filter { it.isNotBlank() }.joinToString(" + ")
                    val breakdown = if (rec.items.size > 1) {
                        rec.items.map { item -> item.productName to formatMoney(item.cost) }
                    } else emptyList()
                    val fieldTitle = uiState.fields.firstOrNull { it.id == rec.fieldId }?.name.orEmpty()
                    val sub = listOf(fieldTitle, formatEpochDayShort(rec.dateEpochDay)).filter { it.isNotBlank() }.joinToString(" • ")
                    ReportDetailRow(
                        title = title,
                        subtitle = sub,
                        amount = formatMoney(rec.totalAmount),
                        isIncome = false,
                        note = rec.note,
                        breakdown = breakdown
                    )
                }

            ReportDetailCategory.PRODUCTS -> uiState.productRecords
                .filter { (selectedFieldId == null || it.fieldId == selectedFieldId) && it.dateEpochDay in startEpoch..endEpoch }
                .sortedByDescending { it.dateEpochDay }
                .map { rec ->
                    val first = rec.items.firstOrNull()
                    val title = rec.items.map { it.productName }.filter { it.isNotBlank() }.joinToString(" + ")
                    val breakdown = if (rec.items.size > 1) {
                        rec.items.map { item ->
                            val u = when (ProductUnit.fromNameOrDefault(item.unit)) {
                                ProductUnit.KG -> strings.unitKg
                                ProductUnit.L -> strings.unitL
                                ProductUnit.PCS -> strings.unitPcs
                                ProductUnit.FRAME -> strings.unitFrame
                            }
                            "${item.productName} (${formatNumber(item.quantity)} $u × ${formatNumber(item.pricePerUnit)})" to formatMoney(item.totalAmount)
                        }
                    } else emptyList()
                    val singleInfo = if (rec.items.size == 1 && first != null) {
                        val u = when (ProductUnit.fromNameOrDefault(first.unit)) {
                            ProductUnit.KG -> strings.unitKg
                            ProductUnit.L -> strings.unitL
                            ProductUnit.PCS -> strings.unitPcs
                            ProductUnit.FRAME -> strings.unitFrame
                        }
                        "${formatNumber(first.quantity)} $u × ${formatNumber(first.pricePerUnit)}"
                    } else ""
                    val fieldTitle = uiState.fields.firstOrNull { it.id == rec.fieldId }?.name.orEmpty()
                    val sub = listOf(fieldTitle, formatEpochDayShort(rec.dateEpochDay), singleInfo).filter { it.isNotBlank() }.joinToString(" • ")
                    ReportDetailRow(
                        title = title,
                        subtitle = sub,
                        amount = formatMoney(rec.totalAmount),
                        isIncome = true,
                        note = rec.note,
                        breakdown = breakdown
                    )
                }

            ReportDetailCategory.OTHER_EXPENSES -> uiState.otherExpenseRecords
                .filter { (selectedFieldId == null || it.fieldId == selectedFieldId) && it.dateEpochDay in startEpoch..endEpoch }
                .sortedByDescending { it.dateEpochDay }
                .map { rec ->
                    val dateStr = formatLocalDateShort(LocalDate.ofEpochDay(rec.dateEpochDay), currentLang)
                    val plotPrefix = if (showPlotName) "${fieldNameById[rec.fieldId] ?: strings.plot} • " else ""
                    ReportDetailRow(
                        title = rec.title.ifBlank { strings.secOtherExpenses },
                        subtitle = "$plotPrefix$dateStr",
                        amount = formatMoney(rec.cost),
                        isIncome = false,
                        note = rec.note
                    )
                }
        }

        AlertDialog(
            onDismissRequest = { detailCategory = null },
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = dialogTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryText
                )
            },
            text = {
                if (items.isEmpty()) {
                    Text(
                        text = strings.noRecordsForPeriod,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items.forEachIndexed { idx, row ->
                            var rowExpanded by remember(openCategory, idx) { mutableStateOf(false) }
                            val hasBreakdown = row.breakdown.isNotEmpty()
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (hasBreakdown) Modifier.clickable { rowExpanded = !rowExpanded } else Modifier
                                    ),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = row.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryText,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = row.amount,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (row.isIncome) DarkGreen else DangerRed
                                        )
                                        if (hasBreakdown) {
                                            Icon(
                                                imageVector = if (rowExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = DarkGreen,
                                                modifier = Modifier.size(18.dp).padding(start = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (hasBreakdown) {
                                    AnimatedVisibility(visible = rowExpanded) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp, bottom = 2.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(LightGreen.copy(alpha = 0.6f))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            row.breakdown.forEach { (itemLabel, itemCost) ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = itemLabel,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = PrimaryText,
                                                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                                                    )
                                                    Text(
                                                        text = itemCost,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (row.isIncome) DarkGreen else DangerRed
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = row.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                                if (row.note.isNotBlank()) {
                                    Text(
                                        text = row.note,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryText
                                    )
                                }
                            }
                            if (idx < items.lastIndex) {
                                HorizontalDivider(color = CardBorder, thickness = 1.dp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailCategory = null }) {
                    Text(strings.close, color = DarkGreen, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

private enum class ReportDetailCategory {
    HARVEST,
    WORKS,
    TREATMENTS,
    OTHER_EXPENSES,
    FEED,
    VET,
    PRODUCTS
}

private data class ReportDetailRow(
    val title: String,
    val subtitle: String,
    val amount: String,
    val isIncome: Boolean,
    val note: String,
    val breakdown: List<Pair<String, String>> = emptyList()
)

@Composable
private fun ReportSubItem(
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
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
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = S.showRecords,
            tint = SecondaryText
        )
    }
}

private fun pluralizeIrrigation(count: Int, lang: AppLanguage, hyWord: String): String {
    if (lang == AppLanguage.HY) return "$count $hyWord"
    val mod10 = count % 10
    val mod100 = count % 100
    val word = when {
        mod100 in 11..14 -> "поливов"
        mod10 == 1 -> "полив"
        mod10 in 2..4 -> "полива"
        else -> "поливов"
    }
    return "$count $word"
}
