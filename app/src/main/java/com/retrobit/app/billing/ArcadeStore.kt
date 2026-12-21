package com.retrobit.app.billing

import android.app.Activity
import android.content.Context
import com.retrobit.app.data.ArcadeWalletRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object ArcadeProducts {
    const val TOKENS_25 = "retrobit_tokens_25"
    const val TOKENS_100 = "retrobit_tokens_100"
    const val TOKENS_300 = "retrobit_tokens_300"
    const val CLOUD_PASS_SUB = "retrobit_cloud_pass"
    const val BASE_PLAN_MONTHLY = "retrobit-cloud-monthly"
    const val BASE_PLAN_YEARLY = "retrobit-cloud-yearly"
    const val SUPPORTER_PACK = "supporter_pack"
    const val OFFER_MONTHLY = "$CLOUD_PASS_SUB:$BASE_PLAN_MONTHLY"
    const val OFFER_YEARLY = "$CLOUD_PASS_SUB:$BASE_PLAN_YEARLY"

    fun tokenGrantFor(productId: String): Int = when (productId) {
        TOKENS_25 -> 25
        TOKENS_100 -> 100
        TOKENS_300 -> 300
        else -> 0
    }
}

data class ArcadePrice(val formatted: String, val amountMicros: Long, val currencyCode: String)

sealed interface ArcadeStoreResult {
    data class Prices(val offers: Map<String, ArcadePrice>) : ArcadeStoreResult
    data class TokensPurchased(val productId: String, val amount: Int, val purchaseToken: String) : ArcadeStoreResult
    data class CloudPassSynced(val active: Boolean) : ArcadeStoreResult
    data class SupporterPurchased(val purchaseToken: String) : ArcadeStoreResult
    data object Pending : ArcadeStoreResult
    data object StoreUnavailable : ArcadeStoreResult
    data object RestoredNone : ArcadeStoreResult
    data class Failed(val reason: String) : ArcadeStoreResult
}

internal suspend fun fulfillVerifiedTokens(
    wallet: ArcadeWalletRepository,
    amount: Int,
    purchaseToken: String,
    consume: suspend () -> Boolean
): Boolean {
    require(amount > 0 && purchaseToken.isNotBlank())
    currentCoroutineContext().ensureActive()
    val newlyCredited = wallet.creditPurchasedTokens(amount, purchaseToken)
    currentCoroutineContext().ensureActive()
    // A duplicate still needs consumption after an interrupted or failed previous attempt.
    val consumed = consume()
    return newlyCredited && consumed
}

interface ArcadeStoreGateway {
    fun start()
    fun refresh()
    fun purchase(activity: Activity, offerKey: String)
    fun restore()
    fun close()
}

// Only a successful Play inventory query can revoke an existing Play supporter unlock.
internal interface SupporterInventory {
    var onSupporterAbsent: (() -> Unit)?
    val supporterPending: Boolean
}

object ArcadeStore {
    fun create(context: Context, onResult: (ArcadeStoreResult) -> Unit): ArcadeStoreGateway =
        ArcadeStoreFactory.create(context.applicationContext, onResult)
}

object ArcadeShopNavigator {
    private val requested = MutableStateFlow(false)
    val pending = requested.asStateFlow()
    fun requestOpen() { requested.value = true }
    internal fun consume() = requested.compareAndSet(true, false)
}

object ArcadeReviewTrigger {
    private val ready = MutableStateFlow(false)
    val pending = ready.asStateFlow()
    fun markReady() { ready.value = true }
    fun consume() { ready.value = false }
}
