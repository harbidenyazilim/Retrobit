package com.retrobit.app.billing

import android.app.Activity
import android.content.Context
import android.util.Base64
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.retrobit.app.BuildConfig
import com.retrobit.app.data.ArcadeWalletRepository
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object ArcadeStoreFactory {
    fun create(context: Context, onResult: (ArcadeStoreResult) -> Unit): ArcadeStoreGateway =
        PlayArcadeStoreGateway(context, onResult)
}

private object ArcadeReceiptVerifier {
    private val key by lazy {
        val encoded = Base64.decode(BuildConfig.BILLING_PUBLIC_KEY, Base64.DEFAULT)
        KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(encoded))
    }

    fun verified(purchase: Purchase, packageName: String): Boolean {
        if (purchase.packageName != packageName || purchase.purchaseToken.isBlank() ||
            BuildConfig.BILLING_PUBLIC_KEY.isBlank()) return false
        return runCatching {
            val bytes = purchase.originalJson.toByteArray()
            val signature = Base64.decode(purchase.signature, Base64.DEFAULT)
            listOf("SHA1withRSA", "SHA256withRSA").any { algorithm ->
                Signature.getInstance(algorithm).run {
                    initVerify(key)
                    update(bytes)
                    verify(signature)
                }
            }
        }.getOrDefault(false)
    }
}

