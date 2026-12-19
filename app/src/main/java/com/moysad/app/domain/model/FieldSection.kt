package com.moysad.app.domain.model

/**
 * Ровно шесть утверждённых разделов меню выбранного поля.
 */
enum class FieldSection(
    val title: String,
    val routeKey: String
) {
    IRRIGATION("Полив", "irrigation"),
    WORK("Работы", "work"),
    TREATMENT_FERTILIZER("Лечение / Удобрение", "treatment_fertilizer"),
    HARVEST("Урожай", "harvest"),
    REPORT("Отчёт", "report"),
    PLANNER("Планировщик", "planner")
}
