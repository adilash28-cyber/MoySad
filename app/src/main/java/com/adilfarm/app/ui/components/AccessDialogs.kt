package com.adilfarm.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Единственное напоминание за 7 дней до окончания срока доступа.
 */
@Composable
fun SevenDayExpiryReminderDialog(
    expiryDateFormatted: String,
    onDismiss: () -> Unit,
    onRenewClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("До окончания доступа осталось 7 дней") },
        text = {
            Text(
                "Доступ активен до $expiryDateFormatted. Автоматического списания не будет: " +
                    "вы можете продлить его вручную на год в удобный момент. Все записи, отчёты " +
                    "и резервные копии останутся доступны."
            )
        },
        confirmButton = {
            Button(onClick = onRenewClick) {
                Text("Продлить на год")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Понятно")
            }
        }
    )
}

/**
 * Окно честной годовой оплаты (prepaid, без автопродления) с текстом доверия из v1.5 APPROVED.
 */
@Composable
fun AnnualPurchaseDialog(
    localizedPrice: String?,
    canExtendNow: Boolean,
    extendAvailableDateText: String?,
    onConfirmPurchase: () -> Unit,
    onRestoreClick: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ADIL FARM — 1 год доступа") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (localizedPrice != null) {
                        "Стоимость: $localizedPrice за 365 дней"
                    } else {
                        "Цена загружается из Google Play..."
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Вы оплачиваете 1 год полного доступа к ADIL FARM. Оплата проходит напрямую " +
                        "через Google — ADIL FARM не получает и не хранит данные ваших карт и пароли. " +
                        "Автоматического списания через год не будет: доступ мягко перейдёт в режим " +
                        "просмотра, а все ваши записи, отчёты и резервные копии останутся доступны. " +
                        "Поддержка: ADILFARM@proton.me",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!canExtendNow && !extendAvailableDateText.isNullOrBlank()) {
                    Text(
                        "Повторное продление будет доступно с $extendAvailableDateText.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmPurchase,
                enabled = canExtendNow && localizedPrice != null
            ) {
                Text("Оплатить через Google")
            }
        },
        dismissButton = {
            Column {
                TextButton(onClick = onRestoreClick) {
                    Text("Проверить покупку")
                }
                TextButton(onClick = onDismiss) {
                    Text("Закрыть")
                }
            }
        }
    )
}

/**
 * Компактная плашка режима READ_ONLY (основные данные, Excel/PDF, резервная копия доступны).
 */
@Composable
fun ReadOnlyBanner(
    onRenewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Режим только просмотра",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Срок доступа истёк. Все записи, отчёты (Excel/PDF), резервная копия " +
                    "и удаление аккаунта доступны. Добавление и изменение записей временно заблокированы.",
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = onRenewClick) {
                Text("Продлить на год")
            }
        }
    }
}
