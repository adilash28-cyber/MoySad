package com.moysad.app.domain.model

/**
 * Утверждённые семь разделов меню выбранного поля.
 */
enum class FieldSection(
    val title: String,
    val routeKey: String
) {
    IRRIGATION("Полив", "irrigation"),
    WORK("Работы", "work"),
    TREATMENT_FERTILIZER("Лечение / Удобрение", "treatment_fertilizer"),
    OTHER_EXPENSES("Прочие расходы", "other_expenses"),
    HARVEST("Урожай", "harvest"),
    REPORT("Отчёт", "report"),
    PLANNER("Планировщик", "planner")
}
