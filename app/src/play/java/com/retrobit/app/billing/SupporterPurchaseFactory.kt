package com.retrobit.app.billing

import android.app.Activity
import android.content.Context
import android.util.Base64
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.retrobit.app.BuildConfig
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

private const val PRODUCT_ID = "supporter_pack"

/**
 * Verify Play's signed receipt locally before granting the entitlement.
 * A modified client can still bypass checks performed on the device.
 */
private object ReceiptVerifier {
    fun isVerified(purchase: Purchase): Boolean {
        val publicKey = BuildConfig.BILLING_PUBLIC_KEY
        if (publicKey.isBlank()) return false
        return runCatching {
            val key = KeyFactory.getInstance("RSA").generatePublic(
                X509EncodedKeySpec(Base64.decode(publicKey, Base64.DEFAULT))
            )
            val signature = Base64.decode(purchase.signature, Base64.DEFAULT)
            val payload = purchase.originalJson.toByteArray(Charsets.UTF_8)
            listOf("SHA1withRSA", "SHA256withRSA").any { algorithm ->
                runCatching {
                    Signature.getInstance(algorithm).run {
                        initVerify(key)
                        update(payload)
                        verify(signature)
                    }
                }.getOrDefault(false)
            }
        }.getOrDefault(false)
    }
}

class PlaySupporterGateway(
    private val context: Context,
    private val onResult: (SupporterPurchaseResult) -> Unit
) : SupporterPurchaseGateway {

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener { result, purchases -> handlePurchases(result, purchases) }
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    @Volatile
    private var product: ProductDetails? = null

    override fun start() {
        connectAndRun(userInitiated = false)
    }

    override fun refresh() {
        if (client.isReady) {
            if (product == null) queryProduct()
            restoreInternal(userInitiated = false)
        } else {
            start()
        }
    }

    private fun connectAndRun(userInitiated: Boolean, onConnected: (() -> Unit)? = null) {
        if (client.isReady) {
            queryProduct()
            onConnected?.invoke() ?: restoreInternal(userInitiated = userInitiated)
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProduct()
                    onConnected?.invoke() ?: restoreInternal(userInitiated = userInitiated)
                } else {
                    onResult(
                        if (userInitiated) SupporterPurchaseResult.StoreUnavailable
                        else SupporterPurchaseResult.Unavailable
                    )
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    private fun queryProduct() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        client.queryProductDetailsAsync(params) { result, queryResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val found = queryResult.productDetailsList.firstOrNull()
                product = found
                val price = found?.oneTimePurchaseOfferDetails?.formattedPrice
                if (price != null) {
                    onResult(SupporterPurchaseResult.Price(price))
                } else {
                    onResult(SupporterPurchaseResult.Unavailable)
                }
            } else {
                onResult(SupporterPurchaseResult.Unavailable)
            }
        }
    }

    override fun purchase(activity: Activity) {
        val details = product
        if (details == null) {
            if (client.isReady) queryProduct() else start()
            onResult(SupporterPurchaseResult.StoreUnavailable)
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            )
            .build()
        val result = client.launchBillingFlow(activity, params)
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK,
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED ->
                restoreInternal(userInitiated = true)
            else -> onResult(SupporterPurchaseResult.Failed("flow ${result.responseCode}"))
        }
    }

    override fun restore() {
        connectAndRun(userInitiated = true) {
            restoreInternal(userInitiated = true)
        }
    }

    private fun restoreInternal(userInitiated: Boolean) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        client.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                deliver(purchases, userInitiated = userInitiated)
            } else if (userInitiated) {
                onResult(SupporterPurchaseResult.StoreUnavailable)
            }
        }
    }

    private fun handlePurchases(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> deliver(purchases, userInitiated = true)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> restoreInternal(userInitiated = true)
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.NETWORK_ERROR ->
                onResult(SupporterPurchaseResult.StoreUnavailable)
            else -> onResult(SupporterPurchaseResult.Failed("billing ${result.responseCode}"))
        }
    }

    private fun deliver(purchases: List<Purchase>?, userInitiated: Boolean) {
        val matching = purchases?.filter { it.products.contains(PRODUCT_ID) }.orEmpty()
        val purchased = matching.firstOrNull {
            it.purchaseState == Purchase.PurchaseState.PURCHASED
        }
        if (purchased != null) {
            if (purchased.packageName != context.packageName ||
                purchased.purchaseToken.isBlank() || !ReceiptVerifier.isVerified(purchased)) {
                onResult(SupporterPurchaseResult.Failed("signature"))
                return
            }
            finish(purchased)
            return
        }
        if (matching.any { it.purchaseState == Purchase.PurchaseState.PENDING }) {
            onResult(SupporterPurchaseResult.Pending)
            return
        }
        onResult(SupporterPurchaseResult.EntitlementSynced(active = false))
        if (userInitiated) {
            onResult(SupporterPurchaseResult.NotFound)
        }
    }

    private fun finish(purchase: Purchase) {
        if (purchase.isAcknowledged) {
            onResult(SupporterPurchaseResult.Purchased("play"))
            return
        }
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        client.acknowledgePurchase(params) { result ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                onResult(SupporterPurchaseResult.Purchased("play"))
            } else {
                onResult(SupporterPurchaseResult.Failed("ack ${result.responseCode}"))
            }
        }
    }

    override fun close() {
        runCatching { client.endConnection() }
    }
}

object SupporterPurchaseFactory {
    fun create(
        context: Context,
        onResult: (SupporterPurchaseResult) -> Unit
    ): SupporterPurchaseGateway = PlaySupporterGateway(context, onResult)
}
