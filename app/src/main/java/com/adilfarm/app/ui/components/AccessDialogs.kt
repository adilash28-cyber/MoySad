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
import com.adilfarm.app.ui.i18n.AppLanguage
import com.adilfarm.app.ui.i18n.LocalAppLanguage

/**
 * Единственное напоминание за 7 дней до окончания срока доступа (RU / HY).
 */
@Composable
fun SevenDayExpiryReminderDialog(
    expiryDateFormatted: String,
    onDismiss: () -> Unit,
    onRenewClick: () -> Unit
) {
    val isHy = LocalAppLanguage.current == AppLanguage.HY
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isHy) "Մուտքի ավարտին մնացել է 7 օր"
                else "До окончания доступа осталось 7 дней"
            )
        },
        text = {
            Text(
                if (isHy) {
                    "Մուտքը գործում է մինչև $expiryDateFormatted։ Ավտոմատ գանձում չի լինի․ " +
                        "կարող եք ձեռքով երկարաձգել մեկ տարով՝ ձեզ հարմար պահին։ Բոլոր գրառումներն " +
                        "ու հաշվետվությունները (Excel/PDF) կմնան հասանելի։"
                } else {
                    "Доступ активен до $expiryDateFormatted. Автоматического списания не будет: " +
                        "вы можете продлить его вручную на год в удобный момент. Все записи " +
                        "и отчёты (Excel/PDF) останутся доступны."
                }
            )
        },
        confirmButton = {
            Button(onClick = onRenewClick) {
                Text(if (isHy) "Երկարաձգել մեկ տարով" else "Продлить на год")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHy) "Հասկանալի է" else "Понятно")
            }
        }
    )
}

/**
 * Окно честной годовой оплаты (prepaid, без автопродления) RU / HY.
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
    val isHy = LocalAppLanguage.current == AppLanguage.HY
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isHy) "ADIL FARM — 1 տարի մուտք" else "ADIL FARM — 1 год доступа")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (localizedPrice != null) {
                        if (isHy) "Արժեքը․ $localizedPrice՝ 365 օրվա համար"
                        else "Стоимость: $localizedPrice за 365 дней"
                    } else {
                        if (isHy) "Գինը բեռնվում է Google Play-ից..."
                        else "Цена загружается из Google Play..."
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (isHy) {
                        "Դուք վճարում եք ADIL FARM-ի 1 տարվա լիարժեք մուտքի համար։ Վճարումը կատարվում է " +
                            "ուղղակիորեն Google-ի միջոցով․ ADIL FARM-ը չի ստանում և չի պահում ձեր քարտերի տվյալները " +
                            "կամ գաղտնաբառերը։ Մեկ տարի անց ավտոմատ գանձում չի լինի․ մուտքը մեղմորեն կանցնի " +
                            "դիտման ռեժիմի, իսկ բոլոր գրառումներն ու հաշվետվությունները (Excel/PDF) կմնան հասանելի։ " +
                            "Աջակցություն․ ADILFARM@proton.me"
                    } else {
                        "Вы оплачиваете 1 год полного доступа к ADIL FARM. Оплата проходит напрямую " +
                            "через Google — ADIL FARM не получает и не хранит данные ваших карт и пароли. " +
                            "Автоматического списания через год не будет: доступ мягко перейдёт в режим " +
                            "просмотра, а все ваши записи и отчёты (Excel/PDF) останутся доступны. " +
                            "Поддержка: ADILFARM@proton.me"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!canExtendNow && !extendAvailableDateText.isNullOrBlank()) {
                    Text(
                        text = if (isHy) {
                            "Կրկին երկարաձգել հնարավոր կլինի սկսած $extendAvailableDateText-ից։"
                        } else {
                            "Повторное продление будет доступно с $extendAvailableDateText."
                        },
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
                Text(if (isHy) "Վճարել Google-ի միջոցով" else "Оплатить через Google")
            }
        },
        dismissButton = {
            Column {
                TextButton(onClick = onRestoreClick) {
                    Text(if (isHy) "Ստուգել գնումը" else "Проверить покупку")
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isHy) "Փակել" else "Закрыть")
                }
            }
        }
    )
}

/**
 * Компактная плашка режима READ_ONLY (основные данные, Excel/PDF и удаление аккаунта доступны).
 */
@Composable
fun ReadOnlyBanner(
    onRenewClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHy = LocalAppLanguage.current == AppLanguage.HY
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
                text = if (isHy) "Միայն դիտման ռեժիմ" else "Режим только просмотра",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (isHy) {
                    "Մուտքի ժամկետն ավարտվել է։ Բոլոր գրառումները, հաշվետվությունները (Excel/PDF) " +
                        "և հաշվի ջնջումը հասանելի են։ Ավելացումն ու փոփոխումը ժամանակավորապես սահմանափակված են։"
                } else {
                    "Срок доступа истёк. Все записи, отчёты (Excel/PDF) " +
                        "и удаление аккаунта доступны. Добавление и изменение записей временно заблокированы."
                },
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = onRenewClick) {
                Text(if (isHy) "Երկարաձգել մեկ տարով" else "Продлить на год")
            }
        }
    }
}

/**
 * Постоянная плашка при повреждении локальных файлов данных (A-01).
 */
@Composable
fun LocalStorageCorruptedBanner(
    modifier: Modifier = Modifier
) {
    val isHy = LocalAppLanguage.current == AppLanguage.HY
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isHy) "Տեղական տվյալների ֆայլը վնասված է" else "Локальный файл данных повреждён",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = if (isHy) {
                    "Ֆայլերը պահպանված են առանց վերագրելու։ Գրանցումն ու սինխրոնացումը ժամանակավորապես արգելափակված են, " +
                        "որպեսզի տվյալները չկորչեն։ Կապվեք աջակցության հետ․ ADILFARM@proton.me"
                } else {
                    "Файлы сохранены без перезаписи. Редактирование и синхронизация временно заблокированы, " +
                        "чтобы не потерять данные. Поддержка: ADILFARM@proton.me"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
