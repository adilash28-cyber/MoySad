package com.adilfarm.app.ui.screens.field

import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.components.ThousandsSeparatorVisualTransformation
import androidx.compose.foundation.BorderStroke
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
import com.adilfarm.app.domain.model.SectionLimits
import com.adilfarm.app.domain.model.WorkRecord
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.SectionTotalCard
import com.adilfarm.app.ui.components.formatEpochDayShort
import androidx.compose.ui.text.style.TextOverflow
import com.adilfarm.app.ui.components.CardVerticalDivider
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.CardEmblemWithDate
import com.adilfarm.app.ui.components.CardDateMetaRow
import com.adilfarm.app.ui.components.CardAmountStrip
import androidx.compose.material.icons.outlined.Handyman
import com.adilfarm.app.ui.components.formatMoney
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
fun WorkScreen(
    fieldId: String,
    fieldName: String,
    records: List<WorkRecord>,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSave: (WorkRecord) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    var editingRecord by remember { mutableStateOf<WorkRecord?>(null) }
    val strings = S
    var showForm by remember { mutableStateOf(false) }
    var recordToDelete by remember { mutableStateOf<WorkRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearError()
        }
    }

    val canAdd = true
    val totalCost = remember(records) {
        records.fold(BigDecimal.ZERO) { acc, item -> acc.add(BigDecimal.valueOf(item.totalCost)) }.toDouble()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_section_work),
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
            if (records.isNotEmpty()) {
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
                        text = strings.secWork,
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
                        text = strings.noWorksYet,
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
                                    CardEmblemWithDate(resId = R.drawable.ic_section_work, dateText = formatEpochDayShort(record.dateEpochDay))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    CardVerticalDivider(heightDp = 48)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = record.workType,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DarkGreen,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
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
                                    amountText = formatMoney(record.totalCost),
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
        WorkFormDialog(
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
            title = strings.deleteWorkTitle,
            message = String.format(strings.deleteNamedMsgFormat, record.workType),
            onDismiss = { recordToDelete = null },
            onConfirmDelete = {
                onDelete(record.id)
                recordToDelete = null
            }
        )
    }
}

@Composable
private fun WorkFormDialog(
    fieldId: String,
    initial: WorkRecord?,
    onDismiss: () -> Unit,
    onSave: (WorkRecord) -> Unit
) {
    var workType by remember { mutableStateOf(initial?.workType ?: "") }
    var dateEpochDay by remember {
        mutableStateOf(initial?.dateEpochDay ?: LocalDate.now().toEpochDay())
    }
    var costText by remember { mutableStateOf(toEditableNumberString(initial?.totalCost)) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val strings = S
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (initial == null) strings.newWork else strings.editWork) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = workType,
                    onValueChange = { workType = it },
                    label = { Text(strings.workTypeRequired) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                DatePickerField(
                    label = strings.date,
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it },
                    allowFutureDates = false
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { input ->
                        costText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
                    },
                    label = { Text(strings.workTotalCostRequired) },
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
                    val cost = parseDecimalInput(costText)
                    if (workType.isBlank()) {
                        errorText = strings.errEnterWorkType
                        return@Button
                    }
                    if (cost == null || cost < 0.0) {
                        errorText = strings.errEnterTotalCost
                        return@Button
                    }
                    onSave(
                        WorkRecord(
                            id = initial?.id ?: "",
                            fieldId = fieldId,
                            workType = workType.trim(),
                            dateEpochDay = dateEpochDay,
                            totalCost = cost,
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
