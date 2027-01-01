package com.adilfarm.app.ui.viewmodel

import android.app.Application
import android.app.Activity
import android.util.Log
import com.adilfarm.app.data.billing.AccessRepository
import com.adilfarm.app.data.billing.PlayBillingManager
import com.adilfarm.app.domain.model.AccessState
import com.adilfarm.app.domain.model.AccessStatus
import com.android.billingclient.api.Purchase
import com.google.firebase.functions.FirebaseFunctionsException
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adilfarm.app.data.local.LocalGardenSnapshot
import com.adilfarm.app.data.local.LocalGardenStorage
import com.adilfarm.app.data.local.LocalLoadResult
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
import com.adilfarm.app.ui.i18n.AppLanguage
import com.adilfarm.app.ui.i18n.LanguageManager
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
    val isBillingBusy: Boolean = false,
    val isLocalStorageBlocked: Boolean = false,
    val isLocalStorageCorrupted: Boolean = false
) {
    val isReadOnly: Boolean
        get() = isLocalStorageBlocked || (isSignedIn && !accessState.canEditData()) || (!isSignedIn && trialExpired)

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
    private val accessMutex = Mutex()
    private val snapshotGeneration = AtomicLong(0L)
    private val sessionGeneration = AtomicLong(0L)
    @Volatile
    private var localStorageBlocked: Boolean = false
    @Volatile
    private var localStorageCorrupted: Boolean = false

    private fun isSessionActive(uid: String, sessionGen: Long): Boolean {
        return !isLocalStorageBlocked() &&
            authRepository.currentUserId == uid &&
            sessionGeneration.get() == sessionGen
    }

    private fun setLocalStorageBlocked(blocked: Boolean) {
        localStorageBlocked = blocked
        _uiState.update { it.copy(isLocalStorageBlocked = blocked) }
    }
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
        val uid = authRepository.currentUserId
        val pendingClear = trialPrefs.getBoolean(KEY_PENDING_LOCAL_CLEAR, false)
        val pendingOp = trialPrefs.getString(KEY_PENDING_CLEAR_OP, "").orEmpty()
        val pendingUid = trialPrefs.getString(KEY_PENDING_CLEAR_UID, "").orEmpty()
        var initWarning: String? = null
        val snapshot = if (pendingClear) {
            val sameAccountUnresolvedDelete =
                uid != null && pendingOp == OP_DELETE_ACCOUNT && pendingUid == uid
            if (sameAccountUnresolvedDelete) {
                // Сервер мог отклонить удаление, но снять маркер не удалось — сохраняем локальные данные
                // этого же аккаунта изолированно в режиме только чтения до разрешения состояния.
                setLocalStorageBlocked(true)
                initWarning = billingText(
                    "Обнаружена незавершённая попытка удаления аккаунта. Ваши локальные данные сохранены, но редактирование и синхронизация временно заблокированы.",
                    "Հայտնաբերվել է հաշվի ջնջման անավարտ փորձ։ Ձեր տեղական տվյալները պահպանված են, բայց խմբագրումն ու սինխրոնացումը ժամանակավորապես արգելափակված են։"
                )
                when (val loadRes = localStorage.loadResult()) {
                    is LocalLoadResult.Success -> loadRes.snapshot
                    LocalLoadResult.Empty -> LocalGardenSnapshot()
                    is LocalLoadResult.Corrupted -> {
                        localStorageCorrupted = true
                        setLocalStorageBlocked(true)
                        Log.e("GardenViewModel", "Corrupted local storage files detected (unresolved delete)", loadRes.cause)
                        initWarning = billingText(
                            "Обнаружено повреждение локального файла данных. Файлы сохранены без перезаписи; редактирование и синхронизация заблокированы до восстановления или выхода из аккаунта.",
                            "Հայտնաբերվել է տեղական տվյալների ֆայլի վնասում։ Ֆայլերը պահպանված են առանց վերագրելու․ խմբագրումն ու սինխրոնացումը արգելափակված են մինչև վերականգնումը կամ հաշվից դուրս գալը։"
                        )
                        LocalGardenSnapshot()
                    }
                }
            } else {
                val cleared = localStorage.clear().isSuccess
                val markerCleared = if (cleared) clearPendingLocalClear() else false
                if (!cleared || !markerCleared) {
                    setLocalStorageBlocked(true)
                    initWarning = billingText(
                        "Не удалось завершить очистку локальных данных предыдущего аккаунта. Синхронизация и редактирование приостановлены.",
                        "Չհաջողվեց ավարտել նախորդ հաշվի տեղական տվյալների մաքրումը։ Սինխրոնացումն ու խմբագրումը դադարեցված են։"
                    )
                }
                LocalGardenSnapshot()
            }
        } else {
            when (val loadRes = localStorage.loadResult()) {
                is LocalLoadResult.Success -> loadRes.snapshot
                LocalLoadResult.Empty -> LocalGardenSnapshot()
                is LocalLoadResult.Corrupted -> {
                    localStorageCorrupted = true
                    setLocalStorageBlocked(true)
                    Log.e("GardenViewModel", "Corrupted local storage files detected", loadRes.cause)
                    initWarning = billingText(
                        "Не удалось прочитать локальные данные — файлы повреждены. Они сохранены без перезаписи; запись и синхронизация заблокированы, чтобы не потерять данные.",
                        "Չհաջողվեց կարդալ տեղական տվյալները՝ ֆայլերը վնասված են։ Դրանք պահպանված են առանց վերագրելու․ գրանցումն ու սինխրոնացումը արգելափակված են՝ տվյալները չկորցնելու համար։"
                    )
                    LocalGardenSnapshot()
                }
            }
        }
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
                isCloudConnected = gardenRepository.isCloudAvailable && uid != null,
                isLocalStorageBlocked = localStorageBlocked,
                isLocalStorageCorrupted = localStorageCorrupted,
                errorMessage = initWarning ?: it.errorMessage
            )
        }
        observeBilling()
        if (uid != null) {
            _uiState.update { it.copy(accessState = accessRepository.loadCachedState(uid)) }
            refreshAccess(
                uid = uid,
                syncAfterIfWritable = true,
                checkPlayPurchasesIfReadOnly = true
            )
        }
    }

    private fun billingText(ru: String, hy: String): String {
        val lang = LanguageManager.getSavedLanguage(getApplication())
        return if (lang == AppLanguage.HY) hy else ru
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
                            if (updated.canSyncWritesToCloud() && gardenRepository.isCloudAvailable) {
                                syncFromCloud(uid)
                            }
                        }.onFailure { err ->
                            _uiState.update {
                                it.copy(
                                    isBillingBusy = false,
                                    errorMessage = billingText(
                                        "Не удалось подтвердить покупку: ${err.localizedMessage ?: "ошибка сервера"}",
                                        "Չհաջողվեց հաստատել գնումը՝ ${err.localizedMessage ?: "սերվերի սխալ"}"
                                    )
                                )
                            }
                        }
                    }
                    is PlayBillingManager.BillingEvent.PurchasePending -> {
                        _uiState.update {
                            it.copy(
                                isBillingBusy = false,
                                errorMessage = billingText(
                                    "Платёж обрабатывается Google Play. Доступ откроется после подтверждения.",
                                    "Վճարումը մշակվում է Google Play-ում։ Մուտքը կբացվի հաստատումից հետո։"
                                )
                            )
                        }
                    }
                    PlayBillingManager.BillingEvent.UserCanceled -> {
                        _uiState.update { it.copy(isBillingBusy = false) }
                    }
                    is PlayBillingManager.BillingEvent.Error -> {
                        Log.w("GardenViewModel", "Play Billing error: ${event.message}")
                        _uiState.update {
                            it.copy(
                                isBillingBusy = false,
                                errorMessage = billingText(
                                    "Не удалось связаться с Google Play. Попробуйте позже.",
                                    "Չհաջողվեց կապ հաստատել Google Play-ի հետ։ Փորձեք ավելի ուշ։"
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun refreshAccess(
        uid: String? = authRepository.currentUserId,
        syncAfterIfWritable: Boolean = false,
        checkPlayPurchasesIfReadOnly: Boolean = false
    ) {
        val targetUid = uid ?: return
        viewModelScope.launch {
            val previousAccess = _uiState.value.accessState
            val fresh = accessMutex.withLock {
                accessRepository.refreshAccessFromServer(targetUid)
            }
            if (authRepository.currentUserId != targetUid) return@launch
            _uiState.update {
                it.copy(
                    accessState = fresh,
                    showSevenDayReminderDialog = fresh.shouldShowSevenDayReminder()
                )
            }
            val shouldSync = fresh.canSyncWritesToCloud() &&
                gardenRepository.isCloudAvailable &&
                (syncAfterIfWritable || !previousAccess.canSyncWritesToCloud())
            if (shouldSync) {
                syncFromCloud(targetUid)
            } else if (checkPlayPurchasesIfReadOnly && fresh.status == AccessStatus.READ_ONLY) {
                silentlyCheckPlayPurchases(targetUid)
            }
        }
    }

    fun onAppResumed() {
        val uid = authRepository.currentUserId
        if (uid == null) {
            val (daysLeft, expired) = computeTrialState()
            if (expired) {
                trialPrefs.edit().putBoolean(KEY_GUEST_ACTIVE, false).apply()
            }
            _uiState.update {
                it.copy(
                    trialDaysLeft = daysLeft,
                    trialExpired = expired,
                    isGuestMode = if (expired) false else it.isGuestMode
                )
            }
            return
        }
        refreshAccess(
            uid = uid,
            syncAfterIfWritable = false,
            checkPlayPurchasesIfReadOnly = true
        )
    }

    private fun silentlyCheckPlayPurchases(uid: String) {
        val pkg = getApplication<Application>().packageName
        viewModelScope.launch {
            val result = playBillingManager.queryActivePurchases()
            if (result !is PlayBillingManager.QueryPurchasesResult.Success) return@launch
            val active = result.purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            if (active.isEmpty()) return@launch
            var latestState: AccessState? = null
            for (purchase in active) {
                val res = accessMutex.withLock {
                    accessRepository.restorePurchase(uid, purchase.purchaseToken, pkg)
                }
                res.onSuccess { latestState = it }
            }
            val updated = latestState ?: return@launch
            if (authRepository.currentUserId != uid) return@launch
            _uiState.update {
                it.copy(
                    accessState = updated,
                    showPurchaseDialog = false
                )
            }
            if (updated.canSyncWritesToCloud() && gardenRepository.isCloudAvailable) {
                syncFromCloud(uid)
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
            _uiState.update {
                it.copy(
                    errorMessage = billingText(
                        "Сначала войдите в аккаунт Google.",
                        "Նախ մուտք գործեք Google հաշիվ։"
                    )
                )
            }
            return
        }
        val obfuscatedId = AccessRepository.computeObfuscatedAccountId(uid)
        val launched = playBillingManager.launchAnnualPurchase(activity, obfuscatedId)
        if (!launched) {
            _uiState.update {
                it.copy(
                    errorMessage = billingText(
                        "Не удалось открыть оплату Google Play. Попробуйте позже.",
                        "Չհաջողվեց բացել Google Play վճարումը։ Փորձեք ավելի ուշ։"
                    )
                )
            }
        }
    }

    fun restorePurchases() {
        val uid = authRepository.currentUserId ?: run {
            _uiState.update {
                it.copy(
                    errorMessage = billingText(
                        "Сначала войдите в аккаунт Google.",
                        "Նախ մուտք գործեք Google հաշիվ։"
                    )
                )
            }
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
                                errorMessage = billingText(
                                    "Активная покупка в Google Play не найдена.",
                                    "Google Play-ում ակտիվ գնում չի գտնվել։"
                                )
                            )
                        }
                        return@launch
                    }
                    var latestState: AccessState? = null
                    var lastError: Throwable? = null
                    for (purchase in active) {
                        val res = accessMutex.withLock {
                            accessRepository.restorePurchase(uid, purchase.purchaseToken, pkg)
                        }
                        res.onSuccess { latestState = it }.onFailure { lastError = it }
                    }
                    if (latestState != null) {
                        val restored = latestState!!
                        _uiState.update {
                            it.copy(
                                accessState = restored,
                                isBillingBusy = false,
                                showPurchaseDialog = false
                            )
                        }
                        if (restored.canSyncWritesToCloud() && gardenRepository.isCloudAvailable) {
                            syncFromCloud(uid)
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isBillingBusy = false,
                                errorMessage = billingText(
                                    "Не удалось восстановить покупку: ${lastError?.localizedMessage ?: "ошибка сервера"}",
                                    "Չհաջողվեց վերականգնել գնումը՝ ${lastError?.localizedMessage ?: "սերվերի սխալ"}"
                                )
                            )
                        }
                    }
                }
                is PlayBillingManager.QueryPurchasesResult.Error -> {
                    Log.w("GardenViewModel", "QueryPurchases error: ${result.debugMessage}")
                    _uiState.update {
                        it.copy(
                            isBillingBusy = false,
                            errorMessage = billingText(
                                "Не удалось проверить покупки в Google Play. Попробуйте позже.",
                                "Չհաջողվեց ստուգել գնումները Google Play-ում։ Փորձեք ավելի ուշ։"
                            )
                        )
                    }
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
                    sessionGeneration.incrementAndGet()
                    trialPrefs.edit().putBoolean(KEY_GUEST_ACTIVE, false).apply()
                    val freshAccess = accessMutex.withLock {
                        accessRepository.refreshAccessFromServer(uid)
                    }
                    _uiState.update {
                        it.copy(
                            isSignedIn = true,
                            isGuestMode = false,
                            userEmail = user.email,
                            isAuthLoading = false,
                            authError = null,
                            isCloudConnected = gardenRepository.isCloudAvailable,
                            accessState = freshAccess,
                            showSevenDayReminderDialog = freshAccess.shouldShowSevenDayReminder()
                        )
                    }
                    val cleanForNewAccount = ensureLocalStorageClean()
                    if (!cleanForNewAccount) {
                        _uiState.update {
                            it.copy(
                                errorMessage = billingText(
                                    "Синхронизация приостановлена: не удалось очистить локальные данные предыдущего аккаунта.",
                                    "Սինխրոնացումը դադարեցված է՝ չհաջողվեց մաքրել նախորդ հաշվի տեղական տվյալները։"
                                )
                            )
                        }
                    } else if (freshAccess.canSyncWritesToCloud()) {
                        if (localSnapshot != null && hasAnyData(localSnapshot)) {
                            mergeAndSyncGuestData(uid, localSnapshot)
                        } else {
                            syncFromCloud(uid)
                        }
                    } else if (freshAccess.status == AccessStatus.READ_ONLY) {
                        silentlyCheckPlayPurchases(uid)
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

    private fun setPendingLocalClear(op: String, uid: String): Boolean {
        val saved = trialPrefs.edit()
            .putBoolean(KEY_GUEST_ACTIVE, false)
            .putBoolean(KEY_PENDING_LOCAL_CLEAR, true)
            .putString(KEY_PENDING_CLEAR_OP, op)
            .putString(KEY_PENDING_CLEAR_UID, uid)
            .commit()
        if (saved) {
            setLocalStorageBlocked(true)
        }
        return saved
    }

    private fun clearPendingLocalClear(): Boolean {
        val cleared = trialPrefs.edit()
            .putBoolean(KEY_PENDING_LOCAL_CLEAR, false)
            .remove(KEY_PENDING_CLEAR_OP)
            .remove(KEY_PENDING_CLEAR_UID)
            .commit()
        setLocalStorageBlocked(!cleared)
        return cleared
    }

    private fun isLocalStorageBlocked(): Boolean {
        return localStorageBlocked || trialPrefs.getBoolean(KEY_PENDING_LOCAL_CLEAR, false)
    }

    private fun isDefiniteDeleteRefusal(err: Throwable): Boolean {
        return err is FirebaseFunctionsException && when (err.code) {
            FirebaseFunctionsException.Code.UNAUTHENTICATED,
            FirebaseFunctionsException.Code.PERMISSION_DENIED,
            FirebaseFunctionsException.Code.INVALID_ARGUMENT,
            FirebaseFunctionsException.Code.FAILED_PRECONDITION -> true
            else -> false
        }
    }

    private suspend fun ensureLocalStorageClean(): Boolean {
        if (localStorageCorrupted) return false
        if (!isLocalStorageBlocked()) return true
        val uid = authRepository.currentUserId
        val pendingOp = trialPrefs.getString(KEY_PENDING_CLEAR_OP, "").orEmpty()
        val pendingUid = trialPrefs.getString(KEY_PENDING_CLEAR_UID, "").orEmpty()
        if (uid != null && pendingOp == OP_DELETE_ACCOUNT && pendingUid == uid) {
            // Не уничтожаем локальные данные действующего аккаунта автоматически при неразрешённой попытке удаления.
            return false
        }
        val clearResult = storageMutex.withLock { localStorage.clear() }
        return if (clearResult.isSuccess) {
            clearPendingLocalClear()
        } else {
            setLocalStorageBlocked(true)
            false
        }
    }

    fun syncFromCloud(uid: String? = authRepository.currentUserId) {
        if (uid == null || !gardenRepository.isCloudAvailable || _uiState.value.isSyncing) return
        if (!_uiState.value.accessState.canSyncWritesToCloud()) return
        if (isLocalStorageBlocked()) {
            viewModelScope.launch {
                if (ensureLocalStorageClean()) {
                    syncFromCloud(uid)
                } else {
                    _uiState.update {
                        it.copy(
                            errorMessage = if (localStorageCorrupted) {
                                billingText(
                                    "Синхронизация заблокирована: локальные файлы данных повреждены и сохранены без перезаписи.",
                                    "Սինխրոնացումն արգելափակված է՝ տեղական տվյալների ֆայլերը վնասված են և պահպանված են առանց վերագրելու։"
                                )
                            } else {
                                billingText(
                                    "Синхронизация приостановлена: не удалось очистить локальные данные предыдущего аккаунта.",
                                    "Սինխրոնացումը դադարեցված է՝ չհաջողվեց մաքրել նախորդ հաշվի տեղական տվյալները։"
                                )
                            }
                        )
                    }
                }
            }
            return
        }
        val sessionGen = sessionGeneration.get()
        viewModelScope.launch {
            if (!isSessionActive(uid, sessionGen)) return@launch
            _uiState.update { it.copy(isLoading = true, isSyncing = true) }
            try {
            gardenRepository.loadAllUserData(uid)
                .onSuccess { remote ->
                    if (!isSessionActive(uid, sessionGen)) return@onSuccess
                    var previousTasks = emptyList<PlannerTask>()
                    var mergedFieldsResult = emptyList<Field>()
                    var mergedTasksResult = emptyList<PlannerTask>()
                    var pushFields = emptyList<Field>()
                    var pushIrr = emptyList<IrrigationRecord>()
                    var pushWorks = emptyList<WorkRecord>()
                    var pushTreats = emptyList<TreatmentFertilizerRecord>()
                    var pushOthers = emptyList<OtherExpenseRecord>()
                    var pushHarvest = emptyList<HarvestSaleRecord>()
                    var pushTasks = emptyList<PlannerTask>()
                    var pushFeed = emptyList<FeedRecord>()
                    var pushVet = emptyList<VetRecord>()
                    var pushProducts = emptyList<ProductRecord>()
                    var pushDiary = emptyList<DiaryNote>()
                    var tombstonesToPush = emptyMap<String, Long>()

                    // 1) Атомарно объединяем свежие локальные данные с облаком (защита от перезаписи параллельных правок)
                    var applied = false
                    updateAndPersist { current ->
                        if (!isSessionActive(uid, sessionGen)) return@updateAndPersist current
                        applied = true
                        previousTasks = current.plannerTasks
                        val mergedTombstones = LinkedHashMap<String, Long>()
                        current.deletedRecords.forEach { (k, ts) -> mergedTombstones[k] = ts }
                        remote.deletedRecords.forEach { (k, ts) ->
                            val prev = mergedTombstones[k] ?: 0L
                            if (ts > prev) mergedTombstones[k] = ts
                        }

                        val (mergedFields, pFields) = mergeCollectionWithTombstones("fields", current.fields, remote.fields, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedIrr, pIrr) = mergeCollectionWithTombstones("irrigation", current.irrigationRecords, remote.irrigation, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedWorks, pWorks) = mergeCollectionWithTombstones("works", current.workRecords, remote.works, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedTreats, pTreats) = mergeCollectionWithTombstones("treatments", current.treatmentRecords, remote.treatments, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedOthers, pOthers) = mergeCollectionWithTombstones("other_expenses", current.otherExpenseRecords, remote.otherExpenses, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedHarvest, pHarvest) = mergeCollectionWithTombstones("sales", current.harvestRecords, remote.harvestSales, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedTasks, pTasks) = mergeCollectionWithTombstones("tasks", current.plannerTasks, remote.tasks, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedFeed, pFeed) = mergeCollectionWithTombstones("feed_records", current.feedRecords, remote.feedRecords, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedVet, pVet) = mergeCollectionWithTombstones("vet_records", current.vetRecords, remote.vetRecords, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedProducts, pProducts) = mergeCollectionWithTombstones("product_records", current.productRecords, remote.productRecords, mergedTombstones, { it.id }, { it.updatedAt })
                        val (mergedDiary, pDiary) = mergeCollectionWithTombstones("diary_notes", current.diaryNotes, remote.diaryNotes, mergedTombstones, { it.id }, { it.updatedAt })

                        mergedFieldsResult = mergedFields
                        mergedTasksResult = mergedTasks
                        pushFields = pFields
                        pushIrr = pIrr
                        pushWorks = pWorks
                        pushTreats = pTreats
                        pushOthers = pOthers
                        pushHarvest = pHarvest
                        pushTasks = pTasks
                        pushFeed = pFeed
                        pushVet = pVet
                        pushProducts = pProducts
                        pushDiary = pDiary
                        tombstonesToPush = mergedTombstones.filter { (key, ts) ->
                            val remoteTs = remote.deletedRecords[key] ?: 0L
                            ts > remoteTs
                        }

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

                    if (!applied || !isSessionActive(uid, sessionGen)) return@onSuccess

                    // Отменяем напоминания для удалённых задач и планируем для актуальных
                    val aliveTaskIds = mergedTasksResult.map { it.id }.toSet()
                    previousTasks.filterNot { it.id in aliveTaskIds }.forEach {
                        TaskReminderScheduler.cancel(getApplication(), it.id)
                    }
                    mergedTasksResult.forEach { task ->
                        val plotName = mergedFieldsResult.firstOrNull { it.id == task.fieldId }?.name
                        TaskReminderScheduler.schedule(getApplication(), task, plotName)
                    }

                    // 2) Двусторонняя отправка: досылаем в облако локально удалённые (tombstones) и новые/более свежие записи
                    var pushFailed = 0
                    cloudMutex.withLock {
                        if (!isSessionActive(uid, sessionGen)) return@withLock
                        tombstonesToPush.forEach { (key, ts) ->
                            if (!isSessionActive(uid, sessionGen)) return@withLock
                            val sep = key.indexOf(':')
                            if (sep > 0) {
                                val col = key.substring(0, sep)
                                val id = key.substring(sep + 1)
                                gardenRepository.deleteDocument(uid, col, id, ts)
                                    .onFailure { pushFailed++ }
                            }
                        }
                        pushFields.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveField(uid, it).onFailure { pushFailed++ } }
                        pushIrr.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveIrrigation(uid, it).onFailure { pushFailed++ } }
                        pushWorks.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveWork(uid, it).onFailure { pushFailed++ } }
                        pushTreats.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveTreatment(uid, it).onFailure { pushFailed++ } }
                        pushOthers.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveOtherExpense(uid, it).onFailure { pushFailed++ } }
                        pushHarvest.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveHarvestSale(uid, it).onFailure { pushFailed++ } }
                        pushTasks.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveTask(uid, it).onFailure { pushFailed++ } }
                        pushFeed.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveFeed(uid, it).onFailure { pushFailed++ } }
                        pushVet.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveVet(uid, it).onFailure { pushFailed++ } }
                        pushProducts.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveProduct(uid, it).onFailure { pushFailed++ } }
                        pushDiary.forEach { if (!isSessionActive(uid, sessionGen)) return@withLock; gardenRepository.saveDiaryNote(uid, it).onFailure { pushFailed++ } }
                    }

                    if (!isSessionActive(uid, sessionGen)) return@onSuccess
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
                    if (!isSessionActive(uid, sessionGen)) return@onFailure
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isCloudConnected = false,
                            errorMessage = "Ошибка загрузки из облака: ${err.message ?: "нет связи"}"
                        )
                    }
                }
            } finally {
                if (isSessionActive(uid, sessionGen)) {
                    _uiState.update { it.copy(isLoading = false, isSyncing = false) }
                }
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
        val uid = authRepository.currentUserId ?: return
        if (!gardenRepository.isCloudAvailable) return
        if (isLocalStorageBlocked()) return
        if (!_uiState.value.accessState.canSyncWritesToCloud()) return
        val sessionGen = sessionGeneration.get()
        viewModelScope.launch {
            cloudMutex.withLock {
                if (!isSessionActive(uid, sessionGen)) return@withLock
                action().onFailure { err ->
                    if (!isSessionActive(uid, sessionGen)) return@onFailure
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
        if (isLocalStorageBlocked()) return
        if (!_uiState.value.accessState.canSyncWritesToCloud()) return
        val sessionGen = sessionGeneration.get()
        viewModelScope.launch {
            if (!isSessionActive(uid, sessionGen)) return@launch
            _uiState.update { it.copy(isLoading = true) }
            gardenRepository.loadAllUserData(uid)
                .onSuccess { remote ->
                    if (!isSessionActive(uid, sessionGen)) return@onSuccess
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
                            if (!isSessionActive(uid, sessionGen)) return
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

                    if (!isSessionActive(uid, sessionGen)) return@onSuccess
                    updateAndPersist { current ->
                        if (!isSessionActive(uid, sessionGen)) return@updateAndPersist current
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
                    if (!isSessionActive(uid, sessionGen)) return@onFailure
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
        val markerSaved = setPendingLocalClear(OP_SIGN_OUT, authRepository.currentUserId.orEmpty())
        if (!markerSaved) {
            _uiState.update {
                it.copy(
                    errorMessage = billingText(
                        "Не удалось подготовить безопасный выход из аккаунта (ошибка памяти телефона). Попробуйте ещё раз.",
                        "Չհաջողվեց պատրաստել անվտանգ դուրսգալը հաշվից (հեռախոսի հիշողության սխալ)։ Փորձեք կրկին։"
                    )
                )
            }
            return
        }
        sessionGeneration.incrementAndGet()
        _uiState.value.plannerTasks.forEach { TaskReminderScheduler.cancel(getApplication(), it.id) }
        authRepository.signOut()
        val trialState = computeTrialState()
        snapshotGeneration.incrementAndGet()
        _uiState.value = GardenUiState(
            isSignedIn = false,
            isGuestMode = false,
            trialDaysLeft = trialState.first,
            trialExpired = trialState.second,
            userEmail = null,
            isCloudConnected = false,
            isLocalStorageBlocked = isLocalStorageBlocked(),
            isLocalStorageCorrupted = localStorageCorrupted
        )
        viewModelScope.launch(Dispatchers.IO) {
            val clearResult = storageMutex.withLock {
                localStorage.clear()
            }
            gardenRepository.clearLocalCache().onFailure { err ->
                Log.w("GardenViewModel", "Firestore cache clear failed on signOut", err)
            }
            val markerCleared = if (clearResult.isSuccess) {
                localStorageCorrupted = false
                clearPendingLocalClear()
            } else {
                setLocalStorageBlocked(true)
                false
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        isLocalStorageBlocked = isLocalStorageBlocked(),
                        isLocalStorageCorrupted = localStorageCorrupted
                    )
                }
                if (clearResult.isFailure || !markerCleared) {
                    if (clearResult.isFailure) {
                        Log.w("GardenViewModel", "Local storage clear failed on signOut", clearResult.exceptionOrNull())
                    } else {
                        Log.w("GardenViewModel", "Failed to clear pending_local_clear marker on signOut")
                    }
                    _uiState.update {
                        it.copy(
                            errorMessage = billingText(
                                "Не удалось полностью очистить локальные файлы. Синхронизация нового аккаунта будет приостановлена до очистки.",
                                "Չհաջողվեց ամբողջությամբ մաքրել տեղական ֆայլերը։ Նոր հաշվի սինխրոնացումը կդադարեցվի մինչև մաքրումը։"
                            )
                        )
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
            val markerSaved = setPendingLocalClear(OP_DELETE_ACCOUNT, uid)
            if (!markerSaved) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = billingText(
                            "Не удалось подготовить безопасное удаление аккаунта (ошибка памяти телефона). Аккаунт не удалён, попробуйте ещё раз.",
                            "Չհաջողվեց պատրաստել հաշվի անվտանգ ջնջումը (հեռախոսի հիշողության սխալ)։ Հաշիվը չի ջնջվել, փորձեք կրկին։"
                        )
                    )
                }
                return@launch
            }
            // Маркер уже надёжно записан: инвалидируем все синхронизации,
            // начатые до попытки удаления, даже если сервер позже откажет.
            sessionGeneration.incrementAndGet()
            _uiState.update { it.copy(isSyncing = false) }
            val deleteResult = cloudMutex.withLock {
                accessRepository.deleteAccountAndData(uid)
            }
            deleteResult
                .onSuccess {
                    sessionGeneration.incrementAndGet()
                    _uiState.value.plannerTasks.forEach { TaskReminderScheduler.cancel(getApplication(), it.id) }
                    snapshotGeneration.incrementAndGet()
                    val clearResult = storageMutex.withLock {
                        localStorage.clear()
                    }
                    gardenRepository.clearLocalCache().onFailure { err ->
                        Log.w("GardenViewModel", "Firestore cache clear failed on deleteAccount", err)
                    }
                    val markerCleared = if (clearResult.isSuccess) {
                        localStorageCorrupted = false
                        clearPendingLocalClear()
                    } else {
                        setLocalStorageBlocked(true)
                        Log.w("GardenViewModel", "Local storage clear failed on deleteAccount", clearResult.exceptionOrNull())
                        false
                    }
                    authRepository.signOut()
                    val trialState = computeTrialState()
                    _uiState.value = GardenUiState(
                        isSignedIn = false,
                        isGuestMode = false,
                        trialDaysLeft = trialState.first,
                        trialExpired = trialState.second,
                        userEmail = null,
                        isCloudConnected = false,
                        isLocalStorageBlocked = isLocalStorageBlocked(),
                        isLocalStorageCorrupted = localStorageCorrupted,
                        errorMessage = if (clearResult.isFailure || !markerCleared) {
                            billingText(
                                "Аккаунт удалён, но не удалось полностью очистить локальные файлы. Синхронизация нового аккаунта будет приостановлена до очистки.",
                                "Հաշիվը ջնջված է, բայց չհաջողվեց ամբողջությամբ մաքրել տեղական ֆայլերը։ Նոր հաշվի սինխրոնացումը կդադարեցվի մինչև մաքրումը։"
                            )
                        } else null
                    )
                    onDone()
                }
                .onFailure { err ->
                    Log.w("GardenViewModel", "Server deleteAccountAndData failed", err)
                    if (isDefiniteDeleteRefusal(err)) {
                        val markerCleared = clearPendingLocalClear()
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = if (markerCleared) {
                                    billingText(
                                        "Не удалось удалить аккаунт и данные в облаке — попробуйте ещё раз: ${err.localizedMessage ?: "отказ сервера"}",
                                        "Չհաջողվեց ջնջել հաշիվն ու տվյալները ամպում՝ փորձեք կրկին. ${err.localizedMessage ?: "սերվերի մերժում"}"
                                    )
                                } else {
                                    setLocalStorageBlocked(true)
                                    billingText(
                                        "Удаление отклонено сервером, но не удалось обновить состояние локального хранилища. Данные сохранены в режиме чтения — перезапустите приложение.",
                                        "Ջնջումը մերժվեց սերվերի կողմից, բայց չհաջողվեց թարմացնել տեղական պահեստի կարգավիճակը։ Տվյալները պահպանված են միայն դիտման ռեժիմում․ վերագործարկեք հավելվածը։"
                                    )
                                }
                            )
                        }
                    } else {
                        // Неопределённый/сетевой результат: сервер мог уже удалить аккаунт — сохраняем маркер до безопасной очистки.
                        setLocalStorageBlocked(true)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isSyncing = false,
                                errorMessage = billingText(
                                    "Не удалось подтвердить удаление аккаунта из-за сбоя связи. Редактирование и синхронизация приостановлены — проверьте интернет и перезапустите приложение.",
                                    "Կապի խափանման պատճառով չհաջողվեց հաստատել հաշվի ջնջումը։ Խմբագրումն ու սինխրոնացումը դադարեցված են․ ստուգեք ինտերնետը և վերագործարկեք հավելվածը։"
                                )
                            )
                        }
                    }
                }
        }
    }

    private fun persistLocal(state: GardenUiState) {
        if (localStorageCorrupted) return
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
                if (localStorageCorrupted) return@withLock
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
        if (isLocalStorageBlocked()) {
            _uiState.update {
                it.copy(
                    errorMessage = if (localStorageCorrupted) {
                        billingText(
                            "Редактирование заблокировано: локальные файлы данных повреждены и сохранены без перезаписи.",
                            "Խմբագրումն արգելափակված է՝ տեղական տվյալների ֆայլերը վնասված են և պահպանված են առանց վերագրելու։"
                        )
                    } else {
                        billingText(
                            "Редактирование временно заблокировано: не завершена очистка локальных данных предыдущего аккаунта. Перезапустите приложение.",
                            "Խմբագրումը ժամանակավորապես արգելափակված է՝ նախորդ հաշվի տեղական տվյալների մաքրումը չի ավարտվել։ Վերագործարկեք հավելվածը։"
                        )
                    }
                )
            }
            return false
        }
        val state = _uiState.value
        if (state.isSignedIn && !state.accessState.canEditData()) {
            _uiState.update {
                it.copy(
                    showPurchaseDialog = true,
                    errorMessage = billingText(
                        "Режим только просмотра: продлите доступ, чтобы изменять записи.",
                        "Միայն դիտման ռեժիմ՝ երկարաձգեք մուտքը գրառումները փոփոխելու համար։"
                    )
                )
            }
            return false
        }
        if (!state.isSignedIn) {
            val (daysLeft, expired) = computeTrialState()
            if (expired || state.trialExpired) {
                trialPrefs.edit().putBoolean(KEY_GUEST_ACTIVE, false).apply()
                _uiState.update {
                    it.copy(
                        isGuestMode = false,
                        trialDaysLeft = 0,
                        trialExpired = true,
                        errorMessage = billingText(
                            "Демо-режим (7 дней) завершён. Ваши записи сохранены — войдите в Google, чтобы продолжить редактирование.",
                            "Դեմո ռեժիմը (7 օր) ավարտված է։ Ձեր գրառումները պահպանված են․ մուտք գործեք Google հաշիվ՝ խմբագրումը շարունակելու համար։"
                        )
                    )
                }
                return false
            } else if (daysLeft != state.trialDaysLeft) {
                _uiState.update { it.copy(trialDaysLeft = daysLeft) }
            }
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
private const val KEY_PENDING_LOCAL_CLEAR = "pending_local_clear"
private const val KEY_PENDING_CLEAR_OP = "pending_clear_op"
private const val KEY_PENDING_CLEAR_UID = "pending_clear_uid"
private const val OP_SIGN_OUT = "SIGN_OUT"
private const val OP_DELETE_ACCOUNT = "DELETE_ACCOUNT"
private const val TRIAL_DAYS = 7
private const val DAY_MS = 24L * 60L * 60L * 1000L
