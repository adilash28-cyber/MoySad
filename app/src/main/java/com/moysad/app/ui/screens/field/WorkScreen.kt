package com.moysad.app.ui.screens.field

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
import com.moysad.app.R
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
import com.moysad.app.domain.model.SectionLimits
import com.moysad.app.domain.model.WorkRecord
import com.moysad.app.ui.components.farmTextFieldColors
import com.moysad.app.ui.components.ConfirmDeleteDialog
import com.moysad.app.ui.components.DatePickerField
import com.moysad.app.ui.components.SectionTotalCard
import com.moysad.app.ui.components.formatEpochDay
import com.moysad.app.ui.components.formatMoney
import com.moysad.app.ui.components.parseDecimalInput
import com.moysad.app.ui.components.toEditableNumberString
import com.moysad.app.ui.theme.CardBorder
import com.moysad.app.ui.theme.DangerRed
import com.moysad.app.ui.theme.DarkGreen
import com.moysad.app.ui.theme.LightBackground
import com.moysad.app.ui.theme.PrimaryGreen
import com.moysad.app.ui.theme.PrimaryText
import com.moysad.app.ui.theme.SecondaryText
import com.moysad.app.ui.theme.SurfaceWhite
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
    var showForm by remember { mutableStateOf(false) }
    var recordToDelete by remember { mutableStateOf<WorkRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearError()
        }
    }

    val canAdd = records.size < SectionLimits.MAX_RECORDS_PER_FIELD_LITE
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
                    Icon(Icons.Default.Add, contentDescription = "Добавить", modifier = Modifier.size(28.dp))
                }
            }
        },
        bottomBar = {
            if (records.isNotEmpty()) {
                SectionTotalCard(
                    label = "Итого расходы:",
                    amountText = formatMoney(totalCost),
                    amountColor = DangerRed,
                    backgroundColor = DangerRed.copy(alpha = 0.08f),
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
                        contentDescription = "Назад",
                        tint = DarkGreen
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Работы",
                        style = MaterialTheme.typography.titleLarge,
                        color = DarkGreen
                    )
                    Text(
                        text = "$fieldName • ${records.size}/${SectionLimits.MAX_RECORDS_PER_FIELD_LITE}",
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
                        text = "Записей работ пока нет",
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingRecord = record
                                    showForm = true
                                },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = record.workType,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryText
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = formatEpochDay(record.dateEpochDay),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SecondaryText
                                        )
                                        Text(
                                            text = "• ${formatMoney(record.totalCost)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DangerRed
                                        )
                                    }
                                    if (record.note.isNotBlank()) {
                                        Text(
                                            text = record.note,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SecondaryText
                                        )
                                    }
                                }
                                IconButton(onClick = { recordToDelete = record }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Удалить",
                                        tint = DangerRed.copy(alpha = 0.8f)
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
            title = "Удалить работу?",
            message = "Запись «${record.workType}» будет удалена.",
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
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (initial == null) "Новая работа" else "Редактировать работу") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = workType,
                    onValueChange = { workType = it },
                    label = { Text("Вид работы *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                DatePickerField(
                    label = "Дата",
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it },
                    allowFutureDates = false
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { input ->
                        costText = input.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ' ' }
                    },
                    label = { Text("Общая стоимость всей работы *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Примечание (необязательно)") },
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
                Text("Отмена", color = SecondaryText)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cost = parseDecimalInput(costText)
                    if (workType.isBlank()) {
                        errorText = "Введите вид работы"
                        return@Button
                    }
                    if (cost == null || cost < 0.0) {
                        errorText = "Введите общую стоимость"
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
                Text("Сохранить")
            }
        }
    )
}
