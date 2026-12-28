package com.adilfarm.app.ui.screens.field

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.R
import com.adilfarm.app.domain.model.DiaryNote
import com.adilfarm.app.ui.components.CardDateMetaRow
import com.adilfarm.app.ui.components.CardMoreMenu
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.DatePickerField
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.formatEpochDayShort
import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import java.time.LocalDate

/**
 * Экран «Дневник» («Օրագիր») — в визуальном стиле экрана «Планы» (PlannerScreen).
 * Доступен только авторизованным пользователям (скрыт в 7-дневном демо).
 */
@Composable
fun DiaryScreen(
    notes: List<DiaryNote>,
    onBack: () -> Unit,
    onSaveNote: (dateEpochDay: Long, title: String, text: String, existingId: String?) -> Unit,
    onDeleteNote: (String) -> Unit
) {
    val strings = S
    val currentYear = remember { LocalDate.now().year }
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    var showYearMenu by remember { mutableStateOf(false) }

    val availableYears = remember(notes, currentYear, selectedYear) {
        val noteYears = notes.map { LocalDate.ofEpochDay(it.dateEpochDay).year }
        val minYear = (noteYears + listOf(currentYear, selectedYear)).minOrNull() ?: currentYear
        (currentYear downTo minYear).toList()
    }

    var showDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<DiaryNote?>(null) }
    var noteToDelete by remember { mutableStateOf<DiaryNote?>(null) }

    val filteredNotes = remember(notes, selectedYear) {
        val start = LocalDate.of(selectedYear, 1, 1).toEpochDay()
        val end = LocalDate.of(selectedYear, 12, 31).toEpochDay()
        notes.filter { n -> n.dateEpochDay in start..end }
            .sortedWith(compareByDescending<DiaryNote> { it.dateEpochDay }.thenByDescending { it.updatedAt })
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_section_diary),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        Scaffold(
            containerColor = Color.Transparent,
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        editingNote = null
                        showDialog = true
                    },
                    shape = CircleShape,
                    containerColor = PrimaryGreen,
                    contentColor = SurfaceWhite,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = strings.diaryAddBtn,
                        modifier = Modifier.size(28.dp)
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

                // Шапка: ← Дневник (N)   [2026]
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
                    Text(
                        text = "${strings.diaryTitle} (${filteredNotes.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = DarkGreen,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        Text(
                            text = selectedYear.toString(),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkGreen,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SurfaceWhite)
                                .border(1.dp, CardBorder, RoundedCornerShape(50))
                                .clickable { showYearMenu = true }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        DropdownMenu(
                            expanded = showYearMenu,
                            onDismissRequest = { showYearMenu = false }
                        ) {
                            availableYears.forEach { year ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = year.toString(),
                                            fontWeight = if (year == selectedYear) FontWeight.Bold else FontWeight.Normal,
                                            color = DarkGreen
                                        )
                                    },
                                    onClick = {
                                        selectedYear = year
                                        showYearMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (filteredNotes.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = strings.diaryEmptyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = SecondaryText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.diaryEmptyHint,
                            fontSize = 13.sp,
                            color = SecondaryText,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(filteredNotes, key = { _, n -> n.id }) { index, note ->
                            val autoNumber = filteredNotes.size - index
                            val displayTitle = note.title.ifBlank { "${strings.diaryNoteFallback} $autoNumber" }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingNote = note
                                        showDialog = true
                                    },
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                                border = BorderStroke(1.dp, CardBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = displayTitle,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DarkGreen
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = note.text,
                                            fontSize = 14.sp,
                                            color = PrimaryText,
                                            lineHeight = 20.sp
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        CardDateMetaRow(
                                            dateText = formatEpochDayShort(note.dateEpochDay)
                                        )
                                    }
                                    CardMoreMenu(
                                        editLabel = strings.edit,
                                        deleteLabel = strings.delete,
                                        onEdit = {
                                            editingNote = note
                                            showDialog = true
                                        },
                                        onDelete = { noteToDelete = note }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        DiaryNoteDialog(
            initial = editingNote,
            onDismiss = { showDialog = false },
            onSave = { dateEpochDay, title, text ->
                onSaveNote(dateEpochDay, title, text, editingNote?.id)
                selectedYear = LocalDate.ofEpochDay(dateEpochDay).year
                showDialog = false
            }
        )
    }

    noteToDelete?.let { target ->
        ConfirmDeleteDialog(
            title = strings.diaryDeleteTitle,
            message = strings.diaryDeleteMsg,
            onDismiss = { noteToDelete = null },
            onConfirmDelete = {
                onDeleteNote(target.id)
                noteToDelete = null
            }
        )
    }
}

@Composable
private fun DiaryNoteDialog(
    initial: DiaryNote?,
    onDismiss: () -> Unit,
    onSave: (dateEpochDay: Long, title: String, text: String) -> Unit
) {
    val strings = S
    var dateEpochDay by remember {
        mutableLongStateOf(initial?.dateEpochDay ?: LocalDate.now().toEpochDay())
    }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var text by remember { mutableStateOf(initial?.text ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = SurfaceWhite,
        title = {
            Text(
                text = if (initial == null) strings.diaryAddBtn else strings.diaryEditTitle,
                fontWeight = FontWeight.Bold,
                color = DarkGreen
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DatePickerField(
                    label = strings.date,
                    epochDay = dateEpochDay,
                    onDateSelected = { dateEpochDay = it }
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.diaryNoteTitleLabel) },
                    placeholder = { Text(strings.diaryNoteTitleHint) },
                    singleLine = true,
                    colors = farmTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(strings.diaryTextLabel) },
                    placeholder = { Text(strings.diaryTextHint) },
                    minLines = 3,
                    maxLines = 8,
                    colors = farmTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel, color = SecondaryText)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(dateEpochDay, title.trim(), text.trim()) },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) {
                Text(strings.save, color = SurfaceWhite)
            }
        }
    )
}
