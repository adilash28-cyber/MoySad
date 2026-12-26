package com.adilfarm.app.ui.screens.field

import androidx.compose.ui.unit.sp
import com.adilfarm.app.ui.i18n.S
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
import com.adilfarm.app.domain.model.IrrigationRecord
import com.adilfarm.app.domain.model.SectionLimits
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.SectionTotalCard
import com.adilfarm.app.ui.components.formatEpochDayShort
import com.adilfarm.app.ui.components.CardVerticalDivider
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.CardIconBadge
import com.adilfarm.app.ui.components.CardDateMetaRow
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.IrrigationBlue
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import java.time.LocalDate
import kotlin.math.roundToInt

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
    val strings = S
    var showForm by remember { mutableStateOf(false) }
    var recordToDelete by remember { mutableStateOf<IrrigationRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearError()
        }
    }

    val canAdd = true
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
                    Icon(Icons.Default.Add, contentDescription = strings.add, modifier = Modifier.size(28.dp))
                }
            }
        },
        bottomBar = {
            if (records.isNotEmpty()) {
                SectionTotalCard(
                    label = strings.totalIrrigation,
                    amountText = "$totalHours ${strings.unitHour} $totalRemainingMinutes ${strings.unitMin}",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.WaterDrop,
                            contentDescription = null,
                            tint = IrrigationBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    },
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
                        contentDescription = strings.back,
                        tint = DarkGreen
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.secIrrigation,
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
                        text = strings.noIrrigationYet,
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CardIconBadge(
                                    icon = Icons.Outlined.WaterDrop,
                                    tint = IrrigationBlue,
                                    bgColor = IrrigationBlue.copy(alpha = 0.12f)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                CardVerticalDivider(heightDp = 42)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${record.durationHours} ${strings.unitHour} ${record.durationMinutes} ${strings.unitMin}",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IrrigationBlue
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    CardDateMetaRow(dateText = formatEpochDayShort(record.dateEpochDay))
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
            title = strings.deleteIrrigationTitle,
            message = strings.deleteRecordMsg,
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
    var hoursText by remember {
        mutableStateOf(
            if (initial == null) {
                ""
            } else {
                val totalHours = initial.durationHours + initial.durationMinutes / 60.0
                if (totalHours == 0.0) {
                    ""
                } else {
                    val rounded = (totalHours * 100.0).roundToInt() / 100.0
                    if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
                }
            }
        )
    }
    val strings = S
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (initial == null) strings.newIrrigation else strings.editIrrigation) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DatePickerField(
                    label = strings.date,
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it },
                    allowFutureDates = false
                )
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { input ->
                        val cleaned = input.filter { c -> c.isDigit() || c == '.' || c == ',' }
                        val sepCount = cleaned.count { it == '.' || it == ',' }
                        if (sepCount <= 1) {
                            hoursText = cleaned
                        }
                    },
                    label = { Text(strings.hoursLabel) },
                    placeholder = { Text("1.5") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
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
                    val parsedHours = hoursText.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val totalMinutes = (parsedHours * 60.0).roundToInt()
                    if (totalMinutes <= 0) {
                        errorText = strings.errEnterDuration
                        return@Button
                    }
                    val hours = totalMinutes / 60
                    val minutes = totalMinutes % 60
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
                Text(strings.save)
            }
        }
    )
}
