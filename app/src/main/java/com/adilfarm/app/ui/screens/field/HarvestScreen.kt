package com.adilfarm.app.ui.screens.field

import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.components.ThousandsSeparatorVisualTransformation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.R
import com.adilfarm.app.domain.model.HarvestSaleItem
import com.adilfarm.app.domain.model.HarvestSaleRecord
import com.adilfarm.app.domain.model.effectiveItems
import com.adilfarm.app.ui.components.CardAmountStrip
import com.adilfarm.app.ui.components.CardEmblemWithDate
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.CardVerticalDivider
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.GoldCoinsIcon
import com.adilfarm.app.ui.components.SectionTotalCard
import com.adilfarm.app.ui.components.SoftGreenStrip
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.formatEpochDayShort
import com.adilfarm.app.ui.components.formatMoney
import com.adilfarm.app.ui.components.formatNumber
import com.adilfarm.app.ui.components.parseDecimalInput
import com.adilfarm.app.ui.components.toEditableNumberString
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.LightGreen
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.time.LocalDate

@Composable
fun HarvestScreen(
    fieldId: String,
    fieldName: String,
    records: List<HarvestSaleRecord>,
    onSave: (HarvestSaleRecord) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    var editingRecord by remember { mutableStateOf<HarvestSaleRecord?>(null) }
    val strings = S
    var showForm by remember { mutableStateOf(false) }
    var recordToDelete by remember { mutableStateOf<HarvestSaleRecord?>(null) }

    val totalIncome = remember(records) {
        records.fold(BigDecimal.ZERO) { acc, rec ->
            rec.effectiveItems().fold(acc) { inner, item ->
                inner.add(BigDecimal.valueOf(item.quantityKg).multiply(BigDecimal.valueOf(item.pricePerKg)))
            }
        }.toDouble()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_section_harvest),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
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
        },
        bottomBar = {
            if (records.isNotEmpty()) {
                SectionTotalCard(
                    label = strings.totalIncomeLabel,
                    amountText = formatMoney(totalIncome),
                    amountColor = DarkGreen,
                    backgroundColor = LightGreen,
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
                        text = strings.secHarvest,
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

            Spacer(modifier = Modifier.height(16.dp))

            if (records.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.noHarvestYet,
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
                    items(records, key = { it.id }) { record ->
                        val saleItems = record.effectiveItems()
                        val isMultiSale = saleItems.size >= 2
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
                                    CardEmblemWithDate(
                                        resId = R.drawable.ic_section_harvest,
                                        dateText = formatEpochDayShort(record.saleDateEpochDay)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    CardVerticalDivider(heightDp = if (isMultiSale) 68 else 48)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (isMultiSale) {
                                            saleItems.forEach { item ->
                                                Text(
                                                    text = "${item.productName} • ${formatNumber(item.quantityKg)} ${strings.unitKg}",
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
                                                text = "${formatNumber(record.quantityKg)} ${strings.unitKg} × ${formatMoney(record.pricePerKg)}",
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
                                if (isMultiSale) {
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
                                            text = strings.totalAmountLabel,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = PrimaryText,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = formatMoney(record.totalAmount),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DarkGreen,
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
                                            saleItems.forEach { item ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${item.productName} (${formatNumber(item.quantityKg)} ${strings.unitKg} × ${formatMoney(item.pricePerKg)})",
                                                        fontSize = 13.sp,
                                                        color = PrimaryText,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = formatMoney(item.totalAmount),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = DarkGreen,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    CardAmountStrip(
                                        label = strings.totalAmountLabel,
                                        amountText = formatMoney(record.totalAmount),
                                        amountColor = DarkGreen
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
        HarvestFormDialog(
            fieldId = fieldId,
            initial = editingRecord,
            onDismiss = { showForm = false },
            onSave = {
                onSave(it)
                showForm = false
            }
        )
    }

    recordToDelete?.let { record ->
        ConfirmDeleteDialog(
            title = strings.deleteSaleTitle,
            message = String.format(strings.deleteNamedMsgFormat, record.productName),
            onDismiss = { recordToDelete = null },
            onConfirmDelete = {
                onDelete(record.id)
                recordToDelete = null
            }
        )
    }
}

private class EditableHarvestRow(
    initialName: String = "",
    initialQty: String = "",
    initialPrice: String = ""
) {
    var productName by mutableStateOf(initialName)
    var qtyText by mutableStateOf(initialQty)
    var priceText by mutableStateOf(initialPrice)
}

@Composable
private fun HarvestFormDialog(
    fieldId: String,
    initial: HarvestSaleRecord?,
    onDismiss: () -> Unit,
    onSave: (HarvestSaleRecord) -> Unit
) {
    var dateEpochDay by remember {
        mutableStateOf(initial?.saleDateEpochDay ?: LocalDate.now().toEpochDay())
    }
    val rows = remember {
        mutableStateListOf<EditableHarvestRow>().apply {
            if (initial != null) {
                initial.effectiveItems().forEach { item ->
                    add(
                        EditableHarvestRow(
                            initialName = item.productName,
                            initialQty = toEditableNumberString(item.quantityKg),
                            initialPrice = toEditableNumberString(item.pricePerKg)
                        )
                    )
                }
            } else {
                add(EditableHarvestRow())
            }
        }
    }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val strings = S
    var errorText by remember { mutableStateOf<String?>(null) }

    val total = rows.fold(BigDecimal.ZERO) { acc, row ->
        val q = BigDecimal.valueOf(parseDecimalInput(row.qtyText) ?: 0.0)
        val p = BigDecimal.valueOf(parseDecimalInput(row.priceText) ?: 0.0)
        acc.add(q.multiply(p))
    }.toDouble()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (initial == null) strings.newHarvestSale else strings.editSale) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DatePickerField(
                    label = strings.saleDateLabel,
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
                            value = row.productName,
                            onValueChange = { row.productName = it },
                            label = { Text(strings.harvestProductRequired) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = farmTextFieldColors()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = row.qtyText,
                                onValueChange = { input ->
                                    row.qtyText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
                                },
                                label = { Text(strings.qtyKgRequired) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                visualTransformation = ThousandsSeparatorVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = farmTextFieldColors()
                            )
                            OutlinedTextField(
                                value = row.priceText,
                                onValueChange = { input ->
                                    row.priceText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
                                },
                                label = { Text(strings.pricePerKgRequired) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                visualTransformation = ThousandsSeparatorVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = farmTextFieldColors()
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val lastName = rows.lastOrNull()?.productName ?: ""
                        rows.add(EditableHarvestRow(initialName = lastName))
                    },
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
                    Text(
                        strings.addAnotherProduct,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LightGreen)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = strings.totalAmountLabel, color = DarkGreen, fontWeight = FontWeight.Medium)
                    Text(text = formatMoney(total), color = DarkGreen, fontWeight = FontWeight.Bold)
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
                    val parsedItems = mutableListOf<HarvestSaleItem>()
                    for (row in rows) {
                        val qty = parseDecimalInput(row.qtyText)
                        val price = parseDecimalInput(row.priceText)
                        if (row.productName.isBlank()) {
                            errorText = strings.errEnterHarvestProduct
                            return@Button
                        }
                        if (qty == null || qty <= 0.0) {
                            errorText = strings.errEnterQtyKg
                            return@Button
                        }
                        if (price == null || price < 0.0) {
                            errorText = strings.errEnterPricePerKg
                            return@Button
                        }
                        parsedItems.add(
                            HarvestSaleItem(
                                productName = row.productName.trim(),
                                quantityKg = qty,
                                pricePerKg = price
                            )
                        )
                    }
                    val first = parsedItems.first()
                    val isMulti = parsedItems.size >= 2
                    val uniqueNames = parsedItems.map { it.productName }.distinct()
                    val summaryName = if (isMulti) uniqueNames.joinToString(" + ") else first.productName
                    onSave(
                        HarvestSaleRecord(
                            id = initial?.id ?: "",
                            fieldId = fieldId,
                            productName = summaryName,
                            saleDateEpochDay = dateEpochDay,
                            quantityKg = first.quantityKg,
                            pricePerKg = first.pricePerKg,
                            note = note.trim(),
                            items = if (isMulti) parsedItems else emptyList()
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
