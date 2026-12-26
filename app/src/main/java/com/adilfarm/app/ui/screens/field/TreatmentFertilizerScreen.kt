package com.adilfarm.app.ui.screens.field

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.components.ThousandsSeparatorVisualTransformation
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.adilfarm.app.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.domain.model.MeasurementUnit
import com.adilfarm.app.domain.model.SectionLimits
import com.adilfarm.app.domain.model.TreatmentFertilizerRecord
import com.adilfarm.app.ui.components.SoftGreenStrip
import com.adilfarm.app.ui.components.GoldCoinsIcon
import com.adilfarm.app.domain.model.effectiveItems
import com.adilfarm.app.domain.model.TreatmentMixItem
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import com.adilfarm.app.domain.model.TreatmentFertilizerType
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.SectionTotalCard
import com.adilfarm.app.ui.components.formatEpochDayShort
import androidx.compose.ui.text.style.TextOverflow
import com.adilfarm.app.ui.components.SoftGreenTag
import com.adilfarm.app.ui.components.CardVerticalDivider
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.CardEmblemWithDate
import com.adilfarm.app.ui.components.CardDateMetaRow
import com.adilfarm.app.ui.components.CardAmountStrip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Eco
import com.adilfarm.app.ui.components.formatMoney
import com.adilfarm.app.ui.components.formatNumber
import com.adilfarm.app.ui.components.parseDecimalInput
import com.adilfarm.app.ui.components.toEditableNumberString
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun TreatmentFertilizerScreen(
    fieldId: String,
    fieldName: String,
    records: List<TreatmentFertilizerRecord>,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSave: (TreatmentFertilizerRecord) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    var editingRecord by remember { mutableStateOf<TreatmentFertilizerRecord?>(null) }
    val strings = S
    var showForm by remember { mutableStateOf(false) }
    var recordToDelete by remember { mutableStateOf<TreatmentFertilizerRecord?>(null) }
    var selectedFilter by remember { mutableStateOf<TreatmentFertilizerType?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearError()
        }
    }

    val canAdd = true
    val filteredRecords = remember(records, selectedFilter) {
        if (selectedFilter == null) records else records.filter { it.type == selectedFilter!!.name }
    }
    val totalCost = remember(filteredRecords) {
        filteredRecords.fold(BigDecimal.ZERO) { acc, item -> acc.add(BigDecimal.valueOf(item.cost)) }.toDouble()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_section_treatment),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (canAdd) {
                FloatingActionButton(
                    onClick = {
                        editingRecord = null
                        showForm = true
                    },
                    shape = CircleShape,
                    containerColor = PrimaryGreen,
                    contentColor = SurfaceWhite,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.add, modifier = Modifier.size(28.dp))
                }
            }
        },
        bottomBar = {
            if (filteredRecords.isNotEmpty()) {
                SectionTotalCard(
                    label = strings.totalExpensesLabel,
                    amountText = formatMoney(totalCost),
                    amountColor = DangerRed,
                    backgroundColor = Color(0xFFEEF6EC),
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        }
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
                        contentDescription = strings.back,
                        tint = DarkGreen
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.secTreatment,
                        style = MaterialTheme.typography.titleLarge,
                        color = DarkGreen
                    )
                    Text(
                        text = "$fieldName (${records.size})",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = PrimaryText.copy(alpha = 0.78f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Spacer(modifier = Modifier.height(12.dp))

            val allCount = records.size
            val protectionCount = records.count { it.type == TreatmentFertilizerType.TREATMENT.name }
            val fertilizerCount = records.count { it.type == TreatmentFertilizerType.FERTILIZER.name }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allSelected = selectedFilter == null
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (allSelected) DarkGreen else SurfaceWhite)
                        .border(1.dp, if (allSelected) DarkGreen else CardBorder, RoundedCornerShape(12.dp))
                        .clickable { selectedFilter = null }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${strings.all} ($allCount)",
                        color = if (allSelected) SurfaceWhite else DarkGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                TreatmentFertilizerType.entries.forEach { type ->
                    val isSelected = selectedFilter == type
                    val count = if (type == TreatmentFertilizerType.FERTILIZER) fertilizerCount else protectionCount
                    val chipText = if (type == TreatmentFertilizerType.FERTILIZER) strings.fertilizer else strings.protection
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) DarkGreen else SurfaceWhite)
                            .border(1.dp, if (isSelected) DarkGreen else CardBorder, RoundedCornerShape(12.dp))
                            .clickable { selectedFilter = type }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "$chipText ($count)",
                            color = if (isSelected) SurfaceWhite else DarkGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredRecords.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.noRecordsYet,
                        style = MaterialTheme.typography.titleMedium,
                        color = SecondaryText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredRecords, key = { it.id }) { record ->
                        val typeLabel = if (record.type == TreatmentFertilizerType.FERTILIZER.name) {
                            strings.fertilizer
                        } else {
                            strings.protection
                        }
                        val unitLabel = if (record.unit == MeasurementUnit.KILOGRAMS.name) strings.unitKg else strings.unitL

                        val mixItems = record.effectiveItems()
                        val isMix = mixItems.size >= 2
                        var expandedBreakdown by remember(record.id) { mutableStateOf(false) }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    CardEmblemWithDate(resId = R.drawable.ic_section_treatment, dateText = formatEpochDayShort(record.dateEpochDay))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    CardVerticalDivider(heightDp = if (isMix) 74 else 62)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(SoftGreenTag)
                                                .padding(horizontal = 10.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = typeLabel,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = DarkGreen,
                                                maxLines = 1
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        if (isMix) {
                                            mixItems.forEach { item ->
                                                val itemUnit = if (item.unit == MeasurementUnit.KILOGRAMS.name) strings.unitKg else strings.unitL
                                                Text(
                                                    text = "${item.productName} • ${formatNumber(item.quantity)} $itemUnit",
                                                    fontSize = 16.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DarkGreen,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else {
                                            Text(
                                                text = record.productName,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = DarkGreen,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "${formatNumber(record.quantity)} $unitLabel",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = SecondaryText,
                                                maxLines = 1
                                            )
                                        }
                                        if (record.note.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = record.note,
                                                fontSize = 12.sp,
                                                color = SecondaryText,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    CardMoreMenu(
                                        editLabel = strings.edit,
                                        deleteLabel = strings.delete,
                                        onEdit = {
                                            editingRecord = record
                                            showForm = true
                                        },
                                        onDelete = { recordToDelete = record }
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                if (isMix) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(SoftGreenStrip)
                                            .clickable { expandedBreakdown = !expandedBreakdown }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GoldCoinsIcon(modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = strings.costLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryText,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = formatMoney(record.cost),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DangerRed,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = if (expandedBreakdown) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = DarkGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    AnimatedVisibility(visible = expandedBreakdown) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFFF8FBF7))
                                                .border(1.dp, CardBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            mixItems.forEach { item ->
                                                val itemUnit = if (item.unit == MeasurementUnit.KILOGRAMS.name) strings.unitKg else strings.unitL
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${item.productName} (${formatNumber(item.quantity)} $itemUnit)",
                                                        fontSize = 13.sp,
                                                        color = PrimaryText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = formatMoney(item.cost),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = DangerRed,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    CardAmountStrip(
                                        label = strings.costLabel,
                                        amountText = formatMoney(record.cost),
                                        amountColor = DangerRed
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

    if (showForm) {
        TreatmentFormDialog(
            fieldId = fieldId,
            initial = editingRecord,
            lockedType = if (editingRecord == null) selectedFilter else null,
            onDismiss = { showForm = false },
            onSave = {
                onSave(it)
                showForm = false
            }
        )
    }

    recordToDelete?.let { record ->
        ConfirmDeleteDialog(
            title = strings.deleteRecordTitle,
            message = String.format(strings.deleteNamedMsgFormat, record.productName),
            onDismiss = { recordToDelete = null },
            onConfirmDelete = {
                onDelete(record.id)
                recordToDelete = null
            }
        )
    }
}

private class EditableMixRow(
    initialName: String = "",
    initialQty: String = "",
    initialUnit: MeasurementUnit = MeasurementUnit.LITERS,
    initialCost: String = ""
) {
    var name by mutableStateOf(initialName)
    var qtyText by mutableStateOf(initialQty)
    var unit by mutableStateOf(initialUnit)
    var costText by mutableStateOf(initialCost)
}

@Composable
private fun TreatmentFormDialog(
    fieldId: String,
    initial: TreatmentFertilizerRecord?,
    lockedType: TreatmentFertilizerType?,
    onDismiss: () -> Unit,
    onSave: (TreatmentFertilizerRecord) -> Unit
) {
    var selectedType by remember {
        mutableStateOf(
            lockedType ?: if (initial?.type == TreatmentFertilizerType.FERTILIZER.name) {
                TreatmentFertilizerType.FERTILIZER
            } else {
                TreatmentFertilizerType.TREATMENT
            }
        )
    }
    var dateEpochDay by remember {
        mutableStateOf(initial?.dateEpochDay ?: LocalDate.now().toEpochDay())
    }
    val rows = remember {
        mutableStateListOf<EditableMixRow>().apply {
            if (initial != null) {
                initial.effectiveItems().forEach { item ->
                    val u = if (item.unit == MeasurementUnit.KILOGRAMS.name) MeasurementUnit.KILOGRAMS else MeasurementUnit.LITERS
                    add(
                        EditableMixRow(
                            initialName = item.productName,
                            initialQty = toEditableNumberString(item.quantity),
                            initialUnit = u,
                            initialCost = toEditableNumberString(item.cost)
                        )
                    )
                }
            } else {
                add(EditableMixRow())
            }
        }
    }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val strings = S
    var errorText by remember { mutableStateOf<String?>(null) }

    val totalMixCost = rows.sumOf { parseDecimalInput(it.costText) ?: 0.0 }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                when {
                    initial != null -> strings.editRecord
                    lockedType == TreatmentFertilizerType.TREATMENT -> strings.addProtection
                    lockedType == TreatmentFertilizerType.FERTILIZER -> strings.addFertilizer
                    else -> strings.newRecord
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (lockedType == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TreatmentFertilizerType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedType == type,
                                onClick = { selectedType = type },
                                label = { Text(if (type == TreatmentFertilizerType.FERTILIZER) strings.fertilizer else strings.protection) }
                            )
                        }
                    }
                }
                DatePickerField(
                    label = strings.date,
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it },
                    allowFutureDates = false
                )

                rows.forEachIndexed { index, row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (rows.size > 1) {
                                    Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFF6FAF5))
                                        .border(1.dp, CardBorder.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                                        .padding(10.dp)
                                } else {
                                    Modifier
                                }
                            ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (rows.size > 1) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkGreen
                                )
                                IconButton(
                                    onClick = { rows.removeAt(index) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = strings.delete,
                                        tint = DangerRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = row.name,
                            onValueChange = { row.name = it },
                            label = { Text(strings.productOrFertRequired) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = farmTextFieldColors()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = row.qtyText,
                                onValueChange = { input ->
                                    row.qtyText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
                                },
                                label = { Text(strings.qtyRequired) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                visualTransformation = ThousandsSeparatorVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = farmTextFieldColors()
                            )
                            MeasurementUnit.entries.forEach { unit ->
                                FilterChip(
                                    selected = row.unit == unit,
                                    onClick = { row.unit = unit },
                                    label = { Text(if (unit == MeasurementUnit.KILOGRAMS) strings.unitKg else strings.unitL) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = row.costText,
                            onValueChange = { input ->
                                row.costText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
                            },
                            label = { Text(strings.costRequired) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = farmTextFieldColors()
                        )
                    }
                }

                OutlinedButton(
                    onClick = { rows.add(EditableMixRow()) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PrimaryGreen.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = PrimaryGreen.copy(alpha = 0.08f),
                        contentColor = DarkGreen
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.addAnotherProduct, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                if (rows.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SoftGreenStrip)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.mixTotalLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryText
                        )
                        Text(
                            text = formatMoney(totalMixCost),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = DangerRed
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(strings.noteOptional) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                errorText?.let {
                    Text(text = it, color = DangerRed, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = SecondaryText)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedItems = mutableListOf<TreatmentMixItem>()
                    for (row in rows) {
                        val qty = parseDecimalInput(row.qtyText)
                        val cost = parseDecimalInput(row.costText)
                        if (row.name.isBlank()) {
                            errorText = strings.errEnterTreatmentName
                            return@Button
                        }
                        if (qty == null || qty <= 0.0) {
                            errorText = strings.errEnterQty
                            return@Button
                        }
                        if (cost == null || cost < 0.0) {
                            errorText = strings.errEnterCost
                            return@Button
                        }
                        parsedItems.add(
                            TreatmentMixItem(
                                productName = row.name.trim(),
                                quantity = qty,
                                unit = row.unit.name,
                                cost = cost
                            )
                        )
                    }
                    val first = parsedItems.first()
                    val isMix = parsedItems.size >= 2
                    val summaryName = if (isMix) parsedItems.joinToString(" + ") { it.productName } else first.productName
                    val totalCost = parsedItems.sumOf { it.cost }
                    onSave(
                        TreatmentFertilizerRecord(
                            id = initial?.id ?: "",
                            fieldId = fieldId,
                            type = selectedType.name,
                            dateEpochDay = dateEpochDay,
                            productName = summaryName,
                            quantity = first.quantity,
                            unit = first.unit,
                            cost = totalCost,
                            note = note.trim(),
                            items = if (isMix) parsedItems else emptyList()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) {
                Text(strings.save)
            }
        }
    )
}
