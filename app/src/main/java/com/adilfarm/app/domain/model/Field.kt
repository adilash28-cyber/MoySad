package com.adilfarm.app.domain.model

/**
 * Тип объекта хозяйства.
 * Новые направления (овцеводство, свиноводство, пчеловодство) добавляются сюда без ломки старых записей.
 */
enum class FarmType {
    ORCHARD,
    CATTLE
}

/**
 * Поле (участок сада) или ферма (скотоводство).
 * Для старых записей без farmType автоматически используется ORCHARD.
 */
data class Field(
    val id: String = "",
    val name: String = "",
    val areaHectares: Double? = null,
    val treeCount: Int? = null,
    val farmType: String = FarmType.ORCHARD.name,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    val resolvedFarmType: FarmType
        get() = runCatching { FarmType.valueOf(farmType) }.getOrDefault(FarmType.ORCHARD)

    val isCattle: Boolean
        get() = resolvedFarmType == FarmType.CATTLE

    companion object {
        const val MAX_FIELDS_LITE = 10
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
