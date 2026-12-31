package com.adilfarm.app.data.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

/**
 * Обёртка Google Play Billing Library для годового предоплаченного плана (prepaid).
 */
class PlayBillingManager(
    context: Context,
    private val productId: String = DEFAULT_PRODUCT_ID,
    private val basePlanId: String = DEFAULT_BASE_PLAN_ID,
    private val preferredOfferId: String? = null
) : PurchasesUpdatedListener {

    companion object {
        const val DEFAULT_PRODUCT_ID = "adil_farm_annual"
        const val DEFAULT_BASE_PLAN_ID = "annual-prepaid"
    }

    sealed class BillingEvent {
        data class PurchaseTokenReady(val purchase: Purchase) : BillingEvent()
        data class PurchasePending(val purchase: Purchase) : BillingEvent()
        object UserCanceled : BillingEvent()
        data class Error(val message: String) : BillingEvent()
    }

    sealed class QueryPurchasesResult {
        data class Success(val purchases: List<Purchase>) : QueryPurchasesResult()
        data class Error(val responseCode: Int, val debugMessage: String) : QueryPurchasesResult()
    }

    private data class SelectedPrepaidOffer(
        val offerToken: String,
        val formattedPrice: String
    )

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            com.android.billingclient.api.PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    // Защита от параллельного запуска startConnection() из нескольких корутин.
    private val connectionMutex = Mutex()

    private val _events = MutableSharedFlow<BillingEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<BillingEvent> = _events.asSharedFlow()

    private val _localizedPrice = MutableStateFlow<String?>(null)
    val localizedPrice: StateFlow<String?> = _localizedPrice.asStateFlow()

    private var cachedProductDetails: ProductDetails? = null
    private var cachedOfferToken: String? = null

    suspend fun ensureConnected(): Boolean = connectionMutex.withLock {
        if (billingClient.isReady) return@withLock true
        return@withLock suspendCancellableCoroutine { cont ->
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) {
                        cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    /**
     * Однозначный выбор предоплаченного предложения:
     * - строгое совпадение basePlanId;
     * - preferredOfferId либо базовое предложение без промо-offerId;
     * - РОВНО одна фаза NON_RECURRING, цена берётся именно из этой фазы.
     */
    private fun selectPrepaidOffer(
        offers: List<ProductDetails.SubscriptionOfferDetails>
    ): SelectedPrepaidOffer? {
        val byBasePlan = offers.filter { it.basePlanId == basePlanId }
        val target = if (!preferredOfferId.isNullOrBlank()) {
            byBasePlan.firstOrNull { it.offerId == preferredOfferId }
        } else {
            byBasePlan.firstOrNull { it.offerId.isNullOrEmpty() }
        } ?: return null

        val nonRecurringPhases = target.pricingPhases.pricingPhaseList.filter {
            it.recurrenceMode == ProductDetails.RecurrenceMode.NON_RECURRING
        }
        if (nonRecurringPhases.size != 1) return null

        val phase = nonRecurringPhases.single()
        return SelectedPrepaidOffer(
            offerToken = target.offerToken,
            formattedPrice = phase.formattedPrice
        )
    }

    suspend fun loadAnnualProduct(): ProductDetails? {
        if (!ensureConnected()) return null
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(productId)
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        return suspendCancellableCoroutine { cont ->
            billingClient.queryProductDetailsAsync(params) { result, list ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK || list.isEmpty()) {
                    if (cont.isActive) cont.resume(null)
                    return@queryProductDetailsAsync
                }
                val details = list.first()
                val selected = selectPrepaidOffer(details.subscriptionOfferDetails.orEmpty())
                cachedProductDetails = if (selected != null) details else null
                cachedOfferToken = selected?.offerToken
                _localizedPrice.value = selected?.formattedPrice
                if (cont.isActive) cont.resume(if (selected != null) details else null)
            }
        }
    }

    fun launchAnnualPurchase(activity: Activity, obfuscatedAccountId: String): Boolean {
        val details = cachedProductDetails ?: return false
        val offerToken = cachedOfferToken ?: return false

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(obfuscatedAccountId)
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        return result.responseCode == BillingClient.BillingResponseCode.OK
    }

    suspend fun queryActivePurchases(): QueryPurchasesResult {
        if (!ensureConnected()) {
            return QueryPurchasesResult.Error(
                responseCode = BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
                debugMessage = "Billing service is not connected."
            )
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        return suspendCancellableCoroutine { cont ->
            billingClient.queryPurchasesAsync(params) { result, purchases ->
                if (!cont.isActive) return@queryPurchasesAsync
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    cont.resume(QueryPurchasesResult.Success(purchases))
                } else {
                    cont.resume(
                        QueryPurchasesResult.Error(
                            responseCode = result.responseCode,
                            debugMessage = result.debugMessage.ifBlank { "Google Play query failed." }
                        )
                    )
                }
            }
        }
    }

    suspend fun acknowledgeIfNeeded(purchase: Purchase): Boolean {
        if (purchase.isAcknowledged) return true
        if (!ensureConnected()) return false
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        return suspendCancellableCoroutine { cont ->
            billingClient.acknowledgePurchase(params) { result ->
                if (cont.isActive) {
                    cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases.orEmpty().forEach { purchase ->
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PURCHASED ->
                            _events.tryEmit(BillingEvent.PurchaseTokenReady(purchase))
                        Purchase.PurchaseState.PENDING ->
                            _events.tryEmit(BillingEvent.PurchasePending(purchase))
                        else -> Unit
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _events.tryEmit(BillingEvent.UserCanceled)
            }
            else -> {
                _events.tryEmit(BillingEvent.Error(result.debugMessage.ifBlank { "Ошибка оплаты Google Play." }))
            }
        }
    }

    fun endConnection() {
        if (billingClient.isReady) {
            billingClient.endConnection()
        }
    }
}
