package com.adilfarm.app.domain.model

/**
 * Разделы меню участка («Участок») и фермы («Ферма»).
 * Порядок строго соответствует утверждённому списку.
 */
enum class FieldSection(
    val title: String,
    val routeKey: String
) {
    IRRIGATION("Полив", "irrigation"),
    WORK("Работы", "work"),
    TREATMENT_FERTILIZER("Защита и удобрения", "treatment_fertilizer"),
    OTHER_EXPENSES("Прочие расходы", "other_expenses"),
    HARVEST("Урожай", "harvest"),
    FEED("Корма", "feed"),
    VET("Ветеринария", "vet"),
    PRODUCTS("Продукция", "products"),
    PLANNER("Планировщик", "planner"),
    REPORT("Отчёт", "report");

    companion object {
        val orchardSections: List<FieldSection> = listOf(
            IRRIGATION,
            WORK,
            TREATMENT_FERTILIZER,
            OTHER_EXPENSES,
            HARVEST,
            PLANNER,
            REPORT
        )

        val farmSections: List<FieldSection> = listOf(
            FEED,
            VET,
            OTHER_EXPENSES,
            PRODUCTS,
            REPORT,
            PLANNER
        )
    }
}
