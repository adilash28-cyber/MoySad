package com.adilfarm.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adilfarm.app.R
import com.adilfarm.app.domain.model.FarmType
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.ui.components.ThousandsSeparatorVisualTransformation
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.parseDecimalInput
import com.adilfarm.app.ui.components.toEditableNumberString
import com.adilfarm.app.ui.i18n.S
import com.adilfarm.app.ui.theme.CardBorder
import com.adilfarm.app.ui.theme.DarkGreen
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.PrimaryText
import com.adilfarm.app.ui.theme.SecondaryText
import com.adilfarm.app.ui.theme.SurfaceWhite

@Composable
fun FarmTypeChooserDialog(
    onDismiss: () -> Unit,
    onSelectType: (FarmType) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = S.chooseDirectionTitle,
                color = DarkGreen,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FarmTypeOptionCard(
                    iconRes = R.drawable.ic_plot,
                    title = S.farmTypePlot,
                    onClick = { onSelectType(FarmType.ORCHARD) }
                )
                FarmTypeOptionCard(
                    iconRes = R.drawable.ic_farm,
                    title = S.farmTypeFarm,
                    onClick = { onSelectType(FarmType.CATTLE) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = S.cancel, color = SecondaryText)
            }
        }
    )
}

@Composable
private fun FarmTypeOptionCard(
    iconRes: Int,
    title: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = SurfaceWhite,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = iconRes),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryText,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = SecondaryText
            )
        }
    }
}

@Composable
fun CreateFieldDialog(
    initial: Field? = null,
    farmType: FarmType = initial?.resolvedFarmType ?: FarmType.ORCHARD,
    defaultName: String = "",
    onDismiss: () -> Unit,
    onSave: (name: String, areaHectares: Double?, treeCount: Int?) -> Unit
) {
    val isFarm = farmType == FarmType.CATTLE
    var name by remember { mutableStateOf(initial?.name ?: defaultName) }
    var areaText by remember { mutableStateOf(toEditableNumberString(initial?.areaHectares)) }
    var countText by remember { mutableStateOf(initial?.treeCount?.toString() ?: "") }
    var showNameError by remember { mutableStateOf(false) }
    var showAreaError by remember { mutableStateOf(false) }
    var showCountError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = when {
                    initial != null -> S.editPlot
                    isFarm -> S.newFarmTitle
                    else -> S.newPlot
                }
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (it.isNotBlank()) showNameError = false
                    },
                    label = { Text(if (isFarm) S.farmNameRequired else S.plotNameRequired) },
                    isError = showNameError,
                    supportingText = if (showNameError) {
                        { Text(S.enterPlotName) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )

                if (!isFarm) {
                    OutlinedTextField(
                        value = areaText,
                        onValueChange = { input ->
                            areaText = input.filter { it.isDigit() || it == '.' || it == ',' || it == ' ' }
                            showAreaError = false
                        },
                        label = { Text(S.areaHaOptional) },
                        isError = showAreaError,
                        supportingText = if (showAreaError) {
                            { Text(S.errInvalidNumber) }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        visualTransformation = ThousandsSeparatorVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = farmTextFieldColors()
                    )
                }

                OutlinedTextField(
                    value = countText,
                    onValueChange = { input ->
                        countText = input.filter { it.isDigit() }
                        showCountError = false
                    },
                    label = { Text(S.noteOrCountOptional) },
                    isError = showCountError,
                    supportingText = if (showCountError) {
                        { Text(S.errInvalidNumber) }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = S.cancel, color = SecondaryText)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        showNameError = true
                        return@Button
                    }
                    val area = if (isFarm || areaText.isBlank()) {
                        null
                    } else {
                        parseDecimalInput(areaText) ?: run {
                            showAreaError = true
                            return@Button
                        }
                    }
                    val count = if (countText.isBlank()) {
                        null
                    } else {
                        countText.toIntOrNull() ?: run {
                            showCountError = true
                            return@Button
                        }
                    }
                    onSave(name.trim(), area, count)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) {
                Text(if (initial == null) S.create else S.save)
            }
        }
    )
}
