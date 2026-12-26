package com.adilfarm.app.domain.model

/**
 * Упрощённые универсальные модели данных модуля «Ферма»
 * (животноводство и пчеловодство: коровы, овцы, свиньи, птица, пчёлы).
 */

enum class FeedUnit(val routeKey: String) {
    KG("kg"),
    BALE("bale"),
    BAG("bag");

    companion object {
        fun fromNameOrDefault(raw: String?): FeedUnit =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: KG
    }
}

data class FeedItem(
    val feedName: String = "",
    val quantity: Double = 0.0,
    val unit: String = FeedUnit.KG.name,
    val pricePerUnit: Double = 0.0
) {
    val totalAmount: Double
        get() = quantity * pricePerUnit
}

data class FeedRecord(
    val id: String = "",
    val fieldId: String = "",
    val dateEpochDay: Long = 0L,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION,
    val items: List<FeedItem> = emptyList()
) {
    val totalAmount: Double
        get() = items.sumOf { it.totalAmount }
}

data class VetItem(
    val productName: String = "",
    val cost: Double = 0.0
)

data class VetRecord(
    val id: String = "",
    val fieldId: String = "",
    val dateEpochDay: Long = 0L,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION,
    val items: List<VetItem> = emptyList()
) {
    val totalAmount: Double
        get() = items.sumOf { it.cost }
}

enum class ProductUnit(val routeKey: String) {
    KG("kg"),
    L("l"),
    PCS("pcs"),
    FRAME("frame");

    companion object {
        fun fromNameOrDefault(raw: String?): ProductUnit =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: KG
    }
}

data class ProductItem(
    val productName: String = "",
    val quantity: Double = 0.0,
    val unit: String = ProductUnit.KG.name,
    val pricePerUnit: Double = 0.0
) {
    val totalAmount: Double
        get() = quantity * pricePerUnit
}

data class ProductRecord(
    val id: String = "",
    val fieldId: String = "",
    val dateEpochDay: Long = 0L,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = SectionLimits.CURRENT_SCHEMA_VERSION,
    val items: List<ProductItem> = emptyList()
) {
    val totalAmount: Double
        get() = items.sumOf { it.totalAmount }
}
