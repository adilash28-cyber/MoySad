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
import androidx.compose.material.icons.outlined.WaterDrop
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
import com.moysad.app.domain.model.IrrigationRecord
import com.moysad.app.domain.model.SectionLimits
import com.moysad.app.ui.components.farmTextFieldColors
import com.moysad.app.ui.components.ConfirmDeleteDialog
import com.moysad.app.ui.components.DatePickerField
import com.moysad.app.ui.components.SectionTotalCard
import com.moysad.app.ui.components.formatEpochDay
import com.moysad.app.ui.theme.CardBorder
import com.moysad.app.ui.theme.DangerRed
import com.moysad.app.ui.theme.DarkGreen
import com.moysad.app.ui.theme.IrrigationBlue
import com.moysad.app.ui.theme.LightBackground
import com.moysad.app.ui.theme.PrimaryText
import com.moysad.app.ui.theme.SecondaryText
import com.moysad.app.ui.theme.SurfaceWhite
import java.time.LocalDate

@Composable
fun IrrigationScreen(
    fieldId: String,
    fieldName: String,
    records: List<IrrigationRecord>,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSave: (IrrigationRecord) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    var editingRecord by remember { mutableStateOf<IrrigationRecord?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var recordToDelete by remember { mutableStateOf<IrrigationRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearError()
        }
    }

    val canAdd = records.size < SectionLimits.MAX_RECORDS_PER_FIELD_LITE
    val totalMinutesAll = remember(records) {
        records.sumOf { it.durationHours.toLong() * 60L + it.durationMinutes.toLong() }
    }
    val totalHours = totalMinutesAll / 60L
    val totalRemainingMinutes = totalMinutesAll % 60L

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_section_irrigation),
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
                    containerColor = IrrigationBlue,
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
                    label = "Всего полива:",
                    amountText = "$totalHours ч $totalRemainingMinutes мин",
                    amountColor = IrrigationBlue,
                    backgroundColor = IrrigationBlue.copy(alpha = 0.08f),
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
                        text = "Полив",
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
                        text = "Записей полива пока нет",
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
                                Icon(
                                    imageVector = Icons.Outlined.WaterDrop,
                                    contentDescription = null,
                                    tint = IrrigationBlue
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = formatEpochDay(record.dateEpochDay),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryText
                                    )
                                    Text(
                                        text = "Длительность: ${record.durationHours} ч ${record.durationMinutes} мин",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SecondaryText
                                    )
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
        IrrigationFormDialog(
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
            title = "Удалить запись полива?",
            message = "Запись за ${formatEpochDay(record.dateEpochDay)} будет удалена.",
            onDismiss = { recordToDelete = null },
            onConfirmDelete = {
                onDelete(record.id)
                recordToDelete = null
            }
        )
    }
}

@Composable
private fun IrrigationFormDialog(
    fieldId: String,
    initial: IrrigationRecord?,
    onDismiss: () -> Unit,
    onSave: (IrrigationRecord) -> Unit
) {
    var dateEpochDay by remember {
        mutableStateOf(initial?.dateEpochDay ?: LocalDate.now().toEpochDay())
    }
    var hoursText by remember { mutableStateOf(initial?.durationHours?.toString() ?: "") }
    var minutesText by remember { mutableStateOf(initial?.durationMinutes?.toString() ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (initial == null) "Новый полив" else "Редактировать полив") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DatePickerField(
                    label = "Дата",
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it },
                    allowFutureDates = false
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it.filter { c -> c.isDigit() } },
                        label = { Text("Часы") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = farmTextFieldColors()
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter { c -> c.isDigit() } },
                        label = { Text("Минуты") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = farmTextFieldColors()
                    )
                }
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
                    val hours = hoursText.toIntOrNull() ?: 0
                    val minutes = minutesText.toIntOrNull() ?: 0
                    if (hours == 0 && minutes == 0) {
                        errorText = "Укажите продолжительность полива"
                        return@Button
                    }
                    if (minutes > 59) {
                        errorText = "Минуты должны быть от 0 до 59"
                        return@Button
                    }
                    onSave(
                        IrrigationRecord(
                            id = initial?.id ?: "",
                            fieldId = fieldId,
                            dateEpochDay = dateEpochDay,
                            durationHours = hours,
                            durationMinutes = minutes
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = IrrigationBlue)
            ) {
                Text("Сохранить")
            }
        }
    )
}
