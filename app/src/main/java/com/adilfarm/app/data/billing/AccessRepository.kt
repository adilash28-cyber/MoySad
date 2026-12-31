package com.adilfarm.app.data.billing

import android.content.Context
import com.adilfarm.app.domain.model.AccessState
import com.adilfarm.app.domain.model.AccessStatus
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/**
 * Репозиторий состояния доступа ADIL FARM (v1.5 APPROVED, аудит-фиксы v1.5).
 *
 * - Явно различает свежий ответ сервера (Source.SERVER), сетевой офлайн-режим
 *   (OFFLINE_PENDING, только при наличии ранее подтверждённого действующего срока)
 *   и ошибки выдачи Trial / авторизации / прав / данных (READ_ONLY).
 */
class AccessRepository(
    context: Context,
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance()
) {
    companion object {
        private const val GUEST_DEMO_DURATION_MS = 7L * 24L * 60L * 60L * 1000L
        private const val KEY_GUEST_STARTED_AT = "guest_started_at_ms"

        fun computeObfuscatedAccountId(uid: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("adilfarm:${uid.trim()}".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    private val prefs = context.applicationContext.getSharedPreferences(
        "adil_farm_access_cache",
        Context.MODE_PRIVATE
    )

    fun getGuestAccessState(nowMs: Long = System.currentTimeMillis()): AccessState {
        var startedAt = prefs.getLong(KEY_GUEST_STARTED_AT, -1L)
        if (startedAt <= 0L) {
            startedAt = nowMs
            prefs.edit().putLong(KEY_GUEST_STARTED_AT, startedAt).apply()
        }
        val endsAt = startedAt + GUEST_DEMO_DURATION_MS
        val status = if (nowMs < endsAt) {
            AccessStatus.GUEST_DEMO
        } else {
            AccessStatus.GUEST_EXPIRED_READ_ONLY
        }
        return AccessState(
            status = status,
            accessEndsAtMs = endsAt,
            statusReason = if (status == AccessStatus.GUEST_DEMO) "GUEST_ACTIVE" else "GUEST_EXPIRED"
        )
    }

    fun loadCachedState(uid: String?, nowMs: Long = System.currentTimeMillis()): AccessState {
        if (uid.isNullOrBlank()) {
            return getGuestAccessState(nowMs)
        }
        val statusName = prefs.getString("${uid}_status", null)
        val status = statusName?.let {
            runCatching { AccessStatus.valueOf(it) }.getOrNull()
        } ?: AccessStatus.READ_ONLY
        val endsAt = prefs.getLong("${uid}_ends_at", -1L).takeIf { it > 0L }
        val complimentary = prefs.getBoolean("${uid}_complimentary", false)
        val allowExtend = prefs.getString("${uid}_allow_extend", null)
        val lastVerified = prefs.getLong("${uid}_last_verified", 0L)
        val lastReminderFor = prefs.getLong("${uid}_last_reminder_end", 0L)
        val reason = prefs.getString("${uid}_reason", "").orEmpty()

        return AccessState(
            status = status,
            accessEndsAtMs = endsAt,
            isComplimentary = complimentary,
            allowExtendAfterTimeIso = allowExtend,
            statusReason = reason,
            lastVerifiedAtMs = lastVerified,
            lastReminderForEndDateMs = lastReminderFor,
            isOfflinePending = status == AccessStatus.OFFLINE_PENDING
        )
    }

    private fun saveCachedState(uid: String, state: AccessState) {
        prefs.edit()
            .putString("${uid}_status", state.status.name)
            .putLong("${uid}_ends_at", state.accessEndsAtMs ?: -1L)
            .putBoolean("${uid}_complimentary", state.isComplimentary)
            .putString("${uid}_allow_extend", state.allowExtendAfterTimeIso)
            .putLong("${uid}_last_verified", state.lastVerifiedAtMs)
            .putString("${uid}_reason", state.statusReason)
            .apply()
    }

    fun markSevenDayReminderShown(uid: String, accessEndsAtMs: Long) {
        prefs.edit()
            .putLong("${uid}_last_reminder_end", accessEndsAtMs)
            .apply()
    }

    suspend fun claimTrial(uid: String): Result<AccessState> = runCatching {
        val raw = functions.getHttpsCallable("claimTrial").call().await().getData() as? Map<*, *>
            ?: error("Empty response from claimTrial")
        val state = mapServerResult(uid, raw)
        saveCachedState(uid, state)
        state
    }

    private fun isTransientNetworkError(e: FirebaseFirestoreException): Boolean {
        return when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED -> true
            else -> false
        }
    }

    private fun isTransientFunctionsError(e: Throwable): Boolean {
        return e is FirebaseFunctionsException && when (e.code) {
            FirebaseFunctionsException.Code.UNAVAILABLE,
            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED -> true
            else -> false
        }
    }

    private fun readOnlyFailureState(cached: AccessState, reason: String): AccessState {
        return AccessState(
            status = AccessStatus.READ_ONLY,
            accessEndsAtMs = cached.accessEndsAtMs,
            isComplimentary = false,
            allowExtendAfterTimeIso = cached.allowExtendAfterTimeIso,
            statusReason = reason,
            lastVerifiedAtMs = cached.lastVerifiedAtMs,
            lastReminderForEndDateMs = cached.lastReminderForEndDateMs,
            isOfflinePending = false
        )
    }

    /**
     * Проверяет права доступа строго на сервере (Source.SERVER).
     *
     * BLOCKER 1.1:
     * - Если серверного документа meta/access ещё нет и claimTrial() вернул ошибку:
     *   * ТОЛЬКО временная сетевая ошибка (UNAVAILABLE / DEADLINE_EXCEEDED) может
     *     перевести в OFFLINE_PENDING (и только при наличии ранее подтверждённого срока);
     *   * неподтверждённый email, App Check, лимит запросов, ошибка авторизации и др.
     *     всегда возвращают READ_ONLY (без бессрочного локального редактирования).
     */
    suspend fun refreshAccessFromServer(uid: String): AccessState {
        val cached = loadCachedState(uid)
        val docRef = firestore.collection("users")
            .document(uid)
            .collection("meta")
            .document("access")

        return try {
            val snap = docRef.get(Source.SERVER).await()

            if (!snap.exists()) {
                return claimTrial(uid).getOrElse { err ->
                    if (isTransientFunctionsError(err)) {
                        toOfflinePending(cached)
                    } else {
                        val code = (err as? FirebaseFunctionsException)?.code?.name ?: "UNKNOWN"
                        readOnlyFailureState(cached, "TRIAL_CLAIM_FAILED_$code")
                    }
                }
            }

            val updated = mapSnapshotToAccessState(snap, cached, fromServer = true)
            saveCachedState(uid, updated)
            updated
        } catch (e: FirebaseFirestoreException) {
            if (isTransientNetworkError(e)) {
                fallbackToOfflineCache(docRef, cached)
            } else {
                readOnlyFailureState(cached, "ACCESS_CHECK_FAILED_${e.code.name}")
            }
        } catch (_: Exception) {
            readOnlyFailureState(cached, "ACCESS_CHECK_FAILED_UNKNOWN")
        }
    }

    private suspend fun fallbackToOfflineCache(
        docRef: com.google.firebase.firestore.DocumentReference,
        cached: AccessState
    ): AccessState {
        val cacheSnap = runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
        return if (cacheSnap != null && cacheSnap.exists()) {
            toOfflinePending(mapSnapshotToAccessState(cacheSnap, cached, fromServer = false))
        } else {
            toOfflinePending(cached)
        }
    }

    private fun mapSnapshotToAccessState(
        snap: com.google.firebase.firestore.DocumentSnapshot,
        cached: AccessState,
        fromServer: Boolean
    ): AccessState {
        val statusStr = snap.getString("accessStatus") ?: "READ_ONLY"
        val endsAtMs = snap.getTimestamp("accessEndsAt")?.toDate()?.time
        val isComplimentary = snap.getBoolean("isComplimentary") == true
        val allowExtend = snap.getString("allowExtendAfterTime")
        val reason = snap.getString("statusReason").orEmpty()
        val lastVerifiedMs = snap.getTimestamp("lastVerifiedAt")?.toDate()?.time ?: System.currentTimeMillis()
        val nowMs = System.currentTimeMillis()

        val effectiveStatus = when {
            isComplimentary -> AccessStatus.PAID_ACTIVE
            statusStr == "TRIAL_ACCOUNT" && endsAtMs != null && nowMs < endsAtMs -> AccessStatus.TRIAL_ACCOUNT
            statusStr == "PAID_ACTIVE" && endsAtMs != null && nowMs < endsAtMs -> AccessStatus.PAID_ACTIVE
            else -> AccessStatus.READ_ONLY
        }

        return AccessState(
            status = effectiveStatus,
            accessEndsAtMs = endsAtMs,
            isComplimentary = isComplimentary,
            allowExtendAfterTimeIso = allowExtend,
            statusReason = reason,
            lastVerifiedAtMs = lastVerifiedMs,
            lastReminderForEndDateMs = cached.lastReminderForEndDateMs,
            isOfflinePending = !fromServer
        )
    }

    private fun toOfflinePending(base: AccessState): AccessState {
        val nowMs = System.currentTimeMillis()
        val hasValidConfirmedTerm =
            base.isComplimentary || (base.accessEndsAtMs != null && nowMs < base.accessEndsAtMs)
        return base.copy(
            status = if (hasValidConfirmedTerm) AccessStatus.OFFLINE_PENDING else AccessStatus.READ_ONLY,
            isOfflinePending = hasValidConfirmedTerm
        )
    }

    suspend fun verifyPurchase(uid: String, purchaseToken: String, packageName: String): Result<AccessState> = runCatching {
        val payload = mapOf(
            "purchaseToken" to purchaseToken,
            "packageName" to packageName
        )
        val raw = functions.getHttpsCallable("verifyPurchase").call(payload).await().getData() as? Map<*, *>
            ?: error("Empty response from verifyPurchase")
        val state = mapServerResult(uid, raw)
        saveCachedState(uid, state)
        state
    }

    suspend fun restorePurchase(uid: String, purchaseToken: String, packageName: String): Result<AccessState> = runCatching {
        val payload = mapOf(
            "purchaseToken" to purchaseToken,
            "packageName" to packageName
        )
        val raw = functions.getHttpsCallable("restorePurchase").call(payload).await().getData() as? Map<*, *>
            ?: error("Empty response from restorePurchase")
        val state = mapServerResult(uid, raw)
        saveCachedState(uid, state)
        state
    }

    suspend fun deleteAccountAndData(uid: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("deleteAccountAndData").call().await()
        clearLocalCache(uid)
    }

    fun clearLocalCache(uid: String) {
        prefs.edit()
            .remove("${uid}_status")
            .remove("${uid}_ends_at")
            .remove("${uid}_complimentary")
            .remove("${uid}_allow_extend")
            .remove("${uid}_last_verified")
            .remove("${uid}_last_reminder_end")
            .remove("${uid}_reason")
            .apply()
    }

    private fun mapServerResult(uid: String, raw: Map<*, *>): AccessState {
        val statusStr = raw["accessStatus"] as? String ?: "READ_ONLY"
        val rawStatus = runCatching { AccessStatus.valueOf(statusStr) }.getOrDefault(AccessStatus.READ_ONLY)
        val endsAtMs = (raw["accessEndsAtMs"] as? Number)?.toLong()
        val isComplimentary = raw["isComplimentary"] == true
        val allowExtend = raw["allowExtendAfterTime"] as? String
        val reason = raw["statusReason"] as? String ?: ""
        val cached = loadCachedState(uid)
        val nowMs = System.currentTimeMillis()

        val effectiveStatus = when {
            isComplimentary -> AccessStatus.PAID_ACTIVE
            (rawStatus == AccessStatus.TRIAL_ACCOUNT || rawStatus == AccessStatus.PAID_ACTIVE) &&
                endsAtMs != null && nowMs < endsAtMs -> rawStatus
            else -> AccessStatus.READ_ONLY
        }

        return AccessState(
            status = effectiveStatus,
            accessEndsAtMs = endsAtMs,
            isComplimentary = isComplimentary,
            allowExtendAfterTimeIso = allowExtend,
            statusReason = reason,
            lastVerifiedAtMs = nowMs,
            lastReminderForEndDateMs = cached.lastReminderForEndDateMs,
            isOfflinePending = false
        )
    }
}
