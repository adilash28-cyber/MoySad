package com.adilfarm.app.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adilfarm.app.data.local.LocalGardenSnapshot
import com.adilfarm.app.data.local.LocalGardenStorage
import com.adilfarm.app.data.repository.AuthRepository
import com.adilfarm.app.data.repository.GardenRepository
import com.adilfarm.app.domain.model.DiaryNote
import com.adilfarm.app.domain.model.FarmType
import com.adilfarm.app.domain.model.FeedRecord
import com.adilfarm.app.domain.model.Field
import com.adilfarm.app.domain.model.ProductRecord
import com.adilfarm.app.domain.model.VetRecord
import com.adilfarm.app.domain.model.HarvestSaleRecord
import com.adilfarm.app.domain.model.effectiveItems
import com.adilfarm.app.domain.model.IrrigationRecord
import com.adilfarm.app.domain.model.OtherExpenseRecord
import com.adilfarm.app.domain.model.PlannerTask
import com.adilfarm.app.domain.model.ReportSummary
import com.adilfarm.app.domain.model.SectionLimits
import com.adilfarm.app.domain.model.TreatmentFertilizerRecord
import com.adilfarm.app.domain.model.WorkRecord
import com.adilfarm.app.notifications.TaskReminderScheduler
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import kotlinx.coroutines.Dispatchers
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
    val feedRecords: List<FeedRecord> = emptyList(),
    val vetRecords: List<VetRecord> = emptyList(),
    val productRecords: List<ProductRecord> = emptyList(),
    val diaryNotes: List<DiaryNote> = emptyList(),
    val selectedFieldId: String? = null,
    val isLoading: Boolean = false,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val isSignedIn: Boolean = false,
    val isGuestMode: Boolean = false,
    val trialDaysLeft: Int = 7,
    val trialExpired: Boolean = false,
    val userEmail: String? = null,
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

    fun feedForField(fieldId: String): List<FeedRecord> =
        feedRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.dateEpochDay }

    fun vetForField(fieldId: String): List<VetRecord> =
        vetRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.dateEpochDay }

    fun productsForField(fieldId: String): List<ProductRecord> =
        productRecords.filter { it.fieldId == fieldId }.sortedByDescending { it.dateEpochDay }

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
            .fold(BigDecimal.ZERO) { acc, rec ->
                rec.effectiveItems().fold(acc) { inner, itItem ->
                    inner.add(BigDecimal.valueOf(itItem.quantityKg).multiply(BigDecimal.valueOf(itItem.pricePerKg)))
                }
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
        feedRecords.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
        vetRecords.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
        productRecords.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
        diaryNotes.forEach { years.add(LocalDate.ofEpochDay(it.dateEpochDay).year) }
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
            .fold(BigDecimal.ZERO) { acc, rec ->
                rec.effectiveItems().fold(acc) { inner, itItem ->
                    inner.add(BigDecimal.valueOf(itItem.quantityKg).multiply(BigDecimal.valueOf(itItem.pricePerKg)))
                }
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

        val feedExpenses = feedRecords
            .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
            .fold(BigDecimal.ZERO) { acc, rec ->
                rec.items.fold(acc) { inner, itItem ->
                    inner.add(BigDecimal.valueOf(itItem.quantity).multiply(BigDecimal.valueOf(itItem.pricePerUnit)))
                }
            }
            .toDouble()

        val vetExpenses = vetRecords
            .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
            .fold(BigDecimal.ZERO) { acc, rec ->
                rec.items.fold(acc) { inner, itItem ->
                    inner.add(BigDecimal.valueOf(itItem.cost))
                }
            }
            .toDouble()

        val productsIncome = productRecords
            .filter { (fieldId == null || it.fieldId == fieldId) && it.dateEpochDay in start..end }
            .fold(BigDecimal.ZERO) { acc, rec ->
                rec.items.fold(acc) { inner, itItem ->
                    inner.add(BigDecimal.valueOf(itItem.quantity).multiply(BigDecimal.valueOf(itItem.pricePerUnit)))
                }
            }
            .toDouble()

        return ReportSummary(
            year = year,
            fieldId = fieldId,
            harvestIncome = harvestIncome,
            workExpenses = workExpenses,
            treatmentFertilizerExpenses = treatmentExpenses,
            otherExpenses = otherExpenses,
            productsIncome = productsIncome,
            feedExpenses = feedExpenses,
            vetExpenses = vetExpenses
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
    private val trialPrefs = application.applicationContext.getSharedPreferences(
        "adil_farm_trial",
        Context.MODE_PRIVATE
    )

    private val _uiState = MutableStateFlow(GardenUiState())
    val uiState: StateFlow<GardenUiState> = _uiState.asStateFlow()

    init {
        val snapshot = localStorage.load()
        val uid = authRepository.currentUserId
        val trialState = computeTrialState()
        val guestActive = uid == null && trialPrefs.getBoolean(KEY_GUEST_ACTIVE, false) && !trialState.second
        _uiState.update {
            it.copy(
                fields = snapshot.fields,
                irrigationRecords = snapshot.irrigation,
                workRecords = snapshot.works,
                treatmentRecords = snapshot.treatments,
                otherExpenseRecords = snapshot.otherExpenses,
                harvestRecords = snapshot.harvestSales,
                plannerTasks = snapshot.tasks,
                feedRecords = snapshot.feedRecords,
                vetRecords = snapshot.vetRecords,
                productRecords = snapshot.productRecords,
                diaryNotes = snapshot.diaryNotes,
                selectedFieldId = snapshot.fields.firstOrNull()?.id,
                isSignedIn = uid != null,
                isGuestMode = guestActive,
                trialDaysLeft = trialState.first,
                trialExpired = trialState.second,
                userEmail = authRepository.currentUserEmail,
                isCloudConnected = gardenRepository.isCloudAvailable && uid != null
            )
        }
        if (uid != null && gardenRepository.isCloudAvailable) {
            syncFromCloud(uid)
        }
    }

    private fun computeTrialState(): Pair<Int, Boolean> {
        val startMs = trialPrefs.getLong(KEY_TRIAL_START_MS, 0L)
        if (startMs == 0L) return TRIAL_DAYS to false
        val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        val elapsedDays = (elapsedMs / DAY_MS).toInt()
        val daysLeft = (TRIAL_DAYS - elapsedDays).coerceAtLeast(0)
        return daysLeft to (daysLeft == 0)
    }

    fun startGuestMode(onEnter: () -> Unit) {
        val trialState = computeTrialState()
        if (trialState.second) {
            _uiState.update {
                it.copy(
                    trialDaysLeft = 0,
                    trialExpired = true,
                    isGuestMode = false
                )
            }
            return
        }
        if (trialPrefs.getLong(KEY_TRIAL_START_MS, 0L) == 0L) {
            trialPrefs.edit().putLong(KEY_TRIAL_START_MS, System.currentTimeMillis()).apply()
        }
        trialPrefs.edit().putBoolean(KEY_GUEST_ACTIVE, true).apply()
        val updated = computeTrialState()
        _uiState.update {
            it.copy(
                isGuestMode = true,
                trialDaysLeft = updated.first,
                trialExpired = updated.second,
                authError = null
            )
        }
        onEnter()
    }

    fun setAuthError(message: String) {
        _uiState.update { it.copy(authError = message, isAuthLoading = false) }
    }

    fun signInWithGoogleIdToken(idToken: String, onSuccess: () -> Unit) {
        val wasGuest = _uiState.value.isGuestMode || trialPrefs.getBoolean(KEY_GUEST_ACTIVE, false)
        val localSnapshot = if (wasGuest) {
            val s = _uiState.value
            LocalGardenSnapshot(
                fields = s.fields,
                irrigation = s.irrigationRecords,
                works = s.workRecords,
                treatments = s.treatmentRecords,
                otherExpenses = s.otherExpenseRecords,
                harvestSales = s.harvestRecords,
                tasks = s.plannerTasks,
                feedRecords = s.feedRecords,
                vetRecords = s.vetRecords,
                productRecords = s.productRecords
            )
        } else null
        _uiState.update { it.copy(isAuthLoading = true, authError = null) }
        viewModelScope.launch {
            authRepository.signInWithGoogleIdToken(idToken)
                .onSuccess { user ->
                    val uid = user.uid
                    gardenRepository.ensureUserProfile(uid)
                    trialPrefs.edit().putBoolean(KEY_GUEST_ACTIVE, false).apply()
                    _uiState.update {
                        it.copy(
                            isSignedIn = true,
                            isGuestMode = false,
                            userEmail = user.email,
                            isAuthLoading = false,
                            authError = null,
                            isCloudConnected = gardenRepository.isCloudAvailable
                        )
                    }
                    if (localSnapshot != null && hasAnyData(localSnapshot)) {
                        mergeAndSyncGuestData(uid, localSnapshot)
                    } else {
                        syncFromCloud(uid)
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isAuthLoading = false,
                            authError = err.message ?: "Не удалось войти через Google."
                        )
                    }
                }
        }
    }

    fun syncFromCloud(uid: String? = authRepository.currentUserId) {
        if (uid == null || !gardenRepository.isCloudAvailable) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            gardenRepository.loadAllUserData(uid)
                .onSuccess { remote ->
                    val hasRemoteData = remote.fields.isNotEmpty() ||
                        remote.irrigation.isNotEmpty() ||
                        remote.works.isNotEmpty() ||
                        remote.treatments.isNotEmpty() ||
                        remote.otherExpenses.isNotEmpty() ||
                        remote.harvestSales.isNotEmpty() ||
                        remote.tasks.isNotEmpty() ||
                        remote.feedRecords.isNotEmpty() ||
                        remote.vetRecords.isNotEmpty() ||
                        remote.productRecords.isNotEmpty() ||
                        remote.diaryNotes.isNotEmpty()
                    if (hasRemoteData) {
                        updateAndPersist { current ->
                            current.copy(
                                fields = remote.fields,
                                irrigationRecords = remote.irrigation,
                                workRecords = remote.works,
                                treatmentRecords = remote.treatments,
                                otherExpenseRecords = remote.otherExpenses,
                                harvestRecords = remote.harvestSales,
                                plannerTasks = remote.tasks,
                                feedRecords = remote.feedRecords,
                                vetRecords = remote.vetRecords,
                                productRecords = remote.productRecords,
                                diaryNotes = remote.diaryNotes,
                                selectedFieldId = remote.fields.firstOrNull()?.id,
                                isLoading = false,
                                isCloudConnected = true
                            )
                        }
                        remote.tasks.forEach { task ->
                            val plotName = remote.fields.firstOrNull { it.id == task.fieldId }?.name
                            TaskReminderScheduler.schedule(getApplication(), task, plotName)
                        }
                    } else {
                        _uiState.update { it.copy(isLoading = false, isCloudConnected = true) }
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isCloudConnected = false,
                            errorMessage = "Ошибка загрузки из облака: ${err.message ?: "нет связи"}"
                        )
                    }
                }
        }
    }

    private fun hasAnyData(s: LocalGardenSnapshot): Boolean =
        s.fields.isNotEmpty() || s.irrigation.isNotEmpty() || s.works.isNotEmpty() ||
            s.treatments.isNotEmpty() || s.otherExpenses.isNotEmpty() ||
            s.harvestSales.isNotEmpty() || s.tasks.isNotEmpty() || s.feedRecords.isNotEmpty() || s.vetRecords.isNotEmpty() || s.productRecords.isNotEmpty()

    private fun mergeAndSyncGuestData(uid: String, local: LocalGardenSnapshot) {
        if (!gardenRepository.isCloudAvailable) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            gardenRepository.loadAllUserData(uid)
                .onSuccess { remote ->
                    val remoteFieldIds = remote.fields.map { it.id }.toSet()
                    val remoteIrrIds = remote.irrigation.map { it.id }.toSet()
                    val remoteWorkIds = remote.works.map { it.id }.toSet()
                    val remoteTreatIds = remote.treatments.map { it.id }.toSet()
                    val remoteOtherIds = remote.otherExpenses.map { it.id }.toSet()
                    val remoteHarvestIds = remote.harvestSales.map { it.id }.toSet()
                    val remoteTaskIds = remote.tasks.map { it.id }.toSet()
                    val remoteFeedIds = remote.feedRecords.map { it.id }.toSet()
                    val remoteVetIds = remote.vetRecords.map { it.id }.toSet()
                    val remoteProductIds = remote.productRecords.map { it.id }.toSet()

                    val localOnlyFields = local.fields.filter { it.id !in remoteFieldIds }
                    val localOnlyIrr = local.irrigation.filter { it.id !in remoteIrrIds }
                    val localOnlyWorks = local.works.filter { it.id !in remoteWorkIds }
                    val localOnlyTreats = local.treatments.filter { it.id !in remoteTreatIds }
                    val localOnlyOthers = local.otherExpenses.filter { it.id !in remoteOtherIds }
                    val localOnlyHarvest = local.harvestSales.filter { it.id !in remoteHarvestIds }
                    val localOnlyTasks = local.tasks.filter { it.id !in remoteTaskIds }
                    val localOnlyFeed = local.feedRecords.filter { it.id !in remoteFeedIds }
                    val localOnlyVet = local.vetRecords.filter { it.id !in remoteVetIds }
                    val localOnlyProducts = local.productRecords.filter { it.id !in remoteProductIds }

                    // Загружаем в облако все новые гостевые записи с контролем результата по каждой коллекции
                    val stats = mutableListOf<String>()
                    var totalFailed = 0

                    suspend fun <T> syncCollection(
                        label: String,
                        items: List<T>,
                        upload: suspend (T) -> Result<*>
                    ) {
                        if (items.isEmpty()) return
                        var ok = 0
                        var fail = 0
                        items.forEach { item ->
                            upload(item)
                                .onSuccess { ok++ }
                                .onFailure { fail++ }
                        }
                        totalFailed += fail
                        stats.add("$label: перенесено $ok, ошибок $fail")
                    }

                    syncCollection("Объекты", localOnlyFields) { gardenRepository.saveField(uid, it) }
                    syncCollection("Полив", localOnlyIrr) { gardenRepository.saveIrrigation(uid, it) }
                    syncCollection("Работы", localOnlyWorks) { gardenRepository.saveWork(uid, it) }
                    syncCollection("Защита и удобрения", localOnlyTreats) { gardenRepository.saveTreatment(uid, it) }
                    syncCollection("Прочие расходы", localOnlyOthers) { gardenRepository.saveOtherExpense(uid, it) }
                    syncCollection("Урожай", localOnlyHarvest) { gardenRepository.saveHarvestSale(uid, it) }
                    syncCollection("Планы", localOnlyTasks) { gardenRepository.saveTask(uid, it) }
                    syncCollection("Корма", localOnlyFeed) { gardenRepository.saveFeed(uid, it) }
                    syncCollection("Ветеринария", localOnlyVet) { gardenRepository.saveVet(uid, it) }
                    syncCollection("Продукция", localOnlyProducts) { gardenRepository.saveProduct(uid, it) }

                    val mergedFields = remote.fields + localOnlyFields
                    val mergedIrr = remote.irrigation + localOnlyIrr
                    val mergedWorks = remote.works + localOnlyWorks
                    val mergedTreats = remote.treatments + localOnlyTreats
                    val mergedOthers = remote.otherExpenses + localOnlyOthers
                    val mergedHarvest = remote.harvestSales + localOnlyHarvest
                    val mergedTasks = remote.tasks + localOnlyTasks
                    val mergedFeed = remote.feedRecords + localOnlyFeed
                    val mergedVet = remote.vetRecords + localOnlyVet
                    val mergedProducts = remote.productRecords + localOnlyProducts

                    val partialError = if (totalFailed > 0) {
                        "Часть гостевых записей не перенесена в облако ($totalFailed). ${stats.joinToString("; ")}. Повторите попытку при стабильном интернете."
                    } else {
                        null
                    }

                    updateAndPersist { current ->
                        current.copy(
                            fields = mergedFields,
                            irrigationRecords = mergedIrr,
                            workRecords = mergedWorks,
                            treatmentRecords = mergedTreats,
                            otherExpenseRecords = mergedOthers,
                            harvestRecords = mergedHarvest,
                            plannerTasks = mergedTasks,
                            feedRecords = mergedFeed,
                            vetRecords = mergedVet,
                            productRecords = mergedProducts,
                            diaryNotes = remote.diaryNotes,
                            selectedFieldId = current.selectedFieldId
                                ?.takeIf { id -> mergedFields.any { it.id == id } }
                                ?: mergedFields.firstOrNull()?.id,
                            isLoading = false,
                            isCloudConnected = totalFailed == 0,
                            errorMessage = partialError ?: current.errorMessage
                        )
                    }
                    mergedTasks.forEach { task ->
                        val plotName = mergedFields.firstOrNull { it.id == task.fieldId }?.name
                        TaskReminderScheduler.schedule(getApplication(), task, plotName)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = "Ошибка объединения данных с облаком: ${err.message ?: "нет связи"}"
                        )
                    }
                }
        }
    }

    fun signOut(onDone: () -> Unit) {
        _uiState.value.plannerTasks.forEach { TaskReminderScheduler.cancel(getApplication(), it.id) }
        authRepository.signOut()
        trialPrefs.edit().putBoolean(KEY_GUEST_ACTIVE, false).apply()
        val trialState = computeTrialState()
        localStorage.clear()
        _uiState.value = GardenUiState(
            isSignedIn = false,
            isGuestMode = false,
            trialDaysLeft = trialState.first,
            trialExpired = trialState.second,
            userEmail = null,
            isCloudConnected = false
        )
        onDone()
    }

    fun deleteAccount(onDone: () -> Unit) {
        val uid = authRepository.currentUserId ?: return
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val dataDeleteResult = gardenRepository.deleteAllUserData(uid)
            if (dataDeleteResult.isFailure) {
                val err = dataDeleteResult.exceptionOrNull()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "Не удалось удалить все данные из облака — аккаунт сохранён, чтобы вы могли повторить удаление: ${err?.message ?: ""}"
                    )
                }
                return@launch
            }
            authRepository.deleteAccount()
                .onSuccess {
                    _uiState.value.plannerTasks.forEach { TaskReminderScheduler.cancel(getApplication(), it.id) }
                    localStorage.clear()
                    _uiState.value = GardenUiState(isSignedIn = false, userEmail = null, isCloudConnected = false)
                    onDone()
                }
                .onFailure { err ->
                    val message = if (err is FirebaseAuthRecentLoginRequiredException) {
                        "Данные из облака удалены, но для удаления самого аккаунта требуется повторный вход. Выйдите, войдите снова и нажмите «Удалить аккаунт» ещё раз."
                    } else {
                        "Не удалось удалить аккаунт (попробуйте выйти, войти снова и повторить): ${err.message ?: ""}"
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = message
                        )
                    }
                }
        }
    }

    private fun persistLocal(state: GardenUiState) {
        val snapshot = LocalGardenSnapshot(
            fields = state.fields,
            irrigation = state.irrigationRecords,
            works = state.workRecords,
            treatments = state.treatmentRecords,
            otherExpenses = state.otherExpenseRecords,
            harvestSales = state.harvestRecords,
            tasks = state.plannerTasks,
            feedRecords = state.feedRecords,
            vetRecords = state.vetRecords,
            productRecords = state.productRecords,
            diaryNotes = state.diaryNotes
        )
        viewModelScope.launch(Dispatchers.IO) {
            localStorage.save(snapshot)
        }
    }

    private fun updateAndPersist(transform: (GardenUiState) -> GardenUiState) {
        var nextState: GardenUiState? = null
        _uiState.update { current ->
            val next = transform(current)
            nextState = next
            next
        }
        nextState?.let { persistLocal(it) }
    }

    // --- Поля ---
    fun createField(name: String, areaHectares: Double?, treeCount: Int?, farmType: FarmType = FarmType.ORCHARD) {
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
            treeCount = treeCount,
            farmType = farmType.name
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
                feedRecords = state.feedRecords.filterNot { it.fieldId == fieldId },
                vetRecords = state.vetRecords.filterNot { it.fieldId == fieldId },
                productRecords = state.productRecords.filterNot { it.fieldId == fieldId },
                selectedFieldId = if (state.selectedFieldId == fieldId) {
                    updatedFields.firstOrNull()?.id
                } else {
                    state.selectedFieldId
                }
            )
        }

        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch {
                gardenRepository.deleteFieldAndRecords(uid, fieldId)
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isCloudConnected = false,
                                errorMessage = "Не удалось удалить объект из облака: ${err.message ?: "нет связи"}"
                            )
                        }
                    }
            }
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
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.saveIrrigation(uid, saved) }
        }
    }

    fun deleteIrrigation(id: String) {
        updateAndPersist { state ->
            state.copy(irrigationRecords = state.irrigationRecords.filterNot { it.id == id })
        }
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.deleteDocument(uid, "irrigation", id) }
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
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.saveWork(uid, saved) }
        }
    }

    fun deleteWork(id: String) {
        updateAndPersist { state ->
            state.copy(workRecords = state.workRecords.filterNot { it.id == id })
        }
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.deleteDocument(uid, "works", id) }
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
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.saveTreatment(uid, saved) }
        }
    }

    fun deleteTreatment(id: String) {
        updateAndPersist { state ->
            state.copy(treatmentRecords = state.treatmentRecords.filterNot { it.id == id })
        }
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.deleteDocument(uid, "treatments", id) }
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
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.saveOtherExpense(uid, saved) }
        }
    }

    fun deleteOtherExpense(id: String) {
        updateAndPersist { state ->
            state.copy(otherExpenseRecords = state.otherExpenseRecords.filterNot { it.id == id })
        }
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.deleteDocument(uid, "other_expenses", id) }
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
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.saveHarvestSale(uid, saved) }
        }
    }

    fun deleteHarvest(id: String) {
        updateAndPersist { state ->
            state.copy(harvestRecords = state.harvestRecords.filterNot { it.id == id })
        }
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.deleteDocument(uid, "sales", id) }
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
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.saveTask(uid, saved) }
        }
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
            authRepository.currentUserId?.let { uid ->
                if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.saveTask(uid, task) }
            }
        }
    }

    fun deleteTask(id: String) {
        TaskReminderScheduler.cancel(getApplication(), id)
        updateAndPersist { state ->
            state.copy(plannerTasks = state.plannerTasks.filterNot { it.id == id })
        }
        authRepository.currentUserId?.let { uid ->
            if (gardenRepository.isCloudAvailable) viewModelScope.launch { gardenRepository.deleteDocument(uid, "tasks", id) }
        }
    }

    // --- Ферма: Корма ---
    fun saveFeed(record: FeedRecord) {
        val now = System.currentTimeMillis()
        val finalRecord = if (record.id.isBlank()) {
            record.copy(id = UUID.randomUUID().toString(), updatedAt = now)
        } else {
            record.copy(updatedAt = now)
        }
        updateAndPersist { state ->
            val updated = state.feedRecords.filterNot { it.id == finalRecord.id } + finalRecord
            state.copy(feedRecords = updated)
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.saveFeed(uid, finalRecord) }
        }
    }

    fun deleteFeed(id: String) {
        updateAndPersist { state ->
            state.copy(feedRecords = state.feedRecords.filterNot { it.id == id })
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.deleteDocument(uid, "feed_records", id) }
        }
    }

    // --- Ферма: Ветеринария ---
    fun saveVet(record: VetRecord) {
        val now = System.currentTimeMillis()
        val finalRecord = if (record.id.isBlank()) {
            record.copy(id = UUID.randomUUID().toString(), updatedAt = now)
        } else {
            record.copy(updatedAt = now)
        }
        updateAndPersist { state ->
            val updated = state.vetRecords.filterNot { it.id == finalRecord.id } + finalRecord
            state.copy(vetRecords = updated)
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.saveVet(uid, finalRecord) }
        }
    }

    fun deleteVet(id: String) {
        updateAndPersist { state ->
            state.copy(vetRecords = state.vetRecords.filterNot { it.id == id })
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.deleteDocument(uid, "vet_records", id) }
        }
    }

    // --- Ферма: Продукция ---
    fun saveProduct(record: ProductRecord) {
        val now = System.currentTimeMillis()
        val finalRecord = if (record.id.isBlank()) {
            record.copy(id = UUID.randomUUID().toString(), updatedAt = now)
        } else {
            record.copy(updatedAt = now)
        }
        updateAndPersist { state ->
            val updated = state.productRecords.filterNot { it.id == finalRecord.id } + finalRecord
            state.copy(productRecords = updated)
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.saveProduct(uid, finalRecord) }
        }
    }

    fun deleteProduct(id: String) {
        updateAndPersist { state ->
            state.copy(productRecords = state.productRecords.filterNot { it.id == id })
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            viewModelScope.launch { gardenRepository.deleteDocument(uid, "product_records", id) }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    // ==================== Дневник наблюдений (только для авторизованных) ====================

    fun saveDiaryNote(dateEpochDay: Long, title: String, text: String, existingId: String? = null) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        val cleanTitle = title.trim()
        val note = DiaryNote(
            id = existingId ?: UUID.randomUUID().toString(),
            title = cleanTitle,
            dateEpochDay = dateEpochDay,
            text = cleanText,
            updatedAt = System.currentTimeMillis(),
            schemaVersion = SectionLimits.CURRENT_SCHEMA_VERSION
        )
        updateAndPersist { state ->
            val updated = if (existingId == null) {
                state.diaryNotes + note
            } else {
                state.diaryNotes.map { if (it.id == existingId) note else it }
            }
            state.copy(diaryNotes = updated)
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable && !_uiState.value.isGuestMode) {
            viewModelScope.launch {
                gardenRepository.saveDiaryNote(uid, note)
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isCloudConnected = false,
                                errorMessage = "Заметка сохранена локально, но не отправлена в облако: ${err.message ?: "нет связи"}"
                            )
                        }
                    }
            }
        }
    }

    fun deleteDiaryNote(noteId: String) {
        updateAndPersist { state ->
            state.copy(diaryNotes = state.diaryNotes.filterNot { it.id == noteId })
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable && !_uiState.value.isGuestMode) {
            viewModelScope.launch {
                gardenRepository.deleteDocument(uid, "diary_notes", noteId)
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isCloudConnected = false,
                                errorMessage = "Заметка удалена локально, но не удалена из облака: ${err.message ?: "нет связи"}"
                            )
                        }
                    }
            }
        }
    }
}

private const val KEY_TRIAL_START_MS = "trial_start_ms"
private const val KEY_GUEST_ACTIVE = "guest_active"
private const val TRIAL_DAYS = 7
private const val DAY_MS = 24L * 60L * 60L * 1000L
