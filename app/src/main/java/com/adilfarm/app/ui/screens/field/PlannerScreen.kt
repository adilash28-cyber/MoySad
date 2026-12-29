package com.adilfarm.app.ui.screens.field

import android.widget.Toast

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.domain.model.PlannerTask
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.formatEpochDayShort
import androidx.compose.ui.text.style.TextOverflow
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.CardDateMetaRow
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import java.time.LocalDate

@Composable
fun PlannerScreen(
    fieldId: String,
    fieldName: String,
    tasks: List<PlannerTask>,
    fields: List<Field> = emptyList(),
    isGlobal: Boolean = false,
    onSave: (PlannerTask) -> Unit,
    onToggleComplete: (String) -> Unit,
    onDelete: (String) -> Unit,
    onBack: () -> Unit
) {
    var editingTask by remember { mutableStateOf<PlannerTask?>(null) }
    val strings = S
    var showForm by remember { mutableStateOf(false) }
    var taskToDelete by remember { mutableStateOf<PlannerTask?>(null) }
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (!granted) {
                Toast.makeText(context, strings.notificationDeniedHint, Toast.LENGTH_LONG).show()
            }
        }
    )

    val sortedTasks = remember(tasks) {
        tasks.sortedWith(compareBy<PlannerTask> { it.isCompleted }.thenBy { it.dueDateEpochDay })
    }
    val plotNameById = remember(fields) { fields.associate { it.id to it.name } }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_section_planner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTask = null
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
                        text = strings.secPlanner,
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

            if (sortedTasks.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.noTasksYet,
                        style = MaterialTheme.typography.titleMedium,
                        color = SecondaryText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sortedTasks, key = { it.id }) { task ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = task.isCompleted,
                                    onCheckedChange = { onToggleComplete(task.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = PrimaryGreen)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (task.isCompleted) SecondaryText else DarkGreen,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val plotName = if (isGlobal) task.fieldId?.let { plotNameById[it] } else null
                                    val extra = buildList {
                                        if (!plotName.isNullOrBlank()) add(plotName)
                                        add(if (task.isCompleted) strings.statusDone else strings.statusNotDone)
                                    }.joinToString(" • ")
                                    Spacer(modifier = Modifier.height(4.dp))
                                    CardDateMetaRow(
                                        dateText = formatEpochDayShort(task.dueDateEpochDay),
                                        extraText = extra
                                    )
                                    if (task.note.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = task.note,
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
                                        editingTask = task
                                        showForm = true
                                    },
                                    onDelete = { taskToDelete = task }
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
        PlannerFormDialog(
            fieldId = fieldId,
            fields = fields,
            isGlobal = isGlobal,
            initial = editingTask,
            onDismiss = { showForm = false },
            onSave = { task ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onSave(task)
                showForm = false
            }
        )
    }

    taskToDelete?.let { task ->
        ConfirmDeleteDialog(
            title = strings.deleteTaskTitle,
            message = String.format(strings.deleteNamedMsgFormat, task.title),
            onDismiss = { taskToDelete = null },
            onConfirmDelete = {
                onDelete(task.id)
                taskToDelete = null
            }
        )
    }
}

@Composable
private fun PlannerFormDialog(
    fieldId: String,
    fields: List<Field>,
    isGlobal: Boolean,
    initial: PlannerTask?,
    onDismiss: () -> Unit,
    onSave: (PlannerTask) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var dateEpochDay by remember {
        mutableStateOf(initial?.dueDateEpochDay ?: LocalDate.now().toEpochDay())
    }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var selectedFieldId by remember {
        mutableStateOf(initial?.fieldId ?: if (isGlobal) fields.firstOrNull()?.id ?: "" else fieldId)
    }
    var plotMenuExpanded by remember { mutableStateOf(false) }
    val strings = S
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = { Text(if (initial == null) strings.newTask else strings.editTask) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.taskTitleRequired) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                if (isGlobal && fields.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val selectedName = fields.firstOrNull { it.id == selectedFieldId }?.name ?: strings.errEnterTaskTitle.let { strings.selectPlotLabel }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                                .clickable { plotMenuExpanded = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.plot}: $selectedName",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PrimaryText
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = strings.selectPlotLabel,
                                tint = DarkGreen
                            )
                        }
                        DropdownMenu(
                            expanded = plotMenuExpanded,
                            onDismissRequest = { plotMenuExpanded = false }
                        ) {
                            fields.forEach { field ->
                                DropdownMenuItem(
                                    text = { Text(field.name) },
                                    onClick = {
                                        selectedFieldId = field.id
                                        plotMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                DatePickerField(
                    label = strings.dueDateLabel,
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it }
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(strings.noteOptional) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
                Text(
                    text = strings.reminderNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryText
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
                    if (title.isBlank()) {
                        errorText = strings.errEnterTaskTitle
                        return@Button
                    }
                    onSave(
                        PlannerTask(
                            id = initial?.id ?: "",
                            title = title.trim(),
                            dueDateEpochDay = dateEpochDay,
                            note = note.trim(),
                            isCompleted = initial?.isCompleted ?: false,
                            reminderMinutesBefore = 24L * 60L,
                            recurrenceRule = null,
                            fieldId = if (isGlobal) selectedFieldId.ifBlank { null } else (initial?.fieldId ?: fieldId)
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
