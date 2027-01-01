package com.adilfarm.app.ui.screens.home

import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.i18n.LocalSetAppLanguage
import com.adilfarm.app.ui.i18n.AppLanguage
import com.adilfarm.app.ui.i18n.LocalAppLanguage
import com.adilfarm.app.ui.components.formatLocalDate
import com.adilfarm.app.ui.i18n.LanguageToggleRow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.Email
import android.widget.Toast
import android.net.Uri
import android.content.Intent
import android.content.Context
import android.content.ActivityNotFoundException
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.adilfarm.app.R
import com.adilfarm.app.domain.model.FarmType
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.ui.components.ConfirmDeleteDialog
import com.adilfarm.app.ui.components.formatInt
import com.adilfarm.app.ui.components.formatNumber
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DangerRed
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.LightGreen
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite
import com.adilfarm.app.ui.components.LocalStorageCorruptedBanner
import com.adilfarm.app.ui.components.ReadOnlyBanner
import com.adilfarm.app.ui.viewmodel.GardenUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: GardenUiState,
    onCreateField: (name: String, areaHectares: Double?, treeCount: Int?, farmType: FarmType) -> Unit,
    onUpdateField: (fieldId: String, name: String, areaHectares: Double?, treeCount: Int?) -> Unit,
    onDeleteField: (String) -> Unit,
    onOpenField: (String) -> Unit,
    onOpenGlobalReport: () -> Unit,
    onOpenGlobalPlanner: () -> Unit,
    onOpenDiary: () -> Unit,
    onOpenLogin: () -> Unit,
    onSignOut: () -> Unit,
    onSyncNow: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    onDeleteAccount: () -> Unit,
    onClearError: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedNewFarmType by remember { mutableStateOf<FarmType?>(null) }
    var fieldToEdit by remember { mutableStateOf<Field?>(null) }
    var fieldToDelete by remember { mutableStateOf<Field?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val strings = S
    val currentLang = LocalAppLanguage.current
    val setLanguage = LocalSetAppLanguage.current
    var confirmDeleteAccount by remember { mutableStateOf(false) }
    var activeFieldId by remember { mutableStateOf<String?>(null) }
    var selectedFilter by remember { mutableStateOf(0) } // 0 = Все, 1 = Участки, 2 = Фермы
    val snackbarHostState = remember { SnackbarHostState() }

    val formattedDate = remember(currentLang) {
        formatLocalDate(LocalDate.now(), currentLang)
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            onClearError()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.bg_home_farm),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (uiState.canCreateMoreFields) {
                FloatingActionButton(
                    onClick = {
                        activeFieldId = null
                        selectedNewFarmType = null
                        showCreateDialog = true
                    },
                    shape = CircleShape,
                    containerColor = PrimaryGreen,
                    contentColor = SurfaceWhite,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = strings.createPlot,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { activeFieldId = null }
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // Фирменная шапка в рамке почти до краёв экрана (небольшой аккуратный отступ 8.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        width = 1.2.dp,
                        color = DarkGreen.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(14.dp)
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceWhite)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Круглая кнопка языка (флаг) слева — 1 нажатие переключает RU ↔ ՀԱՅ
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SurfaceWhite)
                            .border(
                                width = 1.dp,
                                color = CardBorder,
                                shape = CircleShape
                            )
                            .clickable {
                                activeFieldId = null
                                val next = if (currentLang == AppLanguage.HY) AppLanguage.RU else AppLanguage.HY
                                setLanguage(next)
                            }
                    ) {
                        Text(
                            text = currentLang.flag,
                            fontSize = 20.sp
                        )
                    }

                    Text(
                        text = "Agro Manager",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp,
                        color = DarkGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 48.dp)
                    )

                    // Круглая кнопка «Аккаунт» справа (симметрично кнопке языка)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SurfaceWhite)
                            .border(
                                width = 1.dp,
                                color = CardBorder,
                                shape = CircleShape
                            )
                            .clickable {
                                activeFieldId = null
                                showAccountDialog = true
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = strings.accountTitle,
                            tint = DarkGreen,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkGreen)
                        .padding(horizontal = 20.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "BY ADIL FARM",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 2.0.sp,
                        color = SurfaceWhite
                    )
                }
            }

            if (uiState.isLocalStorageCorrupted) {
                LocalStorageCorruptedBanner(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            } else if (uiState.isReadOnly) {
                ReadOnlyBanner(
                    onRenewClick = onOpenSubscription,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp)
            ) {
            Spacer(modifier = Modifier.height(14.dp))

            if (uiState.isSignedIn && !uiState.isGuestMode) {
                // Авторизованный режим: «Дневник» | «Планы», ниже широкая «Отчёт»
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(SurfaceWhite)
                            .border(width = 1.dp, color = CardBorder, shape = RoundedCornerShape(50))
                            .clickable {
                                activeFieldId = null
                                onOpenDiary()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_section_diary),
                            contentDescription = strings.diaryTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.diaryTitle,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(SurfaceWhite)
                            .border(width = 1.dp, color = CardBorder, shape = RoundedCornerShape(50))
                            .clickable {
                                activeFieldId = null
                                onOpenGlobalPlanner()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_section_planner),
                            contentDescription = strings.globalPlanner,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.secPlanner,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(SurfaceWhite)
                        .border(width = 1.dp, color = CardBorder, shape = RoundedCornerShape(50))
                        .clickable {
                            activeFieldId = null
                            onOpenGlobalReport()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_section_report),
                        contentDescription = strings.globalReport,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.secReport,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                // 7-дневное демо: оставляем всё точно как было в v68.1 («Отчёт» | «Планы» в один ряд)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(SurfaceWhite)
                            .border(width = 1.dp, color = CardBorder, shape = RoundedCornerShape(50))
                            .clickable {
                                activeFieldId = null
                                onOpenGlobalReport()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_section_report),
                            contentDescription = strings.globalReport,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.secReport,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(SurfaceWhite)
                            .border(width = 1.dp, color = CardBorder, shape = RoundedCornerShape(50))
                            .clickable {
                                activeFieldId = null
                                onOpenGlobalPlanner()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_section_planner),
                            contentDescription = strings.globalPlanner,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.secPlanner,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val hasPlots = uiState.fields.any { !it.isCattle }
            val hasFarms = uiState.fields.any { it.isCattle }
            val showFilterBar = hasPlots && hasFarms
            if (!showFilterBar && selectedFilter != 0) {
                selectedFilter = 0
            }
            val displayedFields = when (selectedFilter) {
                1 -> uiState.fields.filter { !it.isCattle }
                2 -> uiState.fields.filter { it.isCattle }
                else -> uiState.fields
            }

            if (showFilterBar) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val filterOptions = listOf(
                        0 to strings.all,
                        1 to strings.filterPlots,
                        2 to strings.filterFarms
                    )
                    filterOptions.forEach { (idx, label) ->
                        val isSelected = selectedFilter == idx
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSelected) DarkGreen else SurfaceWhite)
                                .border(1.dp, if (isSelected) DarkGreen else CardBorder, RoundedCornerShape(50))
                                .clickable {
                                    activeFieldId = null
                                    selectedFilter = idx
                                }
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) SurfaceWhite else DarkGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            } else {
                Spacer(modifier = Modifier.height(20.dp))
            }

            if (uiState.fields.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_plot),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(20.dp))
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = strings.noPlotsYet,
                            style = MaterialTheme.typography.titleMedium,
                            color = PrimaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = strings.tapPlusToCreatePlot,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryText
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(displayedFields, key = { it.id }) { field ->
                        val isActionMode = activeFieldId == field.id
                        FieldGridCard(
                            field = field,
                            showActions = isActionMode,
                            onClick = {
                                if (activeFieldId != null) {
                                    activeFieldId = null
                                } else {
                                    onOpenField(field.id)
                                }
                            },
                            onLongClick = {
                                activeFieldId = if (isActionMode) null else field.id
                            },
                            onEditClick = {
                                activeFieldId = null
                                fieldToEdit = field
                            },
                            onDeleteClick = {
                                activeFieldId = null
                                fieldToDelete = field
                            }
                        )
                    }
                }
            }
            }
        }
    }
    }

    if (showCreateDialog) {
        val chosenType = selectedNewFarmType
        if (chosenType == null) {
            FarmTypeChooserDialog(
                onDismiss = { showCreateDialog = false },
                onSelectType = { type -> selectedNewFarmType = type }
            )
        } else {
            val existingNames = uiState.fields.map { it.name.trim().lowercase() }.toSet()
            val prefix = if (chosenType == FarmType.CATTLE) strings.farmTypeFarm else strings.farmTypePlot
            var nextNumber = 1
            while (existingNames.contains("${prefix.lowercase()} $nextNumber")) {
                nextNumber++
            }
            CreateFieldDialog(
                farmType = chosenType,
                defaultName = "$prefix $nextNumber",
                onDismiss = {
                    showCreateDialog = false
                    selectedNewFarmType = null
                },
                onSave = { name, area, trees ->
                    onCreateField(name, area, trees, chosenType)
                    showCreateDialog = false
                    selectedNewFarmType = null
                }
            )
        }
    }

    fieldToEdit?.let { field ->
        CreateFieldDialog(
            initial = field,
            farmType = field.resolvedFarmType,
            onDismiss = { fieldToEdit = null },
            onSave = { name, area, trees ->
                onUpdateField(field.id, name, area, trees)
                fieldToEdit = null
            }
        )
    }

    fieldToDelete?.let { field ->
        ConfirmDeleteDialog(
            title = strings.deletePlotTitle,
            message = String.format(strings.deletePlotMsgFormat, field.name),
            onDismiss = { fieldToDelete = null },
            onConfirmDelete = {
                onDeleteField(field.id)
                fieldToDelete = null
            }
        )
    }
    if (showAccountDialog) {
        if (uiState.isGuestMode && !uiState.isSignedIn) {
            AlertDialog(
                onDismissRequest = { showAccountDialog = false },
                shape = RoundedCornerShape(20.dp),
                title = { Text(strings.trialModeTitle) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = strings.daysLeftLabel,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryText
                            )
                            Text(
                                text = "${uiState.trialDaysLeft}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = DangerRed
                            )
                        }
                        Text(
                            text = strings.trialInfoDialog,
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = CardBorder)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { openDeveloperEmail(context, strings.contactDeveloper, strings.developerEmailToast) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PrimaryGreen.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PrimaryGreen.copy(alpha = 0.08f),
                                contentColor = DarkGreen
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Email,
                                contentDescription = null,
                                tint = DarkGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.contactDeveloper, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { showAccountDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CardBorder)
                    ) {
                        Text(strings.close, color = SecondaryText, maxLines = 1)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showAccountDialog = false
                            onOpenLogin()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkGreen)
                    ) {
                        Text(strings.signInWithGoogle, color = SurfaceWhite, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { showAccountDialog = false },
                shape = RoundedCornerShape(20.dp),
                title = { Text(strings.accountTitle) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = uiState.userEmail ?: strings.googleAccountFallback,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryText
                        )
                        Text(
                            text = if (uiState.isCloudConnected) strings.cloudConnected else strings.cloudWaiting,
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText
                        )
                        OutlinedButton(
                            onClick = onSyncNow,
                            enabled = !uiState.isSyncing && !uiState.isLoading,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PrimaryGreen.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PrimaryGreen.copy(alpha = 0.06f),
                                contentColor = DarkGreen
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (uiState.isSyncing || uiState.isLoading) strings.syncingData else strings.syncDataNow,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                showAccountDialog = false
                                onOpenSubscription()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkGreen.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (currentLang == AppLanguage.HY) "Բաժանորդագրություն և մուտք" else "Подписка и доступ",
                                fontWeight = FontWeight.SemiBold,
                                color = DarkGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        TextButton(
                            onClick = {
                                showAccountDialog = false
                                confirmDeleteAccount = true
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp)
                        ) {
                            Text(strings.deleteAccountAndData, color = DangerRed, fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = CardBorder)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { openDeveloperEmail(context, strings.contactDeveloper, strings.developerEmailToast) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PrimaryGreen.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PrimaryGreen.copy(alpha = 0.08f),
                                contentColor = DarkGreen
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Email,
                                contentDescription = null,
                                tint = DarkGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.contactDeveloper, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    showAccountDialog = false
                                    onSignOut()
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DarkGreen.copy(alpha = 0.55f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1.1f)
                            ) {
                                Text(
                                    text = strings.signOutAccount,
                                    color = DarkGreen,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = { showAccountDialog = false },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = DarkGreen),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.weight(0.75f)
                            ) {
                                Text(
                                    text = strings.close,
                                    color = SurfaceWhite,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                },
                confirmButton = {}
            )
        }
    }

    if (confirmDeleteAccount) {
        ConfirmDeleteDialog(
            title = strings.deleteAccountTitle,
            message = strings.deleteAccountMsg,
            onDismiss = { confirmDeleteAccount = false },
            onConfirmDelete = {
                confirmDeleteAccount = false
                onDeleteAccount()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FieldGridCard(
    field: Field,
    showActions: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.95f)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            ),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
        border = BorderStroke(
            width = if (showActions) 2.dp else 1.dp,
            color = if (showActions) PrimaryGreen else CardBorder
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (showActions) 3.dp else 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Картинка сада до самой белой полоски + подпись (до 2 строк для длинных названий)
            Column(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = if (field.isCattle) R.drawable.ic_farm else R.drawable.ic_plot),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(SurfaceWhite)
                        .padding(2.dp)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceWhite)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = field.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryText,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val details = buildList {
                        field.areaHectares?.let { add("${formatNumber(it)} ${S.unitHa}") }
                        field.treeCount?.let { add("${formatInt(it)} ${S.unitTrees}") }
                    }.joinToString(" • ")

                    if (details.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = details,
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (showActions) {
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SurfaceWhite.copy(alpha = 0.92f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = S.delete,
                        tint = DangerRed,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SurfaceWhite.copy(alpha = 0.92f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = S.editPlot,
                        tint = PrimaryGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun openDeveloperEmail(context: Context, chooserTitle: String, fallbackToast: String) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:ADILFARM@proton.me")
        putExtra(Intent.EXTRA_SUBJECT, "ADIL FARM — $chooserTitle")
    }
    try {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, fallbackToast, Toast.LENGTH_LONG).show()
    }
}
