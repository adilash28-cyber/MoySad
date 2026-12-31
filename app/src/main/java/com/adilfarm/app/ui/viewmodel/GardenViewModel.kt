package com.adilfarm.app.ui.viewmodel

import android.app.Application
import android.app.Activity
import com.adilfarm.app.data.billing.AccessRepository
import com.adilfarm.app.data.billing.PlayBillingManager
import com.adilfarm.app.domain.model.AccessState
import com.adilfarm.app.domain.model.AccessStatus
import com.android.billingclient.api.Purchase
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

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
    val deletedRecords: Map<String, Long> = emptyMap(),
    val selectedFieldId: String? = null,
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val isSignedIn: Boolean = false,
    val isGuestMode: Boolean = false,
    val trialDaysLeft: Int = 7,
    val trialExpired: Boolean = false,
    val userEmail: String? = null,
    val errorMessage: String? = null,
    val isCloudConnected: Boolean = false,
    val accessState: AccessState = AccessState(),
    val localizedAnnualPrice: String? = null,
    val showPurchaseDialog: Boolean = false,
    val showSevenDayReminderDialog: Boolean = false,
    val isBillingBusy: Boolean = false
) {
    val isReadOnly: Boolean
        get() = isSignedIn && accessState.status == AccessStatus.READ_ONLY

    val canCreateMoreFields: Boolean
        get() = true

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
    private val storageMutex = Mutex()
    private val cloudMutex = Mutex()
    private val snapshotGeneration = AtomicLong(0L)
    private val authRepository = AuthRepository()
    private val gardenRepository = GardenRepository()
    private val accessRepository = AccessRepository(application.applicationContext)
    private val playBillingManager = PlayBillingManager(application.applicationContext)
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
                deletedRecords = snapshot.deletedRecords,
                selectedFieldId = snapshot.fields.firstOrNull()?.id,
                isSignedIn = uid != null,
                isGuestMode = guestActive,
                trialDaysLeft = trialState.first,
                trialExpired = trialState.second,
                userEmail = authRepository.currentUserEmail,
                isCloudConnected = gardenRepository.isCloudAvailable && uid != null
            )
        }
        observeBilling()
        if (uid != null) {
            _uiState.update { it.copy(accessState = accessRepository.loadCachedState(uid)) }
            refreshAccess(uid)
        }
        if (uid != null && gardenRepository.isCloudAvailable) {
            syncFromCloud(uid)
        }
    }

    private fun observeBilling() {
        viewModelScope.launch {
            playBillingManager.localizedPrice.collect { price ->
                _uiState.update { it.copy(localizedAnnualPrice = price) }
            }
        }
        viewModelScope.launch {
            playBillingManager.events.collect { event ->
                when (event) {
                    is PlayBillingManager.BillingEvent.PurchaseTokenReady -> {
                        val uid = authRepository.currentUserId ?: return@collect
                        val pkg = getApplication<Application>().packageName
                        _uiState.update { it.copy(isBillingBusy = true) }
                        val res = accessRepository.verifyPurchase(uid, event.purchase.purchaseToken, pkg)
                        res.onSuccess { updated ->
                            _uiState.update {
                                it.copy(
                                    accessState = updated,
                                    isBillingBusy = false,
                                    showPurchaseDialog = false
                                )
                            }
                        }.onFailure { err ->
                            _uiState.update {
                                it.copy(
                                    isBillingBusy = false,
                                    errorMessage = "Не удалось подтвердить покупку: ${err.localizedMessage ?: "ошибка сервера"}"
                                )
                            }
                        }
                    }
                    is PlayBillingManager.BillingEvent.PurchasePending -> {
                        _uiState.update {
                            it.copy(
                                isBillingBusy = false,
                                errorMessage = "Платёж обрабатывается Google Play. Доступ откроется после подтверждения."
                            )
                        }
                    }
                    PlayBillingManager.BillingEvent.UserCanceled -> {
                        _uiState.update { it.copy(isBillingBusy = false) }
                    }
                    is PlayBillingManager.BillingEvent.Error -> {
                        _uiState.update { it.copy(isBillingBusy = false, errorMessage = event.message) }
                    }
                }
            }
        }
    }

    fun refreshAccess(uid: String? = authRepository.currentUserId) {
        val targetUid = uid ?: return
        viewModelScope.launch {
            val fresh = accessRepository.refreshAccessFromServer(targetUid)
            _uiState.update {
                it.copy(
                    accessState = fresh,
                    showSevenDayReminderDialog = fresh.shouldShowSevenDayReminder()
                )
            }
        }
    }

    fun openPurchaseDialog() {
        _uiState.update { it.copy(showPurchaseDialog = true) }
        viewModelScope.launch {
            playBillingManager.loadAnnualProduct()
        }
    }

    fun dismissPurchaseDialog() {
        _uiState.update { it.copy(showPurchaseDialog = false) }
    }

    fun dismissSevenDayReminder() {
        val uid = authRepository.currentUserId
        val endsAt = _uiState.value.accessState.accessEndsAtMs
        if (uid != null && endsAt != null) {
            accessRepository.markSevenDayReminderShown(uid, endsAt)
        }
        _uiState.update { it.copy(showSevenDayReminderDialog = false) }
    }

    fun startAnnualPurchase(activity: Activity) {
        val uid = authRepository.currentUserId ?: run {
            _uiState.update { it.copy(errorMessage = "Сначала войдите в аккаунт Google.") }
            return
        }
        val obfuscatedId = AccessRepository.computeObfuscatedAccountId(uid)
        val launched = playBillingManager.launchAnnualPurchase(activity, obfuscatedId)
        if (!launched) {
            _uiState.update { it.copy(errorMessage = "Не удалось открыть оплату Google Play. Попробуйте позже.") }
        }
    }

    fun restorePurchases() {
        val uid = authRepository.currentUserId ?: run {
            _uiState.update { it.copy(errorMessage = "Сначала войдите в аккаунт Google.") }
            return
        }
        val pkg = getApplication<Application>().packageName
        _uiState.update { it.copy(isBillingBusy = true) }
        viewModelScope.launch {
            when (val result = playBillingManager.queryActivePurchases()) {
                is PlayBillingManager.QueryPurchasesResult.Success -> {
                    val active = result.purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                    if (active.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                isBillingBusy = false,
                                errorMessage = "Активная покупка в Google Play не найдена."
                            )
                        }
                        return@launch
                    }
                    var latestState: AccessState? = null
                    var lastError: Throwable? = null
                    for (purchase in active) {
                        val res = accessRepository.restorePurchase(uid, purchase.purchaseToken, pkg)
                        res.onSuccess { latestState = it }.onFailure { lastError = it }
                    }
                    if (latestState != null) {
                        _uiState.update {
                            it.copy(
                                accessState = latestState!!,
                                isBillingBusy = false,
                                showPurchaseDialog = false
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isBillingBusy = false,
                                errorMessage = "Не удалось восстановить покупку: ${lastError?.localizedMessage ?: "ошибка сервера"}"
                            )
                        }
                    }
                }
                is PlayBillingManager.QueryPurchasesResult.Error -> {
                    _uiState.update { it.copy(isBillingBusy = false, errorMessage = result.debugMessage) }
                }
            }
        }
    }

    override fun onCleared() {
        playBillingManager.endConnection()
        super.onCleared()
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

    private fun tombstoneKey(collection: String, id: String): String = "$collection:$id"

    private fun <T> mergeCollectionWithTombstones(
        collection: String,
        local: List<T>,
        remote: List<T>,
        tombstones: Map<String, Long>,
        idOf: (T) -> String,
        updatedAtOf: (T) -> Long
    ): Pair<List<T>, List<T>> {
        val remoteById = remote.associateBy(idOf)
        val merged = LinkedHashMap<String, T>()
        local.forEach { merged[idOf(it)] = it }
        remote.forEach { item ->
            val id = idOf(item)
            val existing = merged[id]
            if (existing == null || updatedAtOf(item) >= updatedAtOf(existing)) {
                merged[id] = item
            }
        }
        val alive = merged.values.filter { item ->
            val deletedAt = tombstones[tombstoneKey(collection, idOf(item))] ?: 0L
            deletedAt < updatedAtOf(item)
        }
        val toPush = alive.filter { item ->
            val remoteItem = remoteById[idOf(item)]
            remoteItem == null || updatedAtOf(item) > updatedAtOf(remoteItem)
        }
        return alive to toPush
    }

    fun syncFromCloud(uid: String? = authRepository.currentUserId) {
        if (uid == null || !gardenRepository.isCloudAvailable || _uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isSyncing = true) }
            try {
            gardenRepository.loadAllUserData(uid)
                .onSuccess { remote ->
                    val currentSnapshot = _uiState.value
                    val mergedTombstones = LinkedHashMap<String, Long>()
                    currentSnapshot.deletedRecords.forEach { (k, ts) -> mergedTombstones[k] = ts }
                    remote.deletedRecords.forEach { (k, ts) ->
                        val prev = mergedTombstones[k] ?: 0L
                        if (ts > prev) mergedTombstones[k] = ts
                    }

                    val (mergedFields, pushFields) = mergeCollectionWithTombstones("fields", currentSnapshot.fields, remote.fields, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedIrr, pushIrr) = mergeCollectionWithTombstones("irrigation", currentSnapshot.irrigationRecords, remote.irrigation, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedWorks, pushWorks) = mergeCollectionWithTombstones("works", currentSnapshot.workRecords, remote.works, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedTreats, pushTreats) = mergeCollectionWithTombstones("treatments", currentSnapshot.treatmentRecords, remote.treatments, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedOthers, pushOthers) = mergeCollectionWithTombstones("other_expenses", currentSnapshot.otherExpenseRecords, remote.otherExpenses, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedHarvest, pushHarvest) = mergeCollectionWithTombstones("sales", currentSnapshot.harvestRecords, remote.harvestSales, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedTasks, pushTasks) = mergeCollectionWithTombstones("tasks", currentSnapshot.plannerTasks, remote.tasks, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedFeed, pushFeed) = mergeCollectionWithTombstones("feed_records", currentSnapshot.feedRecords, remote.feedRecords, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedVet, pushVet) = mergeCollectionWithTombstones("vet_records", currentSnapshot.vetRecords, remote.vetRecords, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedProducts, pushProducts) = mergeCollectionWithTombstones("product_records", currentSnapshot.productRecords, remote.productRecords, mergedTombstones, { it.id }, { it.updatedAt })
                    val (mergedDiary, pushDiary) = mergeCollectionWithTombstones("diary_notes", currentSnapshot.diaryNotes, remote.diaryNotes, mergedTombstones, { it.id }, { it.updatedAt })

                    val tombstonesToPush = mergedTombstones.filter { (key, ts) ->
                        val remoteTs = remote.deletedRecords[key] ?: 0L
                        ts > remoteTs
                    }

                    // 1) Применяем объединённое состояние локально сразу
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
                            diaryNotes = mergedDiary,
                            deletedRecords = mergedTombstones,
                            selectedFieldId = current.selectedFieldId
                                ?.takeIf { id -> mergedFields.any { it.id == id } }
                                ?: mergedFields.firstOrNull()?.id,
                            isLoading = false
                        )
                    }

                    // Отменяем напоминания для удалённых задач и планируем для актуальных
                    val aliveTaskIds = mergedTasks.map { it.id }.toSet()
                    currentSnapshot.plannerTasks.filterNot { it.id in aliveTaskIds }.forEach {
                        TaskReminderScheduler.cancel(getApplication(), it.id)
                    }
                    mergedTasks.forEach { task ->
                        val plotName = mergedFields.firstOrNull { it.id == task.fieldId }?.name
                        TaskReminderScheduler.schedule(getApplication(), task, plotName)
                    }

                    // 2) Двусторонняя отправка: досылаем в облако локально удалённые (tombstones) и новые/более свежие записи
                    var pushFailed = 0
                    cloudMutex.withLock {
                        tombstonesToPush.forEach { (key, ts) ->
                            val sep = key.indexOf(':')
                            if (sep > 0) {
                                val col = key.substring(0, sep)
                                val id = key.substring(sep + 1)
                                gardenRepository.deleteDocument(uid, col, id, ts)
                                    .onFailure { pushFailed++ }
                            }
                        }
                        pushFields.forEach { gardenRepository.saveField(uid, it).onFailure { pushFailed++ } }
                        pushIrr.forEach { gardenRepository.saveIrrigation(uid, it).onFailure { pushFailed++ } }
                        pushWorks.forEach { gardenRepository.saveWork(uid, it).onFailure { pushFailed++ } }
                        pushTreats.forEach { gardenRepository.saveTreatment(uid, it).onFailure { pushFailed++ } }
                        pushOthers.forEach { gardenRepository.saveOtherExpense(uid, it).onFailure { pushFailed++ } }
                        pushHarvest.forEach { gardenRepository.saveHarvestSale(uid, it).onFailure { pushFailed++ } }
                        pushTasks.forEach { gardenRepository.saveTask(uid, it).onFailure { pushFailed++ } }
                        pushFeed.forEach { gardenRepository.saveFeed(uid, it).onFailure { pushFailed++ } }
                        pushVet.forEach { gardenRepository.saveVet(uid, it).onFailure { pushFailed++ } }
                        pushProducts.forEach { gardenRepository.saveProduct(uid, it).onFailure { pushFailed++ } }
                        pushDiary.forEach { gardenRepository.saveDiaryNote(uid, it).onFailure { pushFailed++ } }
                    }

                    _uiState.update {
                        it.copy(
                            isCloudConnected = pushFailed == 0,
                            errorMessage = if (pushFailed > 0) {
                                "Часть локальных изменений ($pushFailed) не отправлена в облако. Они останутся на телефоне и отправятся при следующей синхронизации."
                            } else {
                                it.errorMessage
                            }
                        )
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
            } finally {
                _uiState.update { it.copy(isLoading = false, isSyncing = false) }
            }
        }
    }

    private fun <T> mergeByUpdatedAt(
        local: List<T>,
        remote: List<T>,
        idOf: (T) -> String,
        updatedAtOf: (T) -> Long
    ): List<T> {
        val merged = LinkedHashMap<String, T>()
        local.forEach { merged[idOf(it)] = it }
        remote.forEach { item ->
            val id = idOf(item)
            val existing = merged[id]
            if (existing == null || updatedAtOf(item) >= updatedAtOf(existing)) {
                merged[id] = item
            }
        }
        return merged.values.toList()
    }

    private fun launchCloudWrite(errorLabel: String, action: suspend () -> Result<*>) {
        if (!gardenRepository.isCloudAvailable) return
        viewModelScope.launch {
            cloudMutex.withLock {
                action().onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isCloudConnected = false,
                            errorMessage = "$errorLabel: ${err.message ?: "нет связи"}"
                        )
                    }
                }
            }
        }
    }

    private fun hasAnyData(s: LocalGardenSnapshot): Boolean =
        s.fields.isNotEmpty() || s.irrigation.isNotEmpty() || s.works.isNotEmpty() ||
            s.treatments.isNotEmpty() || s.otherExpenses.isNotEmpty() ||
            s.harvestSales.isNotEmpty() || s.tasks.isNotEmpty() || s.feedRecords.isNotEmpty() ||
            s.vetRecords.isNotEmpty() || s.productRecords.isNotEmpty() || s.diaryNotes.isNotEmpty()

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

                    cloudMutex.withLock {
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
                    }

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
        snapshotGeneration.incrementAndGet()
        _uiState.value = GardenUiState(
            isSignedIn = false,
            isGuestMode = false,
            trialDaysLeft = trialState.first,
            trialExpired = trialState.second,
            userEmail = null,
            isCloudConnected = false
        )
        viewModelScope.launch(Dispatchers.IO) {
            val clearResult = storageMutex.withLock {
                localStorage.clear()
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                clearResult.onFailure { err ->
                    _uiState.update {
                        it.copy(errorMessage = err.message ?: "Не удалось полностью очистить локальные файлы.")
                    }
                }
                onDone()
            }
        }
    }

    fun deleteAccount(onDone: () -> Unit) {
        val uid = authRepository.currentUserId ?: return
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val dataDeleteResult = cloudMutex.withLock { gardenRepository.deleteAllUserData(uid) }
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
                    accessRepository.clearLocalCache(uid)
                    _uiState.value.plannerTasks.forEach { TaskReminderScheduler.cancel(getApplication(), it.id) }
                    snapshotGeneration.incrementAndGet()
                    val clearResult = storageMutex.withLock {
                        localStorage.clear()
                    }
                    _uiState.value = GardenUiState(
                        isSignedIn = false,
                        userEmail = null,
                        isCloudConnected = false,
                        errorMessage = clearResult.exceptionOrNull()?.message
                    )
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
            diaryNotes = state.diaryNotes,
            deletedRecords = state.deletedRecords
        )
        val generation = snapshotGeneration.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
            storageMutex.withLock {
                if (generation < snapshotGeneration.get()) return@withLock
                runCatching { localStorage.save(snapshot) }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(errorMessage = "Не удалось сохранить данные на телефон: ${err.message ?: "ошибка памяти"}")
                        }
                    }
            }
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

    /**
     * Блокирует создание, изменение и удаление записей хозяйства в режиме READ_ONLY,
     * при этом просмотр, экспорт отчётов и удаление аккаунта остаются доступны.
     */
    private fun ensureCanEdit(): Boolean {
        if (_uiState.value.isReadOnly) {
            _uiState.update {
                it.copy(
                    showPurchaseDialog = true,
                    errorMessage = "Режим только просмотра: продлите доступ, чтобы изменять записи."
                )
            }
            return false
        }
        return true
    }

    // --- Поля ---
    fun createField(name: String, areaHectares: Double?, treeCount: Int?, farmType: FarmType = FarmType.ORCHARD) {
        if (!ensureCanEdit()) return
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Введите название участка.") }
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
            launchCloudWrite("Объект сохранён локально, но не отправлен в облако") { gardenRepository.saveField(uid, newField) }
        }
    }

    fun selectField(fieldId: String) {
        _uiState.update { it.copy(selectedFieldId = fieldId) }
    }

    fun updateField(fieldId: String, name: String, areaHectares: Double?, treeCount: Int?) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Изменения объекта сохранены локально, но не отправлены в облако") { gardenRepository.saveField(uid, target) }
        }
    }

    fun deleteField(fieldId: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        _uiState.value.plannerTasks.filter { it.fieldId == fieldId }.forEach {
            TaskReminderScheduler.cancel(getApplication(), it.id)
        }
        updateAndPersist { state ->
            val newTombstones = state.deletedRecords.toMutableMap()
            newTombstones[tombstoneKey("fields", fieldId)] = now
            state.irrigationRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("irrigation", it.id)] = now }
            state.workRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("works", it.id)] = now }
            state.treatmentRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("treatments", it.id)] = now }
            state.otherExpenseRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("other_expenses", it.id)] = now }
            state.harvestRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("sales", it.id)] = now }
            state.plannerTasks.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("tasks", it.id)] = now }
            state.feedRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("feed_records", it.id)] = now }
            state.vetRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("vet_records", it.id)] = now }
            state.productRecords.filter { it.fieldId == fieldId }.forEach { newTombstones[tombstoneKey("product_records", it.id)] = now }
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
                deletedRecords = newTombstones,
                selectedFieldId = if (state.selectedFieldId == fieldId) {
                    updatedFields.firstOrNull()?.id
                } else {
                    state.selectedFieldId
                }
            )
        }

        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable) {
            launchCloudWrite("Объект удалён локально, но не удалён из облака") {
                gardenRepository.deleteFieldAndRecords(uid, fieldId, now)
            }
        }
    }

    // --- 5.1. Полив (без лимита) ---
    fun saveIrrigation(record: IrrigationRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Полив сохранён локально, но не отправлен в облако") { gardenRepository.saveIrrigation(uid, saved) }
        }
    }

    fun deleteIrrigation(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                irrigationRecords = state.irrigationRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("irrigation", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись полива удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "irrigation", id, now) }
        }
    }

    // --- 5.2. Работы (без лимита) ---
    fun saveWork(record: WorkRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Работа сохранена локально, но не отправлена в облако") { gardenRepository.saveWork(uid, saved) }
        }
    }

    fun deleteWork(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                workRecords = state.workRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("works", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись работы удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "works", id, now) }
        }
    }

    // --- 5.3. Защита и удобрения (без лимита) ---
    fun saveTreatment(record: TreatmentFertilizerRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Обработка сохранена локально, но не отправлена в облако") { gardenRepository.saveTreatment(uid, saved) }
        }
    }

    fun deleteTreatment(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                treatmentRecords = state.treatmentRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("treatments", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись обработки удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "treatments", id, now) }
        }
    }

    // --- Прочие расходы ---
    fun saveOtherExpense(record: OtherExpenseRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Расход сохранён локально, но не отправлен в облако") { gardenRepository.saveOtherExpense(uid, saved) }
        }
    }

    fun deleteOtherExpense(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                otherExpenseRecords = state.otherExpenseRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("other_expenses", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись расхода удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "other_expenses", id, now) }
        }
    }

    // --- 5.4. Урожай (продажи) ---
    fun saveHarvest(record: HarvestSaleRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Урожай сохранён локально, но не отправлен в облако") { gardenRepository.saveHarvestSale(uid, saved) }
        }
    }

    fun deleteHarvest(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                harvestRecords = state.harvestRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("sales", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись урожая удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "sales", id, now) }
        }
    }

    // --- 5.6. Планировщик (без лимита) ---
    fun saveTask(task: PlannerTask) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("План сохранён локально, но не отправлен в облако") { gardenRepository.saveTask(uid, saved) }
        }
    }

    fun toggleTaskCompleted(id: String) {
        if (!ensureCanEdit()) return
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
                launchCloudWrite("Статус плана сохранён локально, но не отправлен в облако") { gardenRepository.saveTask(uid, task) }
            }
        }
    }

    fun deleteTask(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        TaskReminderScheduler.cancel(getApplication(), id)
        updateAndPersist { state ->
            state.copy(
                plannerTasks = state.plannerTasks.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("tasks", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("План удалён локально, но не удалён из облака") { gardenRepository.deleteDocument(uid, "tasks", id, now) }
        }
    }

    // --- Ферма: Корма ---
    fun saveFeed(record: FeedRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Корм сохранён локально, но не отправлен в облако") { gardenRepository.saveFeed(uid, finalRecord) }
        }
    }

    fun deleteFeed(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                feedRecords = state.feedRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("feed_records", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись корма удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "feed_records", id, now) }
        }
    }

    // --- Ферма: Ветеринария ---
    fun saveVet(record: VetRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Запись ветеринарии сохранена локально, но не отправлена в облако") { gardenRepository.saveVet(uid, finalRecord) }
        }
    }

    fun deleteVet(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                vetRecords = state.vetRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("vet_records", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись ветеринарии удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "vet_records", id, now) }
        }
    }

    // --- Ферма: Продукция ---
    fun saveProduct(record: ProductRecord) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Продукция сохранена локально, но не отправлена в облако") { gardenRepository.saveProduct(uid, finalRecord) }
        }
    }

    fun deleteProduct(id: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                productRecords = state.productRecords.filterNot { it.id == id },
                deletedRecords = state.deletedRecords + (tombstoneKey("product_records", id) to now)
            )
        }
        authRepository.currentUserId?.let { uid ->
            launchCloudWrite("Запись продукции удалена локально, но не удалена из облака") { gardenRepository.deleteDocument(uid, "product_records", id, now) }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    // ==================== Дневник наблюдений (только для авторизованных) ====================

    fun saveDiaryNote(dateEpochDay: Long, title: String, text: String, existingId: String? = null) {
        if (!ensureCanEdit()) return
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
            launchCloudWrite("Заметка сохранена локально, но не отправлена в облако") {
                gardenRepository.saveDiaryNote(uid, note)
            }
        }
    }

    fun deleteDiaryNote(noteId: String) {
        if (!ensureCanEdit()) return
        val now = System.currentTimeMillis()
        updateAndPersist { state ->
            state.copy(
                diaryNotes = state.diaryNotes.filterNot { it.id == noteId },
                deletedRecords = state.deletedRecords + (tombstoneKey("diary_notes", noteId) to now)
            )
        }
        val uid = authRepository.currentUserId
        if (uid != null && gardenRepository.isCloudAvailable && !_uiState.value.isGuestMode) {
            launchCloudWrite("Заметка удалена локально, но не удалена из облака") {
                gardenRepository.deleteDocument(uid, "diary_notes", noteId, now)
            }
        }
    }
}

private const val KEY_TRIAL_START_MS = "trial_start_ms"
private const val KEY_GUEST_ACTIVE = "guest_active"
private const val TRIAL_DAYS = 7
private const val DAY_MS = 24L * 60L * 60L * 1000L
