package com.adilfarm.app.ui.screens.field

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.R
import com.adilfarm.app.domain.model.ProductItem
import com.adilfarm.app.domain.model.ProductRecord
import com.adilfarm.app.domain.model.ProductUnit
import com.adilfarm.app.ui.components.CardAmountStrip
import com.adilfarm.app.ui.components.CardEmblemWithDate
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.CardVerticalDivider
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.SoftGreenStrip
import com.adilfarm.app.ui.components.ThousandsSeparatorVisualTransformation
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.formatNumber
import com.adilfarm.app.ui.components.formatEpochDayShort
import com.adilfarm.app.ui.components.parseDecimalInput
import com.adilfarm.app.ui.components.toEditableNumberString
import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.SurfaceWhite
import java.math.BigDecimal
import java.time.LocalDate

@Composable
private fun productUnitLabel(unit: ProductUnit): String = when (unit) {
    ProductUnit.KG -> S.unitKg
    ProductUnit.L -> S.unitL
    ProductUnit.PCS -> S.unitPcs
    ProductUnit.FRAME -> S.unitFrame
}

@Composable
fun ProductsScreen(
    fieldId: String,
    fieldName: String,
    records: List<ProductRecord>,
    onBack: () -> Unit,
    onSave: (ProductRecord) -> Unit,
    onDelete: (String) -> Unit
) {
    var editingRecord by remember { mutableStateOf<ProductRecord?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var deletingRecord by remember { mutableStateOf<ProductRecord?>(null) }

    val totalIncome = records.fold(BigDecimal.ZERO) { acc, rec ->
        rec.items.fold(acc) { inner, itItem ->
            inner.add(BigDecimal.valueOf(itItem.quantity).multiply(BigDecimal.valueOf(itItem.pricePerUnit)))
        }
    }.toDouble()

    Scaffold(
        containerColor = LightBackground,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingRecord = null
                    showDialog = true
                },
                containerColor = PrimaryGreen,
                contentColor = SurfaceWhite,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(4.dp),
                modifier = Modifier.navigationBarsPadding()
            ) {
                Icon(Icons.Default.Add, contentDescription = S.add)
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.bg_section_products),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = S.back,
                            tint = DarkGreen
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = S.secProducts,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = DarkGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$fieldName (${records.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryText.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (records.isNotEmpty()) {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        CardAmountStrip(
                            label = S.totalIncomeLabel,
                            amountText = formatNumber(totalIncome),
                            amountColor = DarkGreen,
                            stripColor = SoftGreenStrip
                        )
                    }
                }

                if (records.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = S.noProductsYet,
                            color = SecondaryText,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(records, key = { it.id }) { rec ->
                            ProductRecordCard(
                                record = rec,
                                onEdit = {
                                    editingRecord = rec
                                    showDialog = true
                                },
                                onDelete = { deletingRecord = rec }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        ProductEditorDialog(
            fieldId = fieldId,
            initial = editingRecord,
            onDismiss = { showDialog = false },
            onSave = { rec ->
                onSave(rec)
                showDialog = false
            }
        )
    }

    deletingRecord?.let { rec ->
        ConfirmDeleteDialog(
            title = S.deleteProductTitle,
            message = rec.items.firstOrNull()?.productName.orEmpty(),
            onDismiss = { deletingRecord = null },
            onConfirmDelete = {
                onDelete(rec.id)
                deletingRecord = null
            }
        )
    }
}

@Composable
private fun ProductRecordCard(
    record: ProductRecord,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val firstItem = record.items.firstOrNull()
    val hasMultiple = record.items.size > 1
    val titleText = if (hasMultiple) {
        "${firstItem?.productName.orEmpty()} +${record.items.size - 1}"
    } else {
        firstItem?.productName.orEmpty()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = hasMultiple || record.note.isNotBlank()) { expanded = !expanded },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite.copy(alpha = 0.96f)),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardEmblemWithDate(
                    resId = R.drawable.ic_section_products,
                    dateText = formatEpochDayShort(record.dateEpochDay)
                )
                Spacer(modifier = Modifier.width(10.dp))
                CardVerticalDivider(heightDp = 50)
                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = PrimaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!hasMultiple && firstItem != null) {
                        val unitStr = productUnitLabel(ProductUnit.fromNameOrDefault(firstItem.unit))
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${formatNumber(firstItem.quantity)} $unitStr × ${formatNumber(firstItem.pricePerUnit)}",
                            fontSize = 13.sp,
                            color = SecondaryText
                        )
                    } else if (hasMultiple) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${record.items.size}",
                                fontSize = 12.sp,
                                color = SecondaryText
                            )
                            Icon(
                                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = SecondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                CardMoreMenu(
                    editLabel = S.edit,
                    deleteLabel = S.delete,
                    onEdit = onEdit,
                    onDelete = onDelete
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, start = 4.dp, end = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasMultiple) {
                        record.items.forEach { item ->
                            val u = productUnitLabel(ProductUnit.fromNameOrDefault(item.unit))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${item.productName} (${formatNumber(item.quantity)} $u × ${formatNumber(item.pricePerUnit)})",
                                    fontSize = 13.sp,
                                    color = PrimaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatNumber(item.totalAmount),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DarkGreen
                                )
                            }
                        }
                    }
                    if (record.note.isNotBlank()) {
                        Text(
                            text = record.note,
                            fontSize = 13.sp,
                            color = SecondaryText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            CardAmountStrip(
                label = S.totalAmountLabel,
                amountText = formatNumber(record.totalAmount),
                amountColor = DarkGreen,
                stripColor = SoftGreenStrip
            )
        }
    }
}

