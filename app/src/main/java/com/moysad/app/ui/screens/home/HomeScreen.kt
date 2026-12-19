package com.moysad.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moysad.app.domain.model.Field
import com.moysad.app.ui.components.ConfirmDeleteDialog
import com.moysad.app.ui.components.formatInt
import com.moysad.app.ui.components.formatNumber
import com.moysad.app.ui.theme.CardBorder
import com.moysad.app.ui.theme.DangerRed
import com.moysad.app.ui.theme.DarkGreen
import com.moysad.app.ui.theme.LightBackground
import com.moysad.app.ui.theme.LightGreen
import com.moysad.app.ui.theme.PrimaryGreen
import com.moysad.app.ui.theme.PrimaryText
import com.moysad.app.ui.theme.SecondaryText
import com.moysad.app.ui.theme.SurfaceWhite
import com.moysad.app.ui.viewmodel.GardenUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: GardenUiState,
    onCreateField: (name: String, areaHectares: Double?, treeCount: Int?) -> Unit,
    onUpdateField: (fieldId: String, name: String, areaHectares: Double?, treeCount: Int?) -> Unit,
    onDeleteField: (String) -> Unit,
    onOpenField: (String) -> Unit,
    onClearError: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var fieldToEdit by remember { mutableStateOf<Field?>(null) }
    var fieldToDelete by remember { mutableStateOf<Field?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val formattedDate = remember {
        val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru", "RU"))
        LocalDate.now().format(formatter)
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            onClearError()
        }
    }

    Scaffold(
        containerColor = LightBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "ADIL FARM",
                style = MaterialTheme.typography.headlineLarge,
                color = DarkGreen
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryText
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = { showCreateDialog = true },
                enabled = uiState.canCreateMoreFields,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.canCreateMoreFields) {
                        "Создать поле"
                    } else {
                        "Достигнут лимит (10 полей)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (uiState.fields.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(LightGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Park,
                                contentDescription = null,
                                tint = PrimaryGreen,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Полей пока нет",
                            style = MaterialTheme.typography.titleMedium,
                            color = PrimaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Нажмите «+ Создать поле», чтобы начать учёт",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.fields, key = { it.id }) { field ->
                        FieldCard(
                            field = field,
                            onClick = { onOpenField(field.id) },
                            onEditClick = { fieldToEdit = field },
                            onDeleteClick = { fieldToDelete = field }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateFieldDialog(
            onDismiss = { showCreateDialog = false },
            onSave = { name, area, trees ->
                onCreateField(name, area, trees)
                showCreateDialog = false
            }
        )
    }

    fieldToEdit?.let { field ->
        CreateFieldDialog(
            initial = field,
            onDismiss = { fieldToEdit = null },
            onSave = { name, area, trees ->
                onUpdateField(field.id, name, area, trees)
                fieldToEdit = null
            }
        )
    }

    fieldToDelete?.let { field ->
        ConfirmDeleteDialog(
            title = "Удалить поле?",
            message = "Поле «${field.name}» и все его записи будут удалены.",
            onDismiss = { fieldToDelete = null },
            onConfirmDelete = {
                onDeleteField(field.id)
                fieldToDelete = null
            }
        )
    }
}

@Composable
private fun FieldCard(
    field: Field,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LightGreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Park,
                    contentDescription = null,
                    tint = DarkGreen,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = field.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryText
                )

                val details = buildList {
                    field.areaHectares?.let { add("${formatNumber(it)} га") }
                    field.treeCount?.let { add("${formatInt(it)} дер.") }
                }.joinToString(" • ")

                if (details.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryText
                    )
                }
            }

            IconButton(onClick = onEditClick) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Редактировать поле",
                    tint = PrimaryGreen
                )
            }

            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Удалить поле",
                    tint = DangerRed.copy(alpha = 0.8f)
                )
            }

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Открыть поле",
                tint = SecondaryText
            )
        }
    }
}
