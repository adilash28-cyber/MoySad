package com.adilfarm.app.domain.model

/**
 * Все состояния доступа ADIL FARM согласно утверждённой спецификации v1.5 APPROVED.
 */
enum class AccessStatus {
    GUEST_DEMO,
    GUEST_EXPIRED_READ_ONLY,
    TRIAL_ACCOUNT,
    PAID_ACTIVE,
    OFFLINE_PENDING,
    READ_ONLY
}

/**
 * Снимок состояния доступа пользователя.
 * Серверный источник истины: users/{uid}/meta/access (БЕЗ purchaseToken).
 */
data class AccessState(
    val status: AccessStatus = AccessStatus.GUEST_DEMO,
    val accessEndsAtMs: Long? = null,
    val isComplimentary: Boolean = false,
    val allowExtendAfterTimeIso: String? = null,
    val statusReason: String = "",
    val lastVerifiedAtMs: Long = 0L,
    val lastReminderForEndDateMs: Long = 0L,
    val isOfflinePending: Boolean = false
) {
    /**
     * Единая проверка права изменять, создавать или удалять отдельные записи хозяйства.
     *
     * FAIL-CLOSED для ВСЕХ серверных состояний (включая OFFLINE_PENDING):
     * - бессрочный доступ разрешён ТОЛЬКО при isComplimentary == true;
     * - в TRIAL_ACCOUNT, PAID_ACTIVE и OFFLINE_PENDING редактирование разрешено только
     *   при наличии известной серверной даты окончания accessEndsAtMs > nowMs;
     * - если сервер никогда не подтверждал срок (accessEndsAtMs == null), редактирование запрещено.
     */
    fun canEditData(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isComplimentary) return true
        return when (status) {
            AccessStatus.GUEST_DEMO -> {
                val endsAt = accessEndsAtMs
                endsAt != null && nowMs < endsAt
            }
            AccessStatus.OFFLINE_PENDING,
            AccessStatus.TRIAL_ACCOUNT,
            AccessStatus.PAID_ACTIVE -> {
                val endsAt = accessEndsAtMs
                endsAt != null && nowMs < endsAt
            }
            AccessStatus.GUEST_EXPIRED_READ_ONLY, AccessStatus.READ_ONLY -> false
        }
    }

    /**
     * Разрешена ли отправка изменений в Cloud Firestore прямо сейчас.
     */
    fun canSyncWritesToCloud(nowMs: Long = System.currentTimeMillis()): Boolean {
        // Сначала приостанавливаем облачную синхронизацию в OFFLINE_PENDING (даже для Complimentary).
        if (isOfflinePending || status == AccessStatus.OFFLINE_PENDING) return false
        if (isComplimentary) return true
        return when (status) {
            AccessStatus.TRIAL_ACCOUNT, AccessStatus.PAID_ACTIVE -> {
                val endsAt = accessEndsAtMs
                endsAt != null && nowMs < endsAt
            }
            else -> false
        }
    }

    /**
     * Единственное напоминание ровно 1 раз за 7 дней до окончания срока.
     */
    fun shouldShowSevenDayReminder(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isComplimentary) return false
        if (status != AccessStatus.TRIAL_ACCOUNT && status != AccessStatus.PAID_ACTIVE) return false
        val endsAt = accessEndsAtMs ?: return false
        val remainingMs = endsAt - nowMs
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        return remainingMs in 1L..sevenDaysMs && lastReminderForEndDateMs != endsAt
    }

    /**
     * Проверяет точный путь lineItems[].prepaidPlan.allowExtendAfterTime.
     * FAIL-CLOSED: при некорректном формате даты возвращает false.
     */
    fun canPurchaseOrExtend(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isComplimentary) return false
        val extendIso = allowExtendAfterTimeIso ?: return true
        return runCatching {
            val allowAtMs = java.time.Instant.parse(extendIso).toEpochMilli()
            nowMs >= allowAtMs
        }.getOrDefault(false)
    }
}