private class ProductDraftRow(
    name: String = "",
    qty: String = "",
    unit: ProductUnit = ProductUnit.KG,
    price: String = ""
) {
    var name by mutableStateOf(name)
    var qty by mutableStateOf(qty)
    var unit by mutableStateOf(unit)
    var price by mutableStateOf(price)
}

@Composable
private fun ProductEditorDialog(
    fieldId: String,
    initial: ProductRecord?,
    onDismiss: () -> Unit,
    onSave: (ProductRecord) -> Unit
) {
    var dateEpochDay by remember {
        mutableStateOf(initial?.dateEpochDay ?: LocalDate.now().toEpochDay())
    }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val strings = S
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val rows = remember {
        mutableStateListOf<ProductDraftRow>().apply {
            val initItems = initial?.items.orEmpty()
            if (initItems.isEmpty()) {
                add(ProductDraftRow())
            } else {
                initItems.forEach { item ->
                    add(
                        ProductDraftRow(
                            name = item.productName,
                            qty = toEditableNumberString(item.quantity),
                            unit = ProductUnit.fromNameOrDefault(item.unit),
                            price = toEditableNumberString(item.pricePerUnit)
                        )
                    )
                }
            }
        }
    }

    val totalPreview = rows.fold(BigDecimal.ZERO) { acc, r ->
        val q = parseDecimalInput(r.qty) ?: 0.0
        val p = parseDecimalInput(r.price) ?: 0.0
        acc.add(BigDecimal.valueOf(q).multiply(BigDecimal.valueOf(p)))
    }.toDouble()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = if (initial == null) S.newProductTitle else S.editProductTitle,
                color = DarkGreen,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DatePickerField(
                    label = S.date,
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it }
                )

                rows.forEachIndexed { idx, row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                            .background(SurfaceWhite)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = row.name,
                                onValueChange = { row.name = it; errorMsg = null },
                                label = { Text(S.productNameRequired) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = farmTextFieldColors()
                            )
                            if (rows.size > 1) {
                                IconButton(
                                    onClick = { rows.removeAt(idx) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = DangerRed)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = row.qty,
                            onValueChange = { input ->
                                row.qty = input.filter { it.isDigit() || it == '.' || it == ',' || it == ' ' }
                                errorMsg = null
                            },
                            label = { Text(S.quantityRequired) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = farmTextFieldColors()
                        )

                        // Pill unit buttons: кг | л | шт | рамка
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ProductUnit.entries.forEach { u ->
                                val selected = row.unit == u
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(50))
                                        .background(if (selected) PrimaryGreen else SurfaceWhite)
                                        .border(
                                            1.dp,
                                            if (selected) PrimaryGreen else CardBorder,
                                            RoundedCornerShape(50)
                                        )
                                        .clickable { row.unit = u }
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = productUnitLabel(u),
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) SurfaceWhite else PrimaryText,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = row.price,
                            onValueChange = { input ->
                                row.price = input.filter { it.isDigit() || it == '.' || it == ',' || it == ' ' }
                                errorMsg = null
                            },
                            label = { Text(S.pricePerUnitRequired) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            visualTransformation = ThousandsSeparatorVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = farmTextFieldColors()
                        )

                        val rowSum = (parseDecimalInput(row.qty) ?: 0.0) * (parseDecimalInput(row.price) ?: 0.0)
                        if (rowSum > 0) {
                            Text(
                                text = "${S.totalAmountLabel} ${formatNumber(rowSum)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkGreen
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { rows.add(ProductDraftRow()) },
                    border = BorderStroke(1.dp, PrimaryGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(S.addAnotherBtn, color = DarkGreen, fontWeight = FontWeight.SemiBold)
                }

                if (totalPreview > 0) {
                    CardAmountStrip(
                        label = S.totalAmountLabel,
                        amountText = formatNumber(totalPreview),
                        amountColor = DarkGreen,
                        stripColor = SoftGreenStrip
                    )
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(S.noteOptional) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )

                errorMsg?.let {
                    Text(it, color = DangerRed, fontSize = 13.sp)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(S.cancel, color = SecondaryText)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val items = mutableListOf<ProductItem>()
                    for (r in rows) {
                        if (r.name.isBlank()) {
                            errorMsg = strings.errEnterProductName
                            return@Button
                        }
                        val q = parseDecimalInput(r.qty)
                        if (q == null || q <= 0.0) {
                            errorMsg = strings.errEnterQty
                            return@Button
                        }
                        val p = parseDecimalInput(r.price)
                        if (p == null || p <= 0.0) {
                            errorMsg = strings.errEnterPrice
                            return@Button
                        }
                        items.add(ProductItem(r.name.trim(), q, r.unit.name, p))
                    }
                    onSave(
                        ProductRecord(
                            id = initial?.id ?: "",
                            fieldId = fieldId,
                            dateEpochDay = dateEpochDay,
                            note = note.trim(),
                            items = items
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) {
                Text(S.save)
            }
        }
    )
}