internal class PlayArcadeStoreGateway(
    private val context: Context,
    private val onResult: (ArcadeStoreResult) -> Unit
) : ArcadeStoreGateway, SupporterInventory {
    private data class Offer(val details: ProductDetails, val price: ArcadePrice, val token: String?)

    override var onSupporterAbsent: (() -> Unit)? = null
    override var supporterPending = false
        private set
    private val inApp = setOf(
        ArcadeProducts.TOKENS_25, ArcadeProducts.TOKENS_100, ArcadeProducts.TOKENS_300,
        ArcadeProducts.SUPPORTER_PACK
    )
    private val subscriptions = setOf(ArcadeProducts.CLOUD_PASS_SUB)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val inventory = Mutex()
    private var offers = emptyMap<String, Offer>()
    private val consumed = mutableSetOf<String>()
    private var closed = false
    private var consuming = false
    private var syncing = false

    private val client = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            scope.launch {
                when (result.responseCode) {
                    BillingResponseCode.OK -> enqueue { deliver(purchases.orEmpty(), null, null, true) }
                    else -> handleError(result)
                }
            }
        }
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().enablePrepaidPlans().build()
        )
        .enableAutoServiceReconnection()
        .build()

    override fun start() = refresh()

    override fun refresh() {
        if (syncing || closed) return
        syncing = true
        enqueue {
            try {
                sync(user = false)
            } finally {
                syncing = false
            }
        }
    }

    override fun restore() = enqueue { sync(user = true) }

    // Play can deliver the same receipt via the foreground query and the update listener.
    // Serialize the entire query / verify / finish sequence, including asynchronous callbacks.
    private fun enqueue(action: suspend () -> Unit) {
        scope.launch {
            inventory.withLock {
                try {
                    action()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    onResult(ArcadeStoreResult.Failed("billing"))
                }
            }
        }
    }

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { continuation ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    continuation.resume(result.responseCode == BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() = Unit
            })
        }
    }

    private suspend fun sync(user: Boolean) = coroutineScope {
        if (!connect()) {
            if (user) onResult(ArcadeStoreResult.StoreUnavailable)
            return@coroutineScope
        }
        val prices = launch {
            val products = async { details(ProductType.INAPP, inApp) }
            val plans = async { details(ProductType.SUBS, subscriptions) }
            offers = offersFor(products.await() + plans.await())
            onResult(ArcadeStoreResult.Prices(offers.mapValues { it.value.price }))
        }
        val ownedProducts = async { owned(ProductType.INAPP) }
        val ownedPlans = async { owned(ProductType.SUBS) }
        val products = ownedProducts.await()
        val plans = ownedPlans.await()
        // null is a query failure, an empty list is authoritative revocation.
        deliver(products.orEmpty() + plans.orEmpty(), products, plans, user)
        if (user && (products == null || plans == null)) onResult(ArcadeStoreResult.StoreUnavailable)
        prices.join()
    }

    private suspend fun details(type: String, ids: Set<String>): List<ProductDetails> =
        suspendCancellableCoroutine { continuation ->
            val params = QueryProductDetailsParams.newBuilder().setProductList(ids.map { id ->
                QueryProductDetailsParams.Product.newBuilder().setProductType(type).setProductId(id).build()
            }).build()
            client.queryProductDetailsAsync(params) { result, response ->
                continuation.resume(
                    if (result.responseCode == BillingResponseCode.OK) response.productDetailsList else emptyList()
                )
            }
        }

    private fun offersFor(products: List<ProductDetails>): Map<String, Offer> = buildMap {
        for (product in products) {
            if (product.productId in inApp) {
                val offer = product.oneTimePurchaseOfferDetails
                    ?: product.oneTimePurchaseOfferDetailsList?.firstOrNull() ?: continue
                val price = ArcadePrice(offer.formattedPrice, offer.priceAmountMicros, offer.priceCurrencyCode)
                put(product.productId, Offer(product, price, offer.offerToken))
            } else if (product.productId == ArcadeProducts.CLOUD_PASS_SUB) {
                // Match the plan advertised in the shop to the price Play will charge.
                val plans = product.subscriptionOfferDetails.orEmpty()
                for (plan in listOf(ArcadeProducts.BASE_PLAN_MONTHLY, ArcadeProducts.BASE_PLAN_YEARLY)) {
                    val offer = plans.firstOrNull {
                        it.basePlanId == plan && it.offerId == null && it.offerToken.isNotBlank()
                    } ?: continue
                    val phase = offer.pricingPhases.pricingPhaseList.singleOrNull() ?: continue
                    val period = if (plan == ArcadeProducts.BASE_PLAN_YEARLY) "P1Y" else "P1M"
                    if (phase.billingPeriod != period ||
                        phase.recurrenceMode != ProductDetails.RecurrenceMode.INFINITE_RECURRING ||
                        offer.installmentPlanDetails != null
                    ) continue
                    val price = ArcadePrice(phase.formattedPrice, phase.priceAmountMicros, phase.priceCurrencyCode)
                    put("${product.productId}:$plan", Offer(product, price, offer.offerToken))
                }
            }
        }
    }

    override fun purchase(activity: Activity, offerKey: String) {
        if (closed || activity.isFinishing || activity.isDestroyed) return
        val offer = offers[offerKey]
        if (!client.isReady || offer == null) {
            refresh()
            onResult(ArcadeStoreResult.StoreUnavailable)
            return
        }
        val selected = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details)
        offer.token?.takeIf { it.isNotBlank() }?.let { selected.setOfferToken(it) }
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(selected.build())).build()
        handleError(client.launchBillingFlow(activity, params))
    }

    private fun handleError(result: BillingResult) {
        when (result.responseCode) {
            BillingResponseCode.OK, BillingResponseCode.USER_CANCELED -> Unit
            BillingResponseCode.ITEM_ALREADY_OWNED -> restore()
            BillingResponseCode.SERVICE_UNAVAILABLE, BillingResponseCode.SERVICE_DISCONNECTED,
            BillingResponseCode.BILLING_UNAVAILABLE, BillingResponseCode.NETWORK_ERROR ->
                onResult(ArcadeStoreResult.StoreUnavailable)
            else -> onResult(ArcadeStoreResult.Failed("billing ${result.responseCode}"))
        }
    }

    private suspend fun owned(type: String): List<Purchase>? = suspendCancellableCoroutine { continuation ->
        val params = QueryPurchasesParams.newBuilder().setProductType(type).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            continuation.resume(if (result.responseCode == BillingResponseCode.OK) purchases else null)
        }
    }

    private suspend fun deliver(
        purchases: List<Purchase>, products: List<Purchase>?, plans: List<Purchase>?, user: Boolean
    ) {
        val matching = purchases.filter { purchase ->
            val id = purchase.products.singleOrNull()
            id in inApp || id in subscriptions
        }
        val wallet = ArcadeWalletRepository.get(context)
        // Never start an irreversible consume if local storage or the signing key is unavailable.
        if (!wallet.state.value.loaded) wallet.refreshDailyRefill()
        var hasSub = false
        var pending = false
        for (purchase in matching.distinctBy { it.purchaseToken }) {
            val id = purchase.products.single()
            if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
                pending = true
                continue
            }
            if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED || purchase.isSuspended) continue
            if (!withContext(Dispatchers.Default) { ArcadeReceiptVerifier.verified(purchase, context.packageName) }) {
                onResult(ArcadeStoreResult.Failed("signature"))
                continue
            }
            val amount = ArcadeProducts.tokenGrantFor(id)
            if (amount > 0) {
                if (purchase.purchaseToken !in consumed) {
                    val total = Math.multiplyExact(amount, purchase.quantity)
                    if (fulfillVerifiedTokens(wallet, total, purchase.purchaseToken) { consume(purchase) }) {
                        onResult(ArcadeStoreResult.TokensPurchased(id, total, purchase.purchaseToken))
                    }
                }
                continue
            }
            if (!purchase.isAcknowledged && !acknowledge(purchase)) {
                onResult(ArcadeStoreResult.Failed("ack"))
                continue
            }
            when (id) {
                ArcadeProducts.CLOUD_PASS_SUB -> hasSub = true
                ArcadeProducts.SUPPORTER_PACK -> onResult(ArcadeStoreResult.SupporterPurchased(purchase.purchaseToken))
            }
        }
        supporterPending = matching.any {
            ArcadeProducts.SUPPORTER_PACK in it.products && it.purchaseState == Purchase.PurchaseState.PENDING
        }
        if (pending) onResult(ArcadeStoreResult.Pending)
        if (products != null && products.none { ArcadeProducts.SUPPORTER_PACK in it.products }) {
            onSupporterAbsent?.invoke()
        }
        // Only a successful full subscription query can revoke an existing pass.
        if (plans != null || hasSub) {
            onResult(ArcadeStoreResult.CloudPassSynced(hasSub))
        }
        if (user && products != null && plans != null && matching.isEmpty()) onResult(ArcadeStoreResult.RestoredNone)
    }

    private suspend fun acknowledge(purchase: Purchase): Boolean = suspendCancellableCoroutine { continuation ->
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
        client.acknowledgePurchase(params) { continuation.resume(it.responseCode == BillingResponseCode.OK) }
    }

    private suspend fun consume(purchase: Purchase): Boolean {
        val token = purchase.purchaseToken
        val params = ConsumeParams.newBuilder().setPurchaseToken(token).build()
        return suspendCancellableCoroutine { continuation ->
            consuming = true
            try {
                client.consumeAsync(params) { result, returned ->
                    consuming = false
                    val success = result.responseCode == BillingResponseCode.OK && returned == token
                    try {
                        if (success) {
                            consumed += token
                        } else if (!closed) {
                            onResult(ArcadeStoreResult.Failed("consume ${result.responseCode}"))
                        }
                    } finally {
                        if (closed) client.endConnection()
                        continuation.resume(success)
                    }
                }
            } catch (error: Exception) {
                consuming = false
                throw error
            }
        }
    }

    override fun close() {
        closed = true
        onSupporterAbsent = null
        scope.cancel()
        offers = emptyMap()
        // Finish the one irreversible operation before disconnecting.
        if (!consuming) client.endConnection()
    }
}
