package com.adilfarm.app.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adilfarm.app.data.local.LocalGardenSnapshot
import com.adilfarm.app.data.local.LocalGardenStorage
import com.adilfarm.app.data.repository.AuthRepository
import com.adilfarm.app.data.repository.GardenRepository
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.domain.model.HarvestSaleRecord
import com.adilfarm.app.domain.model.IrrigationRecord
import com.adilfarm.app.domain.model.OtherExpenseRecord
import com.adilfarm.app.domain.model.PlannerTask
import com.adilfarm.app.domain.model.ReportSummary
import com.adilfarm.app.domain.model.SectionLimits
import com.adilfarm.app.domain.model.TreatmentFertilizerRecord
import com.adilfarm.app.domain.model.WorkRecord
import com.adilfarm.app.notifications.TaskReminderScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class GardenUiState(
    val fields: List<Field> = emptyList(),
    val irrigationRecords: List<IrrigationRecord> = emptyList(),
    val workRecords: List<WorkRecord> = emptyList(),
    val treatmentRecords: List<TreatmentFertilizerRecord> = emptyList(),
    val otherExpenseRecords: List<OtherExpenseRecord> = emptyList(),
    val harvestRecords: List<HarvestSaleRecord> = emptyList(),
    val plannerTasks: List<PlannerTask> = emptyList(),
    val selectedFieldId: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isCloudConnected: Boolean = false
) {
    val canCreateMoreFields: Boolean
        get() = fields.size < Field.MAX_FIELDS_LITE

    fun irrigationForField(fieldId: String): List<IrrigationRecord> =
        irrigationRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.dateEpochDay }

    fun worksForField(fieldId: String): List<WorkRecord> =
        workRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.dateEpochDay }

    fun otherExpensesForField(fieldId: String): List<OtherExpenseRecord> =
        otherExpenseRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.dateEpochDay }

    fun treatmentsForField(fieldId: String): List<TreatmentFertilizerRecord> =
        treatmentRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.dateEpochDay }

    fun harvestForField(fieldId: String): List<HarvestSaleRecord> =
        harvestRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.saleDateEpochDay }

    fun tasksForField(fieldId: String): List<PlannerTask> =
        plannerTasks.filter { it.fieldId == fieldId || it.fieldId == null }

    fun totalWorkCost(fieldId: String): Double =
        worksForField(fieldId)
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(BigDecimal.valueOf(item.totalCost)) }
            .toDouble()

    fun totalTreatmentCost(fieldId: String): Double =
        treatmentsForField(fieldId)
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(BigDecimal.valueOf(item.cost)) }
            .toDouble()

    fun totalHarvestIncome(fieldId: String): Double =
        harvestForField(fieldId)
            .fold(BigDecimal.ZERO) { acc, item ->
                acc.add(BigDecimal.valueOf(item.quantityKg).multiply(BigDecimal.valueOf(item.pricePerKg)))
            }
            .toDouble()

    fun availableReportYears(): List<Int> {
        val currentYear = LocalDate.now().year
        val years = mutableSetOf(currentYear)
        irrigationRecords.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
        workRecords.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
        treatmentRecords.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
        otherExpenseRecords.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
        harvestRecords.forEach { years.add(LocalDate.ofEpochDay(it.saleDateEpochDay).year) }
        return years.sortedDescending()
    }

    /**
     * Точный расчёт отчёта с использованием BigDecimal по всем записям выбранного года и поля.
     */
    fun buildReport(year: Int, fieldId: String?): ReportSummary {
        val today = LocalDate.now()
        val start = LocalDate.of(year, 1, 1).toEpochDay()
        val end = if (year == today.year) today.toEpochDay() else LocalDate.of(year, 12, 31).toEpochDay()

        val harvestIncome = harvestRecords
            .filter { (fieldId == null || it.fieldId == fieldId) && it.saleDateEpochDay in start..end }
            .fold(BigDecimal.ZERO) { acc, item ->
                acc.add(BigDecimal.valueOf(item.quantityKg).multiply(BigDecimal.valueOf(item.pricePerKg)))
            }
            .toDouble()

        val workExpenses = workRecords
            .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(BigDecimal.valueOf(item.totalCost)) }
            .toDouble()

        val treatmentExpenses = treatmentRecords
            .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(BigDecimal.valueOf(item.cost)) }
            .toDouble()

        val otherExpenses = otherExpenseRecords
            .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
            .fold(BigDecimal.ZERO) { acc, item -> acc.add(BigDecimal.valueOf(item.cost)) }
            .toDouble()

        return ReportSummary(
            year = year,
            fieldId = fieldId,
            harvestIncome = harvestIncome,
            workExpenses = workExpenses,
            treatmentFertilizerExpenses = treatmentExpenses,
            otherExpenses = otherExpenses
        )
    }

    fun hasFutureRecordsInCurrentYear(fieldId: String?): Boolean {
        val today = LocalDate.now()
        val tomorrow = today.toEpochDay() + 1
        val endOfYear = LocalDate.of(today.year, 12, 31).toEpochDay()
        return workRecords.any { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in tomorrow..endOfYear } ||
            treatmentRecords.any { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in tomorrow..endOfYear } ||
            harvestRecords.any { (fieldId == null || it.fieldId == fieldId) && it.saleDateEpochDay in tomorrow..endOfYear }
    }
}

class GardenViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val localStorage = LocalGardenStorage(application.applicationContext)
    private val authRepository = AuthRepository()
    private val gardenRepository = GardenRepository()

    private val _uiState = MutableStateFlow(GardenUiState())
    val uiState: StateFlow<GardenUiState> = _uiState.asStateFlow()

    init {
        val snapshot = localStorage.load()
        _uiState.update {
            it.copy(
                fields = snapshot.fields,
                irrigationRecords = snapshot.irrigation,
                workRecords = snapshot.works,
                treatmentRecords = snapshot.treatments,
                otherExpenseRecords = snapshot.otherExpenses,
                harvestRecords = snapshot.harvestSales,
                plannerTasks = snapshot.tasks,
                selectedFieldId = snapshot.fields.firstOrNull()?.id,
                isCloudConnected = gardenRepository.isCloudAvailable && authRepository.currentUserId != null
            )
        }
    }

    private fun persistLocal(state: GardenUiState) {
        localStorage.save(
            LocalGardenSnapshot(
                fields = state.fields,
                irrigation = state.irrigationRecords,
                works = state.workRecords,
                treatments = state.treatmentRecords,
                otherExpenses = state.otherExpenseRecords,
                harvestSales = state.harvestRecords,
                tasks = state.plannerTasks
            )
        )
    }

    private fun updateAndPersist(transform: (GardenUiState) -> GardenUiState) {
        _uiState.update { current ->
            val next = transform(current)
            persistLocal(next)
            next
        }
    }

    // --- Поля ---
    fun createField(name: String, areaHectares: Double?, treeCount: Int?) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Введите название участка.") }
            return
        }
        if (!_uiState.value.canCreateMoreFields) {
            _uiState.update {
                it.copy(errorMessage = "В версии Lite можно создать максимум ${Field.MAX_FIELDS_LITE} участков.")
            }
            return
        }

        val newField = Field(
            id = UUID.randomUUID().toString(),
            name = trimmedName,
            areaHectares = areaHectares,
            treeCount = treeCount
        )
        updateAndPersist { state ->
            state.copy(
                fields = state.fields + newField,
                selectedFieldId = newField.id,
                errorMessage = null
            )
        }

        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.saveField(uid, newField) }
        }
    }

    fun selectField(fieldId: String) {
        _uiState.update { it.copy(selectedFieldId = fieldId) }
    }

    fun updateField(fieldId: String, name: String, areaHectares: Double?, treeCount: Int?) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Введите название участка.") }
            return
        }
        var updatedField: Field? = null
        updateAndPersist { state ->
            val updatedList = state.fields.map { f ->
                if (f.id == fieldId) {
                    f.copy(
                        name = trimmedName,
                        areaHectares = areaHectares,
                        treeCount = treeCount,
                        updatedAt = System.currentTimeMillis()
                    ).also { updatedField = it }
                } else {
                    f
                }
            }
            state.copy(fields = updatedList, errorMessage = null)
        }
        val uid = authRepository.currentUserId
        val target = updatedField
        if (uid != null && target != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.saveField(uid, target) }
        }
    }

    fun deleteField(fieldId: String) {
        _uiState.value.plannerTasks.filter { it.fieldId == fieldId }.forEach {
            TaskReminderScheduler.cancel(getApplication(), it.id)
        }
        updateAndPersist { state ->
            val updatedFields = state.fields.filterNot { it.id == fieldId }
            state.copy(
                fields = updatedFields,
                irrigationRecords = state.irrigationRecords.filterNot { it.fieldId == fieldId },
                workRecords = state.workRecords.filterNot { it.fieldId == fieldId },
                treatmentRecords = state.treatmentRecords.filterNot { it.fieldId == fieldId },
                otherExpenseRecords = state.otherExpenseRecords.filterNot { it.fieldId == fieldId },
                harvestRecords = state.harvestRecords.filterNot { it.fieldId == fieldId },
                plannerTasks = state.plannerTasks.filterNot { it.fieldId == fieldId },
                selectedFieldId = if (state.selectedFieldId == fieldId) {
                    updatedFields.firstOrNull()?.id
                } else {
                    state.selectedFieldId
                }
            )
        }

        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.deleteField(uid, fieldId) }
        }
    }

    // --- 5.1. Полив (без лимита) ---
    fun saveIrrigation(record: IrrigationRecord) {
        val isNew = record.id.isBlank()
        val saved = record.copy(
            id = if (isNew) UUID.randomUUID().toString() else record.id,
            updatedAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            val list = if (isNew) {
                state.irrigationRecords + saved
            } else {
                state.irrigationRecords.map { if (it.id == saved.id) saved else it }
            }
            state.copy(irrigationRecords = list, errorMessage = null)
        }
    }

    fun deleteIrrigation(id: String) {
        updateAndPersist { state ->
            state.copy(irrigationRecords = state.irrigationRecords.filterNot { it.id == id })
        }
    }

    // --- 5.2. Работы (без лимита) ---
    fun saveWork(record: WorkRecord) {
        val isNew = record.id.isBlank()
        val saved = record.copy(
            id = if (isNew) UUID.randomUUID().toString() else record.id,
            updatedAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            val list = if (isNew) {
                state.workRecords + saved
            } else {
                state.workRecords.map { if (it.id == saved.id) saved else it }
            }
            state.copy(workRecords = list, errorMessage = null)
        }
    }

    fun deleteWork(id: String) {
        updateAndPersist { state ->
            state.copy(workRecords = state.workRecords.filterNot { it.id == id })
        }
    }

    // --- 5.3. Защита и удобрения (без лимита) ---
    fun saveTreatment(record: TreatmentFertilizerRecord) {
        val isNew = record.id.isBlank()
        val saved = record.copy(
            id = if (isNew) UUID.randomUUID().toString() else record.id,
            updatedAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            val list = if (isNew) {
                state.treatmentRecords + saved
            } else {
                state.treatmentRecords.map { if (it.id == saved.id) saved else it }
            }
            state.copy(treatmentRecords = list, errorMessage = null)
        }
    }

    fun deleteTreatment(id: String) {
        updateAndPersist { state ->
            state.copy(treatmentRecords = state.treatmentRecords.filterNot { it.id == id })
        }
    }

    // --- Прочие расходы ---
    fun saveOtherExpense(record: OtherExpenseRecord) {
        val isNew = record.id.isBlank()
        val saved = record.copy(
            id = if (isNew) UUID.randomUUID().toString() else record.id,
            updatedAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            val list = if (isNew) {
                state.otherExpenseRecords + saved
            } else {
                state.otherExpenseRecords.map { if (it.id == saved.id) saved else it }
            }
            state.copy(otherExpenseRecords = list, errorMessage = null)
        }
    }

    fun deleteOtherExpense(id: String) {
        updateAndPersist { state ->
            state.copy(otherExpenseRecords = state.otherExpenseRecords.filterNot { it.id == id })
        }
    }

    // --- 5.4. Урожай (продажи) ---
    fun saveHarvest(record: HarvestSaleRecord) {
        val isNew = record.id.isBlank()
        val saved = record.copy(
            id = if (isNew) UUID.randomUUID().toString() else record.id,
            updatedAt = System.currentTimeMillis()
        )
        updateAndPersist { state ->
            val list = if (isNew) {
                state.harvestRecords + saved
            } else {
                state.harvestRecords.map { if (it.id == saved.id) saved else it }
            }
            state.copy(harvestRecords = list, errorMessage = null)
        }
    }

    fun deleteHarvest(id: String) {
        updateAndPersist { state ->
            state.copy(harvestRecords = state.harvestRecords.filterNot { it.id == id })
        }
    }

    // --- 5.6. Планировщик (без лимита) ---
    fun saveTask(task: PlannerTask) {
        val isNew = task.id.isBlank()
        val saved = task.copy(
            id = if (isNew) UUID.randomUUID().toString() else task.id,
            reminderMinutesBefore = 24L * 60L,
            recurrenceRule = null,
            updatedAt = System.currentTimeMillis()
        )
        val plotName = _uiState.value.fields.firstOrNull { it.id == saved.fieldId }?.name
        updateAndPersist { state ->
            val list = if (isNew) {
                state.plannerTasks + saved
            } else {
                state.plannerTasks.map { if (it.id == saved.id) saved else it }
            }
            state.copy(plannerTasks = list, errorMessage = null)
        }
        TaskReminderScheduler.schedule(getApplication(), saved, plotName)
    }

    fun toggleTaskCompleted(id: String) {
        var updatedTask: PlannerTask? = null
        updateAndPersist { state ->
            state.copy(
                plannerTasks = state.plannerTasks.map {
                    if (it.id == id) {
                        val toggled = it.copy(isCompleted = !it.isCompleted, updatedAt = System.currentTimeMillis())
                        updatedTask = toggled
                        toggled
                    } else {
                        it
                    }
                }
            )
        }
        updatedTask?.let { task ->
            if (task.isCompleted) {
                TaskReminderScheduler.cancel(getApplication(), task.id)
            } else {
                val plotName = _uiState.value.fields.firstOrNull { it.id == task.fieldId }?.name
                TaskReminderScheduler.schedule(getApplication(), task, plotName)
            }
        }
    }

    fun deleteTask(id: String) {
        TaskReminderScheduler.cancel(getApplication(), id)
        updateAndPersist { state ->
            state.copy(plannerTasks = state.plannerTasks.filterNot { it.id == id })
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
