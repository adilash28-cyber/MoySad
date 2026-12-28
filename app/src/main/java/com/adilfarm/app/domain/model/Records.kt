package com.adilfarm.app.domain.model

/**
 * Модели записей разделов с версионированием схемы (schemaVersion) для безопасных миграций.
 */

object SectionLimits {
    const val MAX_RECORDS_PER_FIELD_LITE = 50
    const val CURRENT_SCHEMA_VERSION = 1
}

/**
 * 5.1. Полив — только дата и продолжительность в часах и минутах.
 */
data class IrrigationRecord(
    val id: String = "",
    val fieldId: String = "",
    val dateEpochDay: Long = 0L,
    val durationHours: Int = 0,
    val durationMinutes: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION
)

/**
 * 5.2. Работы — стоимость указывается за всю работу целиком.
 */
data class WorkRecord(
    val id: String = "",
    val fieldId: String = "",
    val workType: String = "",
    val dateEpochDay: Long = 0L,
    val totalCost: Double = 0.0,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION
)

enum class TreatmentFertilizerType(val title: String) {
    TREATMENT("Защита"),
    FERTILIZER("Удобрение")
}

enum class MeasurementUnit(val shortLabel: String) {
    LITERS("л"),
    KILOGRAMS("кг")
}

/**
 * 5.3. Лечение / Удобрение — один общий раздел с выбором типа.
 */
data class TreatmentMixItem(
    val productName: String = "",
    val quantity: Double = 0.0,
    val unit: String = MeasurementUnit.LITERS.name,
    val cost: Double = 0.0
)

data class TreatmentFertilizerRecord(
    val id: String = "",
    val fieldId: String = "",
    val type: String = TreatmentFertilizerType.TREATMENT.name,
    val dateEpochDay: Long = 0L,
    val productName: String = "",
    val quantity: Double = 0.0,
    val unit: String = MeasurementUnit.LITERS.name,
    val cost: Double = 0.0,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION,
    val items: List<TreatmentMixItem> = emptyList()
)

fun TreatmentFertilizerRecord.effectiveItems(): List<TreatmentMixItem> =
    if (items.isNotEmpty()) {
        items
    } else {
        listOf(
            TreatmentMixItem(
                productName = productName,
                quantity = quantity,
                unit = unit,
                cost = cost
            )
        )
    }

/**
 * Прочие расходы (инструменты, перчатки, мелкие покупки для хозяйства).
 */
data class OtherExpenseRecord(
    val id: String = "",
    val fieldId: String = "",
    val title: String = "",
    val dateEpochDay: Long = 0L,
    val cost: Double = 0.0,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION
)

/**
 * 5.4. Урожай (учёт продаж).
 * Общая сумма = quantityKg * pricePerKg.
 */
data class HarvestSaleItem(
    val productName: String = "",
    val quantityKg: Double = 0.0,
    val pricePerKg: Double = 0.0
) {
    val totalAmount: Double
        get() = quantityKg * pricePerKg
}

data class HarvestSaleRecord(
    val id: String = "",
    val fieldId: String = "",
    val productName: String = "",
    val saleDateEpochDay: Long = 0L,
    val quantityKg: Double = 0.0,
    val pricePerKg: Double = 0.0,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION,
    val items: List<HarvestSaleItem> = emptyList()
) {
    val totalAmount: Double
        get() = if (items.isNotEmpty()) {
            items.sumOf { it.quantityKg * it.pricePerKg }
        } else {
            quantityKg * pricePerKg
        }
}

fun HarvestSaleRecord.effectiveItems(): List<HarvestSaleItem> =
    if (items.isNotEmpty()) {
        items
    } else {
        listOf(
            HarvestSaleItem(
                productName = productName,
                quantityKg = quantityKg,
                pricePerKg = pricePerKg
            )
        )
    }

/**
 * 5.5. Сводка отчёта (рассчитывается автоматически).
 * Полив и планировщик в финансовые расходы не включаются.
 */
data class ReportSummary(
    val year: Int,
    val fieldId: String? = null, // null = общий отчёт по всему хозяйству
    val harvestIncome: Double = 0.0,
    val workExpenses: Double = 0.0,
    val treatmentFertilizerExpenses: Double = 0.0,
    val otherExpenses: Double = 0.0,
    val productsIncome: Double = 0.0,
    val feedExpenses: Double = 0.0,
    val vetExpenses: Double = 0.0
) {
    val totalIncome: Double
        get() = harvestIncome + productsIncome

    val totalExpenses: Double
        get() = workExpenses + treatmentFertilizerExpenses + otherExpenses + feedExpenses + vetExpenses

    val netResult: Double
        get() = totalIncome - totalExpenses
}

/**
 * 5.6. Планировщик.
 * TODO: Уточнить у владельца проекта перед финализацией:
 * - точный срок предварительного напоминания;
 * - варианты повторения;
 * - необходимость привязки задачи к конкретному полю.
 */
data class PlannerTask(
    val id: String = "",
    val title: String = "",
    val dueDateEpochDay: Long = 0L,
    val reminderMinutesBefore: Long? = null,
    val note: String = "",
    val isCompleted: Boolean = false,
    val recurrenceRule: String? = null,
    val fieldId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION
)

/**
 * Личный дневник наблюдений (доступен только после входа через Google; скрыт в 7-дневном демо).
 * Без разбивки по месяцам, без денежных полей и без напоминаний.
 */
data class DiaryNote(
    val id: String = "",
    val title: String = "",
    val dateEpochDay: Long = 0L,
    val text: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION
)
