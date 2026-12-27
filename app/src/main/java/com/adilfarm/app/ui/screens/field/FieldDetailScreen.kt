package com.adilfarm.app.ui.screens.field

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Grass
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adilfarm.app.R
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.domain.model.FieldSection
import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.LightGreen
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite

private data class CattleMenuEntry(
    val title: String,
    val icon: ImageVector,
    val sharedSection: FieldSection? = null
)

@Composable
fun FieldDetailScreen(
    currentField: Field,
    allFields: List<Field>,
    onBack: () -> Unit,
    onSwitchField: (String) -> Unit,
    onOpenSection: (FieldSection) -> Unit
) {
    var switcherExpanded by remember { mutableStateOf(false) }
    var pendingSectionTitle by remember { mutableStateOf<String?>(null) }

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
                        contentDescription = S.backToPlots,
                        tint = DarkGreen
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (currentField.isCattle) {
                        Text(
                            text = currentField.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = DarkGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    } else {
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
                                    text = S.tapToChangePlot,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SecondaryText
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = S.plotsList,
                                tint = PrimaryGreen
                            )
                        }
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

            val visibleSections = if (currentField.isCattle) {
                FieldSection.farmSections
            } else {
                FieldSection.orchardSections
            }
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visibleSections) { section ->
                    SectionCard(
                        section = section,
                        onClick = { onOpenSection(section) }
                    )
                }
            }
        }
    }

    pendingSectionTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { pendingSectionTitle = null },
            shape = RoundedCornerShape(20.dp),
            title = { Text(text = title, color = DarkGreen, fontWeight = FontWeight.Bold) },
            text = { Text(text = S.comingSoonHint, color = PrimaryText) },
            confirmButton = {
                TextButton(onClick = { pendingSectionTitle = null }) {
                    Text(text = S.close, color = DarkGreen, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun CattleSectionCard(
    entry: CattleMenuEntry,
    onClick: () -> Unit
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(LightGreen)
            ) {
                Icon(
                    imageVector = entry.icon,
                    contentDescription = entry.title,
                    tint = DarkGreen,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                color = PrimaryText,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = S.openSection,
                tint = SecondaryText
            )
        }
    }
}

@Composable
private fun SectionCard(
    section: FieldSection,
    onClick: () -> Unit
) {
    val iconRes = when (section) {
        FieldSection.IRRIGATION -> R.drawable.ic_section_irrigation
        FieldSection.WORK -> R.drawable.ic_section_work
        FieldSection.TREATMENT_FERTILIZER -> R.drawable.ic_section_treatment
        FieldSection.OTHER_EXPENSES -> R.drawable.ic_section_other_expense
        FieldSection.HARVEST -> R.drawable.ic_section_harvest
        FieldSection.FEED -> R.drawable.ic_section_feed
        FieldSection.VET -> R.drawable.ic_section_vet
        FieldSection.PRODUCTS -> R.drawable.ic_section_products
        FieldSection.REPORT -> R.drawable.ic_section_report
        FieldSection.PLANNER -> R.drawable.ic_section_planner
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
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = S.sectionTitle(section),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(14.dp))
            )

            Spacer(modifier = Modifier.width(14.dp))

            Text(
                text = S.sectionTitle(section),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium,
                color = PrimaryText,
                modifier = Modifier.weight(1f)
            )

            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = S.openSection,
                tint = SecondaryText
            )
        }
    }
}
