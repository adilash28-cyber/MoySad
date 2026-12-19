package com.moysad.app.ui.screens.home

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
import com.moysad.app.ui.theme.PrimaryGreen
import com.moysad.app.ui.theme.SecondaryText

@Composable
fun CreateFieldDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, areaHectares: Double?, treeCount: Int?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var areaText by remember { mutableStateOf("") }
    var treeCountText by remember { mutableStateOf("") }
    var showNameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(text = "Новое поле")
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
                    label = { Text("Название поля *") },
                    isError = showNameError,
                    supportingText = if (showNameError) {
                        { Text("Введите название поля") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = areaText,
                    onValueChange = { input ->
                        areaText = input.replace(',', '.').filter { it.isDigit() || it == '.' }
                    },
                    label = { Text("Площадь, га (необязательно)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = treeCountText,
                    onValueChange = { input ->
                        treeCountText = input.filter { it.isDigit() }
                    },
                    label = { Text("Количество деревьев (необязательно)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                    val area = areaText.toDoubleOrNull()
                    val trees = treeCountText.toIntOrNull()
                    onCreate(name.trim(), area, trees)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryGreen)
            ) {
                Text("Создать")
            }
        }
    )
}
