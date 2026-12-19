package com.moysad.app.ui.screens.field

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moysad.app.domain.model.Field
import com.moysad.app.domain.model.FieldSection
import com.moysad.app.ui.theme.CardBorder
import com.moysad.app.ui.theme.DarkGreen
import com.moysad.app.ui.theme.IrrigationBlue
import com.moysad.app.ui.theme.LightBackground
import com.moysad.app.ui.theme.LightGreen
import com.moysad.app.ui.theme.PrimaryGreen
import com.moysad.app.ui.theme.PrimaryText
import com.moysad.app.ui.theme.SecondaryText
import com.moysad.app.ui.theme.SurfaceWhite

@Composable
fun FieldDetailScreen(
    currentField: Field,
    allFields: List<Field>,
    onBack: () -> Unit,
    onSwitchField: (String) -> Unit,
    onOpenSection: (FieldSection) -> Unit
) {
    var switcherExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = LightBackground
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
                        contentDescription = "Назад к списку полей",
                        tint = DarkGreen
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { switcherExpanded = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = currentField.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = DarkGreen
                            )
                            Text(
                                text = "Нажмите, чтобы сменить поле",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SecondaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = "Список полей",
                            tint = PrimaryGreen
                        )
                    }

                    DropdownMenu(
                        expanded = switcherExpanded,
                        onDismissRequest = { switcherExpanded = false }
                    ) {
                        allFields.forEach { field ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = field.name,
                                        fontWeight = if (field.id == currentField.id) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        color = if (field.id == currentField.id) {
                                            DarkGreen
                                        } else {
                                            PrimaryText
                                        }
                                    )
                                },
                                onClick = {
                                    switcherExpanded = false
                                    onSwitchField(field.id)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(FieldSection.entries) { section ->
                    SectionCard(
                        section = section,
                        onClick = { onOpenSection(section) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    section: FieldSection,
    onClick: () -> Unit
) {
    val icon: ImageVector = when (section) {
        FieldSection.IRRIGATION -> Icons.Outlined.WaterDrop
        FieldSection.WORK -> Icons.Outlined.Build
        FieldSection.TREATMENT_FERTILIZER -> Icons.Outlined.Medication
        FieldSection.HARVEST -> Icons.Outlined.Inventory2
        FieldSection.REPORT -> Icons.Outlined.Assessment
        FieldSection.PLANNER -> Icons.Outlined.CalendarMonth
    }

    val iconTint: Color = if (section == FieldSection.IRRIGATION) {
        IrrigationBlue
    } else {
        PrimaryGreen
    }

    val iconBg: Color = if (section == FieldSection.IRRIGATION) {
        IrrigationBlue.copy(alpha = 0.12f)
    } else {
        LightGreen
    }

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
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium,
                color = PrimaryText,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Открыть раздел",
                tint = SecondaryText
            )
        }
    }
}
