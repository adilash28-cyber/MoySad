package com.adilfarm.app.ui.screens.home

import com.adilfarm.app.ui.components.ThousandsSeparatorVisualTransformation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.ui.components.farmTextFieldColors
import com.adilfarm.app.ui.components.parseDecimalInput
import com.adilfarm.app.ui.components.toEditableNumberString
import com.adilfarm.app.ui.theme.PrimaryGreen
import com.adilfarm.app.ui.theme.SecondaryText

@Composable
fun CreateFieldDialog(
    initial: Field? = null,
    defaultName: String = "",
    onDismiss: () -> Unit,
    onSave: (name: String, areaHectares: Double?, treeCount: Int?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: defaultName) }
    var areaText by remember { mutableStateOf(toEditableNumberString(initial?.areaHectares)) }
    var treeCountText by remember { mutableStateOf(initial?.treeCount?.toString() ?: "") }
    var showNameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(text = if (initial == null) "Новый участок" else "Редактировать участок")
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
                    label = { Text("Название участка *") },
                    isError = showNameError,
                    supportingText = if (showNameError) {
                        { Text("Введите название участка") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )

                OutlinedTextField(
                    value = areaText,
                    onValueChange = { input ->
                        areaText = input.filter { it.isDigit() || it == '.' || it == ',' || it == ' ' }
                    },
                    label = { Text("Площадь, га (необязательно)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = farmTextFieldColors()
                )

                OutlinedTextField(
                    value = treeCountText,
                    onValueChange = { input ->
                        treeCountText = input.filter { it.isDigit() }
                    },
                    label = { Text("Количество деревьев (необязательно)") },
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
                Text(text = "Отмена", color = SecondaryText)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        showNameError = true
                        return@Button
                    }
                    val area = parseDecimalInput(areaText)
                    val trees = treeCountText.toIntOrNull()
                    onSave(name.trim(), area, trees)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) {
                Text(if (initial == null) "Создать" else "Сохранить")
            }
        }
    )
}
