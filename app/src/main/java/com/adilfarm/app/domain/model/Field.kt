package com.adilfarm.app.domain.model

/**
 * Поле (участок сада).
 * Площадь и количество деревьев необязательны.
 */
data class Field(
    val id: String = "",
    val name: String = "",
    val areaHectares: Double? = null,
    val treeCount: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    companion object {
        const val MAX_FIELDS_LITE = 10
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
