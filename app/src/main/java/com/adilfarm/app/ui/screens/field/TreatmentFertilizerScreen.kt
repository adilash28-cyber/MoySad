package com.adilfarm.app.ui.screens.field

import androidx.compose.foundation.background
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
import com.adilfarm.app.ui.components.CardIconBadge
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
                        text = "$fieldName • ${records.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    shape = RoundedCornerShape(12.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DarkGreen,
                        selectedLabelColor = SurfaceWhite,
                        containerColor = SurfaceWhite,
                        labelColor = DarkGreen
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selectedFilter == null,
                        borderColor = CardBorder,
                        selectedBorderColor = DarkGreen
                    ),
                    label = { Text("${strings.all} ($allCount)", maxLines = 1, softWrap = false, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                )
                TreatmentFertilizerType.entries.forEach { type ->
                    val isSelected = selectedFilter == type
                    val count = if (type == TreatmentFertilizerType.FERTILIZER) fertilizerCount else protectionCount
                    val chipText = if (type == TreatmentFertilizerType.FERTILIZER) strings.fertilizer else strings.protection
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = type },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DarkGreen,
                            selectedLabelColor = SurfaceWhite,
                            containerColor = SurfaceWhite,
                            labelColor = DarkGreen
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = CardBorder,
                            selectedBorderColor = DarkGreen
                        ),
                        label = {
                            Text(
                                text = "$chipText ($count)",
                                maxLines = 1,
                                softWrap = false,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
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

                        val isFertilizer = record.type == TreatmentFertilizerType.FERTILIZER.name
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
                                    CardIconBadge(
                                        icon = if (isFertilizer) Icons.Outlined.Eco else Icons.Outlined.Shield,
                                        tint = DarkGreen
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    CardVerticalDivider(heightDp = 62)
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
                                        Text(
                                            text = record.productName,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DarkGreen,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        CardDateMetaRow(
                                            dateText = formatEpochDayShort(record.dateEpochDay),
                                            extraText = "${formatNumber(record.quantity)} $unitLabel"
                                        )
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
    var selectedUnit by remember {
        mutableStateOf(
            if (initial?.unit == MeasurementUnit.KILOGRAMS.name) {
                MeasurementUnit.KILOGRAMS
            } else {
                MeasurementUnit.LITERS
            }
        )
    }
    var dateEpochDay by remember {
        mutableStateOf(initial?.dateEpochDay ?: LocalDate.now().toEpochDay())
    }
    var productName by remember { mutableStateOf(initial?.productName ?: "") }
    var quantityText by remember { mutableStateOf(toEditableNumberString(initial?.quantity)) }
    var costText by remember { mutableStateOf(toEditableNumberString(initial?.cost)) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val strings = S
    var errorText by remember { mutableStateOf<String?>(null) }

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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                OutlinedTextField(
                    value = productName,
                    onValueChange = { productName = it },
                    label = { Text(strings.productOrFertRequired) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { input ->
                            quantityText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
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
                            selected = selectedUnit == unit,
                            onClick = { selectedUnit = unit },
                            label = { Text(if (unit == MeasurementUnit.KILOGRAMS) strings.unitKg else strings.unitL) }
                        )
                    }
                }
                OutlinedTextField(
                    value = costText,
                    onValueChange = { input ->
                        costText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
                    },
                    label = { Text(strings.costRequired) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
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
                    val qty = parseDecimalInput(quantityText)
                    val cost = parseDecimalInput(costText)
                    if (productName.isBlank()) {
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
                    onSave(
                        TreatmentFertilizerRecord(
                            id = initial?.id ?: "",
                            fieldId = fieldId,
                            type = selectedType.name,
                            dateEpochDay = dateEpochDay,
                            productName = productName.trim(),
                            quantity = qty,
                            unit = selectedUnit.name,
                            cost = cost,
                            note = note.trim()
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
