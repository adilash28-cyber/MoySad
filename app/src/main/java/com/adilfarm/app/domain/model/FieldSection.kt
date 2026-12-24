package com.adilfarm.app.domain.model

/**
 * Утверждённые семь разделов меню выбранного поля в согласованном порядке.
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
    PLANNER("Планировщик", "planner"),
    REPORT("Отчёт", "report")
}
