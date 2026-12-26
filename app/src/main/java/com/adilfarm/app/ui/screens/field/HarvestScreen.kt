package com.adilfarm.app.ui.screens.field

import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.components.ThousandsSeparatorVisualTransformation
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.domain.model.HarvestSaleRecord
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.SectionTotalCard
import com.adilfarm.app.ui.components.formatEpochDayShort
import androidx.compose.ui.text.style.TextOverflow
import com.adilfarm.app.ui.components.CardVerticalDivider
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.CardIconBadge
import com.adilfarm.app.ui.components.CardDateMetaRow
import com.adilfarm.app.ui.components.CardAmountStrip
import androidx.compose.material.icons.outlined.Inventory2
import com.adilfarm.app.ui.components.formatMoney
import com.adilfarm.app.ui.components.formatNumber
import com.adilfarm.app.ui.components.parseDecimalInput
import com.adilfarm.app.ui.components.toEditableNumberString
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.LightBackground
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
        records.fold(BigDecimal.ZERO) { acc, item ->
            acc.add(BigDecimal.valueOf(item.quantityKg).multiply(BigDecimal.valueOf(item.pricePerKg)))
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
                        text = fieldName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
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
                                    CardIconBadge(icon = Icons.Outlined.Inventory2, tint = DarkGreen)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    CardVerticalDivider(heightDp = 48)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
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
                                            dateText = formatEpochDayShort(record.saleDateEpochDay),
                                            extraText = "${formatNumber(record.quantityKg)} ${strings.unitKg} × ${formatMoney(record.pricePerKg)}"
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

@Composable
private fun HarvestFormDialog(
    fieldId: String,
    initial: HarvestSaleRecord?,
    onDismiss: () -> Unit,
    onSave: (HarvestSaleRecord) -> Unit
) {
    var productName by remember { mutableStateOf(initial?.productName ?: "") }
    var dateEpochDay by remember {
        mutableStateOf(initial?.saleDateEpochDay ?: LocalDate.now().toEpochDay())
    }
    var qtyText by remember { mutableStateOf(toEditableNumberString(initial?.quantityKg)) }
    var priceText by remember { mutableStateOf(toEditableNumberString(initial?.pricePerKg)) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val strings = S
    var errorText by remember { mutableStateOf<String?>(null) }

    val total = BigDecimal.valueOf(parseDecimalInput(qtyText) ?: 0.0)
        .multiply(BigDecimal.valueOf(parseDecimalInput(priceText) ?: 0.0))
        .toDouble()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (initial == null) strings.newHarvestSale else strings.editSale) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = productName,
                    onValueChange = { productName = it },
                    label = { Text(strings.harvestProductRequired) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                DatePickerField(
                    label = strings.saleDateLabel,
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it },
                    allowFutureDates = false
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { input ->
                            qtyText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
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
                        value = priceText,
                        onValueChange = { input ->
                            priceText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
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
                    val qty = parseDecimalInput(qtyText)
                    val price = parseDecimalInput(priceText)
                    if (productName.isBlank()) {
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
                    onSave(
                        HarvestSaleRecord(
                            id = initial?.id ?: "",
                            fieldId = fieldId,
                            productName = productName.trim(),
                            saleDateEpochDay = dateEpochDay,
                            quantityKg = qty,
                            pricePerKg = price,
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
